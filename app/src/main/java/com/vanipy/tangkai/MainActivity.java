package com.vanipy.tangkai;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.security.KeyPair;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Pair once, then read the map and the notes. The last copy stays on the phone. */
public final class MainActivity extends Activity {
    private static final int INK = 0xFF302B2A;
    private static final int MUTED = 0xFF6B6460;
    private static final int ACCENT = 0xFF4F9181;
    private static final int PAPER = 0xFFFAF8F5;
    private static final int CARD = 0xFFF2EDE6;
    /** What the map actually does on a phone; the payload caption describes the site's buttons. */
    private static final String MAP_HINT = "Pinch to zoom, drag to pan, tap a card.";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private FrameLayout root;
    private Payload payload;
    private MapView mapView;
    private TextView footer;
    private LinearLayout tabs;
    private FrameLayout content;
    private int tab;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(PAPER);
        setContentView(root);
        String cached = prefs.cache();
        if (cached != null) {
            try {
                payload = Payload.parse(cached);
            } catch (RuntimeException ignored) {
                payload = null;
            }
        }
        if (prefs.isPaired()) {
            showContent();
            refresh();
        } else {
            showPairing();
        }
    }

    // ---------- pairing ----------

    private void showPairing() {
        if (!prefs.isPaired()) {
            try {
                prefs.pair(Crypto.generate());
            } catch (Exception error) {
                Toast.makeText(this, "Could not make a key: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout column = column();
        scroll.addView(column);

        column.addView(title("tangkai", 30f));
        column.addView(body("This app reads one sealed file: your map and the notes about you. Pair it once by sending the public key below to your assistant, then it opens without a passphrase.", 15f, MUTED));

        column.addView(label("PUBLIC KEY"));
        TextView key = body(prefs.publicKey() == null ? "" : prefs.publicKey(), 11f, INK);
        key.setTypeface(Typeface.MONOSPACE);
        key.setTextIsSelectable(true);
        key.setBackgroundColor(CARD);
        key.setPadding(dp(12), dp(12), dp(12), dp(12));
        column.addView(key);

        LinearLayout row = row();
        row.addView(button("Copy key", () -> copy(prefs.publicKey())));
        row.addView(button("New key", this::confirmRepair));
        column.addView(row);

        column.addView(label("FEED ADDRESS"));
        TextView feed = body(prefs.feedUrl(), 13f, INK);
        feed.setTextIsSelectable(true);
        column.addView(feed);
        column.addView(button("Change address", this::askFeedUrl));

        column.addView(button("Check now", this::refresh));
        column.addView(body(prefs.status(), 13f, MUTED));

        root.removeAllViews();
        root.addView(scroll);
    }

    private void confirmRepair() {
        new AlertDialog.Builder(this)
                .setMessage("A new key replaces the old one. The last copy on the phone is cleared, and nothing opens until your assistant publishes to the new key.")
                .setNegativeButton("Keep", null)
                .setPositiveButton("New key", (dialog, which) -> {
                    try {
                        prefs.pair(Crypto.generate());
                        payload = null;
                        showPairing();
                    } catch (Exception error) {
                        Toast.makeText(this, "Could not make a key: " + error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private void askFeedUrl() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(prefs.feedUrl());
        new AlertDialog.Builder(this)
                .setTitle("Feed address")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    prefs.setFeedUrl(input.getText().toString());
                    showPairing();
                })
                .show();
    }

    private void copy(String value) {
        if (value == null) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("public key", value));
        Toast.makeText(this, "Public key copied", Toast.LENGTH_SHORT).show();
    }

    // ---------- content ----------

    private void showContent() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = row();
        bar.setPadding(dp(16), dp(12), dp(8), dp(4));
        TextView name = title("tangkai", 20f);
        bar.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(button("Refresh", this::refresh));
        bar.addView(button("Pairing", this::showPairing));
        column.addView(bar);

        tabs = row();
        tabs.setPadding(dp(12), 0, dp(12), dp(4));
        tabs.addView(tabButton("Map", 0));
        tabs.addView(tabButton("Text", 1));
        tabs.addView(tabButton("Notes", 2));
        column.addView(tabs);

        content = new FrameLayout(this);
        column.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        footer = body("", 12f, MUTED);
        footer.setPadding(dp(16), dp(6), dp(16), dp(12));
        footer.setBackgroundColor(PAPER);
        footer.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top != oldBottom - oldTop) reserveFooterSpace();
        });
        column.addView(footer);

        root.removeAllViews();
        root.addView(column);
        render();
    }

    /**
     * Keep the end of every tab clear of the footer. The reserve comes from the footer's measured
     * height, so it follows the system text size, and it is applied to the scroll content and to the
     * map rather than guessed.
     */
    private void reserveFooterSpace() {
        if (footer == null || content == null || footer.getHeight() == 0) return;
        int reserve = footer.getHeight() + dp(8);
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (child instanceof ScrollView) {
                View inner = ((ScrollView) child).getChildAt(0);
                if (inner == null) continue;
                int bottom = dp(28) + reserve;
                if (inner.getPaddingBottom() != bottom) {
                    inner.setPadding(inner.getPaddingLeft(), inner.getPaddingTop(), inner.getPaddingRight(), bottom);
                }
            } else {
                ViewGroup.LayoutParams params = child.getLayoutParams();
                if (params instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
                    if (margins.bottomMargin != reserve) {
                        margins.bottomMargin = reserve;
                        child.setLayoutParams(margins);
                    }
                }
            }
        }
    }

    private View tabButton(String label, int index) {
        return button(label, () -> {
            tab = index;
            render();
        });
    }

    private void refresh() {
        prefs.setStatus("Fetching…");
        if (footer != null) footer.setText("Fetching…");
        String url = prefs.feedUrl();
        String key = prefs.privateKey();
        new Thread(() -> {
            FeedSync.Result result = FeedSync.fetch(url, key);
            ui.post(() -> {
                if (result.ok) {
                    try {
                        payload = Payload.parse(result.payload);
                        prefs.setCache(result.payload);
                        prefs.setFetchedAt(System.currentTimeMillis());
                        prefs.setStatus("Updated " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date()));
                    } catch (RuntimeException error) {
                        prefs.setStatus("The feed opened but could not be read: " + error.getMessage());
                    }
                } else {
                    prefs.setStatus(result.status);
                }
                if (prefs.isPaired()) {
                    if (content == null) showContent();
                    else render();
                }
            });
        }).start();
    }

    private void render() {
        if (content == null) return;
        for (int i = 0; i < tabs.getChildCount(); i++) {
            tabs.getChildAt(i).setAlpha(i == tab ? 1f : 0.45f);
        }
        content.removeAllViews();
        if (payload == null) {
            content.addView(scrollOf(body(prefs.status().isEmpty() ? "Nothing on the phone yet." : prefs.status(), 15f, MUTED)));
            if (footer != null) footer.setText(prefs.status());
            return;
        }
        if (tab == 0) {
            if (mapView == null) {
                mapView = new MapView(this);
                mapView.setListener(item -> {
                    if (item == null) {
                        footer.setText(MAP_HINT);
                    } else {
                        footer.setText(item.node.name + (item.node.status.isEmpty() ? "" : " · " + item.node.status));
                    }
                });
                mapView.setPayload(payload);
            }
            content.addView(mapView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (footer != null) footer.setText(withStatus(MAP_HINT));
        } else if (tab == 1) {
            content.addView(outline());
            if (footer != null) footer.setText(payload.title + " · " + payload.cardCount() + " cards");
        } else {
            content.addView(scrollOf(notes()));
            if (footer != null) footer.setText(prefs.status());
        }
        if (footer != null) footer.post(this::reserveFooterSpace);
    }

    private View outline() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout column = column();
        scroll.addView(column);
        List<TextView> sections = new ArrayList<>();
        for (int i = 0; i < payload.map.children.size(); i++) sections.add(null);
        for (Outline.Row row : Outline.rows(payload)) {
            switch (row.kind) {
                case Outline.TITLE:
                    column.addView(title(row.text, 22f));
                    break;
                case Outline.LEDE:
                    column.addView(body(row.text, 15f, INK));
                    break;
                case Outline.FACT:
                    column.addView(body(row.text, 12f, MUTED));
                    break;
                case Outline.INDEX:
                    column.addView(label(row.text));
                    break;
                case Outline.AREA_LINK: {
                    TextView link = body(row.text, 15f, areaColor(row.area));
                    link.setTypeface(Typeface.DEFAULT_BOLD);
                    link.setPadding(dp(2), dp(8), dp(2), dp(8));
                    int area = row.area;
                    link.setOnClickListener(v -> {
                        TextView target = sections.get(area);
                        if (target != null) scroll.smoothScrollTo(0, Math.max(0, target.getTop() - dp(12)));
                    });
                    column.addView(link);
                    break;
                }
                case Outline.AREA: {
                    TextView heading = title(row.text, 21f);
                    heading.setTextColor(areaColor(row.area));
                    heading.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
                    heading.setPadding(0, dp(30), 0, dp(2));
                    sections.set(row.area, heading);
                    column.addView(heading);
                    break;
                }
                case Outline.AREA_NOTE:
                    column.addView(body(row.text, 13f, MUTED));
                    break;
                case Outline.THREAD: {
                    TextView thread = body(row.text, 15f, INK);
                    thread.setTypeface(Typeface.DEFAULT_BOLD);
                    thread.setPadding(dp(12), dp(12), 0, dp(1));
                    column.addView(thread);
                    break;
                }
                case Outline.THREAD_NOTE: {
                    TextView note = body(row.text, 13f, MUTED);
                    note.setPadding(dp(12), 0, 0, 0);
                    column.addView(note);
                    break;
                }
                case Outline.PIECE: {
                    TextView piece = body("· " + row.text, 13f, MUTED);
                    piece.setPadding(dp(26), dp(1), 0, dp(1));
                    column.addView(piece);
                    break;
                }
                default:
                    column.addView(body(row.text, 12f, MUTED));
                    break;
            }
        }
        return scroll;
    }

    /** The hint, with the fetch state after it when there is one to show. */
    private String withStatus(String hint) {
        String status = prefs.status();
        return status == null || status.isEmpty() ? hint : hint + "  ·  " + status;
    }

    private int areaColor(int index) {
        if (index < 0) return INK;
        return MapView.PALETTE[index % MapView.PALETTE.length];
    }

    private View notes() {
        LinearLayout column = column();
        column.addView(sectionHeading("Where things stand"));
        for (Payload.Row row : payload.stand) {
            TextView name = body(row.number + ". " + row.name + (row.value.isEmpty() ? "" : "  ·  " + row.value), 15f, INK);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            column.addView(name);
            column.addView(body(row.detail, 13f, MUTED));
        }
        column.addView(sectionHeading("How you work"));
        for (Payload.Trait trait : payload.traits) {
            TextView name = body(trait.name, 15f, INK);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            column.addView(name);
            column.addView(body(trait.detail, 13f, MUTED));
        }
        if (!payload.calloutBody.isEmpty()) {
            column.addView(body(payload.calloutTitle + ". " + payload.calloutBody, 13f, MUTED));
        }
        column.addView(sectionHeading(payload.notesTitle));
        column.addView(body(payload.notesIntro, 14f, MUTED));
        for (Payload.Section section : payload.notes) {
            column.addView(sectionHeading(section.title));
            for (Payload.Block block : section.blocks) {
                if ("list".equals(block.type)) {
                    for (String item : block.items) column.addView(body("· " + item, 14f, INK));
                } else {
                    column.addView(body(block.text, 14f, INK));
                }
            }
        }
        column.addView(body(payload.notesClosing, 12f, MUTED));
        return column;
    }

    // ---------- small builders ----------

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(18), dp(20), dp(28));
        return column;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private ScrollView scrollOf(View child) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(child);
        return scroll;
    }

    private TextView title(String text, float size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(INK);
        view.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
        view.setPadding(0, dp(6), 0, dp(10));
        return view;
    }

    private TextView sectionHeading(String text) {
        TextView view = title(text, 20f);
        view.setPadding(0, dp(20), 0, dp(6));
        return view;
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(11f);
        view.setLetterSpacing(0.08f);
        view.setTextColor(MUTED);
        view.setPadding(0, dp(18), 0, dp(6));
        return view;
    }

    private TextView body(String text, float size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(4), 1f);
        view.setPadding(0, dp(3), 0, dp(3));
        return view;
    }

    private TextView button(String label, Runnable action) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(14f);
        view.setTextColor(ACCENT);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), dp(10), dp(14), dp(10));
        view.setOnClickListener(v -> action.run());
        return view;
    }
}
