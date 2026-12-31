package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Settings;

import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Window;
import java.io.File;
import java.util.List;

/** A modal dialog for choosing files, with pinned and recent directories. It starts in the directory used last. */
public final class FileChooserDialog extends JDialog
{

    private static final long serialVersionUID = 1L;

    private final FileChooserPanel panel;
    private transient List<File> chosen = List.of();

    private FileChooserDialog(Window owner, FileChooserRequest request)
    {
        super(owner, request.getTitle(), ModalityType.APPLICATION_MODAL);
        setBackground(JStudioTheme.getBgPrimary());
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        panel = new FileChooserPanel(request, files ->
        {
            chosen = files;
            dispose();
        }, this::dispose);
        add(panel);
        pack();
        setLocationRelativeTo(owner);
    }

    /**
     * Shows a file chooser and waits for the answer.
     *
     * @param parent a component of the window to show it over, or null
     * @param request what to ask for
     * @return the chosen files, empty when the user cancelled
     */
    public static List<File> ask(Component parent, FileChooserRequest request)
    {
        Window owner = parent == null || parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        FileChooserDialog dialog = new FileChooserDialog(owner, request);
        dialog.panel.start(request.getStart() != null ? request.getStart() : new File(Settings.getInstance().getLastDirectory()));
        dialog.setVisible(true);
        if (!dialog.chosen.isEmpty())
        {
            File first = dialog.chosen.get(0);
            Settings.getInstance().setLastDirectory(request.getMode() == FileChooserMode.SELECT_DIRECTORY || first.getParent() == null ? first.getPath() : first.getParent());
        }
        return dialog.chosen;
    }

    @Override
    public void dispose()
    {
        panel.stop();
        super.dispose();
    }
}
