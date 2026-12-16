package org.example.googlesearchengine.util;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Selects the k best-scoring entries in O(n log k) with a bounded min-heap,
 * instead of sorting every match.
 *
 * Ordering is score descending, then key ascending. The key tie-break keeps
 * pagination stable: equal scores can never swap places between two requests.
 */
public final class TopK {

    private TopK() {
    }

    public static <K extends Comparable<K>> List<Map.Entry<K, Double>> top(Map<K, Double> scores, int k) {
        List<Map.Entry<K, Double>> result = new ArrayList<>();
        if (k <= 0 || scores.isEmpty()) {
            return result;
        }

        Comparator<Map.Entry<K, Double>> best = (a, b) -> {
            int byScore = Double.compare(b.getValue(), a.getValue());
            return byScore != 0 ? byScore : a.getKey().compareTo(b.getKey());
        };

        // head of the heap is the WORST entry kept so far
        PriorityQueue<Map.Entry<K, Double>> heap =
                new PriorityQueue<>(Math.min(k, scores.size()) + 1, best.reversed());

        for (Map.Entry<K, Double> e : scores.entrySet()) {
            Map.Entry<K, Double> candidate = new AbstractMap.SimpleImmutableEntry<>(e.getKey(), e.getValue());
            if (heap.size() < k) {
                heap.add(candidate);
            } else if (best.compare(candidate, heap.peek()) < 0) {
                heap.poll();
                heap.add(candidate);
            }
        }

        result.addAll(heap);
        result.sort(best);
        return result;
    }
}
