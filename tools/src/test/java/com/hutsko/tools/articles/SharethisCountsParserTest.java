package com.hutsko.tools.articles;

import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;

public class SharethisCountsParserTest {

    @Test
    public void parse_maps_all_reactions_and_share_clicks() throws IOException {
        String jsonp = "(function(){cb({\"reactions\":{\"all\":31,\"astonished\":1,\"heart_eyes\":10,\"laughing\":6,"
                + "\"slight_smile\":4,\"sob\":10},\"clicks\":{\"all\":44,\"mail_ru\":1,\"vkontakte\":43},"
                + "\"total\":75,\"ourl\":\"https://auto.onliner.by/2026/11/20/novyj-krug-bloki\"})})()";

        SharethisCounts c = SharethisCountsParser.parse(jsonp);

        Assert.assertEquals(31, c.getReactionsTotal());
        Assert.assertEquals(4, c.getLike());
        Assert.assertEquals(10, c.getLove());
        Assert.assertEquals(6, c.getLol());
        Assert.assertEquals(1, c.getWow());
        Assert.assertEquals(10, c.getSad());
        Assert.assertEquals("missing reaction key means zero", 0, c.getAngry());
        Assert.assertEquals(44, c.getShareClicksTotal());
        Assert.assertEquals("{\"mail_ru\":1,\"vkontakte\":43}", c.getShareClicksJson());
        Assert.assertTrue(c.getRawJson().contains("\"total\":75"));
    }

    @Test
    public void parse_handles_response_without_reactions_or_clicks() throws IOException {
        SharethisCounts c = SharethisCountsParser.parse("(function(){cb({\"total\":0,\"ourl\":\"https://x\"})})()");

        Assert.assertEquals(0, c.getReactionsTotal());
        Assert.assertEquals(0, c.getShareClicksTotal());
        Assert.assertEquals("{}", c.getShareClicksJson());
    }

    @Test(expected = IOException.class)
    public void parse_rejects_non_jsonp_body() throws IOException {
        SharethisCountsParser.parse("<html>error</html>");
    }

    @Test
    public void requestUrl_encodes_article_url() {
        Assert.assertEquals(
                "https://count-server.sharethis.com/v2.0/get_counts?cb=cb&url=https%3A%2F%2Ftech.onliner.by%2F2019%2F12%2F24%2Fv-it-3",
                SharethisCountsParser.requestUrl("https://tech.onliner.by/2019/12/24/v-it-3"));
    }
}
