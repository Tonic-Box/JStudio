package com.tonic.service.history;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.tonic.model.Renames;
import com.tonic.util.Hashes;
import lombok.Getter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Renames as they are kept with the snapshots, compressed as a project whose every member was renamed has many. */
@Getter
final class StoredRenames
{

    private static final Gson GSON = new Gson();

    private final Renames renames;
    private final byte[] bytes;
    private final String hash;

    StoredRenames(Renames renames)
    {
        this.renames = renames;
        this.bytes = packed(renames);
        this.hash = Hashes.of(bytes);
    }

    private static byte[] packed(Renames renames)
    {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (Writer out = new OutputStreamWriter(new GZIPOutputStream(packed), StandardCharsets.UTF_8))
        {
            GSON.toJson(renames, out);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
        return packed.toByteArray();
    }

    static Renames read(byte[] bytes) throws IOException
    {
        try (Reader in = new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(bytes)), StandardCharsets.UTF_8))
        {
            return GSON.fromJson(in, Renames.class);
        }
        catch (JsonParseException e)
        {
            throw new IOException("the names in the snapshot cannot be read: " + e.getMessage(), e);
        }
    }
}
