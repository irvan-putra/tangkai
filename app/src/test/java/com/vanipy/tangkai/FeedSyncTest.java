package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.math.BigInteger;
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

/** FeedSync against a real HTTP server: every answer the feed can give. */
public final class FeedSyncTest {

    private MockWebServer server;
    private String base;
    private KeyPair keys;

    @Before public void serve() throws Exception {
        keys = Crypto.generate();
        // Sealed here, not in the dispatcher: sealing throws, and the dispatcher cannot.
        String ok = FeedSync.PREFIX + seal(keys, "{\"a\":1}");
        String big = FeedSync.PREFIX + seal(keys, bigPayload());
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath() == null ? "" : request.getPath();
                if (path.startsWith("/ok")) return answer(200, ok);
                if (path.startsWith("/big")) return answer(200, big);
                if (path.startsWith("/empty")) return answer(200, "  \n\t ");
                if (path.startsWith("/awaiting")) return answer(200, FeedSync.AWAITING + "\n");
                if (path.startsWith("/notfeed")) return answer(200, "just some text\n");
                if (path.startsWith("/badkey")) return answer(200, FeedSync.PREFIX + "not a payload");
                if (path.startsWith("/missing")) return answer(404, "no such feed");
                return answer(500, "unexpected path " + path);
            }
        });
        server.start();
        base = server.url("/").toString();
    }

    @After public void stop() throws Exception {
        server.shutdown();
    }

    private static MockResponse answer(int code, String body) {
        return new MockResponse().setResponseCode(code).setBody(body);
    }

    @Test public void aSealedFeedIsOpened() {
        FeedSync.Result result = FeedSync.fetch(base + "ok", Crypto.encodePrivate(keys.getPrivate()));

        assertTrue(result.ok);
        assertEquals("Fetched.", result.status);
        assertEquals("{\"a\":1}", result.payload);
    }

    @Test public void aBodyLargerThanTheReadBufferArrivesWhole() {
        FeedSync.Result result = FeedSync.fetch(base + "big", Crypto.encodePrivate(keys.getPrivate()));

        assertTrue(result.ok);
        assertEquals(bigPayload(), result.payload);
    }

    @Test public void anEmptyFileIsRefused() {
        FeedSync.Result result = FeedSync.fetch(base + "empty", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("The feed file is empty.", result.status);
        assertNull(result.payload);
    }

    @Test public void aFeedWithNothingPublishedYetSaysSo() {
        FeedSync.Result result = FeedSync.fetch(base + "awaiting", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("Waiting for the first publish.", result.status);
    }

    @Test public void somethingThatIsNotAFeedIsRefused() {
        FeedSync.Result result = FeedSync.fetch(base + "notfeed", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("That file is not a feed payload.", result.status);
    }

    @Test public void anUnpairedAppIsToldSoBeforeAnythingIsOpened() {
        FeedSync.Result result = FeedSync.fetch(base + "ok", null);

        assertFalse(result.ok);
        assertEquals("Not paired yet.", result.status);
    }

    @Test public void anHttpErrorIsReportedWithItsCode() {
        FeedSync.Result result = FeedSync.fetch(base + "missing", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertEquals("The feed returned HTTP 404.", result.status);
    }

    @Test public void aPayloadThatWillNotOpenIsReportedNotThrown() {
        FeedSync.Result result = FeedSync.fetch(base + "badkey", Crypto.encodePrivate(keys.getPrivate()));

        assertFalse(result.ok);
        assertTrue(result.status, result.status.startsWith("Fetch failed: "));
    }

    @Test public void aConnectionThatFailsIsReportedNotThrown() throws Exception {
        String closed = server.url("/ok").toString();
        server.shutdown();

        FeedSync.Result result = FeedSync.fetch(closed, Crypto.encodePrivate(keys.getPrivate()));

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
