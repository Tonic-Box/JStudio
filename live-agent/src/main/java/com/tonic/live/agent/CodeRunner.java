package com.tonic.live.agent;

import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.CodeResult;
import com.tonic.live.protocol.Frame;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import com.tonic.live.value.TypeNames;
import com.tonic.live.value.ValueParser;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Runs the target's static methods and code that was sent, each on a thread of its own, so that none holds up the connection. */
final class CodeRunner
{

    private static final String OWN_CALL = "at " + CodeRunner.class.getName() + ".";
    private static final Pattern REFLECTION = Pattern.compile("\\bat (java\\.base/)?(jdk\\.internal\\.reflect|java\\.lang\\.reflect)\\.");
    private static final int LONGEST_RESULT = 100_000;

    private final LoadedClasses classes;
    private final BiConsumer<Frame, RequestHandler> answers;
    private final Map<Integer, Thread> running = new ConcurrentHashMap<>();

    CodeRunner(LoadedClasses classes, BiConsumer<Frame, RequestHandler> answers)
    {
        this.classes = classes;
        this.answers = answers;
    }

    void start(Frame request)
    {
        RequestHandler handler = request.getType() == LiveProtocol.MSG_EVAL ? this::evaluate : this::invoke;
        Thread thread = new Thread(() ->
        {
            answers.accept(request, handler);
            running.remove(request.getId());
        }, "jstudio-code-" + request.getId());
        thread.setDaemon(true);
        running.put(request.getId(), thread);
        thread.start();
    }

    void interrupt(int id)
    {
        Thread thread = running.get(id);
        if (thread != null)
        {
            thread.interrupt();
        }
    }

    void close()
    {
        running.values().forEach(Thread::interrupt);
    }

    private void evaluate(WireReader request, WireWriter reply) throws Exception
    {
        Map<String, byte[]> files = request.list(ClassBytes::read).stream().collect(Collectors.toMap(ClassBytes::getInternalName, ClassBytes::getBytes));
        String main = request.string();
        ClassLoader loader = new SnippetLoader(loaderOf(request.string()), files);
        Thread.currentThread().setContextClassLoader(loader);
        run(loader.loadClass(main).getDeclaredMethod("run"), new Object[0]).write(reply);
    }

    private ClassLoader loaderOf(String contextClass)
    {
        try
        {
            ClassLoader loader = contextClass.isEmpty() ? null : classes.find(contextClass).getClassLoader();
            return loader == null ? ClassLoader.getSystemClassLoader() : loader;
        }
        catch (RequestException e)
        {
            return ClassLoader.getSystemClassLoader();
        }
    }

    private void invoke(WireReader request, WireWriter reply) throws Exception
    {
        Class<?> type = classes.find(request.string());
        String name = request.string();
        String descriptor = request.string();
        List<String> arguments = request.list(WireReader::string);
        Method method = Arrays.stream(type.getDeclaredMethods()).filter(each -> Modifier.isStatic(each.getModifiers()) && each.getName().equals(name) && TypeNames.descriptorOf(each).equals(descriptor)).findFirst()
                .orElseThrow(() -> new RequestException(type.getName() + " has no static method " + name + descriptor));
        Class<?>[] types = method.getParameterTypes();
        if (types.length != arguments.size())
        {
            throw new RequestException(name + " needs " + types.length + " arguments, not " + arguments.size());
        }
        Object[] values = new Object[types.length];
        for (int i = 0; i < values.length; i++)
        {
            values[i] = Values.parse(arguments.get(i), types[i]);
        }
        run(method, values).write(reply);
    }

    private static CodeResult run(Method method, Object[] arguments)
    {
        method.setAccessible(true);
        ThreadOutput.Capture output = ThreadOutput.capture();
        try
        {
            Object result = method.invoke(null, arguments);
            String text = method.getReturnType() == void.class ? "(void)" : describe(result);
            return new CodeResult(output.end(), true, text);
        }
        catch (InvocationTargetException e)
        {
            return new CodeResult(output.end(), false, stackTrace(e.getCause()));
        }
        catch (Throwable e)
        {
            return new CodeResult(output.end(), false, stackTrace(e));
        }
    }

    private static String describe(Object result)
    {
        boolean literal = result == null || Values.isValue(result) || result.getClass().isArray();
        return literal ? ValueParser.describe(result, LONGEST_RESULT) : result.toString();
    }

    /** Writes a stack trace without the calls by which the agent got to the code. */
    private static String stackTrace(Throwable failure)
    {
        StringWriter text = new StringWriter();
        failure.printStackTrace(new PrintWriter(text, true));
        List<String> lines = new ArrayList<>(text.toString().lines().collect(Collectors.toList()));
        int end = IntStream.range(0, lines.size()).filter(i -> lines.get(i).contains(OWN_CALL)).findFirst().orElse(-1);
        if (end > 0)
        {
            int start = end;
            while (start > 0 && REFLECTION.matcher(lines.get(start - 1)).find())
            {
                start--;
            }
            while (end < lines.size() && lines.get(end).startsWith("\tat "))
            {
                end++;
            }
            lines.subList(start, end).clear();
        }
        return String.join("\n", lines);
    }
}
