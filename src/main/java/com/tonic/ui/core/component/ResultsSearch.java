package com.tonic.ui.core.component;

import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.event.HierarchyEvent;
import java.util.Comparator;
import java.util.List;

/** Searches in the background and puts what is found in a table as it is found. Shown below the table, it tells how far the search is and can stop it. */
public final class ResultsSearch<T> extends ThemedJPanel
{

    private static final int UPDATE_INTERVAL = 200;

    private final ResultsTable<T> table;
    private final int limit;
    private final String items;
    private final String results;
    private final JLabel status = new JLabel();
    private final JButton stopButton = new JButton("Stop");
    private final Timer timer = new Timer(UPDATE_INTERVAL, e -> showArrivals());
    private SearchRun<T> current;
    private int total;
    private String outcome;

    /**
     * Creates the search, which waits to be started.
     *
     * @param table receives the results
     * @param limit how many results end the search
     * @param items what the searched items are called, in the plural
     * @param results what the results are called, in the plural
     * @param hint what is shown until the first search
     */
    public ResultsSearch(ResultsTable<T> table, int limit, String items, String results, String hint)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout(UIConstants.SPACING_MEDIUM, 0));
        this.table = table;
        this.limit = limit;
        this.items = items;
        this.results = results;
        setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM));
        status.setForeground(JStudioTheme.getTextSecondary());
        add(status, BorderLayout.CENTER);
        add(stopButton, BorderLayout.EAST);
        stopButton.setEnabled(false);
        stopButton.addActionListener(e -> stop());
        table.onArranged(this::showStatus);
        addHierarchyListener(e ->
        {
            if ((e.getChangeFlags() & HierarchyEvent.DISPLAYABILITY_CHANGED) != 0 && !isDisplayable())
            {
                stop();
            }
        });
        tell(hint);
    }

    /**
     * Starts a search, in place of the one that is running and of its results.
     *
     * @param total how many items there are
     * @param order the order the results have once all are found
     * @param work goes through the items, off the event thread
     */
    public void start(int total, Comparator<T> order, SearchRun.Work<T> work)
    {
        stop();
        SearchRun<T> run = new SearchRun<>(limit);
        this.total = total;
        current = run;
        table.setResults(List.of());
        stopButton.setEnabled(true);
        showStatus();
        timer.start();
        SwingWorkers.run(() -> run.complete(work, order), found -> finish(run, found), failure -> fail(run, failure));
    }

    /** Stops the search, if one is running, and leaves what it found. */
    public void stop()
    {
        if (current != null)
        {
            int read = current.getRead();
            showArrivals();
            end(String.format("Stopped after %,d of %,d %s, %s.", read, total, items, count()));
        }
    }

    /**
     * Shows a message in place of how far the search is.
     *
     * @param message the message
     */
    public void tell(String message)
    {
        outcome = message;
        showStatus();
    }

    private void showArrivals()
    {
        table.addResults(current.takeArrivals());
        showStatus();
    }

    private void finish(SearchRun<T> run, List<T> found)
    {
        if (current != run)
        {
            return;
        }
        table.setResults(found);
        String left = run.getUnreadable() == 0 ? "" : String.format(" %,d could not be read.", run.getUnreadable());
        end(run.isFull() ? String.format("Stopped at %s. Narrow the search to see the others.", count()) : String.format("Found %s in %,d %s.%s", count(), run.getRead(), items, left));
    }

    private void fail(SearchRun<T> run, Throwable failure)
    {
        if (current == run)
        {
            end("Failed: " + Failures.describe(failure));
        }
    }

    private void end(String message)
    {
        current.stop();
        current = null;
        timer.stop();
        stopButton.setEnabled(false);
        tell(message);
    }

    private String count()
    {
        return String.format("%,d %s", table.getResults().size(), results);
    }

    private void showStatus()
    {
        String text = current == null ? outcome : String.format("Read %,d of %,d %s, %s...", current.getRead(), total, items, count());
        int shown = table.getRowCount();
        status.setText(shown == table.getResults().size() ? text : text + String.format(" Showing %,d.", shown));
    }
}
