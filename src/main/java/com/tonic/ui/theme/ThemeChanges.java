package com.tonic.ui.theme;

import java.awt.Component;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;

/** Tells components that the theme has changed. Colors follow the theme by themselves; what was drawn or written with them does not. */
public final class ThemeChanges
{

    private ThemeChanges()
    {
    }

    /**
     * Does something each time the theme has changed. While a component is not in a window, it waits until it is.
     *
     * @param component the component
     * @param action draws or writes anew what has the colors of the earlier theme, on the event thread
     */
    public static void follow(Component component, Runnable action)
    {
        component.addHierarchyListener(new Follower(component, action));
    }

    private static final class Follower implements HierarchyListener, ThemeChangeListener
    {
        private final Component component;
        private final Runnable action;
        private Theme seen = ThemeManager.getInstance().getCurrentTheme();

        private Follower(Component component, Runnable action)
        {
            this.component = component;
            this.action = action;
        }

        @Override
        public void hierarchyChanged(HierarchyEvent event)
        {
            if ((event.getChangeFlags() & HierarchyEvent.DISPLAYABILITY_CHANGED) == 0)
            {
                return;
            }
            ThemeManager themes = ThemeManager.getInstance();
            if (component.isDisplayable())
            {
                themes.addThemeChangeListener(this);
                onThemeChanged(themes.getCurrentTheme());
            }
            else
            {
                themes.removeThemeChangeListener(this);
            }
        }

        @Override
        public void onThemeChanged(Theme newTheme)
        {
            if (newTheme != seen)
            {
                seen = newTheme;
                action.run();
            }
        }
    }
}
