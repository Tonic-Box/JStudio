package com.tonic.ui.editor.callgraph;

import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.analysis.common.MethodReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CallNeighbourhoodTest
{

    private static MethodReference method(String name)
    {
        return new MethodReference("a/A", name, "()V");
    }

    @Test
    @DisplayName("depth is counted along the shortest way, whichever way is found first")
    void countsTheShortestWay()
    {
        CallGraph graph = mock(CallGraph.class);
        when(graph.getCallees(method("focus"))).thenReturn(new LinkedHashSet<>(List.of(method("detour"), method("near"))));
        when(graph.getCallees(method("detour"))).thenReturn(Set.of(method("near")));
        when(graph.getCallees(method("near"))).thenReturn(Set.of(method("far")));
        when(graph.getCallees(method("far"))).thenReturn(Set.of(method("tooFar")));

        CallNeighbourhood found = CallNeighbourhood.of(graph, method("focus"), 2, method -> true);

        assertEquals(Set.of(method("focus"), method("detour"), method("near"), method("far")), found.getMethods());
        assertEquals(4, found.getCalls().size());
    }
}
