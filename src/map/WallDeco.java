package map;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/**
 * Things hung on the walls, all pixel art painted here in code:
 * corridor banners, arrow slits and portholes, the banner in the middle of each room's top wall,
 * and the themed wall trophies of every room (portraits, cages, tapestries, maps, shelves, lava spouts...).
 * A bullet that hits a trophy makes it swing; after 3 hits it hangs crooked.
 */
final class WallDeco {
    private static final int T = 32;

    /** one corridor wall piece: "ban", "slit", "port" or "banC" (room banner) at map point (x, y) */
    static final class WD {
        final String k;
        final double x, y;
        BufferedImage em; // cached emblem of a room banner
        int ax, ay;
        WD(String k, double x, double y) { this.k = k; this.x = x; this.y = y; }
    }

    static final class Trophy {
        final String k;
        final int tx, ty;
        double x, y, sw, tilt;
        int hp = 3;
        Trophy(String k, int tx, int ty, double x, double y) { this.k = k; this.tx = tx; this.ty = ty; this.x = x; this.y = y; }
    }

    private final Level L;
    private final int li;
    final List<WD> wdeco = new ArrayList<>();
    final List<Trophy> trophies = new ArrayList<>();
    private final Map<String, BufferedImage> cache = new HashMap<>();
    private final Random rnd = new Random();
    private final int banR, csBan;

    // themed groups per level (each group sits on one stretch of wall, items two tiles apart)
    private static final String[][][] VIG = {
        {{"portrait", "portraitB"}, {"forks"}, {"cage", "cage"}, {"portraitB", "chain"}, {"portrait", "forks"}, {"chain", "cage"}},
        {{"tapestry", "vineW"}, {"deer", "deer"}, {"armorW", "armorW"}, {"rootW"}, {"tapestryB", "vineW"}, {"deer", "rootW"}},
        {{"porthole", "starfish"}, {"smap", "smap2"}, {"trident", "barn"}, {"anchorW", "chain"}, {"porthole", "barn", "porthole"}},
        {{"pshelf", "pshelf"}, {"runes", "mirror", "runes"}, {"staffs"}, {"nicheS", "nicheC"}, {"mirror", "runes"}, {"recipe", "nicheS"}},
        {{"hammers", "hammers"}, {"demon", "demon"}, {"swords"}, {"chain", "chain"}, {"forge"}, {"lavafall", "chain"}, {"lcfall", "rvein"}, {"rvein", "lcfall"}, {"rvein"}}};
    private static final Map<String, Integer> VDY = new HashMap<>();
    static {
        Object[] v = {"cage", 14, "lavafall", 16, "lcfall", 16, "rvein", 6, "chain", 12, "starfish", 6, "rune", 4, "barn", 8, "smap2", 6, "nicheS", 4, "nicheC", 4, "anchorW", 6, "runes", 2};
        for (int i = 0; i < v.length; i += 2) VDY.put((String) v[i], (Integer) v[i + 1]);
    }
    private static final String[][] TRO_W = {{"#6a4424", "#4a2e16", "#8a5a30"}, {"#5a4a2a", "#3e3218", "#7a6a3a"}, {"#7a6a54", "#54483a", "#9a8a70"}, {"#4e3450", "#341f36", "#6e4c70"}, {"#3e2a24", "#261814", "#5a3e32"}};
    private static final Set<String> NEAR_PROPS = new HashSet<>(Arrays.asList("statue", "armor", "shelf", "mermaid", "treasure", "fireplace"));

    WallDeco(Level L) {
        this.L = L;
        li = L.li;
        banR = Util.mix(Util.c("#3a1418"), L.th.light, .3);
        csBan = Util.mix(Util.c("#2a1a1a"), L.th.light, .5);
        Set<Integer> used = placeTrophies();
        for (int y = 1; y < L.H - 1; y++) {
            for (int x = 1; x < L.W - 1; x++) {
                int k = L.idx(x, y);
                if (L.tiles[k] != Level.WALL || L.owner[k] == Level.INNER) continue;
                if (used.contains(k) || !faceW(x, y) || L.tset.contains(k) || L.bset.contains(k) || L.bset.contains(k - 1) || L.bset.contains(k + 1)
                        || L.tileAt(x - 1, y) != Level.WALL || L.tileAt(x + 1, y) != Level.WALL) continue;
                int kb = k + L.W;
                if (L.doorOf[kb] >= 0 || L.doorOf[kb - 1] >= 0 || L.doorOf[kb + 1] >= 0) continue;
                long m = Util.hash(x, y) % 17;
                if (L.cwall[k] != 0 && li != 1 && li != 3 && li != 4) { // levels 2, 4 and 5 dress their corridor walls themselves (CorrDeco)
                    if (m == 0) wdeco.add(new WD("ban", x * T, y * T));
                    else if (m == 8) wdeco.add(new WD(li == 2 ? "port" : "slit", x * T, y * T));
                }
            }
        }
        for (double[] b : L.banners) wdeco.add(new WD("banC", b[0], b[1]));
    }

    private boolean isOp(int x, int y) {
        int t = L.tileAt(x, y);
        return t == Level.FLOOR || t == Level.PIT;
    }

    private boolean faceW(int x, int y) {
        return L.tileAt(x, y) == Level.WALL && L.owner[L.idx(x, y)] != Level.INNER && isOp(x, y + 1);
    }

    // ------------------------------------------------------------ placement (web placeTrophies)

    private Trophy add(Set<Integer> used, String k, int tx, int ty) {
        Trophy o = new Trophy(k, tx, ty, tx * T + 16, ty * T + VDY.getOrDefault(k, 0));
        trophies.add(o);
        used.add(L.idx(tx, ty));
        if (k.equals("lavafall") || k.equals("forge") || k.equals("lcfall")) L.lights.add(new Level.Light(tx * T + 16, ty * T + 40, Util.c("#ff6a20"), 90, "glow", 0));
        if (k.equals("rvein")) L.lights.add(new Level.Light(tx * T + 16, ty * T + 26, Util.c("#ff3050"), 64, "glow", 0));
        return o;
    }

    private Set<Integer> placeTrophies() {
        Set<Integer> used = new HashSet<>();
        for (Room r : L.rooms) {
            Clusters.R R = Clusters.mkRng(Clusters.H2(r.id * 131 + li * 7, r.x0 * 31 + r.y0));
            List<int[]> c = new ArrayList<>();
            int xl = 1000000000, xr = -1, ry = -1;
            for (int y = Math.max(2, r.y0 - 3); y <= r.y0 + r.h; y++) {
                for (int x = Math.max(2, r.x0); x < Math.min(L.W - 2, r.x0 + r.w); x++) {
                    int k = L.idx(x, y);
                    if (!faceW(x, y) || L.cwall[k] != 0 || L.owner[k + L.W] != r.id || isOp(x, y - 1)) continue;
                    if (y == r.y0 - 1) { xl = Math.min(xl, x); xr = Math.max(xr, x); ry = y; }
                    boolean ok = true;
                    for (int d = -1; d <= 1 && ok; d++) {
                        int q = k + d;
                        if (!faceW(x + d, y) || (d == 0 && L.tset.contains(q)) || L.bset.contains(q) || L.doorOf[q + L.W] >= 0) ok = false;
                    }
                    if (ok && (L.doorOf[k + L.W - 2] >= 0 || L.doorOf[k + L.W + 2] >= 0)) ok = false;
                    if (ok) {
                        for (Prop p : L.props) {
                            if (NEAR_PROPS.contains(p.kind) && Math.abs(p.x - (x * T + 16)) < T * 1.3 && p.y > y * T && p.y < (y + 2) * T + 8) { ok = false; break; }
                        }
                    }
                    if (ok) c.add(new int[]{x, y});
                }
            }
            // cobwebs in both top corners on the creepy levels
            if ((li == 0 || li == 3) && ry >= 0) {
                for (int s = 0; s < 2; s++) {
                    boolean left = s == 0;
                    int tx = left ? xl : xr, k = L.idx(tx, ry);
                    if (L.tset.contains(k) || used.contains(k)) continue;
                    Trophy o = add(used, left ? "webL" : "webR", tx, ry);
                    o.y = ry * T + 2;
                    o.x = left ? tx * T + 18 : (tx + 1) * T - 18;
                }
            }
            // as many pieces as fit two tiles apart (up to a cap), then themed groups are dealt out left to right
            int want;
            switch (r.type) {
                case "small": want = 4; break;
                case "medium": want = 5; break;
                case "large": want = 6; break;
                case "boss": want = 8; break;
                case "lobby": want = 4; break;
                case "secret": want = 2; break;
                default: want = 3;
            }
            String[][] vg = VIG[li].clone();
            for (int i = vg.length - 1; i > 0; i--) { int j = (int) Math.floor(R.n() * (i + 1)); String[] t = vg[i]; vg[i] = vg[j]; vg[j] = t; }
            for (int i = c.size() - 1; i > 0; i--) { int j = (int) Math.floor(R.n() * (i + 1)); int[] t = c.get(i); c.set(i, c.get(j)); c.set(j, t); }
            List<int[]> pick = new ArrayList<>();
            for (int[] q0 : c) {
                if (pick.size() >= want) break;
                boolean bad = false;
                for (int[] q : pick) if (q[1] == q0[1] && Math.abs(q[0] - q0[0]) < 2) { bad = true; break; }
                if (!bad) for (Trophy o : trophies) if (o.ty == q0[1] && Math.abs(o.tx - q0[0]) < 2 && !o.k.equals("webL") && !o.k.equals("webR")) { bad = true; break; }
                if (!bad) pick.add(q0);
            }
            pick.sort((a, b) -> a[1] != b[1] ? a[1] - b[1] : a[0] - b[0]);
            List<String> seq = new ArrayList<>();
            for (String[] gr : vg) seq.addAll(Arrays.asList(gr));
            for (int i = 0; i < pick.size(); i++) add(used, seq.get(i % seq.size()), pick.get(i)[0], pick.get(i)[1]);
        }
        return used;
    }

    // ------------------------------------------------------------ hits and swing

    void update(double dt) {
        for (Trophy t : trophies) if (t.sw > 0) t.sw = Math.max(0, t.sw - dt);
    }

    private double rr(double a, double b) { return a + rnd.nextDouble() * (b - a); }

    /** A bullet hit the wall at map point (bx, by): returns the trophy it hit (it swings), or null. */
    Trophy hit(double bx, double by) {
        for (Trophy t : trophies) {
            double hw = (spr(t.k).getWidth() - 2) * 2 / 2.0 + 3;
            if (Math.abs(bx - t.x) > hw || by < t.y - 44 || by > t.y + T + 8) continue;
            t.sw = .7;
            t.hp--;
            if (t.hp <= 0 && t.tilt == 0) t.tilt = (rnd.nextDouble() < .5 ? -1 : 1) * rr(.14, .24);
            return t;
        }
        return null;
    }

    String[] hitCols(Trophy t) {
        return t.k.equals("paint") ? new String[]{"#c9a55a", "#8a6a30"} : new String[]{TRO_W[li][0], "#e8dec4"};
    }

    // ------------------------------------------------------------ drawing

    void draw(MapRenderer M, GameMap gm, double time) {
        for (WD w : wdeco) {
            if (!M.inViewW(w.x, w.y, 40) || !M.tileVisible((int) (w.x / T), (int) (w.y / T) + 1)) continue;
            if (w.k.equals("banC")) drawBannerPx(M, w, banR, Util.a(L.th.light, .85));
            else drawWDeco(M, w, time);
        }
        for (Trophy t : trophies) {
            if (!M.inViewW(t.x, t.y, 70) || !M.tileVisible(t.tx, t.ty + 1)) continue;
            drawTrophy(M, gm, t, time);
        }
    }

    private static Color cc(int argb) { return new Color(argb, true); }

    private void emblem(Cv c, double x, double y) {
        c.save();
        c.translate(x, y);
        c.fillStyle("#ecdcae");
        c.strokeStyle("#ecdcae");
        c.lineWidth = 1.3;
        if (li == 0) {
            c.beginPath(); c.ellipse(0, 0, 1.8, 2.2, 0, 0, 7); c.fill();
            c.beginPath(); c.moveTo(-1, -.5); c.lineTo(-6, -3); c.lineTo(-5, 0); c.lineTo(-6.5, 2); c.lineTo(-1, 1.5); c.closePath();
            c.moveTo(1, -.5); c.lineTo(6, -3); c.lineTo(5, 0); c.lineTo(6.5, 2); c.lineTo(1, 1.5); c.closePath(); c.fill();
        } else if (li == 1) {
            c.beginPath(); c.ellipse(0, 0, 3, 5.5, .5, 0, 7); c.fill();
            c.strokeStyle("rgba(0,0,0,.4)"); c.beginPath(); c.moveTo(-2, 4); c.lineTo(2, -4); c.stroke();
        } else if (li == 2) {
            c.beginPath(); c.arc(0, -1, 3.2, 0, 7); c.fill(); c.fillRect(-1.8, 1.5, 3.6, 2);
            c.beginPath(); c.moveTo(-5, 3); c.lineTo(5, 7); c.moveTo(5, 3); c.lineTo(-5, 7); c.stroke();
            c.fillStyle("#222"); c.fillRect(-2, -1.6, 1.4, 1.4); c.fillRect(.6, -1.6, 1.4, 1.4);
        } else if (li == 3) {
            c.beginPath(); c.arc(0, 2, 3.6, 0, 7); c.fill(); c.fillRect(-1.2, -5, 2.4, 4); c.fillRect(-2.2, -5.5, 4.4, 1.2);
        } else {
            c.beginPath(); c.moveTo(0, 4.5); c.bezierCurveTo(-7, -1, -3, -6, 0, -2.5); c.bezierCurveTo(3, -6, 7, -1, 0, 4.5); c.fill();
        }
        c.restore();
    }

    /** corridor banner, arrow slit, porthole (vector shapes painted at art resolution, like the web pixel buffer) */
    private void drawWDeco(MapRenderer M, WD w, double time) {
        double X = w.x, Y = w.y, fy = Y + T * .28;
        Cv c = M.lowBegin(X - 4, Y, 24, 26);
        switch (w.k) {
            case "ban": {
                double bx = X + 8, by = fy, bw = 16, bh = 26, sw = Math.sin(time * 1.3 + X * .1) * 1.2;
                int col = L.cwall[L.idx((int) (X / T), (int) (Y / T))] != 0 ? csBan : banR;
                c.fillStyle("#2a2420"); c.fillRect(bx - 3, by - 1, bw + 6, 2.5);
                c.fillStyle("#b89a5a"); c.fillRect(bx - 4, by - 1.5, 2, 3.5); c.fillRect(bx + bw + 2, by - 1.5, 2, 3.5);
                c.fillStyle(cc(col));
                c.beginPath(); c.moveTo(bx, by + 1.5); c.lineTo(bx + bw, by + 1.5); c.lineTo(bx + bw + sw, by + bh); c.lineTo(bx + bw / 2 + sw, by + bh - 6); c.lineTo(bx + sw, by + bh); c.closePath(); c.fill();
                c.fillStyle(cc(Util.a(L.th.light, .75))); c.fillRect(bx + 1.5, by + 2, 1.4, bh - 7); c.fillRect(bx + bw - 2.9, by + 2, 1.4, bh - 7);
                emblem(c, bx + bw / 2 + sw * .5, by + 10);
                break;
            }
            case "slit":
                c.fillStyle("#08080c"); c.fillRect(X + 14, fy + 3, 4, T * .5); c.fillRect(X + 11, fy + 8, 10, 2.5);
                c.fillStyle("rgba(150,180,230,.28)"); c.fillRect(X + 15, fy + 4, 1.5, T * .45);
                break;
            case "port": {
                double cx = X + 16, cy = fy + 11;
                c.fillStyle("#7a6a44"); c.beginPath(); c.arc(cx, cy, 7.5, 0, 7); c.fill();
                c.fillStyle("#062038"); c.beginPath(); c.arc(cx, cy, 5.6, 0, 7); c.fill();
                c.save(); c.beginPath(); c.arc(cx, cy, 5.6, 0, 7); c.clip();
                c.fillStyle("#1d5a88");
                double wv = Math.sin(time * 1.6 + X) * 1.5;
                c.beginPath(); c.moveTo(cx - 6, cy + 1 + wv); c.quadraticCurveTo(cx, cy - 1 - wv, cx + 6, cy + 1 + wv); c.lineTo(cx + 6, cy + 6); c.lineTo(cx - 6, cy + 6); c.fill();
                double fx = cx - 8 + ((time * 6 + X) % 16);
                c.fillStyle("#f0c040"); c.beginPath(); c.ellipse(fx, cy - 1, 1.6, .8, 0, 0, 7); c.fill();
                c.fillStyle("rgba(230,240,255,.8)"); c.beginPath(); c.arc(cx - 2, cy - 2.5, 1.3, 0, 7); c.fill();
                c.restore();
                c.strokeStyle("#4a3e24"); c.lineWidth = 1; c.beginPath(); c.arc(cx, cy, 7.5, 0, 7); c.stroke();
                c.fillStyle("#c9a55a");
                for (int i = 0; i < 4; i++) { double a = i * Math.PI / 2 + .78; c.beginPath(); c.arc(cx + Math.cos(a) * 6.6, cy + Math.sin(a) * 6.6, .9, 0, 7); c.fill(); }
                break;
            }
            default:
                break;
        }
        M.lowEnd(c);
    }

    /** the banner in the middle of a room's top wall */
    private void drawBannerPx(MapRenderer M, WD wd, int col, int tr) {
        double cx = wd.x, Y = wd.y;
        double top = Y - 12, x0 = cx - 14;
        int w = 14, hh = 22;
        M.bR(x0 - 4, top - 4, w + 4, 2, "#2a2420");
        M.bR(x0 - 6, top - 6, 2, 3, "#b89a5a");
        M.bR(x0 + w * 2 + 2, top - 6, 2, 3, "#b89a5a");
        for (int r = 0; r < hh; r++) {
            int cut = r > hh - 5 ? r - (hh - 5) : 0;
            M.bR(x0, top + r * 2, w / 2 - cut, 1, col);
            M.bR(x0 + (w / 2 + cut) * 2, top + r * 2, w / 2 - cut, 1, col);
            M.bR(x0 + 2, top + r * 2, 1, 1, tr);
            M.bR(x0 + (w - 2) * 2, top + r * 2, 1, 1, tr);
        }
        M.bR(x0, top, w, 1, Util.mix(col, Util.c("#ffffff"), .15));
        for (int r = 0; r < hh + 6; r += 2) {
            M.bR(x0 - 6, top + r * 2, 1, 1, "#6a6250");
            M.bR(x0 + (w + 2) * 2, top + r * 2, 1, 1, "#6a6250");
        }
        if (wd.em == null) {
            wd.ax = (int) Math.floor((cx - 16) / 2);
            wd.ay = (int) Math.floor((top + 6) / 2);
            BufferedImage im = new BufferedImage(18, 14, BufferedImage.TYPE_INT_ARGB);
            Cv c = new Cv(im);
            c.translate(-wd.ax, -wd.ay);
            c.scale(.5, .5);
            c.smoothing(true);
            emblem(c, cx, top + 18);
            c.dispose();
            wd.em = Pix.managed(im);
        }
        M.lowBlit(wd.em, wd.ax, wd.ay, 1);
    }

    private void drawTrophy(MapRenderer M, GameMap gm, Trophy t, double time) {
        BufferedImage s = spr(t.k);
        double cy = t.y + (t.k.equals("fish") ? 2 : t.k.equals("paint") ? 0 : -2);
        double rot = t.tilt + (t.sw > 0 ? Math.sin(t.sw * 30) * t.sw * .35 : 0)
                + ((t.k.equals("cage") || t.k.equals("chain")) ? Math.sin(time * 1.3 + t.x * .01) * .05 : 0);
        boolean flat = Math.abs(rot) < .005;
        if (flat) M.dSn(s, t.x, cy + s.getHeight());
        else {
            int rad = (int) Math.ceil(Math.hypot(s.getWidth(), s.getHeight()) / 2) + 2;
            Cv c = M.lowBegin(t.x - rad * 2, cy - rad * 2, rad * 2 + 2, rad * 2 + 2);
            c.translate(t.x, cy);
            c.rotate(rot);
            c.drawImage(s, -s.getWidth(), -s.getHeight(), s.getWidth() * 2, s.getHeight() * 2);
            M.lowEnd(c);
        }
        if ((t.k.equals("lavafall") || t.k.equals("lcfall")) && flat) drawLavaSpout(M, gm, t, cy - s.getHeight() + 2, time);
        if (t.k.equals("forge")) {
            double top = cy - s.getHeight();
            for (int i = 0; i < 5; i++) {
                double fx = t.x - 10 + i * 5;
                int h = (int) (Math.floor(time * 10 + i * 3) % 3);
                M.bR(Math.round(fx / 2) * 2, top + (16 - h) * 2, 1, 1 + h, i % 2 == 1 ? "#ffb040" : "#ff6a20");
            }
            if (rnd.nextDouble() < .03) gm.burst(t.x + rr(-6, 6), top + 24, new String[]{"#ff8a20", "#ffd060"}, 1, 40, .4);
        }
    }

    private void drawLavaSpout(MapRenderer M, GameMap gm, Trophy t, double top, double time) {
        String[] LAVAF = Clusters.LAVAF;
        double x = t.x;
        int tm = (int) Math.floor(time * 12);
        for (int r = 15; r < 31; r++) {
            int ph = ((r - tm) % 8 + 8) % 8, wob = (r > 26 && ((r + tm) & 1) == 1) ? 1 : 0;
            double y = top + r * 2;
            M.bR(x - 4 - wob * 2, y, 1, 1, "#8a2410");
            M.bR(x - 2, y, 2, 1, LAVAF[ph]);
            M.bR(x + 2, y, 1, 1, LAVAF[(ph + 2) % 8]);
            if (r % 4 == (tm & 3)) M.bR(x, y, 1, 1, "#fff0a0");
        }
        // splash droplets and bubbles in the pool
        double s = (time * 3) % 1;
        double[][] dr = {{-5, 0}, {4, .35}, {-2, .7}};
        for (double[] d : dr) {
            double u = (s + d[1]) % 1, h = Math.sin(u * Math.PI) * 4;
            M.bR(x + (d[0] + d[0] * u * .6) * 2, top + (31 - h) * 2, 1, 1, u < .5 ? "#ffd060" : "#ff8a20");
        }
        int[] bx = {-6, 3, 6};
        for (int i = 0; i < 3; i++) {
            double u = (time * .9 + i * .33) % 1;
            if (u < .15) M.bR(x + bx[i] * 2, top + 64, 1, 1, "#fff0a0");
        }
        // heat smoke rising off the pool
        for (int i = 0; i < 3; i++) {
            double u = (time * .35 + i / 3.0) % 1;
            M.bA(.35 * (1 - u));
            M.xDisc(x + (i - 1) * 10 + Math.sin(time * 1.5 + i * 2) * 4, top + (30 - u * 26) * 2, (1.5 + u * 3) * 2, .8, Util.c(u < .4 ? "#5a4a48" : "#3a3234"), i * 31 + (int) Math.floor(time * 2));
        }
        M.bA(1);
        if (rnd.nextDouble() < .05) gm.burst(x + rr(-10, 10), top + 62, new String[]{"#ff8a20", "#ffd060", "#ff5a1a"}, 1, 70, .6);
    }

    // ------------------------------------------------------------ sprites

    /** sprPaint canvas: the same p / r / e / ln calls as the web version */
    static final class SP {
        final Spr s;
        final int w, h;
        SP(int w, int h) { s = new Spr(w, h); this.w = w; this.h = h; }
        void p(double x, double y, String c) { s.p(x, y, c == null ? 0 : Util.c(c)); }
        void r(double x, double y, int ww, int hh, String c) { for (int j = 0; j < hh; j++) for (int i = 0; i < ww; i++) p(x + i, y + j, c); }
        void e(double cx, double cy, double rx, double ry, String c) { s.e(cx, cy, rx, ry, Util.c(c)); }
        void ln(double x0, double y0, double x1, double y1, String c) {
            double n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
            if (n == 0) n = 1;
            for (int i = 0; i <= n; i++) p(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, c);
        }
        boolean g(int x, int y) { return s.g(x, y) != 0; }
        BufferedImage img(String outline) { return Pix.managed(s.img(outline)); }
    }

    /** mirror helper: runs f once as is and once flipped left/right */
    private static void m(int w, java.util.function.Consumer<IntUnaryOperator> f) { f.accept(x -> x); f.accept(x -> w - 1 - x); }

    BufferedImage spr(String k) {
        BufferedImage im = cache.get(k);
        if (im == null) {
            im = make(k);
            cache.put(k, im);
        }
        return im;
    }

    private void trPlaque(SP P, int cx, int top, int w, int h) {
        String b = TRO_W[li][0], d = TRO_W[li][1], hl = TRO_W[li][2];
        int x0 = (int) Math.round(cx - w / 2.0);
        for (int y = 0; y < h; y++) {
            double hw = y < h * .6 ? w / 2.0 : Math.max(1, w / 2.0 - (y - h * .6 + 1) * (w / 2.0) / (h * .42));
            int a = (int) Math.round(cx - hw), bb = (int) Math.round(cx + hw);
            for (int x = a; x < bb; x++) P.p(x, top + y, (x == a || x == bb - 1 || y == h - 1) ? d : y == 0 ? hl : ((x - x0) % 5 == 0 ? d : b));
        }
        P.p(x0 + 2, top + 2, "#c9a55a");
        P.p(x0 + w - 3, top + 2, "#c9a55a");
        if (li == 1) for (int[] q : new int[][]{{1, h - 5}, {2, h - 4}, {w - 3, 3}, {w - 2, 4}, {3, 1}}) P.p(x0 + q[0], top + q[1], (q[0] & 1) == 1 ? "#4a7a30" : "#6a9a3a");
        if (li == 4) for (int x = 1; x < w - 1; x += 3) P.p(x0 + x, top + h - Math.round(h * .4) + ((x * 7) % 3), "#c8401a");
    }

    private BufferedImage make(String k) {
        SP P;
        switch (k) {
            case "portrait": {
                P = new SP(18, 22);
                String F = "#8a6a30", D = "#5a4418", H = "#c9a55a";
                P.r(0, 0, 18, 22, F); P.r(0, 0, 18, 1, H); P.r(0, 21, 18, 1, D); P.r(0, 0, 1, 22, H); P.r(17, 0, 1, 22, D); P.r(2, 2, 14, 18, "#1a1420"); P.r(2, 13, 14, 7, "#241a1e");
                P.e(9, 7.5, 3.2, 3.2, "#d8d0b8"); P.p(8, 7, "#140a06"); P.p(10, 7, "#140a06"); P.p(9, 9, "#140a06"); P.r(8, 10, 3, 1, "#d8d0b8"); P.p(8, 10, "#140a06"); P.p(10, 10, "#140a06");
                P.r(5, 13, 8, 1, "#d8d0b8"); for (int y : new int[]{15, 17}) P.ln(6, y, 12, y, "#b8b098"); P.ln(9, 12, 9, 19, "#d8d0b8"); P.r(4, 13, 1, 6, "#b8b098"); P.r(13, 13, 1, 6, "#b8b098"); P.p(4, 4, "#3a2a3a"); P.p(14, 3, "#3a2a3a");
                return P.img("#0e0a08");
            }
            case "portraitB": {
                P = new SP(18, 22);
                String F = "#6a4a5a", D = "#3a2430", H = "#9a7a8a";
                P.r(0, 0, 18, 22, F); P.r(0, 0, 18, 1, H); P.r(0, 21, 18, 1, D); P.r(0, 0, 1, 22, H); P.r(17, 0, 1, 22, D); P.r(2, 2, 14, 18, "#141822");
                P.e(9, 8, 4, 5, "#1a1014"); P.e(9, 8.4, 2.8, 3.4, "#c8ccd8"); P.p(8, 8, "#3a0a10"); P.p(10, 8, "#3a0a10"); P.p(9, 10, "#8a2a3a"); P.r(5, 13, 8, 7, "#2a1a2a"); P.r(8, 13, 2, 3, "#c8ccd8"); P.p(9, 16, "#a02a3a"); P.ln(3, 14, 5, 20, "#1a1014"); P.ln(15, 14, 13, 20, "#1a1014");
                return P.img("#0e0a08");
            }
            case "cage": {
                P = new SP(14, 28);
                String I0 = "#3a3a42", I1 = "#6a6a72", B = "#d8d0b8";
                for (int y = 0; y < 7; y += 2) { P.p(7, y, I1); P.p(7, y + 1, I0); }
                P.e(7, 9, 5, 2.4, I0); P.ln(3, 8, 11, 8, I1); P.e(7, 15, 1.8, 1.8, B); P.p(6, 15, "#140a06"); P.p(8, 15, "#140a06"); P.r(6, 18, 3, 1, B); P.r(5, 19, 5, 1, "#b8b098"); P.r(6, 21, 3, 1, "#b8b098"); P.ln(7, 17, 7, 23, B); P.ln(5, 19, 4, 23, B);
                for (int x : new int[]{2, 5, 9, 12}) P.ln(x, 9, x, 24, x < 7 ? I1 : I0);
                P.r(1, 24, 12, 2, I0); P.r(1, 24, 12, 1, I1); P.ln(12, 20, 13, 26, B); P.p(13, 27, B);
                return P.img("#0a0808");
            }
            case "webL":
            case "webR": {
                P = new SP(18, 16);
                boolean R = k.equals("webR");
                String c = li == 3 ? "#c8a0ff" : "#a8a498", d = li == 3 ? "#8a5ac8" : "#7a7668";
                final SP Q = P;
                java.util.function.DoubleUnaryOperator f = x -> R ? 17 - x : x;
                for (int i = 0; i < 5; i++) { double a = i / 4.0 * Math.PI / 2; Q.ln(f.applyAsDouble(0), 0, f.applyAsDouble(Math.cos(a) * 17), Math.sin(a) * 15, i % 2 == 1 ? d : c); }
                for (int r : new int[]{5, 9, 13}) for (int i = 0; i <= 8; i++) { double a = i / 8.0 * Math.PI / 2; Q.p(f.applyAsDouble(Math.cos(a) * r * 1.1), Math.sin(a) * r * .92, c); }
                if (!R) { if (li == 3) { P.p(6, 4, "#ffffff"); P.p(10, 9, "#f0d0ff"); } else { P.p(8, 6, "#d8d4c8"); P.p(3, 9, "#d8d4c8"); } }
                else { if (li == 3) P.p(11, 4, "#ffffff"); else P.p(9, 6, "#d8d4c8"); }
                return P.img(null);
            }
            case "tapestry": {
                P = new SP(18, 28);
                String[] C = li == 1 ? new String[]{"#5a2420", "#3a1614", "#8a3a2a"} : new String[]{"#2a2a5a", "#1a1a3a", "#4a4a8a"};
                P.r(0, 0, 18, 2, "#6a4a2a"); P.p(0, 0, "#c9a55a"); P.p(17, 0, "#c9a55a");
                P.r(2, 2, 14, 20, C[0]); P.r(2, 2, 14, 1, C[2]); P.ln(2, 2, 2, 21, C[1]); P.ln(15, 2, 15, 21, C[1]);
                int[] dd = {3, 6, 4, 1, 5, 2, 6, 3, 0, 4, 2, 5, 1, 3};
                for (int x = 2; x < 16; x++) for (int y = 22; y < 22 + dd[x - 2]; y++) P.p(x, y, C[0]);
                P.r(4, 4, 10, 1, "#c9a55a"); P.e(9, 11, 3, 3.5, "#c9a55a"); P.p(8, 10, C[0]); P.p(10, 10, C[0]); P.ln(6, 7, 7, 9, "#c9a55a"); P.ln(12, 7, 11, 9, "#c9a55a"); P.p(7, 15, "#c9a55a"); P.p(11, 15, "#c9a55a"); P.ln(5, 18, 13, 18, "#a8853a");
                P.ln(6, 13, 9, 21, C[1]);
                if (li == 1) {
                    for (int y = 1; y < 26; y += 2) { int x = 1 + (int) Math.round(Math.sin(y * .7) * 1.2); P.p(x, y, "#3e7a34"); if (y % 4 == 1) P.p(x + 1, y, "#62a83e"); }
                    P.p(14, 3, "#3e7a34"); P.p(15, 4, "#62a83e"); P.p(16, 2, "#3e7a34");
                }
                return P.img("#0e0a08");
            }
            case "tapestryB": {
                P = new SP(18, 28);
                String[] C = {"#2a4a2a", "#1a2e1a", "#4a6a3a"};
                P.r(0, 0, 18, 2, "#6a4a2a"); P.p(0, 0, "#c9a55a"); P.p(17, 0, "#c9a55a"); P.r(2, 2, 14, 20, C[0]); P.r(2, 2, 14, 1, C[2]); P.ln(2, 2, 2, 21, C[1]); P.ln(15, 2, 15, 21, C[1]);
                int[] dd = {2, 5, 3, 6, 1, 4, 2, 5, 3, 0, 4, 1, 5, 2};
                for (int x = 2; x < 16; x++) for (int y = 22; y < 22 + dd[x - 2]; y++) P.p(x, y, C[0]);
                P.ln(9, 6, 9, 18, "#c9a55a"); P.ln(9, 9, 6, 6, "#c9a55a"); P.ln(9, 9, 12, 6, "#c9a55a"); P.ln(9, 13, 5, 10, "#c9a55a"); P.ln(9, 13, 13, 10, "#c9a55a"); P.ln(6, 18, 12, 18, "#a8853a"); P.e(9, 5, 2, 1.4, "#e8c870");
                for (int y = 1; y < 27; y += 2) { int x = 16 + (int) Math.round(Math.sin(y * .6) * 1.2); P.p(x, y, "#3e7a34"); if (y % 4 == 1) P.p(x - 1, y, "#62a83e"); }
                for (int y = 3; y < 14; y += 2) P.p(1 + Math.round(Math.sin(y) * .6), y, "#3e7a34");
                return P.img("#0e0a08");
            }
            case "vineW": {
                P = new SP(10, 22);
                for (int[] q : new int[][]{{2, 20}, {5, 14}, {8, 18}}) for (int y = 0; y < q[1]; y++) {
                    int x = q[0] + (int) Math.round(Math.sin(y * .6 + q[0]) * 1);
                    P.p(x, y, y % 3 != 0 ? "#2e6a24" : "#3a7a2a");
                    if (y % 4 == 2) P.p(x + 1, y, "#62a83e");
                }
                return P.img(null);
            }
            case "porthole": {
                P = new SP(18, 18);
                P.e(9, 9, 8.5, 8.5, "#7a3a1a"); P.e(9, 9, 7.6, 7.6, "#b86a3a"); P.e(8.4, 8.4, 7, 7, "#c87a4a"); P.e(9, 9, 5.6, 5.6, "#3a1a0a"); P.e(9, 9, 4.8, 4.8, "#0e3a5a"); P.e(9.5, 10.5, 3.5, 2.5, "#14507a");
                P.ln(6, 6, 8, 5, "#9ad0f0"); P.p(6, 7, "#9ad0f0"); P.r(9, 10, 3, 1, "#f0a040"); P.p(12, 10, "#f0a040"); P.p(8, 10, "#f0a040"); P.p(11, 7, "#c8e8ff");
                for (int[] q : new int[][]{{9, 1}, {16, 9}, {9, 16}, {1, 9}, {4, 4}, {14, 4}, {4, 14}, {14, 14}}) P.p(q[0], q[1], "#e09a6a");
                return P.img("#0a0604");
            }
            case "smap": {
                P = new SP(22, 16);
                String B = "#c8b48a", D = "#a8946a";
                for (int y = 1; y < 15; y++) for (int x = 1; x < 21; x++) {
                    if ((x == 1 || x == 20) && (y * 7 + x) % 5 == 0) continue;
                    if ((y == 1 || y == 14) && (x * 3) % 7 == 0) continue;
                    P.p(x, y, (x * 5 + y * 3) % 17 == 0 ? D : B);
                }
                P.ln(3, 4, 7, 6, "#6a5a3a"); P.ln(7, 6, 6, 10, "#6a5a3a"); P.ln(6, 10, 10, 12, "#6a5a3a"); P.ln(13, 3, 17, 4, "#6a5a3a"); P.ln(17, 4, 18, 8, "#6a5a3a"); P.ln(15, 9, 17, 11, "#6a5a3a");
                for (int x = 8; x < 16; x += 2) P.p(x, 8, "#8a2a2a");
                P.ln(15, 10, 17, 12, "#a02a2a"); P.ln(17, 10, 15, 12, "#a02a2a"); P.p(4, 12, "#6a5a3a"); P.ln(3, 12, 5, 12, "#6a5a3a"); P.ln(4, 11, 4, 13, "#6a5a3a"); P.p(11, 1, "#7a7a82"); P.p(11, 2, "#4a4a52");
                return P.img("#1a120a");
            }
            case "smap2": {
                P = new SP(12, 10);
                for (int y = 1; y < 9; y++) for (int x = 1; x < 11; x++) {
                    if ((x == 1 || x == 10) && (y * 5 + x) % 4 == 0) continue;
                    P.p(x, y, (x * 3 + y) % 11 == 0 ? "#a8946a" : "#c8b48a");
                }
                P.ln(3, 3, 6, 5, "#6a5a3a"); P.ln(6, 5, 8, 4, "#6a5a3a"); P.p(8, 6, "#a02a2a"); P.p(7, 7, "#a02a2a"); P.p(9, 7, "#a02a2a"); P.p(6, 1, "#7a7a82");
                return P.img("#1a120a");
            }
            case "trident": {
                P = new SP(22, 24);
                String Mm = "#8a8a92", H = "#c0c0c8";
                P.ln(2, 22, 18, 2, "#6a4a2a"); P.ln(19, 22, 3, 2, "#6a4a2a");
                for (int[] q : new int[][]{{18, 2, 1}, {3, 2, -1}}) {
                    int cx = q[0], cy = q[1], s = q[2];
                    P.ln(cx - 3 * s, cy + 3, cx + 2 * s, cy - 2, Mm); P.ln(cx - 3 * s, cy + 3, cx - 5 * s, cy - 1, Mm); P.ln(cx - 3 * s, cy + 3, cx + 1 * s, cy + 5, Mm);
                    P.p(cx + 2 * s, cy - 2, H); P.p(cx - 5 * s, cy - 1, H); P.p(cx + 1 * s, cy + 5, H);
                }
                P.p(10, 12, "#c9a55a"); P.p(11, 12, "#c9a55a");
                return P.img("#0a0808");
            }
            case "starfish": {
                P = new SP(9, 9);
                String c = "#e06a3a";
                P.ln(4, 0, 4, 4, c); P.ln(0, 3, 8, 3, c); P.ln(4, 4, 1, 8, c); P.ln(4, 4, 7, 8, c); P.p(4, 3, "#f09a5a"); P.p(4, 4, c);
                return P.img("#3a1a0a");
            }
            case "barn": {
                P = new SP(10, 8);
                for (double[] q : new double[][]{{2, 5, 2}, {6, 4, 2.4}, {4, 2, 1.6}, {8, 6, 1.4}}) {
                    P.e(q[0], q[1], q[2], q[2] * .9, "#8a8678"); P.e(q[0] - .3, q[1] - .3, q[2] * .6, q[2] * .5, "#c8c0b0"); P.p(q[0], q[1], "#2a2a2a");
                }
                return P.img("#2a2a2a");
            }
            case "anchorW": {
                P = new SP(18, 24);
                String I = "#5a4a42", H = "#7a6a5a", D = "#3a2e2a", RU = "#8a4a2a";
                P.e(9, 2, 2.2, 2.2, I); P.e(9, 2, 1, 1, "#1a120a"); P.r(8, 4, 3, 15, I); P.r(8, 4, 1, 15, H); P.r(4, 6, 11, 2, I); P.r(4, 6, 11, 1, H); P.e(4, 7, 1.2, 1.2, D); P.e(14, 7, 1.2, 1.2, D);
                for (double a = 0; a <= Math.PI; a += .12) { double x = 9 + Math.cos(a) * 7, y = 16 + Math.sin(a) * 5; P.r(x - .5, y - .5, 2, 2, a < 1.5 ? H : I); }
                P.ln(1, 16, 3, 13, I); P.ln(17, 16, 15, 13, I); P.r(0, 15, 3, 2, H); P.r(15, 15, 3, 2, I); P.p(9, 12, RU); P.p(6, 20, RU); P.p(12, 19, RU);
                return P.img("#0a0604");
            }
            case "chain": {
                P = new SP(7, 26);
                for (int y = 0; y < 22; y += 3) { P.r(2, y, 3, 2, y % 6 != 0 ? "#4a4a52" : "#6a6a72"); P.p(3, y, "#0a0a0e"); }
                P.ln(3, 22, 3, 24, "#5a5a62"); P.ln(3, 24, 5, 22, "#5a5a62");
                return P.img("#0a0808");
            }
            case "pshelf": {
                P = new SP(26, 16);
                P.r(0, 12, 26, 2, "#5a3a26"); P.r(0, 12, 26, 1, "#7a5236"); P.ln(3, 14, 5, 15, "#3a2414"); P.ln(22, 14, 20, 15, "#3a2414");
                final SP Q = P;
                Object[][] jars = {{1, 4, 6, "#7a30b8", "#c890f0"}, {6, 3, 8, "#3a8a3a", "#8ad05a"}, {10, 5, 5, "#a02a3a", "#e07a8a"}};
                for (Object[] j : jars) {
                    int x = (Integer) j[0], w = (Integer) j[1], h = (Integer) j[2];
                    String c = (String) j[3], gl = (String) j[4];
                    Q.r(x, 12 - h, w, h, c); Q.r(x, 12 - h, 1, h, gl); Q.r(x + 1, 11 - h, w - 2, 1, "#8a7a90"); Q.r(x, 13 - h - 1, w, 1, "#c8c0d0");
                }
                P.e(19, 8, 2.6, 3, "#c8c0d0"); P.e(19, 8.4, 2, 2.4, "#2a3a2a"); P.e(19, 8.6, 1.2, 1.2, "#f0f0e0"); P.p(19, 8, "#2a4a8a"); P.r(23, 9, 3, 3, "#e8e0d0"); P.p(23, 10, "#2a2030"); P.p(25, 10, "#2a2030");
                return P.img("#0e0a10");
            }
            case "mirror": {
                P = new SP(16, 24);
                String F = "#6a3a8a", H = "#c8a0ff", D = "#3a1a4a";
                P.e(8, 12, 8, 12, F); P.e(8, 12, 6, 10, D); P.e(8, 12, 5, 9, "#3a2a6a"); P.ln(5, 6, 10, 16, "#6a5aaa"); P.ln(6, 5, 11, 14, "#8a7acc");
                for (int[] q : new int[][]{{8, 0}, {0, 12}, {15, 12}, {8, 23}, {2, 4}, {13, 4}, {2, 20}, {13, 20}}) P.p(q[0], q[1], H);
                P.p(8, 1, "#ffe080");
                return P.img("#0a060c");
            }
            case "runes": {
                P = new SP(14, 20);
                final SP Q = P;
                String c = "#b060ff";
                int i = new Random(li * 977L + 31).nextInt(6);
                for (int r = 0; r < 3; r++) for (int q = 0; q < 2; q++) {
                    int x = 1 + q * 7, y = 1 + r * 7;
                    switch ((i++) % 6) {
                        case 0: Q.ln(x, y, x, y + 5, c); Q.ln(x, y, x + 3, y + 2, c); break;
                        case 1: Q.ln(x, y + 5, x + 2, y, c); Q.ln(x + 2, y, x + 4, y + 5, c); break;
                        case 2: Q.ln(x + 2, y, x + 2, y + 5, c); Q.ln(x, y + 2, x + 4, y + 2, c); break;
                        case 3: Q.ln(x, y, x + 4, y + 5, c); Q.ln(x + 4, y, x, y + 5, c); break;
                        case 4: Q.r(x, y, 4, 1, c); Q.ln(x + 2, y, x + 2, y + 5, c); Q.r(x, y + 5, 4, 1, c); break;
                        default: Q.ln(x, y, x + 4, y, c); Q.ln(x + 4, y, x, y + 5, c); Q.ln(x, y + 5, x + 4, y + 5, c);
                    }
                }
                return P.img(null);
            }
            case "staffs": {
                P = new SP(24, 26);
                P.r(0, 13, 24, 2, "#4a2e1a"); P.r(0, 13, 24, 1, "#6a4228"); P.ln(2, 15, 3, 17, "#3a2414"); P.ln(21, 15, 20, 17, "#3a2414");
                Object[][] st = {{4, "#7ad0ff", 4}, {9, "#b060ff", 1}, {14, "#7ad04a", 3}, {19, "#ff6a8a", 2}};
                for (Object[] q : st) {
                    int x = (Integer) q[0], top = (Integer) q[2];
                    String c = (String) q[1];
                    P.ln(x, top + 4, x, 25, "#6a4a2a"); P.ln(x + 1, top + 5, x + 1, 25, "#4a2e1a"); P.e(x + .5, top + 2, 2, 2, c); P.p(x, top + 1, "#ffffff"); P.p(x - 1, top + 4, "#8a6a40"); P.p(x + 2, top + 4, "#8a6a40");
                }
                return P.img("#0a060c");
            }
            case "nicheS":
            case "nicheC": {
                P = new SP(14, 18);
                P.r(0, 4, 14, 14, "#5a5262"); P.e(7, 5, 7, 5, "#5a5262"); P.r(2, 6, 10, 11, "#120e18"); P.e(7, 6, 5, 4, "#120e18"); P.r(1, 16, 12, 2, "#6a6274");
                if (k.equals("nicheS")) {
                    P.e(6, 12.5, 2.6, 2.4, "#d8d0b8"); P.p(5, 12, "#140a06"); P.p(7, 12, "#140a06"); P.r(5, 14, 3, 1, "#c8c0a8"); P.r(10, 12, 1, 4, "#e8dcc0"); P.p(10, 11, "#b060ff"); P.p(10, 10, "#e0c0ff");
                } else {
                    for (int[] q : new int[][]{{4, 5}, {7, 7}, {10, 4}}) {
                        int x = q[0], h = q[1];
                        P.r(x, 16 - h, 2, h, "#7a3ab0"); P.p(x, 16 - h, "#a060e0"); P.p(x, 15 - h, "#e0c0ff"); P.p(x, 14 - h, "#b060ff");
                    }
                    P.p(5, 15, "#c890f0");
                }
                return P.img("#0a080e");
            }
            case "recipe": {
                P = new SP(22, 20);
                P.r(0, 0, 22, 20, "#3a2438"); P.r(0, 0, 22, 1, "#5a3a58"); P.r(0, 19, 22, 1, "#241422"); P.r(2, 2, 18, 16, "#d8c8a0");
                for (int[] q : new int[][]{{2, 2}, {19, 2}, {2, 17}, {19, 17}, {11, 2}, {2, 9}}) P.p(q[0], q[1], (q[0] + q[1]) % 2 == 1 ? "#b8a47a" : "#c8b48a");
                for (int y = 3; y < 17; y++) P.p(19, y, "#b8a47a");
                P.r(4, 4, 3, 1, "#3a5a2a"); P.r(4, 5, 1, 1, "#3a5a2a"); P.r(4, 6, 3, 3, "#7ad04a"); P.p(5, 6, "#c8ff9a"); P.r(5, 3, 1, 1, "#8a6a40");
                for (int[] q : new int[][]{{9, 4, 8}, {9, 6, 6}, {9, 8, 7}, {4, 11, 12}, {4, 13, 9}, {4, 15, 6}}) for (int i = 0; i < q[2]; i++) if ((i * 7 + q[1]) % 5 != 4) P.p(q[0] + i, q[1], "#4a3020");
                P.e(16, 14.5, 1.8, 1.6, "#e8dec4"); P.p(15, 14, "#140c08"); P.p(17, 14, "#140c08"); P.ln(12, 15, 14, 13, "#8a2a2a"); P.p(14, 13, "#8a2a2a");
                P.p(3, 3, "#c02a2a"); P.p(18, 3, "#c02a2a"); P.p(3, 16, "#c02a2a"); P.p(18, 16, "#c02a2a");
                return P.img("#0e0a0c");
            }
            case "deer": {
                P = new SP(24, 24);
                final SP Q = P;
                String eye = li == 3 ? "#9aff6a" : li == 4 ? "#ffb040" : "#140a06";
                trPlaque(P, 12, 8, 14, 15);
                String[] F = {"#8a5a32", "#6a4024", "#a8743f"};
                m(24, X -> { Q.ln(X.applyAsInt(10), 10, X.applyAsInt(8), 6, "#e2d2aa"); Q.ln(X.applyAsInt(8), 6, X.applyAsInt(5), 3, "#e2d2aa"); Q.ln(X.applyAsInt(5), 3, X.applyAsInt(4), 0, "#c8b890"); Q.ln(X.applyAsInt(8), 6, X.applyAsInt(8), 2, "#c8b890"); Q.ln(X.applyAsInt(6), 4, X.applyAsInt(2), 3, "#e2d2aa"); Q.p(X.applyAsInt(1), 2, "#c8b890"); Q.p(X.applyAsInt(9), 8, "#a8986e"); });
                m(24, X -> { Q.e(X.applyAsInt(6) + .5, 11.5, 2.6, 1.3, F[0]); Q.p(X.applyAsInt(5), 11, "#c8987a"); Q.p(X.applyAsInt(6), 11, "#c8987a"); });
                P.e(12, 14.5, 4.2, 4.6, F[0]); P.e(12, 11.6, 2.2, 1.2, F[2]);
                for (int y = 12; y < 18; y++) { P.p(8, y, F[1]); P.p(15, y, F[1]); }
                P.e(12, 19.2, 2.8, 2.6, "#b8865a"); P.r(11, 20, 2, 1, "#2a1a12"); P.p(12, 22, "#6a4024"); P.p(10, 14, eye); P.p(13, 14, eye); P.p(10, 13, "#e8d8c0");
                return P.img("#0e0a0c");
            }
            case "forks": {
                P = new SP(22, 26);
                String W = "#6a4a2a", H = "#8a6a40", I = "#8a8a92", J = "#b0b0b8";
                P.r(0, 9, 22, 2, "#4a2e1a"); P.r(0, 9, 22, 1, "#6a4228"); P.p(2, 10, "#9a9aa2"); P.p(19, 10, "#9a9aa2");
                for (int[] q : new int[][]{{4, 0, 3}, {11, 1, 4}, {18, -1, 3}}) {
                    int x = q[0], lean = q[1], n = q[2];
                    P.ln(x, 7, x + lean, 25, W); P.ln(x + 1, 8, x + 1 + lean, 25, H);
                    int w = n == 4 ? 4 : 3;
                    P.r(x - w + 1, 6, w * 2 - 1, 1, I);
                    for (int kk = 0; kk < n; kk++) { int tx = x - w + 1 + (int) Math.round(kk * (w * 2 - 2) / (double) (n - 1)); P.ln(tx, 1, tx, 6, kk % 2 == 1 ? I : J); P.p(tx, 0, J); }
                }
                return P.img("#0e0a08");
            }
            case "armorW": {
                P = new SP(16, 30);
                String A = "#6a6a72", B = "#8a8a92", D = "#44444c", Mo = "#4e8232";
                P.e(8, 4, 3.6, 4, A); P.r(5, 3, 6, 1, "#141418"); P.p(7, 1, B); P.r(6, 0, 4, 1, "#8a2a2a");
                P.e(3, 10, 2.6, 2.2, B); P.e(13, 10, 2.6, 2.2, A); P.r(4, 8, 8, 9, A); P.r(5, 9, 3, 7, B); P.ln(8, 9, 8, 16, D); P.r(4, 17, 8, 2, D); P.r(4, 17, 8, 1, "#c9a55a");
                P.r(1, 11, 2, 8, A); P.r(13, 11, 2, 8, D); P.r(1, 19, 2, 2, B); P.r(13, 19, 2, 2, A); P.r(4, 19, 3, 9, A); P.r(9, 19, 3, 9, D); P.r(4, 19, 1, 9, B); P.r(3, 28, 4, 2, D); P.r(9, 28, 4, 2, D);
                for (int[] q : new int[][]{{5, 2}, {11, 7}, {4, 12}, {10, 21}, {12, 24}, {2, 16}, {6, 26}}) P.p(q[0], q[1], Mo);
                P.p(11, 8, "#6aa23e"); P.p(5, 25, "#6aa23e");
                return P.img("#0a0a0c");
            }
            case "rootW": {
                P = new SP(24, 30);
                String[] BK = {"#24160c", "#4a2e18", "#6a4428", "#8a5e36"};
                P.r(6, 0, 12, 4, BK[1]); P.r(7, 0, 4, 4, BK[3]); P.r(12, 0, 3, 4, BK[2]);
                double[][] vines = {{9, 3, 1.9, 26, 1.8}, {14, 3, 1.35, 24, 1.6}, {11, 4, 2.35, 18, 1.2}, {16, 3, .95, 16, 1.1}, {7, 3, 2.5, 14, 1}};
                for (double[] v : vines) {
                    double x0 = v[0], x = v[0], y = v[1], a = v[2], w = v[4];
                    int l = (int) v[3];
                    for (int s = 0; s < l; s++) {
                        a += Math.sin(s * .7 + x0) * .12;
                        x += Math.cos(a) * .8;
                        y += Math.sin(a);
                        for (double q = -w; q <= w; q += .5) P.p(x + q, y, Math.abs(q) > w - .6 ? BK[0] : q < 0 ? BK[3] : BK[2]);
                        w = Math.max(.6, w - .06);
                    }
                }
                for (int[] q : new int[][]{{8, 12}, {15, 9}, {4, 18}, {18, 16}, {12, 22}, {6, 26}, {19, 24}}) { P.p(q[0], q[1], "#4e8232"); P.p(q[0] + 1, q[1], "#6aa23e"); P.p(q[0], q[1] + 1, "#3e6e28"); }
                return P.img("#0e0a06");
            }
            case "hammers": {
                P = new SP(24, 22);
                P.r(0, 1, 24, 3, "#4a2a1a"); P.r(0, 1, 24, 1, "#6a4228"); for (int x : new int[]{3, 12, 20}) P.p(x, 2, "#9a9aa2");
                P.ln(4, 4, 4, 19, "#6a4a2a"); P.r(1, 15, 7, 5, "#5a5a62"); P.r(1, 15, 7, 1, "#8a8a92"); P.ln(13, 4, 13, 20, "#6a4a2a"); P.r(10, 16, 7, 4, "#4a4a52"); P.r(10, 16, 7, 1, "#7a7a82"); P.p(16, 17, "#ff6a20");
                P.ln(19, 4, 18, 19, "#3a3a42"); P.ln(21, 4, 22, 19, "#3a3a42"); P.p(18, 19, "#6a6a72"); P.p(22, 19, "#6a6a72");
                return P.img("#0a0606");
            }
            case "demon": {
                P = new SP(20, 20);
                String B = "#4a3a36", D = "#2a1e1c", H = "#6a5650";
                P.r(0, 0, 20, 20, D); P.r(1, 1, 18, 18, B); P.r(1, 1, 18, 1, H);
                P.ln(3, 3, 6, 7, H); P.ln(16, 3, 13, 7, H); P.p(3, 2, H); P.p(16, 2, H); P.e(10, 10, 5, 5.5, H); P.e(10, 10.5, 4, 4.5, B); P.r(6, 8, 3, 1, D); P.r(11, 8, 3, 1, D); P.p(7, 8, "#ffb040"); P.p(12, 8, "#ffb040");
                P.r(7, 13, 6, 2, D); P.p(8, 13, "#e8dcc0"); P.p(11, 13, "#e8dcc0"); P.p(10, 11, D); P.ln(2, 17, 6, 15, H); P.ln(17, 17, 13, 15, H);
                return P.img("#050304");
            }
            case "swords": {
                P = new SP(24, 22);
                P.r(0, 1, 24, 3, "#3a2a22"); P.r(0, 1, 24, 1, "#5a4232");
                for (int[] q : new int[][]{{4, 17, 0}, {12, 19, 1}, {19, 15, 1}}) {
                    int x = q[0], l = q[1];
                    boolean hot = q[2] == 1;
                    P.r(x - 2, 4, 5, 1, "#8a6a30"); P.r(x, 2, 1, 2, "#5a3a20");
                    for (int y = 5; y < 5 + l; y++) P.p(x, y, hot ? (y > 5 + l * .5 ? "#ff6a20" : y > 5 + l * .3 ? "#e8a060" : "#b0b0b8") : "#b0b0b8");
                    P.p(x + 1, 5, hot ? "#ffd060" : "#e0e0e8");
                    if (hot) P.p(x, 4 + l, "#ffe080");
                }
                return P.img("#0a0606");
            }
            case "forge": {
                P = new SP(24, 22);
                String[] S = {"#4e3e3a", "#362a28", "#6e5a52"};
                P.r(2, 0, 20, 8, S[0]);
                for (int y = 0; y < 8; y += 3) for (int x = 2 + (y % 6 != 0 ? 2 : 0); x < 22; x += 5) P.r(x, y, 1, 3, S[1]);
                P.r(0, 8, 24, 2, S[2]); P.r(0, 10, 24, 12, S[0]); P.r(0, 10, 24, 1, S[2]);
                P.r(5, 12, 14, 8, "#1a0806"); P.e(12, 12, 7, 2, "#1a0806"); P.r(6, 18, 12, 2, "#3a2014");
                for (int x = 7; x < 17; x += 2) { P.p(x, 17, "#ff6a20"); P.p(x + 1, 16, "#ffb040"); }
                P.r(4, 20, 16, 2, S[1]); P.p(3, 15, S[2]); P.p(20, 15, S[2]);
                return P.img("#050304");
            }
            case "lavafall": {
                P = new SP(20, 36);
                final SP Q = P;
                String[] I = {"#141012", "#241e20", "#383032", "#54484a"};
                String RU = "#7a3418", HOT = "#a8401a";
                // horns curling up and out, pointed ears
                for (int mm = 0; mm < 2; mm++) {
                    final boolean mi = mm == 1;
                    IntUnaryOperator X = x -> mi ? 19 - x : x;
                    Q.ln(X.applyAsInt(5), 4, X.applyAsInt(3), 2, I[2]); Q.ln(X.applyAsInt(6), 4, X.applyAsInt(4), 2, I[2]); Q.ln(X.applyAsInt(3), 2, X.applyAsInt(2), 0, I[3]); Q.p(X.applyAsInt(1), 0, I[3]); Q.p(X.applyAsInt(4), 2, I[3]);
                    Q.r(X.applyAsInt(mi ? 4 : 3), 6, 2, 2, I[2]); Q.p(X.applyAsInt(2), 6, I[3]);
                }
                // skull and brow
                P.e(9.5, 6.5, 5.6, 4.6, I[2]); P.e(9.5, 5.6, 4.6, 3, I[3]); P.r(5, 6, 10, 1, I[1]); P.r(5, 5, 10, 1, I[3]); P.p(9, 3, I[3]); P.p(10, 3, I[2]);
                P.p(7, 7, "#ff5a1a"); P.p(12, 7, "#ff5a1a"); P.p(6, 7, "#a8281a"); P.p(13, 7, "#a8281a"); P.r(8, 7, 4, 1, I[1]);
                // snout and nostrils
                P.r(7, 8, 6, 3, I[2]); P.r(8, 8, 4, 1, I[3]); P.p(8, 10, I[0]); P.p(11, 10, I[0]);
                // gaping jaw: lava wells up from the throat, under-lit fangs
                P.r(6, 11, 8, 4, I[0]); P.r(7, 12, 6, 2, "#2a0a06"); P.r(8, 12, 4, 2, "#c03a1a"); P.r(9, 12, 2, 1, "#ffb040");
                P.p(7, 11, "#d8c8b0"); P.p(12, 11, "#d8c8b0"); P.p(7, 12, "#b8a890"); P.p(12, 12, "#b8a890"); P.p(8, 14, "#d8c8b0"); P.p(11, 14, "#d8c8b0");
                P.r(6, 15, 8, 1, I[2]); P.r(7, 16, 6, 1, I[1]); P.p(6, 14, HOT); P.p(13, 14, HOT); P.p(5, 12, RU); P.p(14, 12, RU);
                // scorched streak on the wall (the stream is animated on top)
                P.r(8, 16, 4, 15, "#2a0e08"); P.r(9, 16, 2, 15, "#c03a1a");
                // splash pool on the floor
                P.e(9.5, 32.6, 9.6, 2.9, "#3a1a10"); P.e(9.5, 32.4, 8.4, 2.3, "#c8401a"); P.e(9.5, 32.3, 5.6, 1.5, "#ff8a20"); P.e(9.5, 32.2, 2.8, .9, "#ffd060");
                for (int[] q : new int[][]{{2, 8}, {17, 10}, {3, 13}, {16, 15}, {4, 19}, {15, 22}}) P.p(q[0], q[1], "#140a08");
                return P.img("#0a0402");
            }
            case "lcfall": {
                P = new SP(20, 36);
                int[][] z = {{10, 1}, {8, 4}, {11, 7}, {9, 10}, {11, 13}, {10, 15}};
                for (int i = 0; i < z.length - 1; i++) {
                    int a = z[i][0], b = z[i][1], c = z[i + 1][0], d = z[i + 1][1];
                    P.ln(a - 2, b, c - 2, d, "#141012"); P.ln(a + 2, b, c + 2, d, "#141012"); P.ln(a - 1, b, c - 1, d, "#a02414"); P.ln(a + 1, b, c + 1, d, "#e04a1a"); P.ln(a, b, c, d, "#ffd060");
                }
                P.r(7, 14, 7, 2, "#141012"); P.r(8, 14, 5, 1, "#ff8a20");
                for (int[] q : new int[][]{{5, 3}, {14, 6}, {6, 11}, {15, 12}}) P.p(q[0], q[1], "#2a1e1c");
                P.e(10, 33, 9, 2.8, "#1a0c0a"); P.e(10, 33, 7, 1.9, "#e04a1a"); P.e(10, 32.6, 4.5, 1.1, "#ffb040"); P.p(8, 32, "#fff0a0");
                return P.img("#050304");
            }
            case "rvein": {
                P = new SP(20, 22);
                for (int y = 0; y < 22; y++) for (int x = 0; x < 20; x++) {
                    double d = Math.hypot((x - 10) / 9.5, (y - 11) / 10.5) + ((x * 7 + y * 3) % 5) * .03;
                    if (d > 1) continue;
                    P.p(x, y, d > .86 ? "#140c0c" : ((x + y * 2) % 7 == 0 ? "#2a1c1a" : "#3a2824"));
                }
                for (int[] q : new int[][]{{3, 6, 9, 10}, {9, 10, 8, 17}, {9, 10, 16, 8}, {12, 15, 17, 18}}) P.ln(q[0], q[1], q[2], q[3], "#100808");
                for (int[] q : new int[][]{{4, 9, 5, 2}, {9, 13, 7, 3}, {14, 11, 5, 2}, {6, 18, 4, 2}, {12, 19, 5, 3}}) {
                    int x = q[0], y = q[1], h = q[2], w = q[3];
                    for (int t = 0; t < h; t++) {
                        int ww = t > h - w ? (h - t) : w;
                        for (int dx = 0; dx < ww; dx++) P.p(x + dx, y - t, dx == 0 ? "#ff9aa8" : dx == ww - 1 ? "#a01028" : "#e0203a");
                    }
                    P.p(x, y - h + 1, "#ffd0d8");
                }
                P.p(10, 7, "#ffffff");
                return P.img("#050303");
            }
            default: {
                P = new SP(8, 8);
                P.r(0, 0, 8, 8, "#5a4a3a");
                return P.img("#0a0808");
            }
        }
    }
}
