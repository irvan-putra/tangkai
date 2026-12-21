package com.vanipy.tangkai;

import java.util.ArrayList;
import java.util.List;

/**
 * The Text tab as a flat list of rows: the areas first as a short index, then each area with its
 * threads and the pieces under them. Pure data, so the order can be checked without a device.
 */
public final class Outline {
    public static final int TITLE = 0;
    public static final int LEDE = 1;
    public static final int FACT = 2;
    public static final int INDEX = 3;
    public static final int AREA_LINK = 4;
    public static final int AREA = 5;
    public static final int AREA_NOTE = 6;
    public static final int THREAD = 7;
    public static final int THREAD_NOTE = 8;
    public static final int PIECE = 9;
    public static final int CLOSING = 10;

    /** The index heading, the same words the site uses for its five ways in. */
    public static final String INDEX_LABEL = "A few ways in";

    public static final class Row {
        public final int kind;
        /** Index of the area this row belongs to, or -1. */
        public final int area;
        public final String text;

        Row(int kind, int area, String text) {
            this.kind = kind;
            this.area = area;
            this.text = text;
        }
    }

    private Outline() {}

    public static List<Row> rows(Payload payload) {
        List<Row> rows = new ArrayList<>();
        add(rows, TITLE, -1, payload.title);
        add(rows, LEDE, -1, payload.intro);
        add(rows, FACT, -1, payload.fact);

        List<Payload.Node> areas = payload.map.children;
        if (!areas.isEmpty()) {
            rows.add(new Row(INDEX, -1, INDEX_LABEL));
            for (int i = 0; i < areas.size(); i++) {
                rows.add(new Row(AREA_LINK, i, link(areas.get(i))));
            }
        }

        for (int i = 0; i < areas.size(); i++) {
            Payload.Node area = areas.get(i);
            rows.add(new Row(AREA, i, icon(area) + area.name));
            add(rows, AREA_NOTE, i, area.status);
            for (Payload.Node thread : area.children) {
                rows.add(new Row(THREAD, i, thread.name));
                add(rows, THREAD_NOTE, i, thread.status);
                for (Payload.Node piece : thread.children) {
                    rows.add(new Row(PIECE, i, note(piece.name, piece.status)));
                }
            }
        }

        add(rows, CLOSING, -1, payload.closing);
        return rows;
    }

    /** One index line: the area's own name, since the section below carries its description. */
    private static String link(Payload.Node area) {
        return icon(area) + area.name;
    }

    private static String icon(Payload.Node area) {
        return area.emoji == null || area.emoji.isEmpty() ? "" : area.emoji + " ";
    }

    private static String note(String name, String rest) {
        return rest == null || rest.isEmpty() ? name : name + ": " + rest;
    }

    private static void add(List<Row> rows, int kind, int area, String text) {
        if (text != null && !text.isEmpty()) rows.add(new Row(kind, area, text));
    }
}
