package com.tonic.cli.output;

import lombok.Getter;

import java.io.File;
import java.util.Locale;

/** A command-line output format and the file extension its result files use. */
@Getter
public enum OutputFormat
{
    TEXT("txt"),
    JSON("json"),
    CSV("csv");

    private final String extension;

    OutputFormat(String extension)
    {
        this.extension = extension;
    }

    /**
     * Picks the format a result file is named for.
     *
     * @param file the result file, or null for none
     * @return the format with the file's extension, or text
     */
    public static OutputFormat forFile(File file)
    {
        String name = file == null ? "" : file.getName().toLowerCase(Locale.ROOT);
        for (OutputFormat format : values())
        {
            if (name.endsWith("." + format.extension))
            {
                return format;
            }
        }
        return TEXT;
    }
}
