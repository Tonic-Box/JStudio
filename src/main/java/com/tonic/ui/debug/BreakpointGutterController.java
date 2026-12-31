package com.tonic.ui.debug;

import com.tonic.event.EventBus;
import com.tonic.event.events.BreakpointsChangedEvent;
import com.tonic.event.events.DebugSessionEvent;
import com.tonic.model.Breakpoint;
import com.tonic.model.CodePlace;
import com.tonic.service.debug.BreakpointService;
import com.tonic.service.debug.DebugFrame;
import com.tonic.service.debug.DebugService;
import com.tonic.service.debug.DebugSession;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.Gutter;
import org.fife.ui.rtextarea.GutterIconInfo;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import java.awt.Component;
import java.awt.Point;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Shows the breakpoints and the place a program is paused at beside the lines of an editor view. A click sets or removes a breakpoint, one on the paused line resumes the program. */
public final class BreakpointGutterController
{
    private final RSyntaxTextArea textArea;
    private final RTextScrollPane scrollPane;
    private final CodeLines lines;

    private final List<GutterIconInfo> icons = new ArrayList<>();
    private final MouseAdapter mouse;
    private final EventBus.EventHandler<BreakpointsChangedEvent> breakpointHandler = event -> updateIcons();
    private final EventBus.EventHandler<DebugSessionEvent> sessionHandler = event -> updateIcons();

    /**
     * Creates the controller and listens for clicks beside the lines.
     *
     * @param textArea the text the lines are of
     * @param scrollPane the scroll pane that shows the marks
     * @param lines tells which code the lines stand for
     */
    public BreakpointGutterController(RSyntaxTextArea textArea, RTextScrollPane scrollPane, CodeLines lines)
    {
        this.textArea = textArea;
        this.scrollPane = scrollPane;
        this.lines = lines;
        this.mouse = new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent event)
            {
                if (event.getButton() == MouseEvent.BUTTON1)
                {
                    clicked(lineAt(event));
                }
            }
        };
        listenToGutter();
    }

    private void clicked(int line)
    {
        if (line > 0 && line == pausedLine())
        {
            DebugService.getInstance().getCurrent().resume();
        }
        else if (line > 0)
        {
            toggle(line);
        }
    }

    private void toggle(int line)
    {
        List<Breakpoint> present = breakpointsAt(line);
        if (present.isEmpty())
        {
            lines.placesAt(line).forEach(BreakpointService.getInstance()::toggle);
        }
        else
        {
            present.forEach(breakpoint -> BreakpointService.getInstance().remove(breakpoint.getPlace()));
        }
    }

    private List<Breakpoint> breakpointsAt(int line)
    {
        List<Breakpoint> found = new ArrayList<>();
        for (Breakpoint breakpoint : BreakpointService.getInstance().getAll())
        {
            if (lines.lineOf(breakpoint.getPlace()) == line)
            {
                found.add(breakpoint);
            }
        }
        return found;
    }

    /**
     * Makes the menu items for the breakpoints of a line.
     *
     * @param line the line, counted from 1
     * @return the items, or none for a line without code
     */
    public List<JMenuItem> createMenuItems(int line)
    {
        List<JMenuItem> items = new ArrayList<>();
        List<Breakpoint> present = breakpointsAt(line);
        List<CodePlace> places = lines.placesAt(line);
        if (present.isEmpty() && places.isEmpty())
        {
            return items;
        }
        items.add(item(present.isEmpty() ? "Add Breakpoint" : "Remove Breakpoint", event -> toggle(line)));
        if (!present.isEmpty())
        {
            boolean enabled = present.stream().anyMatch(Breakpoint::isEnabled);
            items.add(item(enabled ? "Disable Breakpoint" : "Enable Breakpoint", event -> present.forEach(breakpoint -> BreakpointService.getInstance().setEnabled(breakpoint.getPlace(), !enabled))));
        }
        DebugSession paused = DebugService.getInstance().getPaused();
        if (paused != null && !places.isEmpty())
        {
            items.add(item("Run to Here", event -> paused.runTo(places)));
        }
        return items;
    }

    private static JMenuItem item(String text, ActionListener action)
    {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(action);
        return item;
    }

    /** Follows the breakpoints and the debugger; call when the view is added to a window. */
    public void attach()
    {
        EventBus.getInstance().register(BreakpointsChangedEvent.class, breakpointHandler);
        EventBus.getInstance().register(DebugSessionEvent.class, sessionHandler);
        updateIcons();
    }

    /** Stops following them; call when the view is removed from its window. */
    public void detach()
    {
        EventBus.getInstance().unregister(BreakpointsChangedEvent.class, breakpointHandler);
        EventBus.getInstance().unregister(DebugSessionEvent.class, sessionHandler);
    }

    /** Draws the marks again, as when the text has changed. */
    public void updateIcons()
    {
        listenToGutter();
        Gutter gutter = scrollPane.getGutter();
        icons.forEach(gutter::removeTrackingIcon);
        icons.clear();

        Map<Integer, DebugMarker> markers = new TreeMap<>();
        for (Breakpoint breakpoint : BreakpointService.getInstance().getAll())
        {
            int line = lines.lineOf(breakpoint.getPlace());
            if (line > 0)
            {
                boolean active = breakpoint.isEnabled() && !BreakpointService.getInstance().isMuted();
                markers.merge(line, active ? DebugMarker.BREAKPOINT : DebugMarker.IDLE_BREAKPOINT, (one, other) -> one == DebugMarker.BREAKPOINT ? one : other);
            }
        }
        int paused = pausedLine();
        if (paused > 0)
        {
            markers.put(paused, DebugMarker.PAUSED);
        }
        markers.forEach((line, marker) -> mark(gutter, line, marker));
    }

    private void mark(Gutter gutter, int line, DebugMarker marker)
    {
        if (line > textArea.getLineCount())
        {
            return;
        }
        try
        {
            icons.add(gutter.addLineTrackingIcon(line - 1, marker, marker == DebugMarker.PAUSED ? "Paused here, click to resume" : "Breakpoint"));
        }
        catch (BadLocationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private int pausedLine()
    {
        DebugSession paused = DebugService.getInstance().getPaused();
        List<DebugFrame> frames = paused == null ? List.of() : paused.getFrames();
        return frames.isEmpty() ? -1 : lines.lineOf(frames.get(0));
    }

    private void listenToGutter()
    {
        for (Component child : scrollPane.getGutter().getComponents())
        {
            if (child.getClass().getSimpleName().contains("IconRowHeader"))
            {
                child.removeMouseListener(mouse);
                child.addMouseListener(mouse);
            }
        }
    }

    private int lineAt(MouseEvent event)
    {
        Point inText = SwingUtilities.convertPoint((Component) event.getSource(), event.getPoint(), textArea);
        int offset = textArea.viewToModel2D(inText);
        try
        {
            return offset < 0 ? -1 : textArea.getLineOfOffset(offset) + 1;
        }
        catch (BadLocationException e)
        {
            return -1;
        }
    }
}
