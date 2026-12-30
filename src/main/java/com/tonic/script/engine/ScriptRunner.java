package com.tonic.script.engine;

import com.tonic.yabr.analysis.ClassFactory;

import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.editor.ASTEditor;
import com.tonic.yabr.analysis.source.editor.Replacement;
import com.tonic.yabr.analysis.source.recompile.ClassRecompiler;
import com.tonic.yabr.analysis.source.recompile.RecompileResult;
import com.tonic.yabr.analysis.source.recovery.MethodRecoverer;
import com.tonic.yabr.analysis.source.recovery.RecoveryLifter;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.live.LiveSession;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.script.bridge.ASTBridge;
import com.tonic.script.bridge.AnnotationBridge;
import com.tonic.script.bridge.BridgeRegistry;
import com.tonic.script.bridge.CommonAPI;
import com.tonic.script.bridge.IRBridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Runs a Script Editor script over all classes, one class or one method, applying its annotation, AST and IR transforms synchronously and writing all output to a caller-supplied line sink. */
public final class ScriptRunner
{

    private ScriptRunner()
    {
    }

    /** Which targets a run touches. */
    public enum Scope
    {
        ALL, CLASS, METHOD
    }

    /**
     * Runs a script over a scope and commits every class it changed; errors are written to the sink, not thrown.
     *
     * @param source the script source
     * @param mode which representation the script transforms
     * @param project the loaded project; required for the ALL scope
     * @param live the attached JVM session, or null for none
     * @param scope which targets to run on
     * @param targetClass the class, required for the CLASS and METHOD scopes
     * @param targetMethod the method, required for the METHOD scope
     * @param out receives each output line, newline-terminated
     * @return the total number of modifications
     */
    public static int run(String source, Script.Mode mode, ProjectModel project, LiveSession live, Scope scope, ClassEntryModel targetClass, MethodEntryModel targetMethod, Consumer<String> out)
    {
        int count = 0;
        try
        {
            if (scope == Scope.ALL)
            {
                if (project == null)
                {
                    out.accept("ERROR: No project loaded\n");
                    return 0;
                }
                for (ClassEntryModel classEntry : project.getAllClasses())
                {
                    int before = count;
                    count += runAnnotationsOnClass(source, classEntry, project, live, out);
                    count += runOnMethods(source, mode, classEntry, project, live, out);
                    if (count > before)
                    {
                        commitClass(classEntry, out);
                    }
                }
            }
            else if (scope == Scope.CLASS)
            {
                if (targetClass == null)
                {
                    out.accept("ERROR: No class selected\n");
                    return 0;
                }
                int before = count;
                count += runAnnotationsOnClass(source, targetClass, project, live, out);
                count += runOnMethods(source, mode, targetClass, project, live, out);
                if (count > before)
                {
                    commitClass(targetClass, out);
                }
            }
            else
            {
                if (targetClass == null || targetMethod == null)
                {
                    out.accept("ERROR: No method selected\n");
                    return 0;
                }
                int before = count;
                count += runAnnotationsOnClass(source, targetClass, project, live, out);
                count += runOnMethod(source, mode, targetClass, targetMethod, project, live, out);
                if (count > before)
                {
                    commitClass(targetClass, out);
                }
            }
        }
        catch (Exception e)
        {
            out.accept("ERROR: " + e.getMessage() + "\n");
        }
        return count;
    }

    private static int runOnMethods(String source, Script.Mode mode, ClassEntryModel classEntry, ProjectModel project, LiveSession live, Consumer<String> out)
    {
        int count = 0;
        for (MethodEntryModel listed : List.copyOf(classEntry.getMethods()))
        {
            MethodEntryModel current = classEntry.getMethod(listed.getMethodEntry().getName(), listed.getMethodEntry().getDesc());
            if (current != null)
            {
                count += runOnMethod(source, mode, classEntry, current, project, live, out);
            }
        }
        return count;
    }

    private static int runOnMethod(String code, Script.Mode mode, ClassEntryModel classEntry, MethodEntryModel methodModel, ProjectModel project, LiveSession live, Consumer<String> out)
    {
        MethodEntry method = methodModel.getMethodEntry();
        if (method.getCodeAttribute() == null) return 0;
        if (method.getName().startsWith("<")) return 0;

        int count = 0;

        ScriptInterpreter interpreter = new ScriptInterpreter();

        CommonAPI commonAPI = new CommonAPI();
        commonAPI.setContext(classEntry.getClassName(), method.getName(), method.getDesc());
        commonAPI.setCallbacks(msg -> out.accept(msg + "\n"), msg -> out.accept(msg + "\n"), msg -> out.accept(msg + "\n"));
        commonAPI.registerIn(interpreter);

        if (project != null)
        {
            BridgeRegistry registry = new BridgeRegistry(interpreter, project);
            registry.setLogCallback(msg -> out.accept(msg + "\n"));
            registry.registerAll();
            registry.registerLiveBridge(live);
        }

        ScriptLexer lexer = new ScriptLexer(code);
        List<ScriptToken> tokens = lexer.tokenize();
        if (!lexer.getErrors().isEmpty())
        {
            for (String err : lexer.getErrors())
            {
                out.accept("Lexer error: " + err + "\n");
            }
            return 0;
        }

        ScriptParser parser = new ScriptParser(tokens);
        List<ScriptAST> statements = parser.parse();
        if (!parser.getErrors().isEmpty())
        {
            for (String err : parser.getErrors())
            {
                out.accept("Parser error: " + err + "\n");
            }
            return 0;
        }

        if (mode == Script.Mode.AST || mode == Script.Mode.BOTH)
        {
            count += runASTMode(interpreter, statements, classEntry, method, out);
        }
        if (mode == Script.Mode.IR || mode == Script.Mode.BOTH)
        {
            MethodEntryModel current = classEntry.getMethod(method.getName(), method.getDesc());
            count += runIRMode(interpreter, statements, current.getMethodEntry(), current, classEntry, out);
        }

        return count;
    }

    private static int runASTMode(ScriptInterpreter interpreter, List<ScriptAST> statements, ClassEntryModel classEntry, MethodEntry method, Consumer<String> out)
    {
        try
        {
            ClassFile original = classEntry.getClassFile();
            BlockStmt methodBody = recover(original, method);

            ASTBridge astBridge = new ASTBridge(interpreter);
            astBridge.setLogCallback(msg -> out.accept(msg + "\n"));

            interpreter.getGlobalContext().defineConstant("ast", astBridge.createAstObject());
            defineInertBridges(interpreter, false, true, true);

            interpreter.execute(statements);

            ASTEditor editor = new ASTEditor(methodBody, method.getName(), method.getDesc(), classEntry.getClassName());
            int count = astBridge.applyTo(editor);
            if (count == 0) return 0;

            List<String> intended = callSignatures(methodBody, method, classEntry.getClassName());
            ClassFile edited = original.getClassPool().overlay().loadClass(original.write());
            MethodEntry target = edited.getMethod(method.getName(), method.getDesc());
            RecompileResult result = new ClassRecompiler(edited).recompile(target, methodBody);
            for (RecompileResult.Failure failure : result.getFailures())
            {
                out.accept(classEntry.getClassName() + "." + method.getName() + " could not be compiled: " + failure.getCause().getMessage() + "\n");
            }
            if (!result.getFailures().isEmpty() || !callSignatures(recover(edited, target), target, classEntry.getClassName()).equals(intended))
            {
                out.accept("Skipped " + classEntry.getClassName() + "." + method.getName() + ": the decompiler could not round-trip this method losslessly, so it was left " + "unchanged (no partial/corrupt edit).\n");
                return 0;
            }
            original.getClassPool().put(edited);
            classEntry.updateClassFile(edited);
            return count;

        }
        catch (Exception e)
        {
            out.accept("AST mode error: " + e.getMessage() + "\n");
            return 0;
        }
    }

    private static BlockStmt recover(ClassFile owner, MethodEntry method)
    {
        return MethodRecoverer.recoverMethod(new RecoveryLifter(owner.getConstPool()).lift(method), method);
    }

    private static int runIRMode(ScriptInterpreter interpreter, List<ScriptAST> statements, MethodEntry method, MethodEntryModel methodModel, ClassEntryModel classEntry, Consumer<String> out)
    {
        try
        {
            SSA ssa = new SSA(classEntry.getClassFile().getConstPool());
            IRMethod irMethod = ssa.lift(method);
            if (irMethod == null || irMethod.getEntryBlock() == null) return 0;

            IRBridge irBridge = new IRBridge(interpreter);
            irBridge.setLogCallback(msg -> out.accept(msg + "\n"));

            interpreter.getGlobalContext().defineConstant("ir", irBridge.createIRObject());
            defineInertBridges(interpreter, true, false, true);

            interpreter.execute(statements);

            int count = irBridge.applyTo(irMethod);

            if (count > 0)
            {
                ssa.lower(irMethod, method);
            }

            methodModel.setIrCache(null);

            return count;

        }
        catch (Exception e)
        {
            out.accept("IR mode error: " + e.getMessage() + "\n");
            return 0;
        }
    }

    private static int runAnnotationsOnClass(String code, ClassEntryModel classEntry, ProjectModel project, LiveSession live, Consumer<String> out)
    {
        try
        {
            ScriptInterpreter interpreter = new ScriptInterpreter();

            CommonAPI commonAPI = new CommonAPI();
            commonAPI.setContext(classEntry.getClassName(), "", "");
            commonAPI.setCallbacks(msg -> out.accept(msg + "\n"), msg -> out.accept(msg + "\n"), msg -> out.accept(msg + "\n"));
            commonAPI.registerIn(interpreter);

            if (project != null)
            {
                BridgeRegistry registry = new BridgeRegistry(interpreter, project);
                registry.setLogCallback(msg -> out.accept(msg + "\n"));
                registry.registerAll();
                registry.registerLiveBridge(live);
            }

            AnnotationBridge annotationBridge = new AnnotationBridge(interpreter);
            annotationBridge.setLogCallback(msg -> out.accept(msg + "\n"));

            interpreter.getGlobalContext().defineConstant("annotations", annotationBridge.createAnnotationObject());
            defineInertBridges(interpreter, true, true, false);

            ScriptLexer lexer = new ScriptLexer(code);
            List<ScriptToken> tokens = lexer.tokenize();
            if (!lexer.getErrors().isEmpty())
            {
                return 0;
            }

            ScriptParser parser = new ScriptParser(tokens);
            List<ScriptAST> statements = parser.parse();
            if (!parser.getErrors().isEmpty())
            {
                return 0;
            }

            interpreter.execute(statements);

            if (annotationBridge.hasHandlers())
            {
                return annotationBridge.applyToClass(classEntry);
            }

            return 0;

        }
        catch (Exception e)
        {
            out.accept("Annotation processing error: " + e.getMessage() + "\n");
            return 0;
        }
    }

    private static List<String> callSignatures(BlockStmt body, MethodEntry method, String className)
    {
        List<String> sigs = new ArrayList<>();
        ASTEditor editor = new ASTEditor(body, method.getName(), method.getDesc(), className);
        editor.onMethodCall((ctx, call) ->
        {
            sigs.add(call.getOwnerClass() + "#" + call.getMethodName());
            return Replacement.keep();
        });
        editor.apply();
        Collections.sort(sigs);
        return sigs;
    }

    private static void defineInertBridges(ScriptInterpreter interp, boolean ast, boolean ir, boolean annotations)
    {
        if (ast)
        {
            interp.getGlobalContext().defineConstant("ast", new ASTBridge(interp).createAstObject());
        }
        if (ir)
        {
            interp.getGlobalContext().defineConstant("ir", new IRBridge(interp).createIRObject());
        }
        if (annotations)
        {
            interp.getGlobalContext().defineConstant("annotations", new AnnotationBridge(interp).createAnnotationObject());
        }
    }

    private static void commitClass(ClassEntryModel classEntry, Consumer<String> out)
    {
        try
        {
            ClassFactory.computeFrames(classEntry.getClassFile());
        }
        catch (Exception e)
        {
            out.accept("Frame computation failed for " + classEntry.getClassName() + ": " + e.getMessage() + "\n");
        }
        classEntry.invalidateDecompilationCache();
        for (MethodEntryModel methodModel : classEntry.getMethods())
        {
            methodModel.invalidateIRCache();
        }
    }
}
