package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** How code that was run in the target ended: what it printed, and what it returned or threw. */
@Getter
public final class CodeResult
{
    private final String output;
    private final boolean success;
    /** The returned value as text, or the stack trace of what was thrown. */
    private final String result;

    /**
     * Creates a result.
     *
     * @param output what the code printed
     * @param success whether it returned rather than threw
     * @param result the returned value as text, or the stack trace
     */
    public CodeResult(String output, boolean success, String result)
    {
        this.output = output;
        this.success = success;
        this.result = result;
    }

    /** @return the output, followed by the returned value or the stack trace */
    public String describe()
    {
        String printed = output.isEmpty() || output.endsWith("\n") ? output : output + "\n";
        return printed + (success ? "=> " : "threw ") + result;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.string(output).bool(success).string(result);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static CodeResult read(WireReader from) throws IOException
    {
        return new CodeResult(from.string(), from.bool(), from.string());
    }
}
