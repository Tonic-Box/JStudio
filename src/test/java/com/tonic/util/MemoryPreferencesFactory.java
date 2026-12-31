package com.tonic.util;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.prefs.AbstractPreferences;
import java.util.prefs.Preferences;
import java.util.prefs.PreferencesFactory;

/** Keeps preferences in memory, so that a test run leaves the settings of whoever runs it alone. */
public final class MemoryPreferencesFactory implements PreferencesFactory
{

    private static final Preferences ROOT = new Node(null, "");

    @Override
    public Preferences systemRoot()
    {
        return ROOT;
    }

    @Override
    public Preferences userRoot()
    {
        return ROOT;
    }

    private static final class Node extends AbstractPreferences
    {

        private final Map<String, String> values = new ConcurrentHashMap<>();
        private final Map<String, Node> children = new ConcurrentHashMap<>();

        private Node(AbstractPreferences parent, String name)
        {
            super(parent, name);
        }

        @Override
        protected void putSpi(String key, String value)
        {
            values.put(key, value);
        }

        @Override
        protected String getSpi(String key)
        {
            return values.get(key);
        }

        @Override
        protected void removeSpi(String key)
        {
            values.remove(key);
        }

        @Override
        protected void removeNodeSpi()
        {
            values.clear();
        }

        @Override
        protected String[] keysSpi()
        {
            return values.keySet().toArray(new String[0]);
        }

        @Override
        protected String[] childrenNamesSpi()
        {
            return children.keySet().toArray(new String[0]);
        }

        @Override
        protected AbstractPreferences childSpi(String name)
        {
            return children.computeIfAbsent(name, added -> new Node(this, added));
        }

        @Override
        protected void syncSpi()
        {
        }

        @Override
        protected void flushSpi()
        {
        }
    }
}
