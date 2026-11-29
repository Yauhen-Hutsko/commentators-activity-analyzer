package com.hutsko.tools.articles;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** All Wayback captures of one article URL, aggregated. */
public final class WaybackArticle {
    private final String url;
    private final String section;
    private final String slug;
    private final LocalDate publishedDate;
    int okCaptures;
    OffsetDateTime firstOkCapture;
    OffsetDateTime lastOkCapture;
    OffsetDateTime lastCapture;
    Integer lastCaptureStatus;

    WaybackArticle(SitemapEntry entry) {
        this.url = entry.getUrl();
        this.section = entry.getSection();
        this.slug = entry.getSlug();
        this.publishedDate = entry.getPublishedDate();
    }

    void addCapture(OffsetDateTime timestamp, Integer status) {
        if (status != null && status == 200) {
            okCaptures++;
            if (firstOkCapture == null || timestamp.isBefore(firstOkCapture)) {
                firstOkCapture = timestamp;
            }
            if (lastOkCapture == null || timestamp.isAfter(lastOkCapture)) {
                lastOkCapture = timestamp;
            }
        }
        if (lastCapture == null || !timestamp.isBefore(lastCapture)) {
            lastCapture = timestamp;
            lastCaptureStatus = status;
        }
    }

    public String getUrl() {
        return url;
    }

    public String getSection() {
        return section;
    }

    public String getSlug() {
        return slug;
    }

    public LocalDate getPublishedDate() {
        return publishedDate;
    }

    public int getOkCaptures() {
        return okCaptures;
    }

    public OffsetDateTime getFirstOkCapture() {
        return firstOkCapture;
    }

    public OffsetDateTime getLastOkCapture() {
        return lastOkCapture;
    }

    public OffsetDateTime getLastCapture() {
        return lastCapture;
    }

    public Integer getLastCaptureStatus() {
        return lastCaptureStatus;
    }
}
