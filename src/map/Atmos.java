package map;

/**
 * Things drifting in the air all over the level, so the whole screen is alive (never a colour filter, just particles):
 * level 1 autumn leaves and golden dust, level 2 green leaves and pollen, level 3 tiny rising bubbles and sea sparkles,
 * level 4 glowing poison spores, level 5 falling ash and rising embers.
 * There is no state: every 96-unit cell of the map owns a few particles whose paths are worked out from the time,
 * so they move smoothly, scroll with the world and cost nothing when off screen. They fade in and out at the ends of
 * their path, and only show in the area the player can see.
 */
final class Atmos {
    private static final int C = 96;

    private Atmos() {
    }

    private static double h01(long h, int sh) {
        return ((h >>> sh) & 1023) / 1023.0;
    }

    static void draw(MapRenderer M, Level L, double camX, double camY, double vwMap, double vhMap, double time) {
        int li = L.li;
        int cx0 = (int) Math.floor(camX / C) - 1, cy0 = (int) Math.floor(camY / C) - 1;
        int cx1 = (int) Math.floor((camX + vwMap) / C) + 1, cy1 = (int) Math.floor((camY + vhMap) / C) + 1;
        for (int cy = cy0; cy <= cy1; cy++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (int n = 0; n < 2; n++) {
                    long h = Util.hash(cx * 7 + n * 131 + li * 17, cy * 13 + n * 71);
                    boolean fall = n == 0; // particle 0 of a cell falls (leaves, ash) or rises (bubbles, spores, embers); 1 is a mote
                    if (h01(h, 0) > thr(li, n)) {
                        continue;
                    }
                    double ph = h01(h, 10), ox = h01(h, 20) * C, sp = .7 + .6 * h01(h, 5);
                    double x, y, u;
                    if (fall && li != 2 && li != 3) { // leaves and ash drift down with a sway
                        double per = C / (18 * sp);
                        u = ((time / per + ph) % 1);
                        y = cy * C + u * C;
                        x = cx * C + ox + Math.sin(time * 1.3 * sp + ph * 9) * 14 + u * 20;
                    } else { // bubbles, spores, embers and motes float up
                        double per = C / ((fall ? 16 : 6) * sp);
                        u = ((time / per + ph) % 1);
                        y = cy * C + C - u * C;
                        x = cx * C + ox + Math.sin(time * (fall ? 1.7 : .6) * sp + ph * 7) * (fall ? 6 : 10);
                    }
                    if (!M.inViewW(x, y, 8)) {
                        continue;
                    }
                    int tx = (int) Math.floor(x / 32), ty = (int) Math.floor(y / 32);
                    if (tx < 0 || ty < 0 || tx >= L.W || ty >= L.H || L.tiles[L.idx(tx, ty)] == Level.VOID || !M.tileVisible(tx, ty)) {
                        continue;
                    }
                    double a = Math.sin(u * Math.PI);
                    a = Math.min(1, a * 1.6);
                    if (fall) {
                        drawFall(M, li, x, y, a, time, ph, sp);
                    } else {
                        drawMote(M, li, x, y, a, time, ph);
                    }
                }
            }
        }
        M.bA(1);
    }

    /** how many cells have a particle of this kind */
    private static double thr(int li, int n) {
        return n == 0 ? (li == 2 || li == 3 ? .55 : .45) : .7;
    }

    private static final String[][] LEAF = {{"#c8642a", "#8a4a20", "#e0a040"}, {"#4a8a3a", "#2e5a24", "#8ac850"}};

    private static void drawFall(MapRenderer M, int li, double x, double y, double a, double time, double ph, double sp) {
        if (li == 0 || li == 1) { // a leaf tumbling: its shape turns over as it falls
            String[] c = LEAF[li];
            int k = (int) Math.floor(time * 5 * sp + ph * 11) % 4;
            String m = c[(int) (ph * 3) % 3];
            M.bA(a);
            if (k == 0) {
                M.hRa(x - 3, y, 5, 2, m, 1);
                M.hRa(x - 1, y + 2, 3, 1, c[1], 1);
                M.hRa(x - 3, y, 1, 1, c[2], 1);
            } else if (k == 1 || k == 3) {
                M.hRa(x - 1, y - 2, 2, 4, m, 1);
                M.hRa(x + 1, y - 1, 1, 2, c[1], 1);
            } else {
                M.hRa(x - 3, y, 5, 1, c[1], 1);
                M.hRa(x - 2, y - 1, 3, 1, m, 1);
            }
        } else if (li == 4) { // ash flake
            M.bA(a * .55);
            M.hRa(x - 1, y, 2, (int) (time * 3 + ph * 5) % 2 + 1, ph < .5 ? "#7a7070" : "#9a9090", 1);
        } else if (li == 2) { // a little bubble rising
            M.bA(a * .55);
            M.hRa(x - 1, y - 2, 2, 1, "#bdeefa", 1);
            M.hRa(x - 2, y - 1, 1, 2, "#76c8e2", 1);
            M.hRa(x + 1, y - 1, 1, 2, "#76c8e2", 1);
            M.hRa(x - 1, y + 1, 2, 1, "#3b98bf", 1);
        } else { // a glowing poison spore
            double tw = .6 + .4 * Math.sin(time * 4 + ph * 20);
            M.bA(a * tw);
            M.hRa(x - 1, y - 1, 2, 2, "#d8a8ff", 1);
            M.bA(a * tw * .45);
            M.hRa(x - 2, y - 2, 4, 4, "#b060ff", 1);
        }
    }

    private static void drawMote(MapRenderer M, int li, double x, double y, double a, double time, double ph) {
        double tw = .5 + .5 * Math.sin(time * 3 + ph * 30);
        String c;
        switch (li) {
            case 0: c = "#f0d890"; break;
            case 1: c = "#e8f0a0"; break;
            case 2: c = "#dff8ff"; break;
            case 3: c = "#e0c0ff"; break;
            default: c = tw > .5 ? "#ffd060" : "#ff8a3a"; break; // level 5: embers going up
        }
        M.bA(a * (li == 4 ? .9 : .6) * (.4 + .6 * tw));
        M.hRa(x, y, li == 4 ? 2 : 1, li == 4 ? 2 : 1, c, 1);
    }

    /** the embers of level 5 and the spores of level 4 glow a little */
    static void glows(MapRenderer M, Level L, double camX, double camY, double vwMap, double vhMap, double time, MapRenderer.GlowFn glow) {
        int li = L.li;
        if (li != 3 && li != 4) {
            return;
        }
        int cx0 = (int) Math.floor(camX / C) - 1, cy0 = (int) Math.floor(camY / C) - 1;
        int cx1 = (int) Math.floor((camX + vwMap) / C) + 1, cy1 = (int) Math.floor((camY + vhMap) / C) + 1;
        int n = li == 4 ? 1 : 0;
        for (int cy = cy0; cy <= cy1; cy++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                long h = Util.hash(cx * 7 + n * 131 + li * 17, cy * 13 + n * 71);
                if (h01(h, 0) > thr(li, n)) {
                    continue;
                }
                double ph = h01(h, 10), ox = h01(h, 20) * C, sp = .7 + .6 * h01(h, 5);
                double per = C / ((n == 0 ? 16 : 6) * sp), u = ((time / per + ph) % 1);
                double y = cy * C + C - u * C, x = cx * C + ox + Math.sin(time * (n == 0 ? 1.7 : .6) * sp + ph * 7) * (n == 0 ? 6 : 10);
                if (!M.inViewW(x, y, 8)) {
                    continue;
                }
                int tx = (int) Math.floor(x / 32), ty = (int) Math.floor(y / 32);
                if (tx < 0 || ty < 0 || tx >= L.W || ty >= L.H || !M.tileVisible(tx, ty)) {
                    continue;
                }
                glow.at(x, y, 9, li == 4 ? 0xFF8A3A : 0xB060FF, .22 * Math.sin(u * Math.PI));
            }
        }
    }
}
