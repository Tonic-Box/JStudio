package com.tonic.ui.editor.callgraph;

import com.tonic.yabr.analysis.common.MethodReference;

import java.util.HashMap;
import java.util.Map;

/** Writes the methods around one method as Graphviz DOT, with methods outside the call graph drawn dashed and calls colored by how the method is called. */
public class CallGraphDOTExporter
{

    /**
     * Writes the methods and the calls among them.
     *
     * @param neighbourhood the methods
     * @return the DOT text
     */
    public String export(CallNeighbourhood neighbourhood)
    {
        StringBuilder text = new StringBuilder();
        text.append("digraph CallGraph {\n");
        text.append("  rankdir=TB;\n");
        text.append("  node [shape=box, style=rounded, fontname=\"Consolas\", fontsize=10];\n");
        text.append("  edge [fontname=\"Consolas\", fontsize=9];\n");
        text.append("\n");

        Map<MethodReference, String> ids = new HashMap<>();
        for (MethodReference method : neighbourhood.getMethods())
        {
            String id = "n" + ids.size();
            ids.put(method, id);
            text.append("  ").append(id).append(" [label=\"").append(label(method)).append("\"").append(style(neighbourhood, method)).append("];\n");
        }
        text.append("\n");
        for (CallNeighbourhood.Call call : neighbourhood.getCalls())
        {
            text.append("  ").append(ids.get(call.getCaller())).append(" -> ").append(ids.get(call.getCallee())).append(" [color=\"").append(call.getColor()).append("\"];\n");
        }
        return text.append("}\n").toString();
    }

    private static String style(CallNeighbourhood neighbourhood, MethodReference method)
    {
        if (method.equals(neighbourhood.getFocus()))
        {
            return ", style=\"rounded,bold\", penwidth=2, color=\"#3498db\"";
        }
        return neighbourhood.isExternal(method) ? ", style=\"rounded,dashed\", color=\"#95a5a6\"" : "";
    }

    private static String label(MethodReference method)
    {
        String owner = method.getOwner();
        String name = method.getName();
        return escape(owner.substring(owner.lastIndexOf('/') + 1)) + "\\n" + escape(name.startsWith("<") ? name : name + "()");
    }

    private static String escape(String text)
    {
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\<").replace(">", "\\>");
    }
}
