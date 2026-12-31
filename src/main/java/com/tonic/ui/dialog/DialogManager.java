package com.tonic.ui.dialog;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectChange;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.ui.JStudio;
import com.tonic.ui.MainFrame;
import com.tonic.ui.analysis.AnalysisPanel;
import com.tonic.ui.analysis.SimulationPanel;
import com.tonic.ui.deadcode.RemoveDeadCodeDialog;
import com.tonic.ui.deobfuscation.DeobfuscationPanel;
import com.tonic.ui.editor.EditorPanel;
import com.tonic.ui.script.ScriptEditorDialog;
import com.tonic.ui.transform.SsaTransform;
import com.tonic.ui.transform.TransformPanel;
import com.tonic.ui.vm.VMConsolePanel;
import com.tonic.ui.vm.heap.HeapForensicsPanel;
import com.tonic.util.Settings;

import javax.swing.JOptionPane;
import java.awt.Dimension;

/** The dialogs of the main window. Each is made when it is first opened; those about the project last as long as it is open. */
public final class DialogManager
{
    private static final int LONGEST_SEARCH = 100;

    private final MainFrame mainFrame;
    private final EditorPanel editorPanel;
    private final ToolDialog<AnalysisPanel> analysis;
    private final ToolDialog<TransformPanel> transform;
    private final ToolDialog<DeobfuscationPanel> deobfuscation;
    private final ToolDialog<VMConsolePanel> vmConsole;
    private final ToolDialog<HeapForensicsPanel> heapForensics;
    private ScriptEditorDialog scriptEditor;
    private FindInFilesDialog findInFiles;
    private RemoveDeadCodeDialog removeDeadCode;

    /**
     * Creates the manager; no dialog is made yet.
     *
     * @param mainFrame the window the dialogs belong to
     */
    public DialogManager(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
        this.editorPanel = mainFrame.getEditorPanel();
        analysis = new ToolDialog<>(mainFrame, "Analysis", new Dimension(900, 600), () -> new AnalysisPanel(project(), new FrontOfEditor()));
        transform = new ToolDialog<>(mainFrame, "SSA Transforms", new Dimension(800, 500), () -> new TransformPanel(project()));
        deobfuscation = new ToolDialog<>(mainFrame, "String Deobfuscation", new Dimension(1000, 700), () -> new DeobfuscationPanel(project()));
        vmConsole = new ToolDialog<>(mainFrame, "VM Console", new Dimension(800, 500), VMConsolePanel::new);
        heapForensics = new ToolDialog<>(mainFrame, "Heap Forensics", new Dimension(1200, 800), HeapForensicsPanel::new);
    }

    private static ProjectModel project()
    {
        return ProjectService.getInstance().getCurrentProject();
    }

    /**
     * Closes the dialogs that work on the project that was open and gives the script editor the one that is open now.
     *
     * @param project the project, or null when none is open
     */
    public void projectReplaced(ProjectModel project)
    {
        analysis.close();
        transform.close();
        deobfuscation.close();
        if (findInFiles != null)
        {
            findInFiles.dispose();
            findInFiles = null;
        }
        if (removeDeadCode != null)
        {
            removeDeadCode.dispose();
            removeDeadCode = null;
        }
        if (scriptEditor != null)
        {
            scriptEditor.getEditorPanel().setProject(project);
        }
    }

    /**
     * Offers the classes there are now in the script editor.
     *
     * @param project the changed project
     * @param change what was changed
     */
    public void showChange(ProjectModel project, ProjectChange change)
    {
        if (scriptEditor != null && !(change.getAddedClasses().isEmpty() && change.getRemovedClasses().isEmpty() && change.getRenames().isEmpty()))
        {
            scriptEditor.getEditorPanel().setProject(project);
        }
    }

    /** Opens the analysis of the project as it was left. */
    public void showAnalysis()
    {
        analysis.open();
    }

    /** Opens the search for similar methods. */
    public void showSimilarityAnalysis()
    {
        analysis.open().showSimilarity();
    }

    /** Opens the search in the bytecode. */
    public void showSearchAnalysis()
    {
        analysis.open().showSearch();
    }

    /** Opens the list of strings. */
    public void showStringsAnalysis()
    {
        analysis.open().showStrings();
    }

    /** Simulates the method at the caret, or the class in front when there is none. */
    public void runCodeAnalysis()
    {
        AnalysisPanel panel = analysis.open();
        panel.showSimulation();
        MethodEntryModel method = editorPanel.getCurrentMethod();
        if (method != null)
        {
            panel.getSimulationPanel().analyzeMethod(method);
        }
        else
        {
            panel.getSimulationPanel().analyzeClass(editorPanel.getCurrentClass());
        }
    }

    /** Opens the transforms, for the class in front if there is one. */
    public void showTransformDialog()
    {
        openTransforms();
    }

    /**
     * Opens the transforms with only one of them ticked, ready to preview and apply.
     *
     * @param wanted the transform
     */
    public void showTransform(SsaTransform wanted)
    {
        openTransforms().selectOnly(wanted);
    }

    private TransformPanel openTransforms()
    {
        TransformPanel panel = transform.open();
        ClassEntryModel current = editorPanel.getCurrentClass();
        if (current != null)
        {
            panel.setClass(current);
        }
        return panel;
    }

    /** Opens the search for dead code. */
    public void showRemoveDeadCodeDialog()
    {
        if (removeDeadCode == null)
        {
            removeDeadCode = new RemoveDeadCodeDialog(mainFrame);
        }
        removeDeadCode.setVisible(true);
        removeDeadCode.toFront();
    }

    /** Opens the script editor on the class and method in front, if there are any. */
    public void showScriptEditor()
    {
        if (scriptEditor == null)
        {
            scriptEditor = new ScriptEditorDialog(mainFrame);
        }
        scriptEditor.getEditorPanel().setProject(project());
        ClassEntryModel current = editorPanel.getCurrentClass();
        if (current != null)
        {
            scriptEditor.getEditorPanel().chooseTarget(current, editorPanel.getCurrentMethod());
        }
        scriptEditor.setVisible(true);
        scriptEditor.toFront();
    }

    /**
     * Opens the script editor on a script that was just written.
     *
     * @param name the script's name
     */
    public void showScript(String name)
    {
        showScriptEditor();
        scriptEditor.getEditorPanel().reload(name);
    }

    /** @return whether no script is typed and not saved, or the user let it go */
    public boolean confirmsLeavingScripts()
    {
        return scriptEditor == null || scriptEditor.getEditorPanel().confirmsLeaving();
    }

    /** Opens the search for encrypted strings. */
    public void showDeobfuscationPanel()
    {
        deobfuscation.open();
    }

    /** Opens the dialog that gives classes and members readable names. */
    public void showDeobfuscateNames()
    {
        new DeobfuscateNamesDialog(mainFrame).setVisible(true);
    }

    /** Opens the search through the source of every class, for what is selected in the editor when that is short. */
    public void showFindInProjectDialog()
    {
        if (findInFiles == null)
        {
            findInFiles = new FindInFilesDialog(mainFrame, project());
        }
        String selected = editorPanel.getSelectedText();
        if (selected != null && !selected.isBlank() && selected.length() < LONGEST_SEARCH)
        {
            findInFiles.showDialog(selected.trim());
        }
        else
        {
            findInFiles.showDialog();
        }
    }

    /** Opens the preferences. */
    public void showPreferencesDialog()
    {
        PreferencesDialog preferences = new PreferencesDialog(mainFrame);
        preferences.setOnApply(() -> editorPanel.setFontSize(Settings.getInstance().getFontSize()));
        preferences.setVisible(true);
    }

    /** Shows the libraries classes are looked up in that the project does not have itself. */
    public void showLibraries()
    {
        new LibrariesDialog(mainFrame, project()).setVisible(true);
    }

    /** Opens the console of the bytecode VM. */
    public void showVMConsole()
    {
        vmConsole.open().focusInput();
    }

    /** Opens the view of what a method allocates. */
    public void showHeapForensics()
    {
        heapForensics.open();
    }

    /** Says what this program is. */
    public void showAbout()
    {
        JOptionPane.showMessageDialog(mainFrame, JStudio.APP_NAME + " " + JStudio.APP_VERSION + "\n\nReverse engineering and analysis of Java programs.", "About " + JStudio.APP_NAME, JOptionPane.INFORMATION_MESSAGE);
    }

    private final class FrontOfEditor implements SimulationPanel.EditorSelection
    {
        @Override
        public MethodEntryModel currentMethod()
        {
            return editorPanel.getCurrentMethod();
        }

        @Override
        public ClassEntryModel currentClass()
        {
            return editorPanel.getCurrentClass();
        }
    }
}
