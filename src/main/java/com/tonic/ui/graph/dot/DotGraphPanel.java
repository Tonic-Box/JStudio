package com.tonic.ui.graph.dot;

import com.tonic.graph.dot.DotParser;
import com.tonic.ui.core.component.LoadingOverlay;
import com.tonic.ui.graph.diagram.GraphCanvas;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;

/** The interactive, read-only DOT diagram: a pan and zoom graph with a toolbar, drawn in the background and fitted to view. */
public final class DotGraphPanel extends JPanel
{

    private final String dotSource;
    private final GraphCanvas canvas = new GraphCanvas();
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);

    /**
     * Starts to draw the graph of the DOT text, with a card to switch to the raw source.
     *
     * @param dotSource the DOT text to draw
     */
    public DotGraphPanel(String dotSource)
    {
        super(new BorderLayout());
        this.dotSource = dotSource == null ? "" : dotSource;
        canvas.setBackdrop(JStudioTheme.getBgPrimary());

        LoadingOverlay overlay = new LoadingOverlay();
        content.add(overlay.over(canvas), "graph");
        content.add(sourceArea(), "dot");
        add(buildToolbar(), BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
        overlay.load("Drawing the diagram...", load -> DotGraphBuilder.build(DotParser.parse(this.dotSource), load::isCancelled), canvas::showFitted);
    }

    private JComponent sourceArea()
    {
        JTextArea area = new JTextArea(dotSource.trim());
        area.setEditable(false);
        area.setBackground(JStudioTheme.getBgPrimary());
        area.setFont(JStudioTheme.getCodeFont(13));
        area.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        return scroll;
    }

    private JToolBar buildToolbar()
    {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));

        bar.add(button("Zoom +", canvas::zoomIn));
        bar.add(button("Zoom -", canvas::zoomOut));
        bar.add(button("Fit", canvas::fit));
        bar.addSeparator();

        JToggleButton viewDot = new JToggleButton("View DOT");
        style(viewDot);
        viewDot.addActionListener(e ->
        {
            cards.show(content, viewDot.isSelected() ? "dot" : "graph");
            viewDot.setText(viewDot.isSelected() ? "View graph" : "View DOT");
        });
        bar.add(viewDot);

        bar.add(button("Copy DOT", this::copyDot));
        bar.add(button("Save as PNG", () -> canvas.savePng("Save diagram as PNG", "diagram.png")));
        return bar;
    }

    private JButton button(String text, Runnable action)
    {
        JButton b = new JButton(text);
        style(b);
        b.addActionListener(e -> action.run());
        return b;
    }

    private void style(AbstractButton b)
    {
        b.setFont(JStudioTheme.getUIFont(12));
        b.setBackground(JStudioTheme.getBgSurface());
        b.setForeground(JStudioTheme.getTextPrimary());
        b.setFocusPainted(false);
    }

    private void copyDot()
    {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(dotSource), null);
    }
}
