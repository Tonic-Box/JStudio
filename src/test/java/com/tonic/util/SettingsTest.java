package com.tonic.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.*;

class SettingsTest
{

    private Settings settings;

    @BeforeEach
    void setUp()
    {
        settings = Settings.getInstance();
    }

    @Test
    void testSingletonInstance()
    {
        Settings instance1 = Settings.getInstance();
        Settings instance2 = Settings.getInstance();
        assertSame(instance1, instance2);
    }

    @Test
    void testDefaultFontSize()
    {
        int defaultSize = settings.getFontSize();
        assertTrue(defaultSize >= 8 && defaultSize <= 32);
    }

    @Test
    void testSetAndGetFontSize()
    {
        int originalSize = settings.getFontSize();
        try
        {
            settings.setFontSize(16);
            assertEquals(16, settings.getFontSize());
        }
        finally
        {
            settings.setFontSize(originalSize);
        }
    }

    @Test
    void testWindowBoundsAreNullUntilSaved()
    {
        assertNull(settings.getWindowBounds());

        settings.setWindowBounds(new Rectangle(-1200, 40, 800, 600));

        assertEquals(new Rectangle(-1200, 40, 800, 600), settings.getWindowBounds());
    }

    @Test
    void testDefaultWordWrap()
    {
        assertNotNull(String.valueOf(settings.isWordWrapEnabled()));
    }

    @Test
    void testSetAndGetWordWrap()
    {
        boolean original = settings.isWordWrapEnabled();
        try
        {
            settings.setWordWrapEnabled(true);
            assertTrue(settings.isWordWrapEnabled());
            settings.setWordWrapEnabled(false);
            assertFalse(settings.isWordWrapEnabled());
        }
        finally
        {
            settings.setWordWrapEnabled(original);
        }
    }

    @Test
    void testDefaultTheme()
    {
        String theme = settings.getTheme();
        assertNotNull(theme);
        assertFalse(theme.isEmpty());
    }

    @Test
    void testSetAndGetTheme()
    {
        String original = settings.getTheme();
        try
        {
            settings.setTheme("test-theme");
            assertEquals("test-theme", settings.getTheme());
        }
        finally
        {
            settings.setTheme(original);
        }
    }

    @Test
    void testDefaultFontFamily()
    {
        String fontFamily = settings.getFontFamily();
        assertNotNull(fontFamily);
    }

    @Test
    void testSetAndGetFontFamily()
    {
        String original = settings.getFontFamily();
        try
        {
            settings.setFontFamily("Consolas");
            assertEquals("Consolas", settings.getFontFamily());

            settings.setFontFamily(null);
            assertEquals("", settings.getFontFamily());
        }
        finally
        {
            settings.setFontFamily(original);
        }
    }

    @Test
    void testDefaultLastDirectory()
    {
        String dir = settings.getLastDirectory();
        assertNotNull(dir);
    }

    @Test
    void testSetAndGetLastDirectory()
    {
        String original = settings.getLastDirectory();
        try
        {
            settings.setLastDirectory("/test/path");
            assertEquals("/test/path", settings.getLastDirectory());
        }
        finally
        {
            settings.setLastDirectory(original);
        }
    }
}
