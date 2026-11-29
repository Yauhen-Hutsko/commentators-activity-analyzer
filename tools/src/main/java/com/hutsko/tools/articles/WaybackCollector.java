package com.hutsko.tools.articles;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * Finds onliner.by articles that were deleted from the site, using only the Internet Archive:
 * <ol>
 *     <li><b>scan</b>: one CDX query per section and month lists every archived article URL
 *     ({@code wayback_articles}); the {@code deleted_articles} view keeps those absent from the sitemap;</li>
 *     <li><b>snapshots</b>: for each deleted candidate, the first archived HTTP 200 copy is downloaded
 *     ({@code web.archive.org/web/<ts>id_/<url>}) and parsed for title, authors, tags and post id.</li>
 * </ol>
 * Requires the {@code articles} table to be discovered from sitemaps first. Resumable at any point.
 */
public class WaybackCollector implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(WaybackCollector.class);
    private static final int BATCH = 200;

    public static final class Options {
        /** Inclusive year bounds for the scan; null = from the sitemap coverage start / up to now. */
        public Integer fromYear;
        public Integer toYear;
        public List<String> sections = ArticlesCrawler.DEFAULT_SECTIONS;
        /** archive.org throttles bursts; ~15 requests per minute is safe. */
        public long pauseMillis = 4_000;
        public int maxAttempts = 3;
        public boolean scan = true;
        public boolean snapshots = true;
        /** Re-query months that were already scanned. */
        public boolean rescan = false;
        /** Stop the snapshot phase after this many pages (0 = no limit); handy for trial runs. */
        public int limit = 0;
    }

    private final Options options;
    private final WaybackRepository repository;
    private final PageFetcher fetcher;
    private volatile boolean stopRequested;

    public WaybackCollector(Options options, WaybackRepository repository, PageFetcher fetcher) {
        this.options = options;
        this.repository = repository;
        this.fetcher = fetcher;
    }

    public void requestStop() {
        stopRequested = true;
    }

    @Override
    public void run() {
        try {
            repository.ensureSchema();
            if (options.scan) {
                scan();
            }
            if (options.snapshots) {
                snapshots();
            }
            log.info("Done. {}", repository.summary());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("Interrupted. {}", repository.summary());
        }
    }

    private void scan() throws InterruptedException {
        Map<String, LocalDate> coverage = repository.coverage();
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        for (String section : options.sections) {
            LocalDate coveredFrom = coverage.get(section);
            if (coveredFrom == null) {
                log.warn("No sitemap articles for section {}; run ArticlesCrawlerCli --discover-only first", section);
                continue;
            }
            YearMonth from = YearMonth.from(coveredFrom);
            if (options.fromYear != null && options.fromYear > from.getYear()) {
                from = YearMonth.of(options.fromYear, 1);
            }
            YearMonth to = options.toYear == null || options.toYear >= lastMonth.getYear()
                    ? lastMonth : YearMonth.of(options.toYear, 12);
            log.info("Scanning {} from {} to {} (sitemap complete from {})", section, from, to, coveredFrom);
            for (YearMonth month = from; !month.isAfter(to); month = month.plusMonths(1)) {
                if (shouldStop()) {
                    return;
                }
                if (!options.rescan && repository.isScanned(section, month)) {
                    continue;
                }
                scanMonth(section, month);
                Thread.sleep(options.pauseMillis);
            }
        }
    }

    private void scanMonth(String section, YearMonth month) {
        String url = WaybackCdxParser.requestUrl(section, month);
        try {
            PageFetcher.Result result = fetcher.get(url);
            if (result.getStatus() != 200) {
                log.warn("CDX {} {} returned HTTP {}, will retry on next run", section, month, result.getStatus());
                return;
            }
            List<WaybackArticle> articles = WaybackCdxParser.parse(result.getBody(), section);
            int captures = articles.stream().mapToInt(a -> a.getOkCaptures()).sum();
            repository.saveScan(section, month, captures, articles);
            log.info("CDX {} {}: {} archived article URLs", section, month, articles.size());
        } catch (IOException | InterruptedException | RuntimeException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                return;
            }
            log.warn("CDX {} {} failed: {}, will retry on next run", section, month, e.toString());
        }
    }

    private void snapshots() throws InterruptedException {
        int done = 0;
        while (!shouldStop()) {
            List<WaybackRepository.SnapshotTask> tasks = repository.nextSnapshots(BATCH, options.maxAttempts, options.sections);
            if (tasks.isEmpty()) {
                return;
            }
            for (WaybackRepository.SnapshotTask task : tasks) {
                if (shouldStop() || (options.limit > 0 && done >= options.limit)) {
                    return;
                }
                fetchSnapshot(task);
                if (++done % 50 == 0) {
                    log.info("Parsed {} archived pages. {}", done, repository.summary());
                }
                Thread.sleep(options.pauseMillis);
            }
        }
    }

    private void fetchSnapshot(WaybackRepository.SnapshotTask task) throws InterruptedException {
        // "id_" returns the original page bytes without the Wayback toolbar or rewritten links.
        String snapshotUrl = "https://web.archive.org/web/" + task.waybackTimestamp + "id_/" + task.url;
        try {
            PageFetcher.Result result = fetcher.get(snapshotUrl);
            if (result.getStatus() != 200) {
                repository.markSnapshotFailed(task.url, "HTTP " + result.getStatus());
                return;
            }
            repository.saveSnapshot(task.url, ArticlePageParser.parse(result.getBody(), task.url));
        } catch (IOException | RuntimeException e) {
            log.warn("Snapshot {} failed: {}", snapshotUrl, e.toString());
            repository.markSnapshotFailed(task.url, e.toString());
        }
    }

    private boolean shouldStop() {
        return stopRequested || Thread.currentThread().isInterrupted();
    }
}
