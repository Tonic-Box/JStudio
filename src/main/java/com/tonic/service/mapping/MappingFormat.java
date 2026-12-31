package com.tonic.service.mapping;

import com.tonic.model.Renames;
import com.tonic.util.SafeFiles;
import lombok.Getter;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** The formats of mapping files that can be read and written. */
@Getter
public enum MappingFormat
{
    PROGUARD("ProGuard", "txt")
    {
        @Override
        boolean matches(List<String> lines)
        {
            return ProGuardMappings.matches(lines);
        }

        @Override
        MappingFile parse(List<String> lines) throws IOException
        {
            return ProGuardMappings.parse(lines);
        }

        @Override
        String format(Renames renames) throws IOException
        {
            return ProGuardMappings.format(renames);
        }
    },
    TINY("Tiny v2", "tiny")
    {
        @Override
        boolean matches(List<String> lines)
        {
            return TinyMappings.matches(lines);
        }

        @Override
        MappingFile parse(List<String> lines) throws IOException
        {
            return TinyMappings.parse(lines);
        }

        @Override
        String format(Renames renames)
        {
            return TinyMappings.format(renames);
        }
    },
    SRG("SRG", "srg")
    {
        @Override
        boolean matches(List<String> lines)
        {
            return SrgMappings.matches(lines);
        }

        @Override
        MappingFile parse(List<String> lines) throws IOException
        {
            return SrgMappings.parse(lines);
        }

        @Override
        String format(Renames renames) throws IOException
        {
            return SrgMappings.format(renames);
        }
    };

    /** What the format is called. */
    private final String title;

    /** What the names of its files usually end with. */
    private final String extension;

    MappingFormat(String title, String extension)
    {
        this.title = title;
        this.extension = extension;
    }

    abstract boolean matches(List<String> lines);

    abstract MappingFile parse(List<String> lines) throws IOException;

    abstract String format(Renames renames) throws IOException;

    /**
     * Reads a mapping file, whose format is told by what is in it.
     *
     * @param file the file
     * @return the mappings
     * @throws IOException if the file cannot be read or is in none of the formats
     */
    public static MappingFile read(File file) throws IOException
    {
        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        for (MappingFormat format : values())
        {
            if (format.matches(lines))
            {
                return format.parse(lines);
            }
        }
        throw new IOException(file.getName() + " is no ProGuard, Tiny v2 or SRG file");
    }

    /**
     * Writes renames to a mapping file.
     *
     * @param renames the renames, from the names of the original program to those given to it
     * @param file the file to create or replace
     * @throws IOException if it cannot be written or the format has no way to write one of the names
     */
    public void write(Renames renames, File file) throws IOException
    {
        byte[] text = format(renames).getBytes(StandardCharsets.UTF_8);
        SafeFiles.write(file.toPath(), out -> out.write(text));
    }

    /**
     * Creates the failure to read a line.
     *
     * @param index the index of the line
     * @param line the line
     * @return the exception to throw
     */
    static IOException unreadable(int index, String line)
    {
        return new IOException("Line " + (index + 1) + " is no mapping: " + line.trim());
    }

    /**
     * Requires a name that can stand between spaces.
     *
     * @param name the name
     * @return the name
     * @throws IOException if it has spaces or line breaks in it
     */
    static String requirePlain(String name) throws IOException
    {
        if (name.chars().anyMatch(Character::isWhitespace))
        {
            throw new IOException("The name '" + name + "' has a space in it, which only the Tiny v2 format can hold");
        }
        return name;
    }
}
