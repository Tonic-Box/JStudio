package com.tonic.ui.editor;

import com.tonic.ui.MainFrame;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.ui.core.component.CoalescedLoad;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;
import com.tonic.util.Html;
import com.tonic.util.VisibleText;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/** The welcome tab: project counts, class file versions, and links to the project's main methods. */
public class WelcomeTab extends JPanel
{

    private static final int MOST_MAIN_CLASSES = 100;

    private final MainFrame mainFrame;
    private final transient CoalescedLoad counting = new CoalescedLoad(this::prepareCount, this::show);
    private ProjectModel projectModel;

    private final JPanel contentPanel;
    private JPanel mainMethodsPanel;
    private JPanel statsPanel;
    private JPanel versionStatsPanel;
    private JLabel projectNameLabel;
    private JLabel classCountLabel;
    private JLabel methodCountLabel;
    private JLabel fieldCountLabel;
    private JLabel packageCountLabel;
    private JLabel interfaceCountLabel;

    /**
     * Creates the tab showing no project.
     *
     * @param mainFrame the window whose actions the tab's buttons and links run
     */
    public WelcomeTab(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;

        setLayout(new BorderLayout());
        setBackground(JStudioTheme.getBgTertiary());

        contentPanel = new JPanel();
        contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
        contentPanel.setBackground(JStudioTheme.getBgTertiary());
        contentPanel.setBorder(BorderFactory.createEmptyBorder(40, 60, 40, 60));

        contentPanel.add(createHeaderSection());
        contentPanel.add(Box.createVerticalStrut(30));

        contentPanel.add(createStatsSection());
        contentPanel.add(Box.createVerticalStrut(30));

        contentPanel.add(createMainMethodsSection());
        contentPanel.add(Box.createVerticalStrut(30));

        contentPanel.add(createQuickActionsSection());

        contentPanel.add(Box.createVerticalGlue());

        JScrollPane scrollPane = new JScrollPane(contentPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

        add(scrollPane, BorderLayout.CENTER);

    }

    private JPanel createHeaderSection()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(JStudioTheme.getBgTertiary());
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel titleLabel = new JLabel("JStudio");
        titleLabel.setFont(JStudioTheme.getUIFont(28).deriveFont(Font.BOLD));
        titleLabel.setForeground(JStudioTheme.getAccent());
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(titleLabel);

        panel.add(Box.createVerticalStrut(8));

        JLabel subtitleLabel = new JLabel("Java Reverse Engineering Suite");
        subtitleLabel.setFont(JStudioTheme.getUIFont(14));
        subtitleLabel.setForeground(JStudioTheme.getTextSecondary());
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(subtitleLabel);

        return panel;
    }

    private JPanel createStatsSection()
    {
        JPanel container = new JPanel();
        container.setLayout(new BoxLayout(container, BoxLayout.Y_AXIS));
        container.setBackground(JStudioTheme.getBgTertiary());
        container.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel headerLabel = new JLabel("Project Statistics");
        headerLabel.setFont(JStudioTheme.getUIFont(14).deriveFont(Font.BOLD));
        headerLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        container.add(headerLabel);
        container.add(Box.createVerticalStrut(12));

        statsPanel = new JPanel(new GridBagLayout());
        statsPanel.setBackground(JStudioTheme.getBgSecondary());
        statsPanel.setBorder(ThemeStyles.themedInputBorder(16, 20, 16, 20));
        statsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        statsPanel.setMaximumSize(new Dimension(700, 200));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(3, 8, 3, 24);
        gbc.anchor = GridBagConstraints.WEST;

        int row = 0;

        gbc.gridx = 0;
        gbc.gridy = row;
        statsPanel.add(createStatLabel("Project:"), gbc);
        gbc.gridx = 1;
        projectNameLabel = new JLabel("No project loaded");
        projectNameLabel.setFont(JStudioTheme.getUIFont(12).deriveFont(Font.BOLD));
        statsPanel.add(projectNameLabel, gbc);

        gbc.gridx = 2;
        statsPanel.add(createStatLabel("Packages:"), gbc);
        gbc.gridx = 3;
        packageCountLabel = new JLabel("0");
        statsPanel.add(packageCountLabel, gbc);

        row++;
        gbc.gridx = 0;
        gbc.gridy = row;
        statsPanel.add(createStatLabel("Classes:"), gbc);
        gbc.gridx = 1;
        classCountLabel = new JLabel("0");
        statsPanel.add(classCountLabel, gbc);

        gbc.gridx = 2;
        statsPanel.add(createStatLabel("Interfaces:"), gbc);
        gbc.gridx = 3;
        interfaceCountLabel = new JLabel("0");
        statsPanel.add(interfaceCountLabel, gbc);

        row++;
        gbc.gridx = 0;
        gbc.gridy = row;
        statsPanel.add(createStatLabel("Methods:"), gbc);
        gbc.gridx = 1;
        methodCountLabel = new JLabel("0");
        statsPanel.add(methodCountLabel, gbc);

        gbc.gridx = 2;
        statsPanel.add(createStatLabel("Fields:"), gbc);
        gbc.gridx = 3;
        fieldCountLabel = new JLabel("0");
        statsPanel.add(fieldCountLabel, gbc);

        container.add(statsPanel);
        container.add(Box.createVerticalStrut(16));

        JLabel versionHeader = new JLabel("Class File Versions");
        versionHeader.setFont(JStudioTheme.getUIFont(12).deriveFont(Font.BOLD));
        versionHeader.setForeground(JStudioTheme.getTextSecondary());
        versionHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        container.add(versionHeader);
        container.add(Box.createVerticalStrut(8));

        versionStatsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        versionStatsPanel.setBackground(JStudioTheme.getBgTertiary());
        versionStatsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel noVersionLabel = new JLabel("No classes loaded");
        noVersionLabel.setForeground(JStudioTheme.getTextSecondary());
        versionStatsPanel.add(noVersionLabel);
        container.add(versionStatsPanel);

        return container;
    }

    private JLabel createStatLabel(String text)
    {
        JLabel label = new JLabel(text);
        label.setForeground(JStudioTheme.getTextSecondary());
        return label;
    }

    private static String describeVersion(int major)
    {
        return (major < 49 ? "Java 1." : "Java ") + (major - 44);
    }

    private JPanel createMainMethodsSection()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(JStudioTheme.getBgTertiary());
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel headerLabel = new JLabel("Entry Points (main methods)");
        headerLabel.setFont(JStudioTheme.getUIFont(14).deriveFont(Font.BOLD));
        headerLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(headerLabel);

        panel.add(Box.createVerticalStrut(12));

        mainMethodsPanel = new JPanel();
        mainMethodsPanel.setLayout(new BoxLayout(mainMethodsPanel, BoxLayout.Y_AXIS));
        mainMethodsPanel.setBackground(JStudioTheme.getBgTertiary());
        mainMethodsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel noMainLabel = new JLabel("No project loaded");
        noMainLabel.setForeground(JStudioTheme.getTextSecondary());
        noMainLabel.setFont(JStudioTheme.getUIFont(12));
        mainMethodsPanel.add(noMainLabel);

        panel.add(mainMethodsPanel);

        return panel;
    }

    private JPanel createQuickActionsSection()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(JStudioTheme.getBgTertiary());
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel headerLabel = new JLabel("Quick Actions");
        headerLabel.setFont(JStudioTheme.getUIFont(14).deriveFont(Font.BOLD));
        headerLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(headerLabel);

        panel.add(Box.createVerticalStrut(12));

        JPanel buttonsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        buttonsPanel.setBackground(JStudioTheme.getBgTertiary());
        buttonsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);

        buttonsPanel.add(createActionButton("Open File", Icons.getIcon("folder"), () -> mainFrame.getCommands().run(mainFrame.getMainCommands().getOpenFile())));
        buttonsPanel.add(createActionButton("Search", Icons.getIcon("search"), () -> mainFrame.getCommands().run(mainFrame.getMainCommands().getFindInProject())));
        buttonsPanel.add(createActionButton("Transforms", Icons.getIcon("settings"), () -> mainFrame.getCommands().run(mainFrame.getMainCommands().getTransforms())));

        panel.add(buttonsPanel);

        return panel;
    }

    private JButton createActionButton(String text, Icon icon, Runnable action)
    {
        JButton button = new JButton(text, icon);
        button.setFocusPainted(false);
        button.setBorder(ThemeStyles.themedInputBorder(8, 16, 8, 16));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> action.run());

        button.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                button.setBackground(JStudioTheme.getHover());
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
            }
        });

        return button;
    }

    /**
     * Shows a project.
     *
     * @param project the project, or null to show none
     */
    public void setProjectModel(ProjectModel project)
    {
        this.projectModel = project;
        refresh();
    }

    /** Counts anew what the project has. */
    public void refresh()
    {
        counting.changed();
    }

    private Callable<ProjectSummary> prepareCount()
    {
        ProjectModel counted = projectModel;
        return () -> ProjectSummary.of(counted);
    }

    private void show(ProjectSummary summary)
    {
        projectNameLabel.setText(summary.getName());
        classCountLabel.setText(String.valueOf(summary.getClasses()));
        interfaceCountLabel.setText(String.valueOf(summary.getInterfaces()));
        methodCountLabel.setText(String.valueOf(summary.getMethods()));
        fieldCountLabel.setText(String.valueOf(summary.getFields()));
        packageCountLabel.setText(String.valueOf(summary.getPackages().size()));
        updateVersionStatsPanel(summary.getVersions());
        updateMainMethodsPanel(summary.getMainClasses());
    }

    private void updateVersionStatsPanel(Map<Integer, Integer> versionCounts)
    {
        versionStatsPanel.removeAll();

        if (versionCounts.isEmpty())
        {
            JLabel noVersionLabel = new JLabel("No classes loaded");
            noVersionLabel.setForeground(JStudioTheme.getTextSecondary());
            versionStatsPanel.add(noVersionLabel);
        }
        else
        {
            for (Map.Entry<Integer, Integer> entry : versionCounts.entrySet())
            {
                int majorVersion = entry.getKey();
                int count = entry.getValue();
                String javaVersion = describeVersion(majorVersion);

                JPanel chip = createVersionChip(javaVersion, count);
                versionStatsPanel.add(chip);
            }
        }

        versionStatsPanel.revalidate();
        versionStatsPanel.repaint();
    }

    private JPanel createVersionChip(String version, int count)
    {
        JPanel chip = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        chip.setBackground(JStudioTheme.getBgSecondary());
        chip.setBorder(ThemeStyles.themedInputBorder(2, 8, 2, 8));

        JLabel versionLabel = new JLabel(version);
        versionLabel.setForeground(JStudioTheme.getAccent());
        versionLabel.setFont(JStudioTheme.getUIFont(11).deriveFont(Font.BOLD));
        chip.add(versionLabel);

        JLabel countLabel = new JLabel("(" + count + ")");
        countLabel.setForeground(JStudioTheme.getTextSecondary());
        countLabel.setFont(JStudioTheme.getUIFont(11));
        chip.add(countLabel);

        return chip;
    }

    private void updateMainMethodsPanel(List<ClassEntryModel> mainClasses)
    {
        mainMethodsPanel.removeAll();

        if (mainClasses.isEmpty())
        {
            JLabel noMainLabel = new JLabel(projectModel == null ? "No project loaded" : "No main() methods found");
            noMainLabel.setForeground(JStudioTheme.getTextSecondary());
            noMainLabel.setFont(JStudioTheme.getUIFont(12));
            mainMethodsPanel.add(noMainLabel);
        }
        else
        {
            for (ClassEntryModel mainClass : mainClasses.subList(0, Math.min(MOST_MAIN_CLASSES, mainClasses.size())))
            {
                mainMethodsPanel.add(createMainMethodLink(mainClass));
                mainMethodsPanel.add(Box.createVerticalStrut(4));
            }
            if (mainClasses.size() > MOST_MAIN_CLASSES)
            {
                JLabel moreLabel = new JLabel("and " + (mainClasses.size() - MOST_MAIN_CLASSES) + " more");
                moreLabel.setForeground(JStudioTheme.getTextSecondary());
                mainMethodsPanel.add(moreLabel);
            }
        }

        mainMethodsPanel.revalidate();
        mainMethodsPanel.repaint();
    }

    private JPanel createMainMethodLink(ClassEntryModel mainClass)
    {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        panel.setBackground(JStudioTheme.getBgTertiary());
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton runButton = new JButton(Icons.getIcon("run", 14));
        runButton.setToolTipText("Run main() in a separate JVM");
        runButton.setBorderPainted(false);
        runButton.setContentAreaFilled(false);
        runButton.setFocusable(false);
        runButton.setMargin(new Insets(2, 4, 2, 4));
        runButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        runButton.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                runButton.setContentAreaFilled(true);
                runButton.setBackground(JStudioTheme.getHover());
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                runButton.setContentAreaFilled(false);
            }
        });
        runButton.addActionListener(e -> mainFrame.getProgramRuns().run(mainClass));
        panel.add(runButton);

        String className = VisibleText.of(mainClass.getClassName());
        JLabel classLink = new JLabel(className);
        classLink.setForeground(JStudioTheme.getAccent());
        classLink.setFont(JStudioTheme.getCodeFont(12));
        classLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        classLink.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                mainFrame.getNavigation().open(mainClass);
            }

            @Override
            public void mouseEntered(MouseEvent e)
            {
                classLink.setText("<html><u>" + Html.escape(className) + "</u></html>");
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                classLink.setText(className);
            }
        });
        panel.add(classLink);

        JLabel mainLabel = new JLabel(".main(String[])");
        mainLabel.setForeground(JStudioTheme.getTextSecondary());
        mainLabel.setFont(JStudioTheme.getCodeFont(12));
        panel.add(mainLabel);

        return panel;
    }
}
