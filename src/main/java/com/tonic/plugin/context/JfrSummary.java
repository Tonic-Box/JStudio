package com.tonic.plugin.context;

import com.tonic.service.recording.JfrRecording;
import com.tonic.service.recording.MethodSamples;
import com.tonic.service.recording.Profile;
import com.tonic.service.recording.Tally;
import com.tonic.service.recording.JfrFormat;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Puts a Flight Recorder recording into a few lines of text. */
final class JfrSummary
{

    private static final int LONGEST_LIST = 15;

    private JfrSummary()
    {
    }

    static String describe(JfrRecording recording)
    {
        StringBuilder text = new StringBuilder("Recorded ").append(JfrFormat.durationSec(recording.getDuration())).append(", ").append(recording.getEventCount()).append(" events\n");
        append(text, "CPU samples: " + recording.getCpu().getWeight() + ", by method", recording.getHotMethods().stream().filter(method -> method.getSelf() > 0).collect(Collectors.toList()), JfrSummary::describe);
        append(text, "Allocated: about " + JfrFormat.bytes(recording.getAllocations().getWeight()) + ", by type", recording.getAllocations().getTallies(), tally -> JfrFormat.bytes(tally.getWeight()) + "  " + tally.getName());
        appendWaits(text, "Waiting for locks other threads held", recording.getContention());
        appendWaits(text, "Waiting for something to happen, such as work to do", recording.getWaiting());
        append(text, "Exceptions and errors created: " + recording.getThrowables().stream().mapToLong(Tally::getCount).sum(), recording.getThrowables(), tally -> tally.getCount() + "  " + tally.getName());
        return text.toString();
    }

    private static String describe(MethodSamples samples)
    {
        return samples.getSelf() + "  " + samples.getMethod().getOwner().replace('/', '.') + "." + samples.getMethod().getName() + samples.getMethod().getDescriptor();
    }

    private static void appendWaits(StringBuilder text, String title, Profile waits)
    {
        append(text, title + ": " + JfrFormat.millisFromNanos(waits.getWeight()) + ", by class", waits.getTallies(), tally -> JfrFormat.millisFromNanos(tally.getWeight()) + " in " + tally.getCount() + "  " + tally.getName());
    }

    private static <T> void append(StringBuilder text, String title, List<T> items, Function<T, String> line)
    {
        if (items.isEmpty())
        {
            return;
        }
        text.append('\n').append(title).append('\n');
        items.stream().limit(LONGEST_LIST).forEach(item -> text.append("  ").append(line.apply(item)).append('\n'));
        if (items.size() > LONGEST_LIST)
        {
            text.append("  ... and ").append(items.size() - LONGEST_LIST).append(" more\n");
        }
    }
}
