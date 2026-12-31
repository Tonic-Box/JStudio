package com.tonic.ui.command;

import javax.swing.KeyStroke;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Every command of the window in the order of the menus. The menus, buttons, keys, the page of shortcuts and the command palette are made from it. */
public final class CommandList
{
    private final Consumer<String> refusal;
    private final Map<String, Integer> menus = new LinkedHashMap<>();
    private final List<Command> commands = new ArrayList<>();
    private final List<Runnable> contentListeners = new ArrayList<>();
    private final List<Runnable> stateListeners = new ArrayList<>();

    /**
     * Creates an empty list.
     *
     * @param refusal is told what is missing when a command cannot run
     */
    public CommandList(Consumer<String> refusal)
    {
        this.refusal = refusal;
    }

    /**
     * Adds a menu after the others.
     *
     * @param name what it is called
     * @param mnemonic the key that opens it together with Alt, or 0
     */
    public void addMenu(String name, int mnemonic)
    {
        menus.put(name, mnemonic);
    }

    /**
     * Adds a command to the end of its menu, which is added too when there is none of that name.
     *
     * @param command the command
     */
    public void add(Command command)
    {
        if (menus.keySet().stream().noneMatch(command.getMenu()::equalsIgnoreCase))
        {
            addMenu(command.getMenu(), 0);
        }
        commands.add(command);
        contentChanged();
    }

    /**
     * Takes a command out, and its menu when that is empty then.
     *
     * @param command the command
     */
    public void remove(Command command)
    {
        commands.remove(command);
        menus.keySet().removeIf(menu -> getCommands(menu).isEmpty());
        contentChanged();
    }

    /** @return the names of the menus and the keys that open them */
    public Map<String, Integer> getMenus()
    {
        return Collections.unmodifiableMap(menus);
    }

    /**
     * Lists the commands of a menu.
     *
     * @param menu the menu's name
     * @return its commands, also those that are not offered now
     */
    public List<Command> getCommands(String menu)
    {
        return commands.stream().filter(command -> command.getMenu().equalsIgnoreCase(menu)).collect(Collectors.toList());
    }

    /**
     * Runs a command, or tells the user what is missing.
     *
     * @param command the command
     */
    public void run(Command command)
    {
        String missing = command.getObstacle().get();
        if (missing != null)
        {
            refusal.accept(missing);
            return;
        }
        command.getAction().run();
        stateChanged();
    }

    /**
     * Finds the command a key runs now. Where several have the key, the first that can run is taken.
     *
     * @param key the key
     * @return the command, or nothing when none that is offered has the key
     */
    public Optional<Command> withKey(KeyStroke key)
    {
        List<Command> having = commands.stream().flatMap(CommandList::withChoices).filter(command -> command.getKeys().contains(key) && command.isShown()).sorted(Comparator.comparing(command -> !command.isOverriding())).collect(Collectors.toList());
        Optional<Command> runnable = having.stream().filter(Command::isRunnable).findFirst();
        return runnable.isPresent() ? runnable : having.stream().filter(command -> !command.isOverriding()).findFirst();
    }

    /** @return every key that a command or a choice has */
    public List<KeyStroke> getKeys()
    {
        return commands.stream().flatMap(CommandList::withChoices).flatMap(command -> command.getKeys().stream()).distinct().collect(Collectors.toList());
    }

    /**
     * Finds commands by words of their names and menus.
     *
     * @param text the words, which may be cut short and in any order; nothing finds every command
     * @return the commands that are offered now, those that cannot run last and before them those whose name begins with the text first
     */
    public List<Command> search(String text)
    {
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        String[] words = wanted.split("\\s+");
        Comparator<Command> byUse = Comparator.comparing(command -> !command.isRunnable());
        return commands.stream().flatMap(CommandList::withChoices).filter(command -> command.isShown() && command.getAction() != null && hasAll(command, words)).sorted(byUse.thenComparing(command -> !command.getName().toLowerCase(Locale.ROOT).startsWith(wanted))).collect(Collectors.toList());
    }

    private static Stream<Command> withChoices(Command command)
    {
        return command.getChoices() == null ? Stream.of(command) : Stream.concat(Stream.of(command), command.getChoices().get().stream());
    }

    private static boolean hasAll(Command command, String[] words)
    {
        String[] own = (command.getMenu() + " " + command.getName()).toLowerCase(Locale.ROOT).split("[\\s/]+");
        return Stream.of(words).allMatch(word -> Stream.of(own).anyMatch(part -> part.startsWith(word)));
    }

    /**
     * Adds an action to run after commands were added, taken out or have other choices.
     *
     * @param listener the action
     */
    public void onContentChange(Runnable listener)
    {
        contentListeners.add(listener);
    }

    /**
     * Adds an action to run after a command ran or what commands depend on changed.
     *
     * @param listener the action
     */
    public void onStateChange(Runnable listener)
    {
        stateListeners.add(listener);
    }

    /** Tells the listeners that there are other commands or choices now. */
    public void contentChanged()
    {
        contentListeners.forEach(Runnable::run);
    }

    /** Tells the listeners that other commands may be offered or turned on now. */
    public void stateChanged()
    {
        stateListeners.forEach(Runnable::run);
    }
}
