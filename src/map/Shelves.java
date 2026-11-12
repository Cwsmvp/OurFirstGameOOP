package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Level 4 bookshelves (the mid-room cover of the witch level). Every standing shelf stops bullets and feet.
 * <ul>
 * <li>half of them are iron-bound: nothing ever happens to them;</li>
 * <li>a quarter are old and rickety: they crack more with every shot and collapse after several, leaving a wreck
 * that can be walked over;</li>
 * <li>a quarter are overstuffed: every shot throws books out, which stay on the floor, and now and then a spell book
 * that hangs in the air, flips its pages and lets its runes fly before it drops.</li>
 * </ul>
 * Cauldrons are separate props and never part of a shelf. The pictures are drawn by {@link ClusterArt#shelves}.
 */
final class Shelves {
    private static final double T = Level.T;
    private static final String[] WOOD = {"#746250", "#5e4c3a", "#8f7a5e", "#4a3a2c", "#a89070"};
    private static final String[] PAPER = {"#efe4c8", "#d8ccb0", "#f6eeda"};

    /** a book in the air: mode 0 flying, 1 a spell book hovering, 2 lying still and fading */
    static final class Bk {
        double x, y, z, vx, vy, vz, t, ph, hover, rest = 2.2, emit;
        int v, bn, mode;
        boolean magic;
    }

    /** a loose page fluttering down */
    static final class Pg {
        double x, y, z, vx, vy, t, ph, rest = 1.4;
    }

    /** a rune rising out of a spell book */
    static final class Gl {
        double x, y, vx, vy, t, life, ph;
        int gl;
        boolean green;
    }

    /** a puff of dust */
    static final class Du {
        double x, y, vx, vy, t, life, r0, r1;
        int sd;
    }

    private final Level L;
    private final GameMap gm;
    private final Clusters cl;
    private final Random rnd = new Random();
    private final List<Bk> books = new ArrayList<>();
    private final List<Pg> pages = new ArrayList<>();
    private final List<Gl> glyphs = new ArrayList<>();
    private final List<Du> dust = new ArrayList<>();
    /** books this level has put on the floor (they are real props, so there is a ceiling) */
    private int floorBooks;

    Shelves(Level L, GameMap gm, Clusters cl) {
        this.L = L;
        this.gm = gm;
        this.cl = cl;
    }

    private Clusters.Cl shelfAt(int tx, int ty) {
        if (L.li != 3 || !L.inner(tx, ty)) {
            return null;
        }
        int ci = cl.id[L.idx(tx, ty)];
        Clusters.Cl c = ci < 0 ? null : cl.list.get(ci);
        return c == null || c.sk < 0 || c.dead ? null : c;
    }

    /** the point just outside this shelf tile on the side the shot came from, and the way out: {x, y, dx, dy} */
    private double[] outOf(int tx, int ty, double bx, double by) {
        double cx = tx * T + 16, cy = ty * T + 16, best = -1e9;
        int[] bd = null;
        for (int[] d : new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) {
            if (L.tileAt(tx + d[0], ty + d[1]) != Level.FLOOR) {
                continue;
            }
            double dot = (bx - cx) * d[0] + (by - cy) * d[1] + (d[1] == 1 ? 3 : 0); // a tie goes to the front of the shelf
            if (dot > best) {
                best = dot;
                bd = d;
            }
        }
        if (bd == null) {
            bd = new int[]{0, 1};
        }
        double x = bd[0] != 0 ? cx + bd[0] * 20 : Util.clamp(bx, tx * T + 3, tx * T + 29), y = bd[1] != 0 ? cy + bd[1] * 20 : Util.clamp(by, ty * T + 3, ty * T + 29);
        return new double[]{x, y, bd[0], bd[1]};
    }

    // ------------------------------------------------------------------ what happens to a shelf

    /** a bullet stopped at this shelf tile */
    void hit(int tx, int ty, double bx, double by, double dmg) {
        Clusters.Cl c = shelfAt(tx, ty);
        if (c == null) {
            return;
        }
        double[] o = outOf(tx, ty, bx, by);
        puff(o[0], o[1] - 6, 2, 7, .35);
        if (c.sk == 0) {
            return; // iron-bound: a little dust, nothing more
        }
        c.shk = Math.max(c.shk, .5);
        c.shx = tx;
        if (c.sk == 1) {
            crack(c, o, Math.max(1, dmg));
        } else {
            spill(c, o, 2 + rnd.nextInt(2));
        }
    }

    /** an explosion or a melee swing reaches the shelves inside this circle */
    void blast(double x, double y, double r, double dmg) {
        if (L.li != 3) {
            return;
        }
        for (Clusters.Cl c : new ArrayList<>(cl.list)) {
            if (c.sk <= 0 || c.dead) {
                continue;
            }
            int bt = -1;
            double bd = 1e9;
            for (int k : c.tiles) {
                double d = Math.hypot(k % L.W * T + 16 - x, k / L.W * T + 16 - y);
                if (d < bd) {
                    bd = d;
                    bt = k;
                }
            }
            if (bd > r + 20) {
                continue;
            }
            double[] o = outOf(bt % L.W, bt / L.W, x, y);
            c.shk = Math.max(c.shk, .7);
            c.shx = bt % L.W;
            if (c.sk == 1) {
                crack(c, o, dmg);
            } else {
                spill(c, o, 4);
            }
        }
    }

    /** the old shelf takes damage: splinters fly, the picture gets worse at 2/3 and 1/3, then it comes down */
    private void crack(Clusters.Cl c, double[] o, double dmg) {
        c.hp -= dmg;
        gm.burst(o[0], o[1] - 8, WOOD, 3 + rnd.nextInt(3), 130, .6);
        page(o[0], o[1], 10 + rnd.nextDouble() * 14);
        if (rnd.nextDouble() < .3) {
            book(o, false);
        }
        if (c.hp <= 0) {
            collapse(c);
            return;
        }
        int st = c.hp <= c.hp0 / 3 ? 2 : c.hp <= c.hp0 * 2 / 3 ? 1 : 0;
        if (st != c.stage) {
            c.stage = st;
            c.cv = null;
            c.shk = 1;
            gm.burst(o[0], o[1] - 10, WOOD, 9, 170, .8);
            for (int i = 0; i < 3; i++) {
                puff(o[0] + rnd.nextDouble() * 24 - 12, o[1] - rnd.nextDouble() * 18, 4, 12, .55);
                page(o[0] + rnd.nextDouble() * 20 - 10, o[1], 8 + rnd.nextDouble() * 18);
            }
            gm.addShake(.08);
        }
    }

    /** books fall out of the overstuffed shelf; the first shot and about one in five after it also frees a spell book */
    private void spill(Clusters.Cl c, double[] o, int n) {
        int cap = Math.min(24, 4 + c.tiles.size() * 2), left = cap - c.lost;
        page(o[0], o[1], 10 + rnd.nextDouble() * 14);
        if (left <= 0) {
            return; // empty by now
        }
        boolean first = c.lost == 0;
        n = Math.min(left, n);
        for (int i = 0; i < n; i++) {
            book(o, false);
        }
        c.lost += n;
        int hovering = 0;
        for (Bk b : books) {
            if (b.magic && b.mode < 2) {
                hovering++;
            }
        }
        if (hovering < 2 && (first || rnd.nextDouble() < .2)) {
            book(o, true);
        }
        for (int i = 0; i < 2 + rnd.nextInt(3); i++) {
            page(o[0] + rnd.nextDouble() * 16 - 8, o[1], 8 + rnd.nextDouble() * 20);
        }
        int st = Math.min(3, c.lost * 4 / cap);
        if (st != c.stage) {
            c.stage = st;
            c.cv = null;
        }
    }

    /** the small wall shelves of a library follow the same three kinds (Prop.pv); cc counts the books one has thrown out */
    void propHit(Prop p) {
        double[] o = {p.x + rnd.nextDouble() * 30 - 15, p.y + 20, 0, 1};
        puff(o[0], o[1] - 16, 2, 7, .35);
        if (p.pv == 1) {
            gm.burst(o[0], o[1] - 14, WOOD, 3 + rnd.nextInt(2), 120, .6);
            page(o[0], o[1], 12 + rnd.nextDouble() * 12);
        } else if (p.pv == 2) {
            page(o[0], o[1], 12 + rnd.nextDouble() * 12);
            if (p.cc >= 10) {
                return;
            }
            boolean first = p.cc == 0;
            int n = 2 + rnd.nextInt(2);
            for (int i = 0; i < n; i++) {
                book(o, false);
            }
            p.cc += n;
            if (first || rnd.nextDouble() < .2) {
                book(o, true);
            }
        }
    }

    /** an old wall shelf broke */
    void propBroken(Prop p) {
        for (int i = 0; i < 4; i++) {
            double a = .4 + rnd.nextDouble() * 2.3;
            book(new double[]{p.x + rnd.nextDouble() * 24 - 12, p.y + 18, Math.cos(a), Math.sin(a)}, false);
            puff(p.x + rnd.nextDouble() * 30 - 15, p.y - rnd.nextDouble() * 24, 6, 16, .7);
            page(p.x + rnd.nextDouble() * 26 - 13, p.y + 14, 12 + rnd.nextDouble() * 20);
        }
    }

    /** the old shelf comes down: its tiles are floor again, the wreck stays as a picture */
    private void collapse(Clusters.Cl c) {
        Room room = c.room >= 0 ? L.rooms.get(c.room) : L.roomOf((c.x0 + .5) * T, (c.y1 + 1.5) * T);
        double sx = 0, sy = 0;
        for (int k : c.tiles) {
            L.tiles[k] = Level.FLOOR;
            L.owner[k] = room != null ? room.id : Level.CORRIDOR;
            L.sol.remove(k);
            L.shelf.remove(k);
            double x = k % L.W * T + 16, y = k / L.W * T + 16;
            sx += x;
            sy += y;
            gm.burst(x, y - 6, WOOD, 6, 210, 1.1);
            gm.burst(x, y - 6, ClusterArt.BOOK, 3, 170, 1.4);
            for (int i = 0; i < 2; i++) {
                puff(x + rnd.nextDouble() * 24 - 12, y - rnd.nextDouble() * 20, 7, 20 + rnd.nextDouble() * 6, .8 + rnd.nextDouble() * .4);
            }
            page(x + rnd.nextDouble() * 20 - 10, y, 14 + rnd.nextDouble() * 22);
            if (rnd.nextDouble() < .7) {
                double a = rnd.nextDouble() * 6.283;
                book(new double[]{x, y, Math.cos(a), Math.sin(a)}, false);
            }
        }
        c.dead = true;
        c.cv = null;
        c.anim = null;
        c.glows.clear();
        c.shk = 0;
        gm.R().tilesChanged(c.x0 - 2, c.y0 - 3, c.x1 + 2, c.y1 + 3);
        gm.shelfBroken(sx / c.tiles.size(), sy / c.tiles.size());
    }

    // ------------------------------------------------------------------ flying pieces

    private void book(double[] o, boolean magic) {
        Bk b = new Bk();
        double a = Math.atan2(o[3], o[2]) + (rnd.nextDouble() - .5) * 1.7, v = 35 + rnd.nextDouble() * 85;
        b.x = o[0] + rnd.nextDouble() * 10 - 5;
        b.y = o[1];
        b.z = 8 + rnd.nextDouble() * 18;
        b.vx = Math.cos(a) * v;
        b.vy = Math.sin(a) * v * .8;
        b.vz = 70 + rnd.nextDouble() * 110;
        b.v = rnd.nextInt(3);
        b.ph = rnd.nextDouble() * 6.283;
        b.magic = magic;
        if (magic) {
            b.vx *= .4;
            b.vy *= .4;
            b.vz = 135;
            b.hover = 1.5;
        }
        books.add(b);
    }

    private void page(double x, double y, double z) {
        Pg p = new Pg();
        p.x = x;
        p.y = y;
        p.z = z;
        p.vx = rnd.nextDouble() * 40 - 20;
        p.vy = rnd.nextDouble() * 24 - 6;
        p.ph = rnd.nextDouble() * 6.283;
        pages.add(p);
        if (pages.size() > 90) {
            pages.remove(0);
        }
    }

    private void puff(double x, double y, double r0, double r1, double life) {
        Du d = new Du();
        d.x = x;
        d.y = y;
        d.vx = rnd.nextDouble() * 16 - 8;
        d.vy = -4 - rnd.nextDouble() * 10;
        d.r0 = r0;
        d.r1 = r1;
        d.life = life;
        d.sd = rnd.nextInt(10000);
        dust.add(d);
    }

    void update(double dt) {
        if (books.isEmpty() && pages.isEmpty() && glyphs.isEmpty() && dust.isEmpty()) {
            return;
        }
        for (Bk b : books) {
            b.t += dt;
            if (b.mode == 2) {
                b.rest -= dt;
                continue;
            }
            if (b.mode == 1) { // a spell book hangs in the air and lets its runes out
                b.hover -= dt;
                b.emit -= dt;
                if (b.emit <= 0) {
                    b.emit = .07;
                    Gl g = new Gl();
                    double a = b.t * 7 + rnd.nextDouble();
                    g.x = b.x + Math.cos(a) * 5;
                    g.y = b.y - b.z - 6;
                    g.vx = Math.cos(a) * (26 + rnd.nextDouble() * 22);
                    g.vy = Math.sin(a) * 12 - 20 - rnd.nextDouble() * 22;
                    g.life = .8 + rnd.nextDouble() * .6;
                    g.gl = rnd.nextInt(5);
                    g.ph = rnd.nextDouble() * 6.283;
                    g.green = rnd.nextDouble() < .3;
                    glyphs.add(g);
                }
                if (b.hover <= 0) {
                    b.mode = 0;
                    b.magic = false;
                    b.vz = 40;
                    b.v = 3;
                }
                continue;
            }
            double nx = b.x + b.vx * dt, ny = b.y + b.vy * dt;
            if (L.blocked((int) Math.floor(nx / T), (int) Math.floor(b.y / T))) {
                b.vx = -b.vx * .4;
                nx = b.x;
            }
            if (L.blocked((int) Math.floor(nx / T), (int) Math.floor(ny / T))) {
                b.vy = -b.vy * .4;
                ny = b.y;
            }
            b.x = nx;
            b.y = ny;
            b.vz -= (b.magic ? 300 : 520) * dt;
            b.z += b.vz * dt;
            if (b.magic && b.vz <= 0) {
                b.mode = 1;
                continue;
            }
            if (b.z <= 0) {
                b.z = 0;
                if (b.bn == 0 && b.vz < -70) {
                    b.bn = 1;
                    b.vz = -b.vz * .35;
                    b.vx *= .5;
                    b.vy *= .5;
                } else if (floorBooks < 70 && gm.addFloorBook(b.x, b.y, b.v % 3)) {
                    floorBooks++;
                    b.rest = -1; // it is a real book on the floor now
                    b.mode = 2;
                } else {
                    b.mode = 2;
                }
            }
        }
        books.removeIf(b -> b.mode == 2 && b.rest <= 0);
        for (Pg p : pages) {
            p.t += dt;
            if (p.z > 0) {
                p.z = Math.max(0, p.z - 24 * dt);
                p.x += (p.vx + Math.sin(p.t * 7 + p.ph) * 26) * dt;
                p.y += p.vy * dt;
                p.vx *= Math.pow(.2, dt);
                p.vy *= Math.pow(.2, dt);
            } else {
                p.rest -= dt;
            }
        }
        pages.removeIf(p -> p.rest <= 0);
        for (Gl g : glyphs) {
            g.t += dt;
            g.x += g.vx * dt;
            g.y += g.vy * dt;
            g.vx *= Math.pow(.25, dt);
            g.vy -= 26 * dt;
        }
        glyphs.removeIf(g -> g.t >= g.life);
        for (Du d : dust) {
            d.t += dt;
            d.x += d.vx * dt;
            d.y += d.vy * dt;
        }
        dust.removeIf(d -> d.t >= d.life);
    }

    // ------------------------------------------------------------------ drawing

    private static final Map<String, BufferedImage> SPR = new HashMap<>();
    private static final String[] COVER = {"#8a2a2a", "#2a4a8a", "#3a6a32", "#7a3ab0"};

    /** an open book seen from above: v = cover colour (3 = spell book), f = 1 while a page turns */
    private static BufferedImage open(int v, int f) {
        return SPR.computeIfAbsent("o" + v + "_" + f, k -> {
            Spr s = new Spr(11, 7);
            boolean m = v == 3;
            s.r(0, 2, 11, 5, COVER[v]);
            s.r(1, 1, 4, 4, m ? "#f6eaff" : "#f4ecd4");
            s.r(6, 1, 4, 4, m ? "#f6eaff" : "#f4ecd4");
            s.r(5, 2, 1, 4, m ? "#b070e0" : "#8a7a60");
            for (int i = 0; i < 2; i++) {
                s.r(2, 2 + i * 2, 2, 1, m ? "#c070ff" : "#b8ac90");
                s.r(7, 2 + i * 2, 2, 1, m ? "#c070ff" : "#b8ac90");
            }
            if (f == 1) { // a page standing up as it turns
                s.r(5, 0, 1, 3, "#ffffff");
                s.p(6, 0, m ? "#e0b0ff" : "#d8ccb0");
            }
            return s.img("#100808");
        });
    }

    private static BufferedImage shut(int v) {
        if (v < 3) {
            return Sprites.book(v);
        }
        return SPR.computeIfAbsent("spell", k -> {
            Spr s = new Spr(9, 5);
            s.r(0, 0, 9, 5, "#7a3ab0");
            s.r(0, 4, 9, 1, "#f6eaff");
            s.r(8, 0, 1, 5, "#f6eaff");
            s.r(3, 1, 3, 3, "#ffd060");
            s.p(4, 2, "#ffffff");
            return s.img("#100808");
        });
    }

    /** drawn above the props, in free mode */
    void draw(MapRenderer M, double time) {
        if (books.isEmpty() && pages.isEmpty() && glyphs.isEmpty() && dust.isEmpty()) {
            return;
        }
        for (Du d : dust) {
            double u = d.t / d.life, r = d.r0 + (d.r1 - d.r0) * (1 - (1 - u) * (1 - u));
            M.bA(u < .4 ? .55 : .55 * (1 - u) / .6);
            M.xDisc(d.x, d.y, r, .8, Util.c("#6a5c56"), d.sd);
            M.xDisc(d.x - r * .25, d.y - r * .25, r * .5, .8, Util.c("#8a7a70"), d.sd + 3);
        }
        M.bA(1);
        for (Pg p : pages) {
            double al = p.z > 0 ? 1 : Math.min(1, p.rest / .5);
            boolean flat = p.z <= 0 || Math.sin(p.t * 9 + p.ph) > 0;
            M.bA(al);
            M.bR(p.x - 2, p.y - p.z - 1, flat ? 2 : 1, flat ? 1 : 2, PAPER[(int) (p.ph * 3 / 6.3) % 3]);
        }
        for (Bk b : books) {
            if (b.mode == 2 && b.rest < 0) {
                continue;
            }
            double al = b.mode == 2 ? Math.min(1, b.rest / .6) : 1;
            if (b.z > 2) {
                M.hRa(b.x - 5, b.y - 2, 10, 3, "#000000", .28);
            }
            M.bA(al);
            if (b.mode == 1) {
                double bob = Math.sin(b.t * 5) * 2;
                M.dS(open(3, (int) Math.floor(b.t * 9) % 2), b.x, b.y - b.z - bob, .5, 1, 1, false);
            } else if (b.z > 0) {
                int f = (int) Math.floor(b.t * 10 + b.ph) & 3;
                if (f == 1 || f == 3) {
                    M.dS(open(b.magic ? 3 : b.v, f == 3 ? 1 : 0), b.x, b.y - b.z, .5, 1, 1, false);
                } else {
                    M.dS(shut(b.magic ? 3 : b.v), b.x, b.y - b.z, .5, 1, 1, f == 2);
                }
            } else {
                M.dS(shut(b.v), b.x, b.y, .5, 1, 1, false);
            }
        }
        for (Gl g : glyphs) {
            double u = g.t / g.life;
            int[] pat = XBarrel.XRUNES[(g.gl + (int) Math.floor(g.t * 6)) % XBarrel.XRUNES.length];
            boolean tw = (int) Math.floor(g.t * 12 + g.ph) % 3 == 0;
            M.bA(u < .6 ? 1 : (1 - u) / .4);
            for (int k = 0; k < 9; k++) {
                if (pat[k] != 0) {
                    M.bR(g.x + (k % 3 - 1) * 2, g.y + (k / 3 - 1) * 2, 1, 1, tw && k == 4 ? "#ffffff" : g.green ? "#b8ff8a" : "#f0b0ff");
                }
            }
        }
        M.bA(1);
    }

    /** coloured glows {x, y, r, rgb, alpha} of the spell books and their runes */
    void glows(List<double[]> out) {
        for (Bk b : books) {
            if (b.magic && b.mode < 2) {
                out.add(new double[]{b.x, b.y - b.z - 4, b.mode == 1 ? 58 + Math.sin(b.t * 9) * 6 : 34, 0xB060FF, b.mode == 1 ? .6 : .35});
            }
        }
        for (Gl g : glyphs) {
            out.add(new double[]{g.x, g.y, 10, g.green ? 0x9AFF5A : 0xD080FF, .3 * (1 - g.t / g.life)});
        }
    }

    /** a hovering spell book lights the floor around it: {x, y, radius, strength} */
    void lights(List<double[]> out) {
        for (Bk b : books) {
            if (b.magic && b.mode == 1) {
                out.add(new double[]{b.x, b.y - b.z, 70, .55});
            }
        }
    }
}
