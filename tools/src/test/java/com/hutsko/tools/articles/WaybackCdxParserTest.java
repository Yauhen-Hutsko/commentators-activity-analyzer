package com.hutsko.tools.articles;

import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.time.YearMonth;
import java.util.List;

public class WaybackCdxParserTest {

    @Test
    public void parse_merges_url_variants_and_aggregates_captures() throws IOException {
        String json = "[[\"original\",\"timestamp\",\"statuscode\"],"
                + "[\"https://people.onliner.by/2020/08/15/miting\",\"20200815120000\",\"200\"],"
                + "[\"http://people.onliner.by:80/2020/08/15/miting/?utm_source=x\",\"20200816090000\",\"200\"],"
                + "[\"https://people.onliner.by/2020/08/15/Miting\",\"20210101000000\",\"404\"],"
                + "[\"https://people.onliner.by/2020/08/15/miting/comments\",\"20200815120000\",\"200\"],"
                + "[\"https://tech.onliner.by/2020/08/15/other\",\"20200815120000\",\"200\"],"
                + "[\"https://people.onliner.by/2020/08/16/revisit\",\"20200816000000\",\"-\"]]";

        List<WaybackArticle> articles = WaybackCdxParser.parse(json, "people");

        Assert.assertEquals(2, articles.size());
        WaybackArticle a = articles.get(0);
        Assert.assertEquals("https://people.onliner.by/2020/08/15/miting", a.getUrl());
        Assert.assertEquals("miting", a.getSlug());
        Assert.assertEquals(2, a.getOkCaptures());
        Assert.assertEquals(WaybackCdxParser.parseTimestamp("20200815120000"), a.getFirstOkCapture());
        Assert.assertEquals(WaybackCdxParser.parseTimestamp("20200816090000"), a.getLastOkCapture());
        Assert.assertEquals(Integer.valueOf(404), a.getLastCaptureStatus());

        WaybackArticle revisit = articles.get(1);
        Assert.assertEquals(0, revisit.getOkCaptures());
        Assert.assertNull(revisit.getLastCaptureStatus());
    }

    @Test
    public void parse_accepts_empty_response() throws IOException {
        Assert.assertTrue(WaybackCdxParser.parse("", "people").isEmpty());
        Assert.assertTrue(WaybackCdxParser.parse("[]", "people").isEmpty());
    }

    @Test
    public void normalize_rejects_foreign_hosts() {
        Assert.assertNull(WaybackCdxParser.normalize("https://example.com/2020/08/15/x"));
    }

    @Test
    public void requestUrl_queries_one_section_month() {
        Assert.assertEquals("https://web.archive.org/cdx/search/cdx?url=people.onliner.by/2020/08/"
                        + "&matchType=prefix&output=json&fl=original,timestamp,statuscode",
                WaybackCdxParser.requestUrl("people", YearMonth.of(2020, 8)));
    }
}
