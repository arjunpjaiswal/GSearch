package org.example.googlesearchengine.util;

/**
 * Okapi BM25 term scoring (Lucene-style IDF, which never goes negative).
 *
 * score(term, doc) = idf * tf * (k1 + 1) / (tf + k1 * (1 - b + b * docLen / avgDocLen))
 *
 * Pure functions, no framework dependencies, so they are trivial to unit test.
 */
public final class Bm25Scorer {

    public static final double K1 = 1.2;
    public static final double B = 0.75;

    private Bm25Scorer() {
    }

    /** Inverse document frequency of a term that appears in docFreq of docCount documents. */
    public static double idf(long docCount, long docFreq) {
        long n = Math.max(docCount, docFreq); // guards against a stale count
        return Math.log(1.0 + (n - docFreq + 0.5) / (docFreq + 0.5));
    }

    /** Contribution of one term to one document's score. */
    public static double termScore(double tf, double docLength, double avgDocLength, double idf) {
        if (tf <= 0) {
            return 0.0;
        }
        double lengthNorm = avgDocLength > 0 ? 1.0 - B + B * (docLength / avgDocLength) : 1.0;
        return idf * (tf * (K1 + 1.0)) / (tf + K1 * lengthNorm);
    }
}
