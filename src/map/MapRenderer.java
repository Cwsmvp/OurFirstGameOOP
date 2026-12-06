package map;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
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

    final Level L;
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
    final Sight sight;
    final Shelves shelves;
    final CorrDeco corr;
    final Eggs eggs;
    private BufferedImage dark, full;
    private int[] hrow;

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
        sight = new Sight(level);
        shelves = new Shelves(level, gm, clusters);
        corr = new CorrDeco(level);
        eggs = new Eggs(level);
        eggs.gm = gm;
    }

    /** the tiles in this box changed (a level 4 bookshelf came down): paint their chunks again */
    void tilesChanged(int x0, int y0, int x1, int y1) {
        for (int cy = Math.max(0, y0 / CHUNK); cy <= Math.min(ncy - 1, y1 / CHUNK); cy++) {
            for (int cx = Math.max(0, x0 / CHUNK); cx <= Math.min(ncx - 1, x1 / CHUNK); cx++) {
                chunks[cy * ncx + cx] = null;
            }
        }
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

    // ---------------------------------------------------------------- visibility (see Sight: only the player's room or corridor, plus its doors)

    boolean tileVisible(int x, int y) {
        if (!gm.fogOn()) {
            return x >= 0 && y >= 0 && x < L.W && y < L.H;
        }
        return sight.tileAlpha(x, y) < .985;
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

    /** the time of the frame being drawn */
    private double now;

    /** get ready to draw single things with the helpers (bR, dS, hLine...) outside a full draw() */
    void begin(Graphics2D g2, double camX, double camY, double k, int vw, int vh) {
        this.g = g2;
        this.camX = camX;
        this.camY = camY;
        this.k = k;
        this.a = 2 * k;
        this.vw = vw;
        this.vh = vh;
        free = false;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        bA(1);
    }

    void draw(Graphics2D g2, double camX, double camY, double k, int vw, int vh, double time) {
        this.g = g2;
        now = time;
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
        corr.drawFloor(this, time);
        drawClusters(time);
        wd.draw(this, gm, time);
        corr.drawWall(this, time);
        lamps(time);
        xb.drawScars(this, time);
        gateFloor(time);
        gm.drawUnder(this, time);
        free = true;
        amb.drawFloor(this, time);
        free = false;
        if (L.li == 4) {
            for (Prop p : L.props) {
                if (p.kind.equals("dstatue") && inView(p.x, p.y, 60) && tileVisible((int) (p.x / 32), (int) (p.y / 32))) {
                    HdProps.drawRing(this, gm, p, time);
                }
            }
        }
        objects(time);
        canopies(time);
        free = true;
        amb.drawAbove(this, time);
        cur.drawFx(this);
        Atmos.draw(this, L, camX, camY, vw / k, vh / k, time);
        free = false;
        sign();
        free = true;
        gm.drawEffects(this, time);
        shelves.draw(this, time);
        xb.drawBooms(this, time);
        free = false;
    }

    // ---------------------------------------------------------------- mid-room cover, one image per cluster

    /** draw a cluster image with the 3-tile strip around the hit column swaying sideways, in slices */
    private void shaken(BufferedImage im, Clusters.Cl c, double x, double y, double time) {
        int w = im.getWidth(), h = im.getHeight();
        int a0 = Math.max(0, Math.min(w, (c.shx - 1 - c.x0) * 16 + Clusters.CM)), a1 = Math.max(a0, Math.min(w, (c.shx + 2 - c.x0) * 16 + Clusters.CM));
        if (a0 > 0) part(im, x, y, 0, 0, a0, h, 0);
        if (a1 < w) part(im, x, y, a1, 0, w - a1, h, 0);
        double sw = Math.sin(time * 40) * c.shk * 2;
        for (int r = 0; r < h; r += 2) {
            int off = (int) Math.round(sw * (1 - (double) r / h));
            part(im, x, y, a0, r, a1 - a0, Math.min(2, h - r), off);
        }
    }

    /** part of an art-resolution image whose top-left is at map point (x, y), moved by off art pixels */
    private void part(BufferedImage im, double x, double y, int ax, int ay, int aw, int ah, int off) {
        if (aw <= 0 || ah <= 0) return;
        int X = sx(x + (ax + off) * 2), Y = sy(y + ay * 2), X2 = sx(x + (ax + aw + off) * 2), Y2 = sy(y + (ay + ah) * 2);
        g.drawImage(im, X, Y, X2, Y2, ax, ay, ax + aw, ay + ah, null);
    }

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
            if (c.sw != null) { // bamboo and kelp sway all the time (painted live at twice the art resolution)
                if (!tileVisible((c.x0 + c.x1) / 2, (c.y0 + c.y1) / 2) && !tileVisible(c.x0, c.y1) && !tileVisible(c.x1, c.y0)) {
                    continue;
                }
                c.sw.render(time, c.shk, (c.shx - c.x0) * 16 + Clusters.CM + 8);
                g.drawImage(c.sw.img, X, Y, X2 - X, Y2 - Y, null);
                continue;
            }
            BufferedImage an = c.anim == null ? null : c.anim[(int) Math.floor(time * (c.animRate > 0 ? c.animRate : 9)) % c.anim.length];
            if (c.shk > 0) { // a shot bamboo grove / kelp wall sways around the hit column (the top moves most)
                shaken(c.cv, c, x, y, time);
                if (an != null) shaken(an, c, x, y, time);
                continue;
            }
            g.drawImage(c.cv, X, Y, X2 - X, Y2 - Y, null);
            if (an != null) {
                g.drawImage(an, X, Y, X2 - X, Y2 - Y, null);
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

    /** the side-wall door slabs and the L1 lower jaw lie on the floor layer */
    private void gateFloor(double time) {
        for (Gates.Gate gt : gates.list) {
            if (Gates.side(gt)) {
                if (inView(gt.cx, gt.cy, 80) && tileVisible((int) (gt.cx / 32), (int) (gt.cy / 32))) {
                    gates.drawGateS(this, gt, time);
                }
            } else if (inView(gt.cx, gt.base, 60) && gateSeen(gt)) {
                gates.drawGateJaw(this, gt);
            }
        }
    }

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
            // the crown sways as one piece, placed to the exact screen pixel (free mode), so it glides instead of shimmering
            double sw = (Math.sin(time * 1.2 + p.wob) * 1.7 + Math.sin(time * 2.3 + p.wob * 1.7) * .5) * (tree ? 1 : .6) + (p.shk > 0 ? Math.sin(time * 40) * p.shk * 7 : 0);
            boolean of = free;
            free = true;
            double R = tree ? p.cr : 0, H = tree ? 0 : p.ch, ext = tree ? R * 1.6 + 6 : 18;
            double top = tree ? R * 1.6 + 4 : H + 2;
            Cv c = lowBegin(Math.floor(p.x - ext) + sw, Math.floor(p.y - 16 - top), (int) Math.ceil(ext) + 2, (int) Math.ceil((top + ext * .2 + 4) / 2) + 2);
            c.globalAlpha = under ? .45 : .96;
            c.translate(p.x + sw, p.y - 16);
            if (tree) {
                c.fillStyle(shade(cc, .7)); c.beginPath(); c.arc(0, -R * .5, R, 0, 7); c.fill();
                c.fillStyle(base);
                for (double[] q : new double[][]{{-.45, -.6, .6}, {.45, -.55, .6}, {0, -.95, .62}, {-.2, -.25, .55}, {.3, -.2, .5}}) { c.beginPath(); c.arc(q[0] * R, q[1] * R, q[2] * R, 0, 7); c.fill(); }
                c.fillStyle(shade(cc, 1.35));
                for (double[] q : new double[][]{{-.4, -.95, .22}, {.15, -1.15, .2}, {.45, -.75, .16}}) { c.beginPath(); c.arc(q[0] * R, q[1] * R, q[2] * R, 0, 7); c.fill(); }
                if (p.wob > 4.5) {
                    c.fillStyle("#f0d070");
                    for (double[] q : new double[][]{{-.5, -.3}, {.4, -.9}, {.1, -.5}}) { c.beginPath(); c.arc(q[0] * R, q[1] * R, 2, 0, 7); c.fill(); }
                }
            } else {
                c.fillStyle(shade(cc, .7)); c.beginPath(); c.moveTo(0, -H); c.quadraticCurveTo(14, -H * .45, 11, 0); c.lineTo(-11, 0); c.quadraticCurveTo(-14, -H * .45, 0, -H); c.fill();
                c.fillStyle(base); c.beginPath(); c.moveTo(0, -H + 4); c.quadraticCurveTo(-11, -H * .45, -8, -2); c.lineTo(1, -2); c.quadraticCurveTo(2, -H * .5, 0, -H + 4); c.fill();
                c.strokeStyle(shade(cc, .55)); c.lineWidth = 1;
                for (int k = 1; k < 5; k++) { c.beginPath(); c.moveTo(-6 + k, -H * k / 5); c.lineTo(6 - k, -H * k / 5 + 3); c.stroke(); }
            }
            lowEnd(c);
            free = of;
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

    private final java.util.HashMap<Integer, java.awt.BasicStroke> strokes = new java.util.HashMap<>();

    /** a thin hard-edged streak between two map points (sparks), wd map units thick */
    void hLine(double x0, double y0, double x1, double y1, double wd, String c, double a) {
        if (a <= 0) {
            return;
        }
        int s = Math.max(1, (int) Math.round(wd * k));
        java.awt.BasicStroke st = strokes.computeIfAbsent(s, v -> new java.awt.BasicStroke(v, java.awt.BasicStroke.CAP_SQUARE, java.awt.BasicStroke.JOIN_MITER));
        java.awt.Stroke os = g.getStroke();
        g.setStroke(st);
        g.setColor(col(c, Math.min(1, a)));
        g.drawLine((int) Math.round((x0 - camX) * k), (int) Math.round((y0 - camY) * k), (int) Math.round((x1 - camX) * k), (int) Math.round((y1 - camY) * k));
        g.setStroke(os);
    }

    /** an image stretched over the map rectangle (x, y, w, h), optionally mirrored */
    void imgW(BufferedImage im, double x, double y, double w, double h, double alpha, boolean flip) {
        int X = (int) Math.round((x - camX) * k), Y = (int) Math.round((y - camY) * k), X2 = (int) Math.round((x + w - camX) * k), Y2 = (int) Math.round((y + h - camY) * k);
        Composite oc = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive((float) Math.max(0, Math.min(1, alpha))));
        Object ip = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (flip) g.drawImage(im, X2, Y, X - X2, Y2 - Y, null);
        else g.drawImage(im, X, Y, X2 - X, Y2 - Y, null);
        if (ip != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ip);
        g.setComposite(oc);
    }

    private static final java.awt.Font SIGN_F = new java.awt.Font(java.awt.Font.SERIF, java.awt.Font.BOLD, 13);

    /** web: the wooden "MÀN n" sign in the lobby, right of the spawn */
    private void sign() {
        Room lb = L.rooms.get(0);
        double x = lb.ccx + 3.5 * 32, y = L.spawnY + 8;
        if (!inViewW(x, y, 100)) {
            return;
        }
        hR(x - 2, y, 4, 18, "#3a2a1a");
        hR(x - 34, y - 18, 68, 22, "#5a4028");
        g.setFont(SIGN_F.deriveFont((float) (13 * k)));
        java.awt.FontMetrics fm = g.getFontMetrics();
        String t = "MÀN " + (L.li + 1);
        Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setColor(col("#ece4d6"));
        g.drawString(t, (int) Math.round((x - camX) * k - fm.stringWidth(t) / 2.0), (int) Math.round((y - 3 - camY) * k));
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    }

    private static final java.awt.Font HINT_F = new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 11);

    /** a small hint over a prop ("bắn để mở"), centred on map point (x, y) */
    void hint(String t, double x, double y, double a) {
        java.awt.Font f = HINT_F.deriveFont((float) Math.max(9, 11 * k / 2));
        g.setFont(f);
        java.awt.FontMetrics fm = g.getFontMetrics();
        int X = (int) Math.round((x - camX) * k - fm.stringWidth(t) / 2.0), Y = (int) Math.round((y - camY) * k);
        Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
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

    /**
     * Free mode: moving things (creatures, sparks, smoke, motes) are placed at their exact position instead of being
     * snapped to the art grid, so they glide instead of hopping 3 screen pixels at a time. Their size stays chunky.
     */
    private boolean free;

    void free(boolean on) {
        free = on;
    }

    /** a map coordinate on the art grid (or left as it is in free mode) */
    double sn(double v) {
        return free ? v : Math.round(v / 2) * 2;
    }

    private int bX(double x) {
        return (int) Math.round((sn(x) - camX) * k);
    }

    private int bY(double y) {
        return (int) Math.round((sn(y) - camY) * k);
    }

    /** pxB.r: an art-pixel rect at map (x, y), w/h in art pixels, snapped to the art grid */
    void bR(double x, double y, double w, double h, int c) {
        int x0 = bX(x), y0 = bY(y);
        g.setColor(col(c));
        if (free) {
            g.fillRect(x0, y0, Math.max(1, (int) Math.round(w * a)), Math.max(1, (int) Math.round(h * a)));
            return;
        }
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

    /** a filled polygon in whole art-pixel rows (the red strips that warn of a coming blow) */
    void poly(double[] xs, double[] ys, int c) {
        double y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        for (double v : ys) {
            y0 = Math.min(y0, v);
            y1 = Math.max(y1, v);
        }
        int n = xs.length;
        double[] hit = new double[n];
        for (double y = Math.floor(y0 / 2) * 2 + 1; y <= y1; y += 2) {
            int m = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                if ((ys[i] <= y) != (ys[j] <= y)) {
                    hit[m++] = xs[i] + (y - ys[i]) / (ys[j] - ys[i]) * (xs[j] - xs[i]);
                }
            }
            java.util.Arrays.sort(hit, 0, m);
            for (int q = 0; q + 1 < m; q += 2) {
                bSp(hit[q], hit[q + 1], y - 1, c);
            }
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
    private double lowFx, lowFy;

    /** a small art-resolution canvas whose transform takes map coordinates, covering aw x ah art pixels from map point (wx, wy) */
    Cv lowBegin(double wx, double wy, int aw, int ah) {
        lowFx = free ? wx / 2 : Math.floor(wx / 2);
        lowFy = free ? wy / 2 : Math.floor(wy / 2);
        lowAx = (int) Math.floor(wx / 2);
        lowAy = (int) Math.floor(wy / 2);
        lowIm = new BufferedImage(Math.max(1, aw), Math.max(1, ah), BufferedImage.TYPE_INT_ARGB);
        Cv c = new Cv(lowIm);
        c.translate(-lowFx, -lowFy);
        c.scale(.5, .5);
        c.smoothing(true);
        return c;
    }

    void lowEnd(Cv c) {
        c.dispose();
        int X = (int) Math.round((lowFx * 2 - camX) * k), Y = (int) Math.round((lowFy * 2 - camY) * k);
        int X2 = X + (int) Math.round(lowIm.getWidth() * a), Y2 = Y + (int) Math.round(lowIm.getHeight() * a);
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
        if (free) {
            dS(im, x, y, .5, 1, 1, true);
            return;
        }
        long ax = Math.round(x / 2 - im.getWidth() / 2.0), ay = Math.round(y / 2 - im.getHeight());
        int X = (int) Math.round((ax * 2 - camX) * k), Y = (int) Math.round((ay * 2 - camY) * k);
        int X2 = (int) Math.round(((ax + im.getWidth()) * 2 - camX) * k), Y2 = (int) Math.round(((ay + im.getHeight()) * 2 - camY) * k);
        g.drawImage(im, X2, Y, X - X2, Y2 - Y, null);
    }

    /** web dS in the pixel buffer: sprite bottom-centre at map point (x, y), snapped to the art grid */
    void dSn(BufferedImage im, double x, double y) {
        if (free) {
            dS(im, x, y, .5, 1, 1, false);
            return;
        }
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
        return "braz".equals(lt.kind) || "candle".equals(lt.kind) || "jelly".equals(lt.kind) || "wisp".equals(lt.kind);
    }

    /** where the web version puts this light's glow: torches light the floor below them, lamps glow above their foot */
    private static double lightY(Level.Light lt, boolean glow) {
        switch (lt.kind) {
            case "torch": return lt.y + (glow ? 28 : 30);
            case "braz": return lt.y - 12;
            case "candle":
            case "jelly": return lt.y - 16;
            case "wisp": return lt.y - 22;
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
            if (!Gates.side(gt) && inView(gt.cx, gt.base, 90) && gateSeen(gt)) {
                list.add(new Object[]{gt.base - 1, 3, gt});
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
                gates.drawGateF(this, (Gates.Gate) o[2], time, gm.playerX(), gm.playerY());
            } else if (kind == 5) {
                amb.drawCrab(this, (Ambient.Crab) o[2]);
            } else if (kind == 4) {
                Level.Light lt = (Level.Light) o[2];
                if ("braz".equals(lt.kind)) Lamps.brazier(this, lt, L.li, time);
                else if ("jelly".equals(lt.kind)) Lamps.jelly(this, lt, time);
                else if ("wisp".equals(lt.kind)) Lamps.wisp(this, lt, time);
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
        if (p.kind.equals("feature")) { // the lobby centrepiece of each level (web drawFeature)
            Curios.drawFeature(this, p, time);
            return;
        }
        if (Eggs.is(p.kind)) {
            eggs.draw(this, p, time, gm.playerX(), gm.playerY());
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
            double by = p.kind.equals("crack") ? maxY + 17 : p.kind.equals("table") ? maxY + 12 : maxY + 14;
            shakeAndDraw(im, cx, by, p);
            return;
        }
        im = Sprites.prop(p, L.li);
        if (im == null) {
            return;
        }
        switch (p.kind) {
            case "urn":
            case "pot":
            case "blackurn":
                bottom = p.y + 10;
                break;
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
        if (p.kind.equals("cauldron") || p.kind.equals("gcaul")) { // the brew bubbles and steams
            boolean big = p.kind.equals("gcaul");
            double sy = bottom - im.getHeight() * 2 + (big ? 14 : 8), hw = big ? 20 : 9;
            for (int i = 0; i < (big ? 3 : 2); i++) {
                double tt = time * (.9 + i * .23) + p.wob + i * .37, u = tt % 1;
                double bx = p.x + ((Util.hash((int) p.x + i * 7, (int) Math.floor(tt)) % 100) / 100.0 - .5) * hw * 1.4;
                if (u < .45) {
                    bR(bx, sy, 1, 1, "#e8c0ff");
                } else if (u < .75) {
                    bR(bx - 1, sy - 2, 2, 2, "#e8c0ff");
                    bR(bx - 1, sy - 2, 1, 1, "#ffffff");
                } else {
                    bR(bx - 4, sy - 2, 1, 1, "#f4e0ff");
                    bR(bx + 3, sy - 2, 1, 1, "#f4e0ff");
                    bR(bx, sy - 6, 1, 1, "#f4e0ff");
                }
            }
            for (int i = 0; i < (big ? 4 : 2); i++) {
                double u = (time * .42 + i / (big ? 4.0 : 2.0) + p.wob) % 1;
                bA(.34 * (1 - u));
                xDisc(p.x + Math.sin(u * 5 + i * 2 + p.wob) * (big ? 7 : 4), sy - 6 - u * (big ? 46 : 26), (big ? 5 : 3) + u * (big ? 7 : 4), 1, Util.c("#dcc4f0"), i);
            }
            bA(1);
        }
        if (p.kind.equals("pumpkin")) {
            double fl = .5 + .5 * Math.sin(time * 8 + p.wob);
            int X = sx(p.x - 6), Y = sy(bottom - 14);
            g.setColor(col("#ffb040", .15 + .1 * fl));
            g.fillRect(X, Y, (int) (12 * k), (int) (8 * k));
        }
    }

    /** how far (map units) the top of a plant prop sways in the draught; 0 = it stands still */
    private static double swayAmp(String k) {
        switch (k) {
            case "kelp": return 3.2;
            case "flowers": return 1.8;
            case "glowfl": return 1.6;
            case "bush": return 1.1;
            case "chomper": return 1.5;
            case "gshroom": return .8;
            case "thorn": case "vines": case "kbed": return .9;
            case "sbush": return 1.0;
            default: return 0;
        }
    }

    /**
     * An image drawn bottom-centred at map point (x, y), ps map units per image pixel, its rows bent sideways so the top
     * moves amp map units (a soft sway; wave > 0 makes a ripple run up it). Rows that land on the same screen column are
     * drawn in one go.
     */
    void swayImg(BufferedImage im, double x, double y, double ps, double amp, double ph, double freq, double wave, boolean flip, double time) {
        int iw = im.getWidth(), ih = im.getHeight();
        double left = x - iw * ps / 2, top = y - ih * ps;
        int run0 = 0, runX = Integer.MIN_VALUE;
        for (int r = 0; r <= ih; r++) {
            int X = Integer.MAX_VALUE;
            if (r < ih) {
                double t = (ih - 1 - r) / (double) Math.max(1, ih - 1);
                double s = Math.sin(time * freq + ph - t * ih * wave) * .8 + Math.sin(time * freq * 1.7 + ph * 1.3) * .2;
                X = (int) Math.round((left + amp * Math.pow(t, 1.5) * s - camX) * k);
            }
            if (X != runX) {
                if (runX != Integer.MIN_VALUE && r > run0) {
                    int Y0 = (int) Math.round((top + run0 * ps - camY) * k), Y1 = (int) Math.round((top + r * ps - camY) * k), X1 = runX + (int) Math.round(iw * ps * k);
                    if (flip) {
                        g.drawImage(im, X1, Y0, runX, Y1, 0, run0, iw, r, null);
                    } else {
                        g.drawImage(im, runX, Y0, X1, Y1, 0, run0, iw, r, null);
                    }
                }
                run0 = r;
                runX = X;
            }
        }
    }

    private void shakeAndDraw(BufferedImage im, double x, double y, Prop p) {
        double dx = p.shake > 0 ? Math.sin(p.shake * 60) * 2 * p.shake / .3 : 0;
        double sa = swayAmp(p.kind);
        if (sa > 0) {
            boolean fl = p.v % 2 == 1 && flippable(p.kind);
            double kick = p.shk > 0 ? p.shk * 6 : 0;
            swayImg(im, x + dx, y, 2, sa + kick, p.wob * 1.7 + p.x * .013, kick > 0 ? 18 : "kelp".equals(p.kind) ? 2.1 : 1.9, "kelp".equals(p.kind) ? .09 : 0, fl, now);
        } else {
            sprite(im, x + dx, y, p.v % 2 == 1 && flippable(p.kind));
        }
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
        if (free) {
            g.setColor(col(argb));
            g.fillRect((int) Math.round((x - camX) * k), (int) Math.round((y - camY) * k), (int) Math.round(size * a), (int) Math.round(size * a));
            return;
        }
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

    void overlay(Graphics2D g2, double camX, double camY, double k, int vw, int vh, double px, double py, double time) {
        this.camX = camX;
        this.camY = camY;
        this.k = k;
        this.a = 2 * k;
        this.vw = vw;
        this.vh = vh;
        boolean fog = gm.fogOn();
        double fullR = Math.hypot(vw, vh) / 2 / k * 1.05;
        if (fog) {
            // what the player cannot see is covered in hard-edged blocks: black, or half dark for rooms seen from a corridor
            // (the wall caps outside the rooms are part of it). A door is then drawn again over whatever hides part of it.
            areaMask(g2);
            doorsOver(g2, time, px, py, fullR);
        } else {
            // the wall caps outside the rooms are pitch black (only the stone rim around each room shows), like the web version
            maskOutside(g2);
            if (L.li == 4) {
                dmOverMask(g2, time);
            }
        }
        int sc = 4, w = vw / sc + 2, h = vh / sc + 2;
        if (dark == null || dark.getWidth() != w || dark.getHeight() != h) {
            dark = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
            vis = new byte[w * h];
        }
        Graphics2D d = dark.createGraphics();
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        d.setComposite(AlphaComposite.Src);
        // the layer starts fully dark; the lamps cut their light out of it, then lightPass gives every room and corridor
        // its own darkness and the player's own light
        d.setColor(col(SHADE[L.li]));
        d.fillRect(0, 0, w, h);
        ks = k / sc;
        hd = d;
        Room lb = L.rooms.get(0);
        double pulse = 0; // the web heartbeat pulse is switched off for good
        for (Level.Light lt : L.lights) {
            if (!inView(lt.x, lt.y, lt.r)) {
                continue;
            }
            boolean torch = "torch".equals(lt.kind);
            double fl = "jelly".equals(lt.kind) ? 1 + Math.sin(time * 2.2 + lt.f) * .1 : (torch || standLamp(lt)) ? 1 + Math.sin(time * 9 + lt.f) * .04 + Math.sin(time * 23 + lt.f) * .03 : 1;
            hole(lt.x, lightY(lt, false), lt.r * fl, .9);
        }
        hole(lb.ccx, lb.ccy - 32, L.li == 4 ? 150 + pulse * 40 : 170, .85);
        if (L.li == 4) {
            for (int y = ty0; y <= ty1; y++) {
                for (int x = tx0; x <= tx1; x++) {
                    if (L.tiles[L.idx(x, y)] == Level.PIT) {
                        hole(x * 32 + 16, y * 32 + 16, 44, .5);
                    }
                }
            }
        }
        for (Level.Tower t : L.towers) {
            if ("cloud".equals(t.st) || "warn".equals(t.st)) {
                hole(t.x, t.y, 90, .6);
            }
        }
        amb.holes(this, this::hole);
        this.cur.holes(this, this::hole);
        xb.boomHoles(this::hole);
        if (L.li == 4) { // the clash of the demon statues' swords lights up the doorway
            for (Gates.Gate gt : gates.list) {
                if (inView(gt.cx, gt.cy, 200)) {
                    gates.gateHoles(gt, this::hole);
                }
            }
        }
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
        if (L.li == 4 && pulse > 0) {
            for (Level.Light lt : L.lights) {
                if (inView(lt.x, lt.y, lt.r)) {
                    hole(lt.x, lt.y + 20, lt.r * .6, pulse * .25);
                }
            }
        }
        lightPass(w, h, px, py, fullR, fog);
        // coloured glow around flames, lava, poison and crystals (a soft tint, never a full-screen filter)
        for (Level.Light lt : L.lights) {
            if (inView(lt.x, lt.y, lt.r)) {
                boolean torch = "torch".equals(lt.kind);
                glow(lt.x, lightY(lt, true), lt.r * .8, lt.c, "pool".equals(lt.kind) ? .18 : torch ? .24 : .16);
            }
        }
        if (L.li == 4) {
            for (int y = ty0; y <= ty1; y++) {
                for (int x = tx0; x <= tx1; x++) {
                    if (L.tiles[L.idx(x, y)] == Level.PIT) {
                        glow(x * 32 + 16, y * 32 + 16, 30, 0xFF7A2E, .12);
                    }
                }
            }
        }
        if (L.li == 3 || L.li == 4) {
            for (Clusters.Cl c : clusters.list) {
                for (double[] q : c.glows) {
                    if (inView(q[0], q[1], 40)) {
                        glow(q[0], q[1], L.li == 3 ? 34 : 26, L.li == 3 ? 0xB060FF : 0xFF6A2A, L.li == 3 ? .2 : .17);
                    }
                }
            }
        }
        if (L.li == 3) {
            for (int y = ty0; y <= ty1; y++) {
                for (int x = tx0; x <= tx1; x++) {
                    if (L.tiles[L.idx(x, y)] == Level.PIT) {
                        glow(x * 32 + 16, y * 32 + 16, 26, 0xC060FF, .07);
                    }
                }
            }
        }
        if (L.li == 2) {
            glow(lb.ccx, lb.ccy - 36, 80, 0xBFEFFF, .22);
        } else if (L.li == 4) {
            glow(lb.ccx, lb.ccy - 32, 120, 0xD1263A, .15 + pulse * .25);
        } else if (L.li == 0) {
            glow(lb.ccx, lb.ccy - 12, 90, 0xFF9A30, .25);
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
        Atmos.glows(this, L, camX, camY, vw / k, vh / k, time, this::glow);
        amb.glows(this, this::glow, time);
        this.cur.glows(this, this::glow, time);
        corr.glows(this, this::glow, time);
        eggs.glows(this, this::glow, time);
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
        d.dispose();
        hd = null;
        if (fog) {
            trim(w, h);
        }
        blit(g2, w, h, sc);
    }

    // ---------------------------------------------------------------- what the player sees (see Sight)

    /** per pixel of the dark layer: how much of it shows (255 = a lit area, 128 = dimmed, 0 = unseen) */
    private byte[] vis;
    private int[] lpTx = new int[0], lpPc;
    private double[] lpBx, lpDx2;

    /**
     * Gives every pixel of the dark layer the darkness of the area under it. A room is bright and the player's light
     * reaches past the screen edges; a corridor is a dark tunnel where the light closes in to about 70% and the lamps
     * light the way; an area the player is not in gets no darkness here (the block mask dims or hides it instead).
     * While a change spreads through an area its blocks switch from one look to the other one by one.
     */
    private void lightPass(int w, int h, double px, double py, double fullR, boolean fog) {
        int[] buf = ((java.awt.image.DataBufferInt) dark.getRaster().getDataBuffer()).getData();
        Sight S = sight;
        int[] A = S.A, B = S.A2, sub = S.sub;
        int W = L.W, H = L.H, NR = S.NR, curType = S.curA >= NR ? 1 : 0;
        double inv = 1 / ks, dkRoom = L.th.dark, dkLobby = dkRoom * .8, dkCorr = Math.min(.86, L.th.dark * 1.45);
        double rR = fullR * 1.5, rC = fullR * .7, iR2 = 1 / (rR * rR), iC2 = 1 / (rC * rC);
        if (lpTx.length < w) {
            lpTx = new int[w];
            lpPc = new int[w];
            lpBx = new double[w];
            lpDx2 = new double[w];
        }
        for (int i = 0; i < w; i++) {
            double mx = camX + (i + .5) * inv;
            int tx = (int) Math.floor(mx / 32);
            double off = mx - tx * 32;
            lpTx[i] = tx < 0 || tx >= W ? -1 : tx;
            lpPc[i] = off < 12 ? 0 : off < 20 ? 1 : 2;
            lpBx[i] = Sight.mid(mx);
            lpDx2[i] = (mx - px) * (mx - px);
        }
        for (int j = 0; j < h; j++) {
            double my = camY + (j + .5) * inv, by = Sight.mid(my), dy2 = (my - py) * (my - py);
            int ty = (int) Math.floor(my / 32), o = j * w;
            boolean rowIn = ty >= 0 && ty < H;
            double offY = my - ty * 32;
            int pr = offY < 12 ? 0 : offY < 20 ? 3 : 6;
            for (int i = 0; i < w; i++, o++) {
                int a = -1, b = -1;
                if (rowIn && lpTx[i] >= 0) {
                    int kk = ty * W + lpTx[i], s = sub[kk];
                    if (s < 0) {
                        a = A[kk];
                        b = B[kk];
                    } else {
                        a = S.pieceA(s, pr + lpPc[i]);
                        b = S.pieceB(s, pr + lpPc[i]);
                    }
                }
                double f = 1;
                int type;
                if (!fog) {
                    type = a < 0 ? curType : a < NR ? 0 : 1;
                } else if (a < 0) {
                    vis[o] = 0;
                    buf[o] = 0;
                    continue;
                } else {
                    S.eval(a, lpBx[i], by);
                    double dk = S.eD;
                    f = S.eF;
                    if (b >= 0 && dk > 0) {
                        S.eval(b, lpBx[i], by);
                        if (S.eD < dk || (S.eD == dk && S.eF > f)) {
                            dk = S.eD;
                            f = S.eF;
                            a = b;
                        }
                    }
                    vis[o] = (byte) (int) (255 * (1 - dk) + .5);
                    if (f <= 0) {
                        buf[o] = 0;
                        continue;
                    }
                    type = a < NR ? 0 : 1;
                }
                double amb, u2 = lpDx2[i] + dy2;
                if (type == 0) {
                    amb = a == 0 ? dkLobby : dkRoom;
                    u2 *= iR2;
                } else {
                    amb = dkCorr;
                    u2 *= iC2;
                }
                if (u2 <= .1764) { // inside the fully clear middle of the player's light (42% of its radius)
                    buf[o] = 0;
                    continue;
                }
                double m = amb * f;
                if (u2 < 1) {
                    double t = (Math.sqrt(u2) - .42) / .58;
                    m *= t * t * (3 - 2 * t);
                }
                int im = (int) (m * 256), p = buf[o];
                buf[o] = ((((p >>> 8) & 0xFF00FF) * im) & 0xFF00FF00) | ((((p & 0xFF00FF) * im) >>> 8) & 0xFF00FF);
            }
        }
    }

    /** the darkness of the player's own area at a map point (the same numbers as lightPass), for things drawn over the mask */
    private double lightAt(int area, double x, double y, double px, double py, double fullR) {
        boolean room = area < sight.NR;
        double amb = room ? (area == 0 ? L.th.dark * .8 : L.th.dark) : Math.min(.86, L.th.dark * 1.45), R = fullR * (room ? 1.5 : .7);
        double u = Math.hypot(x - px, y - py) / R;
        if (u <= .42) {
            return 0;
        }
        if (u >= 1) {
            return amb;
        }
        double t = (u - .42) / .58;
        return amb * t * t * (3 - 2 * t);
    }

    /** the coloured glows fade with the area they fall on: half over a dimmed room, nothing over what is unseen */
    private void trim(int w, int h) {
        int[] buf = ((java.awt.image.DataBufferInt) dark.getRaster().getDataBuffer()).getData();
        for (int o = 0, n = w * h; o < n; o++) {
            int v = vis[o] & 255, p = buf[o];
            if (v == 255 || p == 0) {
                continue;
            }
            if (v == 0) {
                buf[o] = 0;
                continue;
            }
            int im = v + (v >> 7);
            buf[o] = ((((p >>> 8) & 0xFF00FF) * im) & 0xFF00FF00) | ((((p & 0xFF00FF) * im) >>> 8) & 0xFF00FF);
        }
    }

    private interface Blk {
        void at(double x0, double y0, double x1, double y1, int al);
    }

    /** darkness 0..255 of a tile piece that belongs to areas a and b (the lighter one counts), at a block centre */
    private int dk255(int a, int b, double bx, double by) {
        if (a < 0) {
            return 255;
        }
        double d = sight.dark(a, bx, by);
        if (b >= 0 && d > 0) {
            d = Math.min(d, sight.dark(b, bx, by));
        }
        return (int) (d * 255 + .5);
    }

    private final int[] cellAl = new int[64];

    /**
     * Walks the tiles x0..x1, y0..y1 and reports every stretch that is not fully lit as a rectangle in map units with
     * its darkness 0..255. Plain tiles are joined along the row; a wall tile whose pieces belong to different areas is
     * reported piece by piece, and a tile a change is spreading through block by block.
     */
    private void darkRuns(int x0, int y0, int x1, int y1, Blk f) {
        Sight S = sight;
        int W = L.W, H = L.H;
        for (int ty = y0; ty <= y1; ty++) {
            int run = 0, runX = x0;
            for (int tx = x0; tx <= x1 + 1; tx++) {
                int al;
                if (tx > x1) {
                    al = -1;
                } else if (tx < 0 || ty < 0 || tx >= W || ty >= H) {
                    al = 255;
                } else {
                    int kk = ty * W + tx, a = S.A[kk], b = S.A2[kk];
                    if (S.sub[kk] >= 0 || (a >= 0 && S.busy(a)) || (b >= 0 && S.busy(b))) {
                        al = -2;
                    } else {
                        al = dk255(a, b, 0, 0);
                    }
                }
                if (al != run) {
                    if (run > 0) {
                        f.at(runX * 32.0, ty * 32.0, tx * 32.0, ty * 32.0 + 32, run);
                    }
                    run = al;
                    runX = tx;
                }
                if (al == -2) {
                    inside(tx, ty, f);
                    run = 0;
                    runX = tx + 1;
                }
            }
        }
    }

    private static final int[] CUT3 = {0, 12, 20, 32};

    /** one tile in detail: its 3 x 3 wall pieces, or 8-unit blocks (4-unit cells where pieces and blocks mix) while a change spreads */
    private void inside(int tx, int ty, Blk f) {
        Sight S = sight;
        int kk = ty * L.W + tx, s = S.sub[kk], n;
        double X = tx * 32.0, Y = ty * 32.0;
        boolean busy = false;
        if (s < 0) {
            busy = true;
        } else {
            for (int p = 0; p < 9 && !busy; p++) {
                int a = S.pieceA(s, p), b = S.pieceB(s, p);
                busy = (a >= 0 && S.busy(a)) || (b >= 0 && S.busy(b));
            }
        }
        int[] al = cellAl;
        if (!busy) {
            n = 3;
            for (int p = 0; p < 9; p++) {
                al[p] = dk255(S.pieceA(s, p), S.pieceB(s, p), 0, 0);
            }
        } else {
            n = s < 0 ? 4 : 8;
            double cs = 32.0 / n;
            for (int cy = 0; cy < n; cy++) {
                double by = Sight.mid(Y + (cy + .5) * cs);
                int pr = s < 0 ? 0 : (cy < 3 ? 0 : cy < 5 ? 3 : 6);
                for (int cx = 0; cx < n; cx++) {
                    double bx = Sight.mid(X + (cx + .5) * cs);
                    if (s < 0) {
                        al[cy * n + cx] = dk255(S.A[kk], S.A2[kk], bx, by);
                    } else {
                        int p = pr + (cx < 3 ? 0 : cx < 5 ? 1 : 2);
                        al[cy * n + cx] = dk255(S.pieceA(s, p), S.pieceB(s, p), bx, by);
                    }
                }
            }
        }
        for (int r = 0; r < n; ) {
            int r2 = r + 1;
            rows:
            while (r2 < n) {
                for (int c = 0; c < n; c++) {
                    if (al[r2 * n + c] != al[r * n + c]) {
                        break rows;
                    }
                }
                r2++;
            }
            double ya = Y + (n == 3 ? CUT3[r] : r * 32.0 / n), yb = Y + (n == 3 ? CUT3[r2] : r2 * 32.0 / n);
            for (int c = 0; c < n; ) {
                int c2 = c + 1, v = al[r * n + c];
                while (c2 < n && al[r * n + c2] == v) {
                    c2++;
                }
                if (v > 0) {
                    f.at(X + (n == 3 ? CUT3[c] : c * 32.0 / n), ya, X + (n == 3 ? CUT3[c2] : c2 * 32.0 / n), yb, v);
                }
                c = c2;
            }
            r = r2;
        }
    }

    private static final Color[] BLACKA = new Color[256];

    private static Color blackA(int al) {
        Color c = BLACKA[al];
        if (c == null) {
            c = new Color(0, 0, 0, al);
            BLACKA[al] = c;
        }
        return c;
    }

    /** hard-edged darkness over everything the player cannot see: black, half dark, or the steps of a spreading change */
    private void areaMask(Graphics2D g2) {
        int x0 = (int) Math.floor(camX / 32), y0 = (int) Math.floor(camY / 32);
        int x1 = (int) Math.floor((camX + vw / k) / 32), y1 = (int) Math.floor((camY + vh / k) / 32);
        darkRuns(x0, y0, x1, y1, (ax, ay, bx, by, al) -> {
            int X = sx(ax), Y = sy(ay);
            g2.setColor(al >= 255 ? Color.BLACK : blackA(al));
            g2.fillRect(X, Y, sx(bx) - X, sy(by) - Y);
        });
    }

    private BufferedImage doorIm;
    private final List<double[]> doorRects = new ArrayList<>();

    /**
     * A door belongs to both of its sides. Wherever the block mask has covered part of one (a raised door block over the
     * unseen corridor behind it, the head of a level 5 statue against the black wall, a block standing over a dimmed room),
     * the door is drawn again on top, as bright as its better lit side, so it always shows whole and nothing else does.
     */
    private void doorsOver(Graphics2D g2, double time, double px, double py, double fullR) {
        Sight S = sight;
        for (Gates.Gate gt : gates.list) {
            double[] bb = gates.bounds(gt);
            if (bb[2] < camX || bb[3] < camY || bb[0] > camX + vw / k || bb[1] > camY + vh / k) {
                continue;
            }
            // how dark the door itself is: its better lit side, at the middle of the doorway
            int co = L.corrOf[L.idx(gt.x0, gt.y0)], area = gt.r.id;
            double mx = Sight.mid(gt.cx), my = Sight.mid(gt.cy);
            S.eval(area, mx, my);
            double D = S.eD, F = S.eF;
            if (co >= 0) {
                S.eval(S.NR + co, mx, my);
                if (S.eD < D || (S.eD == D && S.eF > F)) {
                    D = S.eD;
                    F = S.eF;
                    area = S.NR + co;
                }
            }
            if (D > .99) {
                continue;
            }
            int lim = (int) (D * 255 + .5) + 2;
            doorRects.clear();
            darkRuns((int) Math.floor(bb[0] / 32), (int) Math.floor(bb[1] / 32), (int) Math.floor(bb[2] / 32), (int) Math.floor(bb[3] / 32), (ax, ay, bx, by, al) -> {
                if (al > lim) {
                    doorRects.add(new double[]{ax, ay, bx, by});
                }
            });
            if (doorRects.isEmpty()) {
                continue;
            }
            int X0 = Math.max(0, sx(bb[0])), Y0 = Math.max(0, sy(bb[1])), X1 = Math.min(vw, sx(bb[2]) + 1), Y1 = Math.min(vh, sy(bb[3]) + 1);
            int iw = X1 - X0, ih = Y1 - Y0;
            if (iw <= 0 || ih <= 0) {
                continue;
            }
            if (doorIm == null || doorIm.getWidth() < iw || doorIm.getHeight() < ih) {
                doorIm = new BufferedImage(Math.max(iw, doorIm == null ? 0 : doorIm.getWidth()), Math.max(ih, doorIm == null ? 0 : doorIm.getHeight()), BufferedImage.TYPE_INT_ARGB);
            }
            Graphics2D q = doorIm.createGraphics();
            q.setComposite(AlphaComposite.Clear);
            q.fillRect(0, 0, iw, ih);
            q.setComposite(AlphaComposite.SrcOver);
            q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            java.awt.geom.Path2D.Float clip = new java.awt.geom.Path2D.Float();
            for (double[] r : doorRects) {
                int rx = sx(r[0]) - X0, ry = sy(r[1]) - Y0;
                clip.append(new java.awt.Rectangle(rx, ry, sx(r[2]) - X0 - rx, sy(r[3]) - Y0 - ry), false);
            }
            q.clipRect(0, 0, iw, ih);
            q.clip(clip);
            q.translate(-X0, -Y0);
            Graphics2D was = g;
            boolean wasFree = free;
            g = q;
            free = false;
            if (Gates.side(gt)) {
                gates.drawGateS(this, gt, time);
            } else {
                gates.drawGateF(this, gt, time, px, py);
            }
            bA(1);
            g = was;
            free = wasFree;
            // the same darkness the rest of the door has: its side's own light, and half dark if that side is only dimmed
            double dk = 1 - (1 - D) * (1 - F * lightAt(area, gt.cx, gt.cy, px, py, fullR));
            if (dk > .01) {
                q.setTransform(new java.awt.geom.AffineTransform());
                q.setClip(0, 0, iw, ih);
                q.setComposite(AlphaComposite.SrcAtop.derive((float) Math.min(1, dk)));
                q.setColor(col(SHADE[L.li]));
                q.fillRect(0, 0, iw, ih);
            }
            q.dispose();
            g2.drawImage(doorIm, X0, Y0, X1, Y1, 0, 0, iw, ih, null);
        }
    }

    /**
     * Put the dark layer on screen, smoothly scaled up. A graphics card does the scaling for free; without one (drawing
     * into a BufferedImage) the layer is scaled here with a fast 4x bilinear pass and drawn unscaled, which is much cheaper.
     */
    private void blit(Graphics2D g2, int w, int h, int sc) {
        boolean gpu;
        try {
            gpu = g2.getDeviceConfiguration().getImageCapabilities().isAccelerated();
        } catch (RuntimeException e) {
            gpu = false;
        }
        if (gpu || sc != 4) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.drawImage(dark, 0, 0, w * sc, h * sc, null);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            return;
        }
        int W = w * 4, H = h * 4;
        if (full == null || full.getWidth() != W || full.getHeight() != H) {
            full = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
            hrow = new int[h * W];
        }
        int[] src = ((java.awt.image.DataBufferInt) dark.getRaster().getDataBuffer()).getData();
        int[] dst = ((java.awt.image.DataBufferInt) full.getRaster().getDataBuffer()).getData();
        Upscale.x4(src, w, h, hrow, dst);
        g2.drawImage(full, 0, 0, null);
    }

    private double ks;
    private Graphics2D hd;
    private static BufferedImage HOLE;
    private static final Map<Integer, BufferedImage> GLOWS = new HashMap<>();

    /** Pre-drawn soft light (same gradient as the web: 1 → .6 at 55% → 0). Cutting it out of the dark layer is cheap. */
    private static BufferedImage holeImg() {
        if (HOLE == null) {
            HOLE = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB);
            Graphics2D q = HOLE.createGraphics();
            q.setPaint(new RadialGradientPaint(48f, 48f, 48f, new float[]{0f, .55f, 1f},
                    new Color[]{new Color(0, 0, 0, 255), new Color(0, 0, 0, 153), new Color(0, 0, 0, 0)}));
            q.fillRect(0, 0, 96, 96);
            q.dispose();
        }
        return HOLE;
    }

    private static BufferedImage glowImg(int rgb) {
        int c = rgb & 0xFFFFFF;
        BufferedImage im = GLOWS.get(c);
        if (im == null) {
            im = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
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

    /**
     * Zoom factor for minimap content: 1.0 = fit whole map, >1 = zoom in centred on player.
     * x3.5 zoom creates an optimal balance between tactical radar and room visibility.
     */
    private static final double MINIMAP_ZOOM = 3.5;

    void minimap(Graphics2D g2, int x, int y, int w, int h, double px, double py,
                 java.util.List<double[]> monsterPositions) {
        minimap(g2, x, y, w, h, px, py, monsterPositions, null, MINIMAP_ZOOM);
    }

    void minimap(Graphics2D g2, int x, int y, int w, int h, double px, double py,
                 java.util.List<double[]> monsterPositions, double zoom) {
        minimap(g2, x, y, w, h, px, py, monsterPositions, null, zoom);
    }

    void minimap(Graphics2D g2, int x, int y, int w, int h, double px, double py,
                 java.util.List<double[]> monsterPositions, java.util.List<double[]> poiPositions, double zoom) {
        // --- background ---
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRect(x, y, w, h);

        // --- clip drawing to the minimap rectangle so zoomed content never bleeds out ---
        java.awt.Shape oldClip = g2.getClip();
        g2.clipRect(x, y, w, h);

        // base scale to fit the whole map, then multiply by zoom factor
        double baseS = Math.min(w / (double) L.W, h / (double) L.H);
        double s = baseS * zoom;

        // player position in tile units (px is in map units where 32 units = 1 tile)
        double ptx = px / 32.0;
        double pty = py / 32.0;

        // origin: center whole map when zoom <= 1.05, center on player when zoomed in
        int ox, oy;
        if (zoom <= 1.05) {
            ox = x + (int) Math.round((w - L.W * s) / 2.0);
            oy = y + (int) Math.round((h - L.H * s) / 2.0);
        } else {
            ox = x + w / 2 - (int) Math.round(ptx * s);
            oy = y + h / 2 - (int) Math.round(pty * s);
        }

        // --- rooms ---
        for (Room r : L.rooms) {
            if (!r.known && !r.seen && !gm.noFog) continue;
            Color c = "boss".equals(r.type) ? new Color(200, 60, 50)
                    : "lobby".equals(r.type) ? new Color(120, 200, 140)
                    : "event".equals(r.type) ? new Color(255, 215, 0)
                    : "shop".equals(r.type) ? new Color(55, 205, 225)
                    : r.isCleared() ? new Color(110, 110, 130) : new Color(170, 170, 190);
            g2.setColor(r.seen || gm.noFog ? c : c.darker().darker());
            int rx = ox + (int) Math.round(r.x0 * s);
            int ry = oy + (int) Math.round(r.y0 * s);
            int rw = Math.max(2, (int) Math.round(r.w * s));
            int rh = Math.max(2, (int) Math.round(r.h * s));
            g2.fillRect(rx, ry, rw, rh);

            // Subtle room outline
            g2.setColor(new Color(40, 45, 55, 180));
            g2.drawRect(rx, ry, rw, rh);
        }

        // Room text labels when in whole map overview mode
        if (zoom <= 1.05) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
            for (Room r : L.rooms) {
                if (!r.seen && !gm.noFog) continue;
                int rx = ox + (int) Math.round(r.x0 * s);
                int ry = oy + (int) Math.round(r.y0 * s);
                int rw = Math.max(2, (int) Math.round(r.w * s));
                int rh = Math.max(2, (int) Math.round(r.h * s));
                if ("boss".equals(r.type)) {
                    g2.setColor(Color.WHITE);
                    int tw = g2.getFontMetrics().stringWidth("BOSS");
                    if (rw >= tw + 4) {
                        g2.drawString("BOSS", rx + (rw - tw) / 2, ry + rh / 2 + 4);
                    }
                } else if ("lobby".equals(r.type)) {
                    g2.setColor(Color.BLACK);
                    int tw = g2.getFontMetrics().stringWidth("SẢNH");
                    if (rw >= tw + 4) {
                        g2.drawString("SẢNH", rx + (rw - tw) / 2, ry + rh / 2 + 4);
                    }
                } else if ("event".equals(r.type)) {
                    g2.setColor(Color.BLACK);
                    int tw = g2.getFontMetrics().stringWidth("EVENT");
                    if (rw >= tw + 4) {
                        g2.drawString("EVENT", rx + (rw - tw) / 2, ry + rh / 2 + 4);
                    }
                } else if ("shop".equals(r.type)) {
                    g2.setColor(Color.BLACK);
                    int tw = g2.getFontMetrics().stringWidth("SHOP");
                    if (rw >= tw + 4) {
                        g2.drawString("SHOP", rx + (rw - tw) / 2, ry + rh / 2 + 4);
                    }
                }
            }
        }

        // --- corridors: draw each tile for crisp turns and paths ---
        g2.setColor(new Color(90, 90, 105));
        int tilePx = Math.max(2, (int) Math.ceil(s));
        for (Level.Corridor c : L.corridors) {
            if (!c.seen && !L.rooms.get(c.a).seen && !L.rooms.get(c.b).seen && !gm.noFog) continue;
            for (int[] t : c.tiles) {
                g2.fillRect(ox + (int) Math.round(t[0] * s), oy + (int) Math.round(t[1] * s), tilePx, tilePx);
            }
        }

        // --- monster dots (accurate world->tile coordinate conversion) ---
        if (monsterPositions != null) {
            int mapTileSize = gm.getTileSize();
            for (double[] mp : monsterPositions) {
                double mx = mp[0], my = mp[1];
                boolean isBoss = mp.length > 2 && mp[2] > 0.5;

                // Convert world pixels to tile coordinates
                double mtx = mx / (double) mapTileSize;
                double mty = my / (double) mapTileSize;

                // Check visibility
                boolean visible = gm.noFog;
                if (!visible) {
                    int tx = (int) Math.floor(mtx);
                    int ty = (int) Math.floor(mty);
                    if (tx >= 0 && ty >= 0 && tx < L.W && ty < L.H) {
                        int o = L.owner[L.idx(tx, ty)];
                        if (o >= 0 && o < L.rooms.size()) {
                            visible = L.rooms.get(o).seen;
                        } else if (o == Level.CORRIDOR) {
                            int cIdx = L.corrOf[L.idx(tx, ty)];
                            if (cIdx >= 0 && cIdx < L.corridors.size()) {
                                visible = L.corridors.get(cIdx).seen;
                            }
                        }
                    }
                    if (!visible && Math.hypot(mtx - ptx, mty - pty) <= 15) {
                        visible = true;
                    }
                }

                if (visible) {
                    int dotX = ox + (int) Math.round(mtx * s);
                    int dotY = oy + (int) Math.round(mty * s);

                    if (isBoss) {
                        // Boss monster: gold border + crimson center
                        g2.setColor(new Color(255, 215, 0, 220));
                        g2.fillOval(dotX - 6, dotY - 6, 12, 12);
                        g2.setColor(new Color(220, 20, 60));
                        g2.fillOval(dotX - 4, dotY - 4, 8, 8);
                        g2.setColor(new Color(255, 240, 160));
                        g2.fillOval(dotX - 2, dotY - 2, 4, 4);
                    } else {
                        // Normal monster: dark red outline + bright red core
                        g2.setColor(new Color(140, 0, 0, 220));
                        g2.fillOval(dotX - 4, dotY - 4, 8, 8);
                        g2.setColor(new Color(255, 45, 45));
                        g2.fillOval(dotX - 3, dotY - 3, 6, 6);
                        g2.setColor(new Color(255, 200, 200));
                        g2.fillOval(dotX - 1, dotY - 1, 2, 2);
                    }
                }
            }
        }

        // --- POI markers (chests: gold diamond, shrines: cyan diamond) ---
        if (poiPositions != null && !poiPositions.isEmpty()) {
            double mapTileSize = gm.getTileSize();
            for (double[] poi : poiPositions) {
                if (poi == null || poi.length < 3) continue;
                double tx = poi[0] / mapTileSize;
                double ty = poi[1] / mapTileSize;
                double type = poi[2];

                boolean visible = gm.noFog;
                if (!visible) {
                    int itx = (int) Math.floor(tx);
                    int ity = (int) Math.floor(ty);
                    if (itx >= 0 && ity >= 0 && itx < L.W && ity < L.H) {
                        int o = L.owner[L.idx(itx, ity)];
                        if (o >= 0 && o < L.rooms.size()) {
                            visible = L.rooms.get(o).seen || L.rooms.get(o).known;
                        }
                    }
                }
                if (visible) {
                    int dotX = ox + (int) Math.round(tx * s);
                    int dotY = oy + (int) Math.round(ty * s);
                    if (type == 1.0) {
                        // Chest: Biểu tượng rương báu pixel 16-bit (vàng viền đen)
                        g2.setColor(new Color(20, 15, 5));
                        g2.fillRect(dotX - 3, dotY - 3, 7, 6);
                        g2.setColor(new Color(255, 215, 0));
                        g2.fillRect(dotX - 2, dotY - 2, 5, 4);
                        g2.setColor(new Color(110, 60, 10));
                        g2.fillRect(dotX, dotY - 1, 1, 2);
                    } else if (type == 2.0) {
                        // Shrine/Fountain: Biểu tượng sao chữ thập pixel 16-bit ngọc bích
                        g2.setColor(new Color(10, 25, 25));
                        g2.fillRect(dotX - 1, dotY - 4, 3, 9);
                        g2.fillRect(dotX - 4, dotY - 1, 9, 3);
                        g2.setColor(new Color(60, 240, 210));
                        g2.fillRect(dotX, dotY - 3, 1, 7);
                        g2.fillRect(dotX - 3, dotY, 7, 1);
                        g2.setColor(Color.WHITE);
                        g2.fillRect(dotX, dotY, 1, 1);
                    }
                }
            }
        }

        // --- player dot (high contrast) ---
        int cx = ox + (int) Math.round(ptx * s);
        int cy = oy + (int) Math.round(pty * s);
        g2.setColor(new Color(0, 0, 0, 220));
        g2.fillOval(cx - 5, cy - 5, 10, 10);
        g2.setColor(Color.WHITE);
        g2.fillOval(cx - 4, cy - 4, 8, 8);
        g2.setColor(new Color(60, 210, 255));
        g2.fillOval(cx - 2, cy - 2, 4, 4);

        // --- restore clip ---
        g2.setClip(oldClip);

        // --- subtle minimap border ---
        g2.setColor(new Color(255, 255, 255, 60));
        g2.drawRect(x, y, w - 1, h - 1);
    }
}
