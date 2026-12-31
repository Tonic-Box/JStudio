package com.tonic.ui.editor.graph;

import com.mxgraph.view.mxGraph;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.core.component.FilterableComboBox;
import com.tonic.ui.editor.view.AbstractEditorView;
import com.tonic.ui.file.FileExports;
import com.tonic.ui.graph.diagram.Diagram;
import com.tonic.ui.graph.diagram.GraphCanvas;
import com.tonic.ui.graph.diagram.GraphLayout;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeChanges;
import lombok.RequiredArgsConstructor;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

/** The base of the graph views: a toolbar, the graph and its DOT text. Subclasses say what is drawn; that and the layout are done off the event thread. */
public abstract class AbstractGraphView extends AbstractEditorView
{

    private static final String GRAPH_CARD = "GRAPH";
    private static final String DOT_CARD = "DOT";
    private static final String NOTE_CARD = "NOTE";
    private static final int FONT_SIZE = 11;

    protected final ClassEntryModel classEntry;
    protected final GraphCanvas canvas = new GraphCanvas();

    private final boolean allMethods;
    private final DotSourceView dotView = new DotSourceView();
    private final JLabel note = new JLabel("", SwingConstants.CENTER);
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JToolBar toolbar = new JToolBar();
    private final FilterableComboBox<MethodChoice> methodSelector = new FilterableComboBox<>(MethodChoice::toString);
    private final JComboBox<GraphLayout> layoutSelector = new JComboBox<>(GraphLayout.values());
    private int nextOption;

    private MethodChoice drawnChoice;
    private String dot = "";
    private boolean dotShown;

    /**
     * Creates the view; the graph is drawn when it is shown.
     *
     * @param classEntry the class the graph is drawn from
     * @param allMethods whether all methods can be drawn together, or only one at a time
     */
    protected AbstractGraphView(ClassEntryModel classEntry, boolean allMethods)
    {
        this.classEntry = classEntry;
        this.allMethods = allMethods;

        content.setBackground(JStudioTheme.getBgTertiary());
        canvas.setBackdrop(JStudioTheme.getBgTertiary());
        note.setForeground(JStudioTheme.getTextSecondary());
        content.add(canvas, GRAPH_CARD);
        content.add(dotView, DOT_CARD);
        content.add(note, NOTE_CARD);
        fillToolbar();
        add(toolbar, BorderLayout.NORTH);
        add(loadingOverlay.over(content), BorderLayout.CENTER);

        methodSelector.addActionListener(e -> methodChosen());
        layoutSelector.addActionListener(e -> reload());
        ThemeChanges.follow(this, this::reload);
    }

    private void fillToolbar()
    {
        toolbar.setFloatable(false);
        toolbar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));

        ButtonGroup modes = new ButtonGroup();
        JToggleButton graphButton = option(new JToggleButton("Visual", true), () -> showDot(false));
        JToggleButton dotButton = option(new JToggleButton("DOT"), () -> showDot(true));
        modes.add(graphButton);
        modes.add(dotButton);
        toolbar.add(graphButton);
        toolbar.add(dotButton);
        toolbar.addSeparator();

        methodSelector.setFont(JStudioTheme.getCodeFont(FONT_SIZE));
        methodSelector.setMaximumSize(new Dimension(250, 25));
        methodSelector.setPreferredSize(new Dimension(200, 25));
        toolbar.add(new JLabel(" Method: "));
        toolbar.add(methodSelector);
        toolbar.addSeparator();
        nextOption = toolbar.getComponentCount();

        toolbar.add(iconButton("zoom_in", "Zoom In (Mouse Wheel)", canvas::zoomIn));
        toolbar.add(iconButton("zoom_out", "Zoom Out (Mouse Wheel)", canvas::zoomOut));
        toolbar.add(iconButton("fit", "Fit to Window", canvas::fit));
        toolbar.addSeparator();

        layoutSelector.setFont(JStudioTheme.getCodeFont(FONT_SIZE));
        layoutSelector.setMaximumSize(new Dimension(120, 25));
        toolbar.add(new JLabel(" Layout: "));
        toolbar.add(layoutSelector);
        toolbar.add(Box.createHorizontalGlue());

        toolbar.add(option(new JButton("Export DOT"), this::exportDot));
        toolbar.add(option(new JButton("Export PNG"), () -> canvas.savePng("Export PNG", classEntry.getSimpleName() + ".png")));
    }

    private static JButton iconButton(String icon, String tooltip, Runnable action)
    {
        JButton button = new JButton(Icons.getIcon(icon, 16));
        button.setToolTipText(tooltip);
        button.addActionListener(e -> action.run());
        return button;
    }

    protected static <B extends AbstractButton> B option(B button, Runnable action)
    {
        button.setFont(JStudioTheme.getCodeFont(FONT_SIZE));
        button.addActionListener(e -> action.run());
        return button;
    }

    /**
     * Adds what the view can be told to the toolbar.
     *
     * @param options the components, in order
     */
    protected final void addOptions(JComponent... options)
    {
        for (JComponent option : options)
        {
            toolbar.add(option, nextOption++);
        }
        toolbar.add(new JToolBar.Separator(), nextOption++);
    }

    /**
     * Returns the work that draws the graph as it was asked for; called on the event thread, where the options can be read.
     *
     * @param method the method to draw, or null for all methods
     * @return the work
     */
    protected abstract Drawing prepare(MethodEntryModel method);

    @Override
    protected void startLoading()
    {
        offerMethods();
        if (drawnChoice == null)
        {
            loaded = true;
            note.setText("No method of this class has code.");
            showCard();
            return;
        }

        Drawing drawing = prepare(drawnChoice.getMethod());
        GraphLayout layout = (GraphLayout) layoutSelector.getSelectedItem();
        double scale = canvas.getGraph().getView().getScale();
        load("Drawing the graph...", load ->
        {
            Diagram diagram = new Diagram(scale, load::isCancelled);
            String text = drawing.draw(diagram);
            return new Result(diagram, diagram.finish(layout), text, dotView.documentOf(text));
        }, this::show);
    }

    private void offerMethods()
    {
        List<MethodChoice> choices = new ArrayList<>();
        if (allMethods)
        {
            choices.add(new MethodChoice(null));
        }
        for (MethodEntryModel method : classEntry.getMethods())
        {
            if (method.getMethodEntry().getCodeAttribute() != null)
            {
                choices.add(new MethodChoice(method));
            }
        }

        int kept = choices.indexOf(methodSelector.getChosen());
        drawnChoice = choices.isEmpty() ? null : choices.get(Math.max(0, kept));
        methodSelector.setAllItems(choices);
        if (drawnChoice != null)
        {
            methodSelector.setSelectedItem(drawnChoice);
        }
    }

    private void methodChosen()
    {
        if (!methodSelector.isFiltering() && drawnChoice != null && !drawnChoice.equals(methodSelector.getChosen()))
        {
            reload();
        }
    }

    private void show(Result result)
    {
        dot = result.dot;
        dotView.show(result.document);
        canvas.showStart(result.graph);
        note.setText(describe(result.diagram));
        showCard();
    }

    private static String describe(Diagram diagram)
    {
        if (diagram.isTooLarge())
        {
            return String.format("This graph has %,d nodes, too many to draw. Choose less to show, or read its DOT text.", diagram.getVertexCount());
        }
        return diagram.getVertexCount() == 0 ? "There is nothing to draw." : "";
    }

    private void showDot(boolean shown)
    {
        dotShown = shown;
        showCard();
    }

    private void showCard()
    {
        cards.show(content, dotShown ? DOT_CARD : note.getText().isEmpty() ? GRAPH_CARD : NOTE_CARD);
    }

    private void exportDot()
    {
        if (dot.isEmpty())
        {
            JOptionPane.showMessageDialog(this, "There is no graph to export yet.", "Export DOT", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String text = dot;
        FileExports.saveText(this, "Export DOT", classEntry.getSimpleName() + ".dot", "Graphviz files", List.of("dot"), chosen -> text, written -> FileExports.showWritten(this, "Export DOT", written));
    }

    @Override
    public void copySelection()
    {
        copyToClipboard(getSelectedText());
    }

    @Override
    public String getSelectedText()
    {
        return dotShown ? dotView.getSelectedText() : null;
    }

    @Override
    public void goToLine(int line)
    {
        if (dotShown)
        {
            whenLoaded(() -> dotView.goToLine(line));
        }
    }

    @Override
    public void showFindDialog()
    {
        if (dotShown)
        {
            dotView.showFindDialog();
        }
    }

    @Override
    public void scrollToText(String text)
    {
        if (dotShown)
        {
            whenLoaded(() -> dotView.scrollToText(text));
        }
    }

    @Override
    public void setFontSize(int size)
    {
        dotView.setFontSize(size);
    }

    @Override
    public void setWordWrap(boolean enabled)
    {
        dotView.setWordWrap(enabled);
    }

    /** The work that draws a graph. */
    @FunctionalInterface
    protected interface Drawing
    {
        /**
         * Adds what is drawn to a diagram, off the event thread.
         *
         * @param diagram the diagram, which is laid out afterwards
         * @return the graph as DOT text
         * @throws Exception if the graph cannot be made
         */
        String draw(Diagram diagram) throws Exception;
    }

    /** A graph that is ready to be shown. */
    @RequiredArgsConstructor
    private static final class Result
    {

        private final Diagram diagram;
        private final mxGraph graph;
        private final String dot;
        private final RSyntaxDocument document;
    }
}
