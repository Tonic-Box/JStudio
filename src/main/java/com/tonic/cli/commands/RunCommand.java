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
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;

/** The run command: executes plugins or scripts on one target and writes the result; only the result goes to standard output. */
@Command(
        name = "run",
        description = "Execute a plugin or script on a target",
        mixinStandardHelpOptions = true
)
public class RunCommand implements Callable<Integer>
{

    @Parameters(index = "0", description = "Target JAR file, class file, or directory")
    private File target;

    @Mixin
    private PluginOptions options;

    @Option(names = {"-o", "--output"}, description = "Write the result to this file")
    private File output;

    @Option(names = {"-f", "--format"}, description = "Result format: ${COMPLETION-CANDIDATES}; without it the output file's extension decides, else TEXT")
    private OutputFormat format;

    @Option(names = {"--export"}, paramLabel = "<directory>", description = "Write all classes to this directory after a successful run")
    private File exportDir;

    @Override
    public Integer call() throws Exception
    {
        InvalidInputException.requireExisting("Target", target);
        try (ReservedOutput standardOutput = new ReservedOutput())
        {
            ExecutionResult result = ExecutionEngine.execute(options.configFor(target).exportDir(exportDir).build());
            String report = ResultReport.of(format != null ? format : OutputFormat.forFile(output), result);
            if (output != null)
            {
                SafeFiles.write(output.toPath(), out -> out.write(report.getBytes(StandardCharsets.UTF_8)));
            }
            else
            {
                standardOutput.print(report);
            }
            options.report(result);
            return result.isSuccess() ? ExitCode.OK : ExitCode.SOFTWARE;
        }
    }
}
