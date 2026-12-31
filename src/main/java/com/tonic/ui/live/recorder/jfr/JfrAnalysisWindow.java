package com.tonic.ui.live.recorder.jfr;

import com.tonic.service.recording.JfrFormat;
import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import com.tonic.service.recording.JfrRecording;
import com.tonic.service.recording.MethodSamples;
import com.tonic.service.recording.Profile;
import com.tonic.service.recording.Tally;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJPanel.BackgroundStyle;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;
import com.tonic.util.Failures;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.File;
import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.LongFunction;

/** The reused window that analyzes one JFR recording in an overview tab plus a flame graph and table tab per category that has data. */
public final class JfrAnalysisWindow extends JFrame
{

    private final MainFrame mainFrame;
    private final JLabel header = new JLabel();
    private final JTabbedPane tabs = new JTabbedPane();
    private final LatestLoad reading = new LatestLoad();

    /**
     * Creates the empty window; closing it hides it for reuse.
     *
     * @param mainFrame the main window, used for placement and to open a frame's source
     */
    public JfrAnalysisWindow(MainFrame mainFrame)
    {
        super("JFR Analysis");
        this.mainFrame = mainFrame;
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setIconImages(mainFrame.getIconImages());
        setSize(1150, 780);
        setLocationRelativeTo(mainFrame);

        tabs.putClientProperty("JTabbedPane.tabType", "underlined");
        tabs.putClientProperty("JTabbedPane.showTabSeparators", false);
        tabs.setBackground(JStudioTheme.getBgPrimary());

        ThemedJPanel content = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        ThemedJPanel top = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));
        header.setFont(JStudioTheme.getUIFont(14).deriveFont(Font.BOLD));
        top.add(header, BorderLayout.CENTER);
        content.add(top, BorderLayout.NORTH);
        content.add(tabs, BorderLayout.CENTER);
        setContentPane(content);
    }

    /**
     * Reads a recording and shows what it tells, or why it cannot be read.
     *
     * @param jfr the recording
     * @param toProject leads from the names in the recording to those of the project
     */
    public void load(File jfr, Renames toProject)
    {
        String fileName = jfr.getName();
        setTitle("JFR Analysis - " + fileName);
        header.setText("Reading " + fileName + "...");
        tabs.removeAll();
        reading.run(load -> JfrRecording.read(jfr, toProject), recording -> show(fileName, recording), failure -> header.setText(fileName + " cannot be read: " + Failures.describe(failure)));
    }

    private void show(String fileName, JfrRecording r)
    {
        header.setText(String.format("%s     -     %s     -     %s events", fileName, JfrFormat.durationSec(r.getDuration()), JfrFormat.count(r.getEventCount())));
        tabs.addTab("Overview", overviewTab(r));
        if (!r.getCpu().isEmpty())
        {
            addProfile("CPU", r.getCpu(), JfrFormat::samples, "CPU - %s in %,d methods", hotMethods(r.getHotMethods()), r.getHotMethods().size());
        }
        if (!r.getAllocations().isEmpty())
        {
            addProfile("Allocations", r.getAllocations(), JfrFormat::bytes, "Allocations - about %s of %,d types", tallies(r.getAllocations().getTallies(), "Type", "Bytes", JfrFormat::bytes), r.getAllocations().getTallies().size());
        }
        if (!r.getContention().isEmpty())
        {
            addProfile("Locks", r.getContention(), JfrFormat::millisFromNanos, "Waiting for locks other threads held - %s, %,d types of lock", tallies(r.getContention().getTallies(), "Lock", "Blocked", JfrFormat::millisFromNanos), r.getContention().getTallies().size());
        }
        if (!r.getWaiting().isEmpty())
        {
            addProfile("Waits", r.getWaiting(), JfrFormat::millisFromNanos, "Waiting for something to happen, such as work to do - %s, %,d types of object", tallies(r.getWaiting().getTallies(), "Waited on", "Waited", JfrFormat::millisFromNanos), r.getWaiting().getTallies().size());
        }
        if (!r.getThrowables().isEmpty())
        {
            ThemedJPanel wrap = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
            wrap.add(summaryStrip(String.format("Exceptions and errors - %s created, %,d types", JfrFormat.count(thrown(r)), r.getThrowables().size())), BorderLayout.NORTH);
            wrap.add(counts(r.getThrowables(), "Exception"), BorderLayout.CENTER);
            tabs.addTab("Exceptions", wrap);
        }
    }

    private static long thrown(JfrRecording r)
    {
        return r.getThrowables().stream().mapToLong(Tally::getCount).sum();
    }

    private void addProfile(String title, Profile profile, LongFunction<String> format, String summary, Component table, int types)
    {
        tabs.addTab(title, flameTab(new FlameGraphPanel(profile.getTree(), format, this::open), String.format(summary, format.apply(profile.getWeight()), types), table));
    }

    private Component overviewTab(JfrRecording r)
    {
        ThemedJPanel overview = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        overview.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        ThemedJPanel tiles = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 8));
        tiles.add(tile("Duration", JfrFormat.durationSec(r.getDuration())));
        tiles.add(tile("Events", JfrFormat.count(r.getEventCount())));
        if (!r.getCpu().isEmpty())
        {
            tiles.add(tile("CPU samples", JfrFormat.count(r.getCpu().getWeight())));
        }
        if (!r.getAllocations().isEmpty())
        {
            tiles.add(tile("Allocated", JfrFormat.bytes(r.getAllocations().getWeight())));
        }
        if (!r.getContention().isEmpty())
        {
            tiles.add(tile("Lock time", JfrFormat.millisFromNanos(r.getContention().getWeight())));
        }
        if (!r.getThrowables().isEmpty())
        {
            tiles.add(tile("Exceptions", JfrFormat.count(thrown(r))));
        }

        ThemedJPanel highlights = new ThemedJPanel(BackgroundStyle.PRIMARY, new GridLayout(0, 1, 0, 3));
        highlights.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        if (!r.getHotMethods().isEmpty())
        {
            MethodSamples m = r.getHotMethods().get(0);
            highlights.add(highlight("Top hot method:  " + JfrFormat.method(m.getMethod()) + "  (" + JfrFormat.samples(m.getSelf()) + ")"));
        }
        if (!r.getAllocations().isEmpty())
        {
            Tally t = r.getAllocations().getTallies().get(0);
            highlights.add(highlight("Top allocated type:  " + t.getName() + "  (" + JfrFormat.bytes(t.getWeight()) + ")"));
        }

        ThemedJPanel north = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        north.add(tiles, BorderLayout.NORTH);
        north.add(highlights, BorderLayout.CENTER);

        ThemedJPanel tableWrap = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        tableWrap.add(sectionLabel("Event types"), BorderLayout.NORTH);
        tableWrap.add(counts(r.getEventTypes(), "Event type"), BorderLayout.CENTER);

        overview.add(north, BorderLayout.NORTH);
        overview.add(tableWrap, BorderLayout.CENTER);
        return overview;
    }

    private ThemedJPanel tile(String caption, String value)
    {
        ThemedJPanel tile = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        tile.setBorder(ThemeStyles.themedInputBorder(8, 14, 8, 14));
        tile.setPreferredSize(new Dimension(160, 64));

        JLabel valueLabel = new JLabel(value);
        valueLabel.setFont(JStudioTheme.getUIFont(20).deriveFont(Font.BOLD));
        JLabel captionLabel = new JLabel(caption.toUpperCase());
        captionLabel.setForeground(JStudioTheme.getTextSecondary());
        captionLabel.setFont(JStudioTheme.getUIFont(10));

        tile.add(valueLabel, BorderLayout.CENTER);
        tile.add(captionLabel, BorderLayout.SOUTH);
        return tile;
    }

    private JLabel highlight(String text)
    {
        JLabel label = new JLabel(text);
        label.setFont(JStudioTheme.getUIFont(12));
        return label;
    }

    private JLabel sectionLabel(String text)
    {
        JLabel label = new JLabel(text);
        label.setForeground(JStudioTheme.getTextSecondary());
        label.setFont(JStudioTheme.getUIFont(11).deriveFont(Font.BOLD));
        label.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));
        return label;
    }

    private Component flameTab(FlameGraphPanel flame, String summary, Component table)
    {
        JButton reset = new JButton("Reset zoom");
        reset.setFocusable(false);
        reset.setEnabled(false);
        reset.addActionListener(e -> flame.reset());

        JLabel info = new JLabel(summary);
        info.setForeground(JStudioTheme.getTextSecondary());
        info.setFont(JStudioTheme.getUIFont(12));
        flame.setOnZoomChanged(() ->
        {
            info.setText(flame.isZoomed() ? flame.pathLabel() : summary);
            reset.setEnabled(flame.isZoomed());
        });

        ThemedJPanel strip = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        strip.add(reset);
        strip.add(info);

        JScrollPane flameScroll = new ThemedJScrollPane(flame);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, flameScroll, table);
        split.setResizeWeight(0.55);

        ThemedJPanel wrapper = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        wrapper.add(strip, BorderLayout.NORTH);
        wrapper.add(split, BorderLayout.CENTER);
        return wrapper;
    }

    private Component summaryStrip(String summary)
    {
        JLabel info = new JLabel(summary);
        info.setForeground(JStudioTheme.getTextSecondary());
        info.setFont(JStudioTheme.getUIFont(12));
        ThemedJPanel strip = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        strip.add(Box.createHorizontalStrut(2));
        strip.add(info);
        return strip;
    }

    private static Component scrolled(BarTable<?> table)
    {
        return new ThemedJScrollPane(table);
    }

    private static Component tallies(List<Tally> tallies, String name, String weight, DoubleFunction<String> format)
    {
        return scrolled(new BarTable<>(tallies, List.of(BarColumn.text(name, Tally::getName), BarColumn.number("Count", Tally::getCount, JfrFormat::count), BarColumn.number(weight, Tally::getWeight, format))));
    }

    private static Component counts(List<Tally> tallies, String name)
    {
        return scrolled(new BarTable<>(tallies, List.of(BarColumn.text(name, Tally::getName), BarColumn.number("Count", Tally::getCount, JfrFormat::count))));
    }

    private Component hotMethods(List<MethodSamples> methods)
    {
        BarTable<MethodSamples> table = new BarTable<>(methods, List.of(BarColumn.text("Method", samples -> samples.getMethod().getOwner().replace('/', '.') + "." + samples.getMethod().getName()), BarColumn.number("Self", MethodSamples::getSelf, JfrFormat::count), BarColumn.number("Total", MethodSamples::getTotal, JfrFormat::count)));
        table.onOpened(samples -> open(samples.getMethod()));
        return scrolled(table);
    }

    private void open(MemberName method)
    {
        if (!method.equals(JfrRecording.LEFT_OUT))
        {
            mainFrame.getLiveTools().openMethod(method.getOwner(), method.getName(), method.getDescriptor());
        }
    }
}
