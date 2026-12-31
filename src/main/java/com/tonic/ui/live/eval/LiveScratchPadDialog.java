package com.tonic.ui.live.eval;

import com.tonic.model.ProjectModel;
import com.tonic.service.live.LiveProject;
import com.tonic.service.live.SnippetRunner;
import com.tonic.ui.editor.source.JavaEditorFactory;
import com.tonic.ui.live.RemoteRuns;
import com.tonic.ui.theme.JStudioTheme;
import org.fife.ui.autocomplete.AutoCompletion;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

/** A non-modal scratch pad that compiles Java snippets against the target's classes and runs them inside the attached JVM, asking for confirmation on the first run. */
public final class LiveScratchPadDialog extends JDialog
{

    private static final String DEFAULT_SNIPPET = String.join("\n", "// Write Java statements; a trailing 'return <expr>;' becomes the result (no return -> true).", "// 'import' lines at the top are supported. Public members of the context class's", "// classloader are visible. Ctrl+Space completes; Ctrl+Enter runs.", "", "return 2 + 2;");

    private static boolean accepted;

    private final JComboBox<String> contextSelector = new JComboBox<>();
    private final RSyntaxTextArea editor;
    private final RTextScrollPane editorScroll;
    private final JTextArea console = new JTextArea();
    private final SnippetRunner snippets;
    private final RemoteRuns runs = new RemoteRuns(this::appendln);

    /**
     * Creates the dialog with the default snippet in its editor.
     *
     * @param owner the frame that owns the dialog
     * @param live the JVM the code runs in and its project
     */
    public LiveScratchPadDialog(Frame owner, LiveProject live)
    {
        super(owner, "Java Scratch Pad", false);
        snippets = new SnippetRunner(live);
        editor = JavaEditorFactory.createEditor(true);
        editor.setText(DEFAULT_SNIPPET);
        editorScroll = JavaEditorFactory.createScrollPane(editor);

        buildUi();
        installRunShortcut();
        installCompletion(live.getProject());
        live.getProject().getUserClassNames().stream().sorted().forEach(contextSelector::addItem);

        setSize(760, 620);
        setLocationRelativeTo(owner);
    }

    private void buildUi()
    {
        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(JStudioTheme.getBgTertiary());
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        top.setOpaque(false);
        JLabel label = new JLabel("Context class:");
        label.setForeground(JStudioTheme.getTextSecondary());
        contextSelector.setRenderer(new BinaryNameRenderer());
        contextSelector.setToolTipText("The snippet runs in a throwaway child of this class's classloader");
        top.add(label);
        top.add(contextSelector);

        console.setEditable(false);
        console.setLineWrap(true);
        console.setWrapStyleWord(false);
        console.setFont(JStudioTheme.getCodeFont(13));
        console.setBackground(JStudioTheme.getBgSecondary());
        console.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane consoleScroll = new JScrollPane(console);
        consoleScroll.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editorScroll, consoleScroll);
        split.setResizeWeight(0.65);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        bottom.setOpaque(false);
        JButton clearButton = new JButton("Clear");
        clearButton.addActionListener(e -> console.setText(""));
        JButton runButton = new JButton("Run");
        runButton.setToolTipText("Compile and run in the attached JVM (Ctrl+Enter)");
        runButton.addActionListener(e -> runSnippet());
        bottom.add(clearButton);
        bottom.add(runs.getStopButton());
        bottom.add(runButton);

        content.add(top, BorderLayout.NORTH);
        content.add(split, BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);
        setContentPane(content);
    }

    private void installRunShortcut()
    {
        KeyStroke ctrlEnter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK);
        editor.getInputMap().put(ctrlEnter, "scratch-run");
        editor.getActionMap().put("scratch-run", new AbstractAction()
        {
            @Override
            public void actionPerformed(ActionEvent e)
            {
                runSnippet();
            }
        });
    }

    private void installCompletion(ProjectModel project)
    {
        ScratchCompletionProvider provider = new ScratchCompletionProvider(project);
        provider.setAutoActivationRules(true, ".");
        AutoCompletion completion = new AutoCompletion(provider);
        completion.setAutoCompleteEnabled(true);
        completion.setAutoCompleteSingleChoices(false);
        completion.setAutoActivationEnabled(true);
        completion.setAutoActivationDelay(250);
        completion.setShowDescWindow(false);
        completion.setTriggerKey(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, InputEvent.CTRL_DOWN_MASK));
        completion.install(editor);
    }

    /**
     * Selects the context class snippets run in, if it is in the list.
     *
     * @param internalName the class's internal name, or null to leave the selection alone
     */
    public void setContextClass(String internalName)
    {
        if (internalName != null)
        {
            contextSelector.setSelectedItem(internalName);
        }
    }

    private void runSnippet()
    {
        String contextClass = (String) contextSelector.getSelectedItem();
        if (contextClass == null)
        {
            appendln("Pick a context class first.");
            return;
        }
        if (!confirmFirstRun())
        {
            return;
        }
        String snippet = editor.getText();
        appendln("> running...");
        runs.start(() -> snippets.run(snippet, contextClass));
    }

    private boolean confirmFirstRun()
    {
        if (!accepted)
        {
            int choice = JOptionPane.showConfirmDialog(this, "The code runs inside the attached JVM with all the rights of that program, on a thread of its own.\nStop interrupts it, which ends code that waits, but not code that only computes. Continue?", "Run code in attached JVM?", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            accepted = choice == JOptionPane.OK_OPTION;
        }
        return accepted;
    }

    private void appendln(String text)
    {
        if (console.getDocument().getLength() > 0)
        {
            console.append("\n");
        }
        console.append(text);
        console.setCaretPosition(console.getDocument().getLength());
    }

    private static final class BinaryNameRenderer extends DefaultListCellRenderer
    {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            String text = value instanceof String ? ((String) value).replace('/', '.') : "";
            Component c = super.getListCellRendererComponent(list, text, index, isSelected, cellHasFocus);
            setHorizontalAlignment(SwingConstants.LEFT);
            return c;
        }
    }
}
