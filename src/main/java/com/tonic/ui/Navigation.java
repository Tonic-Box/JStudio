package com.tonic.ui;

import com.tonic.util.VisibleText;
import com.tonic.ui.editor.EditorTab;
import com.tonic.model.MemberName;
import com.tonic.model.Symbol;
import com.tonic.model.Bookmark;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.Comment;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.ui.editor.EditorPanel;
import com.tonic.yabr.analysis.query.planner.QueryTarget;

import java.util.Set;

/** Leads the user to places in the project, and back to where they were. */
public final class Navigation
{
    private final EditorPanel editor;
    private final StatusBar statusBar;
    private final NavigationHistory history = new NavigationHistory();

    Navigation(EditorPanel editor, StatusBar statusBar)
    {
        this.editor = editor;
        this.statusBar = statusBar;
    }

    /**
     * Opens a class, or brings its tab forward as it is.
     *
     * @param classEntry the class
     */
    public void open(ClassEntryModel classEntry)
    {
        editor.openClass(classEntry);
        history.push(classEntry);
        statusBar.setPosition(classEntry.getClassName());
    }

    /** Goes to the class that was opened before. */
    public void back()
    {
        show(history.back());
    }

    /** Goes to the class that was left with back. */
    public void forward()
    {
        show(history.forward());
    }

    private void show(ClassEntryModel classEntry)
    {
        if (classEntry != null)
        {
            editor.openClass(classEntry);
        }
    }

    /**
     * Opens the class a comment is on, at its line.
     *
     * @param comment the comment
     */
    public void open(Comment comment)
    {
        ClassEntryModel commented = find(comment.getClassName());
        if (commented == null)
        {
            statusBar.setMessage(comment.getClassName() + " is not in the project any more");
            return;
        }
        open(commented);
        editor.showComment(comment);
    }

    /**
     * Opens the class a bookmark is on.
     *
     * @param bookmark the bookmark
     */
    public void open(Bookmark bookmark)
    {
        ClassEntryModel marked = find(bookmark.getClassName());
        if (marked == null)
        {
            statusBar.setMessage(bookmark.getClassName() + " is not in the project any more");
            return;
        }
        open(marked);
    }

    /**
     * Goes to where a class, method or field is declared: in the source in front when that has it, else in the editor of its class.
     *
     * @param symbol the class, method or field
     */
    public void open(Symbol symbol)
    {
        EditorTab front = editor.getCurrentTab();
        if (front != null && front.showDeclaration(symbol))
        {
            return;
        }
        ClassEntryModel owner = find(symbol.getClassName());
        if (owner == null)
        {
            statusBar.setMessage(VisibleText.of(symbol.getClassName().replace('/', '.')) + " is not in the project");
            return;
        }

        open(owner);
        MemberName member = symbol.getMember();
        if (member == null)
        {
            return;
        }
        if (member.isMethod())
        {
            editor.navigateToMethod(owner, member.getName(), member.getDescriptor());
        }
        else
        {
            owner.getFields().stream().filter(field -> field.getName().equals(member.getName()) && field.getDescriptor().equals(member.getDescriptor())).findFirst().ifPresent(editor::scrollToField);
        }
    }

    /**
     * Opens what a query found.
     *
     * @param target the class, method or instruction
     * @return whether it is in the project
     */
    public boolean open(QueryTarget target)
    {
        if (target instanceof QueryTarget.ClassTarget)
        {
            ClassEntryModel found = find(((QueryTarget.ClassTarget) target).className());
            if (found != null)
            {
                open(found);
            }
            return found != null;
        }
        if (target instanceof QueryTarget.MethodTarget)
        {
            QueryTarget.MethodTarget method = (QueryTarget.MethodTarget) target;
            ClassEntryModel owner = find(method.className());
            return owner != null && editor.navigateToMethod(owner, method.methodName(), method.descriptor());
        }
        if (target instanceof QueryTarget.PCTarget)
        {
            QueryTarget.PCTarget instruction = (QueryTarget.PCTarget) target;
            ClassEntryModel owner = find(instruction.className());
            return owner != null && editor.navigateToPC(owner, instruction.methodName(), instruction.descriptor(), instruction.pc());
        }
        return false;
    }

    private static ClassEntryModel find(String className)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null)
        {
            return null;
        }
        ClassEntryModel found = project.getClass(className.replace('.', '/'));
        return found != null ? found : project.findClassByName(className);
    }

    void forget(Set<String> classNames)
    {
        history.remove(classNames);
    }

    void clear()
    {
        history.clear();
    }
}
