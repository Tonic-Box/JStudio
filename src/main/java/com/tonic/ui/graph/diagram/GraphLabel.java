package com.tonic.ui.graph.diagram;

import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Html;
import com.tonic.util.VisibleText;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** The text of a vertex: lines of colored words in the code font. It measures and draws itself, so that it can be made off the event thread. */
public final class GraphLabel
{

    /** The color of words that say what the words after them are. */
    public static final Color FADED = new Color(0x888888);

    private static final int FONT_SIZE = 11;
    private static final int PADDING = 8;
    private static final double SMALLEST_SCALE = 0.25;
    private static final FontRenderContext MEASURES = new FontRenderContext(null, true, true);

    private final List<List<Words>> lines;
    private final boolean centered;
    private final float lineHeight;
    private final float ascent;
    private final double width;

    private GraphLabel(List<List<Words>> lines, boolean centered)
    {
        this.lines = lines;
        this.centered = centered;
        LineMetrics metrics = JStudioTheme.getCodeFont(FONT_SIZE).getLineMetrics("Ag", MEASURES);
        this.lineHeight = metrics.getHeight();
        this.ascent = metrics.getAscent();
        this.width = lines.stream().mapToDouble(GraphLabel::widthOf).max().orElse(0);
    }

    private static double widthOf(List<Words> line)
    {
        return line.stream().mapToDouble(words -> words.width).sum();
    }

    /**
     * Shortens a text that is too long for a label.
     *
     * @param text the text, or null
     * @param length the most characters to keep
     * @return the text, ending in dots when it was shortened, and empty for null
     */
    public static String cut(String text, int length)
    {
        if (text == null)
        {
            return "";
        }
        return text.length() <= length ? text : text.substring(0, length - 3) + "...";
    }

    double getWidth()
    {
        return Math.ceil(width) + 2 * PADDING;
    }

    double getHeight()
    {
        return Math.ceil(lines.size() * lineHeight) + 2 * PADDING;
    }

    void paint(Graphics2D graphics, double x, double y, double scale)
    {
        if (scale < SMALLEST_SCALE)
        {
            return;
        }

        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.translate(x, y);
        g.scale(scale, scale);
        float baseline = PADDING + ascent;
        for (List<Words> line : lines)
        {
            double left = PADDING + (centered ? (width - widthOf(line)) / 2 : 0);
            for (Words words : line)
            {
                g.setFont(words.font);
                g.setColor(words.color);
                g.drawString(words.text, (float) left, baseline);
                left += words.width;
            }
            baseline += lineHeight;
        }
        g.dispose();
    }

    String toHtml()
    {
        return "<html><pre>" + lines.stream().map(line -> line.stream().map(Words::toHtml).collect(Collectors.joining())).collect(Collectors.joining("\n")) + "</pre></html>";
    }

    @Override
    public String toString()
    {
        return lines.stream().map(line -> line.stream().map(words -> words.text).collect(Collectors.joining())).collect(Collectors.joining("\n"));
    }

    /** Some words of one line that look the same. */
    private static final class Words
    {

        private final String text;
        private final Color color;
        private final Font font;
        private final double width;

        private Words(String text, Color color, Font font)
        {
            this.text = VisibleText.of(text);
            this.color = color;
            this.font = font;
            this.width = font.getStringBounds(this.text, MEASURES).getWidth();
        }

        private String toHtml()
        {
            String span = "<span style='color:" + Html.color(color) + "'>" + Html.escape(text) + "</span>";
            return font.isBold() ? "<b>" + span + "</b>" : span;
        }
    }

    /** Writes a label. */
    public static final class Builder
    {

        private final Font font = JStudioTheme.getCodeFont(FONT_SIZE);
        private final List<List<Words>> lines = new ArrayList<>();
        private List<Words> line = new ArrayList<>();
        private boolean centered;

        /**
         * Adds bold words to the line.
         *
         * @param text the words
         * @param color their color
         * @return this builder
         */
        public Builder title(String text, Color color)
        {
            line.add(new Words(text, color, font.deriveFont(Font.BOLD)));
            return this;
        }

        /**
         * Adds words to the line.
         *
         * @param text the words
         * @param color their color
         * @return this builder
         */
        public Builder words(String text, Color color)
        {
            line.add(new Words(text, color, font));
            return this;
        }

        /**
         * Ends the line.
         *
         * @return this builder
         */
        public Builder newLine()
        {
            lines.add(line);
            line = new ArrayList<>();
            return this;
        }

        /**
         * Adds the lines of a text, each on a line of its own, up to a number of lines.
         *
         * @param text the text
         * @param count the most lines to add; the number of lines left out is told
         * @param length the most characters of a line to keep
         * @param color the color of the text
         * @return this builder
         */
        public Builder lines(String text, int count, int length, Color color)
        {
            String[] all = text.split("\n");
            for (int i = 0; i < Math.min(count, all.length); i++)
            {
                words(cut(all[i].trim(), length), color).newLine();
            }
            return more(all.length - count);
        }

        /**
         * Tells how many lines were left out.
         *
         * @param count the number of lines; for none nothing is added
         * @return this builder
         */
        public Builder more(int count)
        {
            return count <= 0 ? this : words("... (" + count + " more)", FADED).newLine();
        }

        /**
         * Centers the lines.
         *
         * @return this builder
         */
        public Builder centered()
        {
            centered = true;
            return this;
        }

        /**
         * Finishes the label.
         *
         * @return the label
         */
        public GraphLabel build()
        {
            if (!line.isEmpty())
            {
                newLine();
            }
            return new GraphLabel(List.copyOf(lines), centered);
        }
    }
}
