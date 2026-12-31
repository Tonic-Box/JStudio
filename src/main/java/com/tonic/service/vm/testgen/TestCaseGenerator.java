package com.tonic.service.vm.testgen;

import com.tonic.live.value.TypeNames;
import com.tonic.service.vm.VmValueConverter;
import com.tonic.service.vm.arguments.ObjectFactory.ConstructorCall;
import com.tonic.service.vm.arguments.ObjectFactory.FactoryCall;
import com.tonic.service.vm.arguments.ObjectFactory.FieldInjection;
import com.tonic.live.value.ValueParser;
import com.tonic.service.vm.model.HeapReference;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.ClassPool;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Writes the source of a JUnit test class that repeats calls made in the VM and checks that they end the same way. */
@RequiredArgsConstructor
public final class TestCaseGenerator
{

    private static final int LONGEST_TEXT = 20_000;
    private static final int LONGEST_ARRAY = 5_000;
    private static final int LONGEST_REASON = 200;
    private static final Map<Class<?>, String> PRIMITIVE_OF = Map.of(Boolean.class, "Z", Byte.class, "B", Character.class, "C", Short.class, "S", Integer.class, "I", Long.class, "J", Float.class, "F", Double.class, "D");

    private final ClassPool pool;

    /** A supported version of JUnit. */
    @AllArgsConstructor
    public enum JUnitVersion
    {
        JUNIT5("JUnit 5 (Jupiter)", "org.junit.jupiter.api.Test", "org.junit.jupiter.api.Assertions"),
        JUNIT4("JUnit 4", "org.junit.Test", "org.junit.Assert");

        private final String displayName;
        private final String testAnnotation;
        private final String assertions;

        @Override
        public String toString()
        {
            return displayName;
        }
    }

    /** The source of a test class. */
    @Getter
    @AllArgsConstructor
    public static final class GeneratedTest
    {

        private final String code;
        private final int testCount;
        private final List<String> leftOut;
    }

    /**
     * Writes a test class in the package of the first case's class. Cases that Java source cannot repeat are left out, and a comment says why.
     *
     * @param cases the calls to repeat
     * @param version the version of JUnit
     * @param testClassName the name of the test class
     * @param testMethodName the name of its method, numbered when there are several
     * @return the source
     * @throws IllegalArgumentException if there is no case that can be repeated
     */
    public GeneratedTest generate(List<TestCase> cases, JUnitVersion version, String testClassName, String testMethodName)
    {
        String packageName = SourceNames.packageOf(cases.get(0).getOwnerClass());
        SourceNames names = new SourceNames(pool, packageName);
        List<String> tests = new ArrayList<>();
        List<String> leftOut = new ArrayList<>();
        for (TestCase testCase : cases)
        {
            try
            {
                tests.add(new Writer(names, version).write(testCase, cases.size() == 1 ? testMethodName : testMethodName + "_" + (tests.size() + 1)));
            }
            catch (IllegalArgumentException e)
            {
                leftOut.add(oneLine(testCase + ": " + e.getMessage()));
            }
        }
        if (tests.isEmpty())
        {
            throw new IllegalArgumentException(String.join("\n", leftOut));
        }

        StringBuilder source = new StringBuilder(packageName.isEmpty() ? "" : "package " + packageName.replace('/', '.') + ";\n\n");
        source.append("import static ").append(version.assertions).append(".*;\n\n");
        source.append("import ").append(version.testAnnotation).append(";\n\n");
        leftOut.forEach(reason -> source.append("// Left out ").append(reason).append("\n"));
        source.append("public class ").append(testClassName).append(" {\n\n").append(String.join("\n", tests)).append("}\n");
        return new GeneratedTest(source.toString(), tests.size(), leftOut);
    }

    /** A backslash in a comment could begin a unicode escape. */
    private static String oneLine(String text)
    {
        String line = text.replaceAll("\\s+", " ").replace('\\', '/');
        return line.length() > LONGEST_REASON ? line.substring(0, LONGEST_REASON) + "..." : line;
    }

    /**
     * Suggests a name for the test class.
     *
     * @param targetClass the internal name of the tested class, with slashes
     * @return the simple name with "Test" after it
     */
    public static String suggestClassName(String targetClass)
    {
        return DescriptorParser.extractSimpleName(targetClass).replace('$', '_') + "Test";
    }

    /**
     * Suggests a name for the test method.
     *
     * @param methodName the name of the tested method
     * @return the name with "test" before it
     */
    public static String suggestMethodName(String methodName)
    {
        String name = methodName.replaceAll("[^\\p{javaJavaIdentifierPart}]", "");
        return name.isEmpty() ? "testMethod" : "test" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** Writes the method that repeats one case. */
    @AllArgsConstructor
    private static final class Writer
    {

        private final SourceNames names;
        private final JUnitVersion version;

        String write(TestCase testCase, String name)
        {
            boolean junit4 = version == JUnitVersion.JUNIT4;
            String thrown = testCase.getThrownClass() == null ? null : names.nameOfThrown(testCase.getThrownClass());
            StringBuilder source = new StringBuilder("    @Test").append(junit4 && thrown != null ? "(expected = " + thrown + ".class)" : "").append("\n");
            source.append("    ").append(junit4 ? "public " : "").append("void ").append(name).append("() throws Exception {\n");

            if (testCase.getMethodName().equals("<init>"))
            {
                throw new IllegalArgumentException("a constructor cannot be called on an object that exists");
            }
            names.requireCallable(testCase.getOwnerClass(), testCase.getMethodName(), testCase.getDescriptor());
            String owner = names.nameOf(testCase.getOwnerClass());
            if (!testCase.isStatic())
            {
                source.append("        ").append(owner).append(" target = ").append(literal(testCase.getReceiver(), "L" + testCase.getOwnerClass() + ";")).append(";\n");
            }
            String call = (testCase.isStatic() ? owner : "target") + "." + testCase.getMethodName() + "(" + arguments(testCase.getArguments(), DescriptorParser.parameterDescriptors(testCase.getDescriptor())) + ")";
            source.append("        ").append(statement(testCase, call, junit4 ? null : thrown)).append(";\n    }\n");
            return source.toString();
        }

        private String statement(TestCase testCase, String call, String thrown)
        {
            if (thrown != null)
            {
                return "assertThrows(" + thrown + ".class, () -> " + call + ")";
            }
            String type = DescriptorParser.returnDescriptor(testCase.getDescriptor());
            return type.equals("V") || testCase.getThrownClass() != null ? call : assertion(testCase.getReturnValue(), type, call);
        }

        private String assertion(Object expected, String type, String call)
        {
            if (type.equals("Z"))
            {
                return (Boolean.TRUE.equals(expected) ? "assertTrue(" : "assertFalse(") + call + ")";
            }
            if (expected == null)
            {
                return "assertNull(" + call + ")";
            }
            if (!hasLiteral(expected, type))
            {
                return "assertNotNull(" + call + ")";
            }
            String component = type.startsWith("[") ? type.substring(1) : type;
            String delta = version == JUnitVersion.JUNIT5 ? "" : component.equals("F") ? ", 0.0f" : component.equals("D") ? ", 0.0" : "";
            return (type.startsWith("[") ? "assertArrayEquals(" : "assertEquals(") + literal(expected, type) + ", " + call + delta + ")";
        }

        private static boolean hasLiteral(Object value, String type)
        {
            if (value == null || PRIMITIVE_OF.containsKey(value.getClass()))
            {
                return true;
            }
            if (value instanceof String)
            {
                return ((String) value).length() <= LONGEST_TEXT;
            }
            if (!value.getClass().isArray() || !type.startsWith("[") || Array.getLength(value) > LONGEST_ARRAY)
            {
                return false;
            }
            for (int i = 0; i < Array.getLength(value); i++)
            {
                if (!hasLiteral(Array.get(value, i), type.substring(1)))
                {
                    return false;
                }
            }
            return true;
        }

        private String arguments(Object[] arguments, List<String> types)
        {
            List<String> literals = new ArrayList<>();
            for (int i = 0; i < arguments.length; i++)
            {
                literals.add(literal(arguments[i], types.get(i)));
            }
            return String.join(", ", literals);
        }

        private String literal(Object value, String type)
        {
            if (type.length() == 1)
            {
                return primitive(value, type.charAt(0));
            }
            if (value == null)
            {
                return "(" + names.nameOfType(type) + ") null";
            }
            if (value instanceof ConstructorCall)
            {
                return construct((ConstructorCall) value);
            }
            if (value instanceof FactoryCall)
            {
                FactoryCall call = (FactoryCall) value;
                names.requireCallable(call.getTypeName(), call.getMethodName(), call.getDescriptor());
                return names.nameOf(call.getTypeName()) + "." + call.getMethodName() + "(" + arguments(call.getArgs(), DescriptorParser.parameterDescriptors(call.getDescriptor())) + ")";
            }
            if (value instanceof FieldInjection)
            {
                throw new IllegalArgumentException(value + " was made without a constructor, which source cannot do");
            }
            if (value instanceof HeapReference)
            {
                throw new IllegalArgumentException("it takes an object that was not recorded");
            }
            if (value.getClass().isArray() && Array.getLength(value) <= LONGEST_ARRAY)
            {
                return array(value, type);
            }
            if (value instanceof String && ((String) value).length() <= LONGEST_TEXT)
            {
                return '"' + escape((String) value).replace("\"", "\\\"") + '"';
            }
            return box(value, type);
        }

        private String construct(ConstructorCall call)
        {
            names.requireCallable(call.getTypeName(), "<init>", call.getDescriptor());
            List<String> types = DescriptorParser.parameterDescriptors(call.getDescriptor());
            String name = names.nameOf(call.getTypeName());
            if (!names.isInner(call.getTypeName()))
            {
                return "new " + name + "(" + arguments(call.getArgs(), types) + ")";
            }
            if (call.getArgs()[0] == null)
            {
                throw new IllegalArgumentException("a " + name + " is made on an object of the class around it, which is null");
            }
            String outer = literal(call.getArgs()[0], types.get(0));
            return outer + ".new " + name.substring(name.lastIndexOf('.') + 1) + "(" + arguments(Arrays.copyOfRange(call.getArgs(), 1, types.size()), types.subList(1, types.size())) + ")";
        }

        private String array(Object array, String type)
        {
            Object[] elements = new Object[Array.getLength(array)];
            Arrays.setAll(elements, i -> Array.get(array, i));
            String component = type.startsWith("[") ? type.substring(1) : "Ljava/lang/Object;";
            return "new " + names.nameOfType("[" + component) + "{" + arguments(elements, Collections.nCopies(elements.length, component)) + "}";
        }

        private static String box(Object value, String type)
        {
            String unboxed = TypeNames.unboxed(type);
            String primitive = unboxed != null ? unboxed : PRIMITIVE_OF.get(value.getClass());
            if (primitive == null)
            {
                throw new IllegalArgumentException(ValueParser.describe(value, LONGEST_REASON) + " is too long for source");
            }
            return DescriptorParser.extractSimpleName(TypeNames.wrapperOf(primitive)) + ".valueOf(" + primitive(value, primitive.charAt(0)) + ")";
        }

        private static String primitive(Object value, char type)
        {
            Object typed = VmValueConverter.narrow(value, type);
            switch (type)
            {
                case 'C':
                    return "'" + escape(typed.toString()).replace("'", "\\'") + "'";
                case 'B':
                    return "(byte) " + typed;
                case 'S':
                    return "(short) " + typed;
                case 'J':
                    return typed + "L";
                case 'F':
                    return decimal((Float) typed, "Float", "f");
                case 'D':
                    return decimal((Double) typed, "Double", "d");
                default:
                    return typed.toString();
            }
        }

        private static String decimal(Number value, String type, String suffix)
        {
            double number = value.doubleValue();
            if (Double.isNaN(number))
            {
                return type + ".NaN";
            }
            return Double.isInfinite(number) ? type + (number > 0 ? ".POSITIVE_INFINITY" : ".NEGATIVE_INFINITY") : value + suffix;
        }

        /** Leaves quotes to the caller. */
        private static String escape(String text)
        {
            StringBuilder out = new StringBuilder();
            for (char c : text.toCharArray())
            {
                int escape = "\n\r\t\b\f\\".indexOf(c);
                out.append(escape >= 0 ? "\\" + "nrtbf\\".charAt(escape) : c < ' ' || c > '~' ? String.format("\\u%04x", (int) c) : String.valueOf(c));
            }
            return out.toString();
        }
    }
}
