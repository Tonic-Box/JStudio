package com.tonic.service.run;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassSource;
import com.tonic.service.ClassSources;
import com.tonic.service.ProjectService;
import com.tonic.util.AccessFlags;
import com.tonic.util.Failures;
import com.tonic.util.Parallel;
import com.tonic.util.SafeFiles;
import com.tonic.yabr.analysis.source.classfile.NestedClasses;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Writes the source of classes to files, laid out by package in a folder or a zip. */
public final class SourceExporter
{

    private static final String ZIP = ".zip";
    private static final String JAVA = ".java";

    private final Map<String, ClassEntryModel> classes = new LinkedHashMap<>();
    private final Target target;
    private final ProjectService.ProgressCallback progress;
    private final Set<String> written = ConcurrentHashMap.newKeySet();
    private final Map<String, String> failures = new TreeMap<>();
    private int done;

    private SourceExporter(Collection<ClassEntryModel> classes, Target target, ProjectService.ProgressCallback progress)
    {
        classes.forEach(entry -> this.classes.put(entry.getClassName(), entry));
        this.target = target;
        this.progress = progress;
    }

    /**
     * Writes the source of classes. A class declared inside another of them is in the source of that one, and what the compiler made for itself is left out. A class that cannot be written does not stop the others.
     *
     * @param classes the classes, all of one project
     * @param target the zip to write if it is named like one, else the folder, created if missing
     * @param progress told about each file, and asked whether to stop
     * @return how many files were written, and why others were not
     * @throws IOException if the zip cannot be written, in which case one that exists is left as it was
     * @throws CancellationException if it was cancelled
     */
    public static Outcome export(Collection<ClassEntryModel> classes, File target, ProjectService.ProgressCallback progress) throws IOException
    {
        if (target.isDirectory() || !target.getName().toLowerCase(Locale.ROOT).endsWith(ZIP))
        {
            ExportFolder folder = new ExportFolder(target);
            return new SourceExporter(classes, (className, source) -> folder.write(className, JAVA, source), progress).run();
        }

        Outcome[] outcome = new Outcome[1];
        try
        {
            SafeFiles.write(target.toPath(), out ->
            {
                try (ZipOutputStream zip = new ZipOutputStream(out))
                {
                    outcome[0] = new SourceExporter(classes, (className, source) -> add(zip, className, source), progress).run();
                }
            });
        }
        catch (UncheckedIOException e)
        {
            throw e.getCause();
        }
        return outcome[0];
    }

    private static void add(ZipOutputStream zip, String className, byte[] source) throws IOException
    {
        if (List.of(className.split("[/\\\\]")).contains(".."))
        {
            throw new IOException("its name leads out of the zip");
        }
        synchronized (zip)
        {
            try
            {
                zip.putNextEntry(new ZipEntry(className + JAVA));
                zip.write(source);
                zip.closeEntry();
            }
            catch (IOException e)
            {
                throw new UncheckedIOException(e);
            }
        }
    }

    private Outcome run()
    {
        write(classes.values().stream().filter(Predicate.not(this::isInsideAnother)).collect(Collectors.toList()));
        write(classes.values().stream().filter(this::isInsideAnother).filter(entry -> !written.contains(entry.getClassName()) && !AccessFlags.isSynthetic(entry.getClassFile().getAccess())).collect(Collectors.toList()));
        return new Outcome(done - failures.size(), failures);
    }

    private boolean isInsideAnother(ClassEntryModel entry)
    {
        String outermost = NestedClasses.of(entry.getClassFile().getClassPool()).topLevelOf(entry.getClassFile()).getClassName();
        return !outermost.equals(entry.getClassName()) && classes.containsKey(outermost);
    }

    private void write(List<ClassEntryModel> entries)
    {
        int total = done + entries.size();
        Parallel.forEach(entries, progress::isCancelled, entry ->
        {
            String failure = write(entry);
            synchronized (this)
            {
                if (failure != null)
                {
                    failures.put(entry.getClassName(), failure);
                }
                progress.onProgress(++done, total, "Exporting " + entry.getSimpleName());
            }
        });
    }

    private String write(ClassEntryModel entry)
    {
        try
        {
            ClassSource source = ClassSources.of(entry, progress::isCancelled);
            target.write(entry.getClassName(), source.getText().getBytes(StandardCharsets.UTF_8));
            written.addAll(source.getLines().getNestedClassNames());
            return null;
        }
        catch (CancellationException | UncheckedIOException e)
        {
            throw e;
        }
        catch (IOException | RuntimeException e)
        {
            return Failures.describe(e);
        }
    }

    private interface Target
    {
        void write(String className, byte[] source) throws IOException;
    }

    /** What an export of sources came to. */
    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Outcome
    {

        /** How many files were written. */
        private final int written;

        /** Why classes could not be written, by internal class name. */
        private final Map<String, String> failures;
    }
}
