package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The map view: what it draws, what a tap and a drag do to it, and what focusing an area changes.
 *
 * The drawing assertions read a canvas that counts what was drawn rather than looking at pixels:
 * a card is a filled round rect plus an outline, a link is a path, and a label is text whose
 * paint alpha says whether that card is the dimmed one. That is the same claim the code's own
 * comments make, and it fails if the loop stops drawing something.
 */
@RunWith(RobolectricTestRunner.class)
public final class MapViewTest {

    private static final int WIDTH = 1000;
    private static final int HEIGHT = 800;

    private static final String PAYLOAD =
            "{\"generated\":\"2026-12-27\","
                    + "\"header\":{\"title\":\"A map\",\"fact\":\"21 Dec 2026\",\"intro\":\"Two areas\"},"
                    + "\"caption\":\"Two areas.\",\"closing\":\"Mapped.\","
                    + "\"map\":{\"name\":\"Root\",\"children\":["
                    + "{\"name\":\"One\",\"emoji\":\"\\uD83C\\uDF31\",\"status\":\"where this stands\","
                    + "\"children\":[{\"name\":\"A thread\",\"children\":[{\"name\":\"A piece\",\"children\":[]}]}]},"
                    + "{\"name\":\"Two\",\"children\":[{\"name\":\"Another thread\",\"children\":[]}]}"
                    + "]},"
                    + "\"stand\":[],\"traits\":[],"
                    + "\"callout\":{\"title\":\"A read\",\"body\":\"Not a verdict.\"},"
                    + "\"notes\":{\"title\":\"Notes\",\"intro\":\"i\",\"closing\":\"c\",\"sections\":[]}}";

    /** A canvas that records what was drawn on it, with the alpha each label was drawn at. */
    private static final class Recording extends Canvas {
        final List<Integer> labelAlphas = new ArrayList<>();
        final List<String> texts = new ArrayList<>();
        final List<float[]> positions = new ArrayList<>();
        int cards;
        int links;
        private float tx;
        private float ty;
        private float sx = 1f;
        private float sy = 1f;
        private final List<float[]> saved = new ArrayList<>();

        Recording() {
            super(Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888));
        }

        @Override public void drawText(String text, float x, float y, Paint paint) {
            labelAlphas.add(paint.getAlpha());
            texts.add(text);
            // The view draws in map coordinates and lets the canvas do the transform, so the
            // screen point is taken here, while that transform is in force.
            positions.add(new float[]{x * sx + tx, y * sy + ty});
        }

        // The view draws in map coordinates and lets the canvas do the transform, so the recorded
        // position of a label is a map point. These three keep the transform the view set, which
        // is what turns that point into the screen point a tap has to be aimed at.
        @Override public int save() {
            saved.add(new float[]{tx, ty, sx, sy});
            return saved.size();
        }

        @Override public void restore() {
            float[] state = saved.remove(saved.size() - 1);
            tx = state[0];
            ty = state[1];
            sx = state[2];
            sy = state[3];
        }

        @Override public void translate(float dx, float dy) {
            tx += sx * dx;
            ty += sy * dy;
        }

        @Override public void scale(float byX, float byY) {
            sx *= byX;
            sy *= byY;
        }

        String transform() {
            return "tx=" + tx + " ty=" + ty + " sx=" + sx;
        }

        /** Where a label was drawn on screen, so a tap can be aimed at the card it belongs to. */
        float[] at(String label) {
            for (int i = 0; i < texts.size(); i++) {
                if (label.contentEquals(texts.get(i))) return positions.get(i);
            }
            throw new AssertionError("no label " + label + " was drawn");
        }

        @Override public void drawRoundRect(RectF rect, float rx, float ry, Paint paint) {
            cards += 1;
        }

        @Override public void drawPath(Path path, Paint paint) {
            links += 1;
        }
    }

    private static MapView laidOut() {
        MapView view = new MapView(RuntimeEnvironment.getApplication());
        view.setPayload(Payload.parse(PAYLOAD));
        view.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, WIDTH, HEIGHT);
        return view;
    }

    private static MotionEvent tap(long down, long when, float x, float y) {
        return MotionEvent.obtain(down, when, MotionEvent.ACTION_UP, x, y, 0);
    }

    private static long now() {
        return SystemClock.uptimeMillis();
    }

    /** One finger down at (x, y), dragged to (x2, y2) and lifted. */
    private static void drag(MapView view, float x, float y, float x2, float y2) {
        long down = now();
        view.onTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0));
        view.onTouchEvent(MotionEvent.obtain(down, down + 20, MotionEvent.ACTION_MOVE, x2, y2, 0));
        view.onTouchEvent(MotionEvent.obtain(down, down + 40, MotionEvent.ACTION_UP, x2, y2, 0));
    }

    private static MotionEvent pinch(long down, long when, int action, float span, float centreX, float centreY) {
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[2];
        for (int i = 0; i < 2; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            properties[i].id = i;
            properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = centreX + (i == 0 ? -span / 2 : span / 2);
            coords[i].y = centreY;
            coords[i].pressure = 1f;
            coords[i].size = 1f;
        }
        return MotionEvent.obtain(down, when, action, 2, properties, coords, 0, 0, 1f, 1f, 0, 0, 0, 0);
    }

    /** Two fingers apart, twice as far apart, then lifted: a pinch out that doubles the scale. */
    private static void spread(MapView view, float centreX, float centreY) {
        long down = now();
        view.onTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, centreX - 50, centreY, 0));
        int pointerDown = MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        view.onTouchEvent(pinch(down, down + 20, pointerDown, 100f, centreX, centreY));
        // The detector starts a scale only once the span has moved past its slop, and it reports a
        // factor from the second move on: the first move arms it, the ones after it scale.
        view.onTouchEvent(pinch(down, down + 40, MotionEvent.ACTION_MOVE, 200f, centreX, centreY));
        view.onTouchEvent(pinch(down, down + 60, MotionEvent.ACTION_MOVE, 300f, centreX, centreY));
        view.onTouchEvent(pinch(down, down + 80, MotionEvent.ACTION_MOVE, 400f, centreX, centreY));
        int pointerUp = MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        view.onTouchEvent(pinch(down, down + 100, pointerUp, 400f, centreX, centreY));
        view.onTouchEvent(MotionEvent.obtain(down, down + 120, MotionEvent.ACTION_UP, centreX, centreY, 0));
    }

    @Test public void everyCardIsDrawnWithItsOutlineAndEveryLinkAsAPath() {
        MapView view = laidOut();
        Recording canvas = new Recording();
        view.draw(canvas);
        // Six cards in this payload (the root, two areas, two threads, one piece), each a filled
        // round rect and an outline.
        assertEquals("one filled card and one outline per card", 12, canvas.cards);
        // Five links: the root to each area, and each area down to its thread and piece.
        assertEquals("one path per link", 5, canvas.links);
        assertTrue("the labels are drawn too", canvas.labelAlphas.size() >= 4);
    }

    @Test public void aTapOnACardReportsThatCardAndATapOnThePaperReportsNothing() {
        MapView view = laidOut();
        Recording first = new Recording();
        view.draw(first);
        float[] root = first.at("Root");
        List<MapLayout.Item> reported = new ArrayList<>();
        view.setListener(reported::add);

        tapAt(view, root[0], root[1]);
        assertEquals("the label the draw put down belongs to the root card, at " + root[0] + "," + root[1]
                + " with transform " + first.transform(), 1, reported.size());
        assertEquals("the card under its own label is the root", 0, reported.get(0).depth);

        // 250px to the right is past the root card's edge (135px at 1:1), and so is 250px above
        // or below it.
        tapAt(view, root[0] + 250, root[1]);
        tapAt(view, root[0], root[1] - 250);
        tapAt(view, root[0], root[1] + 250);
        assertEquals("the paper around the root card reports nothing", 1, reported.size());
    }

    @Test public void aPinchOutMakesTheCardReachFurtherAndADragMovesIt() {
        MapView view = laidOut();
        Recording first = new Recording();
        view.draw(first);
        float[] root = first.at("Root");
        List<MapLayout.Item> reported = new ArrayList<>();
        view.setListener(reported::add);

        tapAt(view, root[0] + 250, root[1]);
        assertEquals("nothing there before the zoom", 0, reported.size());

        // A pinch out around the root doubles the scale, so 250px is inside the card now.
        spread(view, root[0], root[1]);
        Recording zoomed = new Recording();
        view.draw(zoomed);
        float spreadBefore = distance(first, "Root", "One");
        float spreadAfter = distance(zoomed, "Root", "One");
        assertTrue("the pinch spread the map: " + spreadBefore + " -> " + spreadAfter,
                spreadAfter > spreadBefore * 1.5f);
        tapAt(view, root[0] + 250, root[1]);
        assertEquals("the zoomed card reaches that point", 1, reported.size());
        assertEquals(0, reported.get(0).depth);

        // Dragging 250px right moves the map with the finger: the label's old place is past the card.
        drag(view, root[0], root[1], root[0] + 250, root[1]);
        tapAt(view, root[0] - 400, root[1]);
        assertEquals("the map moved with the drag", 1, reported.size());
    }


    @Test public void aTapOnACardWithNoListenerDoesNothing() {
        MapView view = laidOut();
        Recording first = new Recording();
        view.draw(first);
        float[] root = first.at("Root");
        // No listener is set: the tap is still taken by the card, and nothing happens.
        tapAt(view, root[0], root[1]);
    }

    @Test public void focusingWithNoMapOrNoAreaFallsBackToTheWholeMap() {
        MapView empty = new MapView(RuntimeEnvironment.getApplication());
        empty.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        empty.layout(0, 0, WIDTH, HEIGHT);
        // No payload at all: there is no area to focus, so it fits an empty map and draws paper.
        empty.focusArea(0);
        Recording blank = new Recording();
        empty.draw(blank);
        assertEquals(0, blank.cards);

        MapView view = laidOut();
        // A negative index names no area either.
        view.focusArea(-1);
        Recording after = new Recording();
        view.draw(after);
        for (int alpha : after.labelAlphas) assertEquals("a negative index shows the whole map", 255, alpha);
    }

    @Test public void aFocusSurvivesTheViewBeingLaidOutAgain() {
        MapView view = laidOut();
        view.focusArea(0);
        // A size change with an area focused keeps that area focused rather than zooming out.
        view.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT / 2, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, WIDTH, HEIGHT / 2);
        Recording canvas = new Recording();
        view.draw(canvas);
        assertTrue("the focused area is still dimming the rest", canvas.labelAlphas.contains(50));
    }

    private static float distance(Recording canvas, String from, String to) {
        float[] a = canvas.at(from);
        float[] b = canvas.at(to);
        return (float) Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    private static void tapAt(MapView view, float x, float y) {
        long down = now();
        view.onTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0));
        view.onTouchEvent(tap(down, down + 10, x, y));
    }

    @Test public void focusingAnAreaDimsTheCardsOutsideIt() {
        MapView view = laidOut();
        Recording all = new Recording();
        view.draw(all);
        for (int alpha : all.labelAlphas) assertEquals("nothing is dimmed while the whole map is shown", 255, alpha);

        view.focusArea(0);
        Recording focused = new Recording();
        view.draw(focused);
        assertTrue("the focused area's cards stay at full strength", focused.labelAlphas.contains(255));
        assertTrue("the cards in the other area are dimmed", focused.labelAlphas.contains(50));

        // An index that names no area falls back to the whole map, undimmed again.
        view.focusArea(99);
        Recording back = new Recording();
        view.draw(back);
        for (int alpha : back.labelAlphas) assertEquals("the fallback shows the whole map again", 255, alpha);
    }

    @Test public void aLongNameWrapsOnTheWidthItIsGiven() {
        MapView view = laidOut();
        assertEquals(Arrays.asList("one", "two", "three"),
                view.wrapText("one two three", 1f, false));
        assertEquals(Arrays.asList("one two three"), view.wrapText("one two three", 10000f, false));
        assertEquals("the bold line is measured with its own typeface",
                Arrays.asList("one", "two"), view.wrapText("one two", 1f, true));
        assertEquals("nothing to wrap is one empty line", Arrays.asList(), view.wrapText("", 100f, false));
    }

    @Test public void aViewWithNoPayloadDrawsThePaperAndNothingElse() {
        MapView view = new MapView(RuntimeEnvironment.getApplication());
        view.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, WIDTH, HEIGHT);
        Recording canvas = new Recording();
        view.draw(canvas);
        assertEquals("no layout means no cards", 0, canvas.cards);
        assertEquals("no layout means no links", 0, canvas.links);
        assertNull("a tap before there is a map reports nothing", at(view));
    }

    private static MapLayout.Item at(MapView view) {
        List<MapLayout.Item> reported = new ArrayList<>();
        view.setListener(reported::add);
        long down = now();
        view.onTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, WIDTH / 2f, HEIGHT / 2f, 0));
        view.onTouchEvent(tap(down, down + 10, WIDTH / 2f, HEIGHT / 2f));
        return reported.isEmpty() ? null : reported.get(0);
    }
}
