package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class MapLayoutTest {

    /** Fixed-width stand-in for the Paint measurer, so the layout is testable off-device. */
    private static final MapLayout.Shaper SHAPER = new MapLayout.Shaper() {
        @Override public List<String> wrap(String text, float maxWidth, boolean bold) {
            List<String> lines = new ArrayList<>();
            String line = "";
            int perLine = Math.max(4, (int) (maxWidth / (bold ? 8f : 6f)));
            for (String word : String.valueOf(text).split(" ")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (line.isEmpty() || candidate.length() <= perLine) line = candidate;
                else {
                    lines.add(line);
                    line = word;
                }
            }
            if (!line.isEmpty()) lines.add(line);
            return lines;
        }
    };

    @Test public void laysOutEveryCardOnce() throws Exception {
        Payload payload = Payload.parse(fixture());
        MapLayout layout = MapLayout.compute(payload.map, SHAPER);
        assertEquals(payload.cardCount(), layout.items.size());
        assertEquals(payload.cardCount() - 1, layout.links.size());
        assertEquals(2, layout.areas.size());
        assertEquals(0, layout.items.get(0).depth);
    }

    @Test public void noTwoCardsTouch() throws Exception {
        MapLayout layout = MapLayout.compute(Payload.parse(fixture()).map, SHAPER);
        for (int i = 0; i < layout.items.size(); i++) {
            for (int j = i + 1; j < layout.items.size(); j++) {
                MapLayout.Item a = layout.items.get(i);
                MapLayout.Item b = layout.items.get(j);
                boolean overlap = Math.abs(a.x - b.x) < (a.w + b.w) / 2 && Math.abs(a.y - b.y) < (a.h + b.h) / 2;
                assertTrue("cards overlap: " + a.node.key + " and " + b.node.key, !overlap);
            }
        }
    }

    @Test public void cardsCarryTheirText() throws Exception {
        MapLayout layout = MapLayout.compute(Payload.parse(fixture()).map, SHAPER);
        for (MapLayout.Item item : layout.items) {
            assertNotNull(item.nameLines);
            assertTrue(item.nameLines.size() >= 1);
            assertTrue(item.w > 100);
            assertTrue(item.h > 40);
        }
    }

    private static String fixture() throws Exception {
        try (InputStream in = MapLayoutTest.class.getClassLoader().getResourceAsStream("payload.json")) {
            assertNotNull(in);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
