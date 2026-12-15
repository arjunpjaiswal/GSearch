package org.example.googlesearchengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.googlesearchengine.dto.SearchResponse;
import org.example.googlesearchengine.dto.SearchResult;
import org.example.googlesearchengine.model.Document;
import org.example.googlesearchengine.repository.CorpusStats;
import org.example.googlesearchengine.repository.DocumentRepository;
import org.example.googlesearchengine.repository.IndexEntryRepository;
import org.example.googlesearchengine.repository.Posting;
import org.example.googlesearchengine.util.Bm25Scorer;
import org.example.googlesearchengine.util.Tokenizer;
import org.example.googlesearchengine.util.TopK;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SearchService {
    private final IndexEntryRepository indexEntryRepository;
    private final DocumentRepository documentRepository;
    private final Tokenizer tokenizer;
    private final SnippetService snippetService;
    private final AISummaryService aiSummaryService;

    @Value("${search.summary.top.results}")
    private int summaryTopResults;

    public SearchResponse search(String query, int page, int size, boolean includeSummary) {

        // 1. tokenize; duplicate query words must not count twice
        List<String> terms = tokenizer.tokenize(query).stream().distinct().toList();
        if (terms.isEmpty()) {
            return empty(query, page, size);
        }

        // 2. corpus statistics for BM25
        CorpusStats stats = documentRepository.corpusStats();
        long docCount = stats.getDocCount() == null ? 0 : stats.getDocCount();
        if (docCount == 0) {
            return empty(query, page, size);
        }
        double avgLength = (stats.getAvgLength() == null || stats.getAvgLength() <= 0) ? 1.0 : stats.getAvgLength();

        // 3. BM25: one posting-list read per term, document frequency = size of that list
        Map<Long, Double> scores = new HashMap<>();
        for (String term : terms) {
            List<Posting> postings = indexEntryRepository.findPostings(term);
            if (postings.isEmpty()) {
                continue;
            }
            double idf = Bm25Scorer.idf(docCount, postings.size());
            for (Posting p : postings) {
                double length = p.getDocLength() != null ? p.getDocLength() : avgLength; // not backfilled yet
                scores.merge(p.getDocumentId(), Bm25Scorer.termScore(p.getTermFreq(), length, avgLength, idf), Double::sum);
            }
        }

        // 4. top-K with a heap, then slice the requested page
        int offset = page * size;
        int k = (int) Math.min((long) scores.size(), (long) offset + size);
        List<Map.Entry<Long, Double>> top = TopK.top(scores, k);
        List<Map.Entry<Long, Double>> pageEntries = offset >= top.size()
                ? List.of()
                : top.subList(offset, top.size());

        // 5. one query for this page's documents, then build query-aware snippets
        List<Long> ids = pageEntries.stream().map(Map.Entry::getKey).toList();
        Map<Long, Document> documents = documentRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Document::getId, Function.identity()));

        List<SearchResult> results = new ArrayList<>();
        for (Map.Entry<Long, Double> entry : pageEntries) {
            Document doc = documents.get(entry.getKey());
            if (doc == null) {
                continue;
            }
            results.add(SearchResult.builder()
                    .title(doc.getTitle())
                    .url(doc.getUrl())
                    .snippet(snippetService.generateSnippet(doc.getContent(), terms))
                    .score(entry.getValue())
                    .build());
        }

        // 6. AI summary: first page only, from the top few results
        String aiSummary = null;
        if (includeSummary && page == 0 && !results.isEmpty()) {
            aiSummary = aiSummaryService.generateSummary(query,
                    results.subList(0, Math.min(summaryTopResults, results.size())));
        }

        return SearchResponse.builder()
                .query(query)
                .totalResults(scores.size())
                .currentPage(page)
                .pageSize(size)
                .results(results)
                .aiSummary(aiSummary)
                .build();
    }

    private SearchResponse empty(String query, int page, int size) {
        return SearchResponse.builder()
                .query(query)
                .totalResults(0)
                .currentPage(page)
                .pageSize(size)
                .results(new ArrayList<>())
                .build();
    }
}
