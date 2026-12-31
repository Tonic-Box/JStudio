package com.tonic.cli.output;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;

/** Writes JSON in ASCII characters only, so that it reads the same whatever character set a console or pipe uses. */
final class JsonText
{

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int LAST_ASCII = 0x7E;

    private JsonText()
    {
    }

    static String of(JsonElement json)
    {
        StringBuilder text = new StringBuilder();
        for (char c : GSON.toJson(json).toCharArray())
        {
            if (c <= LAST_ASCII)
            {
                text.append(c);
            }
            else
            {
                text.append(String.format("\\u%04x", (int) c));
            }
        }
        return text.append('\n').toString();
    }
}
