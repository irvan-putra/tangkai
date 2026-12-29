package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.security.KeyPair;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The document, the map and the feed, on a device.
 *
 * The instrumented gate measures the device exec alone, so every app class has to be reached from
 * a device test even when the JVM suite already covers it. These are the classes the screens do
 * not reach by themselves: the parsing, the crypto, the map's own drawing and its touches, and the
 * ways the feed can fail.
 */
@RunWith(AndroidJUnit4.class)
public final class DocumentInstrumentedTest {
    private static final String DOCUMENT = "{"
            + "\"generated\":\"29 Dec 2026 12:00 WIB\","
            + "\"header\":{\"title\":\"tangkai\",\"fact\":\"one sealed file\",\"intro\":\"What follows.\"},"
            + "\"caption\":\"a map of the work\","
            + "\"closing\":\"That is all of it for now.\","
            + "\"map\":{\"key\":\"root\",\"name\":\"everything\",\"status\":\"\",\"emoji\":\"\","
            + "\"children\":[{\"key\":\"a1\",\"name\":\"the reader\",\"status\":\"reads in order\","
            + "\"emoji\":\"\\u25CF\",\"children\":[{\"key\":\"t1\",\"name\":\"the pairing screen\","
            + "\"status\":\"one key, sent once\",\"emoji\":\"\",\"children\":[{\"key\":\"p1\","
            + "\"name\":\"the public key\",\"status\":\"copied by hand\",\"emoji\":\"\",\"children\":[]}]}]}]},"
            + "\"stand\":[{\"number\":1,\"name\":\"the feed\",\"detail\":\"sealed and signed\",\"value\":\"done\"}],"
            + "\"traits\":[{\"name\":\"patient\",\"detail\":\"reads one file at a time\"}],"
            + "\"callout\":{\"title\":\"Read this first\",\"body\":\"Nothing leaves the phone.\"},"
            + "\"notes\":{\"title\":\"the notes\",\"intro\":\"How the work is going.\","
            + "\"closing\":\"Written by hand.\",\"sections\":[{\"title\":\"this week\",\"blocks\":"
            + "[{\"type\":\"paragraph\",\"text\":\"The reader opens on the map.\",\"items\":[]},"
            + "{\"type\":\"list\",\"text\":\"\",\"items\":[\"one\",\"two\"]}]}]}}";

    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Before
    public void clearWhatTheLastTestKept() {
        context().getSharedPreferences("tangkai", Context.MODE_PRIVATE).edit().clear().commit();
    }

    @Test
    public void theDocumentParsesIntoWhatTheScreensRead() {
        Payload payload = Payload.parse(DOCUMENT);
        assertEquals("tangkai", payload.title);
        assertEquals("one sealed file", payload.fact);
        assertEquals("a map of the work", payload.caption);
        assertEquals("the notes", payload.notesTitle);
        assertEquals(1, payload.stand.size());
        assertEquals("the feed", payload.stand.get(0).name);
        assertEquals(1, payload.traits.size());
        assertEquals("Read this first", payload.calloutTitle);
        assertEquals(1, payload.notes.size());
        assertEquals("this week", payload.notes.get(0).title);
        assertEquals(2, payload.notes.get(0).blocks.size());
        assertEquals(4, payload.cardCount());
    }

    @Test
    public void aDocumentWithNothingInItParsesToEmptyRatherThanFailing() {
        Payload payload = Payload.parse("{}");
        assertEquals("", payload.title);
        assertEquals(1, payload.cardCount());
        assertTrue(payload.stand.isEmpty());
        assertTrue(payload.notes.isEmpty());
    }

    @Test
    public void jsonReadsWhatItIsGivenAndRefusesWhatItCannot() {
        Object parsed = Json.parse("{\"a\":1,\"b\":[true,null,\"x\"]}");
        assertTrue("an object did not parse to a map", parsed instanceof Map);
        assertNotNull(Json.parse("[]"));
        assertEquals(1L, ((Number) Json.parse("1")).longValue());
        try {
            Json.parse("{not json");
            fail("a broken document parsed anyway");
        } catch (Exception expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void theTextTabFlattensTheDocumentIntoEveryRowKind() {
        List<Integer> kinds = new ArrayList<>();
        for (Outline.Row row : Outline.rows(Payload.parse(DOCUMENT))) kinds.add(row.kind);
        assertTrue("no title row", kinds.contains(Outline.TITLE));
        assertTrue("no lede row", kinds.contains(Outline.LEDE));
        assertTrue("no fact row", kinds.contains(Outline.FACT));
        assertTrue("no index row", kinds.contains(Outline.INDEX));
        assertTrue("no area link", kinds.contains(Outline.AREA_LINK));
        assertTrue("no area", kinds.contains(Outline.AREA));
        assertTrue("no area note", kinds.contains(Outline.AREA_NOTE));
        assertTrue("no thread", kinds.contains(Outline.THREAD));
        assertTrue("no thread note", kinds.contains(Outline.THREAD_NOTE));
        assertTrue("no piece", kinds.contains(Outline.PIECE));
        assertTrue("no closing row", kinds.contains(Outline.CLOSING));
    }

    @Test
    public void theKeyRoundTripsThroughItsEncodedForm() throws Exception {
        KeyPair keys = Crypto.generate();
        assertNotNull(Crypto.encodePublic(keys.getPublic()));
        assertNotNull(Crypto.encodePrivate(keys.getPrivate()));
        assertNotNull(Crypto.decodePrivate(Crypto.encodePrivate(keys.getPrivate())));
        try {
            Crypto.decrypt("AAAA", keys.getPrivate());
            fail("a payload too short to hold a key and a nonce decrypted anyway");
        } catch (Exception expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void whatThePhoneKeepsIsWhatItGetsBack() throws Exception {
        Prefs prefs = new Prefs(context());
        assertFalse("a fresh install read as paired", prefs.isPaired());
        assertEquals(FeedSync.DEFAULT_URL, prefs.feedUrl());
        prefs.pair(Crypto.generate());
        assertTrue(prefs.isPaired());
        assertNotNull(prefs.publicKey());
        assertNotNull(prefs.privateKey());
        prefs.setCache(DOCUMENT);
        assertEquals(DOCUMENT, prefs.cache());
        prefs.setStatus("ready");
        assertEquals("ready", prefs.status());
        prefs.setFetchedAt(1234L);
        assertEquals(1234L, prefs.fetchedAt());
    }

    @Test
    public void aFeedThatCannotBeReachedReportsTheFailureAndNotAnException() {
        FeedSync.Result result = FeedSync.fetch("https://127.0.0.1:1/nothing.txt", null);
        assertFalse("an unreachable feed read as ok", result.ok);
        assertNull(result.payload);
        assertTrue("the failure does not say it failed: " + result.status,
                result.status.startsWith("Fetch failed"));
        assertEquals("a failure with no message is named by its kind",
                "IllegalStateException", FeedSync.describe(new IllegalStateException()));
    }

    @Test
    public void theMapDrawsTheDocumentItIsGiven() {
        Payload payload = Payload.parse(DOCUMENT);
        // A View builds a GestureDetector, which needs a Looper: on the instrumentation thread
        // there is none, so the map is made and driven where the app makes it.
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            MapView map = new MapView(context());
            map.setPayload(payload);
            final MapLayout.Item[] tapped = new MapLayout.Item[1];
            map.setListener(item -> tapped[0] = item);
            int width = android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.EXACTLY);
            int height = android.view.View.MeasureSpec.makeMeasureSpec(900, android.view.View.MeasureSpec.EXACTLY);
            map.measure(width, height);
            map.layout(0, 0, 600, 900);
            Bitmap sheet = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888);
            map.draw(new Canvas(sheet));
            assertTrue("the map drew nothing at all", sheet.getPixel(300, 450) != 0);
            assertFalse("the map wrapped a line into no words",
                    map.wrapText("one two three", 60f, true).isEmpty());
            map.fitAll();
            map.focusArea(0);
            long down = android.os.SystemClock.uptimeMillis();
            MotionEvent press = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 300f, 450f, 0);
            MotionEvent lift = MotionEvent.obtain(down, down + 40, MotionEvent.ACTION_UP, 300f, 450f, 0);
            map.onTouchEvent(press);
            map.onTouchEvent(lift);
            press.recycle();
            lift.recycle();
        });
    }

    @Test
    public void theMapPlacesEveryCardItWasGiven() {
        Payload payload = Payload.parse(DOCUMENT);
        MapLayout layout = MapLayout.compute(payload.map, (text, width, bold) -> {
            List<String> lines = new ArrayList<>();
            lines.add(text);
            return lines;
        });
        assertEquals("a card was left off the map", 4, layout.items.size());
        assertEquals("an area was left off the map", 1, layout.areas.size());
        assertFalse("no card is joined to another", layout.links.isEmpty());
    }
}
