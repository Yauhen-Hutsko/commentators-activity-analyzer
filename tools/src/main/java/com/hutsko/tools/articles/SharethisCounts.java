package com.hutsko.tools.articles;

/**
 * Reaction and share-click counters of one article URL, as reported by the ShareThis count server.
 * Missing counters are 0 (ShareThis omits keys with no events).
 */
public final class SharethisCounts {
    int reactionsTotal;
    int like;      // slight_smile
    int love;      // heart_eyes
    int lol;       // laughing
    int wow;       // astonished
    int sad;       // sob
    int angry;     // rage
    int shareClicksTotal;
    String shareClicksJson; // per network, without the "all" key
    String rawJson;

    public int getReactionsTotal() {
        return reactionsTotal;
    }

    public int getLike() {
        return like;
    }

    public int getLove() {
        return love;
    }

    public int getLol() {
        return lol;
    }

    public int getWow() {
        return wow;
    }

    public int getSad() {
        return sad;
    }

    public int getAngry() {
        return angry;
    }

    public int getShareClicksTotal() {
        return shareClicksTotal;
    }

    public String getShareClicksJson() {
        return shareClicksJson;
    }

    public String getRawJson() {
        return rawJson;
    }
}
