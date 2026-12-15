package org.example.googlesearchengine.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TopKTest {

    @Test
    void returnsBestEntriesInDescendingOrder() {
        Map<Long, Double> scores = new HashMap<>();
        scores.put(1L, 0.5);
        scores.put(2L, 9.0);
        scores.put(3L, 3.0);
        scores.put(4L, 7.0);

        List<Map.Entry<Long, Double>> top = TopK.top(scores, 2);

        assertEquals(2, top.size());
        assertEquals(2L, (long) top.get(0).getKey());
        assertEquals(4L, (long) top.get(1).getKey());
    }

    @Test
    void tiesBreakByKeyAscendingSoPaginationIsStable() {
        Map<Long, Double> scores = new HashMap<>();
        for (long id = 10; id >= 1; id--) {
            scores.put(id, 1.0);
        }

        List<Map.Entry<Long, Double>> top = TopK.top(scores, 5);

        for (int i = 0; i < 5; i++) {
            assertEquals((long) (i + 1), (long) top.get(i).getKey());
        }
    }

    @Test
    void kLargerThanInputReturnsEverythingSorted() {
        Map<Long, Double> scores = new HashMap<>();
        scores.put(1L, 1.0);
        scores.put(2L, 2.0);

        List<Map.Entry<Long, Double>> top = TopK.top(scores, 100);

        assertEquals(2, top.size());
        assertEquals(2L, (long) top.get(0).getKey());
    }

    @Test
    void zeroKOrEmptyInputReturnsEmpty() {
        Map<Long, Double> scores = new HashMap<>();
        assertTrue(TopK.top(scores, 5).isEmpty());
        scores.put(1L, 1.0);
        assertTrue(TopK.top(scores, 0).isEmpty());
    }

    @Test
    void matchesFullSortOnRandomData() {
        Random random = new Random(42);
        Map<Long, Double> scores = new HashMap<>();
        for (long id = 1; id <= 2000; id++) {
            scores.put(id, (double) random.nextInt(50)); // many ties on purpose
        }

        List<Map.Entry<Long, Double>> expected = new ArrayList<>(scores.entrySet());
        expected.sort((a, b) -> {
            int c = Double.compare(b.getValue(), a.getValue());
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });

        List<Map.Entry<Long, Double>> actual = TopK.top(scores, 25);

        assertEquals(25, actual.size());
        for (int i = 0; i < 25; i++) {
            assertEquals((long) expected.get(i).getKey(), (long) actual.get(i).getKey());
        }
    }
}
