package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** FeedSync against a real HTTP server on loopback: every answer the feed can give. */
public final class FeedSyncTest {

    private HttpServer server;
    private String base;
    private KeyPair keys;

    @Before public void serve() throws Exception {
        keys = Crypto.generate();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", reply(200, FeedSync.PREFIX + seal(keys, "{\"a\":1}")));
        server.createContext("/empty", reply(200, "  \n\t "));
        server.createContext("/awaiting", reply(200, FeedSync.AWAITING + "\n"));
        server.createContext("/notfeed", reply(200, "just some text\n"));
        server.createContext("/badkey", reply(200, FeedSync.PREFIX + "not a payload"));
        server.createContext("/missing", reply(404, "no such feed"));
        server.createContext("/big", reply(200, FeedSync.PREFIX + seal(keys, bigPayload())));
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @After public void stop() {
        server.stop(0);
    }

    @Test public void aSealedFeedIsOpened() {
        FeedSync.Result result = FeedSync.fetch(base + "/ok", Crypto.encodePrivate(keys.getPrivate()));

        assertTrue(result.ok);
        assertEquals("Fetched.", result.status);
        assertEquals("{\"a\":1}", result.payload);
    }

    @Test public void aBodyLargerThanTheReadBufferArrivesWhole() {
        FeedSync.Result result = FeedSync.fetch(base + "/big", Crypto.encodePrivate(keys.getPrivate()));

        assertTrue(result.ok);
        assertEquals(bigPayload(), result.payload);
    }

    @Test public void anEmptyFileIsRefused() {
        FeedSync.Result result = FeedSync.fetch(base + "/empty", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("The feed file is empty.", result.status);
        assertNull(result.payload);
    }

    @Test public void aFeedWithNothingPublishedYetSaysSo() {
        FeedSync.Result result = FeedSync.fetch(base + "/awaiting", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("Waiting for the first publish.", result.status);
    }

    @Test public void somethingThatIsNotAFeedIsRefused() {
        FeedSync.Result result = FeedSync.fetch(base + "/notfeed", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("That file is not a feed payload.", result.status);
    }

    @Test public void anUnpairedAppIsToldSoBeforeAnythingIsOpened() {
        FeedSync.Result result = FeedSync.fetch(base + "/ok", null);

        assertFalse(result.ok);
        assertEquals("Not paired yet.", result.status);
    }

    @Test public void anHttpErrorIsReportedWithItsCode() {
        FeedSync.Result result = FeedSync.fetch(base + "/missing", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("The feed returned HTTP 404.", result.status);
    }

    @Test public void aPayloadThatWillNotOpenIsReportedNotThrown() {
        FeedSync.Result result = FeedSync.fetch(base + "/badkey", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertTrue(result.status, result.status.startsWith("Fetch failed: "));
    }

    @Test public void aConnectionThatFailsIsReportedNotThrown() throws Exception {
        int closed;
        try (ServerSocket probe = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            closed = probe.getLocalPort();
        }

        FeedSync.Result result = FeedSync.fetch("http://127.0.0.1:" + closed + "/feed",
                Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertTrue(result.status, result.status.startsWith("Fetch failed: "));
    }

    @Test public void aFailureWithNoMessageIsNamedByItsKind() {
        assertEquals("NullPointerException", FeedSync.describe(new NullPointerException()));
        assertEquals("the socket said no", FeedSync.describe(new java.io.IOException("the socket said no")));
    }

    private static String bigPayload() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 2000; i++) out.append("line ").append(i).append(' ');
        return out.toString();
    }

    private static HttpHandler reply(int code, String body) {
        return (HttpExchange exchange) -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        };
    }

    /** The publisher side, written the way tools/encrypt_feed.py writes it. */
    private static String seal(KeyPair recipient, String plaintext) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        KeyPair ephemeral = generator.generateKeyPair();
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(ephemeral.getPrivate());
        agreement.doPhase(recipient.getPublic(), true);
        byte[] key = Crypto.hkdf(agreement.generateSecret(),
                "instinct-widget-feed-v1".getBytes(StandardCharsets.UTF_8), 32);

        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

        ECPoint point = KeyFactory.getInstance("EC").getKeySpec(ephemeral.getPublic(), ECPublicKeySpec.class).getW();
        byte[] out = new byte[65 + 12 + sealed.length];
        out[0] = 4;
        writeFixed(point.getAffineX(), out, 1);
        writeFixed(point.getAffineY(), out, 33);
        System.arraycopy(nonce, 0, out, 65, 12);
        System.arraycopy(sealed, 0, out, 77, sealed.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out);
    }

    private static void writeFixed(BigInteger value, byte[] out, int at) {
        byte[] raw = value.toByteArray();
        int start = Math.max(0, raw.length - 32);
        int count = Math.min(raw.length, 32);
        System.arraycopy(raw, start, out, at + (32 - count), count);
    }
}
