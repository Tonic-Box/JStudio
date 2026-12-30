package com.tonic.ui.editor.source;

import com.tonic.yabr.analysis.source.ast.SourceLocation;
import com.tonic.yabr.analysis.source.ast.decl.CompilationUnit;
import com.tonic.yabr.analysis.source.parser.JavaParser;
import com.tonic.yabr.analysis.source.parser.ParseErrorListener;
import com.tonic.yabr.analysis.source.parser.ParseException;
import com.tonic.yabr.analysis.source.recompile.ClassRecompiler;
import com.tonic.yabr.analysis.source.recompile.RecompileResult;
import com.tonic.yabr.analysis.verifier.VerificationError;
import com.tonic.yabr.analysis.verifier.VerificationErrorType;
import com.tonic.yabr.analysis.verifier.Verifier;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Parses edited Java source and compiles it into copies of the class it was written from and of the classes declared inside it, verifying what it compiled. */
public class SourceCompiler
{

    /**
     * Recompiles every method of the source.
     *
     * @param source the edited source
     * @param originalClass the class the source was decompiled from
     * @param classPool the pool used to resolve types
     * @return the result, carrying parse, lowering or verify errors on failure
     */
    public CompilationResult compile(String source, ClassFile originalClass, ClassPool classPool)
    {
        return compile(source, originalClass, classPool, (Map<String, Set<String>>) null);
    }

    /**
     * Recompiles the source, compiling again only the changed methods of its primary type.
     *
     * @param source the edited source
     * @param originalClass the class the source was decompiled from
     * @param classPool the pool used to resolve types; the compiled copies replace the originals in it only on success
     * @param changedMethods the name plus descriptor keys of the methods to compile again, or null for all
     * @return the result, carrying parse, lowering or verify errors on failure and any method warnings on success
     */
    public CompilationResult compile(String source, ClassFile originalClass, ClassPool classPool, Set<String> changedMethods)
    {
        return compile(source, originalClass, classPool, changedMethods != null ? Map.of(originalClass.getClassName(), changedMethods) : null);
    }

    /**
     * Recompiles the source, compiling again only the changed methods and what the source adds; a compiled method that fails verification fails the whole compile.
     *
     * @param source the edited source
     * @param originalClass the class the source was decompiled from
     * @param classPool the pool used to resolve types; the compiled copies replace the originals in it only on success
     * @param changedMethods the name plus descriptor keys of the methods to compile again by the internal name of their class, or null for all
     * @return the result, carrying parse, lowering or verify errors on failure and any method warnings on success
     */
    public CompilationResult compile(String source, ClassFile originalClass, ClassPool classPool, Map<String, Set<String>> changedMethods)
    {
        long startTime = System.currentTimeMillis();
        List<CompilationError> errors = new ArrayList<>();

        ParseErrorListener.CollectingErrorListener listener = ParseErrorListener.collecting();
        CompilationUnit unit = null;
        try
        {
            unit = JavaParser.withErrorListener(listener).parse(source);
        }
        catch (ParseException e)
        {
            errors.add(createErrorFromException(e, source));
        }
        catch (Exception e)
        {
            errors.add(CompilationError.error(1, 1, 0, 1, "Parse error: " + e.getMessage()));
        }
        if (listener.hasErrors())
        {
            errors.clear();
            collectParseErrors(listener, source, errors);
        }
        if (!errors.isEmpty())
        {
            return CompilationResult.failure(errors, source, elapsed(startTime));
        }

        ClassPool pool = classPool != null ? classPool : new ClassPool();
        try
        {
            Map<String, byte[]> originals = originals(originalClass, pool);
            ClassPool copies = pool.overlay();
            originals.values().forEach(copies::loadClass);
            SourceMembers members = SourceMembers.of(unit, copies, originalClass.getClassName());

            ClassRecompiler recompiler = new ClassRecompiler(copies.get(originalClass.getClassName())).editMembers();
            if (changedMethods != null)
            {
                recompiler.only((owner, member) -> changedMethods.getOrDefault(owner, Set.of()).contains(member));
            }
            Map<String, RecompileResult> results = new HashMap<>();
            collect(originalClass.getClassName(), recompiler.recompile(unit), results);

            for (Map.Entry<String, RecompileResult> entry : results.entrySet())
            {
                report(entry.getKey(), entry.getValue(), pool.get(entry.getKey()), errors);
            }
            List<ClassFile> nested = new ArrayList<>();
            for (ClassFile copy : copies.getClasses())
            {
                boolean primary = copy.getClassName().equals(originalClass.getClassName());
                if (primary || !Arrays.equals(copy.write(), originals.get(copy.getClassName())))
                {
                    verify(copy, primary ? originalClass : pool.get(copy.getClassName()), results.get(copy.getClassName()), members, errors);
                    if (!primary)
                    {
                        nested.add(copy);
                    }
                }
            }
            if (errors.stream().anyMatch(CompilationError::isError))
            {
                return CompilationResult.failure(errors, source, elapsed(startTime));
            }
            ClassFile compiled = copies.get(originalClass.getClassName());
            pool.put(compiled);
            nested.forEach(pool::put);
            return CompilationResult.builder()
                    .success(true)
                    .compiledClass(compiled)
                    .nestedClasses(nested)
                    .sourceCode(source)
                    .errors(errors)
                    .compilationTimeMs(elapsed(startTime))
                    .build();
        }
        catch (Exception e)
        {
            errors.add(CompilationError.error(1, 1, 0, 1, "Compilation error: " + e.getMessage()));
            return CompilationResult.failure(errors, source, elapsed(startTime));
        }
    }

    /** Writes a class and the classes declared inside it, at any depth, by internal name. */
    private static Map<String, byte[]> originals(ClassFile primary, ClassPool pool) throws IOException
    {
        Map<String, byte[]> originals = new HashMap<>();
        Deque<ClassFile> pending = new ArrayDeque<>();
        pending.add(primary);
        while (!pending.isEmpty())
        {
            ClassFile file = pending.remove();
            if (originals.putIfAbsent(file.getClassName(), file.write()) != null)
            {
                continue;
            }
            for (String name : file.getNestedClassNames())
            {
                ClassFile nested = name.startsWith(primary.getClassName() + '$') ? pool.get(name) : null;
                if (nested != null)
                {
                    pending.add(nested);
                }
            }
        }
        return originals;
    }

    private static void collect(String className, RecompileResult result, Map<String, RecompileResult> results)
    {
        results.put(className, result);
        result.getNested().forEach((name, nested) -> collect(name, nested, results));
    }

    /** Reports what could not be compiled: a warning where the class keeps the code it has, an error where it has none. */
    private static void report(String className, RecompileResult result, ClassFile original, List<CompilationError> errors)
    {
        for (String member : result.getUnmatched())
        {
            errors.add(CompilationError.error(1, 1, 0, 1, "The project has no class file for '" + member + "'"));
        }
        for (RecompileResult.Failure failure : result.getFailures())
        {
            String detail = failure.getCause().getMessage() != null ? failure.getCause().getMessage() : failure.getCause().toString();
            int line = lineOf(failure.getLocation());
            errors.add(has(original, failure.getMember())
                    ? CompilationError.warning(line, 1, 0, 1, "Could not recompile '" + failure.getMember() + "' (kept original): " + detail)
                    : CompilationError.error(line, 1, 0, 1, "Could not compile '" + failure.getMember() + "' of " + className + ": " + detail));
        }
    }

    /** Reports the faults of a compiled class, except those in code the original has as well. What cannot be checked for want of a class is a warning. */
    private static void verify(ClassFile compiled, ClassFile original, RecompileResult result, SourceMembers members, List<CompilationError> errors)
    {
        for (VerificationError fault : new Verifier().verify(compiled).getErrors())
        {
            String member = fault.getMethodName();
            boolean ofOriginal = member != null ? has(original, member) && !(result != null && result.getCompiled().contains(member))
                    : original != null && new Verifier().verify(original).getErrors().stream().anyMatch(old -> old.format().equals(fault.format()));
            if (!ofOriginal)
            {
                SourceMembers.Member declared = members.of(compiled.getClassName()).get(member);
                int line = declared != null ? declared.getLine() : 1;
                String place = member != null ? " in " + member : "";
                errors.add(fault.getType() == VerificationErrorType.CLASS_NOT_FOUND
                        ? CompilationError.warning(line, 1, 0, 1, "Could not verify the code" + place + ": " + fault.getMessage())
                        : CompilationError.error(line, 1, 0, 1, "Verification failed" + place + ": " + fault.getMessage()));
            }
        }
    }

    private static boolean has(ClassFile original, String member)
    {
        return original != null && original.getMethods().stream().anyMatch(method -> member.equals(method.getName() + method.getDesc()));
    }

    private static int lineOf(SourceLocation location)
    {
        return location != null && location.hasLineNumber() ? location.lineNumber() : 1;
    }

    /**
     * Parses the source without compiling it.
     *
     * @param source the edited source
     * @return the parse errors, empty when it parses cleanly
     */
    public List<CompilationError> parseOnly(String source)
    {
        List<CompilationError> errors = new ArrayList<>();

        ParseErrorListener.CollectingErrorListener listener = ParseErrorListener.collecting();
        JavaParser parser = JavaParser.withErrorListener(listener);

        Exception failure = null;
        try
        {
            parser.parse(source);
        }
        catch (Exception e)
        {
            failure = e;
        }

        collectParseErrors(listener, source, errors);
        if (errors.isEmpty() && failure instanceof ParseException)
        {
            errors.add(createErrorFromException((ParseException) failure, source));
        }
        else if (errors.isEmpty() && failure != null)
        {
            errors.add(CompilationError.error(1, 1, 0, 1, "Parse error: " + failure.getMessage()));
        }
        return errors;
    }

    private void collectParseErrors(ParseErrorListener.CollectingErrorListener listener, String source, List<CompilationError> errors)
    {
        for (ParseException pe : listener.getErrors())
        {
            errors.add(createErrorFromException(pe, source));
        }
    }

    private CompilationError createErrorFromException(ParseException e, String source)
    {
        int line = e.getLine();
        int column = e.getColumn();
        int offset = calculateOffset(source, line, column);
        int length = calculateErrorLength(source, line, column);
        return CompilationError.error(line, column, offset, length, e.getMessage());
    }

    private int calculateOffset(String source, int line, int column)
    {
        if (line <= 0 || column <= 0)
        {
            return 0;
        }

        String[] lines = source.split("\n", -1);
        int offset = 0;

        for (int i = 0; i < line - 1 && i < lines.length; i++)
        {
            offset += lines[i].length() + 1;
        }

        if (line - 1 < lines.length)
        {
            offset += Math.min(column - 1, lines[line - 1].length());
        }

        return offset;
    }

    private int calculateErrorLength(String source, int line, int column)
    {
        if (line <= 0)
        {
            return 1;
        }

        String[] lines = source.split("\n", -1);
        if (line - 1 >= lines.length)
        {
            return 1;
        }

        String errorLine = lines[line - 1];
        int startCol = Math.max(0, column - 1);

        if (startCol >= errorLine.length())
        {
            return 1;
        }

        int endCol = startCol;
        while (endCol < errorLine.length() && !Character.isWhitespace(errorLine.charAt(endCol)))
        {
            endCol++;
        }

        return Math.max(1, endCol - startCol);
    }

    private long elapsed(long startTime)
    {
        return System.currentTimeMillis() - startTime;
    }
}
