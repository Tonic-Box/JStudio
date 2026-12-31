package com.tonic.ui.theme;

import com.tonic.util.Settings;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.font.FontRenderContext;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Base theme that picks the code and UI fonts from the first installed family in a preference list. */
public abstract class AbstractTheme implements Theme
{

    private static final String[] DEFAULT_CODE_FONTS =
            {
                    "JetBrains Mono", "Cascadia Code", "Fira Code", "Source Code Pro",
                    "Consolas", "Menlo", "Monaco", "DejaVu Sans Mono", "Courier New"
            };
    private static final String[] UI_FONTS = {"Inter", "Segoe UI", "SF Pro Display", "Helvetica Neue"};
    private static final Map<String, Boolean> INSTALLED = new ConcurrentHashMap<>();

    @Override
    public Font getCodeFont(int size)
    {
        String chosen = Settings.getInstance().getFontFamily();
        String family = chosen != null && !chosen.isEmpty() && isInstalled(chosen) ? chosen : firstInstalled(DEFAULT_CODE_FONTS, Font.MONOSPACED);
        return new Font(family, Font.PLAIN, size);
    }

    @Override
    public Font getUIFont(int size)
    {
        return new Font(firstInstalled(UI_FONTS, Font.SANS_SERIF), Font.PLAIN, size);
    }

    private static String firstInstalled(String[] families, String otherwise)
    {
        return Arrays.stream(families).filter(AbstractTheme::isInstalled).findFirst().orElse(otherwise);
    }

    /** Remembers the answer, because Java searches the system again each time for a font that is missing. */
    private static boolean isInstalled(String family)
    {
        return INSTALLED.computeIfAbsent(family, name -> !new Font(name, Font.PLAIN, 12).getFamily().equals(Font.DIALOG));
    }

    /**
     * Lists the installed font families whose i and m glyphs have the same width.
     *
     * @return the family names, sorted
     */
    public static List<String> getAvailableMonospaceFonts()
    {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        String[] allFonts = ge.getAvailableFontFamilyNames();

        return Arrays.stream(allFonts)
                .filter(AbstractTheme::isMonospaceFont)
                .sorted()
                .collect(Collectors.toList());
    }

    private static boolean isMonospaceFont(String fontName)
    {
        Font font = new Font(fontName, Font.PLAIN, 12);
        int iWidth = font.canDisplay('i') ? font.createGlyphVector(new FontRenderContext(null, true, true), "i")
                .getPixelBounds(null, 0, 0).width : 0;
        int mWidth = font.canDisplay('m') ? font.createGlyphVector(new FontRenderContext(null, true, true), "m")
                .getPixelBounds(null, 0, 0).width : 0;

        return iWidth > 0 && iWidth == mWidth;
    }
}
