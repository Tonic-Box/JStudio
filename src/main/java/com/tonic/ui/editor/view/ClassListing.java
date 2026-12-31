package com.tonic.ui.editor.view;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.core.component.Load;
import com.tonic.util.AccessFlags;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.util.VisibleText;

import java.util.concurrent.CancellationException;
import java.util.function.Function;

/** Lists a class method by method, each under a heading, for the views that show code in a form other than source. */
public final class ClassListing
{

    /** The line that separates the headings of methods, without its comment sign. */
    public static final String DIVIDER = "=".repeat(73);

    /** What stands in place of the code of a method that has none. */
    public static final String NO_CODE = "  // No code (abstract or native)\n";

    private ClassListing()
    {
    }

    /**
     * Writes the listing of a class.
     *
     * @param classEntry the class
     * @param comment the sign that starts a comment in the listed language
     * @param load tells whether the listing is still wanted
     * @param code writes the code of one method, ending in a line break
     * @return the listing
     */
    public static String of(ClassEntryModel classEntry, String comment, Load load, Function<MethodEntry, String> code)
    {
        StringBuilder text = new StringBuilder();
        text.append(comment).append(" Class: ").append(VisibleText.of(classEntry.getClassName())).append('\n');
        text.append(comment).append(" Super: ").append(VisibleText.of(classEntry.getSuperClassName())).append('\n');
        if (!classEntry.getInterfaceNames().isEmpty())
        {
            text.append(comment).append(" Implements: ").append(VisibleText.of(String.join(", ", classEntry.getInterfaceNames()))).append('\n');
        }
        text.append('\n');

        int number = 0;
        for (MethodEntryModel model : classEntry.getMethods())
        {
            if (load.isCancelled())
            {
                throw new CancellationException();
            }
            number++;
            MethodEntry method = model.getMethodEntry();

            text.append('\n').append(comment).append(' ').append(DIVIDER).append('\n');
            text.append(comment).append(" Method ").append(number).append(" of ").append(classEntry.getMethods().size()).append('\n');
            text.append(comment).append(' ').append(DIVIDER).append("\n\n");

            text.append(comment).append(modifiers(method.getAccess())).append(' ').append(VisibleText.of(method.getName() + method.getDesc())).append('\n');
            text.append(code(method, comment, code)).append('\n');
        }
        return text.toString();
    }

    private static String code(MethodEntry method, String comment, Function<MethodEntry, String> code)
    {
        try
        {
            return code.apply(method);
        }
        catch (RuntimeException e)
        {
            return "  " + comment + " Failed: " + VisibleText.of(e.toString()) + '\n';
        }
    }

    private static String modifiers(int access)
    {
        StringBuilder text = new StringBuilder();
        text.append(AccessFlags.isPublic(access) ? " public" : "");
        text.append(AccessFlags.isPrivate(access) ? " private" : "");
        text.append(AccessFlags.isProtected(access) ? " protected" : "");
        text.append(AccessFlags.isStatic(access) ? " static" : "");
        text.append(AccessFlags.isFinal(access) ? " final" : "");
        text.append(AccessFlags.isSynchronized(access) ? " synchronized" : "");
        text.append(AccessFlags.isNative(access) ? " native" : "");
        text.append(AccessFlags.isAbstract(access) ? " abstract" : "");
        return text.toString();
    }
}
