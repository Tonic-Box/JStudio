package com.tonic.deobfuscation.detection;

import com.tonic.yabr.analysis.BootstrapFamilies;
import com.tonic.yabr.analysis.Bootstraps;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.attribute.BootstrapMethodsAttribute;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.StringRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;
import com.tonic.deobfuscation.model.SuspiciousString;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Flags constant-pool strings that look encrypted or encoded: Base64, hex, high entropy, characters that do not print or letters no language puts together. */
public class EncryptedStringDetector
{

    private static final Pattern BASE64_PATTERN = Pattern.compile("^[A-Za-z0-9+/]{4,}={0,2}$");
    private static final Pattern HEX_PATTERN = Pattern.compile("^[0-9A-Fa-f]{8,}$");

    private static final Pattern RECIPE_MARKS = Pattern.compile("[\\x01\\x02]");

    private static final double ENTROPY_THRESHOLD = 4.0;
    private static final double MOST_ACCENTED = 0.4;
    private static final int MOST_SCRIPTS = 2;
    private static final Set<Integer> NOT_PRINTED = Set.of((int) Character.CONTROL, (int) Character.PRIVATE_USE, (int) Character.SURROGATE, (int) Character.UNASSIGNED);
    private static final Set<Character.UnicodeScript> SCRIPTS_USED_TOGETHER = Set.of(Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.COMMON);
    private static final int MIN_LENGTH = 4;
    private static final int MAX_LENGTH = 1000;

    /**
     * Checks every string constant in a class.
     *
     * @param classFile the class to scan
     * @return the suspicious strings, highest score first; empty when none
     */
    public List<SuspiciousString> scan(ClassFile classFile)
    {
        List<SuspiciousString> suspicious = new ArrayList<>();
        ConstPool cp = classFile.getConstPool();
        List<Item<?>> items = cp.getItems();
        Set<Integer> recipes = findConcatenationRecipes(classFile);

        for (int i = 1; i < items.size(); i++)
        {
            Item<?> item = items.get(i);

            if (item instanceof StringRefItem)
            {
                StringRefItem stringRef = (StringRefItem) item;
                int utf8Index = stringRef.getValue();
                if (utf8Index > 0 && utf8Index < items.size())
                {
                    Item<?> utf8Item = items.get(utf8Index);

                    if (utf8Item instanceof Utf8Item)
                    {
                        String value = ((Utf8Item) utf8Item).getValue();
                        SuspiciousString result = analyzeString(i, value, recipes.contains(i) ? RECIPE_MARKS.matcher(value).replaceAll("") : value);
                        if (result != null)
                        {
                            suspicious.add(result);
                        }
                    }
                }
            }
        }

        suspicious.sort((a, b) -> Double.compare(b.getSuspicionScore(), a.getSuspicionScore()));
        return suspicious;
    }

    private static Set<Integer> findConcatenationRecipes(ClassFile classFile)
    {
        BootstrapMethodsAttribute bootstraps = classFile.getBootstrapMethodsAttribute();
        int count = bootstraps == null ? 0 : bootstraps.getBootstrapMethods().size();
        return IntStream.range(0, count).mapToObj(index -> Bootstraps.resolve(classFile, index)).filter(bootstrap -> bootstrap != null && BootstrapFamilies.isStringConcat(bootstrap.getOwner())).flatMap(bootstrap -> bootstrap.getArgCpIndices().stream()).collect(Collectors.toSet());
    }

    private SuspiciousString analyzeString(int cpIndex, String text, String value)
    {
        if (value == null || value.length() < MIN_LENGTH || value.length() > MAX_LENGTH)
        {
            return null;
        }

        if (isCommonString(value))
        {
            return null;
        }

        if (isBase64Encoded(value))
        {
            double score = 0.8 + (value.length() > 20 ? 0.1 : 0);
            return new SuspiciousString(cpIndex, text, score);
        }

        if (isHexEncoded(value))
        {
            double score = 0.7 + (value.length() > 16 ? 0.1 : 0);
            return new SuspiciousString(cpIndex, text, score);
        }

        if (hasNonPrintable(value) || isScrambled(value))
        {
            return new SuspiciousString(cpIndex, text, 0.9);
        }

        double entropy = calculateEntropy(value);
        return entropy > ENTROPY_THRESHOLD ? new SuspiciousString(cpIndex, text, Math.min(1.0, entropy / 6.0)) : null;
    }

    private boolean isBase64Encoded(String value)
    {
        if (value.length() < 8) return false;
        if (value.length() % 4 != 0 && !value.endsWith("=") && !value.endsWith("=="))
        {
            return false;
        }
        return BASE64_PATTERN.matcher(value).matches();
    }

    private boolean isHexEncoded(String value)
    {
        if (value.length() < 8 || value.length() % 2 != 0) return false;
        return HEX_PATTERN.matcher(value).matches();
    }

    private boolean hasNonPrintable(String value)
    {
        return value.codePoints().anyMatch(character -> NOT_PRINTED.contains(Character.getType(character)) && "\n\r\t".indexOf(character) < 0);
    }

    private boolean isScrambled(String value)
    {
        long accented = value.codePoints().filter(character -> character > 126 && (character < 256 || Character.UnicodeScript.of(character) == Character.UnicodeScript.LATIN)).count();
        long scripts = value.codePoints().filter(Character::isLetter).mapToObj(Character.UnicodeScript::of).filter(script -> !SCRIPTS_USED_TOGETHER.contains(script)).distinct().count();
        return accented > MOST_ACCENTED * value.length() || scripts > MOST_SCRIPTS;
    }

    private double calculateEntropy(String value)
    {
        if (value == null || value.isEmpty()) return 0;

        int[] freq = new int[256];
        for (char c : value.toCharArray())
        {
            if (c < 256)
            {
                freq[c]++;
            }
        }

        double entropy = 0;
        int len = value.length();
        for (int f : freq)
        {
            if (f > 0)
            {
                double p = (double) f / len;
                entropy -= p * (Math.log(p) / Math.log(2));
            }
        }

        return entropy;
    }

    private boolean isCommonString(String value)
    {
        if (value.startsWith("java/") || value.startsWith("javax/")) return true;
        if (value.startsWith("sun/") || value.startsWith("com/sun/")) return true;
        if (value.startsWith("org/") && !value.contains("obfusc")) return true;
        if (value.contains(".class") || value.contains(".java")) return true;
        if (value.matches("^[ZBCSIJFDV\\[L;()]+$")) return true;
        if (value.matches("^[a-z]+$") && value.length() < 20) return true;
        if (value.matches("^[A-Z_]+$")) return true;
        if (value.startsWith("<") && value.endsWith(">")) return true;
        return value.equals("Code") || value.equals("LineNumberTable") ||
                value.equals("LocalVariableTable") || value.equals("StackMapTable") ||
                value.equals("SourceFile") || value.equals("InnerClasses") ||
                value.equals("Exceptions") || value.equals("Signature");
    }

}
