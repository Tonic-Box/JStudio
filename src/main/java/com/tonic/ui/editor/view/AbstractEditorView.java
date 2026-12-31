package com.tonic.ui.editor.view;

import com.tonic.ui.core.component.Load;
import com.tonic.ui.core.component.LoadingOverlay;
import com.tonic.ui.core.component.Showing;
import com.tonic.ui.core.component.ThemedJPanel;

import java.awt.BorderLayout;
import java.awt.LayoutManager;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.function.Consumer;

/** The base for editor tab content views: the theme lifecycle, loading what the view shows off the event thread, and no-op defaults for the whole view contract so each view implements only what it supports. */
public abstract class AbstractEditorView extends ThemedJPanel implements EditorView
{

    protected boolean loaded = false;
    protected final LoadingOverlay loadingOverlay = new LoadingOverlay();
    private Runnable navigation;

    protected AbstractEditorView()
    {
        this(new BorderLayout());
    }

    protected AbstractEditorView(LayoutManager layout)
    {
        super(BackgroundStyle.TERTIARY, layout);
        Showing.onShown(this, this::refresh);
    }

    /** Starts to get what the view shows, usually by calling load; called when the view is shown and has nothing yet. */
    protected void startLoading()
    {
    }

    /**
     * Gets what the view shows, while the overlay covers the view.
     *
     * @param <T> the type of what is loaded
     * @param message what the overlay says
     * @param work gets it, off the event thread
     * @param show puts it in the view, on the event thread
     */
    protected final <T> void load(String message, Load.Work<T> work, Consumer<T> show)
    {
        loadingOverlay.load(message, work, result ->
        {
            show.accept(result);
            loaded = true;
            Runnable next = navigation;
            navigation = null;
            if (next != null)
            {
                next.run();
            }
        });
    }

    /**
     * Goes somewhere in what the view shows, as soon as there is something. Of several places asked for meanwhile the last one counts.
     *
     * @param target goes there
     */
    protected final void whenLoaded(Runnable target)
    {
        if (loaded)
        {
            target.run();
            return;
        }
        navigation = target;
        refresh();
    }

    protected final void copyToClipboard(String text)
    {
        if (text != null && !text.isEmpty())
        {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        }
    }

    @Override
    public void refresh()
    {
        if (!loaded && !loadingOverlay.isBusy())
        {
            startLoading();
        }
    }

    @Override
    public void reload()
    {
        loaded = false;
        loadingOverlay.cancel();
        if (isShowing())
        {
            refresh();
        }
    }

    @Override
    public void copySelection()
    {
    }

    @Override
    public String getSelectedText()
    {
        return null;
    }

    @Override
    public void goToLine(int line)
    {
    }

    @Override
    public void showFindDialog()
    {
    }

    @Override
    public void scrollToText(String text)
    {
    }

    @Override
    public void highlightLine(int line)
    {
        goToLine(line);
    }

    @Override
    public void setFontSize(int size)
    {
    }

    @Override
    public void setWordWrap(boolean enabled)
    {
    }
}
