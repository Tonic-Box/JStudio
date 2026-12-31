package com.tonic.ui.core.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("a search goes on past what it cannot read, and ends when it is stopped or has found enough")
class SearchRunTest
{

    private static final List<Integer> NUMBERS = IntStream.range(0, 100).boxed().collect(Collectors.toList());

    @Test
    @DisplayName("an item that cannot be read is counted and the others are searched")
    void goesOnPastFailures() throws Exception
    {
        SearchRun<Integer> run = new SearchRun<>(1000);
        List<Integer> found = run.complete(search -> search.forEach(NUMBERS, number ->
        {
            if (number % 10 == 0)
            {
                throw new IllegalStateException("unreadable");
            }
            search.add(number);
        }), Comparator.naturalOrder());

        assertEquals(NUMBERS.stream().filter(number -> number % 10 != 0).collect(Collectors.toList()), found);
        assertEquals(10, run.getUnreadable());
        assertEquals(100, run.getRead());
    }

    @Test
    @DisplayName("no more results are kept than may be shown")
    void endsAtTheLimit() throws Exception
    {
        SearchRun<Integer> run = new SearchRun<>(5);
        assertEquals(5, run.complete(search -> search.forEach(NUMBERS, search::add), Comparator.naturalOrder()).size());
        assertTrue(run.isFull());
    }

    @Test
    @DisplayName("a stopped search does not pass for a complete one")
    void canBeStopped()
    {
        SearchRun<Integer> run = new SearchRun<>(1000);
        assertThrows(CancellationException.class, () -> run.complete(search -> search.forEach(NUMBERS, number -> search.stop()), Comparator.naturalOrder()));
    }
}
