package com.tonic.ui.command;

import org.junit.jupiter.api.Test;

import javax.swing.KeyStroke;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandListTest
{
    private static final KeyStroke KEY = KeyStroke.getKeyStroke("F8");

    private final List<String> refused = new ArrayList<>();
    private final List<String> ran = new ArrayList<>();
    private final CommandList list = new CommandList(refused::add);
    private String missing;

    @Test
    void sharesAKey()
    {
        list.add(command("View", "Hex").key(KEY).build());
        list.add(command("Debug", "Step").key(KEY).overriding(true).obstacle(() -> missing).build());

        list.withKey(KEY).ifPresent(list::run);
        missing = "Nothing is paused";
        list.withKey(KEY).ifPresent(list::run);

        assertEquals(List.of("Step", "Hex"), ran);
        assertTrue(refused.isEmpty());
    }

    @Test
    void saysWhatIsMissing()
    {
        missing = "Open a class first.";
        list.add(command("View", "Hex").key(KEY).obstacle(() -> missing).build());

        list.withKey(KEY).ifPresent(list::run);

        assertEquals(List.of(missing), refused);
        assertTrue(ran.isEmpty());
    }

    @Test
    void searches()
    {
        list.add(command("File", "Export Class...").obstacle(() -> "Open a class first.").build());
        list.add(command("File", "Open Recent").choices(() -> List.of(command("Open Recent", "export.jar").build())).build());
        list.add(command("Edit", "Copy Export").build());
        list.add(command("Attach", "Export Heap").shown(() -> false).build());

        assertEquals(List.of("export.jar", "Copy Export", "Export Class..."), names("exp"));
        assertEquals(List.of("Export Class..."), names("cl file"));
        assertEquals(List.of(), names("export nothing"));
    }

    @Test
    void takesPluginsInAndOut()
    {
        list.addMenu("Analysis", 0);
        list.add(command("Analysis", "Strings").build());
        Command known = command("analysis", "Mine").build();
        Command own = command("Tools", "Mine").build();

        list.add(known);
        list.add(own);
        assertEquals(List.of("Analysis", "Tools"), new ArrayList<>(list.getMenus().keySet()));
        assertEquals(2, list.getCommands("Analysis").size());

        list.remove(known);
        list.remove(own);
        assertEquals(List.of("Analysis"), new ArrayList<>(list.getMenus().keySet()));
    }

    private List<String> names(String text)
    {
        return list.search(text).stream().map(Command::getName).collect(Collectors.toList());
    }

    private Command.CommandBuilder command(String menu, String name)
    {
        return Command.builder().menu(menu).name(name).action(() -> ran.add(name));
    }
}
