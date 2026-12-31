package com.tonic.live.value;

import java.lang.reflect.Array;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Reads the values users type, written as in Java: 42, 0x2A, 0b101010, 42L, 1.5f, 'a', "text", true, null and {1, 2} for an array. */
public final class ValueParser
{

    private static final String CUT = "...";
    private static final String STRING = "Ljava/lang/String;";
    private static final Set<String> TEXT_TYPES = Set.of(STRING, "Ljava/lang/CharSequence;");
    private static final Set<String> LITERAL_TYPES = Set.of("Ljava/lang/Object;", "Ljava/lang/Comparable;", "Ljava/io/Serializable;");
    private static final String ESCAPED = "nrtbf0'\"\\";
    private static final String ESCAPES = "\n\r\t\b\f\0'\"\\";

    private ValueParser()
    {
    }

    /**
     * Tells whether values of a type can be typed, apart from null.
     *
     * @param type the type's descriptor
     * @return true for primitive types and their wrappers, strings, the types these have in common, and arrays
     */
    public static boolean canType(String type)
    {
        return type.length() == 1 || type.startsWith("[") || TEXT_TYPES.contains(type) || LITERAL_TYPES.contains(type) || TypeNames.unboxed(type) != null;
    }

    /**
     * Reads a value of a known type. A string may be typed without quotes, unless it is the word null, and a char as itself or as its code. An int also takes a char, true or false, which is what it holds for these in bytecode.
     *
     * @param text the text
     * @param type the type's descriptor
     * @return the boxed value, a string, an array of element values, or null
     * @throws ValueParseException if the text is not a value of the type
     */
    public static Object parse(String text, String type) throws ValueParseException
    {
        String trimmed = text.trim();
        if (type.length() > 1 && trimmed.equals("null"))
        {
            return null;
        }
        String unboxed = TypeNames.unboxed(type);
        if (unboxed != null)
        {
            return parse(text, unboxed);
        }
        if (type.startsWith("["))
        {
            return parseArray(trimmed, type.substring(1));
        }
        if (TEXT_TYPES.contains(type))
        {
            return isQuoted(trimmed, '"') ? unquote(trimmed) : text;
        }
        if (LITERAL_TYPES.contains(type))
        {
            return parseLiteral(trimmed);
        }
        if (type.length() > 1)
        {
            throw new ValueParseException("Only null can be typed for " + TypeNames.simple(type));
        }
        if (trimmed.isEmpty() && !(type.equals("C") && text.length() == 1))
        {
            throw new ValueParseException("Enter " + kindOf(type));
        }
        return parsePrimitive(type.equals("C") && text.length() == 1 ? text : trimmed, type.charAt(0));
    }

    /**
     * Reads a value of the type it is written as.
     *
     * @param text the text
     * @return the boxed value, a string, or null
     * @throws ValueParseException if the text is not a literal
     */
    public static Object parseLiteral(String text) throws ValueParseException
    {
        String literal = text.trim();
        if (literal.equals("null"))
        {
            return null;
        }
        if (literal.startsWith("\""))
        {
            return parse(quoted(literal), STRING);
        }
        return parsePrimitive(literal, literalType(literal));
    }

    /**
     * Tells which primitive type a literal has.
     *
     * @param literal the literal, which is neither null nor a string
     * @return the type's descriptor
     * @throws ValueParseException if the text cannot be a literal
     */
    public static char literalType(String literal) throws ValueParseException
    {
        if (literal.equals("true") || literal.equals("false"))
        {
            return 'Z';
        }
        if (literal.startsWith("'"))
        {
            return 'C';
        }
        if (!literal.matches("[+-]?(\\.?\\d.*|NaN|Infinity)"))
        {
            throw new ValueParseException("'" + literal + "' is not a value. Text needs quotes");
        }
        String lower = literal.toLowerCase(Locale.ROOT);
        if (lower.endsWith("l"))
        {
            return 'J';
        }
        if (lower.contains("0x") || lower.contains("0b"))
        {
            return 'I';
        }
        if (lower.endsWith("f"))
        {
            return 'F';
        }
        return lower.matches("[+-]?[\\d_,]+") ? 'I' : 'D';
    }

    /**
     * Writes a value so that it can be read back.
     *
     * @param value a boxed primitive, a string, an array or null
     * @return the text
     */
    public static String describe(Object value)
    {
        return describe(value, Integer.MAX_VALUE);
    }

    /**
     * Writes a value for display.
     *
     * @param value a boxed primitive, a string, an array, null or another object, which is written as its toString says
     * @param longest the most characters wanted; what is longer is cut and ends in dots
     * @return the text
     */
    public static String describe(Object value, int longest)
    {
        StringBuilder text = new StringBuilder();
        append(text, value, longest);
        return text.length() <= longest ? text.toString() : text.substring(0, Math.max(0, longest - CUT.length())) + CUT;
    }

    private static void append(StringBuilder text, Object value, int longest)
    {
        if (value instanceof String)
        {
            String content = (String) value;
            text.append('"').append(escape(content.length() > longest ? content.substring(0, longest) : content, '"')).append('"');
        }
        else if (value instanceof Character)
        {
            text.append('\'').append(escape(value.toString(), '\'')).append('\'');
        }
        else if (value instanceof Long)
        {
            text.append(value).append('L');
        }
        else if (value instanceof Float && Float.isFinite((Float) value))
        {
            text.append(value).append('f');
        }
        else if (value != null && value.getClass().isArray())
        {
            appendArray(text, value, longest);
        }
        else
        {
            text.append(value);
        }
    }

    private static void appendArray(StringBuilder text, Object array, int longest)
    {
        text.append('{');
        for (int i = 0; i < Array.getLength(array) && text.length() <= longest; i++)
        {
            text.append(i == 0 ? "" : ", ");
            append(text, Array.get(array, i), longest);
        }
        text.append('}');
    }

    /**
     * Splits a list at its commas, except those within quotes, brackets and braces.
     *
     * @param list the list
     * @return the trimmed parts, none for a blank list
     */
    public static List<String> split(String list)
    {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        char quote = 0;
        int start = 0;
        for (int i = 0; i < list.length(); i++)
        {
            char c = list.charAt(i);
            if (quote != 0)
            {
                i += c == '\\' ? 1 : 0;
                quote = c == quote ? 0 : quote;
            }
            else if (c == '"' || c == '\'')
            {
                quote = c;
            }
            else if (c == ',' && depth == 0)
            {
                parts.add(list.substring(start, i).trim());
                start = i + 1;
            }
            else
            {
                depth += "{(".indexOf(c) >= 0 ? 1 : "})".indexOf(c) >= 0 ? -1 : 0;
            }
        }
        if (!parts.isEmpty() || !list.isBlank())
        {
            parts.add(list.substring(start).trim());
        }
        return parts;
    }

    private static Object[] parseArray(String text, String componentType) throws ValueParseException
    {
        if (!text.startsWith("{") || !text.endsWith("}"))
        {
            throw new ValueParseException("Write the elements in braces, such as {1, 2}, or null");
        }
        List<Object> elements = new ArrayList<>();
        for (String element : split(text.substring(1, text.length() - 1)))
        {
            elements.add(parse(element, componentType));
        }
        return elements.toArray();
    }

    private static Object parsePrimitive(String text, char type) throws ValueParseException
    {
        switch (type)
        {
            case 'Z':
                return parseBoolean(text);
            case 'C':
                return parseChar(text);
            case 'B':
                return parseWhole(text, Byte.SIZE, "B").byteValue();
            case 'S':
                return parseWhole(text, Short.SIZE, "S").shortValue();
            case 'J':
                return parseWhole(text.toLowerCase(Locale.ROOT).endsWith("l") ? text.substring(0, text.length() - 1) : text, Long.SIZE, "J").longValue();
            case 'F':
                double wide = parseDecimal(text, "F");
                return requireFinite(isPrefixed(text) ? (float) wide : Float.parseFloat(text.replace("_", "")), text);
            case 'D':
                return requireFinite(parseDecimal(text, "D"), text);
            default:
                return parseInt(text);
        }
    }

    private static Object parseBoolean(String text) throws ValueParseException
    {
        if (!text.equals("true") && !text.equals("false"))
        {
            throw new ValueParseException("'" + text + "' is neither true nor false");
        }
        return Boolean.valueOf(text);
    }

    private static Object parseInt(String text) throws ValueParseException
    {
        if (text.equals("true") || text.equals("false"))
        {
            return text.equals("true") ? 1 : 0;
        }
        return text.startsWith("'") ? (int) parseChar(text) : parseWhole(text, Integer.SIZE, "I").intValue();
    }

    private static char parseChar(String text) throws ValueParseException
    {
        if (text.length() == 1)
        {
            return text.charAt(0);
        }
        String content = isQuoted(text, '\'') ? unquote(text) : text.startsWith("\\") ? unescape(text, '\'') : null;
        if (content != null && content.length() == 1)
        {
            return content.charAt(0);
        }
        BigInteger code = content == null && Character.isDigit(text.charAt(0)) ? parseWhole(text, Integer.SIZE, "C") : null;
        if (code == null || code.bitLength() > Character.SIZE || code.signum() < 0)
        {
            throw new ValueParseException("'" + text + "' is not a single character or its code");
        }
        return (char) code.intValue();
    }

    /** Hexadecimal and binary numbers may use the sign bit, as in Java. */
    private static BigInteger parseWhole(String text, int bits, String type) throws ValueParseException
    {
        String digits = text.replaceAll("[_,]", "").toLowerCase(Locale.ROOT);
        boolean negative = digits.startsWith("-");
        digits = negative || digits.startsWith("+") ? digits.substring(1) : digits;
        int radix = digits.startsWith("0x") ? 16 : digits.startsWith("0b") ? 2 : 10;
        digits = radix == 10 ? digits : digits.substring(2);
        if (digits.isEmpty() || Character.digit(digits.charAt(0), radix) < 0)
        {
            throw new ValueParseException("'" + text + "' is not " + kindOf(type));
        }
        BigInteger number;
        try
        {
            number = new BigInteger(digits, radix);
        }
        catch (NumberFormatException e)
        {
            throw new ValueParseException("'" + text + "' is not " + kindOf(type));
        }
        number = negative ? number.negate() : number;
        if (number.bitLength() > (radix == 10 || negative ? bits - 1 : bits))
        {
            throw new ValueParseException(text + " does not fit into " + kindOf(type));
        }
        return number;
    }

    private static double parseDecimal(String text, String type) throws ValueParseException
    {
        if (isPrefixed(text))
        {
            return parseWhole(text, Long.SIZE, "J").longValue();
        }
        try
        {
            return Double.parseDouble(text.replace("_", ""));
        }
        catch (NumberFormatException e)
        {
            throw new ValueParseException("'" + text + "' is not " + kindOf(type));
        }
    }

    private static boolean isPrefixed(String text)
    {
        return text.toLowerCase(Locale.ROOT).matches("[+-]?0[xb][\\da-f_]+");
    }

    private static Object requireFinite(Number value, String text) throws ValueParseException
    {
        if (Double.isInfinite(value.doubleValue()) && !text.contains("Infinity"))
        {
            throw new ValueParseException(text + " is too large");
        }
        return value;
    }

    private static String kindOf(String type)
    {
        String name = TypeNames.simple(type);
        return (type.equals("I") ? "an " : "a ") + name;
    }

    private static boolean isQuoted(String text, char quote)
    {
        return text.length() >= 2 && text.charAt(0) == quote && text.charAt(text.length() - 1) == quote;
    }

    private static String quoted(String literal) throws ValueParseException
    {
        if (!isQuoted(literal, '"'))
        {
            throw new ValueParseException(literal + " has no closing quote");
        }
        return literal;
    }

    private static String unquote(String literal) throws ValueParseException
    {
        return unescape(literal.substring(1, literal.length() - 1), literal.charAt(0));
    }

    private static String unescape(String text, char quote) throws ValueParseException
    {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);
            if (c == quote)
            {
                throw new ValueParseException("A " + quote + " within quotes needs a backslash before it");
            }
            if (c != '\\')
            {
                out.append(c);
                continue;
            }
            char escaped = ++i < text.length() ? text.charAt(i) : ' ';
            if (escaped == 'u' && text.substring(i + 1).matches("(?s)[\\da-fA-F]{4}.*"))
            {
                out.append((char) Integer.parseInt(text.substring(i + 1, i + 5), 16));
                i += 4;
                continue;
            }
            if (ESCAPED.indexOf(escaped) < 0)
            {
                throw new ValueParseException("Unknown escape \\" + escaped + ". A backslash is written twice");
            }
            out.append(ESCAPES.charAt(ESCAPED.indexOf(escaped)));
        }
        return out.toString();
    }

    private static String escape(String text, char quote)
    {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray())
        {
            int escape = ESCAPES.indexOf(c);
            if (escape >= 0 && (c == quote || c != '"' && c != '\''))
            {
                out.append('\\').append(ESCAPED.charAt(escape));
            }
            else
            {
                out.append(c < ' ' ? String.format("\\u%04x", (int) c) : String.valueOf(c));
            }
        }
        return out.toString();
    }
}
