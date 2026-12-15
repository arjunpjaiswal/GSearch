package org.example.googlesearchengine.repository;

/** Corpus-level numbers BM25 needs: N and the average document length. */
public interface CorpusStats {
    Long getDocCount();

    Double getAvgLength();
}
