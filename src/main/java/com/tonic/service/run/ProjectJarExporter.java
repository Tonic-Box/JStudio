package com.tonic.service.run;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.util.SafeFiles;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;

/** Writes a project's current in-memory classes and resources to a jar; shared by Export as JAR and Run so both reflect edits. */
public final class ProjectJarExporter
{

    private static final Pattern SIGNATURE = Pattern.compile("META-INF/(SIG-[^/]*|[^/]*\\.(SF|RSA|DSA|EC))", Pattern.CASE_INSENSITIVE);

    private ProjectJarExporter()
    {
    }

    /**
     * Writes the project's user classes and resources to a jar, each where it was read from, keeping its manifest or writing a minimal one. A signature is left out. A jar that exists is left as it was when that fails.
     *
     * @param project the project to export
     * @param output the jar file to write
     * @throws IOException if the jar cannot be written
     */
    public static void export(ProjectModel project, File output) throws IOException
    {
        export(project, output, project::entryPathOf);
    }

    /**
     * Writes the project to a jar as {@code export} does, but with every class where a JVM looks for it, also those an application's own launcher finds elsewhere.
     *
     * @param project the project to run
     * @param output the jar file to write
     * @throws IOException if the jar cannot be written
     */
    static void exportToRun(ProjectModel project, File output) throws IOException
    {
        export(project, output, className -> className + ".class");
    }

    /**
     * Reports whether a jar of the project lacks the signature the project was read with, which would only hold for the original classes.
     *
     * @param project the project
     * @return true if there is a signature that exports leave out
     */
    public static boolean leavesOutSignature(ProjectModel project)
    {
        return project.getAllResources().stream().anyMatch(resource -> SIGNATURE.matcher(resource.getPath()).matches());
    }

    private static void export(ProjectModel project, File output, UnaryOperator<String> pathOf) throws IOException
    {
        SafeFiles.write(output.toPath(), out ->
        {
            try (JarOutputStream jar = new JarOutputStream(out))
            {
                write(project, new Entries(jar), pathOf);
            }
        });
    }

    private static void write(ProjectModel project, Entries entries, UnaryOperator<String> pathOf) throws IOException
    {
        ResourceEntryModel manifest = project.getResource(JarFile.MANIFEST_NAME);
        entries.add(JarFile.MANIFEST_NAME, manifest != null ? manifest.getData() : "Manifest-Version: 1.0\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        for (ClassEntryModel entry : project.getUserClasses())
        {
            entries.add(pathOf.apply(entry.getClassName()), entry.getClassFile().write());
        }
        for (ResourceEntryModel resource : project.getAllResources())
        {
            if (!SIGNATURE.matcher(resource.getPath()).matches())
            {
                entries.add(resource.getPath(), resource.getData());
            }
        }
    }

    /** The entries of a jar being written, of which the first with a path counts. Folders have entries of their own, which some libraries look for packages by. */
    private static final class Entries
    {

        private final JarOutputStream jar;
        private final Set<String> written = new HashSet<>();

        private Entries(JarOutputStream jar)
        {
            this.jar = jar;
        }

        private void add(String path, byte[] data) throws IOException
        {
            if (!written.add(path))
            {
                return;
            }
            for (int slash = path.indexOf('/'); slash >= 0; slash = path.indexOf('/', slash + 1))
            {
                String folder = path.substring(0, slash + 1);
                if (written.add(folder))
                {
                    jar.putNextEntry(new JarEntry(folder));
                    jar.closeEntry();
                }
            }
            jar.putNextEntry(entryFor(path, data));
            jar.write(data);
            jar.closeEntry();
        }

        /** Jars inside a jar are not compressed again, because launchers that load classes from them there cannot read them then. */
        private static JarEntry entryFor(String path, byte[] data)
        {
            JarEntry entry = new JarEntry(path);
            if (path.toLowerCase(Locale.ROOT).endsWith(".jar"))
            {
                CRC32 checksum = new CRC32();
                checksum.update(data);
                entry.setMethod(ZipEntry.STORED);
                entry.setSize(data.length);
                entry.setCrc(checksum.getValue());
            }
            return entry;
        }
    }
}
