package com.tonic.ui.core.component;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Shows bytes as hexadecimal numbers and as characters, sixteen to a line, with the offset of each line. Only the lines in view are drawn, so the number of bytes does not matter. */
public final class HexDump extends JComponent implements Scrollable
{

    private static final int ROW = 16;
    private static final int HEX_COLUMN = 10;
    private static final int TEXT_COLUMN = 60;
    private static final int COLUMNS = TEXT_COLUMN + ROW;
    private static final int MARGIN = 8;
    private static final int MAGIC = 0xCAFEBABE;

    private byte[] bytes = new byte[0];
    private int anchor = 0;
    private int lead = -1;
    private boolean selectsText = false;

    /** Creates the dump without bytes. */
    public HexDump()
    {
        setFocusable(true);
        setOpaque(true);
        setFont(JStudioTheme.getCodeFont(12));
        Selector selector = new Selector();
        addMouseListener(selector);
        addMouseMotionListener(selector);
        setAutoscrolls(true);
        int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bind(KeyStroke.getKeyStroke('C', menu), "copy", this::copy);
        bind(KeyStroke.getKeyStroke('A', menu), "selectAll", () -> select(0, bytes.length));
    }

    private void bind(KeyStroke key, String name, Runnable action)
    {
        getInputMap().put(key, name);
        getActionMap().put(name, new AbstractAction()
        {
            @Override
            public void actionPerformed(ActionEvent e)
            {
                action.run();
            }
        });
    }

    /**
     * Shows other bytes, with nothing selected.
     *
     * @param bytes the bytes, which are not copied
     */
    public void setBytes(byte[] bytes)
    {
        this.bytes = bytes;
        anchor = 0;
        lead = -1;
        revalidate();
        repaint();
    }

    /**
     * Gets the shown bytes.
     *
     * @return the bytes, not a copy
     */
    public byte[] getBytes()
    {
        return bytes;
    }

    /**
     * Selects bytes and scrolls to the first of them.
     *
     * @param start the offset of the first byte
     * @param length the number of bytes
     */
    public void select(int start, int length)
    {
        anchor = start;
        lead = start + length - 1;
        repaint();
        FontMetrics metrics = getFontMetrics(getFont());
        scrollRectToVisible(new Rectangle(0, start / ROW * metrics.getHeight(), 1, metrics.getHeight()));
    }

    /**
     * Gets the offset of the first selected byte.
     *
     * @return the offset, or -1 when nothing is selected
     */
    public int getSelectionStart()
    {
        return lead < 0 ? -1 : Math.min(anchor, lead);
    }

    /**
     * Gets what is selected, as it was selected: the numbers, or the characters.
     *
     * @return the text, or null when nothing is selected
     */
    public String getSelectedText()
    {
        if (lead < 0)
        {
            return null;
        }
        int end = Math.max(anchor, lead) + 1;
        StringBuilder text = new StringBuilder();
        for (int i = getSelectionStart(); i < end; i++)
        {
            if (selectsText)
            {
                text.append(character(bytes[i]));
            }
            else
            {
                text.append(text.length() == 0 ? "" : " ").append(hex(bytes[i]));
            }
        }
        return text.toString();
    }

    /** Copies what is selected to the clipboard. */
    public void copy()
    {
        String selected = getSelectedText();
        if (selected != null)
        {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(selected), null);
        }
    }

    private static String hex(byte value)
    {
        return new String(new char[]{digit(value >> 4), digit(value)});
    }

    private static char digit(int value)
    {
        return Character.toUpperCase(Character.forDigit(value & 0xF, 16));
    }

    private static char character(byte value)
    {
        return value >= 32 && value < 127 ? (char) value : '.';
    }

    private int rows()
    {
        return (bytes.length + ROW - 1) / ROW;
    }

    private static int hexColumn(int index)
    {
        return HEX_COLUMN + 3 * index + (index >= ROW / 2 ? 1 : 0);
    }

    @Override
    protected void paintComponent(Graphics g)
    {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(getFont());
        Rectangle clip = g2.getClipBounds();
        g2.setColor(JStudioTheme.getBgTertiary());
        g2.fill(clip);

        int height = g2.getFontMetrics().getHeight();
        int last = Math.min(rows() - 1, (clip.y + clip.height - 1) / height);
        for (int row = clip.y / height; row <= last; row++)
        {
            paintRow(g2, row);
        }
        g2.dispose();
    }

    private void paintRow(Graphics2D g, int row)
    {
        FontMetrics metrics = g.getFontMetrics();
        int width = metrics.charWidth('0');
        int top = row * metrics.getHeight();
        int baseline = top + metrics.getAscent();
        int first = getSelectionStart();
        int last = Math.max(anchor, lead);

        g.setColor(JStudioTheme.getSuccess());
        g.drawString(String.format("%08X", row * ROW), MARGIN, baseline);
        for (int i = 0; i < ROW && row * ROW + i < bytes.length; i++)
        {
            int offset = row * ROW + i;
            int hexAt = MARGIN + hexColumn(i) * width;
            int textAt = MARGIN + (TEXT_COLUMN + i) * width;
            if (first >= 0 && offset >= first && offset <= last)
            {
                g.setColor(JStudioTheme.getSelection());
                g.fillRect(hexAt, top, 2 * width, metrics.getHeight());
                g.fillRect(textAt, top, width, metrics.getHeight());
            }
            g.setColor(hexColor(offset));
            g.drawString(hex(bytes[offset]), hexAt, baseline);
            g.setColor(JStudioTheme.getAccent());
            g.drawString(String.valueOf(character(bytes[offset])), textAt, baseline);
        }
    }

    private Color hexColor(int offset)
    {
        return offset < 4 && isClass() ? JStudioTheme.getWarning() : JStudioTheme.getTextPrimary();
    }

    private boolean isClass()
    {
        return bytes.length >= 4 && ((bytes[0] & 0xFF) << 24 | (bytes[1] & 0xFF) << 16 | (bytes[2] & 0xFF) << 8 | bytes[3] & 0xFF) == MAGIC;
    }

    private int offsetAt(Point point)
    {
        FontMetrics metrics = getFontMetrics(getFont());
        int row = Math.max(0, Math.min(point.y / metrics.getHeight(), rows() - 1));
        int column = (point.x - MARGIN) / metrics.charWidth('0');
        int index = column >= TEXT_COLUMN - 1 ? column - TEXT_COLUMN : (column - HEX_COLUMN - (column >= hexColumn(ROW / 2) ? 1 : 0)) / 3;
        return Math.min(row * ROW + Math.max(0, Math.min(index, ROW - 1)), bytes.length - 1);
    }

    /**
     * Creates the heading of the columns, to go above the dump in its scroll pane.
     *
     * @return the heading, which follows the font of the dump
     */
    public JComponent createHeader()
    {
        return new Header();
    }

    @Override
    public Dimension getPreferredSize()
    {
        FontMetrics metrics = getFontMetrics(getFont());
        return new Dimension(2 * MARGIN + COLUMNS * metrics.charWidth('0'), rows() * metrics.getHeight());
    }

    @Override
    public Dimension getPreferredScrollableViewportSize()
    {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction)
    {
        return getFontMetrics(getFont()).getHeight();
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
    {
        return visible.height;
    }

    @Override
    public boolean getScrollableTracksViewportWidth()
    {
        return getParent().getWidth() > getPreferredSize().width;
    }

    @Override
    public boolean getScrollableTracksViewportHeight()
    {
        return getParent().getHeight() > getPreferredSize().height;
    }

    /** The names of the columns. */
    private final class Header extends JComponent
    {

        @Override
        public Dimension getPreferredSize()
        {
            return new Dimension(HexDump.this.getPreferredSize().width, HexDump.this.getFontMetrics(HexDump.this.getFont()).getHeight() + MARGIN);
        }

        @Override
        protected void paintComponent(Graphics g)
        {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(JStudioTheme.getBgSecondary());
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.setColor(JStudioTheme.getBorder());
            g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);

            g2.setFont(HexDump.this.getFont());
            g2.setColor(JStudioTheme.getTextSecondary());
            int width = g2.getFontMetrics().charWidth('0');
            int baseline = MARGIN / 2 + g2.getFontMetrics().getAscent();
            g2.drawString("Offset", MARGIN, baseline);
            for (int i = 0; i < ROW; i++)
            {
                g2.drawString(hex((byte) i), MARGIN + hexColumn(i) * width, baseline);
            }
            g2.drawString("ASCII", MARGIN + TEXT_COLUMN * width, baseline);
            g2.dispose();
        }
    }

    /** Selects bytes with the mouse. */
    private final class Selector extends MouseAdapter
    {

        @Override
        public void mousePressed(MouseEvent e)
        {
            requestFocusInWindow();
            if (bytes.length == 0)
            {
                return;
            }
            int offset = offsetAt(e.getPoint());
            if (!e.isShiftDown() || lead < 0)
            {
                anchor = offset;
                selectsText = e.getX() >= MARGIN + (TEXT_COLUMN - 1) * getFontMetrics(getFont()).charWidth('0');
            }
            lead = offset;
            repaint();
        }

        @Override
        public void mouseDragged(MouseEvent e)
        {
            if (bytes.length > 0)
            {
                lead = offsetAt(e.getPoint());
                scrollRectToVisible(new Rectangle(e.getX(), e.getY(), 1, 1));
                repaint();
            }
        }
    }
}
