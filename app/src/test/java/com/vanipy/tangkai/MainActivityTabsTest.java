package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Paint;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;

import java.util.ArrayList;
import java.util.List;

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
            if (!"Fetching…".equals(prefs.status())) return;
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
