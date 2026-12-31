package com.tonic.ui.debug;

import com.tonic.event.EventBus;
import com.tonic.event.events.BreakpointsChangedEvent;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.model.Breakpoint;
import com.tonic.model.CodePlace;
import com.tonic.service.debug.BreakpointService;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.ThemedJTable;
import com.tonic.util.DescriptorParser;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Lists every breakpoint of the project, to turn them on and off, to go to them and to remove them. */
final class BreakpointsPanel extends ThemedJPanel
{
    private static final int ENABLED = 0;
    private static final int ENABLED_WIDTH = 60;
    private static final String[] COLUMNS = {"Enabled", "Class", "Method", "Instruction"};

    private final Breakpoints model = new Breakpoints();
    private final ThemedJTable table = new ThemedJTable(model);
    private final JButton remove = new JButton("Remove");
    private final JButton removeAll = new JButton("Remove All");
    private final JCheckBox muted = new JCheckBox("Ignore all");

    BreakpointsPanel(Consumer<CodePlace> show)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        ThemedJPanel buttons = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, 4, 2));
        buttons.add(remove);
        buttons.add(removeAll);
        buttons.add(muted);
        add(buttons, BorderLayout.NORTH);
        add(new ThemedJScrollPane(table), BorderLayout.CENTER);

        table.getColumnModel().getColumn(ENABLED).setMaxWidth(ENABLED_WIDTH);
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());
        table.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent event)
            {
                int row = table.rowAtPoint(event.getPoint());
                if (event.getClickCount() == 2 && row >= 0 && table.columnAtPoint(event.getPoint()) != ENABLED)
                {
                    show.accept(model.rows.get(row).getPlace());
                }
            }
        });
        muted.setOpaque(false);
        muted.setToolTipText("Let programs run past every breakpoint");
        muted.addActionListener(event -> BreakpointService.getInstance().setMuted(muted.isSelected()));
        remove.addActionListener(event -> selected().forEach(breakpoint -> BreakpointService.getInstance().remove(breakpoint.getPlace())));
        removeAll.addActionListener(event -> BreakpointService.getInstance().clear());

        EventBus.getInstance().register(BreakpointsChangedEvent.class, event -> refresh());
        EventBus.getInstance().register(ProjectLoadedEvent.class, event -> refresh());
        refresh();
    }

    private List<Breakpoint> selected()
    {
        List<Breakpoint> chosen = new ArrayList<>();
        for (int row : table.getSelectedRows())
        {
            chosen.add(model.rows.get(row));
        }
        return chosen;
    }

    private void refresh()
    {
        model.rows = BreakpointService.getInstance().getAll();
        model.fireTableDataChanged();
        muted.setSelected(BreakpointService.getInstance().isMuted());
        updateButtons();
    }

    private void updateButtons()
    {
        remove.setEnabled(table.getSelectedRowCount() > 0);
        removeAll.setEnabled(!model.rows.isEmpty());
    }

    private static final class Breakpoints extends AbstractTableModel
    {
        private transient List<Breakpoint> rows = List.of();

        @Override
        public int getRowCount()
        {
            return rows.size();
        }

        @Override
        public int getColumnCount()
        {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column)
        {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int column)
        {
            return column == ENABLED ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int row, int column)
        {
            return column == ENABLED;
        }

        @Override
        public void setValueAt(Object value, int row, int column)
        {
            BreakpointService.getInstance().setEnabled(rows.get(row).getPlace(), (Boolean) value);
        }

        @Override
        public Object getValueAt(int row, int column)
        {
            CodePlace place = rows.get(row).getPlace();
            switch (column)
            {
                case ENABLED:
                    return rows.get(row).isEnabled();
                case 1:
                    return place.getMethod().getOwner().replace('/', '.');
                case 2:
                    return place.getMethod().getName() + "(" + DescriptorParser.formatMethodParams(place.getMethod().getDescriptor()) + ")";
                default:
                    return String.valueOf(place.getOffset());
            }
        }
    }
}
