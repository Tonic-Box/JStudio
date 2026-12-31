package com.tonic.ui.dialog;

import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.service.LogLevel;
import com.tonic.service.MissingClassesException;
import com.tonic.service.ProjectService;
import com.tonic.service.mapping.MappingFile;
import com.tonic.service.mapping.MappingFormat;
import com.tonic.service.mapping.MappingImport;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.ui.file.FileDialogs;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.MissingClassPolicy;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Takes names from mapping files and writes the project's own renames to them. */
public final class MappingActions
{

    private static final String IMPORT = "Import Mappings";
    private static final String EXPORT = "Export Mappings";
    private static final int SHOWN_REASONS = 200;

    private final MainFrame mainFrame;

    /**
     * Creates the actions of a main window.
     *
     * @param mainFrame the window to ask and report in
     */
    public MappingActions(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
    }

    /** Writes what was renamed since the project was opened from its jar to a mapping file. */
    public void exportMappings()
    {
        Renames renames = ProjectService.getInstance().getCurrentProject().getRenames();
        if (renames.isEmpty())
        {
            mainFrame.showInfo("Nothing in this project was renamed.");
            return;
        }

        Object[] formats = Arrays.stream(MappingFormat.values()).map(MappingFormat::getTitle).toArray();
        int choice = JOptionPane.showOptionDialog(mainFrame, "Write " + count(renames) + " in which format?", EXPORT, JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, formats, formats[0]);
        if (choice < 0)
        {
            return;
        }
        MappingFormat format = MappingFormat.values()[choice];
        File file = FileDialogs.save(mainFrame, EXPORT, "mappings." + format.getExtension(), format.getTitle() + " files", format.getExtension());
        if (file != null)
        {
            BackgroundTask.start("Exporting mappings", progress ->
            {
                format.write(renames, file);
                return "Exported " + count(renames) + " to " + file.getPath();
            }, this::report, failure -> mainFrame.showError("Export failed: " + Failures.describe(failure)));
        }
    }

    /** Asks for a mapping file and which of its names the project has and is to be given. */
    public void importMappings()
    {
        File file = FileDialogs.open(mainFrame, IMPORT, "Mapping files", "txt", "map", "tiny", "srg");
        if (file != null)
        {
            ProjectModel project = ProjectService.getInstance().getCurrentProject();
            BackgroundTask.start("Reading " + file.getName(), progress -> MappingFormat.read(file), mappings -> askNames(project, mappings), failure -> mainFrame.showError("The mappings could not be read: " + Failures.describe(failure)));
        }
    }

    private void askNames(ProjectModel project, MappingFile mappings)
    {
        List<String> namespaces = mappings.getNamespaces();
        JComboBox<String> from = new JComboBox<>(namespaces.toArray(new String[0]));
        JComboBox<String> to = new JComboBox<>(namespaces.toArray(new String[0]));
        JLabel known = new JLabel();
        ActionListener count = e -> known.setText("The project has " + mappings.countClasses((String) from.getSelectedItem(), project::isUserClass) + " of the " + mappings.getClassCount() + " classes under these names.");
        from.addActionListener(count);

        String current = namespaces.stream().max(Comparator.comparingInt(namespace -> mappings.countClasses(namespace, project::isUserClass))).orElseThrow();
        from.setSelectedItem(current);
        to.setSelectedIndex(current.equals(namespaces.get(namespaces.size() - 1)) ? 0 : namespaces.size() - 1);
        Object[] message = {"Names the project has now:", from, known, " ", "Names to give:", to};
        if (JOptionPane.showConfirmDialog(mainFrame, message, IMPORT, JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION)
        {
            Renames wanted = mappings.between((String) from.getSelectedItem(), (String) to.getSelectedItem());
            rename(project, wanted, MissingClassPolicy.FAIL);
        }
    }

    private void rename(ProjectModel project, Renames wanted, MissingClassPolicy missing)
    {
        BackgroundTask.start("Importing mappings", progress -> MappingImport.apply(mainFrame, project, wanted, missing), this::report, failure ->
        {
            if (failure instanceof MissingClassesException)
            {
                MissingClassesPrompt.ask(mainFrame, project, (MissingClassesException) failure, policy -> rename(project, wanted, policy));
                return;
            }
            BackgroundEdit.showFailure(mainFrame, IMPORT, failure);
        });
    }

    private void report(MappingImport.Outcome outcome)
    {
        List<String> reasons = outcome.getRenames().getReasons();
        reasons.stream().limit(SHOWN_REASONS).forEach(reason -> mainFrame.getConsolePanel().log(LogLevel.WARN, reason));
        if (reasons.size() > SHOWN_REASONS)
        {
            mainFrame.getConsolePanel().log(LogLevel.WARN, "... and " + (reasons.size() - SHOWN_REASONS) + " more reasons");
        }

        String absent = outcome.getAbsent() == 0 ? "" : "\n" + count(outcome.getAbsent(), "entry is", "entries are") + " about something the project does not have.";
        String leftOut = outcome.getRenames().getLeftOut() == 0 ? "" : "\n" + count(outcome.getRenames().getLeftOut(), "name", "names") + " could not be given; the console tells why.";
        report("Renamed " + count(outcome.getRenames().getRenames()) + "." + absent + leftOut);
    }

    private void report(String outcome)
    {
        mainFrame.getConsolePanel().log(outcome);
        mainFrame.showInfo(outcome);
    }

    private static String count(Renames renames)
    {
        return count(renames.getClasses().size(), "class", "classes") + " and " + count(renames.getMembers().size(), "method or field", "methods and fields");
    }

    private static String count(int number, String one, String several)
    {
        return number + " " + (number == 1 ? one : several);
    }
}
