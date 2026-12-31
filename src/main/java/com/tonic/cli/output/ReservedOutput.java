package com.tonic.cli.output;

import java.io.PrintStream;

/** Keeps standard output for a command's result: until it is closed, everything else printed there goes to standard error. */
public final class ReservedOutput implements AutoCloseable
{

    private final PrintStream standardOutput = System.out;

    /** Reserves standard output. */
    public ReservedOutput()
    {
        System.setOut(System.err);
    }

    /**
     * Prints the command's result to standard output.
     *
     * @param result the text
     */
    public void print(String result)
    {
        standardOutput.print(result);
        standardOutput.flush();
    }

    @Override
    public void close()
    {
        System.setOut(standardOutput);
    }
}
