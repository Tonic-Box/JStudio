package com.tonic.ui.vm;

import com.tonic.live.value.ValueParser;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Takes a line typed into the VM console apart: a slash command or a call such as com.example.Utils.decode("abc", 3). */
public final class CommandParser
{

    private static final Pattern COMMAND = Pattern.compile("/(\\w+)(?:\\s+(.*))?");
    private static final Pattern CALL = Pattern.compile("([^(]+)\\.([^.(]+)\\((.*)\\)");

    private CommandParser()
    {
    }

    /**
     * Takes a line apart.
     *
     * @param line the line as typed
     * @return its parts, or what is wrong with it
     */
    public static ParseResult parse(String line)
    {
        String input = line.trim();
        Matcher command = COMMAND.matcher(input);
        if (command.matches())
        {
            return new ParseResult(Type.COMMAND, command.group(1).toLowerCase(Locale.ROOT), command.group(2), null, null, List.of());
        }
        Matcher call = CALL.matcher(input);
        if (call.matches() && !input.startsWith("/"))
        {
            return new ParseResult(Type.METHOD_CALL, null, null, call.group(1).trim().replace('.', '/'), call.group(2).trim(), ValueParser.split(call.group(3)));
        }
        return new ParseResult(Type.ERROR, null, null, null, null, List.of());
    }

    /** The kinds of line. */
    public enum Type
    {
        COMMAND,
        METHOD_CALL,
        ERROR
    }

    /** The parts of a line; those its kind does not have are null or empty. */
    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class ParseResult
    {

        private final Type type;
        private final String command;
        private final String commandArguments;
        private final String className;
        private final String methodName;
        private final List<String> arguments;
    }
}
