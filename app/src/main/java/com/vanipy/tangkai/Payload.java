package com.vanipy.tangkai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The decrypted document: the map, where things stand, how you work, and the written notes. */
public final class Payload {
    public static final class Node {
        public final String key;
        public final String name;
        public final String status;
        public final String emoji;
        public final List<Node> children = new ArrayList<>();

        Node(Map<String, Object> map) {
            key = text(map, "key");
            name = text(map, "name");
            status = text(map, "status");
            emoji = text(map, "emoji");
            for (Object child : array(map, "children")) children.add(new Node(object(child)));
        }
    }

    public static final class Row {
        public final int number;
        public final String name;
        public final String detail;
        public final String value;

        Row(Map<String, Object> map) {
            number = (int) Math.round(number(map, "number"));
            name = text(map, "name");
            detail = text(map, "detail");
            value = text(map, "value");
        }
    }

    public static final class Trait {
        public final String name;
        public final String detail;

        Trait(Map<String, Object> map) {
            name = text(map, "name");
            detail = text(map, "detail");
        }
    }

    public static final class Block {
        public final String type;
        public final String text;
        public final List<String> items = new ArrayList<>();

        Block(Map<String, Object> map) {
            type = text(map, "type");
            text = text(map, "text");
            for (Object item : array(map, "items")) items.add(String.valueOf(item));
        }
    }

    public static final class Section {
        public final String title;
        public final List<Block> blocks = new ArrayList<>();

        Section(Map<String, Object> map) {
            title = text(map, "title");
            for (Object block : array(map, "blocks")) blocks.add(new Block(object(block)));
        }
    }

    public final String generated;
    public final String title;
    public final String fact;
    public final String intro;
    public final String caption;
    public final String closing;
    public final String calloutTitle;
    public final String calloutBody;
    public final String notesTitle;
    public final String notesIntro;
    public final String notesClosing;
    public final Node map;
    public final List<Row> stand = new ArrayList<>();
    public final List<Trait> traits = new ArrayList<>();
    public final List<Section> notes = new ArrayList<>();

    private Payload(Map<String, Object> root) {
        generated = text(root, "generated");
        Map<String, Object> header = object(root.get("header"));
        title = text(header, "title");
        fact = text(header, "fact");
        intro = text(header, "intro");
        caption = text(root, "caption");
        closing = text(root, "closing");
        map = new Node(object(root.get("map")));
        for (Object row : array(root, "stand")) stand.add(new Row(object(row)));
        for (Object trait : array(root, "traits")) traits.add(new Trait(object(trait)));
        Map<String, Object> callout = object(root.get("callout"));
        calloutTitle = text(callout, "title");
        calloutBody = text(callout, "body");
        Map<String, Object> notesMap = object(root.get("notes"));
        notesTitle = text(notesMap, "title");
        notesIntro = text(notesMap, "intro");
        notesClosing = text(notesMap, "closing");
        for (Object section : array(notesMap, "sections")) notes.add(new Section(object(section)));
    }

    public static Payload parse(String json) {
        return new Payload(object(Json.parse(json)));
    }

    /** Number of cards in the map, the root included. */
    public int cardCount() {
        return count(map);
    }

    private static int count(Node node) {
        int total = 1;
        for (Node child : node.children) total += count(child);
        return total;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) {
        if (value instanceof Map) return (Map<String, Object>) value;
        return java.util.Collections.emptyMap();
    }

    private static List<Object> array(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) value;
            return list;
        }
        return java.util.Collections.emptyList();
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private static double number(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof Number ? ((Number) value).doubleValue() : 0;
    }
}
