package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Paint;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.app.AlertDialog;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.ArrayList;
import java.util.List;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.TimeZone;

/** The three tabs: what each one shows, and which one reads as current. */
@RunWith(RobolectricTestRunner.class)
public final class MainActivityTabsTest {

    private static final String PAYLOAD =
            "{\"generated\":\"2026-12-27\","
                    + "\"header\":{\"title\":\"A map\",\"fact\":\"21 Dec 2026\",\"intro\":\"Five areas\"},"
                    + "\"caption\":\"Five areas, thirty threads.\",\"closing\":\"Mapped and checked.\","
                    + "\"map\":{\"name\":\"Root\",\"children\":[{\"name\":\"One\",\"children\":[]}]},"
                    + "\"stand\":[],\"traits\":[],"
                    + "\"callout\":{\"title\":\"A read\",\"body\":\"Not a verdict.\"},"
                    + "\"notes\":{\"title\":\"Notes\",\"intro\":\"i\",\"closing\":\"c\",\"sections\":[]}}";

    /** A paired app with the given cache, and a feed address that refuses at once. */
    private static MainActivity launch(String cache) {
        MainActivity first = Robolectric.buildActivity(MainActivity.class).setup().get();
        Prefs prefs = new Prefs(first);
        prefs.setFeedUrl("http://127.0.0.1:1/feed");
        if (cache == null) {
            prefs.setStatus("");
        } else {
            prefs.setCache(cache);
        }
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private static ViewGroup tabRow(MainActivity activity) {
        List<ViewGroup> found = new ArrayList<>();
        collect(activity.findViewById(android.R.id.content), found);
        assertFalse("no TabRow in the tree", found.isEmpty());
        return found.get(0);
    }

    private static void collect(View view, List<ViewGroup> out) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            if ("TabRow".contentEquals(group.getClass().getSimpleName())) out.add(group);
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
        }
    }

    /** The content area is the column's last child, and it is a ViewGroup whose children are asserted on. */
    private static ViewGroup content(MainActivity activity) {
        ViewGroup column = (ViewGroup) tabRow(activity).getParent();
        return (ViewGroup) column.getChildAt(column.getChildCount() - 1);
    }

    private static List<TextView> tabButtons(MainActivity activity) {
        ViewGroup row = tabRow(activity);
        ViewGroup tabs = (ViewGroup) row.getChildAt(0);
        List<TextView> out = new ArrayList<>();
        for (int i = 0; i < tabs.getChildCount(); i++) out.add((TextView) tabs.getChildAt(i));
        return out;
    }

    private static TextView tab(MainActivity activity, String label) {
        for (TextView button : tabButtons(activity)) {
            if (label.contentEquals(button.getText())) return button;
        }
        throw new AssertionError("no tab labelled " + label);
    }

    private static boolean underlined(TextView button) {
        return (button.getPaintFlags() & Paint.UNDERLINE_TEXT_FLAG) != 0;
    }

    private static List<String> texts(View view) {
        List<String> out = new ArrayList<>();
        collectText(view, out);
        return out;
    }

    private static void collectText(View view, List<String> out) {
        if (view instanceof TextView) out.add(((TextView) view).getText().toString());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectText(group.getChildAt(i), out);
        }
    }


    /**
     * A payload with something in every part of the document: two areas, one of them with a thread
     * and a piece, a stand of two rows, a trait, a callout and notes with a list block.
     */
    private static final String FULL =
            "{\"generated\":\"2026-12-27\","
                    + "\"header\":{\"title\":\"A map\",\"fact\":\"21 Dec 2026\",\"intro\":\"Two areas\"},"
                    + "\"caption\":\"Two areas.\",\"closing\":\"Mapped and checked.\","
                    + "\"map\":{\"name\":\"Root\",\"children\":["
                    + "{\"name\":\"One\",\"emoji\":\"\\uD83C\\uDF31\",\"status\":\"where one stands\","
                    + "\"children\":[{\"name\":\"A thread\",\"status\":\"a thread note\","
                    + "\"children\":[{\"name\":\"A piece\",\"status\":\"a piece note\",\"children\":[]}]}]},"
                    + "{\"name\":\"Two\",\"children\":[]}]},"
                    + "\"stand\":[{\"number\":1,\"name\":\"Health\",\"detail\":\"steady\",\"value\":\"ok\"},"
                    + "{\"number\":2,\"name\":\"Money\",\"detail\":\"tight\",\"value\":\"\"}],"
                    + "\"traits\":[{\"name\":\"Careful\",\"detail\":\"checks things\"}],"
                    + "\"callout\":{\"title\":\"A read\",\"body\":\"Not a verdict.\"},"
                    + "\"notes\":{\"title\":\"Notes\",\"intro\":\"i\",\"closing\":\"c\",\"sections\":["
                    + "{\"title\":\"Work\",\"blocks\":[{\"type\":\"list\",\"items\":[\"one\",\"two\"]},"
                    + "{\"type\":\"text\",\"text\":\"a paragraph\"}]}]}}";

    private static TextView withText(View view, String text) {
        for (TextView found : textViews(view)) if (text.contentEquals(found.getText())) return found;
        throw new AssertionError("no text " + text);
    }

    private static List<TextView> textViews(View view) {
        List<TextView> out = new ArrayList<>();
        collectViews(view, out);
        return out;
    }

    private static void collectViews(View view, List<TextView> out) {
        if (view instanceof TextView) out.add((TextView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectViews(group.getChildAt(i), out);
        }
    }

    @Test public void theTextTabListsEveryAreaThreadAndPieceUnderItsIndex() {
        MainActivity activity = launch(FULL);

        tab(activity, "Text").performClick();

        List<String> shown = texts(content(activity));
        assertTrue("the index heading is missing", shown.contains(Outline.INDEX_LABEL));
        assertTrue("the area heading is missing: " + shown, shown.contains("\uD83C\uDF31 One"));
        assertTrue("the area note is missing", shown.contains("where one stands"));
        assertTrue("the thread is missing", shown.contains("A thread"));
        assertTrue("the thread note is missing", shown.contains("a thread note"));
        assertTrue("the piece is missing its name and note", shown.contains("· A piece: a piece note"));
        assertTrue("the closing line is missing", shown.contains("Mapped and checked."));
    }

    @Test public void anIndexLinkScrollsTheOutlineToItsArea() {
        MainActivity activity = launch(FULL);
        tab(activity, "Text").performClick();

        // The index line and the area heading carry the same words; the index line is the one with
        // a click listener, which is the whole difference between them.
        TextView link = null;
        for (TextView found : textViews(content(activity))) {
            if ("\uD83C\uDF31 One".contentEquals(found.getText()) && found.hasOnClickListeners()) link = found;
        }
        assertTrue("the index line has no listener, so nothing leads to the area", link != null);
        assertTrue("the index line did not take the click", link.performClick());
    }

    @Test public void theNotesTabShowsTheStandTheTraitsTheCalloutAndTheList() {
        MainActivity activity = launch(FULL);

        tab(activity, "Notes").performClick();

        List<String> shown = texts(content(activity));
        assertTrue("the stand heading is missing", shown.contains("Where things stand"));
        assertTrue("a stand row is missing its number, name and value: " + shown,
                shown.contains("1. Health  ·  ok"));
        assertTrue("a stand row without a value still shows its name", shown.contains("2. Money"));
        assertTrue("the detail line is missing", shown.contains("steady"));
        assertTrue("the traits heading is missing", shown.contains("How you work"));
        assertTrue("the trait is missing", shown.contains("Careful"));
        assertTrue("the callout is missing", shown.contains("A read. Not a verdict."));
        assertTrue("the notes section is missing", shown.contains("Work"));
        assertTrue("a list item is missing", shown.contains("· one"));
        assertTrue("a paragraph is missing", shown.contains("a paragraph"));
    }

    @Test public void theHeaderShowsJakartaTimeWhenTheDeviceIsInJakarta() {
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"));
            MainActivity activity = launch(FULL);
            Prefs prefs = new Prefs(activity);
            prefs.setStatus("");
            prefs.setFetchedAt(1766793420000L);
            tab(activity, "Notes").performClick();
            tab(activity, "Map").performClick();

            boolean wib = false;
            for (String shown : texts(tabRow(activity))) if (shown.endsWith(" WIB")) wib = true;
            assertTrue("the header does not read as Jakarta time: " + texts(tabRow(activity)), wib);
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test public void backFromThePairingScreenGoesToTheContentAndFromTheContentItLeaves() {
        MainActivity unpaired = Robolectric.buildActivity(MainActivity.class).setup().get();
        // The pairing screen makes the key on the way in, so the app is paired by the time it shows.
        assertTrue("the pairing screen did not pair the app", new Prefs(unpaired).isPaired());
        unpaired.onBackPressed();
        assertNotNull("back from the pairing screen left nothing on screen", content(unpaired));

        MainActivity paired = launch(FULL);
        paired.onBackPressed();
        assertTrue("back from the content did not leave the app", paired.isFinishing());
    }


    @Test public void aCorruptCacheLeavesTheAppWithNothingOnThePhoneYet() {
        MainActivity activity = launch("{not a payload");
        Prefs prefs = new Prefs(activity);
        awaitFetch(prefs);

        // The cache is unreadable, so there is no payload: no map is drawn and the line under the
        // tabs is the status, exactly as on a phone that has never cached anything.
        assertFalse("a cache that cannot be read was still drawn as a map", holdsMapView(content(activity)));
        assertTrue("the status is not on screen: " + texts(content(activity)),
                texts(content(activity)).contains(prefs.status()));
    }

    @Test public void thePairingScreenKeepsAWayBackOnceTheAppIsPaired() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        // The screen pairs on the way in, so it now carries the way back to the content.
        assertTrue("the pairing screen has no way back", button(activity, "Back") != null);

        button(activity, "Back").performClick();

        assertNotNull("back from the pairing screen left nothing on screen", content(activity));
    }

    @Test public void thePairingButtonOnTheContentLeadsBackToItWithoutLosingTheMap() {
        MainActivity activity = launch(FULL);
        assertTrue("the map was not drawn to begin with", holdsMapView(content(activity)));

        button(activity, "Pairing").performClick();
        button(activity, "Back").performClick();

        assertTrue("the map did not come back after pairing was closed",
                holdsMapView(content(activity)));
    }

    @Test public void aPayloadWithNoCalloutLeavesTheCalloutOut() {
        MainActivity activity = launch(FULL.replace("\"callout\":{\"title\":\"A read\",\"body\":\"Not a verdict.\"},", ""));

        tab(activity, "Notes").performClick();

        for (String shown : texts(content(activity))) {
            assertFalse("a callout with no body was drawn: " + shown, shown.startsWith("A read"));
        }
        assertTrue("the rest of the notes went with it", texts(content(activity)).contains("Careful"));
    }

    @Test public void theStampIsJakartaTimeEvenWhenTheDevicePrintsGmt() {
        TimeZone previous = TimeZone.getDefault();
        try {
            // A zone that formats as GMT but is seven hours ahead: the stamp converts it to WIB
            // rather than showing the device's own label.
            TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT-7"));
            MainActivity activity = launch(FULL);
            Prefs prefs = new Prefs(activity);
            prefs.setStatus("");
            prefs.setFetchedAt(1766793420000L);
            tab(activity, "Notes").performClick();
            tab(activity, "Map").performClick();

            List<String> header = texts(tabRow(activity));
            boolean wib = false;
            for (String shown : header) if (shown.endsWith(" WIB")) wib = true;
            assertTrue("the stamp did not read as WIB: " + header, wib);
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    /** The app with a key generator that fails, which is the only way those two paths are reached. */
    public static final class NoKeyActivity extends MainActivity {
        @Override KeyPair newKey() throws Exception {
            throw new GeneralSecurityException("no entropy in this test");
        }
    }

    @Test public void whenTheKeyCannotBeMadeThePairingScreenStillWorksAndBackLeaves() {
        NoKeyActivity activity = Robolectric.buildActivity(NoKeyActivity.class).setup().get();
        assertFalse("the app paired without a key", new Prefs(activity).isPaired());

        // The copy button has no key to copy, and says so by doing nothing.
        button(activity, "Copy key").performClick();
        assertNull("nothing should be on the clipboard", clipboard(activity));

        // A new key that cannot be made leaves the app where it was rather than crashing.
        // The confirmed "New key" step is what the dialog's positive button calls.
        activity.applyNewKey();
        assertFalse("a failed new key paired the app", new Prefs(activity).isPaired());

        activity.onBackPressed();
        assertTrue("back from an unpaired pairing screen did not leave the app", activity.isFinishing());
    }


    @Test public void aRefreshFromThePairingScreenHasNoHeaderToUpdateAndKeepsTheScreen() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        // Nothing is built behind the pairing screen, so the header lines have nothing to update.
        button(activity, "Check now").performClick();
        awaitFetch(new Prefs(activity));

        assertTrue("the pairing screen lost its way back", button(activity, "Back") != null);
    }

    @Test public void aRefreshThatAnswersWhileThePairingScreenIsOpenRebuildsThatScreen() {
        MainActivity activity = launch(FULL);
        // Open the pairing screen from the content, then refresh from there: the answer has to
        // rebuild the screen that is actually on display, not the tabs behind it.
        button(activity, "Pairing").performClick();
        assertTrue("the pairing screen did not open", button(activity, "Back") != null);

        button(activity, "Check now").performClick();
        awaitFetch(new Prefs(activity));

        assertTrue("the pairing screen went away on its own", button(activity, "Back") != null);
        assertTrue("the pairing screen lost its key", button(activity, "Copy key") != null);
    }

    @Test public void aUtcStampStaysUtcAndAnotherGmtOffsetKeepsItsOwnLabel() {
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            String utc = stampOf(1766793420000L);
            assertTrue("a UTC stamp should keep its own label: " + utc, utc.endsWith(" UTC"));
            TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT-3"));
            String gmt = stampOf(1766793420000L);
            assertTrue("a zone three hours ahead is not WIB: " + gmt, gmt.contains("GMT+03:00"));
            assertFalse("a zone three hours ahead was relabelled WIB: " + gmt, gmt.contains("WIB"));
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    private static String stampOf(long at) {
        MainActivity activity = launch(FULL);
        Prefs prefs = new Prefs(activity);
        prefs.setStatus("");
        prefs.setFetchedAt(at);
        tab(activity, "Notes").performClick();
        tab(activity, "Map").performClick();
        for (String shown : texts(tabRow(activity))) if (shown.contains("202")) return shown;
        throw new AssertionError("no stamp on screen: " + texts(tabRow(activity)));
    }

    private static String clipboard(NoKeyActivity activity) {
        ClipboardManager manager = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null || manager.getPrimaryClip() == null || manager.getPrimaryClip().getItemCount() == 0) return null;
        return String.valueOf(manager.getPrimaryClip().getItemAt(0).getText());
    }

    private static TextView button(MainActivity activity, String label) {
        for (TextView found : textViews(activity.findViewById(android.R.id.content))) {
            if (label.contentEquals(found.getText()) && found.hasOnClickListeners()) return found;
        }
        return null;
    }

    @Test public void theMapTabIsCurrentToStartWith() {
        MainActivity activity = launch(PAYLOAD);

        assertTrue("the map tab is not marked current", underlined(tab(activity, "Map")));
        assertFalse("the text tab is marked current", underlined(tab(activity, "Text")));
        assertFalse("the notes tab is marked current", underlined(tab(activity, "Notes")));
    }

    @Test public void choosingTextShowsTheOutlineAndMovesTheUnderline() {
        MainActivity activity = launch(PAYLOAD);

        tab(activity, "Text").performClick();

        assertTrue("the text tab is not marked current", underlined(tab(activity, "Text")));
        assertFalse("the map tab is still marked current", underlined(tab(activity, "Map")));
        assertEquals("the content was not rebuilt", 1, content(activity).getChildCount());
        assertEquals("the content is not a scrollable outline", "ScrollView",
                content(activity).getChildAt(0).getClass().getSimpleName());
    }

    @Test public void choosingNotesShowsTheNotesHeading() {
        MainActivity activity = launch(PAYLOAD);

        tab(activity, "Notes").performClick();

        assertTrue("the notes tab is not marked current", underlined(tab(activity, "Notes")));
        assertTrue("the notes heading is not on screen",
                texts(content(activity)).contains("Notes"));
    }

    @Test public void comingBackToTheMapFromAnotherTabStillShowsTheMap() {
        MainActivity activity = launch(PAYLOAD);
        tab(activity, "Notes").performClick();

        tab(activity, "Map").performClick();

        assertTrue("the map tab is not marked current", underlined(tab(activity, "Map")));
        assertEquals("the map was not put back", 1, content(activity).getChildCount());
        assertTrue("the content is not the map view",
                content(activity).getChildAt(0).getClass().getSimpleName().contains("MapView"));
    }

    /**
     * The empty path. render() prints "Nothing on the phone yet." when there is no
     * payload and the status is empty, but a paired launch calls refresh() straight
     * afterwards, so that line is on screen only until the fetch answers. What is
     * stable, and what a person actually ends up looking at, is the status line and
     * an empty map area; that is what this asserts.
     */
    @Test public void aPairedAppWithNothingCachedShowsTheStatusAndNoMap() {
        MainActivity activity = launch(null);
        Prefs prefs = new Prefs(activity);
        awaitFetch(prefs);

        assertTrue("the status is not on screen", texts(content(activity)).contains(prefs.status()));
        assertFalse("an empty app drew a map", holdsMapView(content(activity)));
    }

    /** Idles the looper until the launch's fetch has answered, or fails saying it never did. */
    private static void awaitFetch(Prefs prefs) {
        long until = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < until) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (!"Fetching…".equals(prefs.status())) {
                // The answer and the screen it rebuilds are one posted block, but a second fetch
                // started later can still be in flight; idle the looper until nothing is queued.
                for (int i = 0; i < 25; i++) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle();
                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                return;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new AssertionError("the launch's fetch never came back: status is " + prefs.status());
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
}
