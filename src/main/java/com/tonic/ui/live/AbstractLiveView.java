package com.tonic.ui.live;

import com.tonic.service.live.LiveAttachService;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.editor.view.AbstractEditorView;

import java.awt.LayoutManager;

/** The base for tabs that show a class in the attached JVM. They start afresh for each JVM. */
public abstract class AbstractLiveView extends AbstractEditorView
{

    /** The JVM the view shows, or null while none is attached. */
    protected LiveProject live;

    protected AbstractLiveView(LayoutManager layout)
    {
        super(layout);
    }

    @Override
    public final void refresh()
    {
        LiveProject attached = LiveAttachService.getInstance().getLive();
        if (attached != live)
        {
            live = attached;
            loaded = false;
        }
        super.refresh();
    }

    @Override
    protected final void startLoading()
    {
        loaded = true;
        if (live != null)
        {
            readTarget();
        }
    }

    /** Starts to read what the view shows from the attached JVM. */
    protected abstract void readTarget();
}
