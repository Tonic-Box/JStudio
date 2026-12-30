package com.tonic.ui.editor.source;

import com.tonic.yabr.analysis.source.ast.ASTNode;
import com.tonic.yabr.analysis.source.ast.ASTPrinter;
import com.tonic.yabr.analysis.source.ast.SourceLocation;
import com.tonic.yabr.analysis.source.ast.decl.ClassDecl;
import com.tonic.yabr.analysis.source.ast.decl.CompilationUnit;
import com.tonic.yabr.analysis.source.ast.decl.ConstructorDecl;
import com.tonic.yabr.analysis.source.ast.decl.EnumDecl;
import com.tonic.yabr.analysis.source.ast.decl.FieldDecl;
import com.tonic.yabr.analysis.source.ast.decl.ImportDecl;
import com.tonic.yabr.analysis.source.ast.decl.Initialization;
import com.tonic.yabr.analysis.source.ast.decl.InterfaceDecl;
import com.tonic.yabr.analysis.source.ast.decl.MethodDecl;
import com.tonic.yabr.analysis.source.ast.decl.TypeDecl;
import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.lower.TypeResolver;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import lombok.Value;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The members with code a source declares in its primary type and in the member classes inside it, by the internal name of the class and the member's name plus descriptor. */
public final class SourceMembers
{

    /** No members at all. */
    public static final SourceMembers NONE = new SourceMembers();

    private static final String STATIC_INITIALIZER = "<clinit>()V";

    private final Map<String, Map<String, Member>> byClass = new LinkedHashMap<>();

    /** The code of one member as text that does not depend on its formatting, and the line it is declared on. */
    @Value
    public static class Member
    {
        String code;
        int line;
    }

    private SourceMembers()
    {
    }

    /**
     * Reads the members of a parsed source.
     *
     * @param unit the parsed source
     * @param classPool the pool that resolves the types in signatures and the names of member classes, or null for the JDK's classes alone
     * @param ownerClass the internal name of the primary type
     * @return its members
     */
    public static SourceMembers of(CompilationUnit unit, ClassPool classPool, String ownerClass)
    {
        SourceMembers members = new SourceMembers();
        if (unit.getPrimaryType() != null)
        {
            members.read(unit.getPrimaryType(), ownerClass, unit.getImports(), classPool != null ? classPool : new ClassPool());
        }
        return members;
    }

    /**
     * Names the classes the source declares.
     *
     * @return the internal names, the primary type's first
     */
    public Set<String> getClassNames()
    {
        return Collections.unmodifiableSet(byClass.keySet());
    }

    /**
     * Looks up the members of one class.
     *
     * @param className the internal name of the class
     * @return its members by name plus descriptor, empty when the source does not declare the class
     */
    public Map<String, Member> of(String className)
    {
        return byClass.getOrDefault(className, Map.of());
    }

    private void read(TypeDecl type, String className, List<ImportDecl> imports, ClassPool pool)
    {
        TypeResolver resolver = new TypeResolver(pool, className);
        resolver.setImports(imports);
        resolver.setCurrentClassDecl(type);
        Map<String, Member> members = new LinkedHashMap<>();
        members.put(STATIC_INITIALIZER, new Member(initializers(type, true), lineOf(type.getLocation())));
        for (MethodDecl method : type.getMethods())
        {
            if (method.getBody() != null)
            {
                members.put(method.getName() + resolver.descriptorOf(method), new Member(ASTPrinter.format(method.getBody()), lineOf(method.getLocation())));
            }
        }
        String ofEachInstance = initializers(type, false);
        for (ConstructorDecl constructor : constructorsOf(type))
        {
            if (constructor.getBody() != null)
            {
                members.put("<init>" + resolver.descriptorOf(constructor), new Member(ofEachInstance + ASTPrinter.format(constructor.getBody()), lineOf(constructor.getLocation())));
            }
        }
        byClass.put(className, members);
        ClassFile file = pool.get(className);
        for (TypeDecl member : type.getInnerTypes())
        {
            String name = file != null ? file.getMemberClassNames().get(member.getName()) : null;
            if (name != null)
            {
                read(member, name, imports, pool);
            }
        }
    }

    /** Lists the constructors of a class, with the one a class without any has. */
    private static List<ConstructorDecl> constructorsOf(TypeDecl type)
    {
        if (type instanceof EnumDecl)
        {
            return ((EnumDecl) type).getConstructors();
        }
        if (!(type instanceof ClassDecl))
        {
            return List.of();
        }
        ClassDecl declaration = (ClassDecl) type;
        return !declaration.getConstructors().isEmpty() || declaration.isRecord() ? declaration.getConstructors()
                : List.of(new ConstructorDecl(type.getName()).withBody(new BlockStmt()));
    }

    private static String initializers(TypeDecl type, boolean ofClass)
    {
        StringBuilder code = new StringBuilder();
        if (ofClass && type instanceof EnumDecl)
        {
            ((EnumDecl) type).getConstants().forEach(constant -> code.append(constant.getName()).append(ASTPrinter.format(constant)));
        }
        List<BlockStmt> blocks = Initialization.blocksOf(type, ofClass);
        for (ASTNode part : Initialization.inOrder(type))
        {
            if (part instanceof FieldDecl)
            {
                FieldDecl field = (FieldDecl) part;
                if (field.hasInitializer() && ofClass == (field.isStatic() || type instanceof InterfaceDecl))
                {
                    code.append(field.getName()).append(" = ").append(ASTPrinter.format(field.getInitializer()));
                }
            }
            else if (blocks.stream().anyMatch(block -> block == part))
            {
                code.append(ASTPrinter.format(part));
            }
        }
        return code.toString();
    }

    private static int lineOf(SourceLocation location)
    {
        return location != null && location.hasLineNumber() ? location.lineNumber() : 1;
    }
}
