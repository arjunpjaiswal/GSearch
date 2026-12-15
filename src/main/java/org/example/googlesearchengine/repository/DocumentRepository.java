package org.example.googlesearchengine.repository;

import org.example.googlesearchengine.model.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    Optional<Document> findByUrl(String url);

    Boolean existsByUrl(String url);

    @Query("select count(d) as docCount, avg(d.docLength) as avgLength from Document d")
    CorpusStats corpusStats();

    @Query("select d.id from Document d where d.docLength is null")
    List<Long> findIdsWithoutDocLength();

    // "docLength is null" in the WHERE clause stops the backfill from overwriting a value
    // the indexer has just written.
    @Transactional
    @Modifying
    @Query("update Document d set d.docLength = :length where d.id = :id and d.docLength is null")
    int updateDocLength(@Param("id") Long id, @Param("length") int length);
}
