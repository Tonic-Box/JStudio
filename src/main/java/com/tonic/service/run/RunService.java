package com.tonic.service.run;

import com.tonic.model.ProjectModel;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Launches a project's main method in a separate JVM from a temp jar of its current state, so the target cannot take down JStudio. */
public final class RunService
{

    /** Callbacks for a run; the output and exit callbacks fire off the EDT. */
    public interface RunOutput
    {
        /**
         * Called once the child process has started.
         *
         * @param commandLine the launch command, space-joined
         */
        void onStarted(String commandLine);

        /**
         * Called with what the child writes to stdout, as soon as it does.
         *
         * @param text the text, which need not end with a line
         */
        void onStdout(String text);

        /**
         * Called with what the child writes to stderr, as soon as it does.
         *
         * @param text the text, which need not end with a line
         */
        void onStderr(String text);

        /**
         * Called when the child process has exited and its output was handed over.
         *
         * @param exitCode the process exit code
         */
        void onFinished(int exitCode);

        /**
         * Called when staging or launching fails.
         *
         * @param message the failure, for display
         */
        void onError(String message);
    }

    private static final int SECONDS_TO_END = 2;
    private static final int CHUNK = 8192;

    /** The programs that have not ended, with the jar each was staged to. */
    private static final Map<Process, File> RUNNING = new ConcurrentHashMap<>();

    static
    {
        Runtime.getRuntime().addShutdownHook(new Thread(RunService::endAll, "jstudio-run-end"));
    }

    private RunService()
    {
    }

    /**
     * Stages the project to a temp jar and launches a class's main method in a child JVM, with the project's libraries behind it on the class path. The child ends with JStudio at the latest.
     *
     * @param project the project to run
     * @param mainClassInternal the main class's internal name, with slashes
     * @param programArgs arguments passed to main
     * @param vmOptions options passed to the JVM before the classpath
     * @param environment environment variables the program gets besides those of JStudio
     * @param workingDir the process working directory, or null to inherit JStudio's
     * @param javaHome the JDK home to launch with, or null for the running JVM
     * @param out receives the process's output, exit and errors
     * @return the child process, or null if staging or launch failed (reported to out)
     */
    public static Process run(ProjectModel project, String mainClassInternal, List<String> programArgs, List<String> vmOptions, Map<String, String> environment, File workingDir, File javaHome, RunOutput out)
    {
        File tempJar;
        try
        {
            tempJar = stage(project);
        }
        catch (IOException e)
        {
            out.onError("Could not stage the project: " + e.getMessage());
            return null;
        }

        List<String> command = new ArrayList<>();
        command.add(javaBinary(javaHome));
        command.addAll(vmOptions);
        command.add("-cp");
        command.add(Stream.concat(Stream.of(tempJar), project.getLibraries().stream()).map(File::getAbsolutePath).collect(Collectors.joining(File.pathSeparator)));
        command.add(mainClassInternal.replace('/', '.'));
        command.addAll(programArgs);

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.environment().putAll(environment);
        if (workingDir != null && workingDir.isDirectory())
        {
            builder.directory(workingDir);
        }

        Process process;
        try
        {
            process = builder.start();
        }
        catch (IOException e)
        {
            out.onError("Failed to launch: " + e.getMessage());
            tempJar.delete();
            return null;
        }

        RUNNING.put(process, tempJar);
        out.onStarted(String.join(" ", command));
        Thread output = pump(process.getInputStream(), out::onStdout);
        Thread errors = pump(process.getErrorStream(), out::onStderr);
        process.onExit().thenAcceptAsync(p ->
        {
            awaitEnd(output);
            awaitEnd(errors);
            out.onFinished(p.exitValue());
            tempJar.delete();
            RUNNING.remove(p);
        });
        return process;
    }

    private static File stage(ProjectModel project) throws IOException
    {
        File jar = Files.createTempFile("jstudio-run-", ".jar").toFile();
        try
        {
            ProjectJarExporter.exportToRun(project, jar);
            return jar;
        }
        catch (IOException | RuntimeException e)
        {
            jar.delete();
            throw e;
        }
    }

    private static void endAll()
    {
        RUNNING.keySet().forEach(RunService::terminate);
        RUNNING.forEach((process, jar) ->
        {
            try
            {
                process.waitFor(SECONDS_TO_END, TimeUnit.SECONDS);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
            jar.delete();
        });
    }

    /**
     * Forcibly terminates a process and every process it spawned; does nothing for null.
     *
     * @param process the process to kill
     */
    public static void terminate(Process process)
    {
        if (process == null)
        {
            return;
        }
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private static Thread pump(InputStream stream, Consumer<String> sink)
    {
        Thread thread = new Thread(() ->
        {
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8))
            {
                char[] buffer = new char[CHUNK];
                boolean afterReturn = false;
                int count;
                while ((count = reader.read(buffer)) > 0)
                {
                    int start = afterReturn && buffer[0] == '\n' ? 1 : 0;
                    afterReturn = buffer[count - 1] == '\r';
                    sink.accept(new String(buffer, start, count - start).replace("\r\n", "\n").replace('\r', '\n'));
                }
            }
            catch (IOException ignored)
            {
            }
        }, "jstudio-run-output");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void awaitEnd(Thread pump)
    {
        try
        {
            pump.join(TimeUnit.SECONDS.toMillis(SECONDS_TO_END));
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
    }

    private static String javaBinary(File javaHome)
    {
        File home = (javaHome != null && javaHome.isDirectory()) ? javaHome : new File(System.getProperty("java.home"));
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        return new File(home, "bin" + File.separator + (windows ? "java.exe" : "java")).getAbsolutePath();
    }
}
