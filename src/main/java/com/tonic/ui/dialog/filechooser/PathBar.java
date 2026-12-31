package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The file chooser's navigation bar: back, forward and up buttons plus clickable breadcrumbs that switch to an editable path field. */
final class PathBar extends JPanel
{

    /** Hears where the user wants to go. */
    interface NavigationListener
    {
        /**
         * Called when the user picks a directory.
         *
         * @param directory the directory
         * @param arrived is run once it could be opened, before it is shown
         */
        void onNavigate(File directory, Runnable arrived);

        /**
         * Called when the user enters a path.
         *
         * @param path what was typed, not empty
         */
        void onPathTyped(String path);
    }

    private static final String CRUMBS = "breadcrumb";
    private static final String EDIT = "edit";
    private static final int REJECTED_MILLIS = 500;

    private final NavigationListener listener;

    private final List<File> history = new ArrayList<>();
    private int historyIndex = -1;

    private final JButton backButton = createNavButton("<", "Go back", () -> goTo(historyIndex - 1));
    private final JButton forwardButton = createNavButton(">", "Go forward", () -> goTo(historyIndex + 1));
    private final JButton upButton = createNavButton("^", "Go up", this::goUp);
    private final CardLayout cards = new CardLayout();
    private final JPanel path = new JPanel(cards);
    private final Breadcrumbs breadcrumbs = new Breadcrumbs();
    private final JTextField pathField = new JTextField();

    private File directory;

    /**
     * Creates the bar with no directory shown.
     *
     * @param listener told about every navigation request
     */
    PathBar(NavigationListener listener)
    {
        this.listener = listener;

        setLayout(new BorderLayout(4, 0));
        setBackground(JStudioTheme.getBgSecondary());
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        setPreferredSize(new Dimension(0, 36));

        JPanel navButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        navButtons.setOpaque(false);
        navButtons.add(backButton);
        navButtons.add(forwardButton);
        navButtons.add(upButton);
        add(navButtons, BorderLayout.WEST);

        setUpPathField();
        path.setOpaque(false);
        path.add(breadcrumbs, CRUMBS);
        path.add(pathField, EDIT);
        add(path, BorderLayout.CENTER);

        updateNavigationButtons();
    }

    private void setUpPathField()
    {
        pathField.setFont(JStudioTheme.getUIFont(12));
        pathField.setBackground(JStudioTheme.getBgTertiary());
        pathField.setForeground(JStudioTheme.getTextPrimary());
        pathField.setCaretColor(JStudioTheme.getTextPrimary());
        pathField.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(JStudioTheme.getAccent()), BorderFactory.createEmptyBorder(2, 6, 2, 6)));
        pathField.addActionListener(e -> enterPath());
        pathField.addKeyListener(new KeyAdapter()
        {
            @Override
            public void keyPressed(KeyEvent e)
            {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE)
                {
                    e.consume();
                    cards.show(path, CRUMBS);
                }
            }
        });
        pathField.addFocusListener(new FocusAdapter()
        {
            @Override
            public void focusLost(FocusEvent e)
            {
                if (!e.isTemporary())
                {
                    cards.show(path, CRUMBS);
                }
            }
        });
    }

    private static JButton createNavButton(String text, String tooltip, Runnable action)
    {
        JButton button = new JButton(text);
        button.setToolTipText(tooltip);
        button.setFont(JStudioTheme.getUIFont(12));
        button.setPreferredSize(new Dimension(28, 24));
        button.setBackground(JStudioTheme.getBgTertiary());
        button.setForeground(JStudioTheme.getTextPrimary());
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> action.run());
        button.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                if (button.isEnabled())
                {
                    button.setBackground(JStudioTheme.getHover());
                }
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                button.setBackground(JStudioTheme.getBgTertiary());
            }
        });
        return button;
    }

    /**
     * Shows where the user is, adding it to the history after the current point unless it is there already.
     *
     * @param folder the directory
     */
    void show(Folder folder)
    {
        directory = folder.getDirectory();
        if (historyIndex < 0 || !directory.equals(history.get(historyIndex)))
        {
            historyIndex++;
            history.subList(historyIndex, history.size()).clear();
            history.add(directory);
        }
        breadcrumbs.show(folder.getPath());
        updateNavigationButtons();
        cards.show(path, CRUMBS);
    }

    /** Swaps the breadcrumbs for a field with the path, focused and selected. */
    void edit()
    {
        pathField.setText(directory != null ? directory.getPath() : "");
        cards.show(path, EDIT);
        pathField.requestFocusInWindow();
        pathField.selectAll();
    }

    /** Marks the typed path as one that leads nowhere, and leaves it to be corrected. */
    void reject()
    {
        Color error = JStudioTheme.getError();
        pathField.setBackground(new Color(error.getRed() / 3, error.getGreen() / 6, error.getBlue() / 6));
        Timer timer = new Timer(REJECTED_MILLIS, e -> pathField.setBackground(JStudioTheme.getBgTertiary()));
        timer.setRepeats(false);
        timer.start();
    }

    private void enterPath()
    {
        String typed = pathField.getText().trim();
        if (typed.isEmpty())
        {
            cards.show(path, CRUMBS);
        }
        else
        {
            listener.onPathTyped(typed);
        }
    }

    private void updateNavigationButtons()
    {
        backButton.setEnabled(historyIndex > 0);
        forwardButton.setEnabled(historyIndex < history.size() - 1);
        upButton.setEnabled(directory != null && directory.getParentFile() != null);
    }

    private void goTo(int index)
    {
        listener.onNavigate(history.get(index), () -> historyIndex = index);
    }

    /** Asks for the parent of the directory shown, if it has one. */
    void goUp()
    {
        if (directory != null && directory.getParentFile() != null)
        {
            goInto(directory.getParentFile());
        }
    }

    private void goInto(File target)
    {
        listener.onNavigate(target, () ->
        {
        });
    }

    /** The directories on the way to the one shown. When they do not fit, the first ones give way to a button that leads to them. */
    private final class Breadcrumbs extends JPanel
    {

        private static final long serialVersionUID = 1L;
        private final List<File> steps = new ArrayList<>();
        private final JButton hidden = crumb("...", () -> goInto(steps.get(lastHidden())));
        private int firstShown = 1;

        private Breadcrumbs()
        {
            super(null);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
            addMouseListener(new MouseAdapter()
            {
                @Override
                public void mouseClicked(MouseEvent e)
                {
                    edit();
                }
            });
        }

        private int lastHidden()
        {
            return (firstShown - 1) / 2 - 1;
        }

        private void show(Map<File, String> path)
        {
            removeAll();
            steps.clear();
            add(hidden);
            path.forEach((step, name) ->
            {
                if (!steps.isEmpty())
                {
                    add(separator());
                }
                steps.add(step);
                add(crumb(name, () -> goInto(step)));
            });
            revalidate();
            repaint();
        }

        private JButton crumb(String name, Runnable action)
        {
            JButton button = new JButton(name);
            button.setFont(JStudioTheme.getUIFont(12));
            button.setForeground(JStudioTheme.getTextPrimary());
            button.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
            button.setFocusable(false);
            button.setContentAreaFilled(false);
            button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            button.addActionListener(e -> action.run());
            button.addMouseListener(new MouseAdapter()
            {
                @Override
                public void mouseEntered(MouseEvent e)
                {
                    button.setForeground(JStudioTheme.getAccent());
                }

                @Override
                public void mouseExited(MouseEvent e)
                {
                    button.setForeground(JStudioTheme.getTextPrimary());
                }
            });
            return button;
        }

        private JLabel separator()
        {
            JLabel separator = new JLabel(">");
            separator.setFont(JStudioTheme.getUIFont(10));
            separator.setForeground(JStudioTheme.getTextSecondary());
            separator.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
            return separator;
        }

        @Override
        public void doLayout()
        {
            int count = getComponentCount();
            firstShown = 1;
            while (firstShown + 2 < count && widthFrom(firstShown) > getWidth())
            {
                firstShown += 2;
            }
            int x = 0;
            for (int i = 0; i < count; i++)
            {
                Component component = getComponent(i);
                boolean shown = i == 0 ? firstShown > 1 : i >= firstShown - 1;
                int width = shown ? Math.min(component.getPreferredSize().width, Math.max(0, getWidth() - x)) : 0;
                component.setBounds(x, 0, width, getHeight());
                x += width;
            }
        }

        private int widthFrom(int first)
        {
            int width = first > 1 ? getComponent(0).getPreferredSize().width : 0;
            for (int i = Math.max(1, first - 1); i < getComponentCount(); i++)
            {
                width += getComponent(i).getPreferredSize().width;
            }
            return width;
        }
    }
}
