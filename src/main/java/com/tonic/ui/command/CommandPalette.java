package com.tonic.ui.command;

import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JDialog;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;

/** A list of every command, to find one by typing a part of its name. Those that cannot run now say why. */
public final class CommandPalette extends JDialog
{
    private static final Dimension SIZE = new Dimension(620, 420);
    private static final int ICON_SIZE = 14;
    private static final Icon NO_ICON = new ImageIcon(new BufferedImage(ICON_SIZE, ICON_SIZE, BufferedImage.TYPE_INT_ARGB));

    private final CommandList commands;
    private final JTextField field = new JTextField();
    private final DefaultListModel<Command> found = new DefaultListModel<>();
    private final JList<Command> list = new JList<>(found);

    private CommandPalette(Window owner, CommandList commands)
    {
        super(owner, "Commands");
        this.commands = commands;
        setUndecorated(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        field.putClientProperty("JTextField.placeholderText", "Find a command");
        field.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));
        Typing.onTyped(field, this::search);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(createRenderer());
        list.setFocusable(false);
        list.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent event)
            {
                runChosen();
            }
        });

        JPanel content = new JPanel(new BorderLayout());
        content.setBorder(BorderFactory.createLineBorder(JStudioTheme.getAccent()));
        content.add(field, BorderLayout.NORTH);
        content.add(new ThemedJScrollPane(list), BorderLayout.CENTER);
        setContentPane(content);
        bindKeys();
        addWindowFocusListener(new WindowAdapter()
        {
            @Override
            public void windowLostFocus(WindowEvent event)
            {
                dispose();
            }
        });
        search();
    }

    /**
     * Opens the palette over a window.
     *
     * @param owner the window
     * @param commands the commands to choose from
     */
    public static void open(Window owner, CommandList commands)
    {
        CommandPalette palette = new CommandPalette(owner, commands);
        palette.setSize(SIZE);
        palette.setLocation(owner.getX() + (owner.getWidth() - SIZE.width) / 2, owner.getY() + owner.getHeight() / 6);
        palette.setVisible(true);
        palette.field.requestFocusInWindow();
    }

    private void bindKeys()
    {
        bind("ESCAPE", this::dispose);
        bind("ENTER", this::runChosen);
        bind("UP", () -> move(-1));
        bind("DOWN", () -> move(1));
        bind("PAGE_UP", () -> move(1 - visibleRows()));
        bind("PAGE_DOWN", () -> move(visibleRows() - 1));
    }

    private void bind(String key, Runnable action)
    {
        field.registerKeyboardAction(event -> action.run(), KeyStroke.getKeyStroke(key), JComponent.WHEN_FOCUSED);
    }

    private int visibleRows()
    {
        return Math.max(2, list.getLastVisibleIndex() - list.getFirstVisibleIndex());
    }

    private void move(int rows)
    {
        if (!found.isEmpty())
        {
            int row = Math.max(0, Math.min(found.size() - 1, list.getSelectedIndex() + rows));
            list.setSelectedIndex(row);
            list.ensureIndexIsVisible(row);
        }
    }

    private void search()
    {
        found.clear();
        found.addAll(commands.search(field.getText()));
        list.setSelectedIndex(0);
        list.ensureIndexIsVisible(0);
    }

    private void runChosen()
    {
        Command chosen = list.getSelectedValue();
        if (chosen != null)
        {
            dispose();
            commands.run(chosen);
        }
    }

    private static ListCellRenderer<Command> createRenderer()
    {
        JLabel name = new JLabel();
        JLabel key = new JLabel();
        JPanel row = new JPanel(new BorderLayout(UIConstants.SPACING_LARGE, 0));
        row.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM));
        row.add(name, BorderLayout.CENTER);
        row.add(key, BorderLayout.EAST);
        return (shown, command, index, selected, focused) ->
        {
            String missing = command.getObstacle().get();
            Color text = missing != null ? JStudioTheme.getTextDisabled() : selected ? shown.getSelectionForeground() : JStudioTheme.getTextPrimary();
            name.setText(command.getMenu() + ": " + command.getName());
            name.setIcon(command.getIcon() == null ? NO_ICON : Icons.getIcon(command.getIcon(), ICON_SIZE));
            name.setForeground(text);
            key.setText(missing != null ? missing : command.getKey() == null ? "" : KeyNames.of(command.getKey()));
            key.setForeground(missing != null || selected ? text : JStudioTheme.getTextSecondary());
            row.setBackground(selected ? shown.getSelectionBackground() : shown.getBackground());
            return row;
        };
    }
}
