package com.tonic.ui.live.trace;

import com.tonic.live.protocol.CallEnd;
import com.tonic.model.MemberName;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.trace.TracedCall;
import com.tonic.util.DescriptorParser;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Describes traced calls under the names of the project. */
final class CallText
{

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault());
    private static final double NANOS_IN_MILLISECOND = 1_000_000;

    private final LiveNames names;

    CallText(LiveNames names)
    {
        this.names = names;
    }

    static String timeOf(TracedCall call)
    {
        return TIME.format(Instant.ofEpochMilli(call.getStart().getTime()));
    }

    static String millisecondsOf(TracedCall call)
    {
        return call.getEnd() == null ? "" : String.format(Locale.ROOT, "%.3f", call.getEnd().getNanos() / NANOS_IN_MILLISECOND);
    }

    MemberName memberOf(TracedCall call)
    {
        return names.toProject().memberAfter(call.getMethod());
    }

    String methodOf(TracedCall call)
    {
        MemberName method = memberOf(call);
        return DescriptorParser.extractSimpleName(method.getOwner()) + "." + method.getName();
    }

    String argumentsOf(TracedCall call)
    {
        return String.join(", ", argumentList(call));
    }

    private List<String> argumentList(TracedCall call)
    {
        return call.getStart().getArguments().stream().map(names::valueInProject).collect(Collectors.toList());
    }

    /** Describes how a call ended; it is empty while the call goes on and for a method that returns nothing. */
    String resultOf(TracedCall call)
    {
        CallEnd end = call.getEnd();
        if (end == null)
        {
            return "";
        }
        if (!end.getThrown().isEmpty())
        {
            return describeThrown(end, DescriptorParser.extractSimpleName(classThrown(end)));
        }
        return call.getStart().getDescriptor().endsWith(")V") ? "" : names.valueInProject(end.getValue());
    }

    private String classThrown(CallEnd end)
    {
        return names.toProject().classAfter(end.getThrown().replace('.', '/'));
    }

    private static String describeThrown(CallEnd end, String type)
    {
        return "threw " + type + (end.getValue().isEmpty() ? "" : ": " + end.getValue());
    }

    boolean contains(TracedCall call, String text)
    {
        return String.join("\n", call.getStart().getThread(), methodOf(call), argumentsOf(call), resultOf(call)).toLowerCase(Locale.ROOT).contains(text);
    }

    String describe(TracedCall call)
    {
        MemberName method = memberOf(call);
        StringBuilder text = new StringBuilder(method.getOwner().replace('/', '.')).append('.').append(method.getName()).append('(').append(DescriptorParser.formatMethodParams(method.getDescriptor())).append(")\n");
        List<String> arguments = argumentList(call);
        for (int i = 0; i < arguments.size(); i++)
        {
            text.append("Argument ").append(i + 1).append(": ").append(arguments.get(i)).append('\n');
        }
        return text.append("Result: ").append(describeEnd(call)).toString();
    }

    private String describeEnd(TracedCall call)
    {
        if (call.getEnd() == null)
        {
            return "none yet";
        }
        return call.getEnd().getThrown().isEmpty() ? resultOf(call) : describeThrown(call.getEnd(), classThrown(call.getEnd()).replace('/', '.'));
    }
}
