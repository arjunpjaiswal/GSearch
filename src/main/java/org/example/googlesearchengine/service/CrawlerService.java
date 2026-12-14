package org.example.googlesearchengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Slf4j
public class CrawlerService {

    private final IndexerService indexerService;
    private final ExecutorService executorService;

    private final Set<String> visited = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicInteger scheduled = new AtomicInteger();
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicInteger crawledCount = new AtomicInteger();
    private long nextSlot = System.nanoTime();

    @Value("${crawler.max.pages}")
    private int maxPages;

    @Value("${crawler.politeness.delay}")
    private int politenessDelay;

    /** Returns false if a crawl is already running. */
    public boolean startCrawl(List<String> seedUrls) {
        if (!running.compareAndSet(false, true)) {
            log.warn("Crawl already running, request ignored");
            return false;
        }
        visited.clear();
        scheduled.set(0);
        crawledCount.set(0);
        pending.set(1); // held while seeding, so the crawl cannot finish early
        try {
            seedUrls.stream().filter(this::isAllowed).forEach(this::schedule);
        } finally {
            done();
        }
        return true;
    }

    public boolean isAllowed(String url) {
        if (url == null) return false;
        try {
            URI uri = URI.create(url);
            String path = uri.getPath();
            return "https".equals(uri.getScheme())
                    && "en.wikipedia.org".equals(uri.getHost())
                    && uri.getQuery() == null
                    && uri.getFragment() == null
                    && path != null
                    && path.startsWith("/wiki/")
                    && !path.substring("/wiki/".length()).matches("(?i)(talk|user|template|special|help|wikipedia|file|category|portal|[a-z]+_talk):.*");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void schedule(String url) {
        if (!visited.add(url)) return;                       // atomic de-duplication
        if (scheduled.incrementAndGet() > maxPages) return;  // bounds pages and queue
        pending.incrementAndGet();
        executorService.execute(() -> {
            try {
                crawlUrl(url);
            } finally {
                done();
            }
        });
    }

    private void done() {
        if (pending.decrementAndGet() == 0) {
            log.info("Crawl finished, {} pages indexed", crawledCount.get());
            running.set(false);
        }
    }

    /** One shared limiter: request starts are spaced out across all threads. */
    private void awaitTurn() throws InterruptedException {
        long wait;
        synchronized (this) {
            long now = System.nanoTime();
            long slot = Math.max(now, nextSlot);
            nextSlot = slot + TimeUnit.MILLISECONDS.toNanos(politenessDelay);
            wait = slot - now;
        }
        TimeUnit.NANOSECONDS.sleep(wait); // sleep outside the lock
    }

    private void crawlUrl(String url) {
        try {
            awaitTurn();

            org.jsoup.nodes.Document jsoupDoc = Jsoup.connect(url)
                    .userAgent("MiniSearchBot/1.0 (+https://github.com/arjunpjaiswal/GSearch)")
                    .timeout(5000)
                    .get();

            if (!isAllowed(jsoupDoc.location())) return; // redirected elsewhere

            String content = jsoupDoc.select("div#mw-content-text").text();
            if (content.isBlank()) return;

            indexerService.indexPage(url, jsoupDoc.title(), content);
            log.info("Crawled [{}/{}]: {}", crawledCount.incrementAndGet(), maxPages, url);

            for (Element link : jsoupDoc.select("a[href]")) {
                String nextUrl = link.absUrl("href").split("#", 2)[0];
                if (isAllowed(nextUrl)) schedule(nextUrl);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("Failed to crawl: {} → {}", url, e.getMessage());
        }
    }
}
