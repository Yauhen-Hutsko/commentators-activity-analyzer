package com.hutsko.tools.articles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Builds ShareThis count-server requests and parses their JSONP responses, e.g.
 * <pre>(function(){cb({"reactions":{"all":31,"heart_eyes":10},"clicks":{"all":44,"vkontakte":10},"total":45,"ourl":"..."})})()</pre>
 */
public final class SharethisCountsParser {
    private static final String ENDPOINT = "https://count-server.sharethis.com/v2.0/get_counts";
    private static final String CALLBACK = "cb";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SharethisCountsParser() {
    }

    public static String requestUrl(String articleUrl) {
        return ENDPOINT + "?cb=" + CALLBACK + "&url=" + URLEncoder.encode(articleUrl, StandardCharsets.UTF_8);
    }

    public static SharethisCounts parse(String jsonp) throws IOException {
        int start = jsonp.indexOf(CALLBACK + "(");
        int end = jsonp.lastIndexOf(')', jsonp.lastIndexOf('}') + 1);
        if (start < 0 || end <= start) {
            throw new IOException("Unexpected ShareThis response: " + abbreviate(jsonp));
        }
        JsonNode root = MAPPER.readTree(jsonp.substring(start + CALLBACK.length() + 1, end));
        if (root == null || !root.isObject()) {
            throw new IOException("Unexpected ShareThis payload: " + abbreviate(jsonp));
        }

        SharethisCounts counts = new SharethisCounts();
        JsonNode reactions = root.path("reactions");
        counts.reactionsTotal = reactions.path("all").asInt(0);
        counts.like = reactions.path("slight_smile").asInt(0);
        counts.love = reactions.path("heart_eyes").asInt(0);
        counts.lol = reactions.path("laughing").asInt(0);
        counts.wow = reactions.path("astonished").asInt(0);
        counts.sad = reactions.path("sob").asInt(0);
        counts.angry = reactions.path("rage").asInt(0);

        JsonNode clicks = root.path("clicks");
        counts.shareClicksTotal = clicks.path("all").asInt(0);
        ObjectNode perNetwork = MAPPER.createObjectNode();
        clicks.fields().forEachRemaining(e -> {
            if (!"all".equals(e.getKey())) {
                perNetwork.set(e.getKey(), e.getValue());
            }
        });
        counts.shareClicksJson = perNetwork.toString();
        counts.rawJson = root.toString();
        return counts;
    }

    private static String abbreviate(String value) {
        return value.length() > 200 ? value.substring(0, 200) + "..." : value;
    }
}
