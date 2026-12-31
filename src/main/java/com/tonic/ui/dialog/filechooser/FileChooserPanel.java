package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.core.component.Load;
import com.tonic.ui.core.component.LoadingOverlay;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.util.QuickAccessManager;
import com.tonic.util.Failures;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** The body of the file chooser: path bar, quick access list, file list, file name field, filter combo and action buttons. The disk is only touched off the event thread. */
final class FileChooserPanel extends ThemedJPanel
{

    private static final long serialVersionUID = 1L;

    private final transient FileChooserRequest request;
    private final FileChooserMode mode;
    private final transient Consumer<List<File>> chosen;
    private final transient Runnable cancelled;

    private final PathBar pathBar = new PathBar(new PathBar.NavigationListener()
    {
        @Override
        public void onNavigate(File directory, Runnable arrived)
        {
            goTo(directory, arrived);
        }

        @Override
        public void onPathTyped(String path)
        {
            goToTyped(path);
        }
    });
    private final FileListPanel fileList;
    private final LoadingOverlay overlay = new LoadingOverlay();
    private final FileFilterComboBox filterCombo;
    private final JTextField nameField = new JTextField();
    private final JButton actionButton;

    private transient Folder folder;

    /**
     * Creates the panel with no directory shown.
     *
     * @param request what is asked for
     * @param chosen receives the answer, never empty
     * @param cancelled is run when the user cancels
     */
    FileChooserPanel(FileChooserRequest request, Consumer<List<File>> chosen, Runnable cancelled)
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout());
        this.request = request;
        this.mode = request.getMode();
        this.chosen = chosen;
        this.cancelled = cancelled;

        fileList = new FileListPanel(request.isSeveral(), isWriting(), new ListActions());
        filterCombo = new FileFilterComboBox(request.getFilter());
        filterCombo.addActionListener(e -> showEntries());
        filterCombo.setVisible(mode != FileChooserMode.SELECT_DIRECTORY);
        actionButton = createButton(mode == FileChooserMode.SAVE_FILE ? "Save" : mode == FileChooserMode.SELECT_DIRECTORY ? "Select" : "Open", JStudioTheme.getAccent(), JStudioTheme.getAccent().brighter());
        actionButton.addActionListener(e -> choose());

        setPreferredSize(new Dimension(800, 500));
        add(pathBar, BorderLayout.NORTH);
        add(createCenter(), BorderLayout.CENTER);
        add(createBottom(), BorderLayout.SOUTH);
        addShortcut(KeyStroke.getKeyStroke(KeyEvent.VK_L, KeyEvent.CTRL_DOWN_MASK), pathBar::edit);
        addShortcut(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), cancelled);
        if (isWriting())
        {
            addShortcut(KeyStroke.getKeyStroke(KeyEvent.VK_N, KeyEvent.CTRL_DOWN_MASK), this::createFolder);
        }

        nameField.setText(request.getFileName());
        updateAction();
    }

    private boolean isWriting()
    {
        return mode == FileChooserMode.SAVE_FILE || mode == FileChooserMode.SELECT_DIRECTORY;
    }

    private JSplitPane createCenter()
    {
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new QuickAccessPanel(this::goTo), overlay.over(fileList));
        split.setDividerLocation(180);
        split.setDividerSize(4);
        split.setBorder(null);
        split.setBackground(JStudioTheme.getBorder());
        return split;
    }

    private JPanel createBottom()
    {
        JLabel nameLabel = new JLabel(mode == FileChooserMode.SELECT_DIRECTORY ? "Folder:" : "File name:");
        nameLabel.setForeground(JStudioTheme.getTextPrimary());
        nameLabel.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_NORMAL));
        nameLabel.setPreferredSize(new Dimension(70, 24));

        nameField.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_NORMAL));
        nameField.setBackground(JStudioTheme.getBgTertiary());
        nameField.setForeground(JStudioTheme.getTextPrimary());
        nameField.setCaretColor(JStudioTheme.getTextPrimary());
        nameField.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        nameField.addActionListener(e -> choose());
        Typing.onTyped(nameField, this::updateAction);

        JPanel nameRow = new JPanel(new BorderLayout(8, 0));
        nameRow.setOpaque(false);
        nameRow.add(nameLabel, BorderLayout.WEST);
        nameRow.add(nameField, BorderLayout.CENTER);
        nameRow.add(filterCombo, BorderLayout.EAST);

        JButton cancelButton = createButton("Cancel", JStudioTheme.getBgTertiary(), JStudioTheme.getHover());
        cancelButton.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
        cancelButton.addActionListener(e -> cancelled.run());

        JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttonRow.setOpaque(false);
        buttonRow.add(actionButton);
        buttonRow.add(cancelButton);

        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(JStudioTheme.getBgSecondary());
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(12, 12, 12, 12)));
        panel.add(nameRow, BorderLayout.CENTER);
        panel.add(buttonRow, BorderLayout.SOUTH);
        return panel;
    }

    private static JButton createButton(String text, Color color, Color hovered)
    {
        JButton button = new JButton(text);
        button.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_NORMAL));
        button.setPreferredSize(new Dimension(90, 28));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBackground(color);
        button.setForeground(JStudioTheme.getTextPrimary());
        button.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        button.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                if (button.isEnabled())
                {
                    button.setBackground(hovered);
                }
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                button.setBackground(color);
            }
        });
        return button;
    }

    private void addShortcut(KeyStroke key, Runnable action)
    {
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(key, key);
        getActionMap().put(key, new AbstractAction()
        {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e)
            {
                action.run();
            }
        });
    }

    /** Works off the event thread and then does what came of it, unless the user went on to something else. */
    private void run(String message, Load.Work<Runnable> work)
    {
        overlay.load(message, load ->
        {
            try
            {
                return work.run(load);
            }
            catch (IOException | InvalidPathException e)
            {
                return () -> tell(Failures.describe(e));
            }
        }, Runnable::run);
    }

    /**
     * Shows a directory, or the nearest one around it that exists.
     *
     * @param directory the directory
     */
    void start(File directory)
    {
        run("Opening " + directory, load ->
        {
            Folder read = FileSystemWorker.read(FileSystemWorker.nearestExisting(directory), load);
            return () ->
            {
                show(read, null);
                if (mode == FileChooserMode.SAVE_FILE)
                {
                    nameField.requestFocusInWindow();
                    int dot = nameField.getText().lastIndexOf('.');
                    nameField.select(0, dot > 0 ? dot : nameField.getText().length());
                }
            };
        });
    }

    /** Drops what is still being read. */
    void stop()
    {
        overlay.cancel();
    }

    private void goTo(File directory)
    {
        goTo(directory, () ->
        {
        });
    }

    private void goTo(File directory, Runnable arrived)
    {
        run("Opening " + directory, load ->
        {
            Folder read = FileSystemWorker.read(directory, load);
            return () ->
            {
                arrived.run();
                show(read, null);
            };
        });
    }

    private void goToTyped(String path)
    {
        File base = folder != null ? folder.getDirectory() : new File(System.getProperty("user.home"));
        run("Opening " + path, load ->
        {
            FileChoice choice = FileChoice.of(new FileChooserRequest(FileChooserMode.OPEN_FILE, ""), base, path);
            if (choice.getOutcome() == FileChoice.Outcome.PROBLEM)
            {
                return pathBar::reject;
            }
            File file = choice.getFiles().get(0);
            boolean directory = choice.getOutcome() == FileChoice.Outcome.GO_TO;
            Folder read = FileSystemWorker.read(directory ? file : file.getParentFile(), load);
            return () -> show(read, directory ? null : file.getName());
        });
    }

    private void show(Folder read, String selected)
    {
        folder = read;
        pathBar.show(read);
        showEntries();
        if (mode == FileChooserMode.SELECT_DIRECTORY)
        {
            nameField.setText(read.getDirectory().getPath());
        }
        else if (mode != FileChooserMode.SAVE_FILE)
        {
            nameField.setText("");
        }
        if (selected != null)
        {
            fileList.select(selected);
        }
        updateAction();
        fileList.focusTable();
        QuickAccessManager.getInstance().addRecent(read.getDirectory());
    }

    private void showEntries()
    {
        if (folder != null)
        {
            ExtensionFileFilter filter = filterCombo.getFilter();
            fileList.setEntries(folder.getEntries().stream().filter(entry -> entry.isDirectory() || mode != FileChooserMode.SELECT_DIRECTORY && filter.accepts(entry.getName())).collect(Collectors.toList()));
        }
    }

    private List<File> pickedInList()
    {
        return fileList.getSelected().stream().filter(entry -> mode == FileChooserMode.OPEN_FILE_OR_DIRECTORY || entry.isDirectory() == (mode == FileChooserMode.SELECT_DIRECTORY)).map(FileEntry::getFile).collect(Collectors.toList());
    }

    private static String namesOf(List<File> files)
    {
        return files.size() == 1 ? files.get(0).getName() : files.stream().map(file -> '"' + file.getName() + '"').collect(Collectors.joining("; "));
    }

    private void updateAction()
    {
        actionButton.setEnabled(folder != null && !nameField.getText().isBlank());
    }

    private void choose()
    {
        String text = nameField.getText().trim();
        if (folder == null || text.isEmpty())
        {
            return;
        }
        List<File> picked = pickedInList();
        if (mode != FileChooserMode.SAVE_FILE && !picked.isEmpty() && text.equals(namesOf(picked)))
        {
            chosen.accept(picked);
            return;
        }
        File directory = folder.getDirectory();
        run("Looking for " + text, load ->
        {
            FileChoice choice = FileChoice.of(request, directory, text);
            return () -> act(choice);
        });
    }

    private void act(FileChoice choice)
    {
        switch (choice.getOutcome())
        {
            case GO_TO:
                goTo(choice.getFiles().get(0));
                break;
            case PROBLEM:
                tell(choice.getProblem());
                break;
            case REPLACE:
                if (confirms(choice.getFiles().get(0).getName() + " already exists. Replace it?"))
                {
                    chosen.accept(choice.getFiles());
                }
                break;
            default:
                chosen.accept(choice.getFiles());
        }
    }

    private void tell(String problem)
    {
        JOptionPane.showMessageDialog(this, problem, request.getTitle(), JOptionPane.ERROR_MESSAGE);
    }

    private boolean confirms(String question)
    {
        return JOptionPane.showConfirmDialog(this, question, request.getTitle(), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void createFolder()
    {
        String name = folder == null ? null : JOptionPane.showInputDialog(this, "Folder name:", "New Folder", JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.isBlank())
        {
            return;
        }
        File directory = folder.getDirectory();
        run("Creating " + name.trim(), load ->
        {
            Files.createDirectory(directory.toPath().resolve(name.trim()));
            Folder read = FileSystemWorker.read(directory, load);
            return () -> show(read, name.trim());
        });
    }

    private void delete(List<FileEntry> entries)
    {
        if (!confirms(entries.size() == 1 ? "Delete '" + entries.get(0).getName() + "'?" : "Delete " + entries.size() + " items?"))
        {
            return;
        }
        File directory = folder.getDirectory();
        run("Deleting", load ->
        {
            List<String> problems = new ArrayList<>();
            for (FileEntry entry : entries)
            {
                try
                {
                    Files.delete(entry.getFile().toPath());
                }
                catch (IOException e)
                {
                    problems.add(Failures.describe(e));
                }
            }
            Folder read = FileSystemWorker.read(directory, load);
            return () ->
            {
                show(read, null);
                if (!problems.isEmpty())
                {
                    tell(String.join("\n", problems));
                }
            };
        });
    }

    private final class ListActions implements FileListPanel.FileListListener
    {

        @Override
        public void onOpened(FileEntry entry)
        {
            if (entry.isDirectory())
            {
                goTo(entry.getFile());
            }
            else
            {
                nameField.setText(entry.getName());
                choose();
            }
        }

        @Override
        public void onSelectionEntered()
        {
            choose();
        }

        @Override
        public void onSelectionChanged()
        {
            List<File> picked = pickedInList();
            if (!picked.isEmpty())
            {
                nameField.setText(namesOf(picked));
            }
        }

        @Override
        public void onUp()
        {
            pathBar.goUp();
        }

        @Override
        public void onNewFolder()
        {
            createFolder();
        }

        @Override
        public void onDelete(List<FileEntry> entries)
        {
            delete(entries);
        }
    }
}
