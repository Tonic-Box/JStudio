package com.tonic.ui.dialog;

import com.tonic.model.ProjectModel;
import com.tonic.service.MissingClassesException;
import com.tonic.ui.file.LibraryActions;
import com.tonic.yabr.parser.MissingClassPolicy;

import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Component;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Asks what to do about a rename that classes missing from the project stand against. */
final class MissingClassesPrompt
{

    private static final int SHOWN_ROWS = 10;

    private MissingClassesPrompt()
    {
    }

    /**
     * Shows the missing classes and offers to add the libraries that have them or to rename without them.
     *
     * @param parent the component to ask in
     * @param project the open project
     * @param missing the failure of the rename
     * @param again renames again, and is not called when the user gives up
     */
    static void ask(Component parent, ProjectModel project, MissingClassesException missing, Consumer<MissingClassPolicy> again)
    {
        JTextArea names = new JTextArea(missing.getClassNames().stream().map(name -> name.replace('/', '.')).collect(Collectors.joining("\n")));
        names.setEditable(false);
        names.setRows(Math.min(SHOWN_ROWS, missing.getClassNames().size()));
        names.setCaretPosition(0);

        Object[] message = {"The rename may concern these classes, which are in neither the project nor its libraries:", new JScrollPane(names), "Renaming anyway is safe unless one of them declares the same method or field under the old name."};
        String[] options = {"Add Libraries...", "Rename Anyway", "Cancel"};
        int choice = JOptionPane.showOptionDialog(parent, message, "Missing Classes", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0)
        {
            LibraryActions.add(parent, project, () -> again.accept(MissingClassPolicy.FAIL));
        }
        else if (choice == 1)
        {
            again.accept(MissingClassPolicy.ASSUME_OBJECT_SUBCLASS);
        }
    }
}
