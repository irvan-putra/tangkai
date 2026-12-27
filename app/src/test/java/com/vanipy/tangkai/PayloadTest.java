package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class PayloadTest {

    @Test public void readsTheDocument() throws Exception {
        Payload payload = Payload.parse(fixture());

        assertEquals("A map", payload.title);
        assertEquals("21 Dec 2026", payload.fact);
        assertEquals("Five areas, thirty threads.", payload.caption);
        assertEquals(10, payload.cardCount());
        assertEquals(2, payload.map.children.size());
        assertEquals("Root", payload.map.name);

        assertEquals(1, payload.stand.size());
        assertEquals(1, payload.stand.get(0).number);
        assertEquals("Done", payload.stand.get(0).value);

        assertEquals(1, payload.traits.size());
        assertEquals("A trait", payload.traits.get(0).name);

        assertEquals("A read", payload.calloutTitle);
        assertEquals("Not a verdict.", payload.calloutBody);

        assertEquals("Notes", payload.notesTitle);
        assertEquals(1, payload.notes.size());
        assertEquals("Who", payload.notes.get(0).title);
        assertEquals(2, payload.notes.get(0).blocks.size());
        assertEquals("p", payload.notes.get(0).blocks.get(0).type);
        assertEquals(2, payload.notes.get(0).blocks.get(1).items.size());
        assertEquals("Mapped and checked.", payload.closing);
    }

    @Test public void survivesMissingSections() {
        Payload payload = Payload.parse("{\"map\":{\"key\":\"root\",\"name\":\"Only\"}}");
        assertEquals(1, payload.cardCount());
        assertTrue(payload.stand.isEmpty());
        assertTrue(payload.notes.isEmpty());
        assertEquals("", payload.closing);
    }

    @Test public void jsonRejectsTrailingGarbage() {
        try {
            Json.parse("{\"a\":1} extra");
            org.junit.Assert.fail("trailing data must be refused");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test public void jsonHandlesEscapesAndNumbers() {
        Map<?, ?> map = (Map<?, ?>) Json.parse("{\"s\":\"a\\\"b\\u00e9\",\"n\":-12.5,\"t\":true,\"z\":null,\"l\":[1,2]}");
        assertEquals("a\"bé", map.get("s"));
        assertEquals(-12.5, (Double) map.get("n"), 0.0001);
        assertEquals(Boolean.TRUE, map.get("t"));
        assertEquals(null, map.get("z"));
        assertEquals(2, ((List<?>) map.get("l")).size());
    }

    @Test public void aStandNumberThatIsNotANumberReadsAsZero() {
        Payload payload = Payload.parse("{\"map\":{\"key\":\"root\",\"name\":\"Only\"},"
                + "\"stand\":[{\"number\":\"three\",\"name\":\"Rows\",\"detail\":\"d\",\"value\":\"v\"}]}");

        assertEquals("a word where a count belongs counts nothing", 0, payload.stand.get(0).number);
        assertEquals("Rows", payload.stand.get(0).name);
    }

    private static String fixture() throws Exception {
        try (InputStream in = PayloadTest.class.getClassLoader().getResourceAsStream("payload.json")) {
            assertNotNull(in);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
