package org.example.googlesearchengine.repository;

/** One row of a term's posting list: which document, how often, and how long that document is. */
public interface Posting {
    Long getDocumentId();

    Long getTermFreq();

    Integer getDocLength();
}
