package com.tonic.ui.editor.source;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;

/** A Java source in which the middle of overlong runs of string literals has given way to a short stand-in, as an editor cannot lay out tens of millions of characters. Every line keeps its number, and the text stays valid Java. */
public final class LongLiterals
{

    private static final int LONG_RUN = 2_000;
    private static final int TOO_LONG_TOGETHER = 50_000;
    private static final int HEAD = 100;
    private static final int TAIL = 20;
    private static final String MARK = " characters hidden, no. ";
    private static final Pattern STAND_IN = Pattern.compile("<[0-9,]+" + MARK + "[0-9]+>");

    private final String source;
    private final List<int[]> runs = new ArrayList<>();
    private final Map<String, String> hidden = new HashMap<>();
    /**
     * -- GETTER --
     *  Gives the source to show.
     *
     * @return the source with its stand-ins
     */
    @Getter
    private final String shortened;

    /**
     * Shortens a source, unless its long runs of literals are few enough to show.
     *
     * @param source the source
     */
    public LongLiterals(String source)
    {
        this.source = source;
        findRuns();
        shortened = runs.stream().mapToInt(run -> run[1] - run[0]).sum() > TOO_LONG_TOGETHER ? shorten() : source;
    }

    String expand(String text)
    {
        return hidden.isEmpty() ? text : STAND_IN.matcher(text).replaceAll(found -> Matcher.quoteReplacement(hidden.getOrDefault(found.group(), found.group())));
    }

    String expandAll(String edited)
    {
        String expanded = expand(edited);
        int damaged = hidden.isEmpty() ? -1 : STAND_IN.matcher(edited).replaceAll("").indexOf(MARK);
        if (damaged >= 0)
        {
            throw new IllegalArgumentException("The note about hidden characters was edited inside a string. Undo that, or replace the whole string.");
        }
        return expanded;
    }

    private void findRuns()
    {
        int at = 0;
        while (at < source.length())
        {
            char c = source.charAt(at);
            if (c == '"')
            {
                at = findRun(at);
            }
            else if (c == '\'')
            {
                at = endOfLiteral(at);
            }
            else if (source.startsWith("//", at))
            {
                at = endOf("\n", at);
            }
            else if (source.startsWith("/*", at))
            {
                at = endOf("*/", at + 2);
            }
            else
            {
                at++;
            }
        }
    }

    private int endOf(String mark, int from)
    {
        int found = source.indexOf(mark, from);
        return found < 0 ? source.length() : found + mark.length();
    }

    private int findRun(int start)
    {
        int firstEnd = endOfLiteral(start);
        int last = start;
        int end = firstEnd;
        int next = nextLiteral(end);
        while (next >= 0)
        {
            last = next;
            end = endOfLiteral(next);
            next = nextLiteral(end);
        }
        if (end - start > LONG_RUN)
        {
            runs.add(new int[]{start, end, firstEnd, last});
        }
        return end;
    }

    private int nextLiteral(int from)
    {
        int at = from;
        while (at < source.length() && " \t,+".indexOf(source.charAt(at)) >= 0)
        {
            at++;
        }
        return at < source.length() && source.charAt(at) == '"' ? at : -1;
    }

    private int endOfLiteral(int start)
    {
        char quote = source.charAt(start);
        int at = start + 1;
        while (at < source.length() && source.charAt(at) != quote && source.charAt(at) != '\n')
        {
            at = endOfUnit(at);
        }
        return at < source.length() && source.charAt(at) == quote ? at + 1 : Math.min(at, source.length());
    }

    private int endOfUnit(int at)
    {
        if (source.charAt(at) != '\\')
        {
            return at + (Character.isHighSurrogate(source.charAt(at)) ? 2 : 1);
        }
        return at + (source.startsWith("u", at + 1) ? 6 : 2);
    }

    private String shorten()
    {
        StringBuilder text = new StringBuilder();
        int copied = 0;
        for (int[] run : runs)
        {
            int from = boundary(run[0] + 1, Math.min(run[0] + HEAD, run[2] - 1));
            int to = boundary(run[3] + 1, Math.max(run[1] - TAIL, run[3] + 1));
            String standIn = String.format(Locale.ROOT, "<%,d%s%d>", to - from, MARK, hidden.size() + 1);
            hidden.put(standIn, source.substring(from, to));
            text.append(source, copied, from).append(standIn);
            copied = to;
        }
        return text.append(source, copied, source.length()).toString();
    }

    private int boundary(int from, int wanted)
    {
        int at = from;
        while (at < wanted)
        {
            at = endOfUnit(at);
        }
        return at;
    }
}
