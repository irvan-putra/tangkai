package com.vanipy.tangkai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** The map, drawn natively: pinch to zoom, drag to pan, tap a card to read it. */
public final class MapView extends View {
    public interface Listener {
        void onCard(MapLayout.Item item);
    }

    static final int[] PALETTE = {0xFF4F9181, 0xFFC07A52, 0xFF6F8FB8, 0xFFA87FA8, 0xFF8F9A5F};
    private static final int ROOT_COLOR = 0xFF3E7C6D;
    /** The name paint's size, in map units: the size a card title has at 1:1. */
    private static final float NAME_SIZE = 16f;
    private static final float NAME_LINE = 19f;
    private static final float STATUS_LINE = 15.5f;

    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint namePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint statusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emojiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paper = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint measure = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private MapLayout layout;
    private float scale = 1f;
    private float tx;
    private float ty;
    private float minScale = 0.02f;
    private int focused = -1;
    private Listener listener;

    private final GestureDetector taps;
    private final ScaleGestureDetector pinch;

    public MapView(Context context) {
        super(context);
        paper.setColor(0xFFFFFEFA);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.4f);
        namePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        namePaint.setTextSize(NAME_SIZE);
        namePaint.setTextAlign(Paint.Align.CENTER);
        statusPaint.setTextSize(12f);
        statusPaint.setTextAlign(Paint.Align.CENTER);
        emojiPaint.setTextSize(23f);
        emojiPaint.setTextAlign(Paint.Align.CENTER);
        card.setStyle(Paint.Style.FILL);
        setBackgroundColor(0xFFFFFEFA);

        taps = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override public boolean onScroll(MotionEvent from, MotionEvent to, float dx, float dy) {
                tx -= dx;
                ty -= dy;
                invalidate();
                return true;
            }

            @Override public boolean onSingleTapUp(MotionEvent e) {
                MapLayout.Item item = at(e.getX(), e.getY());
                if (item != null && listener != null) listener.onCard(item);
                return true;
            }
        });
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                float next = clamp(scale * detector.getScaleFactor());
                float ratio = next / scale;
                tx = detector.getFocusX() - (detector.getFocusX() - tx) * ratio;
                ty = detector.getFocusY() - (detector.getFocusY() - ty) * ratio;
                scale = next;
                invalidate();
                return true;
            }
        });
    }

    public void setListener(Listener listener) { this.listener = listener; }

    public void setPayload(Payload payload) {
        MapLayout.Shaper shaper = new MapLayout.Shaper() {
            @Override public List<String> wrap(String text, float maxWidth, boolean bold) {
                return wrapText(text, maxWidth, bold);
            }
        };
        layout = MapLayout.compute(payload.map, shaper);
        focused = -1;
        fitAll();
    }

    public List<String> wrapText(String text, float maxWidth, boolean bold) {
        measure.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL));
        measure.setTextSize(bold ? 16f : 12f);
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : String.valueOf(text).split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (line.isEmpty() || measure.measureText(candidate) <= maxWidth) line = candidate;
            else {
                lines.add(line);
                line = word;
            }
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    public void fitAll() {
        focused = -1;
        fit(layout == null ? new ArrayList<MapLayout.Item>() : layout.items);
    }

    public void focusArea(int index) {
        if (layout == null || index < 0 || index >= layout.areas.size()) {
            fitAll();
            return;
        }
        focused = index;
        List<MapLayout.Item> subset = new ArrayList<>();
        for (MapLayout.Item item : layout.items) {
            if (item.area == index && item.depth <= 2) subset.add(item);
        }
        fit(subset);
    }

    private void fit(List<MapLayout.Item> items) {
        if (items.isEmpty() || getWidth() == 0) return;
        float left = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE;
        float top = Float.MAX_VALUE;
        float bottom = -Float.MAX_VALUE;
        for (MapLayout.Item item : items) {
            left = Math.min(left, item.left());
            right = Math.max(right, item.left() + item.w);
            top = Math.min(top, item.top());
            bottom = Math.max(bottom, item.top() + item.h);
        }
        float padding = 24f;
        float fitScale = Math.min((getWidth() - padding) / Math.max(1f, right - left),
                (getHeight() - padding) / Math.max(1f, bottom - top));
        // The whole graph on screen puts the card names at about two pixels, so the map opens at the
        // design's own size instead: at 1:1 a title is NAME_SIZE tall and about five cards fit
        // across. Pinching out still reaches the whole graph.
        boolean everything = items == layout.items;
        scale = Math.max(Math.min(everything ? 1f : fitScale, 1f), 0.02f);
        if (everything) minScale = fitScale * 0.65f;
        tx = getWidth() / 2f - (left + right) / 2f * scale;
        ty = getHeight() / 2f - (top + bottom) / 2f * scale;
        invalidate();
    }

    private float clamp(float value) { return Math.max(minScale, Math.min(2.5f, value)); }

    private MapLayout.Item at(float screenX, float screenY) {
        if (layout == null) return null;
        float x = (screenX - tx) / scale;
        float y = (screenY - ty) / scale;
        for (int i = layout.items.size() - 1; i >= 0; i--) {
            MapLayout.Item item = layout.items.get(i);
            if (x >= item.left() && x <= item.left() + item.w && y >= item.top() && y <= item.top() + item.h) {
                return item;
            }
        }
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        pinch.onTouchEvent(event);
        taps.onTouchEvent(event);
        return true;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (layout != null) {
            if (focused >= 0) focusArea(focused);
            else fitAll();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paper);
        if (layout == null) return;
        canvas.save();
        canvas.translate(tx, ty);
        canvas.scale(scale, scale);

        for (MapLayout.Link link : layout.links) {
            edge.setColor(colorFor(link.area));
            edge.setAlpha(dimmed(link.area) ? 20 : 130);
            float x1 = link.from.x;
            float y1 = link.from.y;
            float x2 = link.to.x;
            float y2 = link.to.y;
            float dx = x2 - x1;
            float dy = y2 - y1;
            path.reset();
            path.moveTo(x1, y1);
            path.cubicTo(x1 + dx * 0.5f, y1 + dy * 0.12f, x2 - dx * 0.5f, y2 - dy * 0.12f, x2, y2);
            canvas.drawPath(path, edge);
        }

        for (MapLayout.Item item : layout.items) {
            int color = item.depth == 0 ? ROOT_COLOR : colorFor(item.area);
            boolean dim = dimmed(item.area) && item.depth != 0;
            card.setColor(tint(color));
            card.setAlpha(dim ? 40 : 255);
            rect.set(item.left(), item.top(), item.left() + item.w, item.top() + item.h);
            canvas.drawRoundRect(rect, 7f, 7f, card);
            edge.setColor(color);
            edge.setAlpha(dim ? 40 : 255);
            canvas.drawRoundRect(rect, 7f, 7f, edge);

            int alpha = dim ? 50 : 255;
            if (!item.node.emoji.isEmpty()) {
                emojiPaint.setAlpha(alpha);
                canvas.drawText(item.node.emoji, item.x, item.top() + 34f, emojiPaint);
            }
            float top = item.node.emoji.isEmpty() ? 31f : 62f;
            namePaint.setColor(0xFF49413B);
            namePaint.setAlpha(alpha);
            for (int i = 0; i < item.nameLines.size(); i++) {
                canvas.drawText(item.nameLines.get(i), item.x, item.top() + top + i * NAME_LINE, namePaint);
            }
            float statusTop = item.top() + top + (item.nameLines.size() - 1) * NAME_LINE + 19f;
            statusPaint.setColor(0xFF7B7067);
            statusPaint.setAlpha(alpha);
            for (int i = 0; i < item.statusLines.size(); i++) {
                canvas.drawText(item.statusLines.get(i), item.x, statusTop + i * STATUS_LINE, statusPaint);
            }
        }
        canvas.restore();
    }

    private boolean dimmed(int area) { return focused >= 0 && area != focused; }

    private int colorFor(int area) {
        if (area < 0) return ROOT_COLOR;
        return PALETTE[area % PALETTE.length];
    }

    private static int tint(int color) {
        int r = (int) (Color.red(color) + (255 - Color.red(color)) * 0.88);
        int g = (int) (Color.green(color) + (255 - Color.green(color)) * 0.88);
        int b = (int) (Color.blue(color) + (255 - Color.blue(color)) * 0.88);
        return Color.rgb(r, g, b);
    }
}
