package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Check now: the fetch runs on its own thread and the answer comes back to the screen. */
@RunWith(RobolectricTestRunner.class)
public final class MainActivityRefreshTest {

    private MockWebServer server;
    private KeyPair keys;
    private String payloadJson;
    private String okBody;

    @Before public void serve() throws Exception {
        keys = Crypto.generate();
        payloadJson = payload();
        okBody = FeedSync.PREFIX + seal(keys, payloadJson);
        // Sealed here, not in the dispatcher: sealing throws, and dispatch cannot.
        String unreadable = FeedSync.PREFIX + notJson(keys);
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath() == null ? "" : request.getPath();
                if (path.startsWith("/ok")) return new MockResponse().setResponseCode(200).setBody(okBody);
                if (path.startsWith("/unreadable")) {
                    return new MockResponse().setResponseCode(200).setBody(unreadable);
                }
                return new MockResponse().setResponseCode(404).setBody("no feed");
            }
        });
        server.start();
    }

    @After public void stop() throws Exception {
        server.shutdown();
    }

    /** Idles the looper until the fetch's answer has landed, or fails saying it never did. */
    private static void settled(Prefs prefs) {
        long until = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < until) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (!"Fetching…".equals(prefs.status())) return;
            try {
                Thread.sleep(20);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new AssertionError("the fetch never came back: status is " + prefs.status());
    }

    private static boolean holdsMapView(View view) {
        if (view != null && view.getClass().getSimpleName().contains("MapView")) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (holdsMapView(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static List<String> shown(View root) {
        List<String> out = new ArrayList<>();
        collect(root, out);
        return out;
    }

    private static void collect(View view, List<String> out) {
        if (view instanceof TextView) out.add(((TextView) view).getText().toString());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
        }
    }

    /**
     * The app pairs itself on first launch with a key of its own, so a payload
     * sealed to the test's key would never open. This gives the app the test's
     * keypair and the server's address before the activity that fetches starts.
     */
    private MainActivity prepared(String path) {
        MainActivity first = Robolectric.buildActivity(MainActivity.class).setup().get();
        Prefs prefs = new Prefs(first);
        prefs.pair(keys);
        prefs.setFeedUrl(server.url(path).toString());
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    /**
     * The content screen's control is labelled "Refresh"; "Check now" is the pairing
     * screen's label for the same action. These tests drive the content screen, so
     * they press the content screen's button.
     */
    private static void checkNow(MainActivity activity) {
        collectButtons(activity.findViewById(android.R.id.content)).stream()
                .filter(text -> "Refresh".contentEquals(text.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no Refresh button: " + shown(activity.findViewById(android.R.id.content))))
                .performClick();
    }

    private static List<TextView> collectButtons(View root) {
        List<TextView> out = new ArrayList<>();
        collectTextViews(root, out);
        return out;
    }

    private static void collectTextViews(View view, List<TextView> out) {
        if (view instanceof TextView) out.add((TextView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectTextViews(group.getChildAt(i), out);
        }
    }

    @Test public void aFeedThatOpensIsCachedAndTheStatusSaysWhen() throws Exception {
        MainActivity activity = prepared("/ok");
        Prefs prefs = new Prefs(activity);

        checkNow(activity);
        settled(prefs);

        assertTrue("status was " + prefs.status(), prefs.status().startsWith("Updated "));
        assertEquals("the payload was not cached as it arrived", payloadJson, prefs.cache());
        assertTrue("the fetch time was not stored", prefs.fetchedAt() > 0);
        // The payload's title is drawn on the map's canvas, not set on a TextView, so the
        // proof that it reached the screen is that the map tab holds a MapView built from it.
        assertTrue("the payload did not reach the screen as a map",
                holdsMapView(activity.findViewById(android.R.id.content)));
    }

    @Test public void anHttpErrorIsReportedAndTheOldCopyStays() throws Exception {
        MainActivity first = Robolectric.buildActivity(MainActivity.class).setup().get();
        Prefs seeded = new Prefs(first);
        seeded.pair(keys);
        seeded.setCache("{\"title\":\"The old map\"}");
        seeded.setFeedUrl(server.url("/missing").toString());
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        Prefs prefs = new Prefs(activity);

        checkNow(activity);
        settled(prefs);

        assertEquals("The feed returned HTTP 404.", prefs.status());
        assertEquals("a failed fetch threw the old copy away", "{\"title\":\"The old map\"}", prefs.cache());
    }

    @Test public void aPayloadThatOpensButIsNotReadableSaysSo() throws Exception {
        MainActivity activity = prepared("/unreadable");
        Prefs prefs = new Prefs(activity);

        checkNow(activity);
        settled(prefs);

        assertTrue("status was " + prefs.status(),
                prefs.status().startsWith("The feed opened but could not be read: "));
        assertNull("an unreadable payload was cached anyway", prefs.cache());
    }

    /** The shape Payload reads: every section it looks for, empty where it can be. */
    private static String payload() {
        return "{\"generated\":\"2026-12-27\","
                + "\"header\":{\"title\":\"A map\",\"fact\":\"21 Dec 2026\",\"intro\":\"Five areas\"},"
                + "\"caption\":\"Five areas, thirty threads.\",\"closing\":\"Mapped and checked.\","
                + "\"map\":{\"name\":\"Root\",\"children\":[]},"
                + "\"stand\":[],\"traits\":[],"
                + "\"callout\":{\"title\":\"A read\",\"body\":\"Not a verdict.\"},"
                + "\"notes\":{\"title\":\"Notes\",\"intro\":\"i\",\"closing\":\"c\",\"sections\":[]}}";
    }

    /** The publisher side, written the way tools/encrypt_feed.py writes it. */
    private static String seal(KeyPair recipient, String plaintext) throws Exception {
        return seal(recipient, plaintext.getBytes(StandardCharsets.UTF_8));
    }

    private static String notJson(KeyPair recipient) throws Exception {
        return seal(recipient, "this is not json".getBytes(StandardCharsets.UTF_8));
    }

    private static String seal(KeyPair recipient, byte[] plaintext) throws Exception {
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
        byte[] sealed = cipher.doFinal(plaintext);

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
