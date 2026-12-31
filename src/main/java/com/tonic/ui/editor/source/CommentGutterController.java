package com.tonic.ui.editor.source;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.Comment;
import com.tonic.model.LineAnchor;
import com.tonic.model.MemberLines;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.ui.theme.Icons;
import com.tonic.util.Html;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.GutterIconInfo;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.Icon;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

final class CommentGutterController
{

    private final RSyntaxTextArea textArea;
    private final RTextScrollPane scrollPane;
    private final ClassEntryModel classEntry;
    private final Supplier<MemberLines> shownLines;
    private final Supplier<ProjectModel> project;
    private final Map<Comment, GutterIconInfo> icons = new HashMap<>();
    private final ProjectDatabaseService.DatabaseChangeListener dbListener =
            (db, dirty) -> SwingUtilities.invokeLater(this::updateIcons);

    CommentGutterController(RSyntaxTextArea textArea, RTextScrollPane scrollPane, ClassEntryModel classEntry, Supplier<MemberLines> shownLines, Supplier<ProjectModel> project)
    {
        this.textArea = textArea;
        this.scrollPane = scrollPane;
        this.classEntry = classEntry;
        this.shownLines = shownLines;
        this.project = project;
    }

    void attach()
    {
        ProjectDatabaseService.getInstance().addListener(dbListener);
    }

    void detach()
    {
        ProjectDatabaseService.getInstance().removeListener(dbListener);
    }

    void addCommentAtLine(int lineNumber)
    {
        JTextArea commentArea = new JTextArea(5, 40);
        commentArea.setLineWrap(true);
        commentArea.setWrapStyleWord(true);
        JScrollPane commentScroll = new JScrollPane(commentArea);

        int result = JOptionPane.showConfirmDialog(textArea, commentScroll, "Add Comment at Line " + lineNumber + " in " + classEntry.getSimpleName(), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION && !commentArea.getText().trim().isEmpty())
        {
            Comment comment = new Comment(classEntry.getClassName(), lineNumber, commentArea.getText().trim());
            comment.setType(Comment.Type.LINE);
            comment.setAnchor(anchorOf(lineNumber, shownLines.get()));
            ProjectDatabaseService.getInstance().addComment(comment);
        }
    }

    private LineAnchor anchorOf(int line, MemberLines lines)
    {
        return project.get() == null ? null : LineAnchor.of(project.get(), classEntry.getClassName(), lines, line);
    }

    /** Forgets where the comments were in the text that was shown until now, so that they are placed by what of the class they are on. */
    void sourceShown()
    {
        removeIcons();
    }

    /** Ties the comments to what of the class they are on now, after typed text became the source of the class. */
    void keepPlaces()
    {
        MemberLines lines = shownLines.get();
        icons.forEach((comment, icon) ->
        {
            comment.setLineNumber(lineOf(comment));
            comment.setAnchor(anchorOf(comment.getLineNumber(), lines));
        });
        if (!icons.isEmpty())
        {
            ProjectDatabaseService.getInstance().markDirty();
        }
    }

    /**
     * Finds a comment in the shown text.
     *
     * @param comment a comment on the class
     * @return the line, counted from 1, or 0 or less for a comment on the whole class
     */
    int lineOf(Comment comment)
    {
        GutterIconInfo icon = icons.get(comment);
        return icon == null ? comment.lineIn(shownLines.get()) : lineAt(icon.getMarkedOffset());
    }

    /** The offset a comment is kept at, so that it goes down with its line when a line is typed above it. */
    private int firstCharacterOf(int line) throws BadLocationException
    {
        int start = textArea.getLineStartOffset(line - 1);
        String text = textArea.getText(start, textArea.getLineEndOffset(line - 1) - start);
        return start + (text.isBlank() ? 0 : text.length() - text.stripLeading().length());
    }

    private int lineAt(int offset)
    {
        return textArea.getDocument().getDefaultRootElement().getElementIndex(offset) + 1;
    }

    private Map<Integer, List<Comment>> commentsByLine()
    {
        Map<Integer, List<Comment>> byLine = new HashMap<>();
        for (Comment comment : ProjectDatabaseService.getInstance().getCommentsForClass(classEntry.getClassName()))
        {
            int line = lineOf(comment);
            if (line > 0)
            {
                byLine.computeIfAbsent(line, key -> new ArrayList<>()).add(comment);
            }
        }
        return byLine;
    }

    int countCommentsAtLine(int lineNumber)
    {
        return commentsByLine().getOrDefault(lineNumber, List.of()).size();
    }

    void viewCommentsAtLine(int lineNumber)
    {
        String text = commentsByLine().getOrDefault(lineNumber, List.of()).stream().map(Comment::getText).collect(Collectors.joining("\n---\n"));
        if (!text.isEmpty())
        {
            JTextArea viewArea = new JTextArea(text);
            viewArea.setEditable(false);
            viewArea.setLineWrap(true);
            viewArea.setWrapStyleWord(true);
            viewArea.setRows(Math.min(10, text.split("\n").length + 2));
            viewArea.setColumns(50);
            JScrollPane viewScroll = new JScrollPane(viewArea);
            JOptionPane.showMessageDialog(textArea, viewScroll, "Comments at Line " + lineNumber, JOptionPane.INFORMATION_MESSAGE);
        }
    }

    void updateIcons()
    {
        Map<Integer, List<Comment>> commentsByLine = commentsByLine();
        removeIcons();

        Icon commentIcon = Icons.getIcon("comment");
        for (Map.Entry<Integer, List<Comment>> entry : commentsByLine.entrySet())
        {
            int lineNumber = entry.getKey();
            List<Comment> lineComments = entry.getValue();
            lineComments.forEach(comment -> keepPlace(comment, lineNumber));

            StringBuilder tooltip = new StringBuilder("<html>");
            for (int i = 0; i < lineComments.size(); i++)
            {
                if (i > 0)
                {
                    tooltip.append("<hr>");
                }
                String text = lineComments.get(i).getText();
                if (text.length() > 100)
                {
                    text = text.substring(0, 97) + "...";
                }
                tooltip.append(Html.escape(text).replace("\n", "<br>"));
            }
            tooltip.append("</html>");

            try
            {
                GutterIconInfo icon = scrollPane.getGutter().addOffsetTrackingIcon(firstCharacterOf(lineNumber), commentIcon, tooltip.toString());
                lineComments.forEach(comment -> icons.put(comment, icon));
            }
            catch (BadLocationException ignored)
            {
            }
        }
    }

    private void removeIcons()
    {
        Set.copyOf(icons.values()).forEach(scrollPane.getGutter()::removeTrackingIcon);
        icons.clear();
    }

    private void keepPlace(Comment comment, int line)
    {
        comment.setLineNumber(line);
        if (comment.getAnchor() == null)
        {
            comment.setAnchor(anchorOf(line, shownLines.get()));
        }
    }
}
