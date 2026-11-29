package com.hutsko.tools.articles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds Wayback Machine CDX queries for one section-month of onliner.by article URLs and turns the
 * JSON response ({@code [["original","timestamp","statuscode"], [...], ...]}) into per-article aggregates.
 * Archived URL variants (http, :80, query strings, trailing slash, upper case) collapse to the canonical
 * {@code https://<section>.onliner.by/YYYY/MM/DD/slug} form used in the {@code articles} table.
 */
public final class WaybackCdxParser {
    private static final String ENDPOINT = "https://web.archive.org/cdx/search/cdx";
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private WaybackCdxParser() {
    }

    public static String requestUrl(String section, YearMonth month) {
        return ENDPOINT + "?url=" + section + ".onliner.by/" + month.getYear() + "/"
                + String.format("%02d", month.getMonthValue()) + "/"
                + "&matchType=prefix&output=json&fl=original,timestamp,statuscode";
    }

    /** Captures of article URLs in {@code section}; other URLs (images, comments pages, other hosts) are skipped. */
    public static List<WaybackArticle> parse(String json, String section) throws IOException {
        JsonNode root = json == null || json.trim().isEmpty() ? MAPPER.createArrayNode() : MAPPER.readTree(json);
        if (!root.isArray()) {
            throw new IOException("Unexpected CDX response: " + abbreviate(json));
        }
        Map<String, WaybackArticle> byUrl = new LinkedHashMap<>();
        for (int i = 1; i < root.size(); i++) { // row 0 is the header
            JsonNode row = root.get(i);
            if (!row.isArray() || row.size() < 3) {
                continue;
            }
            OffsetDateTime timestamp = parseTimestamp(row.get(1).asText());
            String url = normalize(row.get(0).asText());
            SitemapEntry entry = url == null || timestamp == null
                    ? null : SitemapParser.toEntry(url, null, section, null, null);
            if (entry == null) {
                continue;
            }
            byUrl.computeIfAbsent(entry.getUrl(), u -> new WaybackArticle(entry))
                    .addCapture(timestamp, parseStatus(row.get(2).asText()));
        }
        return new ArrayList<>(byUrl.values());
    }

    /** Canonical article URL form, or null when the value is not an onliner.by URL. */
    static String normalize(String original) {
        String url = original.trim();
        int cut = indexOfAny(url, '?', '#');
        if (cut >= 0) {
            url = url.substring(0, cut);
        }
        url = url.replaceFirst("^(?i)https?://", "");
        int slash = url.indexOf('/');
        String host = (slash < 0 ? url : url.substring(0, slash)).toLowerCase(Locale.ROOT).replaceFirst(":(80|443)$", "");
        if (!host.endsWith(".onliner.by")) {
            return null;
        }
        String path = slash < 0 ? "" : url.substring(slash).toLowerCase(Locale.ROOT);
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return "https://" + host + path;
    }

    static OffsetDateTime parseTimestamp(String value) {
        try {
            return LocalDateTime.parse(value, TIMESTAMP).atOffset(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static Integer parseStatus(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null; // "-" for revisit records
        }
    }

    private static int indexOfAny(String s, char a, char b) {
        int ia = s.indexOf(a);
        int ib = s.indexOf(b);
        return ia < 0 ? ib : (ib < 0 ? ia : Math.min(ia, ib));
    }

    private static String abbreviate(String value) {
        return value.length() > 200 ? value.substring(0, 200) + "..." : value;
    }
}
