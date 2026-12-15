package org.example.googlesearchengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.googlesearchengine.model.Document;
import org.example.googlesearchengine.repository.DocumentRepository;
import org.example.googlesearchengine.repository.IndexEntryRepository;
import org.example.googlesearchengine.util.Tokenizer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class IndexerService {

    // tfidf_score is a legacy NOT NULL column. Ranking is BM25 computed at query time now,
    // so it is written as 0 until the column is dropped.
    private static final String INSERT_SQL =
            "INSERT INTO index_entries (term, document_id, term_freq, tfidf_score) VALUES (?, ?, ?, 0)";
    private static final int BATCH_SIZE = 1000;

    private final DocumentRepository documentRepository;
    private final IndexEntryRepository indexEntryRepository;
    private final Tokenizer tokenizer;
    private final SnippetService snippetService;
    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public void indexPage(String url, String title, String content) {
        List<String> tokens = tokenizer.tokenize(content);

        Document document = documentRepository.findByUrl(url)
                .orElseGet(() -> Document.builder().url(url).build());

        if (document.getId() != null) {
            indexEntryRepository.deleteByDocumentId(document.getId()); // re-index: drop old postings first
        }

        document.setTitle(title);
        document.setContent(content);
        document.setSnippet(snippetService.generateSnippet(content, List.of()));
        document.setDocLength(tokens.size());
        document.setCrawledAt(LocalDateTime.now());
        document = documentRepository.saveAndFlush(document);

        if (tokens.isEmpty()) {
            return;
        }

        Map<String, Integer> frequencies = new HashMap<>();
        for (String token : tokens) {
            frequencies.merge(token, 1, Integer::sum);
        }

        final Long documentId = document.getId();
        List<Map.Entry<String, Integer>> rows = new ArrayList<>(frequencies.entrySet());

        // JDBC batch instead of saveAll(): IDENTITY ids make Hibernate insert row by row.
        // Add rewriteBatchedStatements=true to the JDBC URL to turn this into multi-row inserts.
        jdbcTemplate.batchUpdate(INSERT_SQL, rows, BATCH_SIZE, (ps, row) -> {
            ps.setString(1, row.getKey());
            ps.setLong(2, documentId);
            ps.setLong(3, row.getValue());
        });

        log.info("Indexed {} terms ({} tokens) for: {}", rows.size(), tokens.size(), url);
    }
}
