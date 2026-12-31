package com.tonic.ui.editor.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.model.ClassSource;
import com.tonic.model.ProjectModel;
import com.tonic.model.Symbol;
import com.tonic.service.ClassSources;
import com.tonic.service.ProjectService;
import com.tonic.service.vm.CompiledProject;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("a name in the source leads to what the code uses")
class SourceReferencesTest
{

    private static final String SOURCE = "package a;\n"
            + "class Decoy { int size; void put(int value) { } static int total; }\n"
            + "class Store { int size; void put(int value) { size += value; } void put(String value) { } }\n"
            + "class Shop { static int total; int size; Store store = new Store(); class Item { void sell() { store.put(\"x\"); } }\n"
            + "    @Deprecated(since = \"3\") void fill(int size) { this.size = size; store.put(3); total = store.size; put(4); Runnable later = () -> Decoy.total = 5; later.run(); }\n"
            + "    void put(int value) { if (value > 0) { put(value - 1); } }\n"
            + "}\n"
            + "public class Main { }\n";

    private String text;
    private SourceReferences references;

    private String at(String context, String name)
    {
        int start = text.indexOf(context);
        assertTrue(start >= 0, context + " is not in\n" + text);
        Symbol found = references.find(SourceName.at(text, start + context.indexOf(name)));
        return found == null ? null : found.toString();
    }

    @Test
    void followsTheBytecodeRatherThanTheName(@TempDir Path classes) throws Exception
    {
        try (CompiledProject ignored = new CompiledProject(classes, "Main", SOURCE))
        {
            ProjectModel project = ProjectService.getInstance().getCurrentProject();
            ClassSource source = ClassSources.of(project.getClass("a/Shop"));
            text = source.getText();
            references = new SourceReferences(project, project.getClass("a/Shop"), source.getLines(), text);

            assertEquals("a/Store.put(I)V", at("store.put(3)", "put"));
            assertEquals("a/Store.put(Ljava/lang/String;)V", at("put(\"x\")", "put"), "in a class declared inside");
            assertEquals("a/Shop.put(I)V", at("put(4)", "put"));
            assertEquals("a/Shop.put(I)V", at("void put(int", "put"));
            assertEquals("a/Store.size I", at("this.store.size", "size"));
            assertEquals("a/Shop.total I", at("total = this", "total"));
            assertNull(at("fill(int arg0)", "arg0"), "a parameter");
            assertEquals("a/Shop.size I", at("int size;", "size"));
            assertEquals("a/Store", at("new Store()", "Store"));
            assertEquals("a/Decoy.total I", at("Decoy.total", "total"));
            assertEquals("a/Decoy", at("Decoy.total", "Decoy"));
            assertEquals("java/lang/Runnable.run()V", at(".run()", "run"));
            assertEquals("a/Shop$Item", at("class Item", "Item"));
            assertEquals("java/lang/Deprecated", at("@Deprecated(", "Deprecated"));
        }
    }
}
