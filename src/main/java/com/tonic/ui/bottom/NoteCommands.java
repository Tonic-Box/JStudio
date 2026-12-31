package com.tonic.ui.bottom;

import com.tonic.model.Bookmark;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.Comment;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.ui.MainFrame;

import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/** Lets the user add bookmarks and comments to the class in front. */
public final class NoteCommands
{
    private final MainFrame window;

    /**
     * Creates the commands of a window.
     *
     * @param window the window whose front class gets the notes
     */
    public NoteCommands(MainFrame window)
    {
        this.window = window;
    }

    /** Asks for a name and bookmarks the class under it. */
    public void addBookmark()
    {
        ClassEntryModel marked = window.getEditorPanel().getCurrentClass();
        String name = JOptionPane.showInputDialog(window, "Bookmark name:", "Add Bookmark", JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.isBlank())
        {
            ProjectDatabaseService.getInstance().addBookmark(new Bookmark(marked.getClassName(), name.trim()));
            ConsoleLogService.getInstance().info("Added bookmark: " + name.trim() + " -> " + marked.getSimpleName());
        }
    }

    /** Asks for a text and adds it to the class as a comment. */
    public void addComment()
    {
        ClassEntryModel commented = window.getEditorPanel().getCurrentClass();
        JTextArea text = new JTextArea(5, 30);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        int answer = JOptionPane.showConfirmDialog(window, new JScrollPane(text), "Add Comment for " + commented.getSimpleName(), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer == JOptionPane.OK_OPTION && !text.getText().isBlank())
        {
            Comment comment = new Comment(commented.getClassName(), -1, text.getText().trim());
            comment.setType(Comment.Type.CLASS);
            ProjectDatabaseService.getInstance().addComment(comment);
            ConsoleLogService.getInstance().info("Added comment to " + commented.getSimpleName());
        }
    }
}
