package map;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.List;
import java.util.Random;
import javax.swing.SwingUtilities;

/** Headless regression checks for interpolation, chunk seams, cache refresh and fog. */
public final class LightingIntegrationCheck {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            checkInterpolation();
            checkStaticLighting();
            checkDynamicSources();
            checkLevels();
        });
        System.out.println("Lighting integration checks passed");
    }

    private static void checkInterpolation() {
        LightmapScaler scaler = new LightmapScaler();
        Random random = new Random(12345);
        for (int[] size : new int[][]{{960, 540}, {961, 543}, {320, 181}, {1, 1}, {960, 540}}) {
            int w = size[0], h = size[1];
            BufferedImage source = image((w + 3) / 4 + 2, (h + 3) / 4 + 2);
            int[] pixels = pixels(source);
            for (int i = 0; i < pixels.length; i++) {
                int alpha = random.nextInt(256);
                pixels[i] = alpha << 24 | random.nextInt(alpha + 1) << 16
                        | random.nextInt(alpha + 1) << 8 | random.nextInt(alpha + 1);
            }
            BufferedImage expected = image(w, h);
            Graphics2D g = expected.createGraphics();
            g.setComposite(AlphaComposite.Src);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source, 0, 0, source.getWidth() * 4, source.getHeight() * 4, null);
            g.dispose();
            BufferedImage actual = scaler.scale(source, w, h);
            requireNear(expected, actual, 2, "Bilinear interpolation at " + w + "x" + h);
            for (int pixel : pixels(actual)) {
                int alpha = pixel >>> 24;
                require(((pixel >>> 16) & 255) <= alpha && ((pixel >>> 8) & 255) <= alpha
                        && (pixel & 255) <= alpha, "Interpolation must preserve premultiplied alpha");
            }
        }
    }

    private static void checkStaticLighting() {
        StaticLighting cache = new StaticLighting();
        List<StaticLighting.Light> lights = List.of(
                new StaticLighting.Light(-150, -100, 160, 0xFF8020, .6),
                new StaticLighting.Light(128, 128, 180, 0x40C0FF, .8),
                new StaticLighting.Light(255, 127, 90, 0xA050FF, .5));
        cache.setSources(lights, lights);
        for (double scale : new double[]{.375, .75, 1, .375}) {
            // Build one unbroken reference layer; cached chunks must match even at fractional camera positions.
            BufferedImage holes = reference(lights, scale, true);
            BufferedImage glows = reference(lights, scale, false);
            for (double camera : new double[]{-130, -128, -.25, 0, .25, 127.75, 128, 255.5}) {
                BufferedImage expected = image(259, 197), actual = image(259, 197);
                Graphics2D e = expected.createGraphics(), a = actual.createGraphics();
                e.setColor(new Color(10, 5, 3, 150)); e.fillRect(0, 0, 259, 197);
                a.setColor(new Color(10, 5, 3, 150)); a.fillRect(0, 0, 259, 197);
                a.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                e.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                AffineTransform position = AffineTransform.getTranslateInstance(-512 - camera, -512 - camera);
                e.setComposite(AlphaComposite.DstOut); e.drawImage(holes, position, null);
                e.setComposite(AlphaComposite.SrcOver); e.drawImage(glows, position, null);
                cache.drawHoles(a, camera / scale, camera / scale, scale, 259, 197);
                cache.drawGlows(a, camera / scale, camera / scale, scale, 259, 197);
                a.dispose(); e.dispose();
                requireNear(expected, actual, 2, "Chunk seams at " + camera + ", scale " + scale);
            }
        }
        // Visit enough different regions to evict old chunks, then revisit an illuminated region.
        BufferedImage destination = image(259, 197);
        Graphics2D g = destination.createGraphics();
        for (int i = 0; i < 70; i++) cache.drawGlows(g, i * 512, 0, .375, 259, 197);
        g.setComposite(AlphaComposite.Clear); g.fillRect(0, 0, 259, 197);
        cache.drawGlows(g, 0, 0, .375, 259, 197);
        require((destination.getRGB(48, 48) >>> 24) > 0, "Evicted light chunks must rebuild");
        cache.setSources(List.of(), List.of());
        g.setComposite(AlphaComposite.Clear); g.fillRect(0, 0, 259, 197);
        cache.drawGlows(g, 0, 0, .375, 259, 197);
        g.dispose();
        for (int pixel : pixels(destination)) require(pixel == 0, "Replaced sources must invalidate cached light");
    }

    private static BufferedImage reference(List<StaticLighting.Light> lights, double scale, boolean holes) {
        BufferedImage image = image(1024, 1024);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for (StaticLighting.Light light : lights) {
            double radius = light.radius() * scale;
            g.setComposite(AlphaComposite.SrcOver.derive((float) light.alpha()));
            g.drawImage(holes ? MapRenderer.holeImg() : MapRenderer.glowImg(light.rgb()),
                    (int) Math.round(512 + light.x() * scale - radius),
                    (int) Math.round(512 + light.y() * scale - radius),
                    (int) Math.round(radius * 2), (int) Math.round(radius * 2), null);
        }
        g.dispose();
        return image;
    }

    private static void checkLevels() {
        GameMap map = new GameMap(48, 12345);
        for (int level = 0; level < GameMap.LEVELS; level++) {
            map.loadLevel(level, 12345);
            map.setNoclip(true);
            for (int[] size : new int[][]{{960, 540}, {961, 543}, {320, 181}}) {
                BufferedImage screen = image(size[0], size[1]);
                Graphics2D g = screen.createGraphics();
                double x = map.getSpawnX(), y = map.getSpawnY();
                map.update(1.0 / 60, x, y);
                map.draw(g, x - size[0] / 2.0 + .25, y - size[1] / 2.0 + .75, size[0], size[1]);
                map.drawOverlay(g, x - size[0] / 2.0 + .25, y - size[1] / 2.0 + .75, size[0], size[1]);
                g.dispose();
                require((screen.getRGB(size[0] - 1, size[1] - 1) >>> 24) == 255,
                        "Overlay must cover viewport edges on level " + level);
            }
            Room hidden = map.getRooms().stream().filter(Room::isCombatRoom).findFirst().orElseThrow();
            double cx = hidden.ccx * 1.5 - 160, cy = hidden.ccy * 1.5 - 90;
            BufferedImage screen = image(320, 180);
            Graphics2D g = screen.createGraphics();
            g.setColor(Color.WHITE); g.fillRect(0, 0, 320, 180);
            map.setFog(true);
            map.drawOverlay(g, cx, cy, 320, 180);
            require(screen.getRGB(160, 90) == Color.BLACK.getRGB(), "Undiscovered rooms must stay black");
            map.setFog(false);
            g.setColor(Color.WHITE); g.fillRect(0, 0, 320, 180);
            map.drawOverlay(g, cx, cy, 320, 180);
            require(screen.getRGB(160, 90) != Color.BLACK.getRGB(), "Fog toggle must apply immediately");
            g.dispose();
            map.setFog(true);
        }
    }

    private static void checkDynamicSources() {
        GameMap map = new GameMap(48, 12345);
        map.setFog(false);
        double x = map.getSpawnX(), y = map.getSpawnY();
        double cx = x - 160, cy = y - 90;
        BufferedImage base = overlay(map, cx, cy);
        Prop mushroom = new Prop("gshroom", x / 1.5 + 32, y / 1.5);
        map.level().props.add(mushroom);
        BufferedImage lit = overlay(map, cx, cy);
        require(!java.util.Arrays.equals(pixels(base), pixels(lit)), "New glowing props must illuminate immediately");
        map.damageArea(mushroom.x * 1.5, mushroom.y * 1.5, 1, 10);
        require(!map.level().props.contains(mushroom), "Test prop must break through the gameplay API");
        requireNear(base, overlay(map, cx, cy), 0, "Destroyed props must stop illuminating immediately");
        map.level().portal = new double[]{x / 1.5 + 32, y / 1.5};
        require(!java.util.Arrays.equals(pixels(base), pixels(overlay(map, cx, cy))),
                "A newly opened portal must illuminate immediately");
        map.level().portal = null;
        requireNear(base, overlay(map, cx, cy), 0, "Removed portal must leave no cached glow");
    }

    private static BufferedImage overlay(GameMap map, double cx, double cy) {
        BufferedImage image = image(320, 180);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 320, 180);
        map.drawOverlay(g, cx, cy, 320, 180);
        g.dispose();
        return image;
    }

    private static BufferedImage image(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
    }

    private static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    private static void requireNear(BufferedImage expected, BufferedImage actual, int tolerance, String message) {
        int[] e = pixels(expected), a = pixels(actual);
        for (int i = 0; i < e.length; i++) {
            for (int shift = 0; shift < 32; shift += 8) {
                int difference = Math.abs(((e[i] >>> shift) & 255) - ((a[i] >>> shift) & 255));
                require(difference <= tolerance, message + ": pixel " + i + ", channel " + shift + ", delta " + difference);
            }
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
