package com.tonic.ui.editor.hex;

import com.tonic.ui.core.component.HexDump;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.core.component.Load;
import com.tonic.ui.editor.view.AbstractEditorView;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import javax.swing.BorderFactory;

/** The hex view of a class file or a resource. */
public class HexView extends AbstractEditorView
{

    private final Load.Work<byte[]> bytes;
    private final HexDump dump = new HexDump();
    private final LatestLoad search = new LatestLoad();
    private String lastSearch;

    /**
     * Creates the view; the bytes are read when it is shown.
     *
     * @param bytes reads the bytes to show, off the event thread
     */
    public HexView(Load.Work<byte[]> bytes)
    {
        this.bytes = bytes;
        JScrollPane scrollPane = new JScrollPane(dump);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setColumnHeaderView(dump.createHeader());
        add(loadingOverlay.over(scrollPane), BorderLayout.CENTER);
    }

    @Override
    protected void startLoading()
    {
        load("Reading the bytes...", bytes, dump::setBytes);
    }

    @Override
    public void copySelection()
    {
        dump.copy();
    }

    @Override
    public String getSelectedText()
    {
        return dump.getSelectedText();
    }

    @Override
    public void goToLine(int line)
    {
        whenLoaded(() ->
        {
            int offset = (line - 1) * 16;
            if (offset >= 0 && offset < dump.getBytes().length)
            {
                dump.select(offset, Math.min(16, dump.getBytes().length - offset));
                dump.requestFocusInWindow();
            }
        });
    }

    @Override
    public void showFindDialog()
    {
        String input = (String) JOptionPane.showInputDialog(this, "Find text, or bytes such as CA FE:", "Find", JOptionPane.PLAIN_MESSAGE, null, null, lastSearch);
        if (input == null || input.isEmpty())
        {
            return;
        }
        lastSearch = input;
        find(input, () -> JOptionPane.showMessageDialog(this, "Not found: " + input, "Find", JOptionPane.INFORMATION_MESSAGE));
    }

    @Override
    public void scrollToText(String text)
    {
        if (text != null && !text.isEmpty())
        {
            whenLoaded(() -> find(text, () ->
            {
            }));
        }
    }

    private void find(String text, Runnable missing)
    {
        byte[] shown = dump.getBytes();
        HexSearch wanted = new HexSearch(text);
        int from = dump.getSelectionStart() + 1;
        search.run(load -> wanted.findIn(shown, from), found ->
        {
            if (found.isEmpty())
            {
                missing.run();
            }
            else
            {
                dump.select(found.getStart(), found.getLength());
            }
        });
    }

    @Override
    public void setFontSize(int size)
    {
        dump.setFont(JStudioTheme.getCodeFont(size));
        revalidate();
    }
}
