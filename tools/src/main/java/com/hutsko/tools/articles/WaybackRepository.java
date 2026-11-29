package com.hutsko.tools.articles;

import com.hutsko.db.PostgresConnector;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Persistence for {@code wayback_articles} / {@code wayback_scans} (schema in sql/wayback-schema.sql). */

public class WaybackRepository {
    static final String SNAPSHOT_OK = "ok";
    static final String SNAPSHOT_ERROR = "error";

    private static final String SCHEMA_RESOURCE = "/sql/wayback-schema.sql";
    private static final int INSERT_BATCH_SIZE = 1_000;

    private final PostgresConnector connector;

    public WaybackRepository(PostgresConnector connector) {
        this.connector = connector;
    }

    public void ensureSchema() {
        try (InputStream in = WaybackRepository.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + SCHEMA_RESOURCE);
            }
            connector.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + SCHEMA_RESOURCE, e);
        }
    }

    /** First fully covered sitemap month per section (see view sitemap_coverage). */
    public Map<String, LocalDate> coverage() {
        Map<String, LocalDate> result = new LinkedHashMap<>();
        connector.query("select section, covered_from from sitemap_coverage",
                rs -> result.put(rs.getString(1), rs.getDate(2).toLocalDate()));
        return result;
    }

    public boolean isScanned(String section, YearMonth month) {
        return connector.queryOne("select 1 from wayback_scans where section = ? and month = ?",
                rs -> 1, section, Date.valueOf(month.atDay(1))).isPresent();
    }

    /** Replaces the capture aggregates of the given URLs and records the scan. */
    public void saveScan(String section, YearMonth month, int captures, List<WaybackArticle> articles) {
        String sql = "insert into wayback_articles (url, section, slug, published_date, ok_captures,"
                + " first_ok_capture, last_ok_capture, last_capture, last_capture_status)"
                + " values (?, ?, ?, ?, ?, ?, ?, ?, ?)"
                + " on conflict (url) do update set ok_captures = excluded.ok_captures,"
                + " first_ok_capture = excluded.first_ok_capture, last_ok_capture = excluded.last_ok_capture,"
                + " last_capture = excluded.last_capture, last_capture_status = excluded.last_capture_status";
        List<Object[]> batch = new ArrayList<>(INSERT_BATCH_SIZE);
        for (WaybackArticle a : articles) {
            batch.add(new Object[]{a.getUrl(), a.getSection(), a.getSlug(), a.getPublishedDate(), a.getOkCaptures(),
                    a.getFirstOkCapture(), a.getLastOkCapture(), a.getLastCapture(), a.getLastCaptureStatus()});
            if (batch.size() == INSERT_BATCH_SIZE) {
                connector.batchUpdate(sql, batch);
                batch.clear();
            }
        }
        connector.batchUpdate(sql, batch);
        connector.update("insert into wayback_scans (section, month, captures, urls) values (?, ?, ?, ?)"
                        + " on conflict (section, month) do update set captures = excluded.captures,"
                        + " urls = excluded.urls, scanned_at = now()",
                section, Date.valueOf(month.atDay(1)), captures, articles.size());
    }

    /** A deleted candidate whose archived page has not been parsed yet. */
    public static final class SnapshotTask {
        public final String url;
        public final String waybackTimestamp;

        SnapshotTask(String url, String waybackTimestamp) {
            this.url = url;
            this.waybackTimestamp = waybackTimestamp;
        }
    }

    public List<SnapshotTask> nextSnapshots(int limit, int maxAttempts, List<String> sections) {
        String sql = "select url, to_char(first_ok_capture at time zone 'UTC', 'YYYYMMDDHH24MISS') from deleted_articles"
                + " where snapshot_status <> ? and snapshot_attempts < ? and section = any(?)"
                + " order by published_date, url limit ?";
        return connector.query(sql, rs -> new SnapshotTask(rs.getString(1), rs.getString(2)),
                SNAPSHOT_OK, maxAttempts, sections.toArray(new String[0]), limit);
    }

    public void saveSnapshot(String url, ArticleDetails d) {
        String sql = "update wayback_articles set post_id = ?, title = ?, published_at = ?, authors = ?,"
                + " categories = ?, tags = ?, word_count = ?, views = ?, snapshot_status = ?,"
                + " snapshot_attempts = snapshot_attempts + 1, snapshot_error = null, snapshot_fetched_at = now()"
                + " where url = ?";
        connector.update(sql, d.getPostId(), d.getTitle(), d.getPublishedAt(), d.getAuthors(), d.getCategories(),
                d.getTags(), d.getWordCount(), d.getViews(), SNAPSHOT_OK, url);
    }

    public void markSnapshotFailed(String url, String error) {
        String truncated = error == null ? null : error.substring(0, Math.min(error.length(), 1_000));
        connector.update("update wayback_articles set snapshot_status = ?, snapshot_attempts = snapshot_attempts + 1,"
                + " snapshot_error = ?, snapshot_fetched_at = now() where url = ?", SNAPSHOT_ERROR, truncated, url);
    }

    public Map<String, Long> summary() {
        Map<String, Long> counts = new LinkedHashMap<>();
        connector.query("select count(*) from wayback_articles", rs -> counts.put("wayback_urls", rs.getLong(1)));
        connector.query("select count(*) from deleted_articles", rs -> counts.put("deleted", rs.getLong(1)));
        connector.query("select count(*) from deleted_articles where snapshot_status = 'ok'",
                rs -> counts.put("deleted_with_snapshot", rs.getLong(1)));
        return counts;
    }
}
