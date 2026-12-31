package com.tonic.ui.bottom;

import com.tonic.ui.command.Command;
import com.tonic.ui.command.CommandList;
import com.tonic.ui.command.KeyNames;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import java.awt.FlowLayout;

/** The strip of buttons along the bottom of the main window that open the tabs of the bottom dock. */
public class BottomToolbar extends ThemedJPanel
{

    private static final int ICON_SIZE = 12;

    /** Creates the strip without buttons. */
    public BottomToolbar()
    {
        super(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.RIGHT, 4, 2));
        setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, JStudioTheme.getBorder()));
    }

    /**
     * Adds buttons for commands to the right of the others.
     *
     * @param commands runs them
     * @param several the commands
     */
    public void addButtons(CommandList commands, Command... several)
    {
        for (Command command : several)
        {
            JButton button = new JButton(command.getName(), Icons.getIcon(command.getIcon(), ICON_SIZE));
            button.setToolTipText(command.getKey() == null ? null : KeyNames.of(command.getKey()));
            button.setFocusable(false);
            button.setFont(JStudioTheme.getUIFont(11));
            button.addActionListener(event -> commands.run(command));
            button.setBackground(JStudioTheme.getBgTertiary());
            button.setBorder(ThemeStyles.themedInputBorder(2, 6, 2, 6));
            add(button);
        }
    }
}
