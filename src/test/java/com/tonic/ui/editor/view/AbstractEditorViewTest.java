package com.tonic.ui.editor.view;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("AbstractEditorView defaults and load scaffolding")
class AbstractEditorViewTest
{

    @BeforeAll
    static void headless()
    {
        System.setProperty("java.awt.headless", "true");
    }

    private static class TestView extends AbstractEditorView
    {
        int loads;
        int goToLineArg = Integer.MIN_VALUE;

        @Override
        protected void startLoading()
        {
            loads++;
            loaded = true;
        }

        @Override
        public void goToLine(int line)
        {
            goToLineArg = line;
        }
    }

    @Test
    @DisplayName("a view loads once, and a hidden one loads again only when it is next shown")
    void loadsWhenShown()
    {
        TestView view = new TestView();
        view.refresh();
        view.refresh();
        assertEquals(1, view.loads);

        view.reload();
        assertEquals(1, view.loads);
        view.refresh();
        assertEquals(2, view.loads);
    }

    @Test
    void highlightLineFallsBackToGoToLine()
    {
        TestView view = new TestView();
        view.highlightLine(42);
        assertEquals(42, view.goToLineArg);
    }
}
