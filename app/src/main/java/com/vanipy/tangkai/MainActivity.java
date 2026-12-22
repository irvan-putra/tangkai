package com.vanipy.tangkai;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.security.KeyPair;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Pair once, then read the map and the notes. The last copy stays on the phone. */
public final class MainActivity extends Activity {
    private static final int INK = 0xFF302B2A;
    private static final int MUTED = 0xFF6B6460;
    private static final int ACCENT = 0xFF4F9181;
    private static final int PAPER = 0xFFFAF8F5;
    private static final int CARD = 0xFFF2EDE6;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private FrameLayout root;
    private Payload payload;
    private MapView mapView;
    private TextView metaCount;
    private TextView metaTime;
    private LinearLayout tabs;
    private FrameLayout content;
    private int tab;
    private boolean pairingShown;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(PAPER);
        setContentView(root);
        keepClearOfSystemBars(root);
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
        pairingShown = true;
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

        if (prefs.isPaired()) {
            LinearLayout bar = row();
            TextView back = button("Back", this::leavePairing);
            back.setPadding(0, dp(10), dp(14), dp(10));
            bar.addView(back);
            column.addView(bar);
        }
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

    /** Back to the tab that was showing, from the pairing screen. */
    private void leavePairing() {
        if (!prefs.isPaired()) return;
        showContent();
        refresh();
    }

    @Override public void onBackPressed() {
        if (pairingShown && prefs.isPaired()) {
            leavePairing();
            return;
        }
        super.onBackPressed();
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
                    String address = input.getText().toString().trim();
                    if (!isFeedAddress(address)) {
                        Toast.makeText(this, "An address starts with https:// and names a host.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    prefs.setFeedUrl(address);
                    showPairing();
                })
                .show();
    }

    /**
     * The reader only accepts https with a host, so the field refuses anything else before it is
     * stored. Changing the address needs no new build: the default comes from the build, the
     * stored one wins, and this is where it is stored.
     */
    static boolean isFeedAddress(String value) {
        if (value == null) return false;
        String address = value.trim();
        if (!address.startsWith("https://")) return false;
        String rest = address.substring("https://".length());
        int slash = rest.indexOf('/');
        String host = slash < 0 ? rest : rest.substring(0, slash);
        return !host.isEmpty() && host.contains(".") && !host.startsWith(".");
    }

    private void copy(String value) {
        if (value == null) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("public key", value));
        Toast.makeText(this, "Public key copied", Toast.LENGTH_SHORT).show();
    }

    // ---------- content ----------

    private void showContent() {
        pairingShown = false;
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        // 12dp on the left, so the title lines up with the tabs underneath it.
        HeaderBar bar = new HeaderBar(this);
        bar.setPadding(dp(12), dp(12), dp(8), dp(4));
        TextView titleView = title("tangkai", 20f);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(titleView);
        TextView version = quietLine(Gravity.START, 0, 0);
        // Sized in dp, not sp: it stays this small at any text size, so it never crowds the title.
        version.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f);
        version.setText("v" + BuildConfig.VERSION_NAME);
        bar.addView(version);
        // The count sits with the controls; the title row breaks if the text size needs it.
        metaCount = quietLine(Gravity.END, dp(8), dp(6));
        bar.addView(metaCount);
        bar.addView(headerButton("Refresh", this::refresh));
        bar.addView(headerButton("Pairing", this::showPairing));
        column.addView(bar);

        TabRow tabRow = new TabRow(this);
        tabRow.setPadding(dp(12), 0, dp(12), dp(4));
        tabs = row();
        tabs.addView(tabButton("Map", 0));
        tabs.addView(tabButton("Text", 1));
        tabs.addView(tabButton("Notes", 2));
        tabRow.addView(tabs);
        // The time sits at the right end of the tab row, level with Map, Text and Notes. When the
        // text size leaves no room for it there, it takes a line of its own underneath.
        metaTime = quietLine(Gravity.END, dp(8), dp(10));
        tabRow.addView(metaTime);
        column.addView(tabRow);

        content = new FrameLayout(this);
        column.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.removeAllViews();
        root.addView(column);
        render();
    }

    /**
     * Keeps the whole screen clear of the status bar, the navigation bar and any display cutout, so
     * nothing the app draws can end up under them. On a window the system already fits this is zero.
     */
    private void keepClearOfSystemBars(View view) {
        view.setOnApplyWindowInsetsListener((target, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                target.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                target.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        view.requestApplyInsets();
    }

    /** Measures a view at the size its own content asks for. */
    private static void naturalSize(View view) {
        view.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
    }

    /**
     * The tab row. The tabs sit at the left and the update time at the right end while the two fit
     * on one line. When the text size leaves no room, the time moves to a line of its own underneath,
     * right-aligned, rather than being cut. The tabs themselves wrap if they must.
     */
    private final class TabRow extends ViewGroup {
        private static final int GAP_DP = 6;
        private boolean timeBelow;

        TabRow(Context context) {
            super(context);
        }

        @Override protected LayoutParams generateDefaultLayoutParams() {
            return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int inner = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            int count = getChildCount();
            for (int i = 0; i < count; i++) naturalSize(getChildAt(i));
            int tabs = 0;
            for (int i = 0; i < count - 1; i++) tabs += getChildAt(i).getMeasuredWidth();
            View time = getChildAt(count - 1);
            timeBelow = tabs + dp(GAP_DP) + time.getMeasuredWidth() > inner;
            int height = tabsHeight(inner) + (timeBelow ? time.getMeasuredHeight() : 0);
            setMeasuredDimension(MeasureSpec.getSize(widthSpec),
                    height + getPaddingTop() + getPaddingBottom());
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int start = getPaddingLeft();
            int end = getWidth() - getPaddingRight();
            int y = getPaddingTop();
            int x = start;
            int line = 0;
            int count = getChildCount();
            for (int i = 0; i < count - 1; i++) {
                View tab = getChildAt(i);
                int width = tab.getMeasuredWidth();
                if (x > start && x + width > end) {
                    y += line;
                    x = start;
                    line = 0;
                }
                tab.layout(x, y, x + width, y + tab.getMeasuredHeight());
                line = Math.max(line, tab.getMeasuredHeight());
                x += width;
            }
            View time = getChildAt(count - 1);
            int timeTop = timeBelow ? y + line : y + (line - time.getMeasuredHeight()) / 2;
            time.layout(end - time.getMeasuredWidth(), timeTop,
                    end, timeTop + time.getMeasuredHeight());
        }

        /** The height the tabs take once they wrap onto as many lines as they need. */
        private int tabsHeight(int inner) {
            int height = 0;
            int x = 0;
            int line = 0;
            for (int i = 0; i < getChildCount() - 1; i++) {
                View tab = getChildAt(i);
                int width = tab.getMeasuredWidth();
                if (x > 0 && x + width > inner) {
                    height += line;
                    x = 0;
                    line = 0;
                }
                x += width;
                line = Math.max(line, tab.getMeasuredHeight());
            }
            return height + line;
        }
    }

    /**
     * The title row. While the text size leaves room, everything sits on one line: the title, the
     * version beside it, then the count and the two controls at the right end. When it does not fit,
     * the row breaks after the version and the count and the controls take the next line, so nothing
     * is squeezed out. The title is what gives way, by ellipsis, and only as far as it must.
     */
    private final class HeaderBar extends ViewGroup {
        private static final int GAP_DP = 6;
        private boolean wrapped;
        private boolean tailSplit;

        HeaderBar(Context context) {
            super(context);
        }

        @Override protected LayoutParams generateDefaultLayoutParams() {
            return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int inner = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            View title = getChildAt(0), version = getChildAt(1), count = getChildAt(2),
                    refresh = getChildAt(3), pairing = getChildAt(4);
            naturalSize(version);
            naturalSize(count);
            naturalSize(refresh);
            naturalSize(pairing);
            int gap = dp(GAP_DP);
            int beside = version.getMeasuredWidth() + gap;
            int tail = count.getMeasuredWidth() + gap
                    + refresh.getMeasuredWidth() + pairing.getMeasuredWidth();
            naturalSize(title);
            wrapped = title.getMeasuredWidth() + beside + tail > inner;
            if (wrapped) {
                int room = Math.max(inner - beside, 0);
                title.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            }
            tailSplit = wrapped && tail > inner;
            int titleHeight = Math.max(title.getMeasuredHeight(), version.getMeasuredHeight());
            int tailHeight = Math.max(count.getMeasuredHeight(),
                    Math.max(refresh.getMeasuredHeight(), pairing.getMeasuredHeight()));
            int buttonsHeight = Math.max(refresh.getMeasuredHeight(), pairing.getMeasuredHeight());
            int height;
            if (!wrapped) height = Math.max(titleHeight, tailHeight);
            else if (!tailSplit) height = titleHeight + tailHeight;
            else height = titleHeight + count.getMeasuredHeight() + buttonsHeight;
            setMeasuredDimension(MeasureSpec.getSize(widthSpec),
                    height + getPaddingTop() + getPaddingBottom());
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            View title = getChildAt(0), version = getChildAt(1), count = getChildAt(2),
                    refresh = getChildAt(3), pairing = getChildAt(4);
            int start = getPaddingLeft();
            int end = getWidth() - getPaddingRight();
            int y = getPaddingTop();
            int gap = dp(GAP_DP);
            int titleHeight = Math.max(title.getMeasuredHeight(), version.getMeasuredHeight());
            int tailHeight = Math.max(count.getMeasuredHeight(),
                    Math.max(refresh.getMeasuredHeight(), pairing.getMeasuredHeight()));
            int buttonsHeight = Math.max(refresh.getMeasuredHeight(), pairing.getMeasuredHeight());
            int titleTop = wrapped ? y : y + (Math.max(titleHeight, tailHeight) - titleHeight) / 2;
            int x = place(title, start, titleTop, titleHeight);
            place(version, x + gap, titleTop, titleHeight);
            int tailWidth = count.getMeasuredWidth() + gap
                    + refresh.getMeasuredWidth() + pairing.getMeasuredWidth();
            if (!wrapped) {
                int tailTop = y + (Math.max(titleHeight, tailHeight) - tailHeight) / 2;
                int tx = place(count, end - tailWidth, tailTop, tailHeight);
                tx = place(refresh, tx + gap, tailTop, tailHeight);
                place(pairing, tx, tailTop, tailHeight);
            } else {
                int tailTop = y + titleHeight;
                if (tailWidth <= end - start) {
                    int tx = place(count, end - tailWidth, tailTop, tailHeight);
                    tx = place(refresh, tx + gap, tailTop, tailHeight);
                    place(pairing, tx, tailTop, tailHeight);
                } else {
                    place(count, end - count.getMeasuredWidth(), tailTop, count.getMeasuredHeight());
                    int buttonsTop = tailTop + count.getMeasuredHeight();
                    int buttonsWidth = refresh.getMeasuredWidth() + pairing.getMeasuredWidth();
                    int tx = place(refresh, end - buttonsWidth, buttonsTop, buttonsHeight);
                    place(pairing, tx, buttonsTop, buttonsHeight);
                }
            }
        }

        /** Puts one child on a line, centred in it, and returns where the next one starts. */
        private int place(View view, int x, int top, int lineHeight) {
            int height = view.getMeasuredHeight();
            int y = top + (lineHeight - height) / 2;
            view.layout(x, y, x + view.getMeasuredWidth(), y + height);
            return x + view.getMeasuredWidth();
        }
    }

    /** A header button: the same label, with the side padding pulled in so the title row holds. */
    private TextView headerButton(String label, Runnable action) {
        TextView view = button(label, action);
        view.setPadding(dp(10), dp(10), dp(10), dp(10));
        return view;
    }

    /** The small muted line: the count on the title row, the time on the tab row. */
    private TextView quietLine(int gravity, int left, int right) {
        TextView view = new TextView(this);
        view.setTextSize(10f);
        view.setTextColor(MUTED);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(gravity | Gravity.CENTER_VERTICAL);
        view.setPadding(left, 0, right, 0);
        return view;
    }

    private void updateQuietLines() {
        if (metaCount != null) {
            String count = payload == null ? "" : payload.cardCount() + " cards";
            if (!count.contentEquals(metaCount.getText())) metaCount.setText(count);
            metaCount.setVisibility(count.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (metaTime != null) {
            String line = timeOrStatus();
            if (!line.contentEquals(metaTime.getText())) metaTime.setText(line);
        }
    }

    /** The time of the last refresh, or what the last fetch said when it has something to report. */
    private String timeOrStatus() {
        String status = prefs.status() == null ? "" : prefs.status().trim();
        if (!status.isEmpty() && !status.startsWith("Updated")) return status;
        long at = prefs.fetchedAt();
        return at <= 0 ? "" : stamp(at);
    }

    /** The stamp he writes himself: 21 Dec 2026 22:57 WIB. */
    private String stamp(long at) {
        Date when = new Date(at);
        String text = new SimpleDateFormat("d MMM yyyy HH:mm zzz", Locale.ENGLISH).format(when);
        if (text.contains("GMT") || text.contains("UTC")) {
            TimeZone zone = TimeZone.getDefault();
            if (zone.getRawOffset() == 7 * 60 * 60 * 1000) {
                text = new SimpleDateFormat("d MMM yyyy HH:mm", Locale.ENGLISH).format(when) + " WIB";
            }
        }
        return text;
    }

    private View tabButton(String label, int index) {
        return button(label, () -> {
            tab = index;
            render();
        });
    }

    private void refresh() {
        prefs.setStatus("Fetching…");
        updateQuietLines();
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
                if (pairingShown) {
                    showPairing();
                } else if (content == null) {
                    showContent();
                } else {
                    render();
                }
            });
        }).start();
    }

    private void render() {
        if (content == null) return;
        // The current tab carries the accent and an underline; the others stay at full ink so they
        // read as available rather than switched off. Nothing in this row is ever disabled. Every
        // tab keeps the same weight, so choosing another one cannot nudge the row sideways.
        for (int i = 0; i < tabs.getChildCount(); i++) {
            TextView button = (TextView) tabs.getChildAt(i);
            boolean current = i == tab;
            button.setTextColor(current ? ACCENT : INK);
            button.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            button.setPaintFlags(current
                    ? button.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG
                    : button.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
            button.setAlpha(1f);
        }
        content.removeAllViews();
        if (payload == null) {
            content.addView(scrollOf(body(prefs.status().isEmpty() ? "Nothing on the phone yet." : prefs.status(), 15f, MUTED)));
            updateQuietLines();
            return;
        }
        if (tab == 0) {
            if (mapView == null) {
                mapView = new MapView(this);
                mapView.setPayload(payload);
            }
            // The map is kept between renders, so it may still be attached to the screen that was
            // just replaced. Adding it to a second parent throws, which is what crashed on the way
            // back from pairing, so it is detached here, next to the add.
            if (mapView.getParent() instanceof ViewGroup) {
                ((ViewGroup) mapView.getParent()).removeView(mapView);
            }
            content.addView(mapView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (tab == 1) {
            content.addView(outline());
        } else {
            content.addView(scrollOf(notes()));
        }
        updateQuietLines();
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
