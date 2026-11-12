package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Loose things lying on the floor that can be knocked about: the sweets out of a shot pumpkin, the pieces of a
 * bone pile, the books thrown out of a shelf. They stay until the level ends. Walking through them kicks them
 * aside, a bullet flying past drags them along its path, a blast throws them outwards. Each time they hop and tumble.
 */
final class Loose {
    static final int CANDY = 1, BONE = 2, BOOK = 3;
    /** how many different pictures each kind has */
    static final int[] KINDS = {0, 12, 7, 3};
    private static final int MAX = 600;

    static final class It {
        final int kind, v;
        double x, y, vx, vy, hop, vz, cool;
        int rot;
        double turn;
        boolean dead;

        It(int kind, int v) {
            this.kind = kind;
            this.v = v;
        }
    }

    final List<It> list = new ArrayList<>();
    private final Random rnd = new Random();
    /** set by update / bullet / blast when pieces were moved this call: how many of each kind (for the sound) */
    final int[] moved = new int[4];
    /** where the last piece was moved */
    double movedX, movedY;

    It add(int kind, int v, double x, double y, double vx, double vy) {
        It it = new It(kind, Math.floorMod(v, KINDS[kind]));
        it.x = x;
        it.y = y;
        it.vx = vx;
        it.vy = vy;
        it.vz = 70 + rnd.nextDouble() * 70;
        it.rot = rnd.nextInt(4);
        list.add(it);
        while (list.size() > MAX) {
            list.remove(0);
        }
        return it;
    }

    /** n pieces thrown out from (x, y); (dx, dy) leans the throw to one side (a unit vector, or 0, 0 for all round) */
    void scatter(int kind, int n, double x, double y, double dx, double dy, double spd) {
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * 6.283, v = spd * (.35 + rnd.nextDouble() * .65);
            add(kind, rnd.nextInt(KINDS[kind]), x + Math.cos(a) * 3, y + Math.sin(a) * 3, Math.cos(a) * v + dx * spd * .7, Math.sin(a) * v + dy * spd * .7);
        }
    }

    private void push(It it, double vx, double vy) {
        it.vx = vx;
        it.vy = vy;
        if (it.hop <= 0) {
            it.vz = 50 + rnd.nextDouble() * 60;
        }
        it.cool = .14;
        moved[it.kind]++;
        movedX = it.x;
        movedY = it.y;
    }

    /** (pvx, pvy) = how fast the player moves (map units a second): only moving feet kick things */
    void update(double dt, Level L, double px, double py, double pvx, double pvy) {
        double sp = Math.hypot(pvx, pvy);
        for (It it : list) {
            it.cool = Math.max(0, it.cool - dt);
            if (sp > 20 && it.cool <= 0) {
                double dx = it.x - px, dy = it.y - py, d = Math.hypot(dx, dy);
                if (d < 13) { // kicked: mostly the way the player walks, a bit to the side it lies on
                    double k = Math.min(1.6, sp / 150), a = Math.atan2(pvy / sp * .75 + dy / (d + .01) * .5, pvx / sp * .75 + dx / (d + .01) * .5) + (rnd.nextDouble() - .5) * .9;
                    double v = (110 + rnd.nextDouble() * 90) * k;
                    push(it, Math.cos(a) * v, Math.sin(a) * v);
                }
            }
            if (it.vz != 0 || it.hop > 0) {
                it.hop += it.vz * dt;
                it.vz -= 620 * dt;
                if (it.hop <= 0) {
                    it.hop = 0;
                    it.vz = it.vz < -90 ? -it.vz * .35 : 0;
                }
            }
            if (it.vx == 0 && it.vy == 0) {
                continue;
            }
            double v = Math.hypot(it.vx, it.vy);
            it.turn += v * dt / 14; // tumbling: a quarter turn every 14 units
            if (it.turn >= 1) {
                it.turn = 0;
                it.rot = (it.rot + 1) & 3;
            }
            double nx = it.x + it.vx * dt, ny = it.y + it.vy * dt;
            int tx = L.tileAt((int) Math.floor(nx / 32), (int) Math.floor(it.y / 32)), ty = L.tileAt((int) Math.floor(it.x / 32), (int) Math.floor(ny / 32));
            if (tx == Level.PIT || ty == Level.PIT) {
                it.dead = true;
                continue;
            }
            if (tx != Level.FLOOR) { // off the walls
                it.vx *= -.45;
                nx = it.x;
            }
            if (ty != Level.FLOOR) {
                it.vy *= -.45;
                ny = it.y;
            }
            it.x = nx;
            it.y = ny;
            double f = Math.max(0, 1 - (it.hop > 0 ? 2.2 : 6) * dt);
            it.vx *= f;
            it.vy *= f;
            if (Math.abs(it.vx) + Math.abs(it.vy) < 5) {
                it.vx = it.vy = 0;
            }
        }
        list.removeIf(it -> it.dead);
    }

    /** a bullet at (mx, my) flying along the unit vector (dx, dy) (0, 0 if unknown): the pieces near its path go with it */
    void bullet(double mx, double my, double dx, double dy) {
        for (It it : list) {
            if (it.cool > 0) {
                continue;
            }
            double ox = it.x - mx, oy = it.y - my;
            if (ox * ox + oy * oy > 10 * 10) {
                continue;
            }
            double a = dx == 0 && dy == 0 ? Math.atan2(oy, ox) + (rnd.nextDouble() - .5) : Math.atan2(dy, dx) + (rnd.nextDouble() - .5) * 1.5;
            double v = 140 + rnd.nextDouble() * 120;
            push(it, Math.cos(a) * v, Math.sin(a) * v);
        }
    }

    void blast(double x, double y, double r) {
        for (It it : list) {
            double dx = it.x - x, dy = it.y - y, d = Math.hypot(dx, dy);
            if (d < r) {
                double a = Math.atan2(dy, dx) + (rnd.nextDouble() - .5) * 1.1, v = 420 * (1 - d / r) * .7 + 60;
                push(it, Math.cos(a) * v, Math.sin(a) * v);
                it.vz = 120 + rnd.nextDouble() * 90;
            }
        }
    }

    void draw(MapRenderer M) {
        for (It it : list) {
            if (!M.inViewW(it.x, it.y, 20) || !M.tileVisible((int) (it.x / 32), (int) (it.y / 32))) {
                continue;
            }
            BufferedImage im = spr(it.kind, it.v, it.rot);
            if (it.hop > 1.5) { // its shadow stays on the floor while it is in the air
                M.bA(.35);
                M.bR(it.x - 4, it.y + 2, 4, 1, "#000000");
                M.bA(1);
            }
            M.dS(im, Math.round(it.x / 2) * 2, Math.round((it.y - it.hop) / 2) * 2, .5, .5, 1, false);
        }
    }

    // ------------------------------------------------------------------ the pictures

    private static final Map<Integer, BufferedImage> SPR = new HashMap<>();
    /** wrapped sweets: {body, shine, wrapper} */
    private static final String[][] WRAP = {{"#e8334a", "#ffb0b8", "#ffe9ec"}, {"#f6b420", "#fff0a0", "#fff8dc"}, {"#3fbf5a", "#b8f0c0", "#eafff0"}, {"#3d8fe8", "#b0d8ff", "#e6f3ff"}, {"#b04ae0", "#e4b8ff", "#f6e8ff"},
        {"#ff7a1a", "#ffd0a0", "#fff0e0"}};

    static BufferedImage spr(int kind, int v, int rot) {
        return SPR.computeIfAbsent(kind * 1000 + v * 4 + rot, k -> {
            String[] rows;
            Map<Character, String> pal;
            String line = "#2a1408";
            if (kind == CANDY) {
                if (v < 6) { // a sweet in its wrapper, twisted shut at both ends
                    rows = new String[]{"w.bbb.w", "wwbsbww", "w.bbb.w"};
                    pal = XBarrel.pal("b", WRAP[v][0], "s", WRAP[v][1], "w", WRAP[v][2]);
                } else if (v < 8) { // candy corn
                    rows = new String[]{".w.", ".w.", "ooo", "ooo", "yyy"};
                    pal = XBarrel.pal("w", "#fff8ea", "o", v == 6 ? "#ff8a1e" : "#ff5a8a", "y", v == 6 ? "#ffd42a" : "#ffd0e0");
                } else if (v < 10) { // a lollipop
                    rows = new String[]{".pp.", "pwpp", "ppwp", ".pp.", ".s..", ".s.."};
                    pal = XBarrel.pal("p", v == 8 ? "#ff4a7a" : "#3ac8e0", "w", "#ffffff", "s", "#f4e8d0");
                } else { // a striped ball
                    rows = new String[]{".rr.", "rwrr", "rrwr", ".rr."};
                    pal = XBarrel.pal("r", v == 10 ? "#e8334a" : "#3fbf5a", "w", "#ffffff");
                }
            } else if (kind == BONE) {
                line = "#1a1208";
                pal = XBarrel.pal("b", "#efe6cc", "d", "#b8ab88", "k", "#1a1008");
                rows = BONES[v];
            } else {
                String[] cols = {"#8a2a2a", "#2a4a8a", "#3a6a32"};
                line = "#100808";
                rows = new String[]{"ccccccccp", "cccccccpp", "cccgggcpp", "cccccccpp", "ppppppppp"};
                pal = XBarrel.pal("c", cols[v % 3], "p", "#efe4c8", "g", "#e0c070");
            }
            for (int i = 0; i < rot; i++) {
                rows = turn(rows);
            }
            return XBarrel.rows(rows, pal, line);
        });
    }

    /** the pieces of a skeleton: skull, a long bone lying aslant, a long bone, a rib, a chip, the jaw, the rib cage */
    static final String[][] BONES = {
        {".bbbbb.", "bbbbbbb", "bkkbkkb", "bkkbkkb", "bbbkbbb", ".bbbbb.", ".bdbdb."},
        {"bb.....", "bbd....", ".db....", "...b...", "....bd.", "....dbb", ".....bb"},
        {"bb....bb", ".bbbbbb.", "bb....bb"},
        {"..bbb.", ".b...b", "b....."},
        {"bb.", ".bb"},
        {"b...b", "bdbdb", ".bbb."},
        {".bbbb.", "b.dd.b", ".bbbb.", "b.dd.b", ".bbbb.", "..bb.."}};

    /** the same picture a quarter turn clockwise */
    private static String[] turn(String[] r) {
        int h = r.length, w = 0;
        for (String s : r) {
            w = Math.max(w, s.length());
        }
        String[] o = new String[w];
        for (int x = 0; x < w; x++) {
            StringBuilder sb = new StringBuilder();
            for (int y = h - 1; y >= 0; y--) {
                sb.append(x < r[y].length() ? r[y].charAt(x) : '.');
            }
            o[x] = sb.toString();
        }
        return o;
    }
}
