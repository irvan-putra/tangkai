package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class OutlineTest {

    @Test public void opensWithTheAreas() throws Exception {
        List<Outline.Row> rows = Outline.rows(Payload.parse(fixture()));

        assertEquals(Outline.TITLE, rows.get(0).kind);
        assertEquals("A map", rows.get(0).text);

        int index = kind(rows, Outline.INDEX);
        assertTrue("the index comes before the first area", index > 0);
        assertTrue("the index comes before the first section", index < kind(rows, Outline.AREA));
        assertEquals("A few ways in", rows.get(index).text);

        List<String> links = texts(rows, Outline.AREA_LINK);
        assertEquals(2, links.size());
        assertEquals("B Area one", links.get(0));
        assertEquals("H Area two", links.get(1));
        assertTrue("links sit between the index and the first section",
                index < rows.indexOf(firstOf(rows, Outline.AREA_LINK)));
    }

    @Test public void eachAreaLeadsIntoItsThreadsAndPieces() throws Exception {
        List<Outline.Row> rows = Outline.rows(Payload.parse(fixture()));

        int area = rows.indexOf(firstText(rows, Outline.AREA, "B Area one"));
        int threadA = rows.indexOf(firstText(rows, Outline.THREAD, "Thread A"));
        int pieceOne = rows.indexOf(firstText(rows, Outline.PIECE, "Piece one: a note about the piece"));
        int threadB = rows.indexOf(firstText(rows, Outline.THREAD, "Thread B"));
        assertTrue(area < threadA);
        assertTrue(threadA < pieceOne);
        assertTrue(pieceOne < threadB);

        assertEquals("one", 0, rows.get(threadA).area);
        assertEquals("Thread A's pieces carry the area", 0, rows.get(pieceOne).area);
        assertEquals(Outline.CLOSING, rows.get(rows.size() - 1).kind);
    }

    @Test public void leavesOutTheMapCaption() throws Exception {
        Payload payload = Payload.parse(fixture());
        assertFalse("the fixture has a caption to leave out", payload.caption.isEmpty());
        for (Outline.Row row : Outline.rows(payload)) {
            assertFalse("the map caption belongs on the map: " + row.text,
                    row.text.contains(payload.caption));
            assertFalse("no browser control hints in the text: " + row.text,
                    row.text.contains("Pinch") || row.text.contains("Fit whole map"));
        }
    }

    @Test public void survivesAnEmptyMap() {
        List<Outline.Row> rows = Outline.rows(Payload.parse("{\"map\":{\"key\":\"root\",\"name\":\"Only\"}}"));
        assertTrue(texts(rows, Outline.AREA_LINK).isEmpty());
        assertTrue(texts(rows, Outline.AREA).isEmpty());
    }

    @Test public void anAreaWithNoEmojiAndNoStatusIsJustItsName() {
        List<Outline.Row> rows = Outline.rows(Payload.parse("{\"map\":{\"key\":\"root\",\"name\":\"Root\","
                + "\"children\":[{\"name\":\"Plain\",\"status\":\"\",\"children\":[]}]}}"));

        assertEquals("Plain", texts(rows, Outline.AREA_LINK).get(0));
        assertEquals("Plain", texts(rows, Outline.AREA).get(0));
        assertTrue("an empty status adds no note", texts(rows, Outline.AREA_NOTE).isEmpty());
    }

    @Test public void aPieceWithNoStatusIsJustItsName() {
        List<Outline.Row> rows = Outline.rows(Payload.parse("{\"map\":{\"key\":\"root\",\"name\":\"Root\","
                + "\"children\":[{\"name\":\"Area\",\"children\":[{\"name\":\"Thread\","
                + "\"children\":[{\"name\":\"Piece\",\"status\":\"\"}]}]}]}}"));

        assertEquals("Piece", texts(rows, Outline.PIECE).get(0));
    }

    private static int kind(List<Outline.Row> rows, int kind) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).kind == kind) return i;
        return -1;
    }

    private static List<String> texts(List<Outline.Row> rows, int kind) {
        List<String> out = new ArrayList<>();
        for (Outline.Row row : rows) if (row.kind == kind) out.add(row.text);
        return out;
    }

    private static Outline.Row firstOf(List<Outline.Row> rows, int kind) {
        for (Outline.Row row : rows) if (row.kind == kind) return row;
        return null;
    }

    private static Outline.Row firstText(List<Outline.Row> rows, int kind, String text) {
        for (Outline.Row row : rows) if (row.kind == kind && row.text.equals(text)) return row;
        throw new AssertionError("no row " + kind + " reading " + text);
    }

    private static String fixture() throws Exception {
        try (InputStream in = OutlineTest.class.getClassLoader().getResourceAsStream("payload.json")) {
            assertTrue("fixture", in != null);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
