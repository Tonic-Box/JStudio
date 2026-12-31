package com.tonic.ui.editor.callgraph;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.ui.editor.graph.AbstractGraphView;
import com.tonic.ui.graph.diagram.EdgeStyle;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.yabr.analysis.common.MethodReference;

import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.Dimension;

/** The call graph view: the callers and callees of one chosen method, to a chosen depth. */
public class CallGraphView extends AbstractGraphView
{

    private static final int MAX_DEPTH = 25;

    private final ProjectModel project;
    private final JSpinner depthSpinner = new JSpinner(new SpinnerNumberModel(3, 1, MAX_DEPTH, 1));

    /**
     * Creates the view.
     *
     * @param classEntry the class whose methods can be chosen
     * @param project the project the calls are looked for in
     */
    public CallGraphView(ClassEntryModel classEntry, ProjectModel project)
    {
        super(classEntry, false);
        this.project = project;
        depthSpinner.setFont(JStudioTheme.getCodeFont(11));
        depthSpinner.setMaximumSize(new Dimension(60, 25));
        depthSpinner.addChangeListener(e -> reload());
        addOptions(new JLabel(" Depth: "), depthSpinner);
    }

    @Override
    protected Drawing prepare(MethodEntryModel method)
    {
        MethodReference focus = new MethodReference(classEntry.getClassName(), method.getName(), method.getMethodEntry().getDesc());
        int depth = (Integer) depthSpinner.getValue();
        return diagram ->
        {
            CallNeighbourhood neighbourhood = CallNeighbourhood.of(project.callGraph(), focus, depth, found -> project.isUserClass(found.getOwner()));
            diagram.stopIfCancelled();
            diagram.addVertices(neighbourhood.getMethods(), new CallGraphVertexRenderer(neighbourhood));
            for (CallNeighbourhood.Call call : neighbourhood.getCalls())
            {
                diagram.addEdge(call.getCaller(), call.getCallee(), "", EdgeStyle.of(call.getColor()));
            }
            return new CallGraphDOTExporter().export(neighbourhood);
        };
    }
}
