package com.tonic.ui.command;

import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

import javax.swing.KeyStroke;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Something the user can have the window do, from a menu, a button, a key or the command palette. */
@Getter
@Builder
public final class Command
{
    /** The menu it is in. */
    private final String menu;
    /** Which part of the menu it is in; lines are drawn between the parts. */
    private final int group;
    /** What it is called. */
    private final String name;
    /** What a tooltip says about it, or null. */
    private final String description;
    /** The name of its icon, or null. */
    private final String icon;
    /** The keys that run it, the one to show first. */
    @Singular
    private final List<KeyStroke> keys;
    /** Whether its keys go before those of other commands and work in every window. */
    private final boolean overriding;
    /** Whether it is offered at all. */
    @Builder.Default
    private final BooleanSupplier shown = () -> true;
    /** Says what is missing to run it, or null when nothing is. */
    @Builder.Default
    private final Supplier<String> obstacle = () -> null;
    /** Whether what it turns on and off is on, or null when it does something else. */
    private final BooleanSupplier chosen;
    /** The commands it opens a menu of, or null when it opens none. */
    private final Supplier<List<Command>> choices;
    /** What it does, or null when it only opens a menu. */
    private final Runnable action;

    /** @return the key to show for it, or null when it has none */
    public KeyStroke getKey()
    {
        return keys.isEmpty() ? null : keys.get(0);
    }

    /** @return its name without the dots that say it asks for more */
    public String getTitle()
    {
        return name.replace("...", "");
    }

    /** @return whether it turns something on and off */
    public boolean isToggle()
    {
        return chosen != null;
    }

    boolean isShown()
    {
        return shown.getAsBoolean();
    }

    boolean isRunnable()
    {
        return action != null && isShown() && obstacle.get() == null;
    }
}
