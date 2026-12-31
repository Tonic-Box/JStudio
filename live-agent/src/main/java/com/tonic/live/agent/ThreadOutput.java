package com.tonic.live.agent;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** Stands in for System.out and System.err while code that was sent runs. What its threads print is caught; what all others print goes where it always went. */
final class ThreadOutput extends PrintStream
{

    private static final int LONGEST = 1 << 20;
    private static final ThreadLocal<PrintStream> CAUGHT = new ThreadLocal<>();
    private static int captures;

    private final PrintStream original;

    private ThreadOutput(PrintStream original)
    {
        super(original);
        this.original = original;
    }

    /** What the current thread prints from now on. */
    static final class Capture extends OutputStream
    {
        private final ByteArrayOutputStream text = new ByteArrayOutputStream();
        private boolean cut;

        @Override
        public void write(int value)
        {
            if (text.size() < LONGEST)
            {
                text.write(value);
            }
            else
            {
                cut = true;
            }
        }

        /** Ends the capture and returns what was printed. */
        String end()
        {
            CAUGHT.remove();
            uninstall();
            return text.toString(StandardCharsets.UTF_8) + (cut ? "\n(more output was left out)\n" : "");
        }
    }

    static Capture capture()
    {
        install();
        Capture capture = new Capture();
        CAUGHT.set(new PrintStream(capture, true, StandardCharsets.UTF_8));
        return capture;
    }

    private static synchronized void install()
    {
        captures++;
        if (!(System.out instanceof ThreadOutput))
        {
            System.setOut(new ThreadOutput(System.out));
        }
        if (!(System.err instanceof ThreadOutput))
        {
            System.setErr(new ThreadOutput(System.err));
        }
    }

    private static synchronized void uninstall()
    {
        captures--;
        if (captures == 0 && System.out instanceof ThreadOutput)
        {
            System.setOut(((ThreadOutput) System.out).original);
        }
        if (captures == 0 && System.err instanceof ThreadOutput)
        {
            System.setErr(((ThreadOutput) System.err).original);
        }
    }

    private PrintStream target()
    {
        PrintStream caught = CAUGHT.get();
        return caught == null ? original : caught;
    }

    @Override
    public void flush()
    {
        target().flush();
    }

    @Override
    public void close()
    {
        target().close();
    }

    @Override
    public boolean checkError()
    {
        return target().checkError();
    }

    @Override
    public void write(int value)
    {
        target().write(value);
    }

    @Override
    public void write(byte[] bytes, int offset, int length)
    {
        target().write(bytes, offset, length);
    }

    @Override
    public void println()
    {
        target().println();
    }

    @Override
    public void print(boolean value)
    {
        target().print(value);
    }

    @Override
    public void print(char value)
    {
        target().print(value);
    }

    @Override
    public void print(int value)
    {
        target().print(value);
    }

    @Override
    public void print(long value)
    {
        target().print(value);
    }

    @Override
    public void print(float value)
    {
        target().print(value);
    }

    @Override
    public void print(double value)
    {
        target().print(value);
    }

    @Override
    public void print(char[] value)
    {
        target().print(value);
    }

    @Override
    public void print(String value)
    {
        target().print(value);
    }

    @Override
    public void print(Object value)
    {
        target().print(value);
    }

    @Override
    public void println(boolean value)
    {
        target().println(value);
    }

    @Override
    public void println(char value)
    {
        target().println(value);
    }

    @Override
    public void println(int value)
    {
        target().println(value);
    }

    @Override
    public void println(long value)
    {
        target().println(value);
    }

    @Override
    public void println(float value)
    {
        target().println(value);
    }

    @Override
    public void println(double value)
    {
        target().println(value);
    }

    @Override
    public void println(char[] value)
    {
        target().println(value);
    }

    @Override
    public void println(String value)
    {
        target().println(value);
    }

    @Override
    public void println(Object value)
    {
        target().println(value);
    }
}
