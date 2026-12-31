package com.tonic.ui.navigator;

import com.tonic.ui.file.ProjectLifecycle;
import com.tonic.event.EventBus;
import com.tonic.event.events.ClassSelectedEvent;
import com.tonic.event.events.ResourceSelectedEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.model.Snapshot;
import com.tonic.service.ClassCreationService;
import com.tonic.service.ClassCreationService.ClassCreationParams;
import com.tonic.service.OpenedProject;
import com.tonic.service.ProjectService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.ui.dialog.NewClassDialog;
import com.tonic.ui.file.FileDialogs;
import com.tonic.ui.vm.testgen.FuzzTestGeneratorDialog;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.util.Set;
import java.io.File;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

final class NavigatorActions
{

    private final JComponent parent;
    private final MainFrame mainFrame;
    private final Consumer<String> selectClass;

    NavigatorActions(JComponent parent, MainFrame mainFrame, Consumer<String> selectClass)
    {
        this.parent = parent;
        this.mainFrame = mainFrame;
        this.selectClass = selectClass;
    }

    void showNewClassDialog(String packageName)
    {
        ProjectModel existingProject = ProjectService.getInstance().getCurrentProject();

        String internalPackageName = packageName.replace('.', '/');
        NewClassDialog dialog = new NewClassDialog(SwingUtilities.getWindowAncestor(parent), internalPackageName);
        dialog.setVisible(true);

        if (!dialog.isConfirmed())
        {
            return;
        }

        ClassCreationParams params = dialog.getCreationParams();

        if (existingProject == null)
        {
            mainFrame.getProjectLifecycle().show(OpenedProject.of(ProjectService.getInstance().newProject("Untitled")), () -> addClass(params));
        }
        else
        {
            addClass(params);
        }
    }

    private void addClass(ClassCreationParams params)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        BackgroundEdit.start(parent, project, "Add new class", Snapshot.Trigger.ADD, edited -> edited.addClass(ClassCreationService.getInstance().createClass(params)), entry ->
        {
            selectClass.accept(entry.getClassName());
            EventBus.getInstance().post(new ClassSelectedEvent(this, entry));
        });
    }

    void showNewResourceFileDialog(String folderPath)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null)
        {
            JOptionPane.showMessageDialog(parent, "No project loaded", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String filename = JOptionPane.showInputDialog(parent, "Enter filename (with extension):", "New Resource File", JOptionPane.PLAIN_MESSAGE);

        if (filename == null || filename.trim().isEmpty())
        {
            return;
        }

        filename = filename.trim();
        if (!isValidFilename(filename))
        {
            JOptionPane.showMessageDialog(parent, "Invalid filename", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String path = folderPath.isEmpty() ? filename : folderPath + "/" + filename;

        if (project.getResource(path) != null)
        {
            JOptionPane.showMessageDialog(parent, "A resource with this name already exists", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        ResourceEntryModel resource = new ResourceEntryModel(path, new byte[0]);
        BackgroundEdit.start(parent, project, "Add " + filename, Snapshot.Trigger.ADD, edited ->
        {
            edited.addResource(resource);
            return resource;
        }, added -> EventBus.getInstance().post(new ResourceSelectedEvent(this, added)));
    }

    void showImportResourceDialog(String folderPath)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null)
        {
            JOptionPane.showMessageDialog(parent, "No project loaded", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        Map<String, File> imports = new LinkedHashMap<>();
        for (File file : FileDialogs.openSeveral(parent, "Import Resource Files", false, null))
        {
            String path = folderPath.isEmpty() ? file.getName() : folderPath + "/" + file.getName();
            if (project.getResource(path) == null || JOptionPane.showConfirmDialog(parent, "Resource '" + path + "' already exists. Overwrite?", "Confirm Overwrite", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
            {
                imports.put(path, file);
            }
        }
        if (imports.isEmpty())
        {
            return;
        }

        BackgroundEdit.start(parent, project, "Import resources", Snapshot.Trigger.ADD, edited ->
        {
            for (Map.Entry<String, File> entry : imports.entrySet())
            {
                edited.addResource(new ResourceEntryModel(entry.getKey(), Files.readAllBytes(entry.getValue().toPath())));
            }
            return imports.size();
        }, count -> mainFrame.getStatusBar().setMessage("Imported " + count + (count == 1 ? " file" : " files")));
    }

    boolean isValidFilename(String filename)
    {
        if (filename == null || filename.isEmpty())
        {
            return false;
        }
        String invalidChars = "<>:\"/\\|?*";
        for (char c : invalidChars.toCharArray())
        {
            if (filename.indexOf(c) >= 0)
            {
                return false;
            }
        }
        return !filename.equals(".") && !filename.equals("..");
    }

    void deleteClass(ClassEntryModel classEntry)
    {
        String className = classEntry.getClassName();
        String displayName = className.replace('/', '.');
        if (confirmsDeleting("class '" + displayName + "'") && ProjectLifecycle.confirmsRemoving(mainFrame, Set.of(className)))
        {
            BackgroundEdit.start(parent, ProjectService.getInstance().getCurrentProject(), "Delete class " + displayName, Snapshot.Trigger.DELETE, edited -> edited.removeClass(className), removed -> mainFrame.getStatusBar().setMessage("Deleted " + displayName));
        }
    }

    void deleteResource(ResourceEntryModel resource)
    {
        String path = resource.getPath();
        if (confirmsDeleting("resource '" + path + "'"))
        {
            BackgroundEdit.start(parent, ProjectService.getInstance().getCurrentProject(), "Delete resource " + path, Snapshot.Trigger.DELETE, edited -> edited.removeResource(path), removed -> mainFrame.getStatusBar().setMessage("Deleted " + path));
        }
    }

    private boolean confirmsDeleting(String what)
    {
        return JOptionPane.showConfirmDialog(parent, "Delete " + what + "?\n\nLocal History keeps it as it is now.", "Confirm Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    void openFuzzTestDialog(MethodEntryModel method)
    {
        FuzzTestGeneratorDialog dialog = new FuzzTestGeneratorDialog(SwingUtilities.getWindowAncestor(parent));
        dialog.setMethod(method.getMethodEntry());
        dialog.setVisible(true);
    }
}
