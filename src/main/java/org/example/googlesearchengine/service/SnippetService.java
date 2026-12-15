package org.example.googlesearchengine.service;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Builds a result snippet: the 30-word window of the page that contains the most
 * distinct query terms. Falls back to the start of the page when nothing matches.
 */
@Component
public class SnippetService {

    static final int WINDOW_WORDS = 30;
    static final int MAX_CHARS = 280;

    /**
     * @param content    full page text
     * @param queryTerms lower-case terms as produced by the Tokenizer (may be empty)
     */
    public String generateSnippet(String content, Collection<String> queryTerms) {
        if (content == null || content.isBlank()) {
            return "";
        }

        String[] words = content.trim().split("\\s+");
        int windowSize = Math.min(WINDOW_WORDS, words.length);
        int start = bestWindowStart(words, windowSize, queryTerms);
        int end = Math.min(words.length, start + windowSize);

        StringBuilder sb = new StringBuilder();
        if (start > 0) {
            sb.append("... ");
        }
        for (int i = start; i < end; i++) {
            if (i > start) {
                sb.append(' ');
            }
            sb.append(words[i]);
        }

        boolean truncated = false;
        if (sb.length() > MAX_CHARS) {
            sb.setLength(MAX_CHARS);
            truncated = true;
        }
        if (truncated || end < words.length) {
            sb.append("...");
        }
        return sb.toString();
    }

    /** Sliding window over the words; returns the start of the first window with the most distinct terms. */
    private int bestWindowStart(String[] words, int windowSize, Collection<String> queryTerms) {
        if (queryTerms == null || queryTerms.isEmpty()) {
            return 0;
        }

        Map<String, Integer> termId = new HashMap<>();
        for (String term : queryTerms) {
            termId.putIfAbsent(term, termId.size());
        }

        int[] wordTerm = new int[words.length];
        for (int i = 0; i < words.length; i++) {
            wordTerm[i] = matchTerm(words[i], termId);
        }

        int[] counts = new int[termId.size()];
        int distinct = 0;
        int bestDistinct = 0;
        int bestStart = 0;

        for (int i = 0; i < words.length; i++) {
            int added = wordTerm[i];
            if (added >= 0 && counts[added]++ == 0) {
                distinct++;
            }
            if (i >= windowSize) {
                int removed = wordTerm[i - windowSize];
                if (removed >= 0 && --counts[removed] == 0) {
                    distinct--;
                }
            }
            if (i >= windowSize - 1 && distinct > bestDistinct) {
                bestDistinct = distinct;
                bestStart = i - windowSize + 1;
            }
        }
        return bestStart;
    }

    /** Returns the id of the first query term found in this word, or -1. Handles "string-search" style words. */
    private static int matchTerm(String word, Map<String, Integer> termId) {
        int n = word.length();
        int i = 0;
        while (i < n) {
            while (i < n && !isAlnum(word.charAt(i))) {
                i++;
            }
            int s = i;
            while (i < n && isAlnum(word.charAt(i))) {
                i++;
            }
            if (i > s) {
                Integer id = termId.get(word.substring(s, i).toLowerCase(Locale.ROOT));
                if (id != null) {
                    return id;
                }
            }
        }
        return -1;
    }

    private static boolean isAlnum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }
}
