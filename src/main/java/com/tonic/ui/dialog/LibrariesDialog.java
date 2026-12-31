package com.tonic.ui.dialog;

import com.tonic.model.ProjectModel;
import com.tonic.ui.file.LibraryActions;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;

import javax.swing.JDialog;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Lists the libraries of the open project and adds or removes some, which takes effect at once. */
public final class LibrariesDialog extends JDialog
{

    private final ProjectModel project;
    private final DefaultListModel<File> libraries = new DefaultListModel<>();
    private final JList<File> list = new JList<>(libraries);

    /**
     * Creates the dialog.
     *
     * @param owner the window to center on and block
     * @param project the open project
     */
    public LibrariesDialog(Window owner, ProjectModel project)
    {
        super(owner, "Libraries of " + project.getProjectName(), ModalityType.APPLICATION_MODAL);
        this.project = project;

        JLabel explanation = new JLabel("<html>Classes the project does not have itself are looked up here. They are not shown in the project and never exported.</html>");
        explanation.setForeground(JStudioTheme.getTextSecondary());

        list.setCellRenderer(new LibraryRenderer());

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));
        content.add(explanation, BorderLayout.NORTH);
        content.add(new JScrollPane(list), BorderLayout.CENTER);
        content.add(createButtons(), BorderLayout.SOUTH);
        setContentPane(content);

        setPreferredSize(new Dimension(620, 340));
        pack();
        setLocationRelativeTo(owner);
        refresh();
    }

    private JPanel createButtons()
    {
        JButton add = button("Add...");
        add.addActionListener(e -> LibraryActions.add(this, project, this::refresh));

        JButton remove = button("Remove");
        remove.setEnabled(false);
        remove.addActionListener(e -> removeSelected());
        list.addListSelectionListener(e -> remove.setEnabled(!list.isSelectionEmpty()));

        JButton close = button("Close");
        close.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        buttons.add(add);
        buttons.add(remove);
        buttons.add(close);
        return buttons;
    }

    private static JButton button(String text)
    {
        JButton button = new JButton(text);
        ThemeStyles.styleButton(button, false);
        return button;
    }

    private void removeSelected()
    {
        List<File> kept = new ArrayList<>(LibraryActions.current());
        kept.removeAll(list.getSelectedValuesList());
        LibraryActions.set(this, project, kept, this::refresh);
    }

    private void refresh()
    {
        libraries.clear();
        LibraryActions.current().forEach(libraries::addElement);
    }

    private static final class LibraryRenderer extends DefaultListCellRenderer
    {
        @Override
        public Component getListCellRendererComponent(JList<?> shown, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            super.getListCellRendererComponent(shown, value, index, isSelected, cellHasFocus);
            File library = (File) value;
            setText(library.exists() ? library.getPath() : "Not found: " + library.getPath());
            if (!library.exists() && !isSelected)
            {
                setForeground(JStudioTheme.getError());
            }
            return this;
        }
    }
}
