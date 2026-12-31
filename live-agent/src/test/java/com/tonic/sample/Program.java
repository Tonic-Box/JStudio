package com.tonic.sample;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The program the tests attach to; it runs until its input ends. */
public final class Program
{

    static long exact = (1L << 53) + 1;
    static long neighbour = 1L << 53;
    static String text = "start";
    static Integer boxed = 4711;
    static final Map<String, Integer> SCORES = Map.of("a", 987654);
    static final Shape SHAPE = new Square();

    private Program()
    {
    }

    /** A class with a subclass of the same field name. */
    static class Shape
    {
        int size = 1;
    }

    /** The subclass. */
    static final class Square extends Shape
    {
        int size = 2;
        final int[] corners = {10, 20, 30, 40};
    }

    /** A class nothing uses. */
    static final class Unused
    {
        static int count = Program.countUp();
    }

    static int initialized;

    static int countUp()
    {
        initialized++;
        return initialized;
    }

    static int sum(int[] numbers, long more)
    {
        System.out.println("adding");
        int sum = (int) more;
        for (int number : numbers)
        {
            sum += number;
        }
        return sum;
    }

    static void waitForever() throws InterruptedException
    {
        Thread.sleep(Long.MAX_VALUE);
    }

    static List<String> fail()
    {
        throw new IllegalStateException("on purpose");
    }

    /**
     * Runs the program.
     *
     * @param args none
     * @throws Exception if its input cannot be read
     */
    public static void main(String[] args) throws Exception
    {
        Class.forName(Program.class.getName() + "$Unused", false, Program.class.getClassLoader());
        System.out.println("ready");
        waitForInput();
    }

    private static void waitForInput() throws IOException
    {
        while (System.in.read() >= 0)
        {
            Thread.onSpinWait();
        }
    }
}
