package com.tonic.ui.editor.source;

import com.tonic.event.EventBus;
import com.tonic.event.events.DebugFrameShownEvent;
import com.tonic.model.MemberName;
import com.tonic.service.debug.DebugFrame;
import com.tonic.service.debug.DebugService;
import com.tonic.service.debug.DebugSession;
import com.tonic.service.debug.StatementLines;
import com.tonic.service.debug.Variable;
import com.tonic.util.Html;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

/** Writes the values of the variables the debugger shows into the source, and what is inside them into the tooltips. */
final class RuntimeHintController
{
    private static final int MOST_PARTS = 10;

    private final RSyntaxTextArea textArea;
    private final SourceCodeLines lines;
    private final RuntimeHintOverlay overlay = new RuntimeHintOverlay();
    private final EventBus.EventHandler<DebugFrameShownEvent> shownHandler = event -> update();
    private Variable described;
    private String description;

    RuntimeHintController(RSyntaxTextArea textArea, SourceCodeLines lines)
    {
        this.textArea = textArea;
        this.lines = lines;
    }

    void paint(Graphics2D graphics)
    {
        overlay.paint(graphics, textArea);
    }

    int requiredWidth()
    {
        return overlay.requiredWidth(textArea);
    }

    String tooltipAt(Point point)
    {
        RuntimeHint hint = overlay.hintAt(point);
        if (hint == null)
        {
            return null;
        }
        if (hint.variable != described)
        {
            describe(hint.variable);
        }
        return description;
    }

    private void describe(Variable variable)
    {
        described = variable;
        description = "<html>" + line(variable) + "</html>";
        DebugSession paused = DebugService.getInstance().getPaused();
        if (paused != null && variable.hasParts())
        {
            paused.partsOf(variable).thenAccept(parts -> SwingUtilities.invokeLater(() -> describe(variable, parts)));
        }
    }

    private void describe(Variable variable, List<Variable> parts)
    {
        if (variable != described)
        {
            return;
        }
        StringBuilder text = new StringBuilder("<html>").append(line(variable));
        parts.stream().limit(MOST_PARTS).forEach(part -> text.append("<br>&nbsp;&nbsp;").append(line(part)));
        if (parts.size() > MOST_PARTS)
        {
            text.append("<br>&nbsp;&nbsp;... ").append(parts.size() - MOST_PARTS).append(" more");
        }
        description = text.append("</html>").toString();
    }

    private static String line(Variable variable)
    {
        return Html.escape(variable.getName() + " = " + variable.getValue());
    }

    void attach()
    {
        EventBus.getInstance().register(DebugFrameShownEvent.class, shownHandler);
        update();
    }

    void detach()
    {
        EventBus.getInstance().unregister(DebugFrameShownEvent.class, shownHandler);
    }

    void update()
    {
        described = null;
        overlay.setHints(placeHints());
        textArea.revalidate();
        textArea.repaint();
    }

    private List<RuntimeHint> placeHints()
    {
        List<RuntimeHint> hints = new ArrayList<>();
        DebugFrame frame = DebugService.getInstance().getShownFrame();
        MemberName method = frame == null || !frame.isOfCurrentCode() ? null : frame.getPlace().getMethod();
        StatementLines statements = method == null ? null : lines.statementsOf(method);
        if (statements == null)
        {
            return hints;
        }
        for (Variable variable : DebugService.getInstance().getShownVariables())
        {
            int line = variable.getAssignedAt() < 0 ? lines.declarationOf(method) : statements.lineAt(variable.getAssignedAt());
            if (line > 0)
            {
                hints.add(new RuntimeHint(line, variable));
            }
        }
        return hints;
    }
}
