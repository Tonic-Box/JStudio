package com.tonic.plugin.context;

import com.tonic.yabr.analysis.CodePrinter;

import com.tonic.yabr.analysis.DisassemblyOptions;
import com.tonic.yabr.analysis.source.ast.ASTPrinter;
import com.tonic.yabr.analysis.source.decompile.BodyNormalizer;
import com.tonic.yabr.analysis.source.decompile.DecompilerConfig;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.CodeAttribute;
import com.tonic.plugin.api.YabrAccess;
import com.tonic.ui.editor.ir.IRFormatter;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.plugin.analyses.DataFlowGraphs;
import com.tonic.service.ProjectEdits;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The YabrAccess over one fixed project model. */
public class YabrAccessImpl implements YabrAccess
{

    private final ProjectModel projectModel;
    private final ClassPoolImpl classPoolWrapper;

    /**
     * Creates the access over a project.
     *
     * @param projectModel the project to expose
     */
    public YabrAccessImpl(ProjectModel projectModel)
    {
        this.projectModel = projectModel;
        this.classPoolWrapper = new ClassPoolImpl();
    }

    @Override
    public ClassPool getClassPool()
    {
        return classPoolWrapper;
    }

    @Override
    public Optional<Object> getClassFile(String name)
    {
        ClassEntryModel entry = projectModel.findClassByName(name);
        return entry != null ? Optional.ofNullable(entry.getClassFile()) : Optional.empty();
    }

    @Override
    public Optional<Object> liftToIR(String className, String methodName, String descriptor)
    {
        ClassEntryModel classEntry = projectModel.findClassByName(className);
        if (classEntry == null) return Optional.empty();

        MethodEntryModel methodEntry = classEntry.getMethod(methodName, descriptor);
        if (methodEntry == null) return Optional.empty();

        MethodEntry method = methodEntry.getMethodEntry();
        return method.getCodeAttribute() == null ? Optional.empty() : Optional.of(new SSA(classEntry.getClassFile().getConstPool()).lift(method));
    }

    @Override
    public Object buildCallGraph()
    {
        return projectModel.callGraph();
    }

    @Override
    public Object buildDataFlowGraph(String className, String methodName, String descriptor)
    {
        return DataFlowGraphs.of(projectModel, className, methodName, descriptor).orElse(null);
    }

    @Override
    public Object getMethodEntry(String className, String methodName, String descriptor)
    {
        ClassEntryModel classEntry = projectModel.findClassByName(className);
        if (classEntry == null) return null;

        MethodEntryModel methodModel = classEntry.getMethod(methodName, descriptor);
        return methodModel != null ? methodModel.getMethodEntry() : null;
    }

    @Override
    public Optional<String> disassembleMethod(String className, String methodName, String descriptor, boolean verbose)
    {
        MethodEntry method = resolveMethod(className, methodName, descriptor);
        if (method == null)
        {
            return Optional.empty();
        }
        CodeAttribute code = method.getCodeAttribute();
        if (code == null)
        {
            return Optional.empty();
        }
        DisassemblyOptions options = verbose ? DisassemblyOptions.verbose() : DisassemblyOptions.terse();
        return Optional.of(CodePrinter.prettyPrintCode(code, options));
    }

    @Override
    public Optional<String> methodSsaIr(String className, String methodName, String descriptor)
    {
        ClassEntryModel classEntry = projectModel.findClassByName(className);
        if (classEntry == null)
        {
            return Optional.empty();
        }
        MethodEntryModel methodModel = classEntry.getMethod(methodName, descriptor);
        if (methodModel == null || methodModel.getMethodEntry() == null)
        {
            return Optional.empty();
        }
        SSA ssa = new SSA(classEntry.getClassFile().getConstPool());
        return Optional.of(new IRFormatter(methodModel.getMethodEntry(), ssa).format());
    }

    @Override
    public Optional<String> methodAst(String className, String methodName, String descriptor)
    {
        ClassEntryModel classEntry = projectModel.findClassByName(className);
        if (classEntry == null)
        {
            return Optional.empty();
        }
        MethodEntryModel methodModel = classEntry.getMethod(methodName, descriptor);
        if (methodModel == null || methodModel.getMethodEntry() == null
                || methodModel.getMethodEntry().getCodeAttribute() == null)
        {
            return Optional.empty();
        }
        try
        {
            return Optional.of(ASTPrinter.format(new BodyNormalizer(classEntry.getClassFile(), DecompilerConfig.defaults()).recover(methodModel.getMethodEntry())));
        }
        catch (Exception e)
        {
            return Optional.empty();
        }
    }

    private MethodEntry resolveMethod(String className, String methodName, String descriptor)
    {
        ClassEntryModel classEntry = projectModel.findClassByName(className);
        if (classEntry == null)
        {
            return null;
        }
        MethodEntryModel methodModel = classEntry.getMethod(methodName, descriptor);
        return methodModel != null ? methodModel.getMethodEntry() : null;
    }

    @Override
    public List<String> getLoadedClassNames()
    {
        List<String> names = new ArrayList<>();
        for (ClassEntryModel entry : projectModel.getAllClasses())
        {
            names.add(entry.getClassName());
        }
        return names;
    }

    @Override
    public byte[] getClassBytes(String className)
    {
        ClassEntryModel entry = projectModel.findClassByName(className);
        try
        {
            return entry == null ? new byte[0] : entry.getClassFile().write();
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(className + " cannot be written", e);
        }
    }

    @Override
    public void addClass(String name, byte[] bytecode)
    {
        try
        {
            add(new ClassFile(new ByteArrayInputStream(bytecode)));
        }
        catch (Exception e)
        {
            throw new RuntimeException("Failed to add class: " + name, e);
        }
    }

    private void add(ClassFile classFile)
    {
        ProjectEdits.apply(this, projectModel, "Plugin adds " + classFile.getClassName(), Snapshot.Trigger.PLUGIN, project -> project.addClass(classFile));
    }

    @Override
    public void removeClass(String name)
    {
        ProjectEdits.apply(this, projectModel, "Plugin removes " + name, Snapshot.Trigger.PLUGIN, project -> project.removeClass(name));
    }

    private class ClassPoolImpl implements ClassPool
    {

        @Override
        public List<String> getClassNames()
        {
            return getLoadedClassNames();
        }

        @Override
        public boolean hasClass(String name)
        {
            return projectModel.findClassByName(name) != null;
        }

        @Override
        public byte[] getClassBytes(String name)
        {
            return YabrAccessImpl.this.getClassBytes(name);
        }

        @Override
        public Object getClassNode(String name)
        {
            return getClassFile(name).orElse(null);
        }

        @Override
        public void putClass(String name, byte[] bytecode)
        {
            addClass(name, bytecode);
        }

        @Override
        public void putClassNode(String name, Object classNode)
        {
            if (!(classNode instanceof ClassFile))
            {
                throw new IllegalArgumentException("Not a class file: " + classNode);
            }
            add((ClassFile) classNode);
        }

        @Override
        public int size()
        {
            return projectModel.getClassCount();
        }
    }
}
