package com.tonic.ui.command;

import com.tonic.ui.theme.Icons;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import java.util.List;

/** The menu bar of the main window. A menu is filled again whenever it opens, so it offers what there is to do then. */
public final class CommandMenuBar extends JMenuBar
{
    private final CommandList commands;

    /**
     * Creates the menu bar.
     *
     * @param commands the commands to show
     */
    public CommandMenuBar(CommandList commands)
    {
        this.commands = commands;
        commands.onContentChange(this::rebuild);
        rebuild();
    }

    private void rebuild()
    {
        removeAll();
        commands.getMenus().forEach((name, mnemonic) -> add(createMenu(name, mnemonic)));
        revalidate();
        repaint();
    }

    private JMenu createMenu(String name, int mnemonic)
    {
        JMenu menu = new JMenu(name);
        menu.setMnemonic(mnemonic);
        fill(menu, commands.getCommands(name));
        menu.addMenuListener(new MenuListener()
        {
            @Override
            public void menuSelected(MenuEvent event)
            {
                fill(menu, commands.getCommands(name));
            }

            @Override
            public void menuDeselected(MenuEvent event)
            {
            }

            @Override
            public void menuCanceled(MenuEvent event)
            {
            }
        });
        return menu;
    }

    private void fill(JMenu menu, List<Command> content)
    {
        menu.removeAll();
        Command last = null;
        for (Command command : content)
        {
            if (!command.isShown())
            {
                continue;
            }
            if (last != null && last.getGroup() != command.getGroup())
            {
                menu.addSeparator();
            }
            menu.add(createItem(command));
            last = command;
        }
    }

    private JMenuItem createItem(Command command)
    {
        String missing = command.getObstacle().get();
        JMenuItem item = createKind(command);
        item.setIcon(command.getIcon() == null ? null : Icons.getIcon(command.getIcon()));
        item.setEnabled(missing == null);
        item.setToolTipText(missing == null ? command.getDescription() : missing);
        return item;
    }

    private JMenuItem createKind(Command command)
    {
        if (command.getChoices() != null)
        {
            JMenu menu = new JMenu(command.getName());
            fill(menu, command.getChoices().get());
            return menu;
        }
        JMenuItem item = command.isToggle() ? new JCheckBoxMenuItem(command.getName(), command.getChosen().getAsBoolean()) : new JMenuItem(command.getName());
        item.setAccelerator(command.getKey());
        item.addActionListener(event -> commands.run(command));
        return item;
    }
}
