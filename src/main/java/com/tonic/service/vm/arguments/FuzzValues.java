package com.tonic.service.vm.arguments;

import com.tonic.live.value.TypeNames;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/** The values fuzzing tries for a type. */
final class FuzzValues
{

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int LONGEST_TEXT = 19;
    private static final int LONGEST_ARRAY = 5;

    private FuzzValues()
    {
    }

    /** The values the options ask for, or one random value when they leave none. */
    static List<Object> of(String type, FuzzOptions options)
    {
        String unboxed = TypeNames.unboxed(type);
        String valueType = unboxed != null ? unboxed : type;
        List<Object> values = new ArrayList<>();
        if (options.isNulls() && type.length() > 1)
        {
            values.add(null);
        }
        if (options.isEdgeCases() || valueType.equals("Z"))
        {
            values.addAll(edgeCases(valueType));
        }
        if (options.isRandom() && !valueType.equals("Z"))
        {
            for (int i = 0; i < options.getIterations(); i++)
            {
                values.add(random(valueType));
            }
        }
        return values.isEmpty() ? Collections.singletonList(random(valueType)) : values;
    }

    private static List<Object> edgeCases(String type)
    {
        switch (type)
        {
            case "I":
                return List.of(0, 1, -1, Integer.MAX_VALUE, Integer.MIN_VALUE, 100, -100);
            case "J":
                return List.of(0L, 1L, -1L, Long.MAX_VALUE, Long.MIN_VALUE, 100L);
            case "D":
                return List.of(0.0, 1.0, -1.0, Double.MAX_VALUE, Double.MIN_VALUE, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 0.5, -0.5);
            case "F":
                return List.of(0.0f, 1.0f, -1.0f, Float.MAX_VALUE, Float.MIN_VALUE, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0.5f);
            case "Z":
                return List.of(true, false);
            case "B":
                return List.of((byte) 0, (byte) 1, (byte) -1, Byte.MAX_VALUE, Byte.MIN_VALUE);
            case "S":
                return List.of((short) 0, (short) 1, (short) -1, Short.MAX_VALUE, Short.MIN_VALUE);
            case "C":
                return List.of('a', 'Z', '0', ' ', '\n', '\0', Character.MAX_VALUE);
            case "Ljava/lang/String;":
                return List.of("", "test", "Hello World", "12345", "a", " ", "\n", "null", "true", "ABCDEFGHIJ", "!@#$%^&*()", "\t\r\n");
            default:
                return type.startsWith("[") ? edgeCaseArrays(type.substring(1)) : List.of();
        }
    }

    private static List<Object> edgeCaseArrays(String componentType)
    {
        List<Object> elements = edgeCases(componentType);
        List<Object> arrays = new ArrayList<>();
        arrays.add(new Object[0]);
        if (!elements.isEmpty())
        {
            arrays.add(new Object[]{elements.get(0)});
            arrays.add(elements.toArray());
        }
        return arrays;
    }

    private static Object random(String type)
    {
        Random random = ThreadLocalRandom.current();
        switch (type)
        {
            case "I":
                return random.nextInt();
            case "J":
                return random.nextLong();
            case "D":
                return random.nextDouble() * 1000 - 500;
            case "F":
                return random.nextFloat() * 100 - 50;
            case "Z":
                return random.nextBoolean();
            case "B":
                return (byte) random.nextInt();
            case "S":
                return (short) random.nextInt();
            case "C":
                return (char) (' ' + random.nextInt('~' - ' ' + 1));
            case "Ljava/lang/String;":
                return randomText(random);
            default:
                return type.startsWith("[") ? randomArray(type.substring(1), random) : null;
        }
    }

    private static String randomText(Random random)
    {
        StringBuilder text = new StringBuilder();
        for (int left = 1 + random.nextInt(LONGEST_TEXT); left > 0; left--)
        {
            text.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        }
        return text.toString();
    }

    private static Object[] randomArray(String componentType, Random random)
    {
        Object[] array = new Object[1 + random.nextInt(LONGEST_ARRAY)];
        for (int i = 0; i < array.length; i++)
        {
            array[i] = random(componentType);
        }
        return array;
    }
}
