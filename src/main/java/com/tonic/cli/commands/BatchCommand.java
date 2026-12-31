package com.tonic.cli.commands;

import com.tonic.cli.InvalidInputException;
import com.tonic.cli.engine.ExecutionEngine;
import com.tonic.cli.engine.ExecutionResult;
import com.tonic.cli.output.OutputFormat;
import com.tonic.cli.output.ReservedOutput;
import com.tonic.cli.output.ResultReport;
import com.tonic.util.SafeFiles;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

/** The batch command: runs plugins over several targets, optionally in parallel, and writes one result file per target or all results to standard output. */
@Command(
        name = "batch",
        description = "Execute a plugin or script on several targets",
        mixinStandardHelpOptions = true
)
public class BatchCommand implements Callable<Integer>
{

    @Parameters(arity = "1..*", description = "Target JAR files, class files, or directories")
    private List<File> targets;

    @Mixin
    private PluginOptions options;

    @Option(names = {"-o", "--output-dir"}, description = "Write one result file per target to this directory")
    private File outputDir;

    @Option(names = {"-f", "--format"}, description = "Result format: ${COMPLETION-CANDIDATES}", defaultValue = "text")
    private OutputFormat format;

    @Option(names = {"--parallel"}, description = "Process targets in parallel; the VM debugging API is not available then")
    private boolean parallel;

    @Option(names = {"-j", "--jobs"}, description = "Number of parallel jobs", defaultValue = "4")
    private int jobs;

    @Option(names = {"--continue-on-error"}, description = "Go on with the other targets after one failed")
    private boolean continueOnError;

    private final AtomicBoolean stopped = new AtomicBoolean();

    @Override
    public Integer call() throws Exception
    {
        for (File target : targets)
        {
            InvalidInputException.requireExisting("Target", target);
        }
        if (jobs < 1)
        {
            throw new InvalidInputException("There has to be at least one job");
        }
        try (ReservedOutput standardOutput = new ReservedOutput())
        {
            List<ExecutionResult> results = processAll();
            if (outputDir == null)
            {
                standardOutput.print(ResultReport.ofAll(format, results));
            }
            else
            {
                writeFiles(results);
            }
            long failed = results.stream().filter(result -> !result.isSuccess()).count();
            int skipped = targets.size() - results.size();
            options.status(results.size() - failed + " succeeded, " + failed + " failed" + (skipped > 0 ? ", " + skipped + " left out after a failure" : ""));
            return failed > 0 ? ExitCode.SOFTWARE : ExitCode.OK;
        }
    }

    private List<ExecutionResult> processAll() throws Exception
    {
        ExecutorService workers = Executors.newFixedThreadPool(parallel ? Math.min(jobs, targets.size()) : 1);
        try
        {
            List<Future<ExecutionResult>> runs = new ArrayList<>();
            for (File target : targets)
            {
                runs.add(workers.submit(() -> process(target)));
            }
            List<ExecutionResult> results = new ArrayList<>();
            for (Future<ExecutionResult> run : runs)
            {
                ExecutionResult result = run.get();
                if (result != null)
                {
                    results.add(result);
                }
            }
            return results;
        }
        finally
        {
            workers.shutdownNow();
        }
    }

    private ExecutionResult process(File target)
    {
        if (stopped.get())
        {
            return null;
        }
        ExecutionResult result;
        try
        {
            result = ExecutionEngine.execute(options.configFor(target).publishProject(!parallel).build());
        }
        catch (InvalidInputException e)
        {
            result = ExecutionResult.failure(target, e.getMessage());
        }
        options.report(result);
        if (!result.isSuccess() && !continueOnError)
        {
            stopped.set(true);
        }
        return result;
    }

    private void writeFiles(List<ExecutionResult> results) throws IOException
    {
        Set<String> taken = new HashSet<>();
        for (ExecutionResult result : results)
        {
            String name = result.getTarget().getName();
            String fileName = name + "." + format.getExtension();
            for (int number = 2; !taken.add(fileName.toLowerCase(Locale.ROOT)); number++)
            {
                fileName = name + "-" + number + "." + format.getExtension();
            }
            String report = ResultReport.of(format, result);
            SafeFiles.write(new File(outputDir, fileName).toPath(), out -> out.write(report.getBytes(StandardCharsets.UTF_8)));
        }
    }
}
