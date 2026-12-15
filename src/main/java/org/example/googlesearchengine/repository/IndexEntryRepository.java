package org.example.googlesearchengine.repository;

import org.example.googlesearchengine.model.IndexEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface IndexEntryRepository extends JpaRepository<IndexEntry, Long> {

    /** Posting list for one term: plain columns only, no entities and no lazy proxies. */
    @Query("select d.id as documentId, e.termFreq as termFreq, d.docLength as docLength "
            + "from IndexEntry e join e.document d where e.term = :term")
    List<Posting> findPostings(@Param("term") String term);

    @Query("select coalesce(sum(e.termFreq), 0L) from IndexEntry e where e.document.id = :documentId")
    long sumTermFreqByDocumentId(@Param("documentId") Long documentId);

    // Bulk delete: one statement, executed immediately (a derived deleteBy loads and removes row by row).
    @Transactional
    @Modifying
    @Query("delete from IndexEntry e where e.document.id = :documentId")
    int deleteByDocumentId(@Param("documentId") Long documentId);
}
