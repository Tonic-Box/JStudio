package com.tonic.ui.debug;

import com.tonic.model.CodePlace;
import com.tonic.service.debug.DebugFrame;
import com.tonic.ui.editor.bytecode.AbstractBytecodeView;
import com.tonic.yabr.parser.MethodEntry;

/** Shows the bytecode of the method the debugger stands in, which may be one the project has no class of. */
final class MethodCodeView extends AbstractBytecodeView
{
    private MethodEntry method;
    private CodePlace place;
    private transient DebugFrame frame;

    void show(MethodEntry running, DebugFrame activation)
    {
        CodePlace at = activation.getPlace();
        if (running != method || !at.getMethod().equals(place.getMethod()))
        {
            loadingOverlay.cancel();
            loaded = false;
        }
        frame = activation;
        method = running;
        place = at;
        showPlace(at);
    }

    @Override
    protected boolean isOfCurrentCode()
    {
        return frame == null || frame.isOfCurrentCode();
    }

    @Override
    protected String getOwner()
    {
        return place == null ? "" : place.getMethod().getOwner();
    }

    @Override
    protected void startLoading()
    {
        if (place != null)
        {
            MethodEntry shown = method;
            String heading = "// " + place.getMethod().getName() + place.getMethod().getDescriptor() + "\n";
            loadListing("Reading the bytecode...", load -> heading + (shown == null ? "  // The code of this method is not known here\n" : disassemble(shown)));
        }
    }
}
