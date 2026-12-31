package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.RuntimeVisibleAnnotationsAttribute;
import com.tonic.yabr.parser.attribute.annotation.Annotation;
import com.tonic.yabr.parser.attribute.annotation.ElementValue;
import com.tonic.yabr.parser.attribute.annotation.ElementValuePair;
import com.tonic.yabr.parser.attribute.annotation.EnumConst;
import com.tonic.yabr.parser.ConstPool;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Lets scripts look at the annotations of classes, methods and fields, and remove them. */
public final class AnnotationBridge extends AbstractHandlerBridge
{

    private final ScriptConsole console;

    /**
     * Creates the bridge.
     *
     * @param target the class and method being worked on, handed to every handler
     * @param console where removed annotations are named
     */
    public AnnotationBridge(ScriptValue target, ScriptConsole console)
    {
        super("annotations", target);
        this.console = console;
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        addEvents(object, "onClassAnnotation", "onMethodAnnotation", "onFieldAnnotation");
    }

    /**
     * Calls the handlers for the annotations of a class and its members, and removes those they ask to.
     *
     * @param owner the class, which is changed
     * @param only the one method to look at, or null for the class with all its members
     * @return how many annotations were removed
     */
    public int applyTo(ClassFile owner, MethodEntry only)
    {
        if (only != null)
        {
            return apply("onMethodAnnotation", only.getAttributes(), only.getName(), owner);
        }
        int removed = apply("onClassAnnotation", owner.getClassAttributes(), owner.getClassName(), owner);
        for (MethodEntry method : owner.getMethods())
        {
            removed += apply("onMethodAnnotation", method.getAttributes(), method.getName(), owner);
        }
        for (FieldEntry field : owner.getFields())
        {
            removed += apply("onFieldAnnotation", field.getAttributes(), field.getName(), owner);
        }
        return removed;
    }

    private int apply(String event, List<Attribute> attributes, String holder, ClassFile owner)
    {
        List<ScriptFunction> handlers = handlersOf(event);
        int removed = 0;
        for (Attribute attribute : handlers.isEmpty() ? List.<Attribute>of() : attributes)
        {
            if (attribute instanceof RuntimeVisibleAnnotationsAttribute)
            {
                List<Annotation> annotations = ((RuntimeVisibleAnnotationsAttribute) attribute).getAnnotations();
                for (Annotation annotation : List.copyOf(annotations))
                {
                    ScriptObject shown = wrap(annotation, holder, owner.getConstPool());
                    if (handlers.stream().anyMatch(handler -> isRemoval(call(handler, ScriptValue.of(shown)))))
                    {
                        annotations.remove(annotation);
                        console.info("Removed @" + shown.get("simpleName") + " from " + owner.getClassName() + (holder.equals(owner.getClassName()) ? "" : "." + holder));
                        removed++;
                    }
                }
            }
        }
        return removed;
    }

    private static ScriptObject wrap(Annotation annotation, String holder, ConstPool constants)
    {
        return new ScriptObject(annotation).value("type", annotation.getTypeDescriptor()).value("simpleName", DescriptorParser.formatFieldDescriptor(annotation.getTypeDescriptor())).value("target", holder).value("values", valuesOf(annotation, constants));
    }

    private static Map<String, Object> valuesOf(Annotation annotation, ConstPool constants)
    {
        Map<String, Object> values = new LinkedHashMap<>();
        for (ElementValuePair pair : annotation.getElementValuePairs())
        {
            values.put(pair.getElementName(), valueOf(pair.getValue(), constants));
        }
        return values;
    }

    private static Object valueOf(ElementValue element, ConstPool constants)
    {
        Object value = element.getValue();
        switch (element.getTag())
        {
            case 's':
                return constants.getUtf8((Integer) value);
            case 'c':
                return DescriptorParser.formatFieldDescriptor(constants.getUtf8((Integer) value));
            case 'e':
                return constants.getUtf8(((EnumConst) value).getConstNameIndex());
            case 'Z':
                return !Integer.valueOf(0).equals(constants.getItem((Integer) value).getValue());
            case 'C':
                return (char) (int) (Integer) constants.getItem((Integer) value).getValue();
            case '@':
                return valuesOf((Annotation) value, constants);
            case '[':
                return ((List<?>) value).stream().map(each -> valueOf((ElementValue) each, constants)).collect(Collectors.toList());
            default:
                return constants.getItem((Integer) value).getValue();
        }
    }
}
