# GSearch — Mini Search Engine

A search engine built from scratch in Spring Boot: a multithreaded BFS web crawler, a custom inverted index with BM25 ranking (no Elasticsearch/Lucene), a paginated REST search API, and AI-generated result summaries powered by Groq, similar in spirit to Google's AI Overviews. It indexes a Wikipedia corpus of computer-science topics.

Built as a deep-dive learning project to understand how search engines actually work under the hood, rather than configuring an existing search platform.

---

## Live Demo

🔗 **[https://gsearch-19c9.onrender.com](https://gsearch-19c9.onrender.com)**

> First load may take 30-60 seconds if the server has been idle (free tier). Search for `java`, `algorithm`, `machine learning`, or `data structure`.

---

## Features

- **Multithreaded BFS web crawler** — Jsoup-based, 6-thread `ExecutorService` pool, atomic URL de-duplication, a bounded page budget, one crawl at a time, and a shared rate limiter across all threads
- **Inverted index** — custom-built, stored in a MySQL-compatible database, term → document mapping with a B-tree index on the term
- **BM25 ranking** — scored at query time from term frequency, document frequency and document length; top-K selected with a bounded heap; no external search library
- **Query-aware snippets** — each result shows the passage with the most query terms
- **Paginated REST search API** — multi-word queries, scores summed across terms, validated `page` and `size`
- **AI-generated summaries** — Groq produces a short overview from the top results on the first page (retrieval-augmented: the model is prompted to use only the retrieved results)
- **Protected crawl endpoint** — `POST /api/crawl` needs an admin key and only accepts English Wikipedia article URLs
- **Google-style frontend** — single HTML file, voice search, favicons, AI Overview box, pagination, XSS protection
- **Auto re-crawl** — scheduled background crawl at 2 AM daily
- **Evaluation harness** — a script that measures ranking quality (MRR) and latency on a fixed set of queries

---

## Tech Stack

| Layer | Technology |
|---|---|
| Backend | Spring Boot 3, Java 17 |
| Database | MySQL-compatible (Spring Data JPA / Hibernate, plus JDBC batch inserts). MySQL 8 locally, TiDB Cloud Starter in production |
| Crawling | Jsoup |
| AI Summary | Groq API (`openai/gpt-oss-20b`) via `RestTemplate`, with connect and read timeouts |
| Frontend | Plain HTML, CSS, JavaScript (no framework) |
| Build | Gradle |
| Hosting | Render (app) + TiDB Cloud Starter (database) |

---

## Architecture

```
User searches "spring boot"
        │
        ▼
 SearchController  (GET /api/search)
        │
        ▼
 SearchService
   1. Tokenize the query → ["spring", "boot"] (duplicates removed)
   2. Read corpus statistics: document count N and average document length
   3. For each term, read its posting list from index_entries (document id, term frequency, document length)
   4. Score each document with BM25 across all terms (idf from posting-list size, length-normalised tf)
   5. Keep the top (page+1)×size documents with a bounded min-heap, then slice the requested page
   6. Load only that page's Document rows (one query) and build query-aware snippets
   7. First page only: send the top 5 results to AISummaryService → Groq → AI summary
        │
        ▼
 SearchResponse (JSON) → rendered by index.html
```

```
CrawlerService  (BFS, 6 threads via ExecutorService)
   → one crawl at a time; a URL is claimed atomically before it is scheduled
   → only English Wikipedia articles are fetched (namespaces such as Talk:, Template:, Special: are skipped)
   → a shared limiter spaces request starts across all threads
   → IndexerService tokenizes the content and stores term frequencies and the document length
   → saves the Document and its index entries in one transaction (JDBC batch insert)
   → discovers links and submits new tasks to the pool, up to the page budget
```

**Core tables**

| Table | Purpose |
|---|---|
| `documents` | One row per crawled page — url, title, snippet, content, crawled_at, doc_length |
| `index_entries` | One row per unique word per document — term, document_id, term_freq (`tfidf_score` is a legacy column and is always 0) |

---

## Getting Started

### Prerequisites

- Java 17+
- MySQL 8 running locally (or any MySQL-compatible database)
- A free Groq API key — [console.groq.com](https://console.groq.com)

### 1. Clone and configure

```bash
git clone https://github.com/arjunpjaiswal/GSearch.git
cd GSearch
```

### 2. Set environment variables

This project reads secrets from environment variables — **no credentials are stored in the repository**.

```bash
export DB_URL="jdbc:mysql://localhost:3306/searchengine?createDatabaseIfNotExist=true"
export DB_USERNAME=root
export DB_PASSWORD=your_mysql_password
export GROQ_API_KEY=your_groq_api_key
export CRAWLER_ADMIN_KEY=a_long_random_string
```

`CRAWLER_ADMIN_KEY` is optional. If it is not set, manual crawls through the API are always rejected (the startup and scheduled crawls still work).

In IntelliJ: **Run/Debug Configurations → Modify options → Environment variables**
```
DB_URL=jdbc:mysql://localhost:3306/searchengine?createDatabaseIfNotExist=true;DB_USERNAME=root;DB_PASSWORD=your_password;GROQ_API_KEY=your_key;CRAWLER_ADMIN_KEY=your_admin_key
```

### 3. Run

```bash
./gradlew bootRun
```

On first launch with an empty database the crawler indexes up to 500 Wikipedia pages (a few minutes). Watch the console for `Crawl finished`. Launches with existing data skip the startup crawl.

On startup a background job also fills `doc_length` for any document indexed before BM25 was introduced; search treats a missing length as the corpus average until it finishes.

### 4. Search

Open `http://localhost:8080` and type a query — `java`, `algorithm`, `machine learning`, etc.

### Trigger a crawl manually (optional)

```http
POST http://localhost:8080/api/crawl
Content-Type: application/json
X-Admin-Key: <value of CRAWLER_ADMIN_KEY>

{
  "seedUrls": [
    "https://en.wikipedia.org/wiki/Java_(programming_language)",
    "https://en.wikipedia.org/wiki/Algorithm"
  ]
}
```

| Response | Meaning |
|---|---|
| `202 Accepted` | Crawl started; it continues in the background |
| `400 Bad Request` | A seed URL is missing, empty or not an English Wikipedia article |
| `403 Forbidden` | Missing or wrong `X-Admin-Key` (or no key configured) |
| `409 Conflict` | A crawl is already running |

---

## API Reference

**`GET /api/search`**

| Param | Type | Required | Default |
|---|---|---|---|
| `query` | string | yes | — |
| `page` | int | no | `0` |
| `size` | int | no | `10` (1–50) |
| `summary` | boolean | no | `true` (the AI overview is only generated for page 0) |

Invalid `page` or `size` values return `400`.

```json
{
  "query": "java",
  "aiSummary": "Java is a high-level, class-based, object-oriented programming language...",
  "totalResults": 137,
  "currentPage": 0,
  "pageSize": 10,
  "results": [
    {
      "title": "Java (programming language) - Wikipedia",
      "url": "https://en.wikipedia.org/wiki/Java_(programming_language)",
      "snippet": "Java is a high-level, class-based, object-oriented programming language...",
      "score": 4.82
    }
  ]
}
```

**`POST /api/crawl`** — see above. Requires the `X-Admin-Key` header.

---

## Configuration

All tunable values live in `application.properties`:

```properties
crawler.max.pages=500
crawler.politeness.delay=200
crawler.thread.pool.size=6
crawler.admin.key=${CRAWLER_ADMIN_KEY:}
search.default.page.size=10
search.summary.top.results=5
groq.model=openai/gpt-oss-20b
groq.max.tokens=1024
```

---

## Deployment (Render + TiDB Cloud)

Set these environment variables on the host (never commit them):

```
DB_URL=jdbc:mysql://<tidb-host>:4000/searchengine?sslMode=VERIFY_IDENTITY&rewriteBatchedStatements=true
DB_USERNAME=<user>
DB_PASSWORD=<password>
GROQ_API_KEY=<key>
CRAWLER_ADMIN_KEY=<long random string>
```

`rewriteBatchedStatements=true` turns the indexer's JDBC batches into multi-row inserts. If the driver reports a certificate error, `sslMode=REQUIRED` still encrypts the connection.

---

## How It Works

**Inverted Index** — every crawled page is tokenized into words. Each word maps to the documents containing it (`term → [doc1, doc7, doc23...]`). Looking up a term uses the B-tree index on `term` instead of scanning all pages; scoring then reads that term's posting list.

**BM25 Ranking** — each query term scores `idf × tf·(k1+1) / (tf + k1·(1 − b + b·docLen/avgDocLen))` with `k1 = 1.2` and `b = 0.75`. Rare terms count more, repeated terms saturate, and long pages are not unfairly favoured. Scores are computed at query time, so they never go stale as the corpus grows. Only the top K documents are kept, using a bounded heap with a deterministic tie-break so pagination is stable.

**Crawler concurrency** — a URL is claimed with `visited.add(url)` before it is scheduled, which makes de-duplication atomic. The number of scheduled pages is capped, so the task queue stays bounded. An `AtomicBoolean` allows one crawl at a time, and a pending-task counter marks when it has finished.

**RAG AI Summary** — the top 5 search results are sent to Groq as context, and the model is instructed to use only those results. That reduces, but does not eliminate, unsupported statements. The summary is generated for the first page only, and the Groq call has timeouts.

---

## Evaluation

`eval/Run-Eval.ps1` runs the queries in `eval/queries.csv` against a running instance and reports MRR@10, hit@1/3/10 and latency percentiles. Each query names the one page that should rank first.

```powershell
.\eval\Run-Eval.ps1 -BaseUrl http://localhost:8080 -OutFile eval\result.csv
```

Result on the 810-document corpus as it stood on 15 December 2026, with both runs against the same data on the same evening (17 queries on the seeded topics):

| Ranking | MRR@10 | Expected page at rank 1 | In top 3 | In top 10 |
|---|---|---|---|---|
| Previous (TF-IDF computed once at index time) | 0.566 | 8/17 | 10/17 | 15/17 |
| BM25 at query time | 0.873 | 14/17 | 16/17 | 16/17 |

The raw per-query results are in `eval/baseline.csv` and `eval/bm25.csv`.

Limits of this result: the query set is small, it only covers topics that were used as crawl seeds, and the crawl is not frozen (the nightly re-crawl keeps adding pages), so a later run on a different corpus will not match these numbers. The main article for the query `algorithm` still does not appear in the top 10, because short pages that repeat the word score higher than the long main article. A title boost is the planned fix.

Latency from a local machine mostly measures the round trips to the remote database, so compare MRR across builds rather than latency.

---

## Testing

Unit tests cover the BM25 scorer (checked against independently computed values), the top-K selection, the tokenizer and the snippet builder:

```bash
./gradlew test --tests "*Bm25ScorerTest" --tests "*TopKTest" --tests "*SnippetServiceTest" --tests "*TokenizerTest"
```

The default `contextLoads` test needs a reachable database and the environment variables above.

---

## Known Limitations

This is an MVP built to demonstrate core search engine mechanics, not a production system. Known gaps:

- **Wikipedia only** — the crawler is restricted to English Wikipedia articles. The index is not a general web index
- **No title or heading boost** — a long article whose title is the query can lose to short pages that mention it often
- **No crawl depth limit** — breadth-first crawling drifts away from the seed topics over a few hundred pages
- **No stemming** — "run" and "running" are indexed as different terms
- **No phrase search** — `"spring boot"` is not treated as an exact phrase
- **No robots.txt handling** — the crawler is limited to one allowlisted host and rate-limited, but it does not read `robots.txt`
- **Crawler state is in memory** — a restart loses the in-progress crawl, and there is no retry or dead-letter handling for failed pages
- **Scoring is in memory** — each query scores every matching document in the application, so very common terms and deep pages cost more; `page` and `size` are capped
- **No JavaScript rendering** — Jsoup cannot crawl pages that are built in the browser by React, Vue or Angular
- **Single node** — one application instance and one database

## Possible Next Steps

- Title and heading boost, with the length-normalisation weight tuned on the evaluation set
- Crawl depth limit and a switch for the scheduled crawl, so the evaluation corpus stays fixed
- A larger evaluation set that includes topics outside the crawl seeds
- `robots.txt` parsing and per-host rate limiting, then more sources
- A durable crawl queue with leases, retries with backoff and a dead-letter state
- Stemming and identifier-aware tokenizing
- Trie-based autocomplete from indexed terms
- Caching for frequent queries and summaries
- PageRank-style link authority combined with BM25

---

## Author

**Arjun Jaiswal**
B.Tech Information Technology — RCOEM (Ramdeobaba University), Nagpur — 2027

[GitHub](https://github.com/arjunpjaiswal) · [LinkedIn](https://www.linkedin.com/in/arjun-pankaj-jaiswal-b297752a2/)
