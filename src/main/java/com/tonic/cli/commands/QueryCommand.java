package com.tonic.cli.commands;

import com.tonic.cli.InvalidInputException;
import com.tonic.cli.output.OutputFormat;
import com.tonic.cli.output.QueryReport;
import com.tonic.cli.output.ReservedOutput;
import com.tonic.model.ProjectModel;
import com.tonic.util.SafeFiles;
import com.tonic.yabr.analysis.query.exec.QueryService;
import com.tonic.yabr.analysis.query.parser.ParseException;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/** The query command: finds the classes or methods of a target that a query describes. */
@Command(
        name = "query",
        description = "Find the classes or methods of a target that a query describes",
        footer = {"", "Example: jstudio query app.jar \"FIND methods WHERE HAS call WHERE (name == 'println')\""},
        mixinStandardHelpOptions = true
)
public class QueryCommand implements Callable<Integer>
{

    @Mixin
    private TargetFile target;

    @Parameters(index = "1", description = "The query, as in the Query panel")
    private String query;

    @Option(names = {"-o", "--output"}, description = "Write the matches to this file")
    private File output;

    @Option(names = {"-f", "--format"}, description = "Result format: ${COMPLETION-CANDIDATES}; without it the output file's extension decides, else TEXT")
    private OutputFormat format;

    @Option(names = {"-t", "--time-limit"}, paramLabel = "<seconds>", description = "Stop after this many seconds; without it the query runs to its end")
    private Integer seconds;

    @Override
    public Integer call() throws Exception
    {
        if (seconds != null && seconds < 1)
        {
            throw new InvalidInputException("The time limit has to be at least one second");
        }
        try (ReservedOutput standardOutput = new ReservedOutput())
        {
            QueryService.QueryResult result = run(target.read());
            String report = QueryReport.of(format != null ? format : OutputFormat.forFile(output), result);
            if (output != null)
            {
                SafeFiles.write(output.toPath(), out -> out.write(report.getBytes(StandardCharsets.UTF_8)));
            }
            else
            {
                standardOutput.print(report);
            }

            System.err.println(result.resultCount() + " matches in " + result.executionTimeMs() + " ms");
            if (!result.unreadable().isEmpty())
            {
                System.err.println(result.unreadable().size() + " methods could not be read and were left out");
            }
            if (!result.completed())
            {
                System.err.println("Error: the time limit ended the query before it had looked at everything");
            }
            return result.completed() ? ExitCode.OK : ExitCode.SOFTWARE;
        }
    }

    private QueryService.QueryResult run(ProjectModel project) throws InvalidInputException
    {
        QueryService service = new QueryService(project.getClassPool());
        try
        {
            service.setUserClassNames(project.getUserClassNames());
            return service.execute(query, new QueryService.QueryConfig(seconds == null ? Long.MAX_VALUE : TimeUnit.SECONDS.toMillis(seconds)), null);
        }
        catch (ParseException e)
        {
            throw new InvalidInputException("The query is not valid: " + e.getMessage());
        }
        finally
        {
            service.shutdown();
        }
    }
}
