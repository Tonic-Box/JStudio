package com.tonic.ui.deobfuscation;

import com.tonic.deobfuscation.CallSites;
import com.tonic.deobfuscation.DeobfuscationService;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.deobfuscation.detection.DecryptorDetector;
import com.tonic.deobfuscation.detection.EncryptedStringDetector;
import com.tonic.deobfuscation.model.DecryptorCandidate;
import com.tonic.deobfuscation.model.DeobfuscationResult;
import com.tonic.deobfuscation.patch.CallSitePatcher;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.ui.core.component.FilterableComboBox;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;
import com.tonic.util.Failures;

import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** The string deobfuscation tool: scans a class for encrypted strings, finds decryptor methods, decrypts and patches the constant pool. */
public class DeobfuscationPanel extends ThemedJPanel
{

    private static final int EVERY_ROW = -1;

    private final EncryptedStringDetector stringDetector;
    private final DecryptorDetector decryptorDetector;
    private final DeobfuscationService deobfuscationService;

    private final ProjectModel projectModel;
    private final FilterableComboBox<ClassFile> classSelector = new FilterableComboBox<>(file -> file.getClassName().replace('/', '.'));
    private ClassFile shownClass;
    private JComboBox<DecryptorCandidate> decryptorSelector;
    private JCheckBox autoDetectCheckbox;
    private JTable resultsTable;
    private ResultsTableModel tableModel;
    private JButton scanButton;
    private JButton decryptSelectedButton;
    private JButton decryptAllButton;
    private JButton applyButton;
    private JLabel statusLabel;
    private JTextArea previewArea;

    private final LatestLoad candidates = new LatestLoad();
    private final LatestLoad work = new LatestLoad();
    private List<DecryptorCandidate> decryptorCandidates = new ArrayList<>();
    private final List<DeobfuscationResult> results = new ArrayList<>();

    /**
     * Builds the panel and lists the project's classes.
     *
     * @param project the project to deobfuscate; may be null
     */
    public DeobfuscationPanel(ProjectModel project)
    {
        super(BackgroundStyle.PRIMARY);
        this.projectModel = project;
        this.stringDetector = new EncryptedStringDetector();
        this.decryptorDetector = new DecryptorDetector();
        this.deobfuscationService = DeobfuscationService.getInstance();

        initializeUI();
        refreshClassList();
    }

    private void initializeUI()
    {
        setLayout(new BorderLayout(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));
        setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));

        add(createToolbar(), BorderLayout.NORTH);
        add(createMainContent(), BorderLayout.CENTER);
        add(createStatusBar(), BorderLayout.SOUTH);
    }

    private JPanel createToolbar()
    {
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        toolbar.setBackground(JStudioTheme.getBgSecondary());
        toolbar.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(4, 4, 4, 4)));

        scanButton = createButton("Scan", true);
        scanButton.addActionListener(e -> performScan());

        decryptSelectedButton = createButton("Decrypt Selected", false);
        decryptSelectedButton.addActionListener(e -> decryptSelected());
        decryptSelectedButton.setEnabled(false);

        decryptAllButton = createButton("Decrypt All", false);
        decryptAllButton.addActionListener(e -> decryptAll());
        decryptAllButton.setEnabled(false);

        applyButton = createButton("Apply Changes", true);
        applyButton.addActionListener(e -> applyChanges());
        applyButton.setEnabled(false);

        toolbar.add(scanButton);
        toolbar.add(decryptSelectedButton);
        toolbar.add(decryptAllButton);
        toolbar.add(Box.createHorizontalStrut(20));
        toolbar.add(applyButton);

        return toolbar;
    }

    private static JButton createButton(String text, boolean primary)
    {
        JButton button = new JButton(text);
        ThemeStyles.styleButton(button, primary);
        return button;
    }

    private JSplitPane createMainContent()
    {
        JPanel leftPanel = createConfigPanel();
        JPanel rightPanel = createResultsPanel();

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        splitPane.setDividerLocation(350);
        splitPane.setResizeWeight(0.3);

        return splitPane;
    }

    private JPanel createConfigPanel()
    {
        JPanel panel = new JPanel(new BorderLayout(5, 5));

        JPanel selectionPanel = new JPanel(new GridBagLayout());
        selectionPanel.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), "Configuration", TitledBorder.LEFT, TitledBorder.TOP, null, JStudioTheme.getTextPrimary()));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        JLabel classLabel = new JLabel("Target Class:");
        selectionPanel.add(classLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1;
        classSelector.addActionListener(e ->
        {
            if (!classSelector.isFiltering() && classSelector.getChosen() != shownClass)
            {
                onClassSelected();
            }
        });
        selectionPanel.add(classSelector, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        autoDetectCheckbox = new JCheckBox("Auto-detect decryptor");
        autoDetectCheckbox.setSelected(true);
        autoDetectCheckbox.addActionListener(e -> decryptorSelector.setEnabled(!autoDetectCheckbox.isSelected()));
        selectionPanel.add(autoDetectCheckbox, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0;
        JLabel decryptorLabel = new JLabel("Decryptor:");
        selectionPanel.add(decryptorLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1;
        decryptorSelector = new JComboBox<>();
        decryptorSelector.setEnabled(false);
        selectionPanel.add(decryptorSelector, gbc);

        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.gridwidth = 2;
        gbc.weighty = 1;
        selectionPanel.add(Box.createVerticalGlue(), gbc);

        panel.add(selectionPanel, BorderLayout.NORTH);

        previewArea = new JTextArea();
        previewArea.setEditable(false);
        previewArea.setBackground(JStudioTheme.getBgSecondary());
        previewArea.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_NORMAL));
        previewArea.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));

        JScrollPane previewScroll = new JScrollPane(previewArea);
        previewScroll.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), "Preview", TitledBorder.LEFT, TitledBorder.TOP, null, JStudioTheme.getTextPrimary()));

        panel.add(previewScroll, BorderLayout.CENTER);

        return panel;
    }

    private JPanel createResultsPanel()
    {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), "Results", TitledBorder.LEFT, TitledBorder.TOP, null, JStudioTheme.getTextPrimary()));

        tableModel = new ResultsTableModel();
        resultsTable = new JTable(tableModel);
        resultsTable.setRowHeight(UIConstants.TABLE_ROW_HEIGHT + 4);

        resultsTable.getColumnModel().getColumn(0).setPreferredWidth(30);
        resultsTable.getColumnModel().getColumn(0).setMaxWidth(40);
        resultsTable.getColumnModel().getColumn(1).setPreferredWidth(100);
        resultsTable.getColumnModel().getColumn(2).setPreferredWidth(150);
        resultsTable.getColumnModel().getColumn(3).setPreferredWidth(150);
        resultsTable.getColumnModel().getColumn(4).setPreferredWidth(80);

        resultsTable.getColumnModel().getColumn(4).setCellRenderer(new StatusCellRenderer());

        resultsTable.getSelectionModel().addListSelectionListener(e ->
        {
            if (!e.getValueIsAdjusting())
            {
                updatePreview();
                updateButtonStates();
            }
        });

        JScrollPane scrollPane = new JScrollPane(resultsTable);
        panel.add(scrollPane, BorderLayout.CENTER);

        return panel;
    }

    private JPanel createStatusBar()
    {
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBackground(JStudioTheme.getBgSecondary());
        statusBar.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(4, 8, 4, 8)));

        statusLabel = new JLabel("Ready");
        statusLabel.setForeground(JStudioTheme.getTextSecondary());
        statusBar.add(statusLabel, BorderLayout.WEST);

        return statusBar;
    }

    private void refreshClassList()
    {
        List<ClassFile> classes = projectModel == null ? List.of() : projectModel.getUserClasses().stream().map(ClassEntryModel::getClassFile).sorted(Comparator.comparing(ClassFile::getClassName)).collect(Collectors.toList());
        classSelector.setAllItems(classes);
        onClassSelected();
    }

    private void onClassSelected()
    {
        work.cancel();
        candidates.cancel();
        scanButton.setEnabled(true);
        show(List.of());
        decryptorSelector.removeAllItems();
        decryptorCandidates = List.of();
        ClassFile selected = classSelector.getChosen();
        shownClass = selected;
        if (selected == null)
        {
            return;
        }

        statusLabel.setText("Looking for decryptors...");
        candidates.run(load -> decryptorDetector.scan(selected), found ->
        {
            decryptorCandidates = found;
            found.forEach(decryptorSelector::addItem);
            statusLabel.setText("Found " + found.size() + " potential decryptors");
        }, failure -> statusLabel.setText("Could not look for decryptors: " + Failures.describe(failure)));
    }

    private void performScan()
    {
        ClassFile selected = classSelector.getChosen();
        if (selected == null)
        {
            JOptionPane.showMessageDialog(this, "Please select a class first", "No Class Selected", JOptionPane.WARNING_MESSAGE);
            return;
        }

        scanButton.setEnabled(false);
        statusLabel.setText("Scanning...");

        work.run(load -> stringDetector.scan(selected), found ->
        {
            scanButton.setEnabled(true);
            show(found.stream().map(suspicious -> new DeobfuscationResult(selected.getClassName(), suspicious.getConstantPoolIndex(), suspicious.getValue())).collect(Collectors.toList()));
            statusLabel.setText("Found " + found.size() + " suspicious strings");
        }, failure ->
        {
            scanButton.setEnabled(true);
            statusLabel.setText("Scan failed: " + Failures.describe(failure));
        });
    }

    private void decryptSelected()
    {
        int[] selectedRows = resultsTable.getSelectedRows();
        if (selectedRows.length == 0) return;

        decryptRows(selectedRows);
    }

    private void decryptAll()
    {
        ClassFile selected = classSelector.getChosen();
        DecryptorCandidate decryptor = getSelectedDecryptor();
        if (selected == null || decryptor == null)
        {
            JOptionPane.showMessageDialog(this, "No decryptor available", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        runDecryption(() -> Map.of(EVERY_ROW, deobfuscationService.decryptCallSites(selected, decryptor)));
    }

    private void decryptRows(int[] rows)
    {
        ClassFile selected = classSelector.getChosen();
        DecryptorCandidate decryptor = getSelectedDecryptor();
        if (selected == null || decryptor == null)
        {
            JOptionPane.showMessageDialog(this, "No decryptor available", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        List<DeobfuscationResult> chosen = new ArrayList<>();
        for (int row : rows)
        {
            chosen.add(results.get(row));
        }
        runDecryption(() ->
        {
            MethodEntry method = decryptor.getMethod();
            List<CallSites.CallSite> sites = CallSites.find(selected, method.getOwnerName(), method.getName(), method.getDesc());
            Map<Integer, List<DeobfuscationResult>> replacements = new LinkedHashMap<>();
            for (int k = 0; k < rows.length; k++)
            {
                replacements.put(rows[k], decryptRow(selected, chosen.get(k), sites, decryptor));
            }
            return replacements;
        });
    }

    private List<DeobfuscationResult> decryptRow(ClassFile classFile, DeobfuscationResult row, List<CallSites.CallSite> sites, DecryptorCandidate decryptor)
    {
        if (row.getCallSite() != null)
        {
            return List.of(deobfuscationService.decrypt(classFile, row.getCallSite(), decryptor));
        }
        List<DeobfuscationResult> decrypted = new ArrayList<>();
        for (CallSites.CallSite site : sites)
        {
            if (site.isResolved() && Arrays.asList(site.getArguments()).contains(row.getOriginalValue()))
            {
                decrypted.add(deobfuscationService.decrypt(classFile, site, decryptor));
            }
        }
        if (decrypted.isEmpty())
        {
            row.setErrorMessage("Not passed to " + decryptor.getSimpleSignature() + " in this class");
            decrypted.add(row);
        }
        return decrypted;
    }

    private void runDecryption(Supplier<Map<Integer, List<DeobfuscationResult>>> decryption)
    {
        decryptSelectedButton.setEnabled(false);
        decryptAllButton.setEnabled(false);
        statusLabel.setText("Decrypting...");

        work.run(load -> decryption.get(), replacements ->
        {
            List<DeobfuscationResult> updated = new ArrayList<>(replacements.getOrDefault(EVERY_ROW, List.of()));
            for (int row = 0; row < results.size() && !replacements.containsKey(EVERY_ROW); row++)
            {
                updated.addAll(replacements.getOrDefault(row, List.of(results.get(row))));
            }
            show(updated);
            statusLabel.setText("Decrypted " + updated.stream().filter(DeobfuscationResult::isSuccess).count() + "/" + updated.size() + " rows");
        }, failure ->
        {
            statusLabel.setText("Decryption failed: " + Failures.describe(failure));
            updateButtonStates();
        });
    }

    private void show(List<DeobfuscationResult> rows)
    {
        results.clear();
        results.addAll(rows);
        tableModel.fireTableDataChanged();
        updatePreview();
        updateButtonStates();
    }

    private void applyChanges()
    {
        ClassFile selected = classSelector.getChosen();
        if (selected == null) return;

        List<DeobfuscationResult> toApply = new ArrayList<>();
        for (DeobfuscationResult result : results)
        {
            if (result.isApplicable() && !result.isApplied())
            {
                toApply.add(result);
            }
        }

        if (toApply.isEmpty())
        {
            JOptionPane.showMessageDialog(this, "There are no decrypted strings to apply. Only a decryptor call that returns the string itself can be replaced by it.", "Nothing to Apply", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(this, "Replace " + toApply.size() + " decryptor calls by the strings they return?", "Confirm Apply", JOptionPane.YES_NO_OPTION);

        if (confirm != JOptionPane.YES_OPTION) return;

        ClassEntryModel entry = projectModel.getClass(selected.getClassName());
        if (entry == null || entry.getClassFile() != selected)
        {
            JOptionPane.showMessageDialog(this, "The class was changed since its strings were decrypted. Scan it again first.", "Class Has Changed", JOptionPane.WARNING_MESSAGE);
            return;
        }

        applyButton.setEnabled(false);
        BackgroundEdit.start(this, projectModel, "Apply decrypted strings", Snapshot.Trigger.DECRYPT, edited ->
        {
            int applied = CallSitePatcher.apply(toApply);
            if (applied > 0)
            {
                entry.bytecodeChanged();
            }
            return applied;
        }, applied ->
        {
            tableModel.fireTableDataChanged();
            statusLabel.setText("Replaced " + applied + " calls by their strings");
            updateButtonStates();
        }, this::updateButtonStates);
    }

    private DecryptorCandidate getSelectedDecryptor()
    {
        if (autoDetectCheckbox.isSelected() && !decryptorCandidates.isEmpty())
        {
            return decryptorCandidates.get(0);
        }
        return (DecryptorCandidate) decryptorSelector.getSelectedItem();
    }

    private void updatePreview()
    {
        int selectedRow = resultsTable.getSelectedRow();
        if (selectedRow < 0 || selectedRow >= results.size())
        {
            previewArea.setText("");
            return;
        }

        DeobfuscationResult result = results.get(selectedRow);
        StringBuilder sb = new StringBuilder();
        sb.append("Location: ").append(result.getLocation()).append("\n\n");
        sb.append("Original:\n").append(result.getOriginalValue()).append("\n\n");

        if (result.isSuccess())
        {
            sb.append("Decrypted:\n").append(result.getDecryptedValue()).append("\n\n");
            sb.append("Time: ").append(result.getExecutionTimeMs()).append("ms");
        }
        else if (result.getErrorMessage() != null)
        {
            sb.append("Error: ").append(result.getErrorMessage());
        }

        previewArea.setText(sb.toString());
        previewArea.setCaretPosition(0);
    }

    private void updateButtonStates()
    {
        boolean hasResults = !results.isEmpty();
        boolean hasSelection = resultsTable.getSelectedRowCount() > 0;
        boolean hasSuccessful = results.stream().anyMatch(r -> r.isApplicable() && !r.isApplied());

        decryptSelectedButton.setEnabled(hasSelection);
        decryptAllButton.setEnabled(classSelector.getChosen() != null);
        applyButton.setEnabled(hasSuccessful);
    }

    private class ResultsTableModel extends AbstractTableModel
    {
        private final String[] columns = {"", "Location", "Encrypted", "Decrypted", "Status"};

        @Override
        public int getRowCount()
        {
            return results.size();
        }

        @Override
        public int getColumnCount()
        {
            return columns.length;
        }

        @Override
        public String getColumnName(int column)
        {
            return columns[column];
        }

        @Override
        public Class<?> getColumnClass(int columnIndex)
        {
            if (columnIndex == 0) return Boolean.class;
            return String.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex)
        {
            DeobfuscationResult result = results.get(rowIndex);
            switch (columnIndex)
            {
                case 0:
                    return result.isSuccess();
                case 1:
                    return result.getLocation();
                case 2:
                    return result.getDisplayOriginal();
                case 3:
                    return result.getDisplayDecrypted();
                case 4:
                    return result.getStatusText();
                default:
                    return "";
            }
        }
    }

    private static class StatusCellRenderer extends DefaultTableCellRenderer
    {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column)
        {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);

            String status = (String) value;
            if (!isSelected)
            {
                if ("Decrypted".equals(status))
                {
                    setForeground(JStudioTheme.getSuccess());
                }
                else if ("Applied".equals(status))
                {
                    setForeground(JStudioTheme.getAccent());
                }
                else if ("Failed".equals(status))
                {
                    setForeground(JStudioTheme.getError());
                }
                else
                {
                    setForeground(JStudioTheme.getTextSecondary());
                }
            }

            return this;
        }
    }
}
