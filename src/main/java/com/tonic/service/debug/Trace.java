package com.tonic.service.debug;

import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.service.live.LiveNames;
import com.tonic.yabr.analysis.CodePrinter;
import com.tonic.yabr.analysis.DisassemblyOptions;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.util.VisibleText;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The instructions a program ran while it was recorded. */
public final class Trace
{
    /** The most steps one recording holds. */
    public static final int MOST_STEPS = 100_000;
    private static final Pattern INSTRUCTION = Pattern.compile("(?m)^\\s*(\\d+):\\s+(.*)$");

    private final LiveNames names;
    private final List<Step> steps = new ArrayList<>();

    Trace(LiveNames names)
    {
        this.names = names;
    }

    /** One instruction that was about to run. */
    private static final class Step
    {
        private final CodePlace place;
        private final int depth;
        private final List<String> operands;

        private Step(CodePlace place, int depth, List<String> operands)
        {
            this.place = place;
            this.depth = depth;
            this.operands = operands;
        }
    }

    synchronized void add(CodePlace place, int depth, List<String> operands)
    {
        steps.add(new Step(place, depth, operands));
    }

    synchronized boolean isFull()
    {
        return steps.size() >= MOST_STEPS;
    }

    /**
     * Counts what was recorded so far.
     *
     * @return the number of steps
     */
    public synchronized int getLength()
    {
        return steps.size();
    }

    private synchronized List<Step> copySteps()
    {
        return List.copyOf(steps);
    }

    /**
     * Writes what was recorded so far, one line for each instruction, under the names the project has now.
     *
     * @return the number of the step, the depth of the call stack, the method, the instruction and the operand stack before it ran
     */
    public String write()
    {
        Map<MemberName, Map<Integer, String>> listings = new HashMap<>();
        StringBuilder text = new StringBuilder();
        int number = 0;
        for (Step step : copySteps())
        {
            number++;
            CodePlace place = step.place.after(names.toProject());
            MemberName method = place.getMethod();
            String instruction = listings.computeIfAbsent(method, this::listingOf).getOrDefault(place.getOffset(), "?");
            text.append(number).append('\t').append(step.depth).append('\t').append(VisibleText.of(method.getOwner().replace('/', '.') + '.' + method.getName() + method.getDescriptor()));
            text.append('\t').append(place.getOffset()).append(": ").append(instruction);
            if (!step.operands.isEmpty())
            {
                text.append('\t').append(VisibleText.of(String.join(", ", step.operands)));
            }
            text.append('\n');
        }
        return text.toString();
    }

    private Map<Integer, String> listingOf(MemberName name)
    {
        ClassFile owner = names.getProject().getClassPool().get(name.getOwner());
        Map<Integer, String> listing = new HashMap<>();
        if (owner == null)
        {
            return listing;
        }
        for (MethodEntry method : owner.getMethods())
        {
            if (method.getName().equals(name.getName()) && method.getDesc().equals(name.getDescriptor()) && method.getCodeAttribute() != null)
            {
                Matcher lines = INSTRUCTION.matcher(CodePrinter.prettyPrintCode(method.getCodeAttribute(), DisassemblyOptions.terse()));
                while (lines.find())
                {
                    listing.put(Integer.parseInt(lines.group(1)), lines.group(2).trim());
                }
            }
        }
        return listing;
    }
}
