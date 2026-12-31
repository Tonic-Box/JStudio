package com.tonic.ui.live.scanner;

import com.tonic.event.EventBus;
import com.tonic.event.events.FindUsagesEvent;
import com.tonic.live.LiveSession;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.ScanLocation;
import com.tonic.live.protocol.ScanPage;
import com.tonic.live.protocol.ScanQuery;
import com.tonic.live.value.TypeNames;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.ThemedJTable;
import com.tonic.ui.core.component.WrapLayout;
import com.tonic.ui.editor.ViewMode;
import com.tonic.service.debug.ObjectReach;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JCheckBox;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/** A Cheat-Engine-style value scanner over the attached JVM whose matches narrow scan by scan and can be written, frozen or pinned. */
public final class LiveValueScannerPanel extends ThemedJPanel
{

    private static final int REFRESH_MS = 700;
    private static final int MAX_VISITED = 2_000_000;
    private static final int MAX_MATCHES = 50_000;
    private static final int PAGE_LIMIT = 2_000;

    private static final int[] VALUE_TYPES =
            {
                    LiveProtocol.SCAN_INT, LiveProtocol.SCAN_LONG, LiveProtocol.SCAN_SHORT, LiveProtocol.SCAN_BYTE,
                    LiveProtocol.SCAN_CHAR, LiveProtocol.SCAN_FLOAT, LiveProtocol.SCAN_DOUBLE, LiveProtocol.SCAN_NUMBER,
                    LiveProtocol.SCAN_BOOLEAN, LiveProtocol.SCAN_STRING
            };
    private static final String[] VALUE_TYPE_NAMES =
            {
                    "int", "long", "short", "byte", "char", "float", "double", "(number)", "boolean", "String"
            };

    private static final int[] SCAN_KINDS =
            {
                    LiveProtocol.SCANKIND_EXACT, LiveProtocol.SCANKIND_GREATER, LiveProtocol.SCANKIND_LESS,
                    LiveProtocol.SCANKIND_BETWEEN, LiveProtocol.SCANKIND_UNKNOWN
            };
    private static final String[] SCAN_KIND_NAMES = {"Exact", "Greater", "Less", "Between", "Unknown"};

    private static final int[] COMPARATORS =
            {
                    LiveProtocol.CMP_EXACT, LiveProtocol.CMP_CHANGED, LiveProtocol.CMP_UNCHANGED, LiveProtocol.CMP_INCREASED,
                    LiveProtocol.CMP_DECREASED, LiveProtocol.CMP_INCREASED_BY, LiveProtocol.CMP_DECREASED_BY,
                    LiveProtocol.CMP_GREATER, LiveProtocol.CMP_LESS, LiveProtocol.CMP_BETWEEN
            };
    private static final String[] COMPARATOR_NAMES =
            {
                    "Exact", "Changed", "Unchanged", "Increased", "Decreased", "Increased by", "Decreased by",
                    "Greater", "Less", "Between"
            };

    private final MainFrame mainFrame;
    private final LiveProject live;
    private final LiveSession session;

    private final JComboBox<String> valueTypeCombo = new JComboBox<>(VALUE_TYPE_NAMES);
    private final JComboBox<String> scanKindCombo = new JComboBox<>(SCAN_KIND_NAMES);
    private final JComboBox<String> comparatorCombo = new JComboBox<>(COMPARATOR_NAMES);
    private final JTextField valueField = new JTextField(8);
    private final JTextField value2Field = new JTextField(8);
    private final JTextField pkgFilterField = new JTextField(8);
    private final JTextField scopeClassField = new JTextField(8);
    private final JCheckBox includeJdkCheckbox = new JCheckBox("Include Java internals");
    private final JButton firstScanButton = new JButton("First Scan");
    private final JButton nextScanButton = new JButton("Next Scan");
    private final JButton newScanButton = new JButton("New Scan");
    private final JLabel statusLabel = new JLabel("Ready.");

    private final List<ScanLocation> resultRows = new ArrayList<>();
    private final DefaultTableModel resultModel = new DefaultTableModel(new Object[]{"Location", "Value", "Type"}, 0)
    {
        @Override
        public boolean isCellEditable(int row, int column)
        {
            return false;
        }
    };
    private final ThemedJTable resultTable = new ThemedJTable(resultModel);

    private final List<ScanLocation> watchRows = new ArrayList<>();
    private final DefaultTableModel watchModel = new DefaultTableModel(new Object[]{"Location", "Value", "Frozen?"}, 0)
    {
        @Override
        public boolean isCellEditable(int row, int column)
        {
            return false;
        }
    };
    private final ThemedJTable watchTable = new ThemedJTable(watchModel);
    private final JTextField watchValueField = new JTextField(8);
    private final JButton freezeButton = new JButton("Freeze");

    private final Timer timer = new Timer(REFRESH_MS, e -> refreshValues());

    private boolean scanned;
    private boolean scanInFlight;
    private boolean refreshInFlight;

    /**
     * Builds the scanner; results refresh on a timer while the panel is in a window.
     *
     * @param mainFrame the main window, used to link a match's field into the static tools
     * @param live the JVM to scan and its project
     */
    public LiveValueScannerPanel(MainFrame mainFrame, LiveProject live)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.mainFrame = mainFrame;
        this.live = live;
        this.session = live.getSession();

        add(buildScanBar(), BorderLayout.NORTH);
        add(buildResults(), BorderLayout.CENTER);
        add(buildWatch(), BorderLayout.SOUTH);

        updateButtons();
    }

    private ThemedJPanel buildScanBar()
    {
        valueTypeCombo.setFocusable(false);
        valueTypeCombo.setToolTipText("The kind of field to search for. \"(number)\" matches any numeric field type.");
        scanKindCombo.setFocusable(false);
        scanKindCombo.setToolTipText("How to match: an exact value, a range, or Unknown (record everything, then narrow).");
        scanKindCombo.addActionListener(e -> updateValueFields());
        comparatorCombo.addActionListener(e -> updateValueFields());
        comparatorCombo.setFocusable(false);
        comparatorCombo.setToolTipText("How the next scan compares each kept field to its previous value.");
        valueField.setToolTipText("The value to search for.");
        value2Field.setToolTipText("The largest value to accept.");
        pkgFilterField.setToolTipText("Limit the search to a package (internal form, e.g. com/foo); blank searches all app classes.");
        scopeClassField.setToolTipText("Looks only into the objects of this class, such as com.foo.Bar. Needs the debugger to be connected.");
        firstScanButton.setFocusable(false);
        firstScanButton.addActionListener(e -> firstScan());
        firstScanButton.setToolTipText("Walk the live heap and keep every field matching the value.");
        nextScanButton.setFocusable(false);
        nextScanButton.addActionListener(e -> nextScan());
        nextScanButton.setToolTipText("Re-read the kept fields and narrow them by the comparator.");
        newScanButton.setFocusable(false);
        newScanButton.addActionListener(e -> newScan());
        newScanButton.setToolTipText("Clear all results and start over.");
        statusLabel.setForeground(JStudioTheme.getTextSecondary());
        statusLabel.setFont(JStudioTheme.getUIFont(11));

        ThemedJPanel values = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout(4, 0));
        value2Field.setVisible(false);
        values.add(valueField, BorderLayout.CENTER);
        values.add(value2Field, BorderLayout.EAST);

        ThemedJPanel first = new ThemedJPanel(BackgroundStyle.PRIMARY, new WrapLayout(FlowLayout.LEFT, 4, 0));
        first.add(firstScanButton);
        first.add(newScanButton);
        includeJdkCheckbox.setFocusable(false);
        includeJdkCheckbox.setToolTipText("Off: only values reachable through your app's classes. On: also report values held directly in JDK/library internals (slower, noisier).");
        first.add(includeJdkCheckbox);

        ThemedJPanel next = new ThemedJPanel(BackgroundStyle.PRIMARY, new WrapLayout(FlowLayout.LEFT, 4, 0));
        next.add(comparatorCombo);
        next.add(nextScanButton);

        ThemedJPanel bar = new ThemedJPanel(BackgroundStyle.PRIMARY, new GridBagLayout());
        addRow(bar, 0, "Value type:", valueTypeCombo);
        addRow(bar, 1, "Scan:", scanKindCombo);
        addRow(bar, 2, "Value:", values);
        addRow(bar, 3, "Package:", pkgFilterField);
        addRow(bar, 4, "Class scope:", scopeClassField);
        addRow(bar, 5, "", first);
        addRow(bar, 6, "Narrow by:", next);
        addRow(bar, 7, "", statusLabel);
        return bar;
    }

    private void addRow(ThemedJPanel bar, int row, String name, Component content)
    {
        GridBagConstraints at = new GridBagConstraints();
        at.insets = new Insets(2, 5, 2, 4);
        at.gridy = row;
        at.anchor = GridBagConstraints.EAST;
        bar.add(label(name), at);
        at.gridx = 1;
        at.weightx = 1;
        at.fill = GridBagConstraints.HORIZONTAL;
        bar.add(content, at);
    }

    private JLabel label(String text)
    {
        JLabel l = new JLabel(text);
        l.setForeground(JStudioTheme.getTextSecondary());
        return l;
    }

    private ThemedJScrollPane buildResults()
    {
        resultTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultTable.getColumnModel().getColumn(0).setPreferredWidth(280);
        resultTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        resultTable.getColumnModel().getColumn(2).setPreferredWidth(80);
        resultTable.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2)
                {
                    ScanLocation loc = selectedResult();
                    if (loc != null)
                    {
                        decompileOwner(loc);
                    }
                }
            }

            @Override
            public void mousePressed(MouseEvent e)
            {
                maybePopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e)
            {
                maybePopup(e);
            }
        });
        return new ThemedJScrollPane(resultTable);
    }

    private ThemedJPanel buildWatch()
    {
        ThemedJPanel panel = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());

        JLabel header = new JLabel("Watch / Freeze");
        header.setFont(JStudioTheme.getUIFont(11));
        header.setForeground(JStudioTheme.getTextSecondary());
        panel.add(header, BorderLayout.NORTH);

        watchTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        watchTable.getColumnModel().getColumn(0).setPreferredWidth(280);
        watchTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        watchTable.getColumnModel().getColumn(2).setPreferredWidth(70);
        ThemedJScrollPane scroll = new ThemedJScrollPane(watchTable);
        scroll.setPreferredSize(new java.awt.Dimension(0, 140));
        panel.add(scroll, BorderLayout.CENTER);

        ThemedJPanel south = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton setValueButton = new JButton("Set value");
        setValueButton.setFocusable(false);
        setValueButton.addActionListener(e -> setWatchValue());
        freezeButton.setFocusable(false);
        freezeButton.addActionListener(e -> toggleWatchFreeze());
        south.add(new JLabel("Value:"));
        south.add(watchValueField);
        south.add(setValueButton);
        south.add(freezeButton);
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        timer.start();
    }

    @Override
    public void removeNotify()
    {
        timer.stop();
        super.removeNotify();
    }

    /**
     * Pre-fills the scan bar with a value to scan for.
     *
     * @param valueType the protocol value type to select; left unchanged if unknown
     * @param value the value text, or null for none
     * @param pkgFilter the package filter, or null for none
     */
    public void seed(int valueType, String value, String pkgFilter)
    {
        for (int i = 0; i < VALUE_TYPES.length; i++)
        {
            if (VALUE_TYPES[i] == valueType)
            {
                valueTypeCombo.setSelectedIndex(i);
                break;
            }
        }
        scanKindCombo.setSelectedIndex(0);
        valueField.setText(value != null ? value : "");
        pkgFilterField.setText(pkgFilter != null ? pkgFilter : "");
        updateValueFields();
    }

    private void firstScan()
    {
        Renames toJvm = live.getNames().toJvm();
        String scopeClass = toJvm.classAfter(scopeClassField.getText().trim().replace('.', '/'));
        ScanQuery.ScanQueryBuilder query = ScanQuery.builder().valueType(VALUE_TYPES[valueTypeCombo.getSelectedIndex()]).scanKind(SCAN_KINDS[scanKindCombo.getSelectedIndex()]).value(valueField.getText()).upperValue(value2Field.getText());
        query.packagePrefix(pkgFilterField.getText().trim().replace('.', '/')).userClassesOnly(!includeJdkCheckbox.isSelected()).maxVisited(MAX_VISITED).maxMatches(MAX_MATCHES).pageSize(PAGE_LIMIT);

        scanInFlight = true;
        statusLabel.setText("Scanning...");
        updateButtons();
        SwingWorkers.run(() -> ObjectReach.scanFirst(session, query, scopeClass), page ->
        {
            scanInFlight = false;
            scanned = true;
            applyResults(page);
            updateButtons();
        }, err ->
        {
            scanInFlight = false;
            statusLabel.setText("Scan failed: " + Failures.describe(err));
            updateButtons();
        });
    }

    private void nextScan()
    {
        int comparator = COMPARATORS[comparatorCombo.getSelectedIndex()];
        String value = valueField.getText();
        String value2 = value2Field.getText();

        scanInFlight = true;
        statusLabel.setText("Scanning...");
        updateButtons();
        SwingWorkers.run(() -> session.scanNext(comparator, value, value2, PAGE_LIMIT), page ->
        {
            scanInFlight = false;
            applyResults(page);
            updateButtons();
        }, err ->
        {
            scanInFlight = false;
            statusLabel.setText("Scan failed: " + Failures.describe(err));
            updateButtons();
        });
    }

    private void newScan()
    {
        scanInFlight = true;
        updateButtons();
        SwingWorkers.run(() ->
        {
            session.scanClear();
            return null;
        }, ignored ->
        {
            scanInFlight = false;
            scanned = false;
            resultRows.clear();
            resultModel.setRowCount(0);
            watchRows.clear();
            watchModel.setRowCount(0);
            statusLabel.setText("Cleared. Ready for a new scan.");
            updateButtons();
        }, err ->
        {
            scanInFlight = false;
            statusLabel.setText("Clear failed: " + Failures.describe(err));
            updateButtons();
        });
    }

    private void applyResults(ScanPage page)
    {
        resultRows.clear();
        resultModel.setRowCount(0);
        for (ScanLocation loc : page.getLocations())
        {
            resultRows.add(loc);
            resultModel.addRow(new Object[]{pathOf(loc), loc.getValue(), TypeNames.simple(loc.getFieldDesc())});
        }
        StringBuilder text = new StringBuilder();
        text.append(page.getTotal()).append(" match").append(page.getTotal() == 1 ? "" : "es");
        if (page.getLocations().size() < page.getTotal())
        {
            text.append(" (showing ").append(page.getLocations().size()).append(")");
        }
        if (!page.getEnd().getNote().isEmpty())
        {
            text.append(" (").append(page.getEnd().getNote()).append(")");
        }
        statusLabel.setText(text.toString());
    }

    private void refreshValues()
    {
        if (scanInFlight || refreshInFlight)
        {
            return;
        }
        refreshInFlight = true;
        SwingWorkers.run(() -> new RefreshData(scanned ? session.scanRead(false, PAGE_LIMIT) : null, session.scanRead(true, PAGE_LIMIT)), data ->
        {
            refreshInFlight = false;
            if (data.active != null)
            {
                applyValueColumn(resultRows, resultModel, data.active, false);
            }
            applyWatch(data.pinned);
        }, err -> refreshInFlight = false);
    }

    private void applyValueColumn(List<ScanLocation> rows, DefaultTableModel model, ScanPage page, boolean frozenColumn)
    {
        List<ScanLocation> locations = page.getLocations();
        int n = Math.min(rows.size(), Math.min(model.getRowCount(), locations.size()));
        for (int i = 0; i < n; i++)
        {
            ScanLocation loc = locations.get(i);
            if (loc.getId() == rows.get(i).getId())
            {
                rows.set(i, loc);
                model.setValueAt(loc.getValue(), i, 1);
                if (frozenColumn)
                {
                    model.setValueAt(loc.isFrozen() ? "yes" : "", i, 2);
                }
            }
        }
    }

    private void applyWatch(ScanPage page)
    {
        List<ScanLocation> locations = page.getLocations();
        if (locations.size() == watchRows.size())
        {
            applyValueColumn(watchRows, watchModel, page, true);
            return;
        }
        int selectedRow = watchTable.getSelectedRow();
        watchRows.clear();
        watchModel.setRowCount(0);
        for (ScanLocation loc : locations)
        {
            watchRows.add(loc);
            watchModel.addRow(new Object[]{pathOf(loc), loc.getValue(), loc.isFrozen() ? "yes" : ""});
        }
        if (selectedRow >= 0 && selectedRow < watchRows.size())
        {
            watchTable.setRowSelectionInterval(selectedRow, selectedRow);
        }
    }

    private void setWatchValue()
    {
        ScanLocation loc = selectedWatch();
        if (loc != null)
        {
            writeValue(loc, watchValueField.getText());
        }
    }

    private void toggleWatchFreeze()
    {
        ScanLocation loc = selectedWatch();
        if (loc != null)
        {
            String typed = watchValueField.getText();
            freezeLocation(loc, !loc.isFrozen(), typed.isBlank() ? loc.getValue() : typed);
        }
    }

    private void writeValue(ScanLocation loc, String text)
    {
        SwingWorkers.run(() -> session.scanWrite(loc.getId(), text), newValue -> statusLabel.setText("Set " + pathOf(loc) + " = " + newValue), err -> statusLabel.setText("Write failed: " + Failures.describe(err)));
    }

    private void freezeLocation(ScanLocation loc, boolean on, String text)
    {
        SwingWorkers.run(() ->
        {
            if (on)
            {
                session.scanFreeze(loc.getId(), text);
            }
            else
            {
                session.scanUnfreeze(loc.getId());
            }
            return null;
        }, ignored -> statusLabel.setText((on ? "Froze " : "Unfroze ") + pathOf(loc)), err -> statusLabel.setText("Freeze failed: " + Failures.describe(err)));
    }

    private void pinLocation(ScanLocation loc)
    {
        SwingWorkers.run(() ->
        {
            session.scanPin(loc.getId(), true);
            return null;
        }, ignored -> statusLabel.setText("Added " + pathOf(loc) + " to watch"), err -> statusLabel.setText("Pin failed: " + Failures.describe(err)));
    }

    private void maybePopup(MouseEvent e)
    {
        if (!e.isPopupTrigger())
        {
            return;
        }
        int row = resultTable.rowAtPoint(e.getPoint());
        if (row < 0 || row >= resultRows.size())
        {
            return;
        }
        resultTable.setRowSelectionInterval(row, row);
        ScanLocation loc = resultRows.get(row);
        buildLaunchpad(loc).show(resultTable, e.getX(), e.getY());
    }

    private JPopupMenu buildLaunchpad(ScanLocation loc)
    {
        JPopupMenu menu = new JPopupMenu();

        ClassEntryModel owner = ownerOf(loc);
        FieldEntryModel field = fieldOf(loc);

        JMenuItem findUsages = new JMenuItem("Find usages");
        findUsages.setEnabled(field != null);
        findUsages.addActionListener(e -> EventBus.getInstance().post(FindUsagesEvent.forField(this, owner.getClassName(), field.getName(), field.getDescriptor())));
        menu.add(findUsages);

        JMenuItem decompile = new JMenuItem("Decompile owner");
        decompile.setEnabled(owner != null);
        decompile.addActionListener(e -> decompileOwner(loc));
        menu.add(decompile);

        JMenuItem rename = new JMenuItem("Rename field...");
        rename.setEnabled(field != null);
        rename.addActionListener(e -> mainFrame.getRenameActions().renameField(field));
        menu.add(rename);

        JMenuItem callGraph = new JMenuItem("Call graph");
        callGraph.setEnabled(owner != null);
        callGraph.addActionListener(e -> mainFrame.getEditorPanel().openClass(owner, ViewMode.CALLGRAPH));
        menu.add(callGraph);

        menu.addSeparator();

        JMenuItem setValue = new JMenuItem("Set value...");
        setValue.addActionListener(e ->
        {
            String text = javax.swing.JOptionPane.showInputDialog(this, "New value for " + pathOf(loc) + ":", loc.getValue());
            if (text != null)
            {
                writeValue(loc, text);
            }
        });
        menu.add(setValue);

        JMenuItem freeze = new JMenuItem(loc.isFrozen() ? "Unfreeze" : "Freeze");
        freeze.addActionListener(e -> freezeLocation(loc, !loc.isFrozen(), loc.getValue()));
        menu.add(freeze);

        JMenuItem watch = new JMenuItem("Add to watch");
        watch.addActionListener(e -> pinLocation(loc));
        menu.add(watch);

        return menu;
    }

    private void decompileOwner(ScanLocation loc)
    {
        ClassEntryModel owner = ownerOf(loc);
        if (owner == null)
        {
            statusLabel.setText("Class not in project: " + loc.getDeclaringClass());
            return;
        }
        mainFrame.getEditorPanel().openClass(owner, ViewMode.SOURCE);
        FieldEntryModel field = fieldOf(loc);
        if (field != null)
        {
            mainFrame.getEditorPanel().scrollToField(field);
        }
    }

    private String pathOf(ScanLocation loc)
    {
        LiveNames names = live.getNames();
        String place = loc.hasField() ? "." + names.toProject().memberAfter(new MemberName(loc.getDeclaringClass(), loc.getFieldName(), loc.getFieldDesc())).getName() : loc.getFieldName();
        String owner = loc.getObject().isEmpty() ? names.toProject().classAfter(loc.getDeclaringClass()).replace('/', '.') : names.valueInProject(loc.getObject());
        return owner.substring(owner.lastIndexOf('.') + 1) + place;
    }

    private ClassEntryModel ownerOf(ScanLocation loc)
    {
        return loc.hasField() ? live.getProject().getClass(live.getNames().toProject().classAfter(loc.getDeclaringClass())) : null;
    }

    private FieldEntryModel fieldOf(ScanLocation loc)
    {
        ClassEntryModel owner = ownerOf(loc);
        MemberName field = live.getNames().toProject().memberAfter(new MemberName(loc.getDeclaringClass(), loc.getFieldName(), loc.getFieldDesc()));
        return owner == null ? null : owner.getField(field.getName(), field.getDescriptor());
    }

    private ScanLocation selectedResult()
    {
        int row = resultTable.getSelectedRow();
        return row >= 0 && row < resultRows.size() ? resultRows.get(row) : null;
    }

    private ScanLocation selectedWatch()
    {
        int row = watchTable.getSelectedRow();
        return row >= 0 && row < watchRows.size() ? watchRows.get(row) : null;
    }

    private void updateValueFields()
    {
        int scanKind = SCAN_KINDS[scanKindCombo.getSelectedIndex()];
        int comparator = COMPARATORS[comparatorCombo.getSelectedIndex()];
        value2Field.setVisible(scanKind == LiveProtocol.SCANKIND_BETWEEN || scanned && comparator == LiveProtocol.CMP_BETWEEN);
        valueField.setEnabled(scanned || scanKind != LiveProtocol.SCANKIND_UNKNOWN);
        valueField.getParent().revalidate();
    }

    private void updateButtons()
    {
        firstScanButton.setEnabled(!scanInFlight);
        newScanButton.setEnabled(!scanInFlight);
        nextScanButton.setEnabled(scanned && !scanInFlight);
        comparatorCombo.setEnabled(scanned && !scanInFlight);
        updateValueFields();
    }

    private static final class RefreshData
    {
        final ScanPage active;
        final ScanPage pinned;

        RefreshData(ScanPage active, ScanPage pinned)
        {
            this.active = active;
            this.pinned = pinned;
        }
    }
}
