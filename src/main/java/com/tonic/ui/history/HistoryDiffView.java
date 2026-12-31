package com.tonic.ui.history;

import com.tonic.service.history.LineDiff;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.editor.source.JavaEditorFactory;
import com.tonic.ui.editor.source.LongLiterals;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.editor.view.TextDocuments;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JSplitPane;
import javax.swing.text.BadLocationException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** A side-by-side source diff tab: two row-aligned editors that scroll together, with removed lines tinted red and added ones green. */
public final class HistoryDiffView extends ThemedJPanel
{

    private static final Color REMOVED = new Color(255, 85, 85, 48);
    private static final Color ADDED = new Color(90, 200, 90, 48);
    private static final Color FILLER = new Color(128, 128, 128, 26);

    /**
     * Diffs two already-decompiled sources and shows them aligned.
     *
     * @param leftLabel the heading over the old side
     * @param rightLabel the heading over the new side
     * @param comparison the two sides
     */
    public HistoryDiffView(String leftLabel, String rightLabel, Comparison comparison)
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout());

        List<LineDiff.Row> rows = comparison.rows;
        RSyntaxTextArea left = JavaEditorFactory.createEditor(false);
        RSyntaxTextArea right = JavaEditorFactory.createEditor(false);
        RTextScrollPane leftScroll = JavaEditorFactory.createScrollPane(left);
        RTextScrollPane rightScroll = JavaEditorFactory.createScrollPane(right);

        left.setDocument(comparison.left);
        right.setDocument(comparison.right);
        left.setCaretPosition(0);
        right.setCaretPosition(0);

        highlight(left, right, rows);

        add(buildHeader(leftLabel, rightLabel, rows), BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, titled(leftLabel, leftScroll), titled(rightLabel, rightScroll));
        split.setResizeWeight(0.5);
        split.setDividerSize(4);
        add(split, BorderLayout.CENTER);

        syncScroll(leftScroll.getVerticalScrollBar(), rightScroll.getVerticalScrollBar());
    }

    private void highlight(RSyntaxTextArea left, RSyntaxTextArea right, List<LineDiff.Row> rows)
    {
        for (int i = 0; i < rows.size(); i++)
        {
            LineDiff.Row row = rows.get(i);
            switch (row.type)
            {
                case DELETE:
                    addLine(left, i, REMOVED);
                    addLine(right, i, FILLER);
                    break;
                case INSERT:
                    addLine(left, i, FILLER);
                    addLine(right, i, ADDED);
                    break;
                case CHANGE:
                    addLine(left, i, REMOVED);
                    addLine(right, i, ADDED);
                    break;
                default:
                    break;
            }
        }
    }

    private static void addLine(RSyntaxTextArea editor, int line, Color color)
    {
        try
        {
            editor.addLineHighlight(line, color);
        }
        catch (BadLocationException | RuntimeException ignored)
        {
        }
    }

    private JPanel buildHeader(String leftLabel, String rightLabel, List<LineDiff.Row> rows)
    {
        int added = 0;
        int removed = 0;
        int changed = 0;
        for (LineDiff.Row row : rows)
        {
            if (row.type == LineDiff.Type.INSERT)
            {
                added++;
            }
            else if (row.type == LineDiff.Type.DELETE)
            {
                removed++;
            }
            else if (row.type == LineDiff.Type.CHANGE)
            {
                changed++;
            }
        }
        JLabel label = new JLabel(leftLabel + "  vs  " + rightLabel + "      +" + added + " added, -" + removed + " removed, ~" + changed + " changed");
        label.setForeground(JStudioTheme.getTextSecondary());
        label.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(label, BorderLayout.WEST);
        return header;
    }

    private JPanel titled(String title, RTextScrollPane scroll)
    {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        JLabel label = new JLabel(title);
        label.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        panel.add(label, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private void syncScroll(JScrollBar a, JScrollBar b)
    {
        boolean[] guard = {false};
        a.addAdjustmentListener(e ->
        {
            if (!guard[0])
            {
                guard[0] = true;
                b.setValue(e.getValue());
                guard[0] = false;
            }
        });
        b.addAdjustmentListener(e ->
        {
            if (!guard[0])
            {
                guard[0] = true;
                a.setValue(e.getValue());
                guard[0] = false;
            }
        });
    }

    /** Two versions of a source, aligned line by line. */
    public static final class Comparison
    {
        private final List<LineDiff.Row> rows;
        private final RSyntaxDocument left;
        private final RSyntaxDocument right;

        /**
         * Compares two versions, which for long ones is better done off the event thread.
         *
         * @param oldSource the old source text
         * @param newSource the new source text
         */
        public Comparison(String oldSource, String newSource)
        {
            rows = LineDiff.diff(Arrays.asList(oldSource.split("\n", -1)), Arrays.asList(newSource.split("\n", -1)));
            left = document(row -> row.left);
            right = document(row -> row.right);
        }

        private RSyntaxDocument document(Function<LineDiff.Row, String> side)
        {
            String text = rows.stream().map(row -> Objects.toString(side.apply(row), "") + "\n").collect(Collectors.joining());
            return TextDocuments.create(new LongLiterals(text).getShortened(), SyntaxConstants.SYNTAX_STYLE_JAVA);
        }
    }
}
