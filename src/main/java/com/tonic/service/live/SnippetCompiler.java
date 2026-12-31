package com.tonic.service.live;

import lombok.Getter;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Compiles a Java snippet in memory with javac, wrapped as a static run method of a fresh default-package class, against a supplied application classpath. */
public final class SnippetCompiler
{

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

    /** Supplies application class bytes (the attached JVM's pulled classes) to the compiler. */
    public interface Classpath
    {
        /**
         * Lists the classes directly in a package.
         *
         * @param packageName the dot-separated package name; empty for the default package
         * @return the binary names of the package's classes
         */
        Set<String> classesInPackage(String packageName);

        /**
         * Returns a class's bytes; called lazily, only for classes javac reads.
         *
         * @param binaryName the class's dot-separated binary name
         * @return the class bytes, or null if unknown
         */
        byte[] classBytes(String binaryName);

        /**
         * Lists every known class, used to auto-import classes referenced by simple name.
         *
         * @return the dot-separated binary names of all known classes
         */
        Set<String> allClassNames();
    }

    /** Outcome of a compile: the classes to ship (on success) and any compiler messages (snippet-relative). */
    @Getter
    public static final class Result
    {
        private final boolean success;
        /**
         * -- GETTER --
         * Compiled classes by binary name (wrapper + nested); empty on failure.
         */
        private final Map<String, byte[]> classes;
        /**
         * -- GETTER --
         * Binary name of the wrapper class whose run method is invoked.
         */
        private final String mainBinaryName;
        /**
         * -- GETTER --
         * Formatted compiler diagnostics (errors/warnings), with body line numbers relative to the snippet.
         */
        private final List<String> messages;

        private Result(boolean success, Map<String, byte[]> classes, String mainBinaryName, List<String> messages)
        {
            this.success = success;
            this.classes = classes;
            this.mainBinaryName = mainBinaryName;
            this.messages = messages;
        }

    }

    private final Classpath classpath;
    private final int targetRelease;
    private int counter;

    /**
     * Creates a compiler for one classpath and target release.
     *
     * @param classpath supplies the application classes snippets compile against
     * @param targetRelease the Java feature version to compile for so an older target JVM can define the result; 0 for the running JDK's default
     */
    public SnippetCompiler(Classpath classpath, int targetRelease)
    {
        this.classpath = classpath;
        this.targetRelease = targetRelease;
    }

    /**
     * Compiles a snippet of statements, optionally preceded by import lines.
     *
     * @param snippet the snippet source
     * @return the compiled classes and snippet-relative messages; unsuccessful if no system compiler exists or compilation fails
     */
    public synchronized Result compile(String snippet)
    {
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null)
        {
            return new Result(false, Map.of(), null, List.of("No system Java compiler is available (JStudio must run on a JDK, not a JRE)."));
        }

        String binaryName = "Scratch_" + (++counter);
        Wrapped wrapped = wrap(snippet, binaryName);

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        StandardJavaFileManager standard = javac.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8);
        Map<String, byte[]> outputs = new LinkedHashMap<>();
        try (PoolFileManager fileManager = new PoolFileManager(standard, classpath, outputs))
        {
            JavaFileObject source = new SourceObject(binaryName, wrapped.source);
            boolean ok = javac.getTask(null, fileManager, diagnostics, compilerOptions(), null, List.of(source)).call();
            List<String> messages = formatDiagnostics(diagnostics, wrapped.linesBefore);
            if (!ok || !outputs.containsKey(binaryName))
            {
                return new Result(false, Map.of(), null, messages);
            }
            return new Result(true, outputs, binaryName, messages);
        }
        catch (IOException e)
        {
            return new Result(false, Map.of(), null, List.of("Compile failed: " + e.getMessage()));
        }
    }

    private List<String> compilerOptions()
    {
        List<String> options = new ArrayList<>();
        options.add("-proc:none");
        int jdkFeature = Runtime.version().feature();
        if (targetRelease >= 8 && targetRelease < jdkFeature)
        {
            options.add("--release");
            options.add(String.valueOf(targetRelease));
        }
        return options;
    }

    /** Puts the statements into a method. The lines before the first statement stay where they are, and one line comes between the two. */
    private Wrapped wrap(String snippet, String simpleName)
    {
        List<String> lines = Arrays.asList(snippet.split("\n", -1));
        List<String> imports = new ArrayList<>();
        int firstStatement = 0;
        boolean inComment = false;
        for (String line : lines)
        {
            String text = line.trim();
            boolean opensComment = text.startsWith("/*");
            boolean isImport = !inComment && text.startsWith("import ");
            if (!inComment && !opensComment && !isImport && !text.isEmpty() && !text.startsWith("//"))
            {
                break;
            }
            if (isImport)
            {
                imports.add(text);
            }
            inComment = (inComment || opensComment) && !text.endsWith("*/");
            firstStatement++;
        }

        String before = lines.subList(0, firstStatement).stream().map(line -> line + "\n").collect(Collectors.joining());
        String statements = String.join("\n", lines.subList(firstStatement, lines.size()));
        String source = before + String.join("", autoImports(statements, imports)) + "public final class " + simpleName + " { public static Object run() throws Throwable { if (true) {\n" + statements + "\n} return Boolean.TRUE; } }\n";
        return new Wrapped(source, firstStatement);
    }

    private List<String> autoImports(String body, List<String> userImports)
    {
        Map<String, List<String>> simpleToBinaries = simpleNameIndex();
        Set<String> userImported = new HashSet<>();
        for (String imp : userImports)
        {
            String spec = imp.replace("import", "").replace("static", "").replace(";", "").trim();
            int dot = spec.lastIndexOf('.');
            userImported.add(dot >= 0 ? spec.substring(dot + 1) : spec);
        }

        List<String> result = new ArrayList<>();
        Set<String> handled = new HashSet<>();
        Matcher m = IDENTIFIER.matcher(body);
        while (m.find())
        {
            String token = m.group();
            if (!handled.add(token) || userImported.contains(token))
            {
                continue;
            }
            List<String> binaries = simpleToBinaries.get(token);
            if (binaries == null || binaries.size() != 1)
            {
                continue;
            }
            String binary = binaries.get(0);
            int dot = binary.lastIndexOf('.');
            if (dot < 0 || binary.indexOf('$') >= 0 || "java.lang".equals(binary.substring(0, dot)))
            {
                continue;
            }
            result.add("import " + binary + ";");
        }
        return result;
    }

    private Map<String, List<String>> simpleNameIndex()
    {
        Map<String, List<String>> index = new HashMap<>();
        for (String binary : classpath.allClassNames())
        {
            int dot = binary.lastIndexOf('.');
            String simple = dot >= 0 ? binary.substring(dot + 1) : binary;
            index.computeIfAbsent(simple, k -> new ArrayList<>()).add(binary);
        }
        return index;
    }

    private static List<String> formatDiagnostics(DiagnosticCollector<JavaFileObject> diagnostics, int linesBefore)
    {
        List<String> messages = new ArrayList<>();
        for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics())
        {
            String text = d.getMessage(Locale.ROOT);
            long line = d.getLineNumber();
            String prefix = d.getKind() + ": ";
            if (line >= 1)
            {
                prefix += "line " + (line <= linesBefore ? line : line - 1) + ": ";
            }
            messages.add(prefix + text);
        }
        return messages;
    }

    private static final class Wrapped
    {
        final String source;
        /** How many lines of the snippet come before its first statement. */
        final int linesBefore;

        Wrapped(String source, int linesBefore)
        {
            this.source = source;
            this.linesBefore = linesBefore;
        }
    }

    private static final class PoolFileManager extends ForwardingJavaFileManager<StandardJavaFileManager>
    {
        private final Classpath classpath;
        private final Map<String, byte[]> outputs;

        PoolFileManager(StandardJavaFileManager delegate, Classpath classpath, Map<String, byte[]> outputs)
        {
            super(delegate);
            this.classpath = classpath;
            this.outputs = outputs;
        }

        @Override
        public Iterable<JavaFileObject> list(Location location, String packageName, Set<JavaFileObject.Kind> kinds, boolean recurse) throws IOException
        {
            if (location == StandardLocation.CLASS_PATH && kinds.contains(JavaFileObject.Kind.CLASS))
            {
                List<JavaFileObject> result = new ArrayList<>();
                for (String binaryName : classpath.classesInPackage(packageName))
                {
                    result.add(new InputClass(binaryName, classpath));
                }
                return result;
            }
            return super.list(location, packageName, kinds, recurse);
        }

        @Override
        public String inferBinaryName(Location location, JavaFileObject file)
        {
            if (file instanceof InputClass)
            {
                return ((InputClass) file).binaryName;
            }
            return super.inferBinaryName(location, file);
        }

        @Override
        public JavaFileObject getJavaFileForOutput(Location location, String className, JavaFileObject.Kind kind, FileObject sibling)
        {
            return new OutputClass(className, outputs);
        }
    }

    private static final class InputClass extends SimpleJavaFileObject
    {
        private final String binaryName;
        private final Classpath classpath;

        InputClass(String binaryName, Classpath classpath)
        {
            super(URI.create("pool:///" + binaryName.replace('.', '/') + ".class"), Kind.CLASS);
            this.binaryName = binaryName;
            this.classpath = classpath;
        }

        @Override
        public InputStream openInputStream() throws IOException
        {
            byte[] bytes = classpath.classBytes(binaryName);
            if (bytes == null)
            {
                throw new IOException("class bytes unavailable: " + binaryName);
            }
            return new ByteArrayInputStream(bytes);
        }
    }

    private static final class OutputClass extends SimpleJavaFileObject
    {
        private final String className;
        private final Map<String, byte[]> outputs;

        OutputClass(String className, Map<String, byte[]> outputs)
        {
            super(URI.create("out:///" + className.replace('.', '/') + ".class"), Kind.CLASS);
            this.className = className;
            this.outputs = outputs;
        }

        @Override
        public OutputStream openOutputStream()
        {
            return new ByteArrayOutputStream()
            {
                @Override
                public void close()
                {
                    outputs.put(className, toByteArray());
                }
            };
        }
    }

    private static final class SourceObject extends SimpleJavaFileObject
    {
        private final String code;

        SourceObject(String binaryName, String code)
        {
            super(URI.create("string:///" + binaryName.replace('.', '/') + ".java"), Kind.SOURCE);
            this.code = code;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors)
        {
            return code;
        }
    }
}
