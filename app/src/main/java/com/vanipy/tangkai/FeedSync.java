package com.vanipy.tangkai;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;

/** Fetches the sealed feed and opens it with the paired private key. */
public final class FeedSync {
    public static final String DEFAULT_URL = "https://vanipy.com/tangkai/feed/index.txt";
    public static final String AWAITING = "IFW0.awaiting-pairing";
    public static final String PREFIX = "IFW1.";

    public static final class Result {
        public final String payload;
        public final String status;
        public final boolean ok;

        Result(String payload, String status, boolean ok) {
            this.payload = payload;
            this.status = status;
            this.ok = ok;
        }
    }

    private FeedSync() {}

    public static Result fetch(String url, String privateKeyB64) {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("User-Agent", "tangkai");
            int code = connection.getResponseCode();
            if (code != 200) return new Result(null, "The feed returned HTTP " + code + ".", false);
            String body = read(connection.getInputStream()).trim();
            if (body.isEmpty()) return new Result(null, "The feed file is empty.", false);
            if (body.startsWith(AWAITING)) return new Result(null, "Waiting for the first publish.", false);
            if (!body.startsWith(PREFIX)) return new Result(null, "That file is not a feed payload.", false);
            if (privateKeyB64 == null) return new Result(null, "Not paired yet.", false);
            PrivateKey key = Crypto.decodePrivate(privateKeyB64);
            String json = Crypto.decrypt(body.substring(PREFIX.length()), key);
            return new Result(json, "Fetched.", true);
        } catch (Exception error) {
            return new Result(null, "Fetch failed: " + describe(error), false);
        }
    }

    /** What to say about a failure: its message, or its kind when it carries none. */
    static String describe(Exception error) {
        String message = error.getMessage();
        return message == null ? error.getClass().getSimpleName() : message;
    }

    private static String read(InputStream in) throws Exception {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }
}
