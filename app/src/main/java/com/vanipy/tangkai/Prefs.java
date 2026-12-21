package com.vanipy.tangkai;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.KeyPair;

/** Everything the app keeps: the pairing key, the feed address, the last decrypted copy. */
public final class Prefs {
    private static final String FILE = "tangkai";

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String feedUrl() {
        String url = sp.getString("feed_url", null);
        return url == null || url.trim().isEmpty() ? FeedSync.DEFAULT_URL : url.trim();
    }

    public void setFeedUrl(String url) {
        sp.edit().putString("feed_url", url == null ? "" : url.trim()).apply();
    }

    public String publicKey() { return sp.getString("pub", null); }

    public String privateKey() { return sp.getString("priv", null); }

    public boolean isPaired() { return privateKey() != null; }

    /** A new key replaces the old one: the cache and the old status go with it. */
    public void pair(KeyPair keys) {
        sp.edit()
                .putString("priv", Crypto.encodePrivate(keys.getPrivate()))
                .putString("pub", Crypto.encodePublic(keys.getPublic()))
                .putString("status", "Pairing pending: send the public key to your assistant.")
                .remove("cache")
                .putLong("fetched_at", 0)
                .apply();
    }

    public String cache() { return sp.getString("cache", null); }

    public void setCache(String json) { sp.edit().putString("cache", json).apply(); }

    public String status() { return sp.getString("status", ""); }

    public void setStatus(String text) { sp.edit().putString("status", text).apply(); }

    public long fetchedAt() { return sp.getLong("fetched_at", 0); }

    public void setFetchedAt(long millis) { sp.edit().putLong("fetched_at", millis).apply(); }
}
