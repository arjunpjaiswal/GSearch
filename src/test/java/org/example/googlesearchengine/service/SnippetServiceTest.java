package org.example.googlesearchengine.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnippetServiceTest {

    private final SnippetService service = new SnippetService();

    private static String filler(int words, String word) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words; i++) {
            sb.append(word).append(' ');
        }
        return sb.toString();
    }

    @Test
    void nullOrBlankContentGivesEmptySnippet() {
        assertEquals("", service.generateSnippet(null, List.of("java")));
        assertEquals("", service.generateSnippet("   ", List.of("java")));
    }

    @Test
    void shortContentIsReturnedWhole() {
        assertEquals("Java is a language", service.generateSnippet("Java is a language", List.of("java")));
    }

    @Test
    void picksTheWindowContainingTheQueryTerms() {
        String content = filler(200, "lorem") + "the quick sorting algorithm runs fast " + filler(200, "ipsum");

        String snippet = service.generateSnippet(content, List.of("sorting", "algorithm"));

        assertTrue(snippet.contains("sorting algorithm"));
        assertTrue(snippet.startsWith("... "));
        assertTrue(snippet.endsWith("..."));
    }

    @Test
    void prefersTheWindowWithMoreDistinctTerms() {
        // 'graph' appears alone early, 'graph theory' together later
        String content = "graph " + filler(100, "pad") + "graph theory basics " + filler(100, "pad");

        String snippet = service.generateSnippet(content, List.of("graph", "theory"));

        assertTrue(snippet.contains("graph theory"));
    }

    @Test
    void fallsBackToTheStartWhenNothingMatches() {
        String content = "Alpha beta gamma " + filler(200, "delta");

        String snippet = service.generateSnippet(content, List.of("zebra"));

        assertTrue(snippet.startsWith("Alpha beta gamma"));
        assertFalse(snippet.startsWith("..."));
    }

    @Test
    void emptyQueryTermsFallBackToTheStart() {
        String snippet = service.generateSnippet("One two three " + filler(100, "x"), List.of());
        assertTrue(snippet.startsWith("One two three"));
    }

    @Test
    void matchesAreCaseInsensitiveAndSeeInsideHyphenatedWords() {
        String content = filler(150, "lorem") + "A Boyer-Moore String-Search method " + filler(150, "ipsum");

        String snippet = service.generateSnippet(content, List.of("string", "search"));

        assertTrue(snippet.contains("String-Search"));
    }

    @Test
    void snippetNeverExceedsTheLengthCap() {
        String longWords = filler(60, "supercalifragilisticexpialidocious");

        String snippet = service.generateSnippet(longWords, List.of("supercalifragilisticexpialidocious"));

        assertTrue(snippet.length() <= SnippetService.MAX_CHARS + 3);
    }
}
