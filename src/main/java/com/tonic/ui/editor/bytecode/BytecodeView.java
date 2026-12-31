package com.tonic.ui.editor.bytecode;

import com.tonic.model.ClassEntryModel;
import com.tonic.ui.editor.view.ClassListing;
import org.fife.ui.rtextarea.SearchContext;
import org.fife.ui.rtextarea.SearchEngine;

/** The editor view that shows every method of a class disassembled. */
public class BytecodeView extends AbstractBytecodeView
{

    private final ClassEntryModel classEntry;

    /**
     * Creates the view; the disassembly loads when it is shown.
     *
     * @param classEntry the class to show
     */
    public BytecodeView(ClassEntryModel classEntry)
    {
        this.classEntry = classEntry;
    }

    @Override
    protected String getOwner()
    {
        return classEntry.getClassName();
    }

    @Override
    protected void startLoading()
    {
        loadListing("Reading the bytecode...", load -> ClassListing.of(classEntry, "//", load, AbstractBytecodeView::disassemble));
    }

    /**
     * Highlights the first line that uses a field and moves the caret there, once the text has loaded.
     *
     * @param fieldName the field's name
     */
    public void scrollToField(String fieldName)
    {
        whenLoaded(() ->
        {
            SearchContext context = new SearchContext(fieldName, true);
            context.setWholeWord(true);
            textArea.setCaretPosition(0);
            if (SearchEngine.find(textArea, context).wasFound())
            {
                selectLine(textArea.getCaretLineNumber());
            }
        });
    }
}
