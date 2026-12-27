package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Map;

/** The JSON reader: every shape the feed carries, and every way a broken one is refused. */
public final class JsonTest {

    private static void refuses(String text, String expected) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> Json.parse(text));
        assertTrue("expected " + expected + " in " + error.getMessage(),
                error.getMessage().contains(expected));
    }

    @Test public void readsAnObjectWithEveryValueKind() {
        Map<?, ?> map = (Map<?, ?>) Json.parse(
                "{\"a\":1,\"b\":[true,false,null],\"c\":\"x\",\"d\":{\"e\":2}}");

        assertEquals(4, map.size());
        assertEquals(1.0, (Double) map.get("a"), 0.0);
        List<?> list = (List<?>) map.get("b");
        assertEquals(Boolean.TRUE, list.get(0));
        assertEquals(Boolean.FALSE, list.get(1));
        assertNull(list.get(2));
        assertEquals("x", map.get("c"));
        assertEquals(2.0, (Double) ((Map<?, ?>) map.get("d")).get("e"), 0.0);
    }

    @Test public void readsEmptyContainers() {
        assertTrue(((Map<?, ?>) Json.parse("{}")).isEmpty());
        assertTrue(((List<?>) Json.parse("[]")).isEmpty());
    }

    @Test public void readsAnArrayOfMixedValues() {
        List<?> list = (List<?>) Json.parse("[1,-2.5,1e3,\"s\",[]]");

        assertEquals(5, list.size());
        assertEquals(1.0, (Double) list.get(0), 0.0);
        assertEquals(-2.5, (Double) list.get(1), 0.0);
        assertEquals(1000.0, (Double) list.get(2), 0.0);
        assertEquals("s", list.get(3));
        assertTrue(((List<?>) list.get(4)).isEmpty());
    }

    @Test public void ignoresWhitespaceAroundAndInside() {
        List<?> list = (List<?>) Json.parse(" \n\t\r [ 1 , 2 ] \n");

        assertEquals(2, list.size());
        assertEquals(1.0, (Double) list.get(0), 0.0);
        assertEquals(2.0, (Double) list.get(1), 0.0);
    }

    @Test public void readsNumbersWithASignAExponentAndAFraction() {
        assertEquals(0.25, (Double) Json.parse("0.25"), 0.0);
        assertEquals(2.0, (Double) Json.parse("+2"), 0.0);
        assertEquals(-150.0, (Double) Json.parse("-1.5E2"), 0.0);
        assertEquals(1.0, (Double) Json.parse("1"), 0.0);
    }

    @Test public void readsEveryStringEscape() {
        assertEquals("quote:\" backslash:\\ slash:/ backspace:\b formfeed:\f newline:\n "
                        + "return:\r tab:\t A",
                Json.parse("\"quote:\\\" backslash:\\\\ slash:\\/ backspace:\\b formfeed:\\f "
                        + "newline:\\n return:\\r tab:\\t \\u0041\""));
    }

    @Test public void aBrokenDocumentIsRefused() {
        refuses("", "unexpected end");
        refuses("1 2", "trailing data");
        refuses("tru", "bad literal");
        refuses("{\"a\" 1}", "expected :");
        refuses("{\"a\":1 \"b\":2}", "expected ,");
        refuses("[1 2]", "expected ,");
        refuses("{1:2}", "expected string");
        refuses("\"\\q\"", "bad escape");
        refuses("{", "unexpected end");
        refuses("[", "unexpected end");
    }
}
