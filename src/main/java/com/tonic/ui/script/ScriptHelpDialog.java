package com.tonic.ui.script;

import com.tonic.script.reference.ScriptReference;
import com.tonic.script.reference.ScriptReferencePage;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeChanges;
import java.awt.BorderLayout;
import java.awt.Window;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JList;
import javax.swing.JSplitPane;
import javax.swing.ListSelectionModel;

/** The window with the script reference: its pages on the left and the chosen one on the right. */
final class ScriptHelpDialog extends JDialog
{

    /**
     * Creates the window, which is not shown yet.
     *
     * @param owner the window it belongs to
     */
    ScriptHelpDialog(Window owner)
    {
        super(owner, "Script Reference", ModalityType.MODELESS);
        setContentPane(new Content());
        setSize(980, 720);
        setLocationRelativeTo(owner);
    }

    private static final class Content extends ThemedJPanel
    {

        private final JList<ScriptReferencePage> pages = new JList<>(ScriptReference.getPages().toArray(new ScriptReferencePage[0]));
        private final JEditorPane page = new JEditorPane("text/html", "");
        private final transient ScriptHelpRenderer renderer = new ScriptHelpRenderer();

        private Content()
        {
            super(BackgroundStyle.SECONDARY, new BorderLayout());
            page.setEditable(false);
            page.setBackground(JStudioTheme.getBgPrimary());
            page.setFont(pages.getFont());
            page.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true);
            pages.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            pages.setSelectedIndex(0);
            pages.addListSelectionListener(event -> showPage());

            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new ThemedJScrollPane(pages), new ThemedJScrollPane(page));
            split.setDividerLocation(220);
            add(split, BorderLayout.CENTER);
            showPage();
            ThemeChanges.follow(this, this::showPage);
        }

        private void showPage()
        {
            if (!pages.isSelectionEmpty())
            {
                page.setText(renderer.render(pages.getSelectedValue().getText()));
                page.setCaretPosition(0);
            }
        }
    }
}
