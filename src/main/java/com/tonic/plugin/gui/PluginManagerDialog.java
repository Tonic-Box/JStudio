package com.tonic.plugin.gui;

import com.tonic.plugin.api.PluginInfo;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JDialog;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Frame;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.function.Consumer;

/** The modal dialog listing the GUI plugins, where the user enables, disables or reloads them and reads load errors. */
public final class PluginManagerDialog extends JDialog
{

    private final DefaultListModel<LoadedPlugin> model = new DefaultListModel<>();
    private final JList<LoadedPlugin> list = new JList<>(model);
    private final JTextArea details = new JTextArea();
    private final JButton enableButton = new JButton("Enable");
    private final JButton disableButton = new JButton("Disable");
    private final JButton reloadButton = new JButton("Reload");

    /**
     * Creates the dialog, filled with the current plugins and centred on its owner.
     *
     * @param owner the window the dialog is modal to
     */
    public PluginManagerDialog(Frame owner)
    {
        super(owner, "Plugins", true);
        buildUi();
        refresh();
        setSize(720, 440);
        setLocationRelativeTo(owner);
    }

    private void buildUi()
    {
        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new PluginCellRenderer());
        list.addListSelectionListener(e ->
        {
            if (!e.getValueIsAdjusting())
            {
                onSelectionChanged();
            }
        });

        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setFont(JStudioTheme.getCodeFont(12));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(list), new JScrollPane(details));
        split.setResizeWeight(0.45);
        content.add(split, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);

        JPanel left = new JPanel();
        left.setOpaque(false);
        enableButton.addActionListener(e -> withSelection(GuiPluginManager.getInstance()::enable));
        disableButton.addActionListener(e -> withSelection(GuiPluginManager.getInstance()::disable));
        reloadButton.addActionListener(e -> withSelection(selected -> GuiPluginManager.getInstance().reload(selected, this::refresh)));
        left.add(enableButton);
        left.add(disableButton);
        left.add(reloadButton);

        JPanel right = new JPanel();
        right.setOpaque(false);
        JButton reloadAll = new JButton("Reload All");
        reloadAll.addActionListener(e ->
        {
            GuiPluginManager.getInstance().reloadAll(this::refresh);
            refresh();
        });
        JButton openFolder = new JButton("Open Folder");
        openFolder.addActionListener(e -> openPluginsFolder(this));
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        right.add(reloadAll);
        right.add(openFolder);
        right.add(Box.createHorizontalStrut(12));
        right.add(close);

        buttons.add(left, BorderLayout.WEST);
        buttons.add(right, BorderLayout.EAST);
        content.add(buttons, BorderLayout.SOUTH);

        setContentPane(content);
    }

    private void withSelection(Consumer<LoadedPlugin> action)
    {
        LoadedPlugin selected = list.getSelectedValue();
        if (selected == null)
        {
            return;
        }
        action.accept(selected);
        refresh();
    }

    private void refresh()
    {
        LoadedPlugin previouslySelected = list.getSelectedValue();
        model.clear();
        for (LoadedPlugin lp : GuiPluginManager.getInstance().getPlugins())
        {
            model.addElement(lp);
        }
        if (previouslySelected != null)
        {
            int index = indexOfId(previouslySelected.info.getId());
            if (index >= 0)
            {
                list.setSelectedIndex(index);
            }
        }
        else if (!model.isEmpty())
        {
            list.setSelectedIndex(0);
        }
        onSelectionChanged();
    }

    private int indexOfId(String id)
    {
        for (int i = 0; i < model.size(); i++)
        {
            if (model.get(i).info.getId().equals(id))
            {
                return i;
            }
        }
        return -1;
    }

    private void onSelectionChanged()
    {
        LoadedPlugin selected = list.getSelectedValue();
        if (selected == null)
        {
            details.setText("");
            enableButton.setEnabled(false);
            disableButton.setEnabled(false);
            reloadButton.setEnabled(false);
            return;
        }
        details.setText(describe(selected));
        details.setCaretPosition(0);
        enableButton.setEnabled(selected.isUi() && selected.state != LoadedPlugin.State.ENABLED);
        disableButton.setEnabled(selected.state == LoadedPlugin.State.ENABLED);
        reloadButton.setEnabled(true);
    }

    private static String describe(LoadedPlugin lp)
    {
        PluginInfo info = lp.info;
        StringBuilder sb = new StringBuilder();
        sb.append("Name:    ").append(info.getName()).append('\n');
        sb.append("Id:      ").append(info.getId()).append('\n');
        if (!info.getVersion().isEmpty())
        {
            sb.append("Version: ").append(info.getVersion()).append('\n');
        }
        if (info.getAuthor() != null && !info.getAuthor().isEmpty())
        {
            sb.append("Author:  ").append(info.getAuthor()).append('\n');
        }
        sb.append("State:   ").append(lp.state.getLabel()).append('\n');
        sb.append("Jar:     ").append(lp.jar.getName()).append('\n');
        if (info.getDescription() != null && !info.getDescription().isEmpty())
        {
            sb.append('\n').append(info.getDescription()).append('\n');
        }
        if (lp.state == LoadedPlugin.State.NOT_UI)
        {
            sb.append("\nThis plugin has no part in the window. Run it on a target from the command line:\n");
            sb.append("java -jar JStudio.jar --cli run <target> -p \"").append(lp.jar.getPath()).append("\"\n");
        }
        if (lp.error != null)
        {
            sb.append("\n--- Error ---\n").append(stackTrace(lp.error));
        }
        return sb.toString();
    }

    private static String stackTrace(Throwable t)
    {
        StringWriter writer = new StringWriter();
        t.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    /**
     * Opens the folder of the plugins in the file manager of the system.
     *
     * @param parent what a failure is shown over
     */
    public static void openPluginsFolder(Component parent)
    {
        File folder = GuiPluginManager.getInstance().pluginsDir();
        try
        {
            Desktop.getDesktop().open(folder);
        }
        catch (IOException | UnsupportedOperationException failure)
        {
            JOptionPane.showMessageDialog(parent, "The folder cannot be opened here. It is " + folder, "Plugins Folder", JOptionPane.WARNING_MESSAGE);
        }
    }

    private static final class PluginCellRenderer extends DefaultListCellRenderer
    {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            LoadedPlugin lp = (LoadedPlugin) value;
            String version = lp.info.getVersion().isEmpty() ? "" : "  v" + lp.info.getVersion();
            setText(lp.info.getName() + version + "   [" + lp.state.getLabel() + "]");
            setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
            if (!isSelected)
            {
                setForeground(stateColor(lp.state));
                setBackground(JStudioTheme.getBgSecondary());
            }
            return this;
        }

        private static java.awt.Color stateColor(LoadedPlugin.State state)
        {
            switch (state)
            {
                case ENABLED:
                    return JStudioTheme.getSuccess();
                case ERROR:
                    return JStudioTheme.getError();
                case NOT_UI:
                    return JStudioTheme.getTextDisabled();
                default:
                    return JStudioTheme.getTextSecondary();
            }
        }
    }
}
