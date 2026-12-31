package com.tonic.ui.editor;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.*;
import java.awt.*;
import java.util.function.Function;

/** The view mode picker for class tabs, grouping modes under unselectable headers, with optional Live modes while attached. */
public class ViewModeComboBox extends JComboBox<Object>
{

    public static final String HEADER_PREFIX = "# ";

    /**
     * Creates the picker with every static view mode, Source selected.
     *
     * @param keyNames names the key of a mode, or gives null when it has none
     */
    public ViewModeComboBox(Function<ViewMode, String> keyNames)
    {
        setFont(JStudioTheme.getCodeFont(11));
        setMaximumSize(new Dimension(180, 25));
        setPreferredSize(new Dimension(150, 25));

        addItem(HEADER_PREFIX + "Code");
        addItem(ViewMode.SOURCE);
        addItem(ViewMode.BYTECODE);
        addItem(ViewMode.DUAL);

        addItem(HEADER_PREFIX + "IR");
        addItem(ViewMode.IR);
        addItem(ViewMode.AST);
        addItem(ViewMode.LLVM);

        addItem(HEADER_PREFIX + "Graphing");
        addItem(ViewMode.CFG);
        addItem(ViewMode.PDG);
        addItem(ViewMode.SDG);
        addItem(ViewMode.CPG);
        addItem(ViewMode.CALLGRAPH);

        addItem(HEADER_PREFIX + "Other");
        addItem(ViewMode.CONSTPOOL);
        addItem(ViewMode.ATTRIBUTES);
        addItem(ViewMode.STATISTICS);
        addItem(ViewMode.HEX);

        setRenderer(new ViewModeListCellRenderer(keyNames));
        setSelectedItem(ViewMode.SOURCE);
    }

    private static final String LIVE_HEADER = HEADER_PREFIX + "Live";

    /**
     * Shows or hides the Live Instances and Live Statics modes under a Live header at the top; hiding them while one is selected selects Source.
     *
     * @param available whether a live JVM is attached
     */
    public void setLiveViewsAvailable(boolean available)
    {
        boolean present = false;
        for (int i = 0; i < getItemCount(); i++)
        {
            if (getItemAt(i) == ViewMode.LIVE_INSTANCES)
            {
                present = true;
                break;
            }
        }
        if (available && !present)
        {
            insertItemAt(LIVE_HEADER, 0);
            insertItemAt(ViewMode.LIVE_INSTANCES, 1);
            insertItemAt(ViewMode.LIVE_STATICS, 2);
        }
        else if (!available && present)
        {
            if (getSelectedViewMode().isLive())
            {
                setSelectedItem(ViewMode.SOURCE);
            }
            removeItem(ViewMode.LIVE_STATICS);
            removeItem(ViewMode.LIVE_INSTANCES);
            removeItem(LIVE_HEADER);
        }
    }

    /**
     * Returns the selected view mode.
     *
     * @return the selected mode, or Source when none is selected
     */
    public ViewMode getSelectedViewMode()
    {
        Object selected = getSelectedItem();
        if (selected instanceof ViewMode)
        {
            return (ViewMode) selected;
        }
        return ViewMode.SOURCE;
    }

    /**
     * Selects a view mode.
     *
     * @param mode the mode to select
     */
    public void setSelectedViewMode(ViewMode mode)
    {
        setSelectedItem(mode);
    }

    @Override
    public void setSelectedItem(Object item)
    {
        if (!(item instanceof String) || !((String) item).startsWith(HEADER_PREFIX))
        {
            super.setSelectedItem(item);
        }
    }

    private static final class ViewModeListCellRenderer extends DefaultListCellRenderer
    {
        private final Function<ViewMode, String> keyNames;

        private ViewModeListCellRenderer(Function<ViewMode, String> keyNames)
        {
            this.keyNames = keyNames;
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, false, false);

            if (value instanceof String && ((String) value).startsWith(HEADER_PREFIX))
            {
                String headerText = ((String) value).substring(HEADER_PREFIX.length());
                label.setText(headerText);
                label.setFont(JStudioTheme.getCodeFont(10).deriveFont(Font.BOLD));
                label.setForeground(JStudioTheme.getTextSecondary());
                label.setBackground(JStudioTheme.getBgPrimary());
                label.setBorder(BorderFactory.createEmptyBorder(6, 4, 2, 4));
                label.setEnabled(false);
                return label;
            }

            if (value instanceof ViewMode)
            {
                ViewMode mode = (ViewMode) value;
                String key = keyNames.apply(mode);

                if (key != null && index >= 0)
                {
                    label.setText(String.format("<html><b>%s</b> <span style='color:gray'>(%s)</span></html>", mode.getDisplayName(), key));
                }
                else
                {
                    label.setText(mode.getDisplayName());
                }

                label.setToolTipText(mode.getDescription());
            }

            label.setFont(JStudioTheme.getCodeFont(11));
            label.setBorder(BorderFactory.createEmptyBorder(3, 12, 3, 6));

            if (isSelected)
            {
                label.setBackground(JStudioTheme.getAccent());
                label.setForeground(Color.WHITE);
            }
            else
            {
                label.setBackground(JStudioTheme.getBgSecondary());
                label.setForeground(JStudioTheme.getTextPrimary());
            }

            return label;
        }
    }
}
