package com.tonic.script.bridge;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.analyses.AnalysisApiImpl;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.script.bridge.ProjectReferences.Member;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.util.NamePatterns;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.CodeAttribute;
import com.tonic.yabr.parser.attribute.RuntimeVisibleAnnotationsAttribute;
import com.tonic.yabr.parser.attribute.annotation.Annotation;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Gives scripts the project's classes, methods and fields. */
public final class ProjectBridge extends AbstractBridge
{

    private static final Map<String, Integer> ACCESS = Map.of("public", Modifier.PUBLIC, "private", Modifier.PRIVATE, "protected", Modifier.PROTECTED, "static", Modifier.STATIC, "final", Modifier.FINAL, "abstract", Modifier.ABSTRACT);

    private final ProjectModel project;
    private final ProjectReferences references;

    /**
     * Creates the bridge.
     *
     * @param project the project
     */
    public ProjectBridge(ProjectModel project)
    {
        super("project");
        this.project = project;
        this.references = new ProjectReferences(project);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("classCount", project::getClassCount);
        object.function("methodCount", () -> methods().count());
        object.function("getClasses", () -> wrapAll(classes()));
        object.function("forEachClass", visitor -> each(classes(), ProjectBridge::wrap, visitor));
        object.function("forEachMethod", visitor -> each(methods(), ProjectBridge::wrap, visitor));
        object.function("forEachField", visitor -> each(fields(), ProjectBridge::wrap, visitor));
        object.function("findClasses", filter -> find(classes(), ProjectBridge::wrap, filter, ProjectBridge::classTest));
        object.function("findMethods", filter -> find(methods(), ProjectBridge::wrap, filter, ProjectBridge::methodTest));
        object.function("findAnnotated", this::findAnnotated);
        object.function("getClass", name -> project.findClassByName(name.asString()) == null ? null : wrap(project.findClassByName(name.asString())));
        object.function("getMethod", this::getMethod);
        object.function("findUsages", this::findUsages);
        object.function("getPackages", () -> project.getPackages().stream().filter(name -> !name.isEmpty()).collect(Collectors.toList()));
        object.function("getClassesInPackage", name -> wrapAll(classes().filter(type -> type.getPackageName().equals(name.asString().replace('/', '.')))));
    }

    private Stream<ClassEntryModel> classes()
    {
        return project.getAllClasses().stream();
    }

    private Stream<MethodEntryModel> methods()
    {
        return classes().flatMap(type -> type.getMethods().stream());
    }

    private Stream<FieldEntryModel> fields()
    {
        return classes().flatMap(type -> type.getFields().stream());
    }

    private static List<ScriptObject> wrapAll(Stream<ClassEntryModel> types)
    {
        return types.map(ProjectBridge::wrap).collect(Collectors.toList());
    }

    private static <T> Object each(Stream<T> items, Function<T, ScriptObject> wrap, ScriptValue visitor)
    {
        ScriptFunction visit = visitor.asFunction();
        items.forEach(item -> visit.callWith(wrap.apply(item)));
        return null;
    }

    private static <T> List<ScriptObject> find(Stream<T> items, Function<T, ScriptObject> wrap, ScriptValue filter, Function<ScriptObject, Predicate<T>> read)
    {
        if (filter.isFunction())
        {
            ScriptFunction test = filter.asFunction();
            return items.map(wrap).filter(item -> test.callWith(item).asBoolean()).collect(Collectors.toList());
        }
        return items.filter(read.apply(filter.asObject())).map(wrap).collect(Collectors.toList());
    }

    private static Predicate<ClassEntryModel> classTest(ScriptObject filter)
    {
        List<Predicate<ClassEntryModel>> tests = new ArrayList<>();
        for (String criterion : filter.names())
        {
            String wanted = filter.get(criterion).asString();
            Pattern pattern = NamePatterns.forMembers(wanted);
            Predicate<String> named = className(wanted);
            switch (criterion)
            {
                case "name":
                    tests.add(type -> pattern.matcher(type.getSimpleName()).matches());
                    break;
                case "package":
                    Pattern packages = NamePatterns.forMembers(wanted.replace('/', '.'));
                    tests.add(type -> packages.matcher(type.getPackageName()).matches());
                    break;
                case "access":
                    int flag = accessFlag(wanted);
                    tests.add(type -> (type.getAccessFlags() & flag) != 0);
                    break;
                case "extends":
                    tests.add(type -> type.getSuperClassName() != null && named.test(type.getSuperClassName()));
                    break;
                case "implements":
                    tests.add(type -> type.getInterfaceNames().stream().anyMatch(named));
                    break;
                default:
                    throw unknown(criterion, "name, package, access, extends and implements");
            }
        }
        return type -> tests.stream().allMatch(test -> test.test(type));
    }

    private static Predicate<MethodEntryModel> methodTest(ScriptObject filter)
    {
        List<Predicate<MethodEntryModel>> tests = new ArrayList<>();
        for (String criterion : filter.names())
        {
            ScriptValue wanted = filter.get(criterion);
            switch (criterion)
            {
                case "name":
                    Pattern pattern = NamePatterns.forMembers(wanted.asString());
                    tests.add(method -> pattern.matcher(method.getName()).matches());
                    break;
                case "access":
                    int flag = accessFlag(wanted.asString());
                    tests.add(method -> (method.getAccessFlags() & flag) != 0);
                    break;
                case "static":
                    tests.add(method -> method.isStatic() == wanted.asBoolean());
                    break;
                case "returns":
                    tests.add(method -> method.getDescriptor().endsWith(")" + wanted.asString()));
                    break;
                default:
                    throw unknown(criterion, "name, access, static and returns");
            }
        }
        return method -> tests.stream().allMatch(test -> test.test(method));
    }

    private static ScriptException unknown(String criterion, String known)
    {
        return new ScriptException("Cannot search by '" + criterion + "', only by " + known);
    }

    private static int accessFlag(String name)
    {
        Integer flag = ACCESS.get(name.toLowerCase());
        if (flag == null)
        {
            throw new ScriptException("There is no access called '" + name + "'");
        }
        return flag;
    }

    private static Predicate<String> className(String wanted)
    {
        Pattern pattern = NamePatterns.forClasses(wanted);
        return name -> pattern.matcher(name).matches() || pattern.matcher(name.substring(name.lastIndexOf('/') + 1)).matches();
    }

    private List<ScriptObject> findAnnotated(ScriptValue annotation)
    {
        Predicate<String> wanted = className(annotation.asString().replaceAll("^L|;$", ""));
        List<ScriptObject> found = new ArrayList<>();
        for (ClassEntryModel type : project.getAllClasses())
        {
            if (isAnnotated(type.getClassFile().getClassAttributes(), wanted))
            {
                found.add(wrap(type));
            }
            type.getMethods().stream().filter(method -> isAnnotated(method.getMethodEntry().getAttributes(), wanted)).map(ProjectBridge::wrap).forEach(found::add);
            type.getFields().stream().filter(field -> isAnnotated(field.getFieldEntry().getAttributes(), wanted)).map(ProjectBridge::wrap).forEach(found::add);
        }
        return found;
    }

    private static boolean isAnnotated(List<Attribute> attributes, Predicate<String> wanted)
    {
        return attributes.stream().filter(RuntimeVisibleAnnotationsAttribute.class::isInstance).flatMap(attribute -> ((RuntimeVisibleAnnotationsAttribute) attribute).getAnnotations().stream()).map(Annotation::getTypeDescriptor).anyMatch(descriptor -> wanted.test(descriptor.substring(1, descriptor.length() - 1)));
    }

    private ScriptObject getMethod(ScriptValue className, ScriptValue signature)
    {
        ClassEntryModel owner = project.findClassByName(references.classNameOf(className));
        if (owner == null)
        {
            return null;
        }
        String wanted = signature.asString();
        return owner.getMethods().stream().filter(method -> wanted.equals(method.getName()) || wanted.equals(method.getName() + method.getDescriptor())).findFirst().map(ProjectBridge::wrap).orElse(null);
    }

    private List<ScriptObject> findUsages(ScriptValue target)
    {
        Set<Object> users = new LinkedHashSet<>();
        AnalysisApi.XrefApi usages = new AnalysisApiImpl(project).getXrefs();
        if (target.asJava(ClassEntryModel.class) != null || target.isString() && project.findClassByName(target.asString()) != null)
        {
            addUsers(usages.findUsages(AnalysisApi.XrefApi.TargetKind.CLASS, references.classNameOf(target), null, null), users);
        }
        else
        {
            Member member = references.memberOf(target);
            boolean method = target.asJava(MethodEntryModel.class) != null || member.getDescriptor() != null && member.getDescriptor().startsWith("(");
            if (!method)
            {
                addUsers(usages.findUsages(AnalysisApi.XrefApi.TargetKind.FIELD, member.getOwner(), member.getName(), member.getDescriptor()), users);
            }
            if (target.asJava(FieldEntryModel.class) == null)
            {
                addUsers(usages.findUsages(AnalysisApi.XrefApi.TargetKind.METHOD, member.getOwner(), member.getName(), member.getDescriptor()), users);
            }
        }
        return users.stream().map(user -> user instanceof MethodEntryModel ? wrap((MethodEntryModel) user) : wrap((ClassEntryModel) user)).collect(Collectors.toList());
    }

    private void addUsers(List<AnalysisApi.UsageInfo> usages, Set<Object> users)
    {
        for (AnalysisApi.UsageInfo usage : usages)
        {
            ClassEntryModel type = project.getClass(usage.getSourceClass());
            if (type != null)
            {
                MethodEntryModel method = usage.getSourceMethod() == null ? null : type.getMethod(usage.getSourceMethod(), usage.getSourceMethodDesc());
                users.add(method != null ? method : type);
            }
        }
    }

    /**
     * Shows a class.
     *
     * @param type the class
     * @return what scripts see
     */
    static ScriptObject wrap(ClassEntryModel type)
    {
        ScriptObject object = new ScriptObject(type).value("type", "class").value("name", type.getSimpleName()).value("className", type.getClassName()).value("fullName", type.getClassName());
        object.value("package", type.getPackageName()).value("superClass", type.getSuperClassName()).value("interfaces", type.getInterfaceNames());
        object.value("accessFlags", type.getAccessFlags()).value("isPublic", type.isPublic()).value("isAbstract", type.isAbstract()).value("isInterface", type.isInterface()).value("isEnum", type.isEnum());
        object.value("methodCount", type.getMethods().size()).value("fieldCount", type.getFields().size());
        object.function("getMethods", () -> type.getMethods().stream().map(ProjectBridge::wrap).collect(Collectors.toList()));
        return object.function("getFields", () -> type.getFields().stream().map(ProjectBridge::wrap).collect(Collectors.toList()));
    }

    /**
     * Shows a method.
     *
     * @param method the method
     * @return what scripts see
     */
    static ScriptObject wrap(MethodEntryModel method)
    {
        String signature = method.getName() + method.getDescriptor();
        String owner = method.getOwner().getClassName();
        ScriptObject object = new ScriptObject(method).value("type", "method").value("name", method.getName()).value("desc", method.getDescriptor()).value("signature", signature).value("fullName", owner + "." + signature).value("className", owner);
        object.value("accessFlags", method.getAccessFlags()).value("isPublic", method.isPublic()).value("isStatic", method.isStatic()).value("isPrivate", method.isPrivate()).value("isAbstract", method.isAbstract()).value("isNative", method.isNative()).value("hasCode", method.hasCode());
        CodeAttribute code = method.getMethodEntry().getCodeAttribute();
        if (code != null)
        {
            object.value("maxStack", code.getMaxStack()).value("maxLocals", code.getMaxLocals()).value("codeLength", code.getCode().length);
        }
        return object;
    }

    private static ScriptObject wrap(FieldEntryModel field)
    {
        String owner = field.getOwner().getClassName();
        ScriptObject object = new ScriptObject(field).value("type", "field").value("name", field.getName()).value("desc", field.getDescriptor()).value("fullName", owner + "." + field.getName()).value("className", owner);
        return object.value("accessFlags", field.getAccessFlags()).value("isPublic", field.isPublic()).value("isStatic", field.isStatic()).value("isPrivate", field.isPrivate()).value("isFinal", field.isFinal());
    }
}
