package com.tonic.plugin.gui;

import com.tonic.plugin.api.ui.NavigatorAction;
import com.tonic.plugin.api.ui.NavigatorActionProvider;
import com.tonic.plugin.api.ui.Registration;
import com.tonic.plugin.api.ui.UiApi;
import com.tonic.service.ConsoleLogService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.command.Command;
import com.tonic.ui.bottom.BottomPanel;
import com.tonic.ui.core.component.ToolWindowPane;
import com.tonic.ui.editor.EditorPanel;
import com.tonic.ui.navigator.NavigatorPanel;
import com.tonic.util.Failures;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import java.util.ArrayList;
import java.util.List;

final class UiApiImpl implements UiApi
{

    private static final int PLUGINS = Integer.MAX_VALUE;

    private final MainFrame frame;
    private final String pluginName;
    private final List<Registration> contributions;

    UiApiImpl(MainFrame frame, String pluginName, List<Registration> contributions)
    {
        this.frame = frame;
        this.pluginName = pluginName;
        this.contributions = contributions;
    }

    @Override
    public Registration addToolWindow(String name, JComponent component)
    {
        ToolWindowPane dock = frame.getRightToolWindow();
        String actual = uniqueToolName(dock, name);
        dock.addTool(actual, component);
        return record(() -> dock.removeTool(actual));
    }

    @Override
    public Registration openCenterView(String id, String title, Icon icon, JComponent view)
    {
        EditorPanel editor = frame.getEditorPanel();
        editor.openCustomView(id, title, icon, view);
        return record(() -> editor.closeCustomView(id));
    }

    @Override
    public Registration addBottomTab(String title, JComponent component)
    {
        BottomPanel bottom = frame.getSidePanel();
        bottom.addPluginTab(title, component);
        return record(() -> bottom.removePluginTab(component));
    }

    @Override
    public Registration addMenuItem(String menuName, String itemText, Runnable action)
    {
        Command command = Command.builder().menu(menuName).group(PLUGINS).name(itemText).action(() -> runGuarded(action)).build();
        frame.getCommands().add(command);
        return record(() -> frame.getCommands().remove(command));
    }

    @Override
    public Registration addToolbarButton(Icon icon, String tooltip, Runnable action)
    {
        JButton button = frame.getToolbar().addPluginButton(icon, tooltip, () -> runGuarded(action));
        return record(() -> frame.getToolbar().removePluginButton(button));
    }

    @Override
    public Registration addNavigatorAction(NavigatorActionProvider provider)
    {
        NavigatorPanel navigator = frame.getNavigatorPanel();
        NavigatorActionProvider guarded = context ->
        {
            List<NavigatorAction> raw = provider.actionsFor(context);
            if (raw == null)
            {
                return new ArrayList<>();
            }
            List<NavigatorAction> wrapped = new ArrayList<>(raw.size());
            for (NavigatorAction action : raw)
            {
                wrapped.add(new NavigatorAction(action.label(), () -> runGuarded(action.action())));
            }
            return wrapped;
        };
        navigator.addActionProvider(guarded);
        return record(() -> navigator.removeActionProvider(guarded));
    }

    @Override
    public void setStatus(String message)
    {
        frame.getStatusBar().setMessage(message);
    }

    private Registration record(Registration registration)
    {
        Registration once = new Registration()
        {
            private boolean removed;

            @Override
            public void remove()
            {
                if (removed)
                {
                    return;
                }
                removed = true;
                registration.remove();
            }
        };
        contributions.add(once);
        return once;
    }

    private void runGuarded(Runnable action)
    {
        try
        {
            action.run();
        }
        catch (Throwable t)
        {
            ConsoleLogService.getInstance().error("An action of the plugin " + pluginName + " failed", t);
            JOptionPane.showMessageDialog(frame, "An action of the plugin " + pluginName + " failed:\n" + Failures.describe(t), "Plugin Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String uniqueToolName(ToolWindowPane dock, String name)
    {
        if (!dock.hasTool(name))
        {
            return name;
        }
        int n = 2;
        while (dock.hasTool(name + " (" + n + ")"))
        {
            n++;
        }
        return name + " (" + n + ")";
    }
}
