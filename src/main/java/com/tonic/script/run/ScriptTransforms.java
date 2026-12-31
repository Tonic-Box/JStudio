package com.tonic.script.run;

import com.tonic.model.ClassPools;
import com.tonic.model.MethodEntryModel;
import com.tonic.script.bridge.ScriptHelpers;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.util.Failures;
import com.tonic.yabr.analysis.ClassFactory;
import com.tonic.yabr.analysis.source.ast.expr.MethodCallExpr;
import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.decompile.BodyNormalizer;
import com.tonic.yabr.analysis.source.decompile.DecompilerConfig;
import com.tonic.yabr.analysis.source.recompile.ClassRecompiler;
import com.tonic.yabr.analysis.source.recompile.RecompileResult;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.verifier.VerificationError;
import com.tonic.yabr.analysis.verifier.VerificationErrorType;
import com.tonic.yabr.analysis.verifier.Verifier;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Calls a script's handlers for the code and annotations of classes. What they change goes into copies, one method at a time, and only when the changed method still passes the verifier. */
@RequiredArgsConstructor
final class ScriptTransforms
{

    private final ScriptHelpers helpers;
    private final ScriptConsole console;
    private final Runnable checkpoint;
    @Getter
    private int changes;
    @Getter
    private int refusals;

    /** Calls handlers for one method of a class and gives the class as it is afterwards. */
    @FunctionalInterface
    private interface Transform
    {

        ClassFile apply(ClassFile current, String name, String descriptor);
    }

    /** Puts a changed method into the copy of its class. */
    @FunctionalInterface
    private interface Compilation
    {

        void into(ClassFile copy, MethodEntry method) throws IOException;
    }

    /**
     * Goes through a class.
     *
     * @param original the class, which stays as it is
     * @param only the one method meant, or null for the whole class
     * @return the changed copy, or the class itself when nothing changed
     * @throws IOException if the class cannot be copied
     */
    ClassFile applyTo(ClassFile original, MethodEntryModel only) throws IOException
    {
        ClassFile current = original;
        helpers.workOn(original, null, null);
        if (helpers.getAnnotations().hasHandlers())
        {
            ClassFile copy = copyOf(original);
            int removed = helpers.getAnnotations().applyTo(copy, only == null ? null : copy.getMethod(only.getName(), only.getDescriptor()));
            current = removed > 0 ? copy : original;
            changes += removed;
        }

        if (helpers.getAst().hasHandlers())
        {
            current = applyTo(current, original, method -> only == null ? !isLambdaBody(method) : isMethod(only, method), this::applyAst);
        }
        if (helpers.getIr().hasHandlers())
        {
            current = applyTo(current, original, method -> only == null || isMethod(only, method), this::applyIr);
        }
        return current;
    }

    private ClassFile applyTo(ClassFile classFile, ClassFile original, Predicate<MethodEntry> meant, Transform transform)
    {
        ClassFile current = classFile;
        for (MethodEntry method : List.copyOf(classFile.getMethods()))
        {
            if (method.getCodeAttribute() != null && meant.test(method))
            {
                checkpoint.run();
                helpers.workOn(original, method.getName(), method.getDesc());
                current = transform.apply(current, method.getName(), method.getDesc());
            }
        }
        return current;
    }

    private static boolean isMethod(MethodEntryModel model, MethodEntry method)
    {
        return method.getName().equals(model.getName()) && method.getDesc().equals(model.getDescriptor());
    }

    /** The source shows such a method inside the one that creates the lambda, and handlers are called for it there. */
    private static boolean isLambdaBody(MethodEntry method)
    {
        return AccessFlags.isSynthetic(method.getAccess()) && method.getName().startsWith("lambda$");
    }

    private static ClassFile copyOf(ClassFile classFile) throws IOException
    {
        return ClassPools.withCopyOf(classFile).getClasses().get(0);
    }

    private ClassFile applyAst(ClassFile current, String name, String descriptor)
    {
        BlockStmt body;
        try
        {
            body = recover(current, current.getMethod(name, descriptor));
        }
        catch (RuntimeException | StackOverflowError e)
        {
            refuse(current, name, descriptor, "it could not be decompiled: " + Failures.describe(e));
            return current;
        }

        int asked = helpers.getAst().applyTo(body, name, descriptor, current.getClassName());
        return asked == 0 ? current : changed(current, name, descriptor, asked, (copy, method) ->
        {
            Map<String, Long> calls = callsIn(body);
            for (RecompileResult.Failure failure : new ClassRecompiler(copy).recompile(method, body).getFailures())
            {
                throw new IllegalStateException(Failures.describe(failure.getCause()), failure.getCause());
            }
            requireNoneLost(calls, callsIn(recover(copy, method)));
        });
    }

    private static BlockStmt recover(ClassFile owner, MethodEntry method)
    {
        return new BodyNormalizer(owner, DecompilerConfig.defaults()).recover(method);
    }

    private static Map<String, Long> callsIn(BlockStmt body)
    {
        return body.findAll(MethodCallExpr.class).stream().collect(Collectors.groupingBy(MethodCallExpr::getMethodName, TreeMap::new, Collectors.counting()));
    }

    /** Compiling can add calls, as for a resource that is closed, and can name another owner for an inherited method. It never leaves a call out. */
    private static void requireNoneLost(Map<String, Long> wanted, Map<String, Long> compiled)
    {
        wanted.forEach((name, count) ->
        {
            long kept = compiled.getOrDefault(name, 0L);
            if (kept < count)
            {
                throw new IllegalStateException("the compiled code would hold " + kept + " instead of " + count + " calls of " + name);
            }
        });
    }

    private ClassFile applyIr(ClassFile current, String name, String descriptor)
    {
        IRMethod lifted;
        try
        {
            lifted = new SSA(current.getConstPool()).lift(current.getMethod(name, descriptor));
        }
        catch (RuntimeException | StackOverflowError e)
        {
            refuse(current, name, descriptor, "it could not be lifted: " + Failures.describe(e));
            return current;
        }

        int asked = helpers.getIr().applyTo(lifted);
        return asked == 0 ? current : changed(current, name, descriptor, asked, (copy, method) ->
        {
            new SSA(copy.getConstPool()).lower(lifted, method);
            ClassFactory.computeFrames(copy, method);
        });
    }

    private ClassFile changed(ClassFile current, String name, String descriptor, int asked, Compilation compilation)
    {
        try
        {
            ClassFile copy = copyOf(current);
            MethodEntry method = copy.getMethod(name, descriptor);
            compilation.into(copy, method);
            Optional<String> fault = faultOf(method);
            if (fault.isPresent() && faultOf(current.getMethod(name, descriptor)).isEmpty())
            {
                refuse(current, name, descriptor, "the changed code is not valid: " + fault.get());
                return current;
            }
            changes += asked;
            return copy;
        }
        catch (IOException | RuntimeException | StackOverflowError e)
        {
            refuse(current, name, descriptor, "it could not be compiled: " + Failures.describe(e));
            return current;
        }
    }

    private static Optional<String> faultOf(MethodEntry method)
    {
        return new Verifier().verify(method).getErrors().stream().filter(error -> error.getType() != VerificationErrorType.CLASS_NOT_FOUND).map(VerificationError::getMessage).findFirst();
    }

    private void refuse(ClassFile owner, String name, String descriptor, String reason)
    {
        refusals++;
        console.warn("Left " + owner.getClassName() + "." + name + descriptor + " as it was, because " + reason);
    }
}
