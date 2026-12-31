package com.tonic.ui.editor.ir;

import com.tonic.model.ClassEntryModel;
import com.tonic.ui.editor.view.AbstractTextView;
import com.tonic.ui.editor.view.ClassListing;
import com.tonic.yabr.analysis.ssa.SSA;

import java.awt.BorderLayout;

/** The editor view that shows every method of a class lifted to SSA IR. */
public class IRView extends AbstractTextView
{

    private static final String SYNTAX_STYLE = "text/ir";

    static
    {
        registerSyntax(SYNTAX_STYLE, IRTokenMaker.class);
    }

    private final ClassEntryModel classEntry;

    /**
     * Creates the view; the IR is generated on refresh.
     *
     * @param classEntry the class to show
     */
    public IRView(ClassEntryModel classEntry)
    {
        super(SYNTAX_STYLE);
        IRTokenMaker.color(textArea.getSyntaxScheme());
        this.classEntry = classEntry;
        add(loadingOverlay.over(scrollPane), BorderLayout.CENTER);
    }

    @Override
    protected void startLoading()
    {
        loadText("Lifting to SSA IR...", load ->
        {
            SSA ssa = new SSA(classEntry.getClassFile().getConstPool());
            return ClassListing.of(classEntry, "//", load, method -> new IRFormatter(method, ssa).format());
        });
    }
}
