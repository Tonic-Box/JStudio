package com.tonic.ui;

import com.tonic.ui.command.Command;
import com.tonic.ui.command.CommandList;
import com.tonic.ui.command.KeyNames;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.List;
import java.util.stream.Collectors;

/** The page of keyboard shortcuts, a block for each menu, spread over columns of about the same height. */
public final class KeyboardShortcutsView extends ThemedJPanel
{

    private static final int COLUMNS = 3;

    /**
     * Creates the page.
     *
     * @param commands the commands whose keys are shown
     */
    public KeyboardShortcutsView(CommandList commands)
    {
        super(ThemedJPanel.BackgroundStyle.PRIMARY, new BorderLayout());
        JPanel grid = new JPanel(new GridLayout(1, COLUMNS, 18, 0));
        grid.setOpaque(false);
        grid.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel[] columns = new JPanel[COLUMNS];
        int[] weights = new int[COLUMNS];
        for (int i = 0; i < COLUMNS; i++)
        {
            columns[i] = new JPanel();
            columns[i].setLayout(new BoxLayout(columns[i], BoxLayout.Y_AXIS));
            columns[i].setOpaque(false);
            grid.add(columns[i]);
        }

        for (String menu : commands.getMenus().keySet())
        {
            List<Command> withKeys = commands.getCommands(menu).stream().filter(command -> command.getKey() != null).collect(Collectors.toList());
            if (withKeys.isEmpty())
            {
                continue;
            }
            int target = 0;
            for (int i = 1; i < COLUMNS; i++)
            {
                if (weights[i] < weights[target])
                {
                    target = i;
                }
            }
            columns[target].add(createBlock(menu, withKeys));
            columns[target].add(Box.createVerticalStrut(16));
            weights[target] += withKeys.size() + 2;
        }
        for (JPanel column : columns)
        {
            column.add(Box.createVerticalGlue());
        }

        JScrollPane scroll = new JScrollPane(grid);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        add(scroll, BorderLayout.CENTER);
    }

    private JComponent createBlock(String title, List<Command> listed)
    {
        JPanel block = new JPanel(new GridBagLayout());
        block.setOpaque(false);
        block.setAlignmentX(LEFT_ALIGNMENT);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 5, 0);
        JLabel header = new JLabel(title);
        header.setForeground(JStudioTheme.getAccent());
        header.setFont(JStudioTheme.getUIFont(13).deriveFont(Font.BOLD));
        block.add(header, c);

        int row = 1;
        for (Command command : listed)
        {
            c.gridx = 0;
            c.gridy = row;
            c.gridwidth = 1;
            c.weightx = 0;
            c.insets = new Insets(1, 0, 1, 16);
            JLabel key = new JLabel(KeyNames.of(command.getKey()));
            key.setForeground(JStudioTheme.getInfo());
            key.setFont(JStudioTheme.getCodeFont(12));
            block.add(key, c);

            c.gridx = 1;
            c.weightx = 1;
            c.insets = new Insets(1, 0, 1, 0);
            JLabel desc = new JLabel(command.getTitle() + (command.isOverriding() ? ", while a program is paused" : ""));
            desc.setFont(JStudioTheme.getUIFont(12));
            block.add(desc, c);
            row++;
        }

        block.setMaximumSize(new Dimension(Integer.MAX_VALUE, block.getPreferredSize().height));
        return block;
    }
}
