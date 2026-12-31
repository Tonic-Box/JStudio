package com.tonic.ui.editor.callgraph;

import com.tonic.ui.graph.diagram.GraphLabel;
import com.tonic.ui.graph.diagram.GraphVertexRenderer;
import com.tonic.ui.graph.diagram.VertexStyle;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.yabr.analysis.common.MethodReference;
import lombok.RequiredArgsConstructor;

/** Shows the methods of a call graph: the class above the method's name. */
@RequiredArgsConstructor
final class CallGraphVertexRenderer implements GraphVertexRenderer<MethodReference>
{

    private static final int MAX_CLASS_LENGTH = 22;
    private static final int MAX_METHOD_LENGTH = 20;

    private final CallNeighbourhood neighbourhood;

    @Override
    public GraphLabel label(MethodReference method)
    {
        String owner = method.getOwner();
        String name = method.getName();
        return new GraphLabel.Builder()
                .centered()
                .words(GraphLabel.cut(owner.substring(owner.lastIndexOf('/') + 1), MAX_CLASS_LENGTH), JStudioTheme.getTextSecondary())
                .newLine()
                .title(name.startsWith("<") ? name : GraphLabel.cut(name, MAX_METHOD_LENGTH) + "()", JStudioTheme.getTextPrimary())
                .build();
    }

    @Override
    public VertexStyle style(MethodReference method)
    {
        if (method.equals(neighbourhood.getFocus()))
        {
            return VertexStyle.FOCUS;
        }
        return neighbourhood.isExternal(method) ? VertexStyle.EXTERNAL : VertexStyle.NODE;
    }
}
