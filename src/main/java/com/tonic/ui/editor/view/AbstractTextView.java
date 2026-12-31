package com.tonic.ui.editor.view;

import com.tonic.ui.core.component.Load;
import com.tonic.ui.editor.SearchPanel;
import com.tonic.ui.theme.JStudioTheme;
import org.fife.ui.rsyntaxtextarea.AbstractTokenMakerFactory;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.TokenMaker;
import org.fife.ui.rsyntaxtextarea.TokenMakerFactory;
import org.fife.ui.rtextarea.RTextScrollPane;
import org.fife.ui.rtextarea.SearchContext;
import org.fife.ui.rtextarea.SearchEngine;

import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import java.awt.BorderLayout;
import java.awt.Point;
import javax.swing.BorderFactory;

/** The base for editor views that show a read-only text: owns the code area, its line-numbered scroll pane and its find bar, and gets the text off the event thread. */
public abstract class AbstractTextView extends AbstractEditorView
{

    protected final RSyntaxTextArea textArea = new CodeArea();
    protected final RTextScrollPane scrollPane = new RTextScrollPane(textArea);
    private final SearchPanel searchPanel = new SearchPanel(textArea, scrollPane);
    private final String syntaxStyle;

    /**
     * Creates the view without its content, which the subclass adds.
     *
     * @param syntaxStyle the syntax highlighting of the text
     */
    protected AbstractTextView(String syntaxStyle)
    {
        this.syntaxStyle = syntaxStyle;
        textArea.setSyntaxEditingStyle(syntaxStyle);
        textArea.setEditable(false);
        textArea.setAntiAliasingEnabled(true);
        textArea.setFont(JStudioTheme.getCodeFont(12));
        textArea.setCodeFoldingEnabled(false);
        textArea.setBracketMatchingEnabled(false);
        CodeColors.apply(textArea);

        scrollPane.setLineNumbersEnabled(true);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        CodeColors.apply(scrollPane);

        add(searchPanel, BorderLayout.SOUTH);
    }

    /**
     * Registers a syntax highlighting.
     *
     * @param syntaxStyle the name text areas select it by
     * @param tokenMaker the class that splits a line into tokens
     */
    protected static void registerSyntax(String syntaxStyle, Class<? extends TokenMaker> tokenMaker)
    {
        ((AbstractTokenMakerFactory) TokenMakerFactory.getDefaultInstance()).putMapping(syntaxStyle, tokenMaker.getName());
    }

    /**
     * Gets the text and shows it.
     *
     * @param message what is shown meanwhile
     * @param work gets the text, off the event thread
     */
    protected final void loadText(String message, Load.Work<String> work)
    {
        load(message, load -> createDocument(work.run(load)), this::showDocument);
    }

    /**
     * Puts a text into a document for the view, off the event thread. Lines that would make the view slow are cut.
     *
     * @param text the text
     * @return the document
     */
    protected final RSyntaxDocument createDocument(String text)
    {
        return TextDocuments.create(TextDocuments.cutLongLines(text), syntaxStyle);
    }

    /**
     * Shows a document. The caret keeps its line, and the view its position, when it takes the place of an earlier one.
     *
     * @param document the document
     */
    protected final void showDocument(RSyntaxDocument document)
    {
        int line = textArea.getCaretLineNumber();
        Point position = scrollPane.getViewport().getViewPosition();
        textArea.removeAllLineHighlights();
        textArea.setDocument(document);
        moveCaretTo(line);
        SwingUtilities.invokeLater(() -> scrollPane.getViewport().setViewPosition(position));
    }

    /**
     * Moves the caret to the start of a line.
     *
     * @param line the 0-based line; one past the end counts as the last
     */
    protected final void moveCaretTo(int line)
    {
        try
        {
            textArea.setCaretPosition(textArea.getLineStartOffset(Math.max(0, Math.min(line, textArea.getLineCount() - 1))));
        }
        catch (BadLocationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void copySelection()
    {
        copyToClipboard(textArea.getSelectedText());
    }

    @Override
    public String getSelectedText()
    {
        return textArea.getSelectedText();
    }

    @Override
    public void goToLine(int line)
    {
        whenLoaded(() ->
        {
            moveCaretTo(line - 1);
            textArea.requestFocus();
        });
    }

    @Override
    public void showFindDialog()
    {
        searchPanel.showPanel();
    }

    @Override
    public void scrollToText(String text)
    {
        if (text != null && !text.isEmpty())
        {
            whenLoaded(() -> SearchEngine.find(textArea, new SearchContext(text)));
        }
    }

    @Override
    public void setFontSize(int size)
    {
        textArea.setFont(JStudioTheme.getCodeFont(size));
    }

    @Override
    public void setWordWrap(boolean enabled)
    {
        textArea.setLineWrap(enabled);
    }
}
