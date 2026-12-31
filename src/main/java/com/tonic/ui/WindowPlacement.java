package com.tonic.ui;

import java.awt.Dimension;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/** The choice of where the main window opens. */
final class WindowPlacement
{

    private static final Dimension USUAL_SIZE = new Dimension(1400, 900);

    private static final int TITLE_BAR_HEIGHT = 30;
    private static final int REACHABLE_WIDTH = 100;

    private WindowPlacement()
    {
    }

    static Rectangle choose(Rectangle saved)
    {
        return choose(saved, screens());
    }

    static Rectangle choose(Rectangle saved, List<Rectangle> screens)
    {
        if (saved != null && screens.stream().anyMatch(screen -> isReachable(saved, screen)))
        {
            return saved;
        }
        Rectangle screen = screens.get(0);
        Dimension wanted = saved == null ? USUAL_SIZE : saved.getSize();
        int width = Math.min(wanted.width, screen.width);
        int height = Math.min(wanted.height, screen.height);
        return new Rectangle(screen.x + (screen.width - width) / 2, screen.y + (screen.height - height) / 2, width, height);
    }

    private static boolean isReachable(Rectangle window, Rectangle screen)
    {
        Rectangle grip = screen.intersection(new Rectangle(window.x, window.y, window.width, TITLE_BAR_HEIGHT));
        return grip.width >= REACHABLE_WIDTH && grip.height > TITLE_BAR_HEIGHT / 2;
    }

    private static List<Rectangle> screens()
    {
        GraphicsEnvironment environment = GraphicsEnvironment.getLocalGraphicsEnvironment();
        List<Rectangle> screens = new ArrayList<>();
        screens.add(environment.getMaximumWindowBounds());
        for (GraphicsDevice device : environment.getScreenDevices())
        {
            screens.add(device.getDefaultConfiguration().getBounds());
        }
        return screens;
    }
}
