package com.tonic.service.recording;

import com.tonic.model.MemberName;
import com.tonic.util.DescriptorParser;

import java.time.Duration;

/** Writes the numbers, times and names of a recording as people read them. */
public final class JfrFormat
{

    private JfrFormat()
    {
    }

    /**
     * Writes a number of bytes in the unit that fits.
     *
     * @param b the bytes
     * @return the text, such as 1.5 MB
     */
    public static String bytes(double b)
    {
        if (b < 1024)
        {
            return (long) b + " B";
        }
        double kb = b / 1024.0;
        if (kb < 1024)
        {
            return String.format("%.0f KB", kb);
        }
        double mb = kb / 1024.0;
        return mb < 1024 ? String.format("%.1f MB", mb) : String.format("%.2f GB", mb / 1024.0);
    }

    /**
     * Writes a whole number.
     *
     * @param n the number
     * @return the text, such as 12,345
     */
    public static String count(double n)
    {
        return String.format("%,d", (long) n);
    }

    /**
     * Writes a number of samples.
     *
     * @param n the number
     * @return the text, such as 12 samples
     */
    public static String samples(long n)
    {
        return String.format("%,d sample%s", n, n == 1 ? "" : "s");
    }

    /**
     * Names a method with its class but without the package.
     *
     * @param method the method
     * @return the name, such as Bar.doWork
     */
    public static String method(MemberName method)
    {
        return method.getOwner().isEmpty() ? method.getName() : DescriptorParser.extractSimpleName(method.getOwner()) + "." + method.getName();
    }

    /**
     * Writes a time in milliseconds.
     *
     * @param nanos the nanoseconds
     * @return the text, such as 1.5 ms
     */
    public static String millisFromNanos(double nanos)
    {
        return String.format("%,.1f ms", nanos / 1_000_000.0);
    }

    /**
     * Writes how long something took.
     *
     * @param d the time
     * @return the text, such as 5.67s or 2m 05s
     */
    public static String durationSec(Duration d)
    {
        double s = d.toMillis() / 1000.0;
        if (s < 60)
        {
            return String.format("%.2fs", s);
        }
        long mins = (long) (s / 60);
        return String.format("%dm %02.0fs", mins, s - mins * 60);
    }
}
