package com.tonic.ui.editor.graph;

import com.tonic.ui.editor.view.AbstractTextView;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

import java.awt.BorderLayout;

/** Shows the DOT text of a graph. */
final class DotSourceView extends AbstractTextView
{

    private static final int SHOWN_LENGTH = 2_000_000;

    DotSourceView()
    {
        super(SyntaxConstants.SYNTAX_STYLE_NONE);
        add(scrollPane, BorderLayout.CENTER);
        loaded = true;
    }

    RSyntaxDocument documentOf(String dot)
    {
        if (dot.length() <= SHOWN_LENGTH)
        {
            return createDocument(dot);
        }
        int end = dot.lastIndexOf('\n', SHOWN_LENGTH) + 1;
        return createDocument(String.format("// These are the first %,d of %,d characters. Export DOT writes them all.%n", end, dot.length()) + dot.substring(0, end));
    }

    void show(RSyntaxDocument document)
    {
        showDocument(document);
    }
}
