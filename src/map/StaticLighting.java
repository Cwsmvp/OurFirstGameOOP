package map;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** World-anchored, bounded cache of fixed light cutouts and coloured glows. */
final class StaticLighting {
    private static final int CHUNK_SIZE = 128;
    private static final int BORDER = 2;
    private static final int MAX_CHUNKS = 48;

    record Light(double x, double y, double radius, int rgb, double alpha) { }

    private record Chunk(BufferedImage holes, BufferedImage glows) { }

    private final Map<Long, Chunk> chunks = new LinkedHashMap<>(MAX_CHUNKS, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Chunk> entry) {
            return size() > MAX_CHUNKS;
        }
    };
    private List<Light> holes = List.of();
    private List<Light> glows = List.of();
    private double scale = Double.NaN;
    private final AffineTransform placement = new AffineTransform();

    void setSources(List<Light> holes, List<Light> glows) {
        this.holes = List.copyOf(holes);
        this.glows = List.copyOf(glows);
        chunks.clear();
    }

    void drawHoles(Graphics2D g, double camX, double camY, double scale, int width, int height) {
        g.setComposite(AlphaComposite.DstOut);
        draw(g, camX, camY, scale, width, height, true);
    }

    void drawGlows(Graphics2D g, double camX, double camY, double scale, int width, int height) {
        g.setComposite(AlphaComposite.SrcOver);
        draw(g, camX, camY, scale, width, height, false);
    }

    private void draw(Graphics2D g, double camX, double camY, double scale, int width, int height,
                      boolean cutouts) {
        if (Double.compare(this.scale, scale) != 0) {
            this.scale = scale;
            chunks.clear();
        }
        double viewX = camX * scale, viewY = camY * scale;
        int x0 = (int) Math.floor(viewX / CHUNK_SIZE), y0 = (int) Math.floor(viewY / CHUNK_SIZE);
        int x1 = (int) Math.floor((viewX + width) / CHUNK_SIZE);
        int y1 = (int) Math.floor((viewY + height) / CHUNK_SIZE);
        Shape originalClip = g.getClip();
        try {
            for (int cy = y0; cy <= y1; cy++) {
                for (int cx = x0; cx <= x1; cx++) {
                    long key = ((long) cx << 32) | (cy & 0xFFFFFFFFL);
                    Chunk chunk = chunks.get(key);
                    if (chunk == null) {
                        chunk = new Chunk(build(holes, cx, cy, true), build(glows, cx, cy, false));
                        chunks.put(key, chunk);
                    }
                    double x = cx * (double) CHUNK_SIZE - viewX, y = cy * (double) CHUNK_SIZE - viewY;
                    g.setClip(originalClip);
                    // The padded image supplies neighbouring pixels for bilinear sampling. Only
                    // one chunk owns each destination pixel, so cutouts never apply twice at seams.
                    g.clipRect((int) Math.ceil(x), (int) Math.ceil(y), CHUNK_SIZE, CHUNK_SIZE);
                    placement.setToTranslation(x - BORDER, y - BORDER);
                    g.drawImage(cutouts ? chunk.holes() : chunk.glows(), placement, null);
                }
            }
        } finally {
            g.setClip(originalClip);
        }
    }

    private BufferedImage build(List<Light> sources, int cx, int cy, boolean cutouts) {
        int size = CHUNK_SIZE + BORDER * 2;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            double originX = cx * (double) CHUNK_SIZE - BORDER;
            double originY = cy * (double) CHUNK_SIZE - BORDER;
            for (Light light : sources) {
                double x = light.x() * scale - originX, y = light.y() * scale - originY;
                double radius = light.radius() * scale;
                if (x + radius < 0 || y + radius < 0 || x - radius >= size || y - radius >= size) continue;
                g.setComposite(AlphaComposite.SrcOver.derive((float) light.alpha()));
                BufferedImage sprite = cutouts ? MapRenderer.holeImg() : MapRenderer.glowImg(light.rgb());
                g.drawImage(sprite, (int) Math.round(x - radius), (int) Math.round(y - radius),
                        (int) Math.round(radius * 2), (int) Math.round(radius * 2), null);
            }
        } finally {
            g.dispose();
        }
        return image;
    }
}
