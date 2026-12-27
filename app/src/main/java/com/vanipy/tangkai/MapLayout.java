package com.vanipy.tangkai;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Radial layout for the map: you in the middle, areas around, threads outside those, and their
 * pieces on three staggered rings. Each card gets enough angle that two cards on the same ring
 * cannot touch, and a subtree gets room for everything under it.
 */
public final class MapLayout {
    public interface Shaper {
        List<String> wrap(String text, float maxWidth, boolean bold);
    }

    public static final class Item {
        public final Payload.Node node;
        public final int depth;
        public final int area;
        public final float x;
        public final float y;
        public final float w;
        public final float h;
        public final List<String> nameLines;
        public final List<String> statusLines;

        Item(Payload.Node node, int depth, int area, float x, float y, float w, float h,
             List<String> nameLines, List<String> statusLines) {
            this.node = node;
            this.depth = depth;
            this.area = area;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.nameLines = nameLines;
            this.statusLines = statusLines;
        }

        public float left() { return x - w / 2; }
        public float top() { return y - h / 2; }
    }

    public static final class Link {
        public final Item from;
        public final Item to;
        public final int area;

        Link(Item from, Item to, int area) {
            this.from = from;
            this.to = to;
            this.area = area;
        }
    }

    private static final float[] WIDTHS = {270f, 252f, 234f, 218f};
    private static final float NAME_LINE = 19f;
    private static final float STATUS_LINE = 15.5f;
    private static final float[] STAGGER = {1f, 1.2f, 1.4f};

    public final List<Item> items = new ArrayList<>();
    public final List<Link> links = new ArrayList<>();
    public final List<Item> areas = new ArrayList<>();

    private MapLayout() {}

    public static MapLayout compute(Payload.Node root, Shaper shaper) {
        MapLayout out = new MapLayout();
        Map<Payload.Node, float[]> metrics = new IdentityHashMap<>();
        Map<Payload.Node, List<String>[]> lines = new IdentityHashMap<>();
        measure(root, 0, shaper, metrics, lines);

        int[] counts = new int[4];
        count(root, 0, counts);
        float[] radii = new float[4];
        int perRing = Math.max(1, (int) Math.ceil(counts[3] / 3.0));
        radii[1] = Math.max(560f, counts[1] * (WIDTHS[1] + 16) / (float) (2 * Math.PI));
        radii[2] = Math.max(radii[1] + 480f, counts[2] * (WIDTHS[2] + 16) / (float) (2 * Math.PI));
        radii[3] = Math.max(radii[2] + 420f, perRing * (WIDTHS[3] + 16) / (float) (2 * Math.PI));

        Map<Payload.Node, Float> need = new IdentityHashMap<>();
        for (int pass = 0; pass < 120; pass++) {
            need.clear();
            double total = 0;
            for (int i = 0; i < root.children.size(); i++) {
                total += requirement(root.children.get(i), 1, i, radii, metrics, need);
            }
            if (total <= 356) break;
            for (int d = 1; d <= 3; d++) radii[d] *= 1.05f;
        }

        out.place(root, -90, 270, 0, -1, 0, radii, need, metrics, lines);
        for (Item item : out.items) if (item.depth == 1) out.areas.add(item);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static void measure(Payload.Node node, int depth, Shaper shaper,
                                Map<Payload.Node, float[]> metrics, Map<Payload.Node, List<String>[]> lines) {
        float w = WIDTHS[Math.min(depth, 3)];
        List<String> name = shaper.wrap(node.name, w - 20, true);
        List<String> status = node.status.isEmpty() ? new ArrayList<String>() : shaper.wrap(node.status, w - 16, false);
        float top = node.emoji.isEmpty() ? 31f : 62f;
        float nameLast = top + (name.size() - 1) * NAME_LINE;
        float statusLast = status.isEmpty() ? nameLast + 5 : nameLast + 19 + (status.size() - 1) * STATUS_LINE;
        float h = Math.max(statusLast + 16, node.emoji.isEmpty() ? 0 : 52f);
        metrics.put(node, new float[]{w, h});
        lines.put(node, new List[]{name, status});
        for (Payload.Node child : node.children) measure(child, depth + 1, shaper, metrics, lines);
    }

    private static void count(Payload.Node node, int depth, int[] counts) {
        if (depth < counts.length) counts[depth]++;
        for (Payload.Node child : node.children) count(child, depth + 1, counts);
    }

    private static float ringFor(int depth, int index, float[] radii) {
        int ring = Math.min(depth, 3);
        return ring == 3 ? radii[3] * STAGGER[index % STAGGER.length] : radii[ring];
    }

    private static float minAngle(Payload.Node node, float radius, Map<Payload.Node, float[]> metrics) {
        float[] size = metrics.get(node);
        double diagonal = Math.hypot(size[0] + 14, size[1] + 14);
        return (float) (diagonal / radius * (180 / Math.PI));
    }

    private static float requirement(Payload.Node node, int depth, int index, float[] radii,
                                     Map<Payload.Node, float[]> metrics, Map<Payload.Node, Float> need) {
        float own = minAngle(node, ringFor(depth, index, radii), metrics);
        float kids = 0;
        if (depth == 2) {
            for (int group = 0; group < Math.min(3, node.children.size()); group++) {
                float sum = 0;
                for (int i = group; i < node.children.size(); i += 3) {
                    sum += requirement(node.children.get(i), depth + 1, i, radii, metrics, need);
                }
                kids = Math.max(kids, sum);
            }
        } else {
            for (int i = 0; i < node.children.size(); i++) {
                kids += requirement(node.children.get(i), depth + 1, i, radii, metrics, need);
            }
        }
        float value = Math.max(own, kids);
        need.put(node, value);
        return value;
    }

    private void place(Payload.Node node, double a0, double a1, int depth, int area, int index,
                       float[] radii, Map<Payload.Node, Float> need,
                       Map<Payload.Node, float[]> metrics, Map<Payload.Node, List<String>[]> lines) {
        double mid = (a0 + a1) / 2;
        int ownArea = depth == 1 ? index : area;
        float radius = depth == 0 ? 0 : ringFor(depth, index, radii);
        double angle = mid * Math.PI / 180;
        float x = (float) (radius * Math.cos(angle));
        float y = (float) (radius * Math.sin(angle));
        float[] size = metrics.get(node);
        List<String>[] text = lines.get(node);
        Item item = new Item(node, depth, ownArea, x, y, size[0], size[1], text[0], text[1]);
        items.add(item);
        if (node.children.isEmpty()) return;

        if (depth == 2) {
            for (int group = 0; group < Math.min(3, node.children.size()); group++) {
                float total = 0;
                for (int i = group; i < node.children.size(); i += 3) total += need.get(node.children.get(i));
                double cursor = a0;
                for (int i = group; i < node.children.size(); i += 3) {
                    double span = (a1 - a0) * need.get(node.children.get(i)) / total;
                    int before = items.size();
                    place(node.children.get(i), cursor, cursor + span, depth + 1, ownArea, i, radii, need, metrics, lines);
                    links.add(new Link(item, items.get(before), ownArea));
                    cursor += span;
                }
            }
        } else {
            float total = 0;
            for (Payload.Node child : node.children) total += need.get(child);
            double cursor = a0;
            for (int i = 0; i < node.children.size(); i++) {
                double span = (a1 - a0) * need.get(node.children.get(i)) / total;
                int before = items.size();
                place(node.children.get(i), cursor, cursor + span, depth + 1, ownArea, i, radii, need, metrics, lines);
                links.add(new Link(item, items.get(before), ownArea));
                cursor += span;
            }
        }
    }
}
