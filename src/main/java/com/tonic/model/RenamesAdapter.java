package com.tonic.model;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Renames as JSON: an object of the classes, and an array of each member's owner, name, descriptor and later name. */
final class RenamesAdapter extends TypeAdapter<Renames>
{

    private static final String CLASSES = "classes";
    private static final String MEMBERS = "members";

    @Override
    public void write(JsonWriter out, Renames renames) throws IOException
    {
        if (renames == null)
        {
            out.nullValue();
            return;
        }

        out.beginObject();
        out.name(CLASSES).beginObject();
        for (Map.Entry<String, String> renamed : renames.getClasses().entrySet())
        {
            out.name(renamed.getKey()).value(renamed.getValue());
        }
        out.endObject();
        out.name(MEMBERS).beginArray();
        for (Map.Entry<MemberName, String> renamed : renames.getMembers().entrySet())
        {
            MemberName member = renamed.getKey();
            out.beginArray().value(member.getOwner()).value(member.getName()).value(member.getDescriptor()).value(renamed.getValue()).endArray();
        }
        out.endArray();
        out.endObject();
    }

    @Override
    public Renames read(JsonReader in) throws IOException
    {
        Map<String, String> classes = new LinkedHashMap<>();
        Map<MemberName, String> members = new LinkedHashMap<>();
        in.beginObject();
        while (in.hasNext())
        {
            String part = in.nextName();
            if (part.equals(CLASSES))
            {
                readClasses(in, classes);
            }
            else if (part.equals(MEMBERS))
            {
                readMembers(in, members);
            }
            else
            {
                in.skipValue();
            }
        }
        in.endObject();
        return new Renames(classes, members);
    }

    private static void readClasses(JsonReader in, Map<String, String> classes) throws IOException
    {
        in.beginObject();
        while (in.hasNext())
        {
            classes.put(in.nextName(), in.nextString());
        }
        in.endObject();
    }

    private static void readMembers(JsonReader in, Map<MemberName, String> members) throws IOException
    {
        in.beginArray();
        while (in.hasNext())
        {
            in.beginArray();
            members.put(new MemberName(in.nextString(), in.nextString(), in.nextString()), in.nextString());
            in.endArray();
        }
        in.endArray();
    }
}
