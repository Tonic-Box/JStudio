package com.tonic.ui.editor.source;

import javax.swing.text.BadLocationException;
import java.util.function.Consumer;
import com.tonic.util.Failures;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.service.ConsoleLogService;
import com.tonic.model.MemberName;
import com.tonic.model.Symbol;
import com.tonic.event.EventBus;
import com.tonic.event.events.FindUsagesEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.LineSpan;
import com.tonic.model.MemberLines;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.ui.editor.SourceActions;
import lombok.AllArgsConstructor;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Map;
import java.util.function.Supplier;

final class SourceNavigator
{

    /** A class, or one of its methods or fields, that is declared on a line. */
    @AllArgsConstructor
    static final class Declaration
    {
        final ClassEntryModel owner;
        final MethodEntryModel method;
        final FieldEntryModel field;

        String describe()
        {
            if (method != null)
            {
                return "Method '" + method.getName() + "'";
            }
            return field != null ? "Field '" + field.getName() + "'" : "Class '" + owner.getSimpleName() + "'";
        }

        Symbol toSymbol()
        {
            if (method != null)
            {
                return Symbol.of(new MemberName(owner.getClassName(), method.getName(), method.getDescriptor()));
            }
            return field != null ? Symbol.of(new MemberName(owner.getClassName(), field.getName(), field.getDescriptor())) : Symbol.of(owner.getClassName());
        }
    }

    private final Component host;
    private final SourceActions actions;
    private final RSyntaxTextArea textArea;
    private final ClassEntryModel classEntry;
    private final SourceLineHighlighter highlighter;
    private final Supplier<MemberLines> lines;
    private final Supplier<ProjectModel> projectModel;

    SourceNavigator(Component host, SourceActions actions, RSyntaxTextArea textArea, ClassEntryModel classEntry, SourceLineHighlighter highlighter, Supplier<MemberLines> lines, Supplier<ProjectModel> projectModel)
    {
        this.host = host;
        this.actions = actions;
        this.textArea = textArea;
        this.classEntry = classEntry;
        this.highlighter = highlighter;
        this.lines = lines;
        this.projectModel = projectModel;
        installMouseHandling();
    }

    private void installMouseHandling()
    {
        textArea.addKeyListener(new KeyAdapter()
        {
            @Override
            public void keyPressed(KeyEvent e)
            {
                if (e.getKeyCode() == KeyEvent.VK_CONTROL)
                {
                    textArea.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                }
            }

            @Override
            public void keyReleased(KeyEvent e)
            {
                if (e.getKeyCode() == KeyEvent.VK_CONTROL)
                {
                    textArea.setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
                }
            }
        });

        textArea.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if ((e.getModifiersEx() & InputEvent.CTRL_DOWN_MASK) != 0)
                {
                    goToDefinition(textArea.viewToModel2D(e.getPoint()));
                }
            }
        });
    }

    void goToDefinition(int offset)
    {
        findName(offset, symbol ->
        {
            if (symbol != null)
            {
                actions.open(symbol);
            }
        });
    }

    /**
     * Finds what is at a place in the text.
     *
     * @param offset the place
     * @param found receives the class, method or field that the name there stands for, or else the one the place is in, on the event thread
     */
    void find(int offset, Consumer<Symbol> found)
    {
        findName(offset, symbol -> found.accept(symbol != null ? symbol : around(offset)));
    }

    private void findName(int offset, Consumer<Symbol> found)
    {
        ProjectModel project = projectModel.get();
        String text = textArea.getText();
        SourceName name = project == null ? null : SourceName.at(text, offset);
        if (name == null)
        {
            found.accept(null);
            return;
        }
        MemberLines shown = lines.get();
        SwingWorkers.run(() -> new SourceReferences(project, classEntry, shown, text).find(name), found, failure -> ConsoleLogService.getInstance().error(name.getText() + " could not be looked up: " + Failures.describe(failure)));
    }

    private Symbol around(int offset)
    {
        Declaration declaration = null;
        try
        {
            declaration = declarationAt(textArea.getLineOfOffset(offset) + 1);
        }
        catch (BadLocationException ignored)
        {
        }
        return declaration == null ? Symbol.of(classEntry.getClassName()) : declaration.toSymbol();
    }

    boolean scrollTo(Symbol symbol)
    {
        MemberLines members = lines.get().of(classEntry.getClassName(), symbol.getClassName());
        MemberName member = symbol.getMember();
        if (members == null)
        {
            return false;
        }
        LineSpan span = member == null ? members.getDeclaration() : (member.isMethod() ? members.getMethods() : members.getFields()).get(member.getName() + member.getDescriptor());
        scrollTo(span);
        return span != null;
    }

    void scrollToMethodDefinition(String methodName, String methodDesc)
    {
        Map<String, LineSpan> methods = lines.get().getMethods();
        LineSpan exact = methods.get(methodName + methodDesc);
        scrollTo(exact != null ? exact : firstNamed(methods, methodName + "("));
    }

    private static LineSpan firstNamed(Map<String, LineSpan> methods, String start)
    {
        return methods.entrySet().stream().filter(method -> method.getKey().startsWith(start)).map(Map.Entry::getValue).findFirst().orElse(null);
    }

    private void scrollTo(LineSpan span)
    {
        if (span != null)
        {
            highlighter.highlightAndScrollToLine(span.getStartLine() - 1);
        }
    }

    String identifierAt(int offset)
    {
        String text = textArea.getText();
        if (offset < 0 || offset > text.length())
        {
            return null;
        }
        int start = offset;
        int end = offset;
        while (start > 0 && Character.isJavaIdentifierPart(text.charAt(start - 1)))
        {
            start--;
        }
        while (end < text.length() && Character.isJavaIdentifierPart(text.charAt(end)))
        {
            end++;
        }
        return start < end ? text.substring(start, end) : null;
    }

    Declaration declarationAt(int line)
    {
        return declarationAt(classEntry, lines.get(), line);
    }

    private Declaration declarationAt(ClassEntryModel owner, MemberLines members, int line)
    {
        for (Map.Entry<String, MemberLines> nested : members.getNested().entrySet())
        {
            ClassEntryModel nestedClass = projectModel.get() == null ? null : projectModel.get().getClass(nested.getKey());
            Declaration declaration = nestedClass == null ? null : declarationAt(nestedClass, nested.getValue(), line);
            if (declaration != null)
            {
                return declaration;
            }
        }
        if (isOn(members.getDeclaration(), line))
        {
            return new Declaration(owner, null, null);
        }
        for (MethodEntryModel method : owner.getMethods())
        {
            if (isOn(members.getMethods().get(method.getName() + method.getDescriptor()), line))
            {
                return new Declaration(owner, method, null);
            }
        }
        for (FieldEntryModel field : owner.getFields())
        {
            if (isOn(members.getFields().get(field.getName() + field.getDescriptor()), line))
            {
                return new Declaration(owner, null, field);
            }
        }
        return null;
    }

    private static boolean isOn(LineSpan span, int line)
    {
        return span != null && span.contains(line);
    }

    void showRenameDialog(Declaration declaration)
    {
        if (declaration.method != null)
        {
            actions.rename(declaration.method);
        }
        else if (declaration.field != null)
        {
            actions.rename(declaration.field);
        }
        else
        {
            actions.rename(declaration.owner);
        }
    }

    void findUsagesOf(Declaration declaration)
    {
        String className = declaration.owner.getClassName();
        if (declaration.method != null)
        {
            EventBus.getInstance().post(FindUsagesEvent.forMethod(host, className, declaration.method.getName(), declaration.method.getDescriptor()));
        }
        else if (declaration.field != null)
        {
            EventBus.getInstance().post(FindUsagesEvent.forField(host, className, declaration.field.getName(), declaration.field.getDescriptor()));
        }
        else
        {
            EventBus.getInstance().post(FindUsagesEvent.forClass(host, className));
        }
    }
}
