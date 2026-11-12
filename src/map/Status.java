package map;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * The little signs the map shows over a character it has done something to: a spinning swirl with stars when stunned,
 * lightning jumping round the body when struck by the trident's bolts, a purple drop when poisoned.
 * The map draws them over the player by itself; the monster team draws the same signs over a monster with
 * {@link GameMap#drawStatusIcon}.
 */
final class Status {
    private Status() {
    }

    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    /** a flat spiral seen from the side, turned to one of 8 positions */
    private static BufferedImage swirl(int f) {
        return SPR.computeIfAbsent("sw" + f, k -> {
            Spr s = new Spr(15, 11);
            double ph = f / 8.0 * Math.PI * 2;
            for (double th = 0; th < Math.PI * 4.4; th += .03) {
                double r = .4 + th * .46, x = 7 + Math.cos(th + ph) * r, y = 5 + Math.sin(th + ph) * r * .72;
                s.p(Math.round(x), Math.round(y), th < 3 ? "#fffbe0" : th < 9 ? "#ffe060" : "#f0a820");
            }
            return s.img("#3a2206");
        });
    }

    private static BufferedImage star(int f) {
        return SPR.computeIfAbsent("st" + f, k -> XBarrel.rows(f == 0 ? new String[]{".y.", "ywy", ".y."} : new String[]{"y.y", ".w.", "y.y"},
                XBarrel.pal("y", "#ffe060", "w", "#ffffff"), "#3a2206"));
    }

    private static BufferedImage drop() {
        return SPR.computeIfAbsent("drop", k -> XBarrel.rows(new String[]{"...p...", "...p...", "..pPp..", "..pPp..", ".pPPPp.", "pPwPPPp", "pPwPPdp", "pPPPPdp", ".pPPdp.", "..ppp.."},
                XBarrel.pal("p", "#7a22b0", "P", "#b84af0", "w", "#f0d0ff", "d", "#8a2ac8"), "#1c0630"));
    }

    private static BufferedImage droplet() {
        return SPR.computeIfAbsent("dropS", k -> XBarrel.rows(new String[]{".p.", "pPp", "pPp", ".p."}, XBarrel.pal("p", "#8a2ac8", "P", "#d080ff"), "#1c0630"));
    }

    /**
     * @param cx,cy  the character's centre, map units
     * @param h      the character's height, map units
     * @param seed   any number that differs from one character to the next (so their signs do not move in step)
     */
    static void draw(MapRenderer M, int icon, double cx, double cy, double h, double time, int seed) {
        double top = cy - h * .5 - 4, t = time + seed * .37;
        M.bA(1);
        if (icon == GameMap.ICON_DIZZY) {
            int f = (int) Math.floor(t * 14) & 7;
            M.dS(swirl(f), cx, top + 2, .5, 1, 1, false);
            for (int i = 0; i < 3; i++) { // three stars going round the head; the ones at the back are drawn smaller
                double a = t * 7 + i * 2.094, sx = cx + Math.cos(a) * 15, sy = top - 9 + Math.sin(a) * 5;
                M.dS(star(Math.sin(a) < 0 ? 1 : 0), sx, sy, .5, .5, Math.sin(a) < 0 ? .75 : 1, false);
            }
        } else if (icon == GameMap.ICON_SHOCK) {
            int frame = (int) Math.floor(t * 20);
            for (int b = 0; b < 4; b++) { // short forked bolts that jump to a new place 20 times a second
                long q = Util.hash(frame * 7 + b, seed * 13 + b * 5);
                double a = (q % 628) / 100.0, r0 = h * .3, r1 = h * (.6 + ((q >> 10) % 30) / 100.0);
                double x = cx + Math.cos(a) * r0, y = cy - h * .1 + Math.sin(a) * r0 * 1.2;
                for (int k = 0; k < 3; k++) {
                    double u = (k + 1) / 3.0, jx = (((q >> (4 + k * 3)) % 9) - 4) * 1.3, jy = (((q >> (7 + k * 3)) % 9) - 4) * 1.3;
                    double nx = cx + Math.cos(a) * (r0 + (r1 - r0) * u) + jx, ny = cy - h * .1 + Math.sin(a) * (r0 + (r1 - r0) * u) * 1.2 + jy;
                    M.hLine(x, y, nx, ny, 4, "#3ac8ff", .35);
                    M.hLine(x, y, nx, ny, 1.6, k == 2 ? "#bff4ff" : "#ffffff", 1);
                    x = nx;
                    y = ny;
                }
            }
            if ((frame & 1) == 0) { // the whole body flashes
                M.hRa(cx - h * .32, cy - h * .5, (int) (h * .64), (int) h, "#bff4ff", .16);
            }
        } else if (icon == GameMap.ICON_POISON) {
            double bob = Math.sin(t * 4) * 1.5, u = (t * .9) % 1;
            M.dS(drop(), cx, top + 1 + bob, .5, 1, 1, false);
            if (u < .7) { // a small drop falls off it now and then
                M.dS(droplet(), cx + 7, top + 2 + u * u * 26, .5, 1, 1 - u, false);
            }
        }
        M.bA(1);
    }
}
