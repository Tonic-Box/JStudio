package com.tonic.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Rectangle;
import java.util.List;
import org.junit.jupiter.api.Test;

class WindowPlacementTest
{

    private static final Rectangle MAIN = new Rectangle(0, 0, 1920, 1040);
    private static final Rectangle LEFT = new Rectangle(-1920, 0, 1920, 1080);

    @Test
    void aWindowLeftOnAnotherScreenOpensThereAgain()
    {
        Rectangle saved = new Rectangle(-1500, 100, 1200, 800);

        assertEquals(saved, WindowPlacement.choose(saved, List.of(MAIN, LEFT)));
    }

    @Test
    void aWindowLeftOnAScreenThatIsGoneOpensInTheMiddleOfTheMainOne()
    {
        assertEquals(new Rectangle(360, 120, 1200, 800), WindowPlacement.choose(new Rectangle(-1500, 100, 1200, 800), List.of(MAIN)));
    }

    @Test
    void theFirstWindowFitsASmallScreen()
    {
        assertEquals(new Rectangle(0, 0, 1366, 728), WindowPlacement.choose(null, List.of(new Rectangle(0, 0, 1366, 728))));
    }
}
