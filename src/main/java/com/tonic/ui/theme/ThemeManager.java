package com.tonic.ui.theme;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.tonic.util.Settings;
import lombok.Getter;

import javax.swing.BorderFactory;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** The singleton holder of the registered themes and the current one; switching themes saves the choice, gives every window the new look and notifies the listeners. */
public class ThemeManager
{

    private static ThemeManager instance;

    private final Map<String, Theme> themes = new LinkedHashMap<>();
    @Getter
    private volatile Theme currentTheme;
    private final CopyOnWriteArrayList<ThemeChangeListener> listeners = new CopyOnWriteArrayList<>();
    private final Set<Component> kept = Collections.newSetFromMap(new WeakHashMap<>());

    private ThemeManager()
    {
        registerBuiltInThemes();
        String savedTheme = Settings.getInstance().getTheme();
        currentTheme = themes.getOrDefault(savedTheme, themes.get("jstudio-dark"));
    }

    /**
     * Returns the manager, creating it on first use with the built-in themes and the saved theme (or jstudio-dark) current.
     *
     * @return the manager
     */
    public static synchronized ThemeManager getInstance()
    {
        if (instance == null)
        {
            instance = new ThemeManager();
        }
        return instance;
    }

    private void registerBuiltInThemes()
    {
        for (Theme theme : ThemeLoader.loadAllThemes())
        {
            registerTheme(theme);
        }
    }

    /**
     * Registers a theme, replacing any with the same name.
     *
     * @param theme the theme
     */
    public void registerTheme(Theme theme)
    {
        themes.put(theme.getName(), theme);
    }

    /**
     * Makes a registered theme current, saves it to settings, gives every window its look and notifies the listeners; does nothing if the name is unknown or already current.
     *
     * @param themeName the theme's key
     */
    public void setTheme(String themeName)
    {
        Theme newTheme = themes.get(themeName);
        if (newTheme != null && newTheme != currentTheme)
        {
            currentTheme = newTheme;
            Settings.getInstance().setTheme(themeName);
            install();
            FlatLaf.updateUI();
            kept.stream().filter(component -> SwingUtilities.getWindowAncestor(component) == null).forEach(SwingUtilities::updateComponentTreeUI);
            notifyListeners();
        }
    }

    /**
     * Gives a component the look of later themes also while it is in no window, as a closed side panel is.
     *
     * @param component a component that may be shown again after it was taken out of its window
     */
    public void keepStyled(Component component)
    {
        kept.add(component);
    }

    /**
     * Lists the registered themes.
     *
     * @return a copy of the themes, in registration order
     */
    public List<Theme> getAvailableThemes()
    {
        return new ArrayList<>(themes.values());
    }

    /** Makes the colors of the theme those of every component that is not given others. What the theme does not name is derived from the colors that it does. */
    public void install()
    {
        FlatLaf.setGlobalExtraDefaults(Map.of(
                "@background", hex(currentTheme.getBgPrimary()),
                "@foreground", hex(currentTheme.getTextPrimary()),
                "@disabledForeground", hex(currentTheme.getTextDisabled()),
                "@componentBackground", hex(currentTheme.getBgTertiary()),
                "@buttonBackground", hex(currentTheme.getBgSecondary()),
                "@menuBackground", hex(currentTheme.getBgSecondary()),
                "@selectionBackground", hex(currentTheme.getSelection()),
                "@selectionForeground", hex(currentTheme.getTextPrimary()),
                "@accentColor", hex(currentTheme.getAccent())));
        FlatLaf.setup(isDark(currentTheme.getBgPrimary()) ? new FlatDarkLaf() : new FlatLightLaf());

        UIManager.put("Component.arc", 6);
        UIManager.put("Button.arc", 6);
        UIManager.put("TextComponent.arc", 4);
        UIManager.put("ScrollBar.width", 12);

        put(JStudioTheme.getBgPrimary(), "Panel.background", "SplitPane.background", "SplitPane.dividerColor", "MenuBar.background", "TabbedPane.selectedBackground", "TabbedPane.contentAreaColor");
        put(JStudioTheme.getBgSecondary(), "ToolBar.background", "TabbedPane.background", "Button.background", "ToggleButton.background", "Tree.background", "List.background", "Table.background", "Viewport.background");
        put(JStudioTheme.getBgSecondary(), "Menu.background", "MenuItem.background", "CheckBoxMenuItem.background", "RadioButtonMenuItem.background", "PopupMenu.background");
        put(JStudioTheme.getBgTertiary(), "TextField.background", "TextArea.background", "EditorPane.background", "TextPane.background", "FormattedTextField.background", "PasswordField.background", "ComboBox.background", "Spinner.background", "ProgressBar.background", "ProgressBar.selectionForeground", "TableHeader.background");
        put(JStudioTheme.getBgTertiary(), "TextField.inactiveBackground", "TextArea.inactiveBackground", "EditorPane.inactiveBackground", "TextPane.inactiveBackground", "FormattedTextField.inactiveBackground", "PasswordField.inactiveBackground");
        put(JStudioTheme.getBgSurface(), "ToolTip.background");

        put(JStudioTheme.getTextPrimary(), "Label.foreground", "TextField.foreground", "TextArea.foreground", "EditorPane.foreground", "TextPane.foreground", "FormattedTextField.foreground", "PasswordField.foreground", "ComboBox.foreground", "Spinner.foreground");
        put(JStudioTheme.getTextPrimary(), "Button.foreground", "ToggleButton.foreground", "CheckBox.foreground", "RadioButton.foreground", "Tree.foreground", "List.foreground", "Table.foreground", "TabbedPane.foreground", "ToolTip.foreground");
        put(JStudioTheme.getTextPrimary(), "Menu.foreground", "MenuItem.foreground", "CheckBoxMenuItem.foreground", "RadioButtonMenuItem.foreground");
        put(JStudioTheme.getTextPrimary(), "TextField.caretForeground", "TextArea.caretForeground", "EditorPane.caretForeground", "TextPane.caretForeground");
        put(JStudioTheme.getTextPrimary(), "Tree.selectionForeground", "List.selectionForeground", "Table.selectionForeground", "ProgressBar.selectionBackground");
        put(JStudioTheme.getTextSecondary(), "TableHeader.foreground", "TitledBorder.titleColor");

        put(JStudioTheme.getSelection(), "TextField.selectionBackground", "TextArea.selectionBackground", "TextPane.selectionBackground", "EditorPane.selectionBackground", "List.selectionBackground", "Tree.selectionBackground", "Table.selectionBackground", "ComboBox.selectionBackground", "MenuItem.selectionBackground", "Button.pressedBackground");
        put(JStudioTheme.getHover(), "Button.hoverBackground", "TabbedPane.hoverColor");
        put(JStudioTheme.getAccent(), "Button.focusedBorderColor", "TabbedPane.underlineColor", "ProgressBar.foreground", "SplitPaneDivider.draggingColor");
        put(JStudioTheme.getBorder(), "Component.borderColor", "Tree.hash", "Table.gridColor", "TabbedPane.inactiveUnderlineColor", "PopupMenu.borderColor", "Separator.foreground");
        put(new ThemeColor(Theme::getBorderFocus), "Component.focusedBorderColor");
        UIManager.put("ToolTip.border", BorderFactory.createLineBorder(JStudioTheme.getBorder()));
    }

    private static void put(Color color, String... keys)
    {
        for (String key : keys)
        {
            UIManager.put(key, new ThemeDefault(color));
        }
    }

    private static String hex(Color color)
    {
        return String.format("#%06x%02x", color.getRGB() & 0xffffff, color.getAlpha());
    }

    private static boolean isDark(Color color)
    {
        return color.getRed() * 0.299 + color.getGreen() * 0.587 + color.getBlue() * 0.114 < 128;
    }

    /**
     * Registers a listener for theme changes; registering one that is already registered does nothing.
     *
     * @param listener the listener
     */
    public void addThemeChangeListener(ThemeChangeListener listener)
    {
        listeners.addIfAbsent(listener);
    }

    /**
     * Removes a listener added earlier.
     *
     * @param listener the listener
     */
    public void removeThemeChangeListener(ThemeChangeListener listener)
    {
        listeners.remove(listener);
    }

    /**
     * The number of registered theme listeners, used by tests to detect leaks.
     *
     * @return the count
     */
    public int getListenerCount()
    {
        return listeners.size();
    }

    private void notifyListeners()
    {
        for (ThemeChangeListener listener : listeners)
        {
            listener.onThemeChanged(currentTheme);
        }
    }

}
