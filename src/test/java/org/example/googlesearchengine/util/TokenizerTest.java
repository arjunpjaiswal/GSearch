package org.example.googlesearchengine.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenizerTest {

    private final Tokenizer tokenizer = new Tokenizer();

    @Test
    void lowercasesSplitsOnPunctuationAndDropsStopwords() {
        List<String> tokens = tokenizer.tokenize("The Boyer-Moore algorithm, is fast!");
        assertEquals(List.of("boyer", "moore", "algorithm", "fast"), tokens);
    }

    @Test
    void nullAndEmptyGiveNoTokens() {
        assertTrue(tokenizer.tokenize(null).isEmpty());
        assertTrue(tokenizer.tokenize("").isEmpty());
    }

    @Test
    void keepsRepeatedTokensSoTermFrequencyCanBeCounted() {
        assertEquals(List.of("java", "java", "spring"), tokenizer.tokenize("Java java Spring"));
    }

    @Test
    void dropsTokensLongerThanTheIndexColumn() {
        String junk = "a".repeat(200);
        assertEquals(List.of("java"), tokenizer.tokenize("java " + junk));
    }
}
