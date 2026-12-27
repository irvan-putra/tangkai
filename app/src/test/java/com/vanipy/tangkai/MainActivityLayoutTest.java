package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;

/**
 * The two hand-written ViewGroups, measured and laid out at a width chosen by the test.
 *
 * The claims here are the ones the code's own comments make, not a copy of its
 * arithmetic: the time sits at the right end of the tab row and level with the
 * tabs when there is room, and it takes its own line under them when there is
 * not; the header keeps one line while it fits and breaks after the version when
 * it does not.
 */
@RunWith(RobolectricTestRunner.class)
public final class MainActivityLayoutTest {

    private static final int WIDE = 2000;
    private static final int NARROW = 80;

    private static MainActivity withContent() {
        MainActivity first = Robolectric.buildActivity(MainActivity.class).setup().get();
        // A feed address that refuses at once: this test is about layout, and the
        // screen it builds would otherwise fetch from the real default address.
        new Prefs(first).setFeedUrl("http://127.0.0.1:1/feed");
        new Prefs(first).setCache(
                "{\"generated\":\"2026-12-27\","
                        + "\"header\":{\"title\":\"A map\",\"fact\":\"21 Dec 2026\",\"intro\":\"Five areas\"},"
                        + "\"caption\":\"Five areas, thirty threads.\",\"closing\":\"Mapped and checked.\","
                        + "\"map\":{\"name\":\"Root\",\"children\":[]},"
                        + "\"stand\":[],\"traits\":[],"
                        + "\"callout\":{\"title\":\"A read\",\"body\":\"Not a verdict.\"},"
                        + "\"notes\":{\"title\":\"Notes\",\"intro\":\"i\",\"closing\":\"c\",\"sections\":[]}}");
        // A second launch, so the cache written above is what this activity reads.
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private static ViewGroup group(MainActivity activity, String simpleName) {
        List<ViewGroup> found = new ArrayList<>();
        collect(activity.findViewById(android.R.id.content), simpleName, found);
        if (found.isEmpty()) throw new AssertionError("no " + simpleName + " in the tree");
        return found.get(0);
    }

    private static void collect(View view, String simpleName, List<ViewGroup> out) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            if (simpleName.contentEquals(group.getClass().getSimpleName())) out.add(group);
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), simpleName, out);
        }
    }

    private static void layOut(ViewGroup group, int width) {
        group.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        group.layout(0, 0, group.getMeasuredWidth(), group.getMeasuredHeight());
    }

    @Test public void withRoomTheTimeSitsAtTheRightEndLevelWithTheTabs() {
        ViewGroup row = group(withContent(), "TabRow");
        layOut(row, WIDE);

        View tabs = row.getChildAt(0);
        View time = row.getChildAt(1);

        assertEquals("the time is not against the right edge", row.getWidth(), time.getRight());
        assertTrue("the time is above the tabs", time.getTop() >= tabs.getTop());
        assertTrue("the time is below the tabs", time.getBottom() <= tabs.getBottom());
        assertTrue("the time is not level with the tabs",
                Math.abs((time.getTop() + time.getBottom()) / 2 - (tabs.getTop() + tabs.getBottom()) / 2) <= 1);
    }

    @Test public void withoutRoomTheTimeTakesItsOwnLineUnderTheTabs() {
        ViewGroup row = group(withContent(), "TabRow");
        layOut(row, NARROW);

        View tabs = row.getChildAt(0);
        View time = row.getChildAt(1);

        assertTrue("the time did not move under the tabs", time.getTop() >= tabs.getBottom());
        assertTrue("the row did not grow to hold the second line", row.getHeight() > tabs.getBottom());
        assertEquals("the time is not against the right edge", row.getWidth(), time.getRight());
    }

    @Test public void withRoomTheHeaderKeepsOneLine() {
        ViewGroup bar = group(withContent(), "HeaderBar");
        layOut(bar, WIDE);

        int top = bar.getChildAt(0).getTop();
        for (int i = 1; i < bar.getChildCount(); i++) {
            assertEquals("child " + i + " broke onto another line", top, bar.getChildAt(i).getTop());
        }
    }

    @Test public void withoutRoomTheHeaderBreaksAfterTheVersion() {
        ViewGroup bar = group(withContent(), "HeaderBar");
        layOut(bar, NARROW);

        View title = bar.getChildAt(0);
        View version = bar.getChildAt(1);
        View count = bar.getChildAt(2);

        assertEquals("the version left the title's line", title.getTop(), version.getTop());
        assertTrue("the count did not move to the next line", count.getTop() >= version.getBottom());
    }
}
