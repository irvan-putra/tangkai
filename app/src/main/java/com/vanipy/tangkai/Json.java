package com.vanipy.tangkai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal JSON reader: objects, arrays, strings, numbers, booleans and null. */
public final class Json {
    private final String text;
    private int at;

    private Json(String text) { this.text = text; }

    public static Object parse(String text) {
        Json reader = new Json(text);
        reader.space();
        Object value = reader.value();
        reader.space();
        if (reader.at != text.length()) throw new IllegalArgumentException("trailing data at " + reader.at);
        return value;
    }

    private void space() {
        while (at < text.length()) {
            char c = text.charAt(at);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') at++;
            else break;
        }
    }

    private Object value() {
        if (at >= text.length()) throw new IllegalArgumentException("unexpected end");
        char c = text.charAt(at);
        switch (c) {
            case '{': return object();
            case '[': return array();
            case '"': return string();
            case 't': literal("true"); return Boolean.TRUE;
            case 'f': literal("false"); return Boolean.FALSE;
            case 'n': literal("null"); return null;
            default: return number();
        }
    }

    private void literal(String word) {
        if (!text.startsWith(word, at)) throw new IllegalArgumentException("bad literal at " + at);
        at += word.length();
    }

    private Map<String, Object> object() {
        Map<String, Object> map = new LinkedHashMap<>();
        at++;
        space();
        if (at < text.length() && text.charAt(at) == '}') { at++; return map; }
        while (true) {
            space();
            String key = string();
            space();
            if (text.charAt(at) != ':') throw new IllegalArgumentException("expected : at " + at);
            at++;
            space();
            map.put(key, value());
            space();
            char c = text.charAt(at);
            at++;
            if (c == '}') return map;
            if (c != ',') throw new IllegalArgumentException("expected , at " + (at - 1));
        }
    }

    private List<Object> array() {
        List<Object> list = new ArrayList<>();
        at++;
        space();
        if (at < text.length() && text.charAt(at) == ']') { at++; return list; }
        while (true) {
            space();
            list.add(value());
            space();
            char c = text.charAt(at);
            at++;
            if (c == ']') return list;
            if (c != ',') throw new IllegalArgumentException("expected , at " + (at - 1));
        }
    }

    private String string() {
        // A document that ends where a key or a value should start is truncated, not a
        // string that is missing its quote: say so, the way the array path already does.
        if (at >= text.length()) throw new IllegalArgumentException("unexpected end");
        if (text.charAt(at) != '"') throw new IllegalArgumentException("expected string at " + at);
        at++;
        StringBuilder out = new StringBuilder();
        while (true) {
            char c = text.charAt(at++);
            if (c == '"') return out.toString();
            if (c != '\\') { out.append(c); continue; }
            char esc = text.charAt(at++);
            switch (esc) {
                case '"': out.append('"'); break;
                case '\\': out.append('\\'); break;
                case '/': out.append('/'); break;
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 't': out.append('\t'); break;
                case 'u':
                    out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                    at += 4;
                    break;
                default: throw new IllegalArgumentException("bad escape at " + (at - 1));
            }
        }
    }

    private Double number() {
        int start = at;
        while (at < text.length()) {
            char c = text.charAt(at);
            if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') at++;
            else break;
        }
        return Double.parseDouble(text.substring(start, at));
    }
}
