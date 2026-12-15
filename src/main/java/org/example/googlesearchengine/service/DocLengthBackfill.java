package org.example.googlesearchengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.googlesearchengine.repository.DocumentRepository;
import org.example.googlesearchengine.repository.IndexEntryRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * One-off, idempotent job: documents indexed before BM25 have no doc_length.
 * It fills the gap from the stored postings, in the background so startup is not delayed.
 * Until it finishes, search treats a missing length as the corpus average.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DocLengthBackfill {

    private final DocumentRepository documentRepository;
    private final IndexEntryRepository indexEntryRepository;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        CompletableFuture.runAsync(this::run);
    }

    void run() {
        try {
            List<Long> ids = documentRepository.findIdsWithoutDocLength();
            if (ids.isEmpty()) {
                return;
            }
            log.info("Backfilling doc_length for {} documents", ids.size());
            int done = 0;
            for (Long id : ids) {
                long length = indexEntryRepository.sumTermFreqByDocumentId(id);
                documentRepository.updateDocLength(id, (int) length);
                if (++done % 100 == 0) {
                    log.info("doc_length backfill: {}/{}", done, ids.size());
                }
            }
            log.info("doc_length backfill finished");
        } catch (Exception e) {
            log.error("doc_length backfill failed: {}", e.getMessage());
        }
    }
}
