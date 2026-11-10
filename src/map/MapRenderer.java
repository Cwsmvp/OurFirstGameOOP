package map;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Draws a level. Static tiles are painted once into chunks of 16x16 tiles (art resolution) and scaled up
 * with hard pixel edges; animated parts (water, lava, kelp, flames, doors) and props are drawn every frame.
 */
final class MapRenderer {
    private static final int CHUNK = 16;
    private static final String[][] FLAME = {
        {"#c8400e", "#ff8a2a", "#ffd060", "#fff4c8"}, {"#2f8a2a", "#6ad04a", "#c4f080", "#f0ffe0"}, {"#1a5ad0", "#3aaeff", "#a0e4ff", "#f0fcff"},
        {"#a8248a", "#f05ab8", "#ffb0e0", "#fff0f8"}, {"#b0180a", "#ff5a1e", "#ffb83a", "#fff0b0"}};

    private final Level L;
    private final GameMap gm;
    private final TilePainter painter;
    private final int ncx, ncy;
    private final BufferedImage[] chunks;
    final Clusters clusters;
    final Gates gates;
    final XBarrel xb;
    final WallDeco wd;
    final Decals decals;
    final Ponds ponds;
    final Ambient amb;
    final Curios cur;
    private final int[] areaOf;
    private BufferedImage dark;
    private final LightmapScaler lightmapScaler = new LightmapScaler();
    private final StaticLighting staticLighting = new StaticLighting();
    private final List<Level.Light> animatedLights = new ArrayList<>();

    // current view
    private double camX, camY, k, a;
    private int vw, vh, tx0, ty0, tx1, ty1;
    private Graphics2D g;

    MapRenderer(Level level, GameMap gm) {
        L = level;
        this.gm = gm;
        painter = new TilePainter(level);
        ponds = new Ponds(level);
        clusters = new Clusters(level);
        gates = new Gates(level);
        xb = new XBarrel(level.li);
        wd = new WallDeco(level);
        decals = new Decals(level, ponds);
        amb = new Ambient(level, gm, ponds, clusters);
        cur = new Curios(level, gm);
        ncx = (level.W + CHUNK - 1) / CHUNK;
        ncy = (level.H + CHUNK - 1) / CHUNK;
        chunks = new BufferedImage[ncx * ncy];
        areaOf = buildAreas();
        buildStaticLighting();
    }

    // ---------------------------------------------------------------- coordinates

    private int sx(double x) {
        return (int) Math.floor((x - camX) * k);
    }

    private int sy(double y) {
        return (int) Math.floor((y - camY) * k);
    }

    /** One art-pixel rectangle of tile (tx, ty), ax/ay in art pixels from the tile corner. */
    private void art(int tx, int ty, double ax, double ay, double w, double h, Color c) {
        double x = tx * 32 + ax * 2, y = ty * 32 + ay * 2;
        int X = sx(x), Y = sy(y);
        g.setColor(c);
        g.fillRect(X, Y, sx(x + w * 2) - X, sy(y + h * 2) - Y);
    }

    /** Draw a sprite with its bottom centre at map point (x, y). */
    private void sprite(BufferedImage im, double x, double y, boolean flip) {
        if (im == null) {
            return;
        }
        int w = (int) Math.round(im.getWidth() * a), h = (int) Math.round(im.getHeight() * a);
        int X = (int) Math.round((x - camX) * k - w / 2.0), Y = (int) Math.round((y - camY) * k - h);
        if (flip) {
            g.drawImage(im, X + w, Y, -w, h, null);
        } else {
            g.drawImage(im, X, Y, w, h, null);
        }
    }

    private static final java.util.Map<Integer, Color> COLS = new java.util.HashMap<>();

    private static Color col(int argb) {
        Color c = COLS.get(argb);
        if (c == null) {
            c = new Color(argb, true);
            COLS.put(argb, c);
        }
        return c;
    }

    private static Color col(String hex) {
        return col(Util.c(hex));
    }

    private static Color col(String hex, double alpha) {
        return col(Util.a(hex, alpha));
    }

    // ---------------------------------------------------------------- visibility (fog by area)

    private int[] buildAreas() {
        int n = L.W * L.H;
        int[] ar = new int[n];
        java.util.Arrays.fill(ar, -1);
        for (int y = 0; y < L.H; y++) {
            for (int x = 0; x < L.W; x++) {
                int kk = L.idx(x, y), o = L.owner[kk];
                if (L.tiles[kk] == Level.FLOOR || L.tiles[kk] == Level.PIT) {
                    ar[kk] = o >= 0 ? o : (L.corrOf[kk] >= 0 ? 1000 + L.corrOf[kk] : -1);
                }
            }
        }
        int[] out = ar.clone();
        for (int y = 0; y < L.H; y++) {
            for (int x = 0; x < L.W; x++) {
                int kk = L.idx(x, y);
                if (ar[kk] >= 0) {
                    continue;
                }
                int best = -1;
                for (int d = 1; d <= 3 && best < 0; d++) {
                    for (int dy = -d; dy <= d; dy++) {
                        for (int dx = -d; dx <= d; dx++) {
                            int xx = x + dx, yy = y + dy;
                            if (xx < 0 || yy < 0 || xx >= L.W || yy >= L.H) {
                                continue;
                            }
                            int v = ar[L.idx(xx, yy)];
                            if (v >= 0 && (best < 0 || (v < 1000 && best >= 1000))) {
                                best = v;
                            }
                        }
                    }
                }
                out[kk] = best;
            }
        }
        return out;
    }

    private boolean areaVisible(int ar) {
        if (gm.noFog) {
            return true;
        }
        if (ar < 0) {
            return false;
        }
        if (ar < 1000) {
            return L.rooms.get(ar).seen;
        }
        Level.Corridor c = L.corridors.get(ar - 1000);
        return c.seen || L.rooms.get(c.a).seen || L.rooms.get(c.b).seen;
    }

    boolean tileVisible(int x, int y) {
        if (x < 0 || y < 0 || x >= L.W || y >= L.H) {
            return false;
        }
        return areaVisible(areaOf[L.idx(x, y)]);
    }

    // ---------------------------------------------------------------- chunks

    private BufferedImage chunk(int cx, int cy) {
        int i = cy * ncx + cx;
        if (chunks[i] == null) {
            Pix p = new Pix(CHUNK * 16, CHUNK * 16, true);
            for (int y = 0; y < CHUNK; y++) {
                for (int x = 0; x < CHUNK; x++) {
                    int tx = cx * CHUNK + x, ty = cy * CHUNK + y;
                    if (tx < L.W && ty < L.H && (L.tiles[L.idx(tx, ty)] != Level.VOID || nearSolid(tx, ty))) {
                        painter.paint(p, x * 16, y * 16, tx, ty);
                    }
                }
            }
            chunks[i] = Pix.managed(p.img);
        }
        return chunks[i];
    }

    private boolean nearSolid(int x, int y) {
        return L.tileAt(x, y + 1) == Level.WALL || L.tileAt(x, y + 2) == Level.WALL;
    }

    // ---------------------------------------------------------------- main draw

    void draw(Graphics2D g2, double camX, double camY, double k, int vw, int vh, double time) {
        this.g = g2;
        this.camX = camX;
        this.camY = camY;
        this.k = k;
        this.a = 2 * k;
        this.vw = vw;
        this.vh = vh;
        tx0 = Math.max(0, (int) Math.floor(camX / 32) - 1);
        ty0 = Math.max(0, (int) Math.floor(camY / 32) - 2);
        tx1 = Math.min(L.W - 1, (int) Math.floor((camX + vw / k) / 32) + 1);
        ty1 = Math.min(L.H - 1, (int) Math.floor((camY + vh / k) / 32) + 3);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, vw, vh);
        int c0 = tx0 / CHUNK, c1 = tx1 / CHUNK, r0 = ty0 / CHUNK, r1 = ty1 / CHUNK;
        for (int cy = r0; cy <= r1; cy++) {
            for (int cx = c0; cx <= c1; cx++) {
                double x0 = cx * CHUNK * 32.0, y0 = cy * CHUNK * 32.0;
                int X = sx(x0), Y = sy(y0), X2 = sx(x0 + CHUNK * 32), Y2 = sy(y0 + CHUNK * 32);
                g.drawImage(chunk(cx, cy), X, Y, X2 - X, Y2 - Y, null);
            }
        }
        animatedTiles(time);
        decals.draw(this, time); // floor details go under the mid-room cover, so a long crack never crosses a rock pile
        drawClusters(time);
        wd.draw(this, gm, time);
        lamps(time);
        xb.drawScars(this, time);
        gm.drawUnder(this, time);
        amb.drawFloor(this, time);
        if (L.li == 4) {
            for (Prop p : L.props) {
                if (p.kind.equals("dstatue") && inView(p.x, p.y, 60) && tileVisible((int) (p.x / 32), (int) (p.y / 32))) {
                    HdProps.drawRing(this, gm, p, time);
                }
            }
        }
        objects(time);
        canopies(time);
        amb.drawAbove(this, time);
        cur.drawFx(this);
        gm.drawEffects(this, time);
        xb.drawBooms(this, time);
    }

    // ---------------------------------------------------------------- mid-room cover, one image per cluster

    private void drawClusters(double time) {
        for (Clusters.Cl c : clusters.list) {
            if (c.x1 < tx0 - 2 || c.x0 > tx1 + 2 || c.y1 < ty0 - 2 || c.y0 > ty1 + 2) {
                continue;
            }
            clusters.build(c);
            if (c.cv == null) {
                continue;
            }
            double x = c.x0 * 32.0 - Clusters.CM * 2, y = c.y0 * 32.0 - Clusters.CM * 2;
            int X = sx(x), Y = sy(y), X2 = sx(x + c.cv.getWidth() * 2), Y2 = sy(y + c.cv.getHeight() * 2);
            g.drawImage(c.cv, X, Y, X2 - X, Y2 - Y, null);
            if (c.anim != null) {
                int f = (int) Math.floor(time * (c.animRate > 0 ? c.animRate : 9)) % c.anim.length;
                g.drawImage(c.anim[f], X, Y, X2 - X, Y2 - Y, null);
            }
        }
    }

    // ---------------------------------------------------------------- animated tiles

    private void animatedTiles(double time) {
        int li = L.li;
        for (int y = ty0; y <= ty1; y++) {
            for (int x = tx0; x <= tx1; x++) {
                int kk = L.idx(x, y), t = L.tiles[kk];
                long h = Util.hash(x, y);
                if (t == Level.PIT) {
                    pitAnim(x, y, h, time);
                } else if (t == Level.FLOOR && li == 2 && L.owner[kk] == Level.CORRIDOR && L.lane[kk] == 2) {
                    channel(x, y, L.laneH[kk] != 0, time);
                } else if (t == Level.WALL && L.owner[kk] == Level.INNER) {
                    if (li == 2 && false) {
                        kelp(x, y, h, time);
                    } else if (li == 4 && h % 3 == 0 && false) {
                        int c = 3 + (int) (h % 9);
                        double f = time * 10 + (h % 13);
                        for (int r = 0; r < 16; r++) {
                            int v = Math.floorMod((int) Math.floor(r - f), 5);
                            art(x, y, c, r, 2, 1, col(v == 0 ? "#ffd050" : v == 1 ? "#ff9a2a" : v == 4 ? "#a02a0a" : "#e0501a"));
                        }
                    }
                }
            }
        }
    }

    private void pitAnim(int x, int y, long h, double time) {
        int li = L.li;
        if (li == 1) {
            double ph = (time * .5 + (h % 100) / 37.0) % 1;
            if (h % 4 == 1) {
                int bx = 3 + (int) ((h >>> 5) % 10), by = 4 + (int) ((h >>> 9) % 9);
                if (ph < .7) {
                    art(x, y, bx, by, 1, 1, col("#4a6a32"));
                    if (ph > .4) {
                        art(x, y, bx - 1, by, 1, 1, col("#3a5a2a"));
                        art(x, y, bx + 1, by, 1, 1, col("#3a5a2a"));
                    }
                } else {
                    art(x, y, bx - 1, by - 1, 1, 1, col("#5a7a3a"));
                    art(x, y, bx + 1, by + 1, 1, 1, col("#5a7a3a"));
                }
            }
            if (h % 6 == 2) {
                int o = (int) Math.floor(time * 2 + (h % 16)) % 14;
                art(x, y, o + 1, 7 + (int) (h % 5), 3, 1, col("#2a3e1c"));
            }
        } else if (li == 2) {
            double[] C = painter.pitCentre(L.idx(x, y));
            if (C == null) {
                return;
            }
            double tcx = x * 16 + 8, tcy = y * 16 + 8, r0 = Math.hypot(tcx - C[0], tcy - C[1]), a0 = Math.atan2(tcy - C[1], tcx - C[0]);
            for (int i = 0; i < 3; i++) {
                double r = Math.max(3, r0 + ((h >>> (i * 4)) % 11) - 5), th = a0 + ((h >>> (i * 3)) % 9) * .35 + time * C[2] * (1.8 / (1 + r / 14));
                double px = C[0] + Math.cos(th) * r - x * 16, py = C[1] + Math.sin(th) * r - y * 16;
                if (px >= 0 && px < 15 && py >= 0 && py < 16) {
                    art(x, y, (int) px, (int) py, i > 0 ? 1 : 2, 1, i == 2 ? col("#dcf5ff", .7) : col("#8cd2fa", .55));
                }
            }
            if (h % 4 == 0) {
                int b = (int) Math.floor((time * 7 + (h % 97)) % 16);
                art(x, y, 3 + (int) ((h >>> 6) % 10), 15 - b, 1, 1, col("#c8ebff", .7));
            }
        } else if (li == 3) {
            for (int i = 0; i < 2; i++) {
                double ph = (time * .7 + ((h >>> (i * 7)) % 100) / 37.0 + i * .5) % 1;
                int bx = 3 + (int) ((h >>> (i * 5)) % 9), by = 11 - (int) Math.floor(ph * 8);
                if (ph < .85) {
                    art(x, y, bx, by, 2, 1, col("#d090ff"));
                    art(x, y, bx - 1, by + 1, 1, 1, col("#d090ff"));
                    art(x, y, bx + 2, by + 1, 1, 1, col("#d090ff"));
                    art(x, y, bx, by + 2, 2, 1, col("#b060f0"));
                } else {
                    art(x, y, bx - 1, by, 1, 1, col("#f0d0ff"));
                    art(x, y, bx + 2, by, 1, 1, col("#f0d0ff"));
                }
            }
        } else if (li == 4) {
            int f = (int) Math.floor(time * 5 + (h % 9));
            for (int i = 0; i < 2; i++) {
                int c = (int) (((h >>> (i * 6)) + f) % 14), d = (int) ((h >>> (i * 6 + 3)) % 13);
                art(x, y, c, d, 2, 1, col((f + i) % 3 != 0 ? "#ffd050" : "#ff9a2a"));
            }
            if ((Math.floor(time * 2) + h) % 23 == 0) {
                art(x, y, 6, 6, 3, 3, col("#ffe080"));
            }
        }
    }

    /** web drawChannel: water flowing along the L3 corridor channels */
    private void channel(int x, int y, boolean hz, double time) {
        int u = hz ? x : y;
        for (int k = 0; k < 3; k++) {
            int o = (int) Math.floor((time * 13 + k * 5.3 + u * 16 + (k * 37 % 11)) % 16), row = 4 + ((k * 5 + (hz ? y : x) * 3) % 7), len = 3 + (k % 2);
            for (int i = 0; i < len; i++) {
                int a2 = (o + i) % 16;
                Color c = col(i == len - 1 ? "#7ec4ee" : "#2f78ae");
                if (hz) {
                    art(x, y, a2, row, 1, 1, c);
                } else {
                    art(x, y, row, a2, 1, 1, c);
                }
            }
        }
        int sp = (int) Math.floor(time * 3 + u * 1.7) % 9;
        if (sp < 2) {
            int a2 = (u * 5 + sp * 7) % 14 + 1, b = 5 + (u * 3) % 6;
            if (hz) {
                art(x, y, a2, b, 1, 1, col("#d8f0ff"));
            } else {
                art(x, y, b, a2, 1, 1, col("#d8f0ff"));
            }
        }
    }

    private static final String[][][] KELPC = {{{"#2a8a52", "#4ab86a"}, {"#2a6ab0", "#4a96e0"}}, {{"#3a9a5a", "#62c47a"}, {"#2e7a8a", "#4aa8b8"}}};

    /** Tall swaying kelp over the level 3 obstacle beds. */
    private void kelp(int x, int y, long h, double time) {
        int n = 2 + (h % 3 == 0 ? 1 : 0);
        for (int i = 0; i < n; i++) {
            int bx = 1 + i * (n == 3 ? 5 : 6) + (int) ((h >>> (i * 3)) % 3);
            int hh = 13 + (int) ((h >>> (i * 4)) % 9);
            String[] cols = KELPC[(int) ((h >>> i) & 1)][(int) ((h >>> (i + 2)) & 1)];
            double ph = time * 1.6 + h % 7 + i * 1.9;
            for (int s = 0; s < hh; s++) {
                double t = s / (double) hh;
                int sw = (int) Math.round(Math.sin(ph + s * .3) * 2 * t);
                Color c = col(s % 5 == 0 ? cols[1] : cols[0]);
                art(x, y, bx + sw, 14 - s, 1, 1, c);
                if (s % 4 == 2) {
                    art(x, y, bx + sw + ((s >> 2) % 2 == 1 ? 1 : -1), 14 - s, 1, 1, col(cols[1]));
                }
            }
        }
    }

    // ---------------------------------------------------------------- doors

    private boolean gateSeen(Gates.Gate gt) {
        return tileVisible(gt.x0, gt.y1) || tileVisible(gt.x0, gt.y1 + 1) || tileVisible(gt.x0, gt.y0 - 1);
    }

    private static String shade(int c, double f) {
        int r = Math.min(255, Math.max(0, (int) (((c >> 16) & 255) * f))), gg = Math.min(255, Math.max(0, (int) (((c >> 8) & 255) * f))), b = Math.min(255, Math.max(0, (int) ((c & 255) * f)));
        return String.format("#%02x%02x%02x", r, gg, b);
    }

    /** web tree canopies: big swaying leaf crowns drawn over everything, see-through while the player stands under one */
    private void canopies(double time) {
        double px = gm.playerX(), py = gm.playerY();
        for (Prop p : L.props) {
            boolean tree = p.kind.equals("tree");
            if (!(tree || p.kind.equals("cypress")) || !inView(p.x, p.y, 80) || !tileVisible((int) (p.x / 32), (int) (p.y / 32))) {
                continue;
            }
            int cc = p.cc == 0 ? Util.c(tree ? "#3D6B35" : "#2f4f2a") : p.cc;
            String base = shade(cc, 1);
            boolean under = Math.hypot(px - p.x, py - (p.y - 26)) < (p.cr > 0 ? p.cr : 18) + 8;
            double sw = Math.sin(time * 1.2 + p.wob) * 1.2 + (p.shk > 0 ? Math.sin(time * 40) * p.shk * 7 : 0);
            double R = tree ? p.cr : 0, H = tree ? 0 : p.ch, ext = tree ? R * 1.6 + 6 : 18;
            double top = tree ? R * 1.6 + 4 : H + 2;
            Cv c = lowBegin(p.x - ext, p.y - 16 - top, (int) Math.ceil(ext) + 2, (int) Math.ceil((top + ext * .2 + 4) / 2) + 2);
            c.globalAlpha = under ? .45 : .96;
            c.translate(p.x, p.y - 16);
            if (tree) {
                c.fillStyle(shade(cc, .7)); c.beginPath(); c.arc(sw, -R * .5, R, 0, 7); c.fill();
                c.fillStyle(base);
                for (double[] q : new double[][]{{-.45, -.6, .6}, {.45, -.55, .6}, {0, -.95, .62}, {-.2, -.25, .55}, {.3, -.2, .5}}) { c.beginPath(); c.arc(sw + q[0] * R, q[1] * R, q[2] * R, 0, 7); c.fill(); }
                c.fillStyle(shade(cc, 1.35));
                for (double[] q : new double[][]{{-.4, -.95, .22}, {.15, -1.15, .2}, {.45, -.75, .16}}) { c.beginPath(); c.arc(sw + q[0] * R, q[1] * R, q[2] * R, 0, 7); c.fill(); }
                if (p.wob > 4.5) {
                    c.fillStyle("#f0d070");
                    for (double[] q : new double[][]{{-.5, -.3}, {.4, -.9}, {.1, -.5}}) { c.beginPath(); c.arc(sw + q[0] * R, q[1] * R, 2, 0, 7); c.fill(); }
                }
            } else {
                c.fillStyle(shade(cc, .7)); c.beginPath(); c.moveTo(sw * .5, -H); c.quadraticCurveTo(14, -H * .45, 11, 0); c.lineTo(-11, 0); c.quadraticCurveTo(-14, -H * .45, sw * .5, -H); c.fill();
                c.fillStyle(base); c.beginPath(); c.moveTo(sw * .5, -H + 4); c.quadraticCurveTo(-11, -H * .45, -8, -2); c.lineTo(1, -2); c.quadraticCurveTo(2, -H * .5, sw * .5, -H + 4); c.fill();
                c.strokeStyle(shade(cc, .55)); c.lineWidth = 1;
                for (int k = 1; k < 5; k++) { c.beginPath(); c.moveTo(-6 + k, -H * k / 5); c.lineTo(6 - k, -H * k / 5 + 3); c.stroke(); }
            }
            lowEnd(c);
        }
    }

    /** one HD pixel rect (1 map unit) at map point (x, y) */
    void hR(double x, double y, int w, int h, String c) {
        int X = (int) Math.round((Math.round(x) - camX) * k), Y = (int) Math.round((Math.round(y) - camY) * k);
        g.setColor(col(Util.c(c)));
        g.fillRect(X, Y, Math.max(1, (int) Math.round(w * k)), Math.max(1, (int) Math.round(h * k)));
    }

    /** an HD pixel rect with its own alpha */
    void hRa(double x, double y, int w, int h, String c, double a) {
        if (a <= 0) {
            return;
        }
        int X = (int) Math.round((Math.round(x) - camX) * k), Y = (int) Math.round((Math.round(y) - camY) * k);
        g.setColor(col(c, Math.min(1, a)));
        g.fillRect(X, Y, Math.max(1, (int) Math.round(w * k)), Math.max(1, (int) Math.round(h * k)));
    }

    private static final java.awt.Font HINT_F = new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 11);

    /** a small hint over a prop ("bắn để mở"), centred on map point (x, y) */
    void hint(String t, double x, double y, double a) {
        java.awt.Font f = HINT_F.deriveFont((float) Math.max(9, 11 * k / 2));
        g.setFont(f);
        java.awt.FontMetrics fm = g.getFontMetrics();
        int X = (int) Math.round((x - camX) * k - fm.stringWidth(t) / 2.0), Y = (int) Math.round((y - camY) * k);
        Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0, 0, 0, (int) (200 * a)));
        g.drawString(t, X + 1, Y + 1);
        g.setColor(new Color(255, 240, 210, (int) (255 * a)));
        g.drawString(t, X, Y);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    }

    // ---------------------------------------------------------------- web-style drawing helpers (map coordinates), used by the ported layers

    interface GlowFn {
        void at(double x, double y, double r, int rgb, double a);
    }

    private float curA = 1;

    /** global alpha for the following bR, pR and dS calls (like ctx.globalAlpha) */
    void bA(double al) {
        curA = (float) Math.max(0, Math.min(1, al));
        g.setComposite(curA >= 1 ? AlphaComposite.SrcOver : AlphaComposite.SrcOver.derive(curA));
    }

    private int bX(double x) {
        return (int) Math.round((Math.round(x / 2) * 2 - camX) * k);
    }

    private int bY(double y) {
        return (int) Math.round((Math.round(y / 2) * 2 - camY) * k);
    }

    /** pxB.r: an art-pixel rect at map (x, y), w/h in art pixels, snapped to the art grid */
    void bR(double x, double y, double w, double h, int c) {
        int x0 = bX(x), y0 = bY(y);
        g.setColor(col(c));
        g.fillRect(x0, y0, bX(x + w * 2) - x0, bY(y + h * 2) - y0);
    }

    void bR(double x, double y, double w, double h, String c) {
        bR(x, y, w, h, Util.c(c));
    }

    /** pxB.sp: one art-pixel row from map x xa to xb */
    void bSp(double xa, double xb, double y, int c) {
        int x0 = bX(xa), y0 = bY(y), x1 = bX(xb);
        if (x1 > x0) {
            g.setColor(col(c));
            g.fillRect(x0, y0, x1 - x0, bY(y + 2) - y0);
        }
    }

    /** jagged pixel disc (q = vertical squash) */
    void xDisc(double cx, double cy, double r, double q, int c, int sd) {
        if (r < 1) {
            return;
        }
        int n = (int) Math.ceil(r * q / 2);
        for (int j = -n; j <= n; j++) {
            double dy = j * 2, v = 1 - Math.pow(dy / (r * q), 2);
            if (v <= 0) {
                continue;
            }
            double w = r * Math.sqrt(v) + (((Clusters.H2(j + 40, sd) % 3) - 1) * 2);
            if (w < 1) {
                continue;
            }
            bSp(cx - w, cx + w, cy + dy, c);
        }
    }

    /** web pR: art-pixel rect whose corner is map point (x, y) */
    void pR(double x, double y, double w, double h, int c) {
        int X = (int) Math.round((x - camX) * k), Y = (int) Math.round((y - camY) * k);
        g.setColor(col(c));
        g.fillRect(X, Y, (int) Math.round(w * a), (int) Math.round(h * a));
    }

    /** web dS: sprite with anchor (ax, ay) at map point (x, y) (.5, 1 = bottom centre) */
    void dS(BufferedImage im, double x, double y, double ax, double ay, double alpha, boolean flip) {
        if (im == null || alpha <= 0) {
            return;
        }
        double w = im.getWidth() * a, h = im.getHeight() * a;
        int X = (int) Math.round((x - camX) * k - w * ax), Y = (int) Math.round((y - camY) * k - h * ay);
        int W = (int) Math.round(w), H = (int) Math.round(h);
        float al = (float) Math.min(1, alpha * curA);
        if (al < 1) {
            g.setComposite(AlphaComposite.SrcOver.derive(al));
        }
        if (flip) {
            g.drawImage(im, X + W, Y, -W, H, null);
        } else {
            g.drawImage(im, X, Y, W, H, null);
        }
        if (al < 1) {
            bA(curA);
        }
    }

    // ---- web low-res pixel buffer for vector shapes: paths are drawn (antialiased) at art resolution, then blown up with hard edges
    private BufferedImage lowIm;
    private int lowAx, lowAy;

    /** a small art-resolution canvas whose transform takes map coordinates, covering aw x ah art pixels from map point (wx, wy) */
    Cv lowBegin(double wx, double wy, int aw, int ah) {
        lowAx = (int) Math.floor(wx / 2);
        lowAy = (int) Math.floor(wy / 2);
        lowIm = new BufferedImage(Math.max(1, aw), Math.max(1, ah), BufferedImage.TYPE_INT_ARGB);
        Cv c = new Cv(lowIm);
        c.translate(-lowAx, -lowAy);
        c.scale(.5, .5);
        c.smoothing(true);
        return c;
    }

    void lowEnd(Cv c) {
        c.dispose();
        int X = (int) Math.round((lowAx * 2 - camX) * k), Y = (int) Math.round((lowAy * 2 - camY) * k);
        int X2 = (int) Math.round(((lowAx + lowIm.getWidth()) * 2 - camX) * k), Y2 = (int) Math.round(((lowAy + lowIm.getHeight()) * 2 - camY) * k);
        g.drawImage(lowIm, X, Y, X2 - X, Y2 - Y, null);
    }

    /** an art-resolution image whose top-left art pixel is (ax, ay) */
    void lowBlit(BufferedImage im, int ax, int ay, double alpha) {
        if (alpha <= 0) {
            return;
        }
        if (alpha < 1) {
            g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
        }
        int X = (int) Math.round((ax * 2 - camX) * k), Y = (int) Math.round((ay * 2 - camY) * k);
        int X2 = (int) Math.round(((ax + im.getWidth()) * 2 - camX) * k), Y2 = (int) Math.round(((ay + im.getHeight()) * 2 - camY) * k);
        g.drawImage(im, X, Y, X2 - X, Y2 - Y, null);
        if (alpha < 1) {
            bA(curA);
        }
    }

    /** dSn, mirrored left/right when flip is set */
    void dSnF(BufferedImage im, double x, double y, boolean flip) {
        if (!flip) {
            dSn(im, x, y);
            return;
        }
        long ax = Math.round(x / 2 - im.getWidth() / 2.0), ay = Math.round(y / 2 - im.getHeight());
        int X = (int) Math.round((ax * 2 - camX) * k), Y = (int) Math.round((ay * 2 - camY) * k);
        int X2 = (int) Math.round(((ax + im.getWidth()) * 2 - camX) * k), Y2 = (int) Math.round(((ay + im.getHeight()) * 2 - camY) * k);
        g.drawImage(im, X2, Y, X - X2, Y2 - Y, null);
    }

    /** web dS in the pixel buffer: sprite bottom-centre at map point (x, y), snapped to the art grid */
    void dSn(BufferedImage im, double x, double y) {
        long ax = Math.round(x / 2 - im.getWidth() / 2.0), ay = Math.round(y / 2 - im.getHeight());
        int X = (int) Math.round((ax * 2 - camX) * k), Y = (int) Math.round((ay * 2 - camY) * k);
        int X2 = (int) Math.round(((ax + im.getWidth()) * 2 - camX) * k), Y2 = (int) Math.round(((ay + im.getHeight()) * 2 - camY) * k);
        g.drawImage(im, X, Y, X2 - X, Y2 - Y, null);
    }

    /** web sprHD sprites: 1 sprite pixel = 1 map unit (twice the art resolution), bottom-centre at (x, y) */
    void dSH(BufferedImage im, double x, double y, double alpha, boolean flip) {
        if (alpha <= 0) {
            return;
        }
        double w = im.getWidth(), h = im.getHeight();
        int X = (int) Math.round((Math.round(x - w / 2) - camX) * k), Y = (int) Math.round((Math.round(y - h) - camY) * k);
        int X2 = (int) Math.round((Math.round(x - w / 2) + w - camX) * k), Y2 = (int) Math.round((Math.round(y - h) + h - camY) * k);
        if (alpha < 1) {
            g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, alpha * curA)));
        }
        if (flip) {
            g.drawImage(im, X2, Y, X - X2, Y2 - Y, null);
        } else {
            g.drawImage(im, X, Y, X2 - X, Y2 - Y, null);
        }
        if (alpha < 1) {
            bA(curA);
        }
    }

    /** an art-pixel line between two map points */
    void bLine(double x0, double y0, double x1, double y1, int c) {
        double ax0 = Math.round(x0 / 2), ay0 = Math.round(y0 / 2), ax1 = Math.round(x1 / 2), ay1 = Math.round(y1 / 2);
        int n = (int) Math.max(Math.abs(ax1 - ax0), Math.abs(ay1 - ay0));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : i / (double) n;
            bR(Math.round(ax0 + (ax1 - ax0) * t) * 2, Math.round(ay0 + (ay1 - ay0) * t) * 2, 1, 1, c);
        }
    }

    /** web drawPoisonPuddle: opaque pixel goo that spreads to ~3x3 tiles, bubbles, then dries up from the edge */
    void poisonPuddle(double fx, double fy, double fR, double t, double life, int sd, double time) {
        double k = t < .3 ? t / .3 : t > life - .7 ? Math.max(0, (life - t) / .7) : 1;
        if (k <= 0) {
            return;
        }
        double R = fR * k / 2, p1 = (sd % 97) / 15.0, p2 = (sd % 61) / 9.0, ry = .82;
        long cx = Math.round(fx / 2), cy = Math.round(fy / 2);
        int ly = (int) Math.ceil(R * ry * 1.25), lim = (int) Math.ceil(R * 1.25);
        for (int y = -ly; y <= ly; y++) {
            int run = 0;
            String rc = null;
            for (int x = -lim; x <= lim + 1; x++) {
                String c = null;
                if (x <= lim) {
                    double a = Math.atan2(y / ry, x), rr = R * (1 + .16 * Math.sin(3 * a + p1) + .1 * Math.sin(5 * a + p2) + .06 * Math.sin(9 * a + p1 * 2)), d = Math.hypot(x, y / ry);
                    if (d < rr) {
                        double e = rr - d;
                        long h = Clusters.H2(x + sd, y * 3 + sd) % 100;
                        c = e < 1.2 ? "#2e1238" : e < 2.4 ? "#5a2a7a" : (h < 2 ? "#7ad04a" : h < 5 ? "#9a5ad0" : ((Math.floorMod(x + y + (int) Math.floor(time * 4), 9) == 0 && h < 40) ? "#a060e0" : "#6a2a8a"));
                    }
                }
                if (!java.util.Objects.equals(c, rc)) {
                    if (rc != null) {
                        pR((cx + run) * 2, (cy + y) * 2, x - run, 1, Util.c(rc));
                    }
                    run = x;
                    rc = c;
                }
            }
        }
        for (int i = 0; i < 5; i++) {
            double ph = (time * 1.4 + i * .37 + (sd % 7) * .1) % 1, a = i * 2.4 + sd, dd = R * .55 * ((i * 37 + sd) % 10) / 10;
            long bx = cx + Math.round(Math.cos(a) * dd), by = cy + Math.round(Math.sin(a) * dd * ry);
            if (ph < .6) {
                pR(bx * 2, by * 2, ph < .3 ? 1 : 2, ph < .3 ? 1 : 2, Util.c("#b0ff7a"));
            } else if (ph < .7) {
                pR((bx - 1) * 2, by * 2, 1, 1, Util.c("#c8ff9a"));
                pR((bx + 2) * 2, by * 2, 1, 1, Util.c("#c8ff9a"));
            }
        }
    }

    boolean inViewW(double x, double y, double pad) {
        return inView(x, y, pad);
    }

    /** pxB.img: image centred on map point (x, y), snapped to the art grid */
    void bImg(BufferedImage im, double x, double y) {
        double w = im.getWidth() * 2, h = im.getHeight() * 2;
        int x0 = bX(x - w / 2), y0 = bY(y - h / 2);
        g.drawImage(im, x0, y0, bX(x - w / 2 + w) - x0, bY(y - h / 2 + h) - y0, null);
    }

    /** part of an image (source pixels) drawn into the map rect (x, y, w, h) */
    void sub(BufferedImage im, int sx, int sy, int sw, int sh, double x, double y, double w, double h, double alpha) {
        int X = (int) Math.round((x - camX) * k), Y = (int) Math.round((y - camY) * k);
        int X2 = (int) Math.round((x + w - camX) * k), Y2 = (int) Math.round((y + h - camY) * k);
        float al = (float) Math.min(1, alpha * curA);
        if (al <= 0) {
            return;
        }
        if (al < 1) {
            g.setComposite(AlphaComposite.SrcOver.derive(al));
        }
        g.drawImage(im, X, Y, X2, Y2, sx, sy, sx + sw, sy + sh, null);
        if (al < 1) {
            bA(curA);
        }
    }

    // ---------------------------------------------------------------- torches, braziers, candles, jellies

    private boolean inView(double x, double y, double pad) {
        return x > camX - pad && y > camY - pad && x < camX + vw / k + pad && y < camY + vh / k + pad;
    }

    private void flame(double x, double y, double size, double time, double seed, int li) {
        String[] F = FLAME[li];
        double fl = Math.sin(time * 13 + seed * 3) * .5 + Math.sin(time * 7.3 + seed) * .5;
        int hgt = (int) Math.round(size + fl);
        int X = sx(x), Y = sy(y);
        int px = Math.max(1, (int) Math.round(a));
        for (int i = 0; i < hgt; i++) {
            double t = i / (double) Math.max(1, hgt - 1);
            int w = (int) Math.max(1, Math.round((size * .55) * (1 - t * .8)));
            int ox = (int) Math.round(Math.sin(time * 9 + seed + i) * t * 1.2);
            String c = t < .25 ? F[0] : t < .55 ? F[1] : t < .85 ? F[2] : F[3];
            if (i == 0) {
                c = F[0];
            }
            g.setColor(col(c));
            g.fillRect(X + (ox - w / 2) * px, Y - (i + 1) * px, w * px, px);
        }
    }

    /** wall torches; braziers, candelabras and jelly lamps stand on the floor and are depth-sorted with the props */
    private void lamps(double time) {
        for (Level.Light lt : L.lights) {
            if ("torch".equals(lt.kind) && inView(lt.x, lt.y, 40) && tileVisible((int) (lt.x / 32), (int) ((lt.y + 20) / 32))) {
                Lamps.sconce(this, lt, L.li, time);
            }
        }
    }

    private static boolean standLamp(Level.Light lt) {
        return "braz".equals(lt.kind) || "candle".equals(lt.kind) || "jelly".equals(lt.kind);
    }

    /** where the web version puts this light's glow: torches light the floor below them, lamps glow above their foot */
    private static double lightY(Level.Light lt, boolean glow) {
        switch (lt.kind) {
            case "torch": return lt.y + (glow ? 28 : 30);
            case "braz": return lt.y - 12;
            case "candle":
            case "jelly": return lt.y - 16;
            default: return lt.y;
        }
    }

    // ---------------------------------------------------------------- props, towers, portal (sorted by depth)

    private void objects(double time) {
        List<Object[]> list = new ArrayList<>(); // {y, kind, object}
        for (Prop p : L.props) {
            if (!inView(p.x, p.y, 80) || !tileVisible((int) (p.x / 32), (int) (p.y / 32))) {
                continue;
            }
            if (p.grp != null && !p.lead) {
                continue;
            }
            double depth = p.y;
            if (p.kind.equals("crack")) {
                depth -= 40;
            }
            list.add(new Object[]{depth, 0, p});
        }
        for (Level.Tower t : L.towers) {
            if (inView(t.x, t.y, 60) && tileVisible((int) (t.x / 32), (int) (t.y / 32))) {
                list.add(new Object[]{t.y, 2, t});
            }
        }
        for (Gates.Gate gt : gates.list) {
            if (inView(gt.cx, gt.cy, 110) && gateSeen(gt)) {
                list.add(new Object[]{Gates.side(gt) ? (gt.y1 + 1) * 32.0 : gt.base - 1, 3, gt});
            }
        }
        for (Level.Light lt : L.lights) {
            if (standLamp(lt) && inView(lt.x, lt.y, 40) && tileVisible((int) (lt.x / 32), (int) (lt.y / 32))) {
                list.add(new Object[]{lt.y, 4, lt});
            }
        }
        amb.addCrabs(list, this);
        list.sort(Comparator.comparingDouble(o -> (double) o[0]));
        for (Object[] o : list) {
            int kind = (int) o[1];
            if (kind == 0) {
                drawProp((Prop) o[2], time);
            } else if (kind == 3) {
                Gates.Gate gate = (Gates.Gate) o[2];
                if (Gates.side(gate)) gates.drawGateS(this, gate, time);
                else {
                    gates.drawGateJaw(this, gate);
                    gates.drawGateF(this, gate, time, gm.playerX(), gm.playerY());
                }
                gates.drawSeal(this, gate, time);
            } else if (kind == 5) {
                amb.drawCrab(this, (Ambient.Crab) o[2]);
            } else if (kind == 4) {
                Level.Light lt = (Level.Light) o[2];
                if ("braz".equals(lt.kind)) Lamps.brazier(this, lt, L.li, time);
                else if ("jelly".equals(lt.kind)) Lamps.jelly(this, lt, time);
                else Lamps.candelabra(this, lt, time);
            } else {
                Level.Tower t = (Level.Tower) o[2];
                sprite(Sprites.tower(t.st), t.x, t.y + 12, false);
                if (t.st.equals("cloud")) {
                    poisonCloud(t, time);
                }
            }
        }
        if (L.portal != null) {
            portal(L.portal[0], L.portal[1], time);
        }
    }

    private void drawProp(Prop p, double time) {
        if (p.kind.equals("dstatue")) {
            HdProps.drawStatue(this, p, p.x, time);
            return;
        }
        if (Curios.is(p.kind)) {
            cur.draw(this, p, p.x + (p.shake > 0 ? Math.sin(p.shake * 60) * 2 * p.shake / .3 : 0) + (p.hit > 0 ? Math.sin(p.hit * 90) * 1.5 : 0), time, gm.playerX(), gm.playerY());
            return;
        }
        if (HdProps.is(p.kind)) {
            HdProps.draw(this, gm, p, p.x + (p.shake > 0 ? Math.sin(p.shake * 60) * 2 * p.shake / .3 : 0), time);
            return;
        }
        if (p.kind.equals("tree") || p.kind.equals("cypress")) { // the trunk; the leaves are drawn over everything by canopies()
            Cv c = lowBegin(p.x - 8, p.y - 16, 9, 12);
            c.translate(p.x, p.y);
            c.fillStyle("#3a2a1a"); c.fillRect(-4, -14, 8, 18);
            c.fillStyle("#2a1e12"); c.fillRect(-7, 2, 4, 3); c.fillRect(3, 2, 5, 3);
            c.fillStyle("rgba(255,255,255,.08)"); c.fillRect(-3, -14, 2, 16);
            lowEnd(c);
            return;
        }
        if (p.kind.equals("candles") || p.kind.equals("candle") || p.kind.equals("redcandle")) {
            Lamps.candleProp(this, p, p.x + (p.hit > 0 ? Math.round(Math.sin(time * 80)) * 2 : 0), L.li, time);
            return;
        }
        if (p.kind.equals("xbarrel")) {
            double ox = p.hit > 0 ? Math.round(Math.sin(time * 80)) * 2 : 0;
            xb.drawXBarrel(this, p, p.x + ox, p.y, time);
            return;
        }
        BufferedImage im;
        double bottom = p.y + p.r * .55;
        if (p.grp != null && p.lead) {
            im = Sprites.group(p, p.grp.props.size(), L.li);
            if (im == null) {
                return;
            }
            // group sprites span all their cells: centre them on the whole group
            double minX = 1e9, maxX = -1e9, maxY = -1e9;
            for (Prop q : p.grp.props) {
                minX = Math.min(minX, q.x);
                maxX = Math.max(maxX, q.x);
                maxY = Math.max(maxY, q.y);
            }
            double cx = (minX + maxX) / 2;
            double by = p.kind.equals("crack") ? maxY + 9 : p.kind.equals("table") ? maxY + 12 : maxY + 14;
            shakeAndDraw(im, cx, by, p);
            return;
        }
        im = Sprites.prop(p, L.li);
        if (im == null) {
            return;
        }
        switch (p.kind) {
            case "tree":
            case "cypress":
            case "statue":
            case "pillar":
            case "pillar5":
            case "armor":
                bottom = p.y + 10;
                break;
            case "shelf":
                bottom = p.y + 16;
                break;
            case "feature":
                bottom = p.y + 26;
                break;
            case "stump":
            case "gcaul":
                bottom = p.y + 20;
                break;
            case "dstatue":
                bottom = p.y + 40;
                break;
            case "kbed":
            case "apillar":
            case "obsid":
            case "tomb":
            case "fence":
                bottom = p.y + 13;
                break;
            default:
                break;
        }
        shakeAndDraw(im, p.x, bottom, p);
        if (p.kind.equals("candles") || p.kind.equals("candle") || p.kind.equals("redcandle")) {
            double left = p.x - im.getWidth();
            double top = bottom - im.getHeight() * 2;
            for (int[] tip : Sprites.candleTips(p.kind)) {
                flame(left + (tip[0] + 1) * 2, top + (tip[1] + 1) * 2, 3, time, p.wob + tip[0], p.kind.equals("redcandle") ? 4 : 0);
            }
        }
        if (p.kind.equals("pumpkin")) {
            double fl = .5 + .5 * Math.sin(time * 8 + p.wob);
            int X = sx(p.x - 6), Y = sy(bottom - 14);
            g.setColor(col("#ffb040", .15 + .1 * fl));
            g.fillRect(X, Y, (int) (12 * k), (int) (8 * k));
        }
    }

    private void shakeAndDraw(BufferedImage im, double x, double y, Prop p) {
        double dx = p.shake > 0 ? Math.sin(p.shake * 60) * 2 * p.shake / .3 : 0;
        sprite(im, x + dx, y, p.v % 2 == 1 && flippable(p.kind));
        if (p.hit > 0) {
            Composite old = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(.6, p.hit * 4)));
            int w = (int) Math.round(im.getWidth() * a), h = (int) Math.round(im.getHeight() * a);
            g.setColor(Color.WHITE);
            g.fillRect((int) Math.round((x + dx - camX) * k - w / 2.0) + w / 4, (int) Math.round((y - camY) * k - h) + h / 4, w / 2, h / 2);
            g.setComposite(old);
        }
    }

    private static boolean flippable(String kind) {
        switch (kind) {
            case "bush":
            case "rocks":
            case "mstone":
            case "kelp":
            case "coral":
            case "shells":
            case "snail":
            case "bonepile":
            case "thorn":
            case "sbush":
            case "obsid":
            case "tree":
            case "kbed":
                return true;
            default:
                return false;
        }
    }

    private void poisonCloud(Level.Tower t, double time) {
        Composite old = g.getComposite();
        for (int i = 0; i < 9; i++) {
            double an = i * .7 + time * .6, rr = 30 + 30 * ((i * 37 % 10) / 10.0) + Math.sin(time * 2 + i) * 6;
            double x = t.x + Math.cos(an) * rr, y = t.y + Math.sin(an) * rr * .7;
            int s = (int) Math.round((10 + i % 3 * 4) * k);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, .35f));
            g.setColor(col(i % 2 == 0 ? "#8a3fc7" : "#b65bd9"));
            g.fillRect(sx(x) - s / 2, sy(y) - s / 2, s, s);
        }
        g.setComposite(old);
    }

    /** The portal to the next level: swirling rings of the level colour around a bright core, in art pixels. */
    private void portal(double x, double y, double time) {
        int lc = L.th.light;
        for (int i = 0; i < 4; i++) {
            double rx = (22 - i * 4) / 2.0, ry = (30 - i * 5) / 2.0, st = time * (2 + i) + i;
            int c = Util.a(Util.mix(lc, 0xFFFFFFFF, i * .15), .9 - i * .12);
            int n = (int) (ry * 5);
            for (int q = 0; q < n; q++) {
                double an = st + q / (double) n * 4.5; // about 258 degrees of each ring
                artDot(x + Math.cos(an) * rx * 2, y + Math.sin(an) * ry * 2, 1, c);
            }
        }
        disc(x, y, 7, Util.a("#fff5dc", .85));
        disc(x, y - 2, 4, Util.c("#ffffff"));
    }

    // ---------------------------------------------------------------- particles (debris and blasts), called by GameMap

    void particle(double x, double y, double size, int argb) {
        int s = Math.max(1, (int) Math.round(size * k));
        g.setColor(col(argb));
        g.fillRect(sx(x) - s / 2, sy(y) - s / 2, s, s);
    }

    /** A filled disc drawn in whole art pixels (blast fireball, poison puddle), so effects keep the chunky look. */
    void disc(double x, double y, double r, int argb) {
        if (r <= 0) {
            return;
        }
        g.setColor(col(argb));
        double ar = r / 2, cx = x / 2, cy = y / 2;
        for (int j = (int) Math.floor(cy - ar); j <= (int) Math.ceil(cy + ar); j++) {
            double dy = j + .5 - cy, hw = ar * ar - dy * dy;
            if (hw <= 0) {
                continue;
            }
            hw = Math.sqrt(hw);
            int i0 = (int) Math.round(cx - hw), i1 = (int) Math.round(cx + hw);
            if (i1 <= i0) {
                continue;
            }
            int X = sx(i0 * 2.0), Y = sy(j * 2.0);
            g.fillRect(X, Y, sx(i1 * 2.0) - X, sy(j * 2.0 + 2) - Y);
        }
    }

    /** Tint one whole tile (lava warning / hot floor). */
    void tile(int tx, int ty, int argb) {
        int X = sx(tx * 32.0), Y = sy(ty * 32.0);
        g.setColor(col(argb));
        g.fillRect(X, Y, sx(tx * 32.0 + 32) - X, sy(ty * 32.0 + 32) - Y);
    }

    /** One art pixel square at a map point, in a tile-aligned grid (keeps effects chunky). */
    void artDot(double x, double y, int size, int argb) {
        double gx = Math.floor(x / 2) * 2, gy = Math.floor(y / 2) * 2;
        int X = sx(gx), Y = sy(gy);
        g.setColor(col(argb));
        g.fillRect(X, Y, sx(gx + size * 2) - X, sy(gy + size * 2) - Y);
    }

    /** A ring two art pixels thick with a faint fill, in whole art pixels (blast shock wave). */
    void ring(double x, double y, double r, double alpha, int argb) {
        if (r <= 0 || alpha <= 0) {
            return;
        }
        disc(x, y, r * .7, Util.a(argb, alpha * .3));
        g.setColor(col(Util.a(argb, alpha)));
        double ro = r / 2, ri = ro - 2, cx = x / 2, cy = y / 2;
        for (int j = (int) Math.floor(cy - ro); j <= (int) Math.ceil(cy + ro); j++) {
            double dy = j + .5 - cy, o = ro * ro - dy * dy;
            if (o <= 0) {
                continue;
            }
            int a0 = (int) Math.round(cx - Math.sqrt(o)), a1 = (int) Math.round(cx + Math.sqrt(o));
            double in = ri * ri - dy * dy;
            int Y = sy(j * 2.0), H = sy(j * 2.0 + 2) - Y;
            if (in <= 0) {
                int X = sx(a0 * 2.0);
                g.fillRect(X, Y, sx(a1 * 2.0) - X, H);
            } else {
                int b0 = (int) Math.round(cx - Math.sqrt(in)), b1 = (int) Math.round(cx + Math.sqrt(in));
                int X = sx(a0 * 2.0);
                g.fillRect(X, Y, sx(b0 * 2.0) - X, H);
                X = sx(b1 * 2.0);
                g.fillRect(X, Y, sx(a1 * 2.0) - X, H);
            }
        }
    }

    // ---------------------------------------------------------------- darkness, lights and fog (drawn after the other teams' sprites)

    private static final String[] SHADE = {"#0a0503", "#030803", "#010812", "#06030a", "#0a0202"};
    private static final int LIGHTMAP_SCALE = 4;
    private double lightR = -1;

    private void buildStaticLighting() {
        List<StaticLighting.Light> holes = new ArrayList<>();
        List<StaticLighting.Light> glows = new ArrayList<>();
        for (Level.Light lt : L.lights) {
            boolean torch = "torch".equals(lt.kind);
            if (torch || standLamp(lt)) {
                animatedLights.add(lt);
            } else {
                holes.add(new StaticLighting.Light(lt.x, lightY(lt, false), lt.r, 0, .9));
            }
            glows.add(new StaticLighting.Light(lt.x, lightY(lt, true), lt.r * .8, lt.c,
                    "pool".equals(lt.kind) ? .18 : torch ? .24 : .16));
        }
        Room lobby = L.rooms.get(0);
        holes.add(new StaticLighting.Light(lobby.ccx, lobby.ccy - 32, L.li == 4 ? 150 : 170, 0, .85));
        if (L.li == 3 || L.li == 4) {
            for (int y = 0; y < L.H; y++) {
                for (int x = 0; x < L.W; x++) {
                    if (L.tiles[L.idx(x, y)] != Level.PIT) continue;
                    if (L.li == 4) holes.add(new StaticLighting.Light(x * 32 + 16, y * 32 + 16, 44, 0, .5));
                    glows.add(new StaticLighting.Light(x * 32 + 16, y * 32 + 16,
                            L.li == 4 ? 30 : 26, L.li == 4 ? 0xFF7A2E : 0xC060FF, L.li == 4 ? .12 : .07));
                }
            }
        }
        if (L.li == 2) {
            glows.add(new StaticLighting.Light(lobby.ccx, lobby.ccy - 36, 80, 0xBFEFFF, .22));
        } else if (L.li == 4) {
            glows.add(new StaticLighting.Light(lobby.ccx, lobby.ccy - 32, 120, 0xD1263A, .15));
        } else if (L.li == 0) {
            glows.add(new StaticLighting.Light(lobby.ccx, lobby.ccy - 12, 90, 0xFF9A30, .25));
        }
        staticLighting.setSources(holes, glows);
    }

    void overlay(Graphics2D g2, double camX, double camY, double k, int vw, int vh, double px, double py, double time) {
        if (vw <= 0 || vh <= 0) return;
        this.camX = camX;
        this.camY = camY;
        this.k = k;
        this.vw = vw;
        this.vh = vh;
        // the wall caps outside the rooms are pitch black (only the stone rim around each room shows), like the web version
        maskOutside(g2);
        if (L.li == 4) {
            dmOverMask(g2, time);
        }
        int sc = LIGHTMAP_SCALE, w = (vw + sc - 1) / sc + 2, h = (vh + sc - 1) / sc + 2;
        if (dark == null || dark.getWidth() != w || dark.getHeight() != h) {
            dark = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        }
        Room cur = L.roomOf(px, py);
        boolean lobby = cur != null && "lobby".equals(cur.type), corr = cur == null;
        Graphics2D d = dark.createGraphics();
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        d.setComposite(AlphaComposite.Src);
        d.setColor(col(SHADE[L.li], L.th.dark * (lobby ? .8 : 1)));
        d.fillRect(0, 0, w, h);
        ks = k / sc;
        hd = d;
        staticLighting.drawHoles(d, camX, camY, ks, w, h);
        // the player's own light covers most of the screen and fades at the edges (smaller in corridors)
        double full = Math.hypot(vw, vh) / 2 / k * 1.05, want = corr ? full * .7 : full;
        lightR = lightR < 0 ? want : lightR + (want - lightR) * .08;
        hole(px, py, lightR, 1);
        for (Level.Light lt : animatedLights) {
            if (!inView(lt.x, lightY(lt, false), lt.r * 1.1)) {
                continue;
            }
            boolean torch = "torch".equals(lt.kind);
            double fl = "jelly".equals(lt.kind) ? 1 + Math.sin(time * 2.2 + lt.f) * .1 : (torch || standLamp(lt)) ? 1 + Math.sin(time * 9 + lt.f) * .04 + Math.sin(time * 23 + lt.f) * .03 : 1;
            hole(lt.x, lightY(lt, false), lt.r * fl, .9);
        }
        for (Level.Tower t : L.towers) {
            if ("cloud".equals(t.st) || "warn".equals(t.st)) {
                hole(t.x, t.y, 90, .6);
            }
        }
        amb.holes(this, this::hole);
        for (Prop p : L.props) { // props that glow (web d.light)
            Object[] pl = HdProps.light(p);
            if (pl != null && inView(p.x, p.y, 110)) {
                hole(p.x, p.y - (Double) pl[1], p.kind.equals("glowfl") ? 105 : 70, .75);
            }
        }
        for (double[] e : gm.extraLights()) {
            hole(e[0], e[1], e[2], e[3]);
        }
        if (L.portal != null) {
            hole(L.portal[0], L.portal[1], 140, 1);
        }
        // coloured glow around flames, lava, poison and crystals (a soft tint, never a full-screen filter)
        staticLighting.drawGlows(d, camX, camY, ks, w, h);
        // Cluster art discovers its glow positions lazily on the first draw.
        if (L.li == 3 || L.li == 4) {
            for (Clusters.Cl c : clusters.list) {
                for (double[] q : c.glows) {
                    glow(q[0], q[1], L.li == 3 ? 34 : 26,
                            L.li == 3 ? 0xB060FF : 0xFF6A2A, L.li == 3 ? .2 : .17);
                }
            }
        }
        for (Gates.Gate gt : gates.list) {
            if (inView(gt.cx, gt.cy, 90)) {
                gates.gateGlow(gt, this::glow, time);
            }
        }
        for (Prop p : L.props) {
            if (p.kind.equals("xbarrel") && inView(p.x, p.y, 40)) {
                xb.xbGlow(p, this::glow, time);
            }
        }
        xb.boomGlows(this::glow);
        amb.glows(this, this::glow, time);
        this.cur.glows(this, this::glow);
        for (Prop p : L.props) {
            Object[] pl = HdProps.light(p);
            if (pl != null && inView(p.x, p.y, 70)) {
                boolean gf = p.kind.equals("glowfl");
                glow(p.x, p.y - (Double) pl[1], gf ? 62 : 40, Util.c((String) pl[0]), gf ? .22 + .1 * Math.sin(time * 2.2 + p.wob) : .25);
            }
            if (p.kind.equals("dstatue") && inView(p.x, p.y, 60)) { // web dstatueGlow
                glow(p.x, p.y + 14, 44, Util.c("#ff5a20"), .15 + .05 * Math.sin(time * 3 + p.wob));
                glow(p.x, p.y - 44, 12, Util.c("#ff2a1a"), .3);
            }
        }
        for (double[] e : gm.extraGlows()) {
            glow(e[0], e[1], e[2], (int) e[3], e[4]);
        }
        if (L.portal != null) {
            glow(L.portal[0], L.portal[1], 90, L.th.light, .35);
        }
        // fog: areas not discovered yet are pitch black
        d.setComposite(AlphaComposite.SrcOver);
        d.setColor(Color.BLACK);
        int x0 = Math.max(0, (int) Math.floor(camX / 32) - 1), y0 = Math.max(0, (int) Math.floor(camY / 32) - 1);
        int x1 = Math.min(L.W - 1, (int) Math.floor((camX + vw / k) / 32) + 1), y1 = Math.min(L.H - 1, (int) Math.floor((camY + vh / k) / 32) + 1);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                if (!tileVisible(x, y)) {
                    int X = (int) Math.floor((x * 32 - camX) * ks), Y = (int) Math.floor((y * 32 - camY) * ks);
                    int X2 = (int) Math.floor(((x + 1) * 32 - camX) * ks), Y2 = (int) Math.floor(((y + 1) * 32 - camY) * ks);
                    d.fillRect(X, Y, Math.max(1, X2 - X), Math.max(1, Y2 - Y));
                }
            }
        }
        d.dispose();
        hd = null;
        // Interpolate premultiplied pixels once, then use Java2D's inexpensive 1:1 alpha blit.
        g2.drawImage(lightmapScaler.scale(dark, vw, vh), 0, 0, null);
    }

    private double ks;
    private Graphics2D hd;
    private static BufferedImage HOLE;
    private static final Map<Integer, BufferedImage> GLOWS = new HashMap<>();

    /** Pre-drawn soft light (same gradient as the web: 1 → .6 at 55% → 0). Cutting it out of the dark layer is cheap. */
    static BufferedImage holeImg() {
        if (HOLE == null) {
            HOLE = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D q = HOLE.createGraphics();
            q.setPaint(new RadialGradientPaint(48f, 48f, 48f, new float[]{0f, .55f, 1f},
                    new Color[]{new Color(0, 0, 0, 255), new Color(0, 0, 0, 153), new Color(0, 0, 0, 0)}));
            q.fillRect(0, 0, 96, 96);
            q.dispose();
        }
        return HOLE;
    }

    static BufferedImage glowImg(int rgb) {
        int c = rgb & 0xFFFFFF;
        BufferedImage im = GLOWS.get(c);
        if (im == null) {
            im = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D q = im.createGraphics();
            q.setPaint(new RadialGradientPaint(32f, 32f, 32f, new float[]{0f, 1f}, new Color[]{new Color(c | 0xFF000000, true), new Color(c, true)}));
            q.fillRect(0, 0, 64, 64);
            q.dispose();
            GLOWS.put(c, im);
        }
        return im;
    }

    private void hole(double x, double y, double r, double a) {
        if (!(a > 0) || !(r > 0) || !inView(x, y, r)) {
            return;
        }
        double X = (x - camX) * ks, Y = (y - camY) * ks, R = r * ks;
        if (R < .5) {
            return;
        }
        hd.setComposite(AlphaComposite.DstOut.derive((float) Math.min(1, a)));
        hd.drawImage(holeImg(), (int) Math.round(X - R), (int) Math.round(Y - R), (int) Math.round(2 * R), (int) Math.round(2 * R), null);
    }

    private void glow(double x, double y, double r, int rgb, double a) {
        if (!(a > 0) || !(r > 0) || !inView(x, y, r)) {
            return;
        }
        double X = (x - camX) * ks, Y = (y - camY) * ks, R = r * ks;
        if (R < .5) {
            return;
        }
        hd.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, a)));
        hd.drawImage(glowImg(rgb), (int) Math.round(X - R), (int) Math.round(Y - R), (int) Math.round(2 * R), (int) Math.round(2 * R), null);
    }

    private boolean isOp(int x, int y) {
        int t = L.tileAt(x, y);
        return t == Level.FLOOR || t == Level.PIT;
    }

    private boolean faceW(int x, int y) {
        return L.tileAt(x, y) == Level.WALL && L.owner[L.idx(x, y)] != Level.INNER && isOp(x, y + 1);
    }

    private boolean masked(int x, int y) {
        int t = L.tileAt(x, y);
        if (t != Level.WALL && t != Level.VOID) {
            return false;
        }
        if (t == Level.WALL && L.owner[L.idx(x, y)] == Level.INNER) {
            return false;
        }
        if (t == Level.WALL && isOp(x, y + 1)) {
            return false;
        }
        return !(faceW(x, y + 1) && !isOp(x, y));
    }

    /** the big L5 top-door statues stand taller than the wall: redraw the part that pokes above the wall face over the black mask */
    private void dmOverMask(Graphics2D g2, double time) {
        this.g = g2;
        java.awt.Shape old = g2.getClip();
        for (Gates.Gate gt : gates.list) {
            if (gt.sd != 'T' || !inView(gt.cx, gt.base, 180) || !gateSeen(gt)) {
                continue;
            }
            java.awt.geom.Area clip = new java.awt.geom.Area();
            for (int y = gt.y1 - 6; y < gt.y1; y++) {
                for (int x = gt.x0 - 3; x <= gt.x1 + 3; x++) {
                    if (masked(x, y)) {
                        int X = sx(x * 32), Y = sy(y * 32);
                        clip.add(new java.awt.geom.Area(new java.awt.Rectangle(X, Y, sx(x * 32 + 32) - X, sy(y * 32 + 32) - Y)));
                    }
                }
            }
            if (clip.isEmpty()) {
                continue;
            }
            g2.clip(clip);
            for (double[] st : Gates.dmStatues(gt)) {
                gates.drawDemonOne(this, gt, st, 1, time);
            }
            g2.setClip(old);
        }
    }

    private static final int[] MA = {0, 12, 20, 32};

    /** Web maskOutside: black over every wall cap and void, keeping only the stone rim next to open floor. */
    private void maskOutside(Graphics2D g2) {
        g2.setColor(Color.BLACK);
        int x0 = Math.max(0, (int) Math.floor(camX / 32) - 1), y0 = Math.max(0, (int) Math.floor(camY / 32) - 1);
        int x1 = Math.min(L.W - 1, (int) Math.floor((camX + vw / k) / 32) + 1), y1 = Math.min(L.H - 1, (int) Math.floor((camY + vh / k) / 32) + 1);
        boolean[] keep = new boolean[9];
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int kk = L.idx(x, y), t = L.tiles[kk];
                if (t != Level.WALL && t != Level.VOID) {
                    continue;
                }
                if (t == Level.WALL && L.owner[kk] == Level.INNER) {
                    continue;
                }
                if (t == Level.WALL && isOp(x, y + 1)) {
                    continue;
                }
                if (faceW(x, y + 1) && !isOp(x, y)) {
                    continue;
                }
                java.util.Arrays.fill(keep, false);
                if (t == Level.WALL) {
                    boolean N = isOp(x, y - 1), E = isOp(x + 1, y), Wd = isOp(x - 1, y);
                    if (Wd) {
                        keep[0] = keep[3] = keep[6] = true;
                    }
                    if (E) {
                        keep[2] = keep[5] = keep[8] = true;
                    }
                    if (N) {
                        keep[0] = keep[1] = keep[2] = true;
                    }
                    if (!N && !E && isOp(x + 1, y - 1)) {
                        keep[2] = true;
                    }
                    if (!N && !Wd && isOp(x - 1, y - 1)) {
                        keep[0] = true;
                    }
                    if (!E && isOp(x + 1, y + 1)) {
                        keep[2] = keep[5] = keep[8] = true;
                    }
                    if (!Wd && isOp(x - 1, y + 1)) {
                        keep[0] = keep[3] = keep[6] = true;
                    }
                } else if (L.tileAt(x, y + 1) == Level.WALL && !isOp(x, y + 2)) {
                    if (faceW(x + 1, y + 1) && !isOp(x + 1, y + 1) && isOp(x + 1, y + 2)) {
                        keep[2] = keep[5] = keep[8] = true;
                    }
                    if (faceW(x - 1, y + 1) && isOp(x - 1, y + 2)) {
                        keep[0] = keep[3] = keep[6] = true;
                    }
                }
                double X = x * 32, Y = y * 32;
                for (int r = 0; r < 3; r++) {
                    for (int c = 0; c < 3; c++) {
                        if (!keep[r * 3 + c]) {
                            int sx0 = (int) Math.floor((X + MA[c] - camX) * k), sy0 = (int) Math.floor((Y + MA[r] - camY) * k);
                            int sx1 = (int) Math.ceil((X + MA[c + 1] - camX) * k), sy1 = (int) Math.ceil((Y + MA[r + 1] - camY) * k);
                            g2.fillRect(sx0, sy0, sx1 - sx0, sy1 - sy0);
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- minimap

    void minimap(Graphics2D g2, int x, int y, int w, int h, double px, double py) {
        double s = Math.min(w / (double) L.W, h / (double) L.H);
        int ox = x + (int) ((w - L.W * s) / 2), oy = y + (int) ((h - L.H * s) / 2);
        g2.setColor(new Color(0, 0, 0, 170));
        g2.fillRect(x, y, w, h);
        for (Room r : L.rooms) {
            if (!r.known && !r.seen && !gm.noFog) {
                continue;
            }
            Color c = "boss".equals(r.type) ? new Color(200, 60, 50)
                    : "lobby".equals(r.type) ? new Color(120, 200, 140) : r.isCleared() ? new Color(110, 110, 130) : new Color(170, 170, 190);
            g2.setColor(r.seen || gm.noFog ? c : c.darker().darker());
            g2.fillRect(ox + (int) (r.x0 * s), oy + (int) (r.y0 * s), Math.max(2, (int) (r.w * s)), Math.max(2, (int) (r.h * s)));
        }
        g2.setColor(new Color(90, 90, 100));
        for (Level.Corridor c : L.corridors) {
            if (!c.seen && !L.rooms.get(c.a).seen && !L.rooms.get(c.b).seen && !gm.noFog) {
                continue;
            }
            int[] t0 = c.tiles.get(0), t1 = c.tiles.get(c.tiles.size() - 1);
            g2.fillRect(ox + (int) (Math.min(t0[0], t1[0]) * s), oy + (int) (Math.min(t0[1], t1[1]) * s),
                    Math.max(1, (int) ((Math.abs(t1[0] - t0[0]) + 1) * s)), Math.max(1, (int) ((Math.abs(t1[1] - t0[1]) + 1) * s)));
        }
        g2.setColor(Color.WHITE);
        g2.fillRect(ox + (int) (px / 32 * s) - 2, oy + (int) (py / 32 * s) - 2, 4, 4);
    }
}
