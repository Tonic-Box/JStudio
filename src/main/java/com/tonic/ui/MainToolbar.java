package com.tonic.ui;

import com.tonic.event.EventBus;
import com.tonic.event.events.LiveSessionEvent;
import com.tonic.ui.command.Command;
import com.tonic.ui.command.CommandList;
import com.tonic.ui.command.KeyNames;
import com.tonic.ui.command.MainCommands;
import com.tonic.ui.editor.EditorPanel;
import com.tonic.ui.editor.ViewMode;
import com.tonic.ui.editor.ViewModeComboBox;
import com.tonic.service.live.LiveAttachService;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import java.awt.Dimension;
import java.util.LinkedHashMap;
import java.util.Map;

/** The buttons at the top of the main window and the choice of how the class in front is shown. */
public final class MainToolbar extends JToolBar
{
    private static final Dimension BUTTON = new Dimension(32, 32);

    private final CommandList commands;
    private final ViewModeComboBox viewModes;
    private final Map<Command, AbstractButton> buttons = new LinkedHashMap<>();

    MainToolbar(MainCommands main, EditorPanel editor)
    {
        this.commands = main.getList();
        this.viewModes = new ViewModeComboBox(main::getKeyName);
        setFloatable(false);
        setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));

        addButtons(main.getOpenFile(), main.getExportClass());
        addButtons(main.getBack(), main.getForward());
        addViewModes(editor);
        addButtons(main.getHideAnnotations());
        addButtons(main.getAddBookmark(), main.getAddComment());
        addButtons(main.getRunAnalysis(), main.getTransforms(), main.getDebugMethod(), main.getScratchPad());
        addButtons(main.getRefresh());
        commands.onStateChange(this::showState);
        EventBus.getInstance().register(LiveSessionEvent.class, event -> showState());
        showState();
    }

    private void addViewModes(EditorPanel editor)
    {
        viewModes.setToolTipText("How the class in front is shown");
        viewModes.addActionListener(event ->
        {
            ViewMode mode = viewModes.getSelectedViewMode();
            if (mode != editor.getViewMode())
            {
                editor.setViewMode(mode);
            }
        });
        add(viewModes);
        addSeparator();
    }

    private void addButtons(Command... several)
    {
        for (Command command : several)
        {
            Icon icon = Icons.getIcon(command.getIcon());
            AbstractButton button = command.isToggle() ? new JToggleButton(icon) : createButton(icon);
            button.setToolTipText(command.getTitle() + (command.getKey() == null ? "" : " (" + KeyNames.of(command.getKey()) + ")"));
            button.setFocusable(false);
            button.setBorderPainted(false);
            button.setPreferredSize(BUTTON);
            button.addActionListener(event -> commands.run(command));
            buttons.put(command, button);
            add(button);
        }
        addSeparator();
    }

    private static JButton createButton(Icon icon)
    {
        JButton button = new JButton(icon);
        button.setFocusable(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setPreferredSize(BUTTON);
        ThemeStyles.addFillHoverEffect(button);
        return button;
    }

    private void showState()
    {
        viewModes.setLiveViewsAvailable(LiveAttachService.getInstance().isAttached());
        buttons.forEach((command, button) ->
        {
            button.setVisible(command.getShown().getAsBoolean());
            button.setSelected(command.isToggle() && command.getChosen().getAsBoolean());
        });
    }

    void showViewMode(ViewMode mode)
    {
        viewModes.setSelectedViewMode(mode);
    }

    /**
     * Adds the button of a plugin after the others.
     *
     * @param icon its icon
     * @param tooltip what it says about itself
     * @param action what it does
     * @return the button, to take it out again
     */
    public JButton addPluginButton(Icon icon, String tooltip, Runnable action)
    {
        JButton button = createButton(icon);
        button.setToolTipText(tooltip);
        button.addActionListener(event -> action.run());
        add(button);
        revalidate();
        repaint();
        return button;
    }

    /**
     * Takes the button of a plugin out.
     *
     * @param button the button
     */
    public void removePluginButton(JButton button)
    {
        remove(button);
        revalidate();
        repaint();
    }

    @Override
    public void updateUI()
    {
        super.updateUI();
        setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));
    }
}
