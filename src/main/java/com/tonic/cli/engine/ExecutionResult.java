package com.tonic.cli.engine;

import com.tonic.plugin.result.Finding;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

import java.io.File;
import java.util.List;

/** The outcome of a headless run over one target. */
@Getter
@Builder
public class ExecutionResult
{

    private final File target;
    private final int classCount;
    private final int methodCount;
    private final long durationMs;
    @Builder.Default
    private final String summary = "";
    @Singular
    private final List<Finding> findings;
    @Singular
    private final List<String> errors;

    /** @return whether everything went well */
    public boolean isSuccess()
    {
        return errors.isEmpty();
    }

    /** @return what went wrong, one failure per line, or empty text */
    public String getErrorMessage()
    {
        return String.join("\n", errors);
    }

    /**
     * Creates the outcome of a target that could not be worked on.
     *
     * @param target the target
     * @param reason why not
     * @return the result
     */
    public static ExecutionResult failure(File target, String reason)
    {
        return builder().target(target).error(reason).build();
    }
}
