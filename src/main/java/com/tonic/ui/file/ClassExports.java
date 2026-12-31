package com.tonic.ui.file;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.service.run.ProjectFolderExporter;
import com.tonic.service.run.ProjectJarExporter;
import com.tonic.service.run.SourceExporter;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.util.Failures;
import com.tonic.util.SafeFiles;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.function.Supplier;

/** Exports classes of the open project to files the user picks. */
public final class ClassExports
{

    private final MainFrame mainFrame;

    /**
     * Creates the exports of a main window.
     *
     * @param mainFrame the window to ask and report in
     */
    public ClassExports(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
    }

    /** Exports the class of the front editor tab as a class file. */
    public void exportCurrentClass()
    {
        exportClass(mainFrame.getEditorPanel().getCurrentClass());
    }

    /**
     * Exports a class as a class file.
     *
     * @param entry the class
     */
    public void exportClass(ClassEntryModel entry)
    {
        File file = FileDialogs.save(mainFrame, "Export Class", entry.getSimpleName() + ".class", "Class files", "class");
        if (file != null)
        {
            run("Exporting " + entry.getSimpleName(), () ->
            {
                byte[] bytes = entry.getClassFile().write();
                SafeFiles.write(file.toPath(), out -> out.write(bytes));
                return "Exported " + entry.getClassName() + " to " + file.getPath();
            });
        }
    }

    /** Exports every class of the project as class files, laid out by package in a folder. */
    public void exportAllClasses()
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project.getClassCount() == 0)
        {
            mainFrame.showWarning("There are no classes to export.");
            return;
        }
        File folder = FileDialogs.directory(mainFrame, "Export Classes to Folder", null);
        if (folder != null)
        {
            BackgroundTask.startCancellable("Exporting classes", progress -> writeClasses(project, folder, progress), this::report, failure -> mainFrame.showError("Export failed: " + Failures.describe(failure)));
        }
    }

    private String writeClasses(ProjectModel project, File folder, ProjectService.ProgressCallback progress)
    {
        Map<String, String> failures = ProjectFolderExporter.export(project, folder, progress);
        failures.forEach((className, reason) -> mainFrame.getConsolePanel().logError("Failed to export " + className + ": " + reason));
        int written = project.getUserClasses().size() - failures.size();
        return "Exported " + written + " classes to " + folder.getPath() + (failures.isEmpty() ? "" : ". " + failures.size() + " could not be written; the console names them.");
    }

    /** Exports the source of every class of the project, laid out by package in a folder. */
    public void exportSourcesToFolder()
    {
        exportSources(() -> FileDialogs.directory(mainFrame, "Export Sources to Folder", null));
    }

    /** Exports the source of every class of the project as a zip. */
    public void exportSourcesAsZip()
    {
        exportSources(() -> FileDialogs.save(mainFrame, "Export Sources as Zip", "sources.zip", "Zip files", "zip"));
    }

    private void exportSources(Supplier<File> choice)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project.getClassCount() == 0)
        {
            mainFrame.showWarning("There are no classes to export.");
            return;
        }
        File target = choice.get();
        if (target != null)
        {
            BackgroundTask.startCancellable("Exporting sources", progress -> writeSources(project, target, progress), this::report, failure -> mainFrame.showError("Export failed: " + Failures.describe(failure)));
        }
    }

    private String writeSources(ProjectModel project, File target, ProjectService.ProgressCallback progress) throws IOException
    {
        SourceExporter.Outcome outcome = SourceExporter.export(project.getUserClasses(), target, progress);
        Map<String, String> failures = outcome.getFailures();
        failures.forEach((className, reason) -> mainFrame.getConsolePanel().logError("Failed to export " + className + ": " + reason));
        return "Exported " + outcome.getWritten() + " source files to " + target.getPath() + (failures.isEmpty() ? "" : ". " + failures.size() + " could not be written; the console names them.");
    }

    /** Exports the project's classes and resources as a jar. */
    public void exportAsJar()
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project.getClassCount() == 0 && project.getResourceCount() == 0)
        {
            mainFrame.showWarning("There are no classes or resources to export.");
            return;
        }
        File jar = FileDialogs.save(mainFrame, "Export as Jar", "output.jar", "Jars", "jar");
        if (jar != null)
        {
            run("Exporting " + jar.getName(), () ->
            {
                ProjectJarExporter.export(project, jar);
                String signature = ProjectJarExporter.leavesOutSignature(project) ? ". The jar's signature was left out, because it only holds for the original classes." : "";
                return "Exported " + project.getClassCount() + " classes and " + project.getResourceCount() + " resources to " + jar.getPath() + signature;
            });
        }
    }

    private void run(String title, Export export)
    {
        BackgroundTask.start(title, progress -> export.write(), this::report, failure -> mainFrame.showError("Export failed: " + Failures.describe(failure)));
    }

    private void report(String outcome)
    {
        mainFrame.getConsolePanel().log(outcome);
        mainFrame.showInfo(outcome);
    }

    @FunctionalInterface
    private interface Export
    {
        String write() throws IOException;
    }
}
