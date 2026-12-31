package com.tonic.ui.script;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.script.run.ScriptLanguage;
import com.tonic.script.run.ScriptLaunch;
import com.tonic.script.run.ScriptTarget;
import com.tonic.script.store.Script;
import com.tonic.script.store.ScriptStore;
import com.tonic.service.ProjectService;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.bottom.ScriptConsolePanel;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.WrapLayout;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.editor.source.JavaEditorFactory;
import com.tonic.ui.file.FileDialogs;
import com.tonic.service.live.LiveAttachService;
import com.tonic.ui.theme.Icons;
import com.tonic.util.Failures;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.RTextScrollPane;

/** The script editor: the scripts that come with JStudio and the user's own, the source of the open one, what it is run on and what it writes. */
public final class ScriptEditorPanel extends ThemedJPanel
{

    private final DefaultListModel<Script> scripts = new DefaultListModel<>();
    private final JList<Script> scriptList = new JList<>(scripts);
    private final transient List<Script> examples = ScriptExamples.load();
    private final JComboBox<ScriptLanguage> languageChoice = new JComboBox<>(ScriptLanguage.values());
    private final ScriptTargetPicker targetPicker = new ScriptTargetPicker();
    private final RSyntaxTextArea editor = JavaEditorFactory.createEditor(true);
    private final RTextScrollPane editorScroll = JavaEditorFactory.createScrollPane(editor);
    private final ScriptConsolePanel console = new ScriptConsolePanel();
    private final JButton runButton = new JButton("Run", Icons.getIcon("play"));
    private transient Script open;
    private ScriptHelpDialog help;

    /** Creates the editor with a new script in it. */
    public ScriptEditorPanel()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());

        JSplitPane editorAndConsole = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editorScroll, console);
        editorAndConsole.setDividerLocation(400);
        editorAndConsole.setResizeWeight(0.7);
        JSplitPane all = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, createLibrary(), editorAndConsole);
        all.setDividerLocation(220);
        add(createToolbar(), BorderLayout.NORTH);
        add(all, BorderLayout.CENTER);

        registerKeyboardAction(event -> save(), KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK), JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        registerKeyboardAction(event -> run(), KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        examples.forEach(scripts::addElement);
        add(ScriptExamples.template(ScriptLanguage.JSTUDIO));
        reload(null);
    }

    private JComponent createLibrary()
    {
        scriptList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        scriptList.setCellRenderer(new ScriptRenderer());
        scriptList.addListSelectionListener(event ->
        {
            Script selected = scriptList.getSelectedValue();
            if (selected != null && selected != open)
            {
                show(selected);
            }
        });
        JButton newButton = new JButton("New Script");
        newButton.addActionListener(event -> add(ScriptExamples.template((ScriptLanguage) languageChoice.getSelectedItem())));

        ThemedJPanel library = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        library.add(new ThemedJScrollPane(scriptList), BorderLayout.CENTER);
        library.add(newButton, BorderLayout.SOUTH);
        return library;
    }

    private JComponent createToolbar()
    {
        languageChoice.addActionListener(event -> chooseLanguage((ScriptLanguage) languageChoice.getSelectedItem()));
        runButton.setToolTipText("Run the script (Ctrl+Enter)");
        runButton.addActionListener(event -> run());

        ThemedJPanel buttons = new ThemedJPanel(BackgroundStyle.SECONDARY, new WrapLayout(FlowLayout.LEFT, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY));
        buttons.add(runButton);
        addButton(buttons, "Save", "save", "Save the script with your scripts, or in the file it was opened from (Ctrl+S)", this::save);
        addButton(buttons, "Save As...", "save", "Save the script in another file", this::saveAs);
        addButton(buttons, "Open...", "folder", "Open a script from a file", this::openFile);
        addButton(buttons, "Help", "info", "What scripts can do", this::showHelp);
        buttons.add(new JLabel("Language:"));
        buttons.add(languageChoice);

        ThemedJPanel toolbar = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        toolbar.add(buttons, BorderLayout.NORTH);
        toolbar.add(targetPicker, BorderLayout.CENTER);
        return toolbar;
    }

    private static void addButton(JComponent bar, String text, String icon, String tooltip, Runnable action)
    {
        JButton button = new JButton(text, Icons.getIcon(icon));
        button.setToolTipText(tooltip);
        button.addActionListener(event -> action.run());
        bar.add(button);
    }

    private void showHelp()
    {
        if (help == null)
        {
            help = new ScriptHelpDialog(SwingUtilities.getWindowAncestor(this));
        }
        help.setVisible(true);
        help.toFront();
    }

    private void add(Script script)
    {
        scripts.addElement(script);
        show(script);
    }

    private void show(Script script)
    {
        keepTyped();
        open = script;
        languageChoice.setSelectedItem(script.getLanguage());
        showSource();
        scriptList.setSelectedValue(script, true);
    }

    private void showSource()
    {
        editor.setSyntaxEditingStyle(ScriptSyntax.styleOf(open.getLanguage()));
        editor.setText(open.getContent());
        editor.setCaretPosition(0);
        editor.discardAllEdits();
    }

    private void keepTyped()
    {
        if (open != null)
        {
            open.setContent(editor.getText());
            scriptList.repaint();
        }
    }

    private void chooseLanguage(ScriptLanguage language)
    {
        if (open == null || open.getLanguage() == language)
        {
            return;
        }
        keepTyped();
        if (!open.isModified() && open.getFile() == null && !examples.contains(open))
        {
            Script template = ScriptExamples.template(language);
            scripts.setElementAt(template, scripts.indexOf(open));
            open = null;
            show(template);
            return;
        }
        open.setLanguage(language);
        editor.setSyntaxEditingStyle(ScriptSyntax.styleOf(language));
        scriptList.repaint();
    }

    /**
     * Reads the user's scripts again. What was typed and not saved stays.
     *
     * @param shown the name of the script to open afterwards, or null to leave the open one open
     */
    public void reload(String shown)
    {
        SwingWorkers.run(ScriptStore::loadUserScripts, loaded -> showUserScripts(loaded, shown), failure -> showFailure("Your scripts could not be read", failure));
    }

    private void showUserScripts(List<Script> loaded, String shown)
    {
        keepTyped();
        Script wanted = null;
        for (Script script : loaded)
        {
            Script listed = Collections.list(scripts.elements()).stream().filter(each -> script.getFile().equals(each.getFile())).findFirst().orElse(null);
            boolean isWanted = script.getName().equals(shown);
            if (listed != null && listed.isModified() && isWanted)
            {
                listed.setFile(null);
                listed = null;
            }
            if (listed == null)
            {
                scripts.addElement(script);
            }
            else if (!listed.isModified())
            {
                replace(listed, script);
            }
            wanted = isWanted ? script : wanted;
        }
        if (wanted != null)
        {
            show(wanted);
        }
    }

    private void replace(Script listed, Script script)
    {
        scripts.setElementAt(script, scripts.indexOf(listed));
        if (listed == open)
        {
            open = null;
            show(script);
        }
    }

    private void save()
    {
        keepTyped();
        Script saved = open;
        if (examples.contains(saved))
        {
            saved = new Script(saved.getName(), saved.getLanguage(), saved.getContent());
        }
        nameByHeader(saved);
        Script same = findSaved(saved);
        if (same != null && JOptionPane.showConfirmDialog(this, "You already have a script called " + saved.getName() + ". Replace it?", "Save Script", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION)
        {
            return;
        }

        if (!write(saved, null))
        {
            return;
        }
        if (same != null)
        {
            scripts.removeElement(same);
        }
        if (saved != open)
        {
            open.revert();
            open = null;
            add(saved);
        }
        scriptList.repaint();
    }

    private static void nameByHeader(Script script)
    {
        String name = Script.header(script.getContent(), "name");
        if (name != null && !name.isEmpty())
        {
            script.setName(name);
        }
    }

    private Script findSaved(Script script)
    {
        if (script.getFile() != null && !ScriptStore.isUserScript(script))
        {
            return null;
        }
        return Collections.list(scripts.elements()).stream().filter(each -> each != script && ScriptStore.isUserScript(each) && each.getName().equals(script.getName())).findFirst().orElse(null);
    }

    private boolean write(Script script, File file)
    {
        try
        {
            if (file == null)
            {
                ScriptStore.save(script);
            }
            else
            {
                ScriptStore.save(script, file.toPath());
            }
            return true;
        }
        catch (IOException e)
        {
            showFailure("The script could not be saved", e);
            return false;
        }
    }

    private void saveAs()
    {
        keepTyped();
        Script saved = new Script(open.getName(), open.getLanguage(), open.getContent());
        nameByHeader(saved);
        String[] extensions = saved.getLanguage() == ScriptLanguage.GROOVY ? new String[]{"groovy", "yabr-script"} : new String[]{"yabr-script", "js"};
        File file = FileDialogs.save(this, "Save Script", saved.getName() + "." + extensions[0], "Scripts", extensions);
        if (file != null && write(saved, file))
        {
            if (examples.contains(open) || ScriptStore.isUserScript(open))
            {
                open.revert();
                open = null;
                add(saved);
            }
            else
            {
                replace(open, saved);
            }
        }
    }

    private void openFile()
    {
        File file = FileDialogs.open(this, "Open Script", "Scripts", ScriptStore.EXTENSIONS.toArray(new String[0]));
        if (file != null)
        {
            SwingWorkers.run(() -> ScriptStore.load(file.toPath()), this::add, failure -> showFailure("The script could not be opened", failure));
        }
    }

    private void showFailure(String what, Throwable failure)
    {
        JOptionPane.showMessageDialog(this, what + ": " + Failures.describe(failure), "Scripts", JOptionPane.ERROR_MESSAGE);
    }

    private void run()
    {
        if (!runButton.isEnabled())
        {
            return;
        }
        keepTyped();
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        ScriptTarget target = targetPicker.getTarget();
        if (project == null || target == null)
        {
            JOptionPane.showMessageDialog(this, project == null ? "Open a project first." : "Choose the class or method to run the script on, or All Classes.", "Run Script", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        LiveProject live = LiveAttachService.getInstance().getLive();
        ScriptLaunch launch = new ScriptLaunch(open, target, false, this, console::show);
        editor.requestFocusInWindow();
        runButton.setEnabled(false);
        SwingWorkers.run(() -> launch.run(project, live), outcome -> runButton.setEnabled(true), failure ->
        {
            runButton.setEnabled(true);
            showFailure("The script could not be run", failure);
        });
    }

    /**
     * Asks what to do with scripts that were changed and not saved, if there are any.
     *
     * @return whether the editor can be given up now
     */
    public boolean confirmsLeaving()
    {
        keepTyped();
        List<Script> changed = Collections.list(scripts.elements()).stream().filter(Script::isModified).collect(Collectors.toList());
        if (changed.isEmpty())
        {
            return true;
        }
        String[] options = {"Save", "Don't Save", "Cancel"};
        String names = changed.stream().map(Script::getName).limit(5).collect(Collectors.joining(", ")) + (changed.size() > 5 ? " and " + (changed.size() - 5) + " more" : "");
        int choice = JOptionPane.showOptionDialog(this, "Save the changed scripts? " + names, "Unsaved Scripts", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0)
        {
            for (Script script : new ArrayList<>(changed))
            {
                show(script);
                save();
            }
            return Collections.list(scripts.elements()).stream().noneMatch(Script::isModified);
        }
        return choice == 1;
    }

    /**
     * Offers the classes of a project to run scripts on.
     *
     * @param project the project, or null for none
     */
    public void setProject(ProjectModel project)
    {
        targetPicker.setProject(project);
    }

    /**
     * Chooses the class and method scripts are run on.
     *
     * @param type the class
     * @param method the method, or null for none in particular
     */
    public void chooseTarget(ClassEntryModel type, MethodEntryModel method)
    {
        targetPicker.choose(type, method);
    }

    /** Shows a script by its name, with a star while it has changes that are not saved. */
    private final class ScriptRenderer extends DefaultListCellRenderer
    {

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused)
        {
            super.getListCellRendererComponent(list, value, index, selected, focused);
            Script script = (Script) value;
            setText((script.isModified() ? "* " : "") + script.getName() + (examples.contains(script) ? " (example)" : ""));
            setToolTipText(script.getLanguage() + (script.getFile() == null ? "" : ", " + script.getFile()));
            return this;
        }
    }
}
