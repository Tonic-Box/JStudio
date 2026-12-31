package com.tonic.ui.editor.source;

import com.tonic.ui.core.SwingWorkers;
import com.tonic.util.Failures;
import lombok.Getter;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.parser.AbstractParser;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParseResult;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParserNotice;
import org.fife.ui.rsyntaxtextarea.parser.ParseResult;
import org.fife.ui.rsyntaxtextarea.parser.ParserNotice;

import java.util.Collections;
import java.util.List;

/** An editor parser that flags syntax errors in the edited source as the user types, checking it in the background. */
public class SourceCompilerParser extends AbstractParser
{

    private final SourceCompiler compiler = new SourceCompiler();
    private final RSyntaxTextArea textArea;
    private String checkedSource;
    private String sourceBeingChecked;
    @Getter
    private List<CompilationError> lastErrors = Collections.emptyList();
    @Getter
    private boolean enabled;

    /**
     * Creates the parser, disabled until enabled.
     *
     * @param textArea the editor whose source is checked
     */
    public SourceCompilerParser(RSyntaxTextArea textArea)
    {
        this.textArea = textArea;
    }

    /**
     * Turns as-you-type error checking on or off.
     *
     * @param enabled whether to check
     */
    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    /**
     * Tells whether the last parse found an error.
     *
     * @return true when the last parse reported at least one error
     */
    public boolean hasErrors()
    {
        return lastErrors.stream().anyMatch(CompilationError::isError);
    }

    /**
     * Counts the errors from the last parse.
     *
     * @return the number of errors
     */
    public int getErrorCount()
    {
        return (int) lastErrors.stream().filter(CompilationError::isError).count();
    }

    /**
     * Counts the warnings from the last parse.
     *
     * @return the number of warnings
     */
    public int getWarningCount()
    {
        return (int) lastErrors.stream().filter(CompilationError::isWarning).count();
    }

    @Override
    public ParseResult parse(RSyntaxDocument doc, String style)
    {
        DefaultParseResult result = new DefaultParseResult(this);
        if (!enabled)
        {
            lastErrors = Collections.emptyList();
            checkedSource = null;
            return result;
        }

        String source = textArea.getText();
        if (source.equals(checkedSource))
        {
            lastErrors.forEach(error -> result.addNotice(noticeOf(error)));
        }
        else if (!source.equals(sourceBeingChecked))
        {
            sourceBeingChecked = source;
            SwingWorkers.run(() -> compiler.parseOnly(source), errors -> checked(source, errors), failure -> checked(source, List.of(CompilationError.error(1, 1, 0, 1, "Parse error: " + Failures.describe(failure)))));
        }
        return result;
    }

    private void checked(String source, List<CompilationError> errors)
    {
        if (source.equals(sourceBeingChecked))
        {
            sourceBeingChecked = null;
            checkedSource = source;
            lastErrors = errors;
            textArea.forceReparsing(this);
        }
    }

    private DefaultParserNotice noticeOf(CompilationError error)
    {
        DefaultParserNotice notice = new DefaultParserNotice(this, error.getMessage(), Math.max(0, error.getLine() - 1), error.getOffset(), error.getLength());
        notice.setLevel(error.isError() ? ParserNotice.Level.ERROR : ParserNotice.Level.WARNING);
        return notice;
    }
}
