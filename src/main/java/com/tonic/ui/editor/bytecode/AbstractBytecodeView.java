package com.tonic.ui.editor.bytecode;

import com.tonic.yabr.parser.MethodEntry;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.service.debug.DebugFrame;
import com.tonic.ui.core.component.Load;
import com.tonic.ui.debug.BreakpointGutterController;
import com.tonic.ui.debug.CodeLines;
import com.tonic.ui.editor.dual.BcLocation;
import com.tonic.ui.editor.dual.BytecodeLineIndex;
import com.tonic.ui.editor.view.AbstractTextView;
import com.tonic.ui.editor.view.ClassListing;
import com.tonic.ui.theme.*;

import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.text.BadLocationException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** The base for views that show disassembled methods: the colors, the breakpoints beside the lines, lines that are highlighted on a click, and the places of the instructions. */
public abstract class AbstractBytecodeView extends AbstractTextView
{

    private static final String SYNTAX_STYLE = "text/bytecode";

    static
    {
        registerSyntax(SYNTAX_STYLE, BytecodeTokenMaker.class);
    }

    private final Map<Integer, Object> highlightedLines = new HashMap<>();
    private int lastClickedLine = -1;

    private IntConsumer onLineActivated;
    private BytecodeLineIndex lineIndex = BytecodeLineIndex.parse("");
    private final CodeLines lines = new BytecodeLines();
    private final BreakpointGutterController breakpointGutter;

    protected AbstractBytecodeView()
    {
        super(SYNTAX_STYLE);
        BytecodeTokenMaker.color(textArea.getSyntaxScheme());

        scrollPane.setIconRowHeaderEnabled(true);
        breakpointGutter = new BreakpointGutterController(textArea, scrollPane, lines);

        add(loadingOverlay.over(scrollPane), BorderLayout.CENTER);

        setupMouseListener();
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        breakpointGutter.attach();
    }

    @Override
    public void removeNotify()
    {
        breakpointGutter.detach();
        super.removeNotify();
    }

    /**
     * Names the class of the methods.
     *
     * @return its internal name
     */
    protected abstract String getOwner();

    /**
     * Tells whether the listing shows code the project has, in which breakpoints can be set.
     *
     * @return false for code that a program still runs although the project has replaced it
     */
    protected boolean isOfCurrentCode()
    {
        return true;
    }

    private int displayLineForPc(String methodKey, int pc)
    {
        List<Integer> lines = lineIndex.displayLinesForPcRange(methodKey, pc, pc);
        return lines.isEmpty() ? -1 : lines.get(0);
    }

    private void setupMouseListener()
    {
        textArea.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getButton() != MouseEvent.BUTTON1) return;

                try
                {
                    int offset = textArea.viewToModel2D(e.getPoint());
                    int lineNum = textArea.getLineOfOffset(offset);
                    if (lineNum < 0) return;

                    if (e.getClickCount() == 2 && onLineActivated != null)
                    {
                        lastClickedLine = lineNum;
                        onLineActivated.accept(lineNum);
                        return;
                    }

                    if (e.isControlDown())
                    {
                        toggleHighlight(lineNum);
                    }
                    else if (e.isShiftDown() && lastClickedLine >= 0)
                    {
                        highlightRange(lastClickedLine, lineNum);
                    }
                    else
                    {
                        clearHighlights();
                    }
                    lastClickedLine = lineNum;
                }
                catch (BadLocationException ignored)
                {
                }
            }

            @Override
            public void mousePressed(MouseEvent e)
            {
                maybeShowBreakpointMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e)
            {
                maybeShowBreakpointMenu(e);
            }
        });
    }

    private void maybeShowBreakpointMenu(MouseEvent e)
    {
        if (!e.isPopupTrigger())
        {
            return;
        }
        int offset = textArea.viewToModel2D(e.getPoint());
        List<JMenuItem> items;
        try
        {
            items = offset < 0 ? List.of() : breakpointGutter.createMenuItems(textArea.getLineOfOffset(offset) + 1);
        }
        catch (BadLocationException ex)
        {
            throw new IllegalStateException(ex);
        }
        if (!items.isEmpty())
        {
            JPopupMenu menu = new JPopupMenu();
            items.forEach(menu::add);
            menu.show(textArea, e.getX(), e.getY());
        }
    }

    /**
     * Disassembles methods and shows them.
     *
     * @param message what is shown meanwhile
     * @param work writes the listing with a heading for each method, off the event thread
     */
    protected final void loadListing(String message, Load.Work<String> work)
    {
        load(message, load ->
        {
            String text = work.run(load);
            return new Disassembly(createDocument(text), BytecodeLineIndex.parse(text));
        }, this::show);
    }

    /**
     * Disassembles a method.
     *
     * @param method the method
     * @return its instructions, or a remark when it has no code
     */
    protected static String disassemble(MethodEntry method)
    {
        return method.getCodeAttribute() == null ? ClassListing.NO_CODE : new BytecodeFormatter(method).format();
    }

    private void show(Disassembly disassembly)
    {
        clearHighlights();
        showDocument(disassembly.document);
        lineIndex = disassembly.lineIndex;
        breakpointGutter.updateIcons();
    }

    @Override
    public void highlightLine(int line)
    {
        whenLoaded(() ->
        {
            clearHighlights();
            addHighlight(line - 1);
            moveCaretTo(line - 2);
            scrollToDisplayLine(line - 1);
            textArea.requestFocus();
        });
    }

    /**
     * Highlights and selects an instruction once the text has loaded; when the method has no instruction there, its header.
     *
     * @param methodName the method's name
     * @param methodDesc the method's descriptor
     * @param pc the instruction's bytecode offset
     */
    public void highlightPC(String methodName, String methodDesc, int pc)
    {
        whenLoaded(() ->
        {
            int line = displayLineForPc(methodName + methodDesc, pc);
            selectLine(line < 0 ? lineIndex.headerLine(methodName, methodDesc) : line);
        });
    }

    /**
     * Highlights a method's header and moves the caret there, once the text has loaded.
     *
     * @param methodName the method's name
     * @param methodDesc the method's descriptor, or null to take the first method with that name
     */
    public void scrollToMethod(String methodName, String methodDesc)
    {
        whenLoaded(() -> selectLine(lineIndex.headerLine(methodName, methodDesc)));
    }

    protected final void selectLine(int line)
    {
        if (line < 0)
        {
            return;
        }
        clearHighlights();
        addHighlight(line);
        lastClickedLine = line;
        moveCaretTo(line);
        textArea.requestFocus();
    }

    /**
     * Highlights an instruction and scrolls to it once the text has loaded, without taking the keyboard from another view.
     *
     * @param place the instruction
     */
    public void showPlace(CodePlace place)
    {
        whenLoaded(() ->
        {
            int line = lineIn(place) - 1;
            if (line >= 0)
            {
                clearHighlights();
                addHighlight(line);
                moveCaretTo(line);
                scrollToDisplayLine(line);
            }
        });
    }

    private int lineIn(CodePlace place)
    {
        MemberName method = place.getMethod();
        int line = method.getOwner().equals(getOwner()) ? displayLineForPc(method.getName() + method.getDescriptor(), place.getOffset()) : -1;
        return line < 0 ? -1 : line + 1;
    }

    /** Removes every line highlight. */
    public void clearHighlights()
    {
        highlightedLines.values().forEach(textArea::removeLineHighlight);
        highlightedLines.clear();
    }

    /**
     * Highlights a line, if not already highlighted.
     *
     * @param lineNumber the 0-based line
     */
    public void addHighlight(int lineNumber)
    {
        if (!highlightedLines.containsKey(lineNumber))
        {
            try
            {
                Color highlightColor = JStudioTheme.getAccentSecondary();
                Color bgColor = new Color(highlightColor.getRed(), highlightColor.getGreen(), highlightColor.getBlue(), 100);
                Object tag = textArea.addLineHighlight(lineNumber, bgColor);
                highlightedLines.put(lineNumber, tag);
            }
            catch (BadLocationException ignored)
            {
            }
        }
    }

    /**
     * Sets the listener fired on a double-click; the dual view uses it for cross-pane highlighting.
     *
     * @param onLineActivated receives the 0-based display line double-clicked, or null for none
     */
    public void setOnLineActivated(IntConsumer onLineActivated)
    {
        this.onLineActivated = onLineActivated;
    }

    /**
     * Finds the instruction shown on a display line.
     *
     * @param displayLine the 0-based display line
     * @return the instruction's location, or null when the line is not an instruction
     */
    public BcLocation locationAtLine(int displayLine)
    {
        return lineIndex.locationAtLine(displayLine);
    }

    /**
     * Replaces the highlights with every instruction line of a method in an offset range, and scrolls the first into view.
     *
     * @param methodKey the method's name followed by its descriptor
     * @param pcLo the lowest offset, inclusive
     * @param pcHi the highest offset, inclusive
     * @return whether any instruction matched; when none does the existing highlights are kept
     */
    public boolean highlightPcSpan(String methodKey, int pcLo, int pcHi)
    {
        List<Integer> displayLines = lineIndex.displayLinesForPcRange(methodKey, pcLo, pcHi);
        if (displayLines.isEmpty())
        {
            return false;
        }
        clearHighlights();
        for (int line : displayLines)
        {
            addHighlight(line);
        }
        scrollToDisplayLine(displayLines.get(0));
        return true;
    }

    private void toggleHighlight(int line)
    {
        Object tag = highlightedLines.remove(line);
        if (tag == null)
        {
            addHighlight(line);
        }
        else
        {
            textArea.removeLineHighlight(tag);
        }
    }

    private void highlightRange(int from, int to)
    {
        for (int line = Math.min(from, to); line <= Math.max(from, to); line++)
        {
            addHighlight(line);
        }
    }

    private void scrollToDisplayLine(int zeroBasedLine)
    {
        try
        {
            int offset = textArea.getLineStartOffset(zeroBasedLine);
            Rectangle2D view = textArea.modelToView2D(offset);
            if (view != null)
            {
                Rectangle rect = view.getBounds();
                rect.height = textArea.getHeight() / 3;
                textArea.scrollRectToVisible(rect);
            }
        }
        catch (BadLocationException ignored)
        {
        }
    }

    /** Finds instructions by the lines they are listed on. */
    private final class BytecodeLines implements CodeLines
    {
        @Override
        public List<CodePlace> placesAt(int line)
        {
            BcLocation location = isOfCurrentCode() ? locationAtLine(line - 1) : null;
            return location == null ? List.of() : List.of(new CodePlace(new MemberName(getOwner(), location.getMethodName(), location.getMethodDesc()), location.getPc()));
        }

        @Override
        public int lineOf(CodePlace place)
        {
            return isOfCurrentCode() ? lineIn(place) : -1;
        }

        @Override
        public int lineOf(DebugFrame frame)
        {
            return frame.isOfCurrentCode() == isOfCurrentCode() ? lineIn(frame.getPlace()) : -1;
        }
    }

    /** A listing, and where its instructions are in it. */
    private static final class Disassembly
    {

        private final RSyntaxDocument document;
        private final BytecodeLineIndex lineIndex;

        private Disassembly(RSyntaxDocument document, BytecodeLineIndex lineIndex)
        {
            this.document = document;
            this.lineIndex = lineIndex;
        }
    }
}
