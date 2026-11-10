package map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Paints the static part of each tile (floor, walls, pits, mid-room obstacles) into the art-pixel buffer.
 * 16x16 art pixels per tile. Animated details (flames, bubbles, kelp, lava) are drawn live by {@link MapRenderer}.
 */
final class TilePainter {
    private static final int K30 = Util.a("#000000", .3), K14 = Util.a("#000000", .14), K16 = Util.a("#000000", .16), K12 = Util.a("#000000", .12);
    private static final String[] BOOKC = {"#8a2a2a", "#2a4a8a", "#c9a55a", "#3a6a32", "#6a3a8a", "#a8602a", "#2a6a6a"};

    private final Level L;
    private final int li;
    private final Theme.Pal PP, PC;
    private Pix p;
    private int bx, by, gx0, gy0;
    private Map<Integer, double[]> pitNear;

    TilePainter(Level level) {
        L = level;
        li = level.li;
        PP = level.th.room;
        PC = level.th.corr;
    }

    private void PR(int ax, int ay, int w, int h, int c) {
        p.r(bx + ax, by + ay, w, h, c);
    }

    private void PR(int ax, int ay, int w, int h, String c) {
        p.r(bx + ax, by + ay, w, h, Util.c(c));
    }

    private static long H2(int a, int b) {
        return Util.hash(a, b);
    }

    private boolean isOp(int x, int y) {
        return L.isOpen(x, y);
    }

    private boolean faceW(int x, int y) {
        return L.tileAt(x, y) == Level.WALL && L.owner[L.idx(x, y)] != Level.INNER && isOp(x, y + 1);
    }

    /** Paint tile (x, y) with its top-left art pixel at (ox, oy) of the buffer. */
    void paint(Pix buf, int ox, int oy, int x, int y) {
        p = buf;
        bx = ox;
        by = oy;
        gx0 = x * 16;
        gy0 = y * 16;
        int k = L.idx(x, y), t = L.tiles[k];
        long h = H2(x, y);
        if (t == Level.FLOOR) {
            int o = L.owner[k];
            if (o >= 0) {
                floorRoom(x, y, h, L.rooms.get(o));
            } else {
                floorCorr(x, y, h);
            }
            if (!isOp(x, y - 1)) {
                PR(0, 0, 16, 3, K30);
                PR(0, 3, 16, 1, K14);
            }
            if (!isOp(x - 1, y)) {
                PR(0, 0, 2, 16, K16);
            }
            if (!isOp(x + 1, y)) {
                PR(14, 0, 2, 16, K12);
            }
            return;
        }
        if (t == Level.PIT) {
            pit(x, y, h);
            return;
        }
        if (t == Level.WALL && L.owner[k] == Level.INNER) {
            inner(x, y, h);
            return;
        }
        int W = L.W, n = L.tiles.length, below = k + W;
        int side = 0;
        if (t == Level.WALL) {
            side = fb(below);
            if (side == 0 && below < n && L.tiles[below] == Level.WALL) {
                side = fb(below + W);
            }
        } else if (below < n && L.tiles[below] == Level.WALL) {
            side = fb(below + W);
            if (side == 0 && below + W < n && L.tiles[below + W] == Level.WALL) {
                side = fb(below + 2 * W);
            }
        }
        Theme.Pal P;
        if (side == 1) {
            P = PC;
        } else if (side == 2) {
            P = PP;
        } else {
            boolean cw = t == Level.WALL ? L.cwall[k] == 1 : (below < n && L.tiles[below] == Level.WALL && L.cwall[below] == 1);
            P = cw ? PC : PP;
        }
        if (t == Level.WALL) {
            PR(0, 0, 16, 16, P.cap);
            if (h % 3 == 0) {
                PR(2 + (int) (h % 10), 3 + (int) ((h >>> 4) % 9), 3, 2, Util.mix(P.cap, 0xFFFFFFFF, .04));
            }
        }
        boolean up = faceW(x, y + 1) && !isOp(x, y);
        if (up) {
            upperFace(x, y, h, P);
        }
        if (t != Level.WALL) {
            if (!up && L.tileAt(x, y + 1) == Level.WALL && !isOp(x, y + 2)) {
                if (faceW(x + 1, y + 1) && !isOp(x + 1, y + 1) && isOp(x + 1, y + 2)) {
                    rimV(10, P, 2, 16);
                }
                if (faceW(x - 1, y + 1) && isOp(x - 1, y + 2)) {
                    rimV(0, P, 2, 16);
                }
            }
            return;
        }
        boolean S = isOp(x, y + 1), N = isOp(x, y - 1), E = isOp(x + 1, y), Wd = isOp(x - 1, y);
        if (S) {
            boolean ext = !N && L.owner[k - W] != Level.INNER && L.tileAt(x, y - 1) != Level.PIT;
            if (ext) {
                bricks(0, 16, P);
                faceDeco(x, y, 0, 16, P, h);
            } else {
                rimH(0, P);
                bricks(6, 16, P);
                faceDeco(x, y, 6, 16, P, h);
            }
            PR(0, 15, 16, 1, P.out);
        } else if (N) {
            rimH(0, P);
        }
        if (E) {
            rimV(10, P, 0, 16);
        }
        if (Wd) {
            rimV(0, P, 0, 16);
        }
        if (!N && !E && isOp(x + 1, y - 1)) {
            stone(10, 0, 6, 6, P, 0, 16);
        }
        if (!N && !Wd && isOp(x - 1, y - 1)) {
            stone(0, 0, 6, 6, P, 0, 16);
        }
        if (!S && !E && isOp(x + 1, y + 1)) {
            rimV(10, P, 0, 16);
        }
        if (!S && !Wd && isOp(x - 1, y + 1)) {
            rimV(0, P, 0, 16);
        }
    }

    private int fb(int q) {
        if (q < 0 || q >= L.tiles.length) {
            return 0;
        }
        return L.tiles[q] == Level.FLOOR ? (L.owner[q] == Level.CORRIDOR ? 1 : 2) : 0;
    }

    // ---------------------------------------------------------------- stones and bricks

    private void cl(int a, int b, int c, int d, int col, int y0, int y1) {
        int t = Math.max(b, y0), e = Math.min(b + d, y1);
        if (e > t) {
            PR(a, t, c, e - t, col);
        }
    }

    private void stone(int ax, int ay, int w, int h, Theme.Pal P, int y0, int y1) {
        cl(ax, ay, w, h, P.out, y0, y1);
        cl(ax, ay, w - 1, h - 1, P.rim, y0, y1);
        cl(ax + 1, ay, w - 3, 1, P.rh, y0, y1);
        cl(ax, ay + 1, 1, h - 3, P.rh, y0, y1);
        cl(ax + 1, ay + h - 2, w - 2, 1, P.rs, y0, y1);
        cl(ax + w - 2, ay + 1, 1, h - 2, P.rs, y0, y1);
        cl(ax, ay, 1, 1, P.out, y0, y1);
        cl(ax + w - 2, ay, 1, 1, P.out, y0, y1);
        cl(ax, ay + h - 2, 1, 1, P.out, y0, y1);
        cl(ax + w - 2, ay + h - 2, 1, 1, P.out, y0, y1);
    }

    private void rimH(int ay, Theme.Pal P) {
        stone(0, ay, 8, 6, P, 0, 16);
        stone(8, ay, 8, 6, P, 0, 16);
    }

    private void rimV(int ax, Theme.Pal P, int y0, int y1) {
        stone(ax, 0, 6, 8, P, y0, y1);
        stone(ax, 8, 6, 8, P, y0, y1);
    }

    private void bricks(int a0, int a1, Theme.Pal P) {
        for (int ry = Math.floorDiv(gy0 + a0, 8) * 8; ry < gy0 + a1; ry += 8) {
            int r0 = Math.max(ry, gy0 + a0) - gy0, r1 = Math.min(ry + 8, gy0 + a1) - gy0, top = ry - gy0, bot = top + 7, off = ((ry >> 3) & 1) == 1 ? 8 : 0;
            for (int bxx = Math.floorDiv(gx0 - off, 16) * 16 + off; bxx < gx0 + 16; bxx += 16) {
                int l = Math.max(bxx, gx0) - gx0, rr = Math.min(bxx + 16, gx0 + 16) - gx0;
                long hb = H2(bxx, ry);
                PR(l, r0, rr - l, r1 - r0, P.wf[(int) (hb % 3)]);
                if (top >= a0) {
                    PR(l, top, rr - l, 1, P.wm);
                }
                if (top + 1 >= a0 && top + 1 < a1) {
                    PR(l, top + 1, rr - l, 1, P.wh);
                }
                if (bot < a1 && bot >= a0) {
                    PR(l, bot, rr - l, 1, P.ws);
                }
                int ys = Math.max(r0, top + 1), ye = Math.min(r1, bot);
                if (bxx >= gx0) {
                    PR(bxx - gx0, r0, 1, r1 - r0, P.wm);
                    PR(bxx - gx0 + 1, ys + 1, 1, ye - ys - 1, P.wh);
                }
                if (bxx + 15 >= gx0 && bxx + 15 < gx0 + 16) {
                    PR(bxx + 15 - gx0, ys + 1, 1, ye - ys - 1, P.ws);
                }
                if (hb % 7 == 0) {
                    int cx = bxx - gx0 + 3 + (int) ((hb >>> 4) % 9), cy = top + 2;
                    for (int k = 0; k < 5; k++) {
                        if (cx >= l && cx < rr && cy >= r0 && cy < r1 && cy <= bot - 1) {
                            PR(cx, cy, 1, 1, P.wm);
                        }
                        cx += ((hb >>> (k + 6)) & 1) == 1 ? 1 : -1;
                        cy += k % 2 == 1 ? 1 : 0;
                        if (k == 2) {
                            cy++;
                        }
                    }
                }
                if (hb % 11 == 5 && top + 3 >= r0 && top + 3 < r1) {
                    PR(Math.max(l, bxx - gx0 + 5), top + 3, Math.min(3, rr - l), 2, P.ws);
                }
            }
        }
    }

    private static Theme.Pal brickPal(String[] wf, String wh, String wm, String ws) {
        Theme.Pal b = new Theme.Pal();
        b.wf = new int[]{Util.c(wf[0]), Util.c(wf[1]), Util.c(wf[2])};
        b.wh = Util.c(wh);
        b.wm = Util.c(wm);
        b.ws = Util.c(ws);
        return b;
    }

    /** Per-level decoration on a wall face: vines (L2), barnacles (L3), purple drips (L4), glowing cracks (L5). Torch posts. */
    private void faceDeco(int x, int fy, int a0, int a1, Theme.Pal P, long h) {
        int gy = gy0;
        if (L.tset.contains(L.idx(x, fy - 1)) || L.tset.contains(L.idx(x, fy))) {
            for (int r = a0; r < a1; r++) {
                int g = gy + r;
                PR(5, r, 6, 1, (g % 5 == 0) ? P.out : (g % 5 == 1 ? P.rh : P.rim));
                PR(5, r, 1, 1, P.rh);
                PR(10, r, 1, 1, P.rs);
            }
        }
        long hv = H2(x * 3 + 1, fy * 7);
        if (li == 1) {
            if (hv % 6 == 0) {
                int c = 2 + (int) (hv % 12), len = 8 + (int) ((hv >>> 5) % 16), st = (fy - 1) * 16 + 8;
                for (int r = a0; r < a1; r++) {
                    int g = gy + r - st;
                    if (g < 0 || g > len) {
                        continue;
                    }
                    int cc = c + ((((g >> 2) + hv) % 3 == 0) ? 1 : 0);
                    PR(cc, r, 1, 1, g % 3 == 0 ? "#3a7a2a" : "#2e6a24");
                    if (g % 3 == 1) {
                        PR(cc + (((g >> 1) % 2) == 1 ? 1 : -1), r, 1, 1, "#62a83e");
                    }
                }
            }
            if (h % 5 == 0) {
                int c = 1 + (int) (h % 12);
                for (int r : new int[]{a0, a0 + 1}) {
                    if (r >= a0 && r < a1) {
                        PR(c, r, 4, 1, "#4e8232");
                        PR(c + 1, r + 1, 2, 1, "#3a6a26");
                    }
                }
            }
        } else if (li == 2) {
            if (h % 9 == 1) {
                int bxx = 3 + (int) (h % 9), byy = a1 - 5;
                for (int[] d : new int[][]{{0, 0}, {2, 1}, {1, -2}, {4, 0}}) {
                    if (byy + d[1] >= a0 && byy + d[1] < a1) {
                        PR(bxx + d[0], byy + d[1], 2, 2, "#c8d4cc");
                        PR(bxx + d[0], byy + d[1], 1, 1, "#24424a");
                    }
                }
            }
            if (a1 == 16 && hv % 3 == 0) {
                for (int c = 0; c < 16; c++) {
                    if (H2(x * 16 + c, fy) % 3 == 0) {
                        PR(c, 14, 1, 2, "#1e5a4a");
                    }
                }
            }
        } else if (li == 3) {
            if (h % 8 == 2) {
                int c = 2 + (int) (h % 12), l = 3 + (int) ((h >>> 4) % 5);
                for (int r = a0; r < Math.min(a1, a0 + l); r++) {
                    PR(c, r, 1, 1, "#6a2a90");
                }
                if (a0 + l < a1) {
                    PR(c, a0 + l, 1, 1, "#c070ff");
                }
            }
        } else if (li == 4) {
            if (h % 7 == 0) {
                int c = 3 + (int) (h % 10), r = a0 + 1 + (int) ((h >>> 5) % 4);
                for (int k = 0; k < 6 && r < a1; k++) {
                    PR(c, r, 1, 1, k % 2 == 1 ? "#ffb040" : "#e8501a");
                    c += ((h >>> (k + 3)) & 1) == 1 ? 1 : -1;
                    r++;
                }
            }
        }
    }

    private void upperFace(int x, int y, long h, Theme.Pal P) {
        PR(0, 0, 16, 2, P.out);
        rimH(2, P);
        bricks(8, 16, P);
        faceDeco(x, y + 1, 8, 16, P, h);
    }

    // ---------------------------------------------------------------- floors

    private void bevel(int ax, int ay, int w, int h, Theme.Pal P, boolean mL, boolean mT) {
        if (mT) {
            PR(ax, ay, w, 1, P.fm);
        }
        if (mL) {
            PR(ax, ay, 1, h, P.fm);
        }
        PR(ax + (mL ? 1 : 0), ay + (mT ? 1 : 0), w - (mL ? 2 : 1), 1, P.fh);
        PR(ax + (mL ? 1 : 0), ay + (mT ? 1 : 0), 1, h - (mT ? 2 : 1), P.fh);
        PR(ax + 1, ay + h - 1, w - 1, 1, P.fs);
        PR(ax + w - 1, ay + 1, 1, h - 1, P.fs);
    }

    private void floorBase(int x, int y, long h, Theme.Pal P, String style, Room r) {
        int b = P.fl[h % 8 < 5 ? 0 : h % 8 < 7 ? 1 : 2];
        PR(0, 0, 16, 16, b);
        if (style.equals("brick") || style.equals("corrH") || style.equals("corrV")) {
            boolean vert = style.equals("corrV");
            for (int i = 0; i < 2; i++) {
                int o = ((((vert ? x : y) * 2 + i) & 1) == 1) ? 8 : 0;
                if (vert) {
                    PR(i * 8, 0, 1, 16, P.fm);
                    PR(i * 8 + 1, 0, 1, 16, P.fh);
                    PR(i * 8 + 7, 0, 1, 16, P.fs);
                    PR(i * 8, o, 8, 1, P.fm);
                    PR(i * 8 + 1, o + 1, 6, 1, P.fh);
                } else {
                    PR(0, i * 8, 16, 1, P.fm);
                    PR(0, i * 8 + 1, 16, 1, P.fh);
                    PR(0, i * 8 + 7, 16, 1, P.fs);
                    PR(o, i * 8, 1, 8, P.fm);
                    PR(o + 1, i * 8 + 1, 1, 6, P.fh);
                }
                if (H2(x * 2 + i, y) % 5 == 0) {
                    PR(vert ? i * 8 + 2 : (o + 3) % 16, vert ? (o + 3) % 16 : i * 8 + 2, 4, 4, P.fs);
                }
            }
        } else if (style.equals("slab")) {
            boolean ex = ((x - r.x0) & 1) == 1, ey = ((y - r.y0) & 1) == 1;
            if (!ey) {
                PR(0, 0, 16, 1, P.fm);
            }
            if (!ex) {
                PR(0, 0, 1, 16, P.fm);
            }
            if (!ey) {
                PR(ex ? 0 : 1, 1, 16, 1, P.fh);
            }
            if (!ex) {
                PR(1, ey ? 0 : 1, 1, 16, P.fh);
            }
            if (ey) {
                PR(0, 15, 16, 1, P.fs);
            }
            if (ex) {
                PR(15, 0, 1, 16, P.fs);
            }
        } else {
            if (h % 5 == 0) {
                for (int[] q : new int[][]{{0, 0}, {8, 0}, {0, 8}, {8, 8}}) {
                    if (H2(x * 2 + q[0], y * 2 + q[1]) % 3 == 0) {
                        PR(q[0], q[1], 8, 8, P.fl[2]);
                    }
                    bevel(q[0], q[1], 8, 8, P, true, true);
                }
            } else {
                bevel(0, 0, 16, 16, P, true, true);
            }
        }
        PR(2 + (int) (h % 12), 3 + (int) ((h >>> 4) % 11), 1, 1, P.fs);
        PR(3 + (int) ((h >>> 8) % 11), 2 + (int) ((h >>> 12) % 12), 1, 1, P.fh);
        if (h % 13 == 0) {
            int cx = 2 + (int) ((h >>> 3) % 8), cy = 2 + (int) ((h >>> 7) % 6);
            for (int k = 0; k < 7; k++) {
                PR(cx, cy, 1, 1, P.fm);
                cx += 1;
                cy += ((h >>> (k + 9)) & 1) == 1 ? 1 : 0;
                if (cx > 14 || cy > 14) {
                    break;
                }
            }
        }
    }

    private void floorRoom(int x, int y, long h, Room r) {
        Theme.Pal P = PP;
        String st = r.fs.equals("mosaic") ? "tile" : r.fs;
        floorBase(x, y, h, P, st, r);
        if (r.fs.equals("mosaic")) {
            int b = (Math.abs(x - r.x0 - (r.w >> 1)) + Math.abs(y - r.y0 - (r.h >> 1))) % 5;
            if (b == 0 && ((x + y) & 1) == 0) {
                PR(4, 4, 8, 8, Util.mix(P.fl[0], L.th.light, .18));
                PR(6, 6, 4, 4, Util.mix(P.fl[0], L.th.light, .3));
                PR(4, 4, 8, 1, P.fh);
            }
        }
        int[] rg = r.rug;
        if (rg != null && x >= rg[0] && x <= rg[2] && y >= rg[1] && y <= rg[3]) {
            PR(0, 0, 16, 16, P.rug);
            int tr = Util.mix(P.trim, 0xFF000000, .25);
            if (x == rg[0]) {
                PR(1, 0, 1, 16, tr);
            }
            if (x == rg[2]) {
                PR(14, 0, 1, 16, tr);
            }
            if (y == rg[1]) {
                PR(0, 1, 16, 1, tr);
            }
            if (y == rg[3]) {
                PR(0, 14, 16, 1, tr);
            }
            if (((x - rg[0]) + (y - rg[1])) % 2 == 0) {
                PR(7, 4, 2, 1, tr);
                PR(5, 6, 6, 1, tr);
                PR(4, 7, 8, 2, tr);
                PR(5, 9, 6, 1, tr);
                PR(7, 11, 2, 1, tr);
            } else {
                PR(7, 7, 2, 2, Util.mix(P.rug, 0xFFFFFFFF, .12));
            }
        }
        if (li == 1) {
            if (h % 5 == 0) {
                PR(0, 0, 2, 1, "#4a7a30");
                PR(0, 1, 1, 1, "#3a6a26");
                if (h % 10 == 0) {
                    PR(1, 0, 1, 1, "#7ab84a");
                }
            }
            if (h % 9 == 1) {
                int c = 3 + (int) (h % 8), d = 3 + (int) ((h >>> 4) % 8);
                for (int[] q : new int[][]{{0, 0}, {1, 0}, {0, 1}, {2, 1}, {1, 2}}) {
                    PR(c + q[0], d + q[1], 1, 1, "#3a5a2c");
                }
            }
        }
        if (li == 4) {
            if (h % 5 == 0) {
                int cx = 1 + (int) ((h >>> 3) % 6), cy = 1 + (int) ((h >>> 6) % 5);
                for (int k = 0; k < 11; k++) {
                    PR(cx, cy, 1, 1, "#120606");
                    if (k % 3 == 2) {
                        PR(cx + 1, cy, 1, 1, "#120606");
                    }
                    cx += 1;
                    cy += ((h >>> (k + 5)) & 1) == 1 ? 1 : 0;
                    if (cx > 15 || cy > 15) {
                        break;
                    }
                }
            }
            if (h % 17 == 3) {
                int cx = 4 + (int) (h % 8), cy = 4 + (int) ((h >>> 4) % 8);
                PR(cx, cy, 3, 1, "#ff6a1a");
                PR(cx + 1, cy + 1, 2, 1, "#c83a10");
                PR(cx + 1, cy, 1, 1, "#ffc040");
            }
        }
        if (li == 3 && h % 11 == 2) {
            PR(5 + (int) (h % 6), 6 + (int) ((h >>> 4) % 6), 3, 2, "#4a2a5e");
        }
    }

    private void floorCorr(int x, int y, long h) {
        int k = L.idx(x, y);
        boolean hz = L.laneH[k] == 1;
        int ln = L.lane[k];
        floorBase(x, y, h, PC, hz ? "corrH" : "corrV", null);
        if (li == 0 && ln == 2) { // red carpet down the middle of the corridor
            PR(0, 0, 16, 16, "#4a1418");
            int g = Util.c("#a8802e"), d = Util.c("#2e0a0c");
            if (hz) {
                PR(0, 0, 16, 1, d);
                PR(0, 1, 16, 1, g);
                PR(0, 14, 16, 1, g);
                PR(0, 15, 16, 1, d);
                if ((x & 1) == 0) {
                    PR(7, 5, 2, 1, g);
                    PR(6, 6, 4, 4, "#6a1c20");
                    PR(7, 7, 2, 2, g);
                    PR(7, 10, 2, 1, g);
                }
            } else {
                PR(0, 0, 1, 16, d);
                PR(1, 0, 1, 16, g);
                PR(14, 0, 1, 16, g);
                PR(15, 0, 1, 16, d);
                if ((y & 1) == 0) {
                    PR(5, 7, 1, 2, g);
                    PR(6, 6, 4, 4, "#6a1c20");
                    PR(7, 7, 2, 2, g);
                    PR(10, 7, 1, 2, g);
                }
            }
        }
        if (li == 2 && ln == 2) { // a shallow water channel
            String[] W2 = {"#5a6a74", "#1a2a36", "#0c2c48", "#0f3a5e", "#12466e", "#165280", "#1a5a8a", "#2a4050"};
            int[] prof = {0, 1, 2, 3, 3, 4, 4, 5, 5, 5, 4, 4, 6, 7, 1, 0};
            for (int i = 0; i < 16; i++) {
                String col = W2[prof[i]];
                if (hz) {
                    PR(0, i, 16, 1, col);
                } else {
                    PR(i, 0, 1, 16, col);
                }
            }
            for (int i = 0; i < 3; i++) {
                long hb = H2(x * 7 + i, y * 3);
                int a = (int) (hb % 14), b = 5 + (int) ((hb >>> 5) % 6);
                if (hz) {
                    PR(a, b, 2, 1, "#0c3456");
                } else {
                    PR(b, a, 1, 2, "#0c3456");
                }
            }
        }
    }

    private void floorUnder(int x, int y, long h) {
        int o = L.owner[L.idx(x, y)];
        if (o >= 0) {
            floorRoom(x, y, h, L.rooms.get(o));
        } else {
            floorCorr(x, y, h);
        }
    }

    // ---------------------------------------------------------------- pits (water, poison, lava)

    private boolean notPit(int x, int y) {
        return L.tileAt(x, y) != Level.PIT;
    }

    /** Distance (art px) from a point of this tile to the bank, with rounded corners. */
    private double bank(int x, int y, double px, double py) {
        boolean up = notPit(x, y - 1), dn = notPit(x, y + 1), lf = notPit(x - 1, y), rt = notPit(x + 1, y);
        double d = 99, Rc = 10;
        if (lf) {
            d = Math.min(d, px);
        }
        if (rt) {
            d = Math.min(d, 16 - px);
        }
        if (up) {
            d = Math.min(d, py);
        }
        if (dn) {
            d = Math.min(d, 16 - py);
        }
        if (up && lf && px < Rc && py < Rc) {
            d = Math.min(d, Rc - Math.hypot(Rc - px, Rc - py));
        }
        if (up && rt && 16 - px < Rc && py < Rc) {
            d = Math.min(d, Rc - Math.hypot(Rc - 16 + px, Rc - py));
        }
        if (dn && lf && px < Rc && 16 - py < Rc) {
            d = Math.min(d, Rc - Math.hypot(Rc - px, Rc - 16 + py));
        }
        if (dn && rt && 16 - px < Rc && 16 - py < Rc) {
            d = Math.min(d, Rc - Math.hypot(Rc - 16 + px, Rc - 16 + py));
        }
        if (!up && !lf && notPit(x - 1, y - 1)) {
            d = Math.min(d, Math.hypot(px, py) - 1);
        }
        if (!up && !rt && notPit(x + 1, y - 1)) {
            d = Math.min(d, Math.hypot(16 - px, py) - 1);
        }
        if (!dn && !lf && notPit(x - 1, y + 1)) {
            d = Math.min(d, Math.hypot(px, 16 - py) - 1);
        }
        if (!dn && !rt && notPit(x + 1, y + 1)) {
            d = Math.min(d, Math.hypot(16 - px, 16 - py) - 1);
        }
        return d;
    }

    private void pit(int x, int y, long h) {
        if (li == 1) {
            swamp(x, y, h);
            return;
        }
        if (li == 2) {
            seaHole(x, y, h);
            return;
        }
        boolean up = notPit(x, y - 1), dn = notPit(x, y + 1), lf = notPit(x - 1, y), rt = notPit(x + 1, y);
        if (li == 0) {
            PR(0, 0, 16, 16, "#07050a");
        } else if (li == 3) { // poison
            PR(0, 0, 16, 16, "#5a1a90");
            PR(2, 2, 12, 12, "#6e22aa");
            if (h % 3 == 0) {
                PR(3 + (int) (h % 8), 4 + (int) ((h >>> 4) % 7), 3, 2, "#8a34c8");
            }
            if (up) {
                PR(0, 0, 16, 2, "#3a0e5e");
            }
        } else { // lava
            PR(0, 0, 16, 16, "#c63a12");
            for (int i = 0; i < 3; i++) {
                int c = (int) ((h >>> (i * 5)) % 12), d = (int) ((h >>> (i * 5 + 3)) % 12);
                PR(c, d, 4, 3, "#ee6a1e");
                PR(c + 1, d + 1, 2, 1, "#ffb030");
            }
        }
        String[] E = li == 0 ? null : li == 3 ? new String[]{"#3a2a44", "#241830"} : new String[]{"#3a1208", "#6a200c"};
        if (E != null) {
            if (up) {
                PR(0, 0, 16, 1, E[1]);
                PR(0, 1, 16, 1, E[0]);
            }
            if (dn) {
                PR(0, 14, 16, 1, E[0]);
                PR(0, 15, 16, 1, E[1]);
            }
            if (lf) {
                PR(0, 0, 1, 16, E[1]);
                PR(1, 0, 1, 16, E[0]);
            }
            if (rt) {
                PR(14, 0, 1, 16, E[0]);
                PR(15, 0, 1, 16, E[1]);
            }
        }
    }

    /** Level 2: murky swamp water with soft rounded muddy banks, algae and reeds. */
    private void swamp(int x, int y, long h) {
        String[] M = {"#3a2e1a", "#4a3a22", "#2e2414"};
        boolean up = notPit(x, y - 1), dn = notPit(x, y + 1), lf = notPit(x - 1, y), rt = notPit(x + 1, y);
        floorUnder(x, y, h);
        for (int j = 0; j < 16; j++) {
            for (int i = 0; i < 16; i++) {
                int gx = x * 16 + i, gy = y * 16 + j;
                double d = bank(x, y, i + .5, j + .5);
                double b = 3 + 4.2 * ((Util.vn(gx, gy, 7, 3) + 1) / 2);
                String c;
                if (d < b) {
                    if (d > b - 1.1) {
                        c = "#16180c";
                    } else if (d > b - 2.3) {
                        c = M[(int) (H2(gx >> 1, gy) % 3)];
                    } else if (H2(gx, gy + 3) % 9 == 0) {
                        c = H2(gx + 1, gy) % 2 == 1 ? "#3a5a24" : "#2e4a1e";
                    } else {
                        continue;
                    }
                } else {
                    long n = H2(gx >> 1, gy >> 1) % 16, sc = H2((gx >> 2) + 7, (gy >> 2) + 3) % 11;
                    double v = (Util.vn(gx, gy, 9, 5) + 1) / 2;
                    c = n < 5 ? "#22361a" : n < 11 ? "#263c1c" : "#2a421e";
                    if (v > .62) {
                        c = v > .73 ? "#4a6c2a" : "#36521f";
                    }
                    if (v > .62 && sc == 0) {
                        c = "#6a8c38";
                    }
                    if (n == 15 && v < .5) {
                        c = "#18280f";
                    }
                    if (d > b + 6 && v < .6) {
                        c = "#1c2e16";
                    }
                }
                PR(i, j, 1, 1, c);
            }
        }
        if (!up && !dn && !lf && !rt && h % 5 == 0) { // lily pad
            int c = 3 + (int) ((h >>> 4) % 8), d = 4 + (int) ((h >>> 8) % 7);
            PR(c, d, 5, 3, "#3a6a2a");
            PR(c + 1, d - 1, 3, 1, "#3a6a2a");
            PR(c + 2, d + 1, 1, 1, "#1a2a14");
            PR(c + 1, d, 1, 1, "#5a9040");
            if (h % 15 == 0) {
                PR(c + 3, d - 1, 2, 2, "#e8d0e0");
            }
        }
        if ((up || lf || rt) && h % 3 == 0) { // reeds and cattails along the bank
            int bxx = up ? 3 + (int) (h % 10) : (lf ? 2 : 13), byy = up ? 3 : 5 + (int) (h % 8);
            for (int k = 0; k < 3; k++) {
                int xx = bxx + k * 2 - 2, hh = 5 + (int) ((h >>> (k * 3)) % 4);
                for (int r = 0; r < hh; r++) {
                    PR(xx, byy - r, 1, 1, r % 3 != 0 ? "#5a7a2a" : "#6a8a3a");
                }
                if (k == 1) {
                    PR(xx, byy - hh - 1, 1, 2, "#5a3a1e");
                    PR(xx, byy - hh - 2, 1, 1, "#7a5a2e");
                }
            }
        }
    }

    /** Level 3: deep sinkholes, each group swirling around its whirlpool centres. */
    double[] pitCentre(int k) {
        if (pitNear == null) {
            pitNear = new HashMap<>();
            int W = L.W;
            boolean[] seen = new boolean[L.tiles.length];
            for (int s = 0; s < L.tiles.length; s++) {
                if (seen[s] || L.tiles[s] != Level.PIT) {
                    continue;
                }
                List<Integer> gl = new ArrayList<>(), q = new ArrayList<>();
                q.add(s);
                seen[s] = true;
                while (!q.isEmpty()) {
                    int m = q.remove(q.size() - 1);
                    gl.add(m);
                    for (int d : new int[]{1, -1, W, -W}) {
                        int n = m + d;
                        if (n >= 0 && n < seen.length && !seen[n] && L.tiles[n] == Level.PIT) {
                            seen[n] = true;
                            q.add(n);
                        }
                    }
                }
                int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
                for (int m : gl) {
                    x0 = Math.min(x0, m % W);
                    y0 = Math.min(y0, m / W);
                    x1 = Math.max(x1, m % W);
                    y1 = Math.max(y1, m / W);
                }
                boolean hz = x1 - x0 >= y1 - y0;
                int len = hz ? x1 - x0 + 1 : y1 - y0 + 1, n = Math.max(1, (int) Math.round(len / 5.0));
                List<double[]> cs = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    double a = (i + .5) / n, tx = hz ? x0 + a * (x1 - x0 + 1) : (x0 + x1 + 1) / 2.0, ty = hz ? (y0 + y1 + 1) / 2.0 : y0 + a * (y1 - y0 + 1);
                    int best = gl.get(0);
                    double bd = 1e9;
                    for (int m : gl) {
                        double d = Math.hypot((m % W) + .5 - tx, (m / W) + .5 - ty);
                        if (d < bd) {
                            bd = d;
                            best = m;
                        }
                    }
                    cs.add(new double[]{(best % W) * 16 + 8, (best / W) * 16 + 8, i % 2 == 1 ? -1 : 1});
                }
                for (int m : gl) {
                    double[] bi = cs.get(0);
                    double bd = 1e9;
                    for (double[] c : cs) {
                        double d = Math.hypot((m % W) * 16 + 8 - c[0], (m / W) * 16 + 8 - c[1]);
                        if (d < bd) {
                            bd = d;
                            bi = c;
                        }
                    }
                    pitNear.put(m, bi);
                }
            }
        }
        return pitNear.get(k);
    }

    private void seaHole(int x, int y, long h) {
        double[] C = pitCentre(L.idx(x, y));
        floorUnder(x, y, h);
        for (int j = 0; j < 16; j++) {
            for (int i = 0; i < 16; i++) {
                int gx = x * 16 + i, gy = y * 16 + j;
                double d = bank(x, y, i + .5, j + .5), b = 2 + 2.6 * ((Util.vn(gx, gy, 7, 11) + 1) / 2);
                String c;
                if (d < b) {
                    if (d > b - 1.1) {
                        c = "#0a1a28";
                    } else if (d > b - 2.3) {
                        c = H2(gx, gy >> 1) % 3 != 0 ? "#34485a" : "#46606e";
                    } else if (H2(gx, gy + 5) % 11 == 0) {
                        c = "#5a7280";
                    } else {
                        continue;
                    }
                } else {
                    double dp = d - b, dx = gx + .5 - C[0], dy = gy + .5 - C[1], rr = Math.hypot(dx, dy), th = Math.atan2(dy, dx) * C[2], sw = Math.sin(th * 2 - rr * .34);
                    c = dp < 1.2 ? (H2(gx, gy) % 4 != 0 ? "#4aa0d0" : "#c8ecff") : dp < 3 ? "#2a78b0" : dp < 6 ? "#1a5288" : "#0e3a68";
                    if (dp >= 3 && sw > .72) {
                        c = dp < 6 ? "#2a6aa4" : "#1a4e84";
                    }
                    if (dp >= 3 && sw < -.85) {
                        c = "#0a2a52";
                    }
                    if (rr < 9 && dp > 2) {
                        c = rr < 4 ? "#020a16" : rr < 6.5 ? "#041228" : (sw > .3 ? "#0e3460" : "#08203e");
                    }
                }
                PR(i, j, 1, 1, c);
            }
        }
    }

    // ---------------------------------------------------------------- mid-room obstacles

    private int shelfF3(int x, int y) {
        return isOp(x, y - 1) ? 5 : L.inner(x, y - 1) ? 1 : 3;
    }

    private void inner(int x, int y, long h) {
        boolean S = isOp(x, y + 1), N = isOp(x, y - 1), E = isOp(x + 1, y), Wd = isOp(x - 1, y);
        int fr = S ? (N ? 6 : 0) : 16;
        if (li == 3 && L.sol.contains(L.idx(x, y))) { // amethyst monolith or shelf + cauldron, drawn per cluster
            PR(0, 0, 16, 16, "#120c18");
            return;
        }
        if (li != 3) { // drawn per cluster (Clusters)
            PR(0, 0, 16, 16, new String[]{"#2a180a", "#0e1810", "#06121a", "", "#1a0e0c"}[li]);
            return;
        }
        if (li == 0) { // wooden wall
            String top = "#6a4626", seam = "#3e2614", grain = "#7a5230", hi = "#9a6a3a", f1 = "#5a381c", f2 = "#4e3018", fseam = "#2a180a", band = "#3a3a40", riv = "#8a8a90", out = "#1a0e06";
            PR(0, 0, 16, fr, top);
            for (int r = 3; r < fr; r += 4) {
                PR(0, r, 16, 1, seam);
            }
            if (h % 2 == 0) {
                PR(3 + (int) (h % 9), 1, 4, 1, grain);
            }
            if (N) {
                PR(0, 0, 16, 1, hi);
            }
            if (S) {
                for (int c = 0; c < 16; c += 4) {
                    PR(c, fr, 4, 16 - fr, (((c >> 2) + x) % 2) == 1 ? f1 : f2);
                    PR(c, fr, 1, 16 - fr, fseam);
                }
                PR(0, fr, 16, 1, hi);
                int b1 = fr + 3;
                if (b1 < 15) {
                    PR(0, b1, 16, 1, band);
                    PR(3, b1, 1, 1, riv);
                    PR(11, b1, 1, 1, riv);
                }
                PR(0, 15, 16, 1, out);
            }
            if (E) {
                PR(15, 0, 1, 16, out);
            }
            if (Wd) {
                PR(0, 0, 1, 16, Util.mix(Util.c(hi), 0xFF000000, .2));
            }
        } else if (li == 1) { // mossy stone with grass
            String[] s = {"#6a7668", "#5e6a5c", "#727e70"};
            String hi = "#8c9888", dk = "#3a443a", out = "#0e140c";
            String[] m = {"#4e8232", "#6aa23e", "#3a6a26"};
            for (int i = 0; i < 4; i++) {
                for (int j = 0; j < 3; j++) {
                    int ax = i * 4 + ((j & 1) == 1 ? 2 : 0) - 2, ay = j * 6;
                    long hb = H2(x * 5 + i, y * 3 + j);
                    PR(Math.max(0, ax), ay, Math.min(4, 16 - Math.max(0, ax)), 5, s[(int) (hb % 3)]);
                    PR(Math.max(0, ax), ay + 5, 4, 1, dk);
                    if (ax >= 0) {
                        PR(ax, ay, 1, 5, dk);
                    }
                    PR(Math.max(0, ax + 1), ay, 2, 1, hi);
                }
            }
            if (S) {
                PR(0, fr, 16, 16 - fr, s[1]);
                bricks(fr, 16, brickPal(s, hi, dk, "#4a564a"));
                for (int c = 0; c < 16; c++) {
                    int l = (int) (H2(x * 16 + c, y) % 5);
                    for (int r = 0; r < l; r++) {
                        PR(c, fr + r, 1, 1, r == l - 1 ? "#3a6a26" : m[(c + r) % 2]);
                    }
                }
                PR(0, 15, 16, 1, out);
            }
            int mt = S && !N ? 16 : fr;
            for (int c = 0; c < 16; c++) {
                int l = 2 + (int) (H2(c + x * 16, y * 9) % 4);
                for (int r = 0; r < Math.min(l, mt); r++) {
                    PR(c, r, 1, 1, m[(c * 3 + r + y) % 3]);
                }
            }
            if (h % 2 == 0) {
                for (int r = 0; r < Math.min(fr, 16); r += 3) {
                    int c = (int) ((h >>> r) % 14);
                    PR(c, r, 2, 1, m[1]);
                }
            }
            if (N) { // grass tufts on top
                int c = 3 + (int) (h % 9);
                for (int k = 0; k < 4; k++) {
                    PR(c + k * 2 - 2, -1 - (k % 2), 1, 2 + (k % 2), k % 2 == 1 ? "#7ab84a" : "#4e8232");
                }
            }
            if (E) {
                PR(15, 0, 1, 16, out);
            }
            if (Wd) {
                PR(0, 0, 1, 16, out);
            }
        } else if (li == 2) { // seaweed bed (the tall blades are drawn live)
            PR(0, 0, 16, 16, "#173a3e");
            for (int i = 0; i < 5; i++) {
                long hb = H2(x * 7 + i, y);
                PR((int) (hb % 14), (int) ((hb >>> 4) % 14), 3, 2, i % 2 == 1 ? "#2a4a50" : "#0e2428");
            }
            if (h % 3 == 0) {
                PR(4 + (int) (h % 6), 12, 4, 2, "#5a6a5a");
            }
            if (S) {
                PR(0, 15, 16, 1, "#08181c");
            }
        } else if (li == 3) { // bookshelf: every block shows a shelf front full of books
            String top = "#4a2e18", plank = "#5a3a20", hi = "#7a5030", frame = "#3a2212", back = "#1e120a", board = "#7a5030", out = "#0e0804";
            int f3 = shelfF3(x, y);
            PR(0, 0, 16, f3, top);
            PR(0, 2, 16, 1, plank);
            if (N) {
                PR(0, 0, 16, 1, hi);
            }
            PR(0, f3, 16, 16 - f3, back);
            PR(0, f3, 16, 1, board);
            int mid = f3 + (16 - f3) / 2;
            PR(0, mid, 16, 1, board);
            PR(0, mid + 1, 16, 1, frame);
            PR(0, 15, 16, 1, frame);
            PR(15, f3, 1, 16 - f3, frame);
            PR(0, f3, 1, 16 - f3, frame);
            int k = L.idx(x, y);
            for (int row = 0; row < 2; row++) {
                int a = row == 1 ? mid + 2 : f3 + 1, b = row == 1 ? 15 : mid, c = 1, i = 0;
                while (c < 15) {
                    long hb = H2(k * 9 + i, a + row * 31);
                    int bw = 2 + (int) (hb & 1);
                    if (c + bw > 15) {
                        bw = 15 - c;
                    }
                    int bh = Math.max(2, b - a - (int) ((hb >>> 2) % 2));
                    int col = Util.c(BOOKC[(int) ((hb >>> 4) % 7)]);
                    PR(c, b - bh, bw, bh, col);
                    PR(c, b - bh, 1, bh, Util.mix(col, 0xFFFFFFFF, .25));
                    if (bh > 3) {
                        PR(c, b - bh + 1, bw, 1, "#e0c070");
                    }
                    c += bw;
                    i++;
                }
            }
            if (S) {
                PR(0, 15, 16, 1, out);
            }
            if (E) {
                PR(15, 0, 1, f3, out);
            }
            if (Wd) {
                PR(0, 0, 1, f3, hi);
            }
        } else { // dark stone with lava channels (the flowing lava is drawn live)
            String[] s = {"#4e3e3a", "#584642", "#463632"};
            String hi = "#6e5a52", m = "#221816", dk = "#2e2220", out = "#0c0606";
            PR(0, 0, 16, fr, s[1]);
            for (int r = 0; r < fr; r += 5) {
                int o = (((r / 5) + y) & 1) == 1 ? 4 : 0;
                PR(0, r, 16, 1, m);
                for (int c = o; c < 16; c += 8) {
                    PR(c, r, 1, 5, m);
                }
                PR(o + 1, r + 1, 3, 1, hi);
            }
            if (S) {
                bricks(fr, 16, brickPal(s, hi, m, dk));
                PR(0, 15, 16, 1, out);
            }
            if (h % 3 != 2) {
                PR(3 + (int) (h % 9), 0, 2, 16, "#2a0e08");
            }
            if (E) {
                PR(15, 0, 1, 16, out);
            }
            if (Wd) {
                PR(0, 0, 1, 16, hi);
            }
        }
    }
}
