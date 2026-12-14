package org.example.googlesearchengine.controller;

import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.RequestHeader;
import org.example.googlesearchengine.service.CrawlerService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class CrawlerController {

    private final CrawlerService crawlerService;

    @Value("${crawler.admin.key:}")
    private String adminKey;

    @PostMapping("/crawl")
    public ResponseEntity<String> startCrawl(
            @RequestHeader(value = "X-Admin-Key", required = false) String key,
            @RequestBody CrawlRequest request) {

        // fails closed: with no key configured, nobody can start a crawl
        if (adminKey.isBlank() || key == null || !MessageDigest.isEqual(
                adminKey.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }

        if (request.getSeedUrls() == null || request.getSeedUrls().isEmpty()) {
            return ResponseEntity.badRequest().body("Seed URLs must not be empty");
        }

        if (!request.getSeedUrls().stream().allMatch(crawlerService::isAllowed)) {
            return ResponseEntity.badRequest().body("Only https://en.wikipedia.org/wiki/ articles are allowed");
        }

        log.info("Crawl request received — seeds: {}", request.getSeedUrls());

        if (!crawlerService.startCrawl(request.getSeedUrls())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("A crawl is already running");
        }

        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body("Crawl started for " + request.getSeedUrls().size() + " seed URL(s)");
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class CrawlRequest {
        private List<String> seedUrls;
    }
}