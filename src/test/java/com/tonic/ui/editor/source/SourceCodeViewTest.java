package com.tonic.ui.editor.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassSource;
import com.tonic.model.MemberLines;
import com.tonic.yabr.analysis.ClassFactory;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.util.AccessBuilder;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("the source view never throws typed source away on its own")
class SourceCodeViewTest
{

    private static final String SOURCE = "public class One {\n}\n";

    private static RSyntaxTextArea areaIn(Container container)
    {
        for (Component child : container.getComponents())
        {
            RSyntaxTextArea found = child instanceof RSyntaxTextArea ? (RSyntaxTextArea) child : child instanceof Container ? areaIn((Container) child) : null;
            if (found != null)
            {
                return found;
            }
        }
        return null;
    }

    private static SourceCodeView viewShowing(ClassEntryModel entry) throws Exception
    {
        entry.keepSource(new ClassSource(SOURCE, MemberLines.UNKNOWN), entry.getSourceVersion());
        SourceCodeView[] view = new SourceCodeView[1];
        CountDownLatch shown = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() ->
        {
            view[0] = new SourceCodeView(entry, null);
            areaIn(view[0]).addPropertyChangeListener("document", e -> SwingUtilities.invokeLater(shown::countDown));
            view[0].refresh();
        });
        assertTrue(shown.await(30, TimeUnit.SECONDS));
        return view[0];
    }

    private static ClassEntryModel emptyClass() throws IOException
    {
        ClassPool pool = ClassPool.builder().withoutPlatform().build();
        return new ClassEntryModel(ClassFactory.createClass(pool, "a/One", new AccessBuilder().setPublic().build()));
    }

    @Test
    @DisplayName("typed source stays when the view is shown again or the class changes")
    void typedSourceStays() throws Exception
    {
        SourceCodeView view = viewShowing(emptyClass());
        SwingUtilities.invokeAndWait(() ->
        {
            RSyntaxTextArea area = areaIn(view);
            area.append("// typed");

            view.refresh();
            view.showChange();

            assertTrue(view.isDirty());
            assertEquals(SOURCE + "// typed", area.getText());
        });
    }

    @Test
    @DisplayName("undo goes back to the decompiled source and no further")
    void undoStopsAtTheSource() throws Exception
    {
        SourceCodeView view = viewShowing(emptyClass());
        SwingUtilities.invokeAndWait(() ->
        {
            RSyntaxTextArea area = areaIn(view);
            assertFalse(area.canUndo());
            area.append("// typed");
            area.undoLastAction();
            area.undoLastAction();
            assertEquals(SOURCE, area.getText());
        });
    }
}
