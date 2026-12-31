package com.tonic.service.live.trace;

import com.tonic.live.protocol.TraceHook;
import com.tonic.model.MemberName;
import com.tonic.yabr.analysis.instrumentation.Instrumenter;
import com.tonic.yabr.analysis.instrumentation.InstrumentationException;
import com.tonic.yabr.analysis.instrumentation.filter.InstrumentationFilter;
import com.tonic.yabr.builder.ClassBuilder;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;

/** A class with code that reports the calls of some of its methods. All names are those the JVM knows. */
@Getter
final class TracedClass
{
    private static final int VERSION_OF_JAVA_9 = 53;
    private static final String METHOD_HANDLE = "java/lang/invoke/MethodHandle";

    private final byte[] file;
    private final Map<MemberName, TracedCode> methods = new LinkedHashMap<>();
    /** Why methods that were asked for are not traced. */
    private final Map<MemberName, String> refused = new LinkedHashMap<>();

    /**
     * Adds the code.
     *
     * @param own the class, which is changed
     * @param wanted the methods to trace
     * @throws IOException if the class cannot be written with the code
     */
    TracedClass(ClassFile own, Set<MemberName> wanted) throws IOException
    {
        for (MethodEntry method : own.getMethods())
        {
            MemberName name = new MemberName(own.getClassName(), method.getName(), method.getDesc());
            if (wanted.contains(name))
            {
                trace(own, method, name);
            }
        }
        for (MemberName name : wanted)
        {
            if (!methods.containsKey(name))
            {
                refused.putIfAbsent(name, "The running class has no such method");
            }
        }
        this.file = own.write();
    }

    private void trace(ClassFile own, MethodEntry method, MemberName name)
    {
        if (method.getCodeAttribute() == null)
        {
            refused.put(name, "The method has no code of its own");
            return;
        }
        byte[] ownCode = method.getCodeAttribute().getCode();
        try
        {
            Instrumenter.InstrumentationReport report = instrumenter(own, method).applyWithReport();
            methods.put(name, new TracedCode(ownCode, method, report.getOffsets(method)));
        }
        catch (InstrumentationException e)
        {
            refused.put(name, e.getMessage());
        }
    }

    private static Instrumenter instrumenter(ClassFile own, MethodEntry traced)
    {
        InstrumentationFilter only = new InstrumentationFilter()
        {
            @Override
            public boolean matchesMethod(MethodEntry method)
            {
                return method == traced;
            }
        };
        return Instrumenter.forClass(own).skipSynthetic(false).skipBridge(false)
                .onMethodEntry().filter(only).withClassName().withMethodName().withMethodDescriptor().withAllParameters().callStatic(TraceHook.CLASS_NAME, TraceHook.STARTED, TraceHook.STARTED_DESCRIPTOR).register()
                .onMethodExit().filter(only).withClassName().withMethodName().withMethodDescriptor().withReturnValue().callStatic(TraceHook.CLASS_NAME, TraceHook.RETURNED, TraceHook.RETURNED_DESCRIPTOR).register()
                .onMethodThrow().filter(only).withClassName().withMethodName().withMethodDescriptor().withException().callStatic(TraceHook.CLASS_NAME, TraceHook.THREW, TraceHook.THREW_DESCRIPTOR).register();
    }

    /**
     * Writes the class that traced code calls.
     *
     * @return its class file
     */
    static byte[] createHook()
    {
        ClassBuilder hook = ClassBuilder.create(TraceHook.CLASS_NAME).version(VERSION_OF_JAVA_9, 0).access(AccessFlags.ACC_PUBLIC, AccessFlags.ACC_FINAL);
        addMethod(hook, TraceHook.STARTED, TraceHook.STARTED_DESCRIPTOR);
        addMethod(hook, TraceHook.RETURNED, TraceHook.RETURNED_DESCRIPTOR);
        addMethod(hook, TraceHook.THREW, TraceHook.THREW_DESCRIPTOR);
        return hook.toByteArray();
    }

    private static void addMethod(ClassBuilder hook, String name, String descriptor)
    {
        hook.addField(AccessFlags.ACC_PUBLIC | AccessFlags.ACC_STATIC | AccessFlags.ACC_VOLATILE, name, "L" + METHOD_HANDLE + ";").end();
        CodeBuilder code = hook.addMethod(AccessFlags.ACC_PUBLIC | AccessFlags.ACC_STATIC, name, descriptor).code();
        code.getstatic(TraceHook.CLASS_NAME, name, "L" + METHOD_HANDLE + ";");
        List<String> arguments = TypeDescriptor.argumentDescriptors(descriptor);
        for (int slot = 0; slot < arguments.size(); slot++)
        {
            code.aload(slot);
        }
        code.invokevirtual(METHOD_HANDLE, "invokeExact", descriptor).vreturn().end().end();
    }
}
