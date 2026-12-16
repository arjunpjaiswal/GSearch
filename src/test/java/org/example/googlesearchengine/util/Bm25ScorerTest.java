package org.example.googlesearchengine.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Bm25ScorerTest {

    // Reference values computed independently with Python from the BM25 formula.
    @Test
    void idfMatchesReference() {
        assertEquals(2.2637452596777816, Bm25Scorer.idf(100, 10), 1e-9);
        assertEquals(6.503289671207057, Bm25Scorer.idf(1000, 1), 1e-9);
    }

    @Test
    void idfIsNeverNegativeEvenForTermInEveryDocument() {
        assertEquals(0.004962789342129097, Bm25Scorer.idf(100, 100), 1e-9);
        assertTrue(Bm25Scorer.idf(100, 100) > 0);
        // docFreq larger than docCount (stale count) must not produce NaN
        assertTrue(Bm25Scorer.idf(100, 120) > 0);
    }

    @Test
    void rareTermsOutweighCommonTerms() {
        assertTrue(Bm25Scorer.idf(1000, 1) > Bm25Scorer.idf(1000, 900));
    }

    @Test
    void termScoreMatchesReference() {
        double idf = Bm25Scorer.idf(100, 10);
        assertEquals(3.5573139794936566, Bm25Scorer.termScore(3, 100, 100, idf), 1e-9);
        assertEquals(2.9295526889947765, Bm25Scorer.termScore(3, 200, 100, idf), 1e-9);
    }

    @Test
    void longerDocumentScoresLowerForSameTermFrequency() {
        double idf = Bm25Scorer.idf(100, 10);
        assertTrue(Bm25Scorer.termScore(3, 50, 100, idf) > Bm25Scorer.termScore(3, 400, 100, idf));
    }

    @Test
    void termFrequencySaturates() {
        double idf = Bm25Scorer.idf(100, 10);
        double firstGain = Bm25Scorer.termScore(2, 100, 100, idf) - Bm25Scorer.termScore(1, 100, 100, idf);
        double laterGain = Bm25Scorer.termScore(11, 100, 100, idf) - Bm25Scorer.termScore(10, 100, 100, idf);
        assertTrue(firstGain > laterGain);
    }

    @Test
    void zeroTermFrequencyScoresZero() {
        assertEquals(0.0, Bm25Scorer.termScore(0, 100, 100, 2.0), 0.0);
    }

    @Test
    void zeroAverageLengthDoesNotProduceNaN() {
        double score = Bm25Scorer.termScore(2, 10, 0, 1.5);
        assertTrue(score > 0 && !Double.isNaN(score));
    }
}
