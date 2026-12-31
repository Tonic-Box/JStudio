package com.tonic.cli.output;

import com.tonic.service.LogLevel;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** The log of a headless run, on standard error so that standard output holds nothing but a command's result. */
public final class ErrorLog
{

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private ErrorLog()
    {
    }

    /**
     * Writes one line with the time and level.
     *
     * @param level the severity
     * @param message the text
     */
    public static void write(LogLevel level, String message)
    {
        System.err.println("[" + LocalTime.now().format(TIME) + "] [" + level + "] " + message);
    }
}
