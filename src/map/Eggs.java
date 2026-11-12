package map;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * The hidden scenes (easter eggs): one corner of one room per level holds something special, painted here in code.
 * <ul>
 * <li>level 1: Count Dracula beside his open coffin. Come close and he bursts into bats and the lid shuts; walk away
 * and he steps out again. Another room has his portrait: the eyes follow the player.</li>
 * <li>level 2: a sword stuck in a mossy stone. It shines when someone comes near.</li>
 * <li>level 3: Poseidon on his shell throne, trident in hand.</li>
 * <li>level 4: a witch at her cauldron, stirring and dropping things in; the brew changes colour each time.</li>
 * <li>level 5: the smith of the underworld hammering a glowing blade beside his furnace.</li>
 * </ul>
 * The scene is one prop of kind "egg" (v = level, fl = mirrored); "eggB" props only take up room; "eggPic" is the portrait.
 * Decoration only: nothing here hurts or rewards anyone.
 */
final class Eggs {
    private static final Map<String, BufferedImage> SPR = new HashMap<>();
    private final Level L;

    Eggs(Level L) {
        this.L = L;
    }

    static boolean is(String k) {
        return k.equals("egg") || k.equals("eggB") || k.equals("eggPic");
    }

    /** {dx, dy, radius} of the extra pieces that take up room around the scene of a level (dx is mirrored with the scene) */
    static double[][] blockers(int li) {
        switch (li) {
            case 0: return new double[][]{{-22, -8, 14}, {-40, -8, 8}, {16, -2, 10}};
            case 2: return new double[][]{{-22, -6, 10}, {22, -6, 10}};
            case 3: return new double[][]{{-22, -4, 12}, {16, -4, 12}, {44, -4, 10}};
            case 4: return new double[][]{{-26, -10, 16}, {28, -2, 12}, {52, -4, 8}};
            default: return new double[0][];
        }
    }

    /** how far the scene of a level reaches to the {left, right} of its foot point, as painted (map units) */
    static int[] reach(int li) {
        return new int[][]{{50, 26}, {36, 26}, {32, 34}, {38, 56}, {50, 62}}[li];
    }

    /** radius of the scene's own blocking circle */
    static double radius(int li) {
        return new double[]{16, 18, 20, 16, 16}[li];
    }

    /** colour of the light each scene gives off */
    static int light(int li) {
        return Util.c(new String[]{"#c8405a", "#fff0b0", "#6ad8f0", "#8ae060", "#ff8a3a"}[li]);
    }

    /** for the sounds */
    GameMap gm;

    void update(double dt, double px, double py) {
        for (Prop p : L.props) {
            if (!p.kind.equals("egg")) {
                continue;
            }
            double d = Math.hypot(px - p.x, py - p.y), was = p.track;
            if (p.v == 0) { // the Count: gone when someone is close or shoots at him, back when they have left (p.track 1 = he stands there)
                p.cd = Math.max(0, p.cd - dt);
                if (p.shake > 0) {
                    p.cd = 3;
                }
                if (d < 86 || p.cd > 0) {
                    p.sing = 0;
                } else if (d > 132) {
                    p.sing = 1;
                }
                p.track = Math.max(0, Math.min(1, p.track + (p.sing > 0 ? dt * 1.6 : -dt * 3.2)));
                if (gm != null && was >= .9 && p.track < .9) {
                    gm.snd("bats", p.x, p.y); // he is gone in a cloud of bats
                }
            } else { // the others notice the player: p.track rises while someone is near (or has just shot at them)
                p.track = Math.max(0, Math.min(1, p.track + (d < 110 || p.shake > 0 ? dt * 2.5 : -dt * 1.5)));
                if (gm != null && was < .3 && p.track >= .3) { // the scene notices the player
                    gm.snd(p.v == 1 ? "hit_glass" : p.v == 2 ? "bubbles" : p.v == 3 ? "poisoned" : "hammer", p.x, p.y);
                }
                if (gm != null && p.v == 4 && d < 240) { // the smith's hammer, one blow every 0.95 s
                    double blow = Math.floor((gm.timeMap() + p.wob) / .95 - .5);
                    if (blow != p.cd) {
                        p.cd = blow;
                        gm.snd("hammer", p.x, p.y);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ drawing helpers (mirrored with the scene)

    private MapRenderer M;
    private double ox, oy;
    private boolean fl;

    /** sprite with its bottom centre at (dx, dy) from the scene's foot */
    private void S(BufferedImage im, double dx, double dy, double alpha) {
        M.dS(im, ox + (fl ? -dx : dx), oy + dy, .5, 1, alpha, fl);
    }

    /** art-pixel rect whose left edge (as painted, before mirroring) is at dx */
    private void P(double dx, double dy, double w, double h, String c) {
        M.bR(fl ? ox - dx - w * 2 : ox + dx, oy + dy, w, h, c);
    }

    /** art-pixel rect over pixel (px, py) of a sprite that was drawn with S(im, sx, sy) */
    private void O(BufferedImage im, double sx, double sy, int px, int py, int w, int h, String c) {
        P(sx - im.getWidth() + (px + 1) * 2, sy - im.getHeight() * 2 + (py + 1) * 2, w, h, c);
    }

    private double X(double dx) {
        return ox + (fl ? -dx : dx);
    }

    void draw(MapRenderer M, Prop p, double time, double px, double py) {
        if (!p.kind.equals("egg") && !p.kind.equals("eggPic")) {
            return;
        }
        this.M = M;
        ox = p.x;
        if (p.kind.equals("eggPic")) {
            oy = p.y - 6;
            fl = false;
            portrait(p, time, px);
            return;
        }
        oy = p.y + 14;
        fl = p.fl;
        switch (p.v) {
            case 0: count(p, time); break;
            case 1: sword(p, time); break;
            case 2: poseidon(p, time); break;
            case 3: witch(p, time); break;
            default: smith(p, time); break;
        }
        M.bA(1);
    }

    void glows(MapRenderer M, MapRenderer.GlowFn glow, double time) {
        for (Prop p : L.props) {
            if (!is(p.kind) || p.kind.equals("eggB") || !M.inViewW(p.x, p.y, 120) || !M.tileVisible((int) (p.x / 32), (int) (p.y / 32))) {
                continue;
            }
            double sg = p.fl ? -1 : 1, x = p.x, y = p.y + 14;
            if (p.kind.equals("eggPic")) {
                glow.at(x, p.y - 36, 14, 0xFF2030, .3 + .1 * Math.sin(time * 2));
                continue;
            }
            switch (p.v) {
                case 0:
                    if (p.track > .5) {
                        glow.at(x + sg * 10, y - 38, 7, 0xFF2030, .2 * p.track);
                    }
                    break;
                case 1:
                    glow.at(x, y - 36, 30 + 22 * p.track, 0xFFF4C0, .2 + .3 * p.track + .05 * Math.sin(time * 3));
                    break;
                case 2:
                    glow.at(x + sg * 25, y - 68, 20 + 10 * p.track, 0x7AE8FF, .3 + .25 * p.track);
                    glow.at(x, y - 50, 12, 0x7AE8FF, .25 * p.track);
                    break;
                case 3: {
                    double u = ((time + p.wob) / 3.4) % 1;
                    int n = (int) Math.floor((time + p.wob) / 3.4);
                    glow.at(x + sg * 8, y - 28, 44, BREW_G[(u > .62 ? n + 1 : n) % 4], .3 + .08 * Math.sin(time * 4));
                    break;
                }
                default: {
                    double u = ((time + p.wob) / .95) % 1, hit = u > .5 && u < .68 ? 1 : 0;
                    glow.at(x - sg * 24, y - 26, 46, 0xFF7A2E, .4 + .1 * Math.sin(time * 9));
                    glow.at(x + sg * 30, y - 18, 20 + 26 * hit, 0xFFD27A, .3 + .5 * hit);
                    break;
                }
            }
        }
    }

    // ================================================================== level 1: the Count

    private static final Map<Character, String> CP = XBarrel.pal("k", "#16121c", "f", "#dcd8dc", "F", "#b8b0bc", "R", "#ff2030", "w", "#f4f0ec", "C", "#2c2234", "H", "#4c3c58", "c", "#9a1424",
            "d", "#6a0c18", "m", "#e8b040", "s", "#0c0a10");

    private static BufferedImage countSpr() {
        return SPR.computeIfAbsent("count", k -> XBarrel.rows(new String[]{
            "....kkkkkk....",
            "...kkkkkkkk...",
            "...kffkkffk...",
            "...ffffffff...",
            "...fRFffFRf...",
            "...ffffffff...",
            "....fwffwf....",
            ".H...ffff...C.",
            ".HCc.wwww.cCC.",
            ".HCccwwwwccCC.",
            "HCCcckwwkccCCC",
            "HCCckkwmkkcCCC",
            "HCCckkwwkkcCCC",
            "HCCckkkkkkcCCC",
            "HCCdkkkkkkdCCC",
            "HCCdkkkkkkdCCC",
            "HCCddkkkkddCCC",
            "HCCCdkkkkdCCCC",
            "HCCCdkkkkdCCCC",
            "HCCCdkkkkdCCCC",
            "HCCCdkk.kkdCCC",
            ".HCCdkk.kkdCC.",
            ".HCC.kk.kk.CC.",
            "..C.sss.sss.C."}, CP, "#08060a"));
    }

    /** the coffin standing on end: open (red velvet inside) or shut (its lid with a gold cross) */
    private static BufferedImage coffin(boolean open) {
        return SPR.computeIfAbsent("coffin" + open, k -> {
            Spr s = new Spr(16, 29);
            for (int y = 0; y < 29; y++) {
                double hw = y < 7 ? 4 + y * 3.5 / 7 : 7.5 - (y - 7) * 3.2 / 21;
                int x0 = (int) Math.round(8 - hw), x1 = (int) Math.round(8 + hw) - 1;
                for (int x = x0; x <= x1; x++) {
                    boolean edge = x - x0 < 2 || x1 - x < 2 || y < 2 || y > 26;
                    if (edge || !open) {
                        s.p(x, y, x == x0 ? "#7a4a2e" : x == x1 || y > 27 ? "#2a140c" : (x + y / 3) % 4 == 0 ? "#3e2014" : "#4e2a1a");
                    } else { // tufted velvet
                        s.p(x, y, (x + y) % 4 == 0 && y % 2 == 0 ? "#c0303e" : (x - y + 40) % 4 == 0 && y % 2 == 1 ? "#5a0c16" : "#8a1624");
                    }
                }
            }
            if (!open) { // the lid: a gold cross, iron nails, a dark gap along one side
                s.r(7, 5, 2, 13, "#e8b040");
                s.r(4, 8, 8, 2, "#e8b040");
                s.r(7, 5, 1, 13, "#fff0a0");
                for (int[] q : new int[][]{{5, 2}, {10, 2}, {6, 25}, {9, 25}, {2, 9}, {13, 9}}) {
                    s.p(q[0], q[1], "#9a9aa2");
                }
            }
            return s.img("#0c0604");
        });
    }

    /** the lid leaning against the wall beside the open coffin */
    private static BufferedImage lid() {
        return SPR.computeIfAbsent("lid", k -> {
            Spr s = new Spr(10, 27);
            for (int y = 0; y < 27; y++) {
                double hw = y < 7 ? 2.4 + y * 2.2 / 7 : 4.6 - (y - 7) * 2 / 20;
                for (int x = (int) Math.round(5 - hw); x < (int) Math.round(5 + hw); x++) {
                    s.p(x, y, x <= 5 - hw + .6 ? "#7a4a2e" : x >= 5 + hw - 1.6 ? "#2a140c" : "#4e2a1a");
                }
            }
            s.r(4, 5, 2, 11, "#c89a34");
            s.r(2, 8, 6, 2, "#c89a34");
            return s.img("#0c0604");
        });
    }

    private void count(Prop p, double time) {
        double pr = p.track, gone = 1 - pr; // pr = how much of him is there
        boolean open = pr > .02;
        // shut: now and then something inside rattles the lid
        int jolt = !open && (time + p.wob) % 2.6 < .22 ? (int) Math.round(Math.sin(time * 40)) * 2 : 0;
        if (open) {
            S(lid(), -40, -4, 1);
        }
        S(coffin(open), -18 + jolt, -6, 1);
        if (gone > .05) { // bats: a burst while he changes, a slow wheel over the coffin while he is away
            boolean chg = pr > 0;
            for (int i = 0; i < 4; i++) {
                double a = time * (2.2 + i * .3) + i * 1.7 + p.wob, r = (12 + i * 5) * (chg ? .6 + gone : 1);
                S(XBarrel.sprXBatFly((int) Math.floor(time * 10 + i) % 2), -16 + Math.cos(a) * r, -62 - i * 3 + Math.sin(a * 1.3) * 8, Math.min(1, gone * 1.5));
            }
        }
        if (open) {
            double sl = Math.round(gone * 14) * 2; // he slides back into the coffin as he fades
            BufferedImage im = countSpr();
            S(im, 10 - sl, 2, Math.min(1, pr * 1.3));
            if (pr >= 1) {
                if ((time + p.wob) % 4.1 < .14) { // he blinks
                    O(im, 10, 2, 4, 4, 1, 1, "#dcd8dc");
                    O(im, 10, 2, 9, 4, 1, 1, "#dcd8dc");
                }
                boolean sw = Math.sin(time * 1.4 + p.wob) > 0; // the hem of the cape stirs
                O(im, 10, 2, sw ? -1 : 14, 20, 1, 3, "#2c2234");
                O(im, 10, 2, sw ? 14 : -1, 22, 1, 1, "#08060a");
            }
        }
    }

    /** level 1, another room: his portrait on the wall. The eyes follow the player. */
    private void portrait(Prop p, double time, double px) {
        BufferedImage im = SPR.computeIfAbsent("dracPic", k -> {
            Spr s = new Spr(20, 24);
            s.r(0, 0, 20, 24, "#c9a55a");
            s.r(0, 0, 20, 1, "#f0d890");
            s.r(0, 0, 1, 24, "#f0d890");
            s.r(19, 0, 1, 24, "#8a6a30");
            s.r(0, 23, 20, 1, "#8a6a30");
            s.r(2, 2, 16, 20, "#8a6a30");
            for (int y = 3; y < 21; y++) { // a blood-red sky growing darker to the edges
                for (int x = 3; x < 17; x++) {
                    double d = Math.hypot(x - 9.5, y - 9);
                    s.p(x, y, d < 5.5 ? "#a01c2c" : d < 8 ? "#74101e" : "#460a14");
                }
            }
            String[] art = {
                "....kkkkkk....",
                "...kkkkkkkk...",
                "...kffkkffk...",
                "...ffffffff...",
                "...feeffeef...",
                "...ffffffff...",
                "....fwffwf....",
                ".H...ffff...H.",
                ".HC..wwww..CH.",
                ".HCc.wwww.cCH.",
                "HCCccwmmwccCCH",
                "HCCcckwwkccCCH",
                "HCCckkwwkkcCCH",
                "HCCckkkkkkcCCH",
                "HCCckkkkkkcCCH",
                "HCCckkkkkkcCCH",
                "HCCckkkkkkcCCH"};
            for (int y = 0; y < art.length; y++) {
                for (int x = 0; x < art[y].length(); x++) {
                    char ch = art[y].charAt(x);
                    String c = ch == 'e' ? "#2a0a10" : CP.get(ch);
                    if (ch != '.' && c != null) {
                        s.p(3 + x, 4 + y, c);
                    }
                }
            }
            for (int[] q : new int[][]{{1, 1}, {18, 1}, {1, 22}, {18, 22}}) {
                s.p(q[0], q[1], "#fff0a0");
            }
            return s.img("#0c0812");
        });
        S(im, 0, 0, 1);
        // each eye is a dark socket two pixels wide; the red pupil sits on the side the player is on
        int look = px < p.x - 20 ? 0 : px > p.x + 20 ? 1 : (int) Math.floor(time * .4) % 2;
        if ((time + p.wob) % 5 >= .12) {
            O(im, 0, 0, 7 + look, 8, 1, 1, "#ff2030");
            O(im, 0, 0, 11 + look, 8, 1, 1, "#ff2030");
        }
    }

    // ================================================================== level 2: the sword in the stone

    private void sword(Prop p, double time) {
        BufferedImage rock = SPR.computeIfAbsent("swRock", k -> {
            Spr s = new Spr(24, 14);
            s.e(12, 8, 11.5, 6, "#5c6054");
            s.e(11, 6.5, 9, 4, "#74786a");
            s.e(8, 5, 4, 2, "#8e9282");
            for (int x = 2; x < 22; x++) {
                if (s.g(x, 12) != 0) {
                    s.p(x, 12, "#3e4238");
                }
                if (s.g(x, 13) != 0) {
                    s.p(x, 13, "#32362e");
                }
            }
            s.ln(15, 5, 18, 9, "#3e4238");
            s.ln(18, 9, 17, 11, "#3e4238");
            for (int[] q : new int[][]{{3, 5}, {5, 4}, {4, 6}, {19, 4}, {20, 6}, {17, 3}, {7, 3}, {15, 2}, {2, 8}, {21, 8}}) { // moss
                s.p(q[0], q[1], "#4c9c3a");
                s.p(q[0] + 1, q[1], "#377e30");
                s.p(q[0], q[1] - 1, "#8ed064");
            }
            s.p(6, 9, "#f0e070");
            s.p(19, 10, "#f08aa8");
            return s.img("#12180e");
        });
        BufferedImage sw = SPR.computeIfAbsent("swSword", k -> XBarrel.rows(new String[]{
            "...ggg...",
            "...gGg...",
            "....b....",
            "....B....",
            "....b....",
            "....B....",
            "gggGGGggg",
            "g.gGGGg.g",
            "...sSd...",
            "...sSd...",
            "...sSd...",
            "...sSd...",
            "...sSd...",
            "...sSd...",
            "...sSd...",
            "...sSd...",
            "...sSd...",
            "...sSd..."}, XBarrel.pal("g", "#c89a34", "G", "#fff0a0", "b", "#5a3a24", "B", "#7a5234", "s", "#f4f8fc", "S", "#b8c4d0", "d", "#6a7684"), "#12180e"));
        S(sw, 1, -22, 1);
        S(rock, 0, 0, 1);
        // a glint runs down the blade; more often when someone is near
        double per = 3.2 - 1.8 * p.track, u = ((time + p.wob) % per) / .5;
        if (u < 1) {
            O(sw, 1, -22, 4, 8 + (int) Math.floor(u * 8), 1, 2, "#ffffff");
        }
        if (p.track > .3) { // four-pointed stars around the hilt
            for (int i = 0; i < 3; i++) {
                double ph = (time * 1.4 + i * .37 + p.wob) % 1, sx = Math.cos(i * 2.1 + Math.floor(time * 1.4 + i * .37) * 1.9) * 14, sy = -52 + Math.sin(i * 1.3 + Math.floor(time * 1.4 + i * .37)) * 10;
                if (ph < .5) {
                    M.bA(p.track * (1 - ph * 2));
                    P(sx, sy, 1, 1, "#ffffff");
                    P(sx - 2, sy, 1, 1, "#fff4c0");
                    P(sx + 2, sy, 1, 1, "#fff4c0");
                    P(sx, sy - 2, 1, 1, "#fff4c0");
                    P(sx, sy + 2, 1, 1, "#fff4c0");
                    M.bA(1);
                }
            }
        }
        for (int i = 0; i < 3; i++) { // fireflies keep it company
            double a = time * (.7 + i * .2) + i * 2.1 + p.wob;
            if (Math.sin(time * 2.4 + i * 2) > -.3) {
                P(Math.cos(a) * (22 + i * 4), -30 + Math.sin(a * 1.4) * 14, 1, 1, "#f0ff8a");
            }
        }
    }

    // ================================================================== level 3: Poseidon

    private static final Map<Character, String> PP = XBarrel.pal("y", "#f0c850", "Y", "#fff0a0", "h", "#f0f4f8", "H", "#c0ccd8", "s", "#e2b890", "S", "#b88a64", "E", "#7ae8ff", "n", "#b88a64",
            "w", "#f4f8fc", "W", "#c8d4e0", "m", "#5a3a34", "b", "#f0c850", "r", "#1e7a8a", "R", "#3aa6b4", "d", "#135562", "f", "#e2b890");

    private static BufferedImage throne() {
        return SPR.computeIfAbsent("throne", k -> {
            Spr s = new Spr(30, 38);
            for (int y = 0; y < 24; y++) { // the back: a great scallop shell, ribbed, rimmed with gold
                for (int x = 0; x < 30; x++) {
                    double dx = x + .5 - 15, dy = y + .5 - 22, d = Math.hypot(dx / 14.5, dy / 21.5);
                    if (d > 1 || dy > 0) {
                        continue;
                    }
                    double a = Math.atan2(-dy, dx);
                    int rib = (int) Math.floor(a / Math.PI * 9);
                    boolean rim = d > .9, scal = d > .82 && Math.abs((a / Math.PI * 9) % 1 - .5) < .2;
                    s.p(x, y, rim ? (scal ? "#fff0a0" : "#d8b040") : rib % 2 == 0 ? "#2f8fa0" : "#236f80");
                    if (!rim && Math.abs((a / Math.PI * 9) % 1) < .12) {
                        s.p(x, y, "#18525e");
                    }
                }
            }
            s.r(2, 24, 26, 3, "#3aa6b4"); // the seat
            s.r(2, 24, 26, 1, "#7ad4dc");
            s.r(3, 27, 24, 9, "#1c5a68");
            for (int x = 4; x < 26; x += 4) {
                s.r(x, 28, 1, 7, "#134450");
            }
            s.r(2, 36, 26, 2, "#113c46");
            s.r(2, 27, 26, 1, "#d8b040");
            for (int sd = 0; sd < 2; sd++) { // armrests, each ending in a pearl
                int x = sd == 0 ? 0 : 26;
                s.r(x, 18, 4, 9, "#2f8fa0");
                s.r(x, 18, 4, 1, "#d8b040");
                s.r(x + 1, 15, 2, 3, "#f4f0ff");
                s.p(x + 1, 15, "#ffffff");
            }
            return s.img("#081c22");
        });
    }

    private static BufferedImage poseidonSpr() {
        return SPR.computeIfAbsent("poseidon", k -> XBarrel.rows(new String[]{
            "....y.Y.y.Y.y...",
            "....yyyYyyyyy...",
            "...hhsssssssh...",
            "..hhHsssssssHh..",
            "..hhsEssssEsshh.",
            "..hhsssnnsssHh..",
            "..hHwwwwwwwwhh..",
            "..hwwwwmmwwwwh..",
            "..hwWwwwwwwWwh..",
            ".sswwwWwwWwwwss.",
            "sssSwwwwwwwwSsss",
            "sss.swwWwwws.sss",
            "ss..sswwwwss..ss",
            "ss..sSswwsSs..ss",
            "ss..ssssssss..ss",
            "ss..bbbYYbbb..ss",
            "ff..rrrrrrrr..ff",
            "....rRrrrrRr....",
            "...rrRrrrrRrr...",
            "...rrRrrrrRrr...",
            "...rdRrrrrRdr...",
            "...rdrrrrrrdr...",
            "...ddd....ddd...",
            "...sss....sss...",
            "..ssss....ssss.."}, PP, "#081c22"));
    }

    private static BufferedImage tridentUp() {
        return SPR.computeIfAbsent("triUp", k -> XBarrel.rows(new String[]{
            "c..c..c",
            "C..C..C",
            "C..C..C",
            "C.CCC.C",
            "CCCCCCC",
            ".yyYyy.",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "..tYt..",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "..tYt..",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "...Y...",
            "...y...",
            "..yYy.."}, XBarrel.pal("c", "#ffffff", "C", "#8ae0e8", "y", "#d8b040", "Y", "#fff0a0", "t", "#3ac8e0"), "#081c22"));
    }

    private void poseidon(Prop p, double time) {
        BufferedImage im = poseidonSpr(), tri = tridentUp();
        S(throne(), 0, 0, 1);
        S(im, 0, -6, 1);
        // the tip of the beard drifts as if under water
        int sw = (int) Math.round(Math.sin(time * 1.2 + p.wob));
        O(im, 0, -6, 7 + sw, 14, 2, 1, "#f4f8fc");
        O(im, 0, -6, 7 + sw, 15, 1, 1, "#c8d4e0");
        if ((time + p.wob) % 4.6 < .13) { // he blinks
            O(im, 0, -6, 5, 4, 1, 1, "#e2b890");
            O(im, 0, -6, 10, 4, 1, 1, "#e2b890");
        } else if (p.track > .2) { // his eyes light up when someone comes near
            M.bA(p.track);
            O(im, 0, -6, 5, 4, 1, 1, "#ffffff");
            O(im, 0, -6, 10, 4, 1, 1, "#ffffff");
            M.bA(1);
        }
        // the trident in his fist: when someone is close he lifts it and brings the butt down on the floor
        double ph = (time * .38 + p.wob) % 1;
        boolean angry = p.track > .6;
        double lift = angry && ph < .5 ? Math.round(Math.sin(ph * 2 * Math.PI) * 3) * 2 : 0;
        S(tri, 25, 2 - lift, 1);
        P(14, -38, 5, 2, "#e2b890"); // forearm and fist over the shaft
        P(14, -34, 4, 1, "#b88a64");
        P(22, -40, 3, 4, "#e2b890");
        P(22, -34, 3, 1, "#b88a64");
        if (Math.sin(time * 3 + p.wob) > .2) { // light plays on the prongs
            O(tri, 25, 2 - lift, ((int) Math.floor(time * 3) % 3) * 3, 0, 1, 1, "#ffffff");
        }
        if (angry && ph >= .5 && ph < .9) { // the blow: a ring runs out over the floor
            double u = (ph - .5) / .4;
            M.ring(X(25), oy + 2, 8 + u * 34, .7 * (1 - u), 0xFF7AE8FF);
        }
        for (int i = 0; i < 4; i++) { // bubbles rise around the throne
            double u = (time * .33 + i * .27 + p.wob) % 1, bx = -30 + i * 19 + Math.round(Math.sin(u * 7 + i) * 1.5) * 2;
            M.bA(u < .8 ? .9 : .4);
            P(bx, -6 - Math.round(u * 35) * 2, 1, 1, i % 2 == 0 ? "#e8faff" : "#a0e8ff");
            M.bA(1);
        }
    }

    // ================================================================== level 4: the witch at her cauldron

    private static final String[][] BREW = {{"#7ad04a", "#d8ffb0", "#3a8a2a"}, {"#e050d0", "#ffc0f4", "#8a2a82"}, {"#40d8e8", "#c8fbff", "#1a7a8a"}, {"#ff9a30", "#ffe0a0", "#a8521a"}};
    private static final int[] BREW_G = {0x7AD04A, 0xFF6AE8, 0x5AE8FF, 0xFFB040};
    private static final Map<Character, String> WP = XBarrel.pal("k", "#1a1422", "K", "#3a2e48", "p", "#b060ff", "G", "#8ac86a", "g", "#5a9a48", "h", "#d8d0e0", "e", "#fff06a", "m", "#3a1a30",
            "v", "#4a2a6a", "V", "#6a4090", "d", "#32194a", "s", "#ffd040", "b", "#16121c");

    private static BufferedImage witchSpr() {
        return SPR.computeIfAbsent("witch", k -> XBarrel.rows(new String[]{
            ".......kK.....",
            "......kkk.....",
            ".....kkkK.....",
            ".....kkkkK....",
            "....kkkkkk....",
            "....kppspk....",
            ".kkkkkkkkkkkK.",
            "...hGGGGGGh...",
            "...hGeGGGeh...",
            "...hGGGGGGgg..",
            "...hhGmmGGh...",
            "..hhdvGGvdhh..",
            "..hdvvvvvvdh..",
            "..dvvVvvvVvd..",
            ".dvvvVvvvVvvd.",
            ".dvvvVvvvVvvd.",
            ".dvvvvvsvvvvd.",
            ".dvvvVvvvVvvd.",
            ".dvvvVvvvVvvd.",
            "dvvvvVvvvVvvvd",
            "dvvvvvvvvvvvvd",
            "dvvVvvvvvvVvvd",
            "ddvvvvvvvvvvdd",
            ".bbb......bbb."}, WP, "#0c0812"));
    }

    private static BufferedImage cauldron(int c, int f) {
        return SPR.computeIfAbsent("caul" + c + "_" + f, k -> {
            Spr s = new Spr(22, 19);
            // logs and flames under it
            s.r(3, 16, 16, 2, "#4a2e1a");
            s.r(5, 17, 12, 2, "#33200f");
            for (int i = 0; i < 6; i++) {
                int fx = 4 + i * 3, fh = 2 + (int) (Util.hash(i, f * 7 + 1) % 3);
                s.r(fx, 16 - fh, 2, fh, i % 2 == 0 ? "#ff8a2a" : "#ffd060");
                s.p(fx, 15 - fh, "#ff5a1e");
            }
            s.e(11, 9.5, 10.5, 7, "#24222c");
            s.e(9.5, 8.5, 7, 4.5, "#33313e");
            s.e(7, 7, 2.5, 1.5, "#4a4858");
            s.r(1, 3, 20, 3, "#3e3c4a"); // the rim
            s.r(1, 3, 20, 1, "#5e5c6c");
            s.e(11, 4.5, 9, 2.2, BREW[c][0]);
            s.e(9, 4, 4, 1, BREW[c][1]);
            for (int i = 0; i < 3; i++) { // bubbles
                int bx = 5 + (int) (Util.hash(i + f * 3, 9) % 12);
                s.p(bx, 4 + i % 2, BREW[c][1]);
                if ((i + f) % 2 == 0) {
                    s.p(bx, 3, "#ffffff");
                }
            }
            s.r(0, 8, 1, 3, "#5e5c6c"); // ring handles
            s.r(21, 8, 1, 3, "#5e5c6c");
            return s.img("#0c0812");
        });
    }

    private static BufferedImage thing(int v) {
        return SPR.computeIfAbsent("thing" + v, k -> {
            switch (v) {
                case 0: return XBarrel.rows(new String[]{".gg.gg.", "gwgGwg.", "gGGGGGg", ".g.g.g."}, XBarrel.pal("g", "#3a8a2a", "G", "#62b446", "w", "#ffffff"), "#0c0812"); // a frog
                case 1: return XBarrel.rows(new String[]{".www.", "wwbbw", "wwbkw", ".wwwr"}, XBarrel.pal("w", "#f4f0ec", "b", "#3a8ad0", "k", "#101018", "r", "#c8303c"), "#0c0812"); // an eye
                case 2: return XBarrel.rows(new String[]{".rrr.", "rwrrr", ".sss.", "..s.."}, XBarrel.pal("r", "#c8402e", "w", "#ffffff", "s", "#e8dcc0"), "#0c0812"); // a toadstool
                default: return XBarrel.rows(new String[]{"w...w", ".www.", "w...w"}, XBarrel.pal("w", "#e8e0c8"), "#0c0812"); // a bone
            }
        });
    }

    private static BufferedImage shelfSmall() {
        return SPR.computeIfAbsent("wshelf", k -> XBarrel.rows(new String[]{
            ".c..c...c.",
            ".g.pP..gG.",
            ".G.PP.cgG.",
            "wwwwwwwwww",
            "W........W",
            "W.kk.rr..W",
            "W.kK.rR.bW",
            "wwwwwwwwww",
            "W........W",
            "W........W"}, XBarrel.pal("c", "#c89a5a", "g", "#3ad84a", "G", "#1e7a2a", "p", "#e050d0", "P", "#8a2a82", "w", "#7a5234", "W", "#4a2e1a", "k", "#3a2440", "K", "#6e4c70", "r", "#8a2a2a",
                "R", "#c9a55a", "b", "#e8e0c8"), "#0c0812"));
    }

    private void witch(Prop p, double time) {
        double cyc = (time + p.wob) / 3.4, u = cyc % 1;
        int n = (int) Math.floor(cyc), col = n % 4, next = (n + 1) % 4, item = (n * 3 + 1) % 4, now = u > .62 ? next : col;
        BufferedImage im = witchSpr();
        S(shelfSmall(), 44, -2, 1);
        S(im, -22, -4, 1);
        if ((time + p.wob) % 3.7 < .12) { // she blinks
            O(im, -22, -4, 5, 8, 1, 1, "#8ac86a");
            O(im, -22, -4, 9, 8, 1, 1, "#8ac86a");
        }
        if (p.track > .5) { // and grins when someone is watching
            O(im, -22, -4, 6, 10, 3, 1, "#f4f0ec");
        }
        // the brew takes its next colour after each thing dropped in
        S(cauldron(now, (int) Math.floor(time * 5) % 3), 8, 0, 1);
        // one arm stirs with a long spoon
        double sa = time * 3.2, lx = 8 + Math.round(Math.cos(sa) * 4) * 2, ly = -30 + Math.round(Math.sin(sa)) * 2;
        for (int i = 0; i < 9; i++) {
            P(lx + 2 - (i / 2) * 2, ly - 14 + i * 2, 1, 1, i == 0 ? "#c89a5a" : "#7a5234");
        }
        arm(-10, -30, lx + 2, ly - 12);
        // the other hand holds the next thing up, then lets it fall
        if (u < .45) {
            double bob = Math.round(Math.sin(time * 6)) * 2;
            arm(-12, -28, -4, -46 + bob);
            S(thing(item), -3, -46 + bob, 1);
        } else if (u < .62) {
            double q = (u - .45) / .17;
            arm(-12, -28, -2, -40);
            S(thing(item), -3 + Math.round((8 - -3) * q / 2) * 2, -46 + Math.round(q * q * 7) * 2, 1);
        } else { // a splash, then a cloud in the new colour rolling up
            double q = (u - .62) / .38;
            arm(-12, -28, -6, -34);
            if (q < .25) {
                for (int i = 0; i < 6; i++) {
                    double a = -Math.PI * (i + .5) / 6, r = q * 4 * 14;
                    P(8 + Math.cos(a) * r, -32 + Math.sin(a) * r * 1.3 + q * q * 60, 1, 1, i % 2 == 0 ? BREW[next][1] : BREW[next][0]);
                }
            }
            for (int i = 0; i < 5; i++) {
                double w = q * 1.3 - i * .1;
                if (w <= 0 || w >= 1) {
                    continue;
                }
                M.bA(.75 * (1 - w));
                M.xDisc(X(8 + Math.sin(i * 2.3 + w * 3) * (5 + w * 9)), oy - 36 - w * 40 - i * 3, 4 + w * 6, 1, Util.c(i % 2 == 0 ? BREW[next][0] : BREW[next][2]), i * 7 + 1);
                M.bA(1);
            }
        }
        for (int i = 0; i < 3; i++) { // steam all the time
            double w = (time * .5 + i * .33 + p.wob) % 1;
            M.bA(.5 * (1 - w));
            P(2 + i * 6 + Math.round(Math.sin(w * 6 + i)) * 2, -34 - Math.round(w * 11) * 2, 1, 1, BREW[now][1]);
            M.bA(1);
        }
    }

    /** a thin arm from the witch's shoulder to her hand: purple sleeve, green hand */
    private void arm(double x0, double y0, double x1, double y1) {
        int n = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) / 2;
        for (int i = 0; i <= n; i++) {
            double q = n == 0 ? 0 : i / (double) n;
            P(Math.round((x0 + (x1 - x0) * q) / 2) * 2, Math.round((y0 + (y1 - y0) * q) / 2) * 2, 1, 1, i >= n - 1 ? "#8ac86a" : "#4a2a6a");
        }
    }

    // ================================================================== level 5: the smith of the underworld

    private static final Map<Character, String> SP = XBarrel.pal("w", "#e8dcc0", "r", "#b83a2a", "R", "#e06a4a", "D", "#7a2018", "E", "#ffe040", "k", "#1a1418", "a", "#5a3a24", "A", "#7a5234",
            "t", "#2a2228", "b", "#1a1418", "g", "#8a8e96");

    private static BufferedImage smithSpr() {
        return SPR.computeIfAbsent("smith", k -> XBarrel.rows(new String[]{
            "..w........w..",
            "..ww.rrrr.ww..",
            "...wrRRrrrw...",
            "...rrrrrrrr...",
            "...rEErrEEr...",
            "...rrrrrrrD...",
            "...rkkkkkkr...",
            "....kkkkkk....",
            ".rrrrkkkkrr...",
            "rRRrraaaarD...",
            "rRr.aaaaaa....",
            "rr..aAaaAa....",
            "rr..aaAAaa....",
            "rD..aaAAaa....",
            ".rr.aaaaaa....",
            "....aaaaaa....",
            "...ttaaaatt...",
            "...ttt..ttt...",
            "...ttt..ttt...",
            "...ttt..ttt...",
            "..bbbb..bbbb.."}, SP, "#0c0606"));
    }

    private static BufferedImage furnace(int f) {
        return SPR.computeIfAbsent("furn" + f, k -> {
            Spr s = new Spr(24, 32);
            for (int y = 0; y < 32; y++) { // a squat dome of dark brick with a chimney
                for (int x = 0; x < 24; x++) {
                    boolean in = y >= 12 ? x >= 1 && x <= 22 : y >= 5 ? Math.hypot((x + .5 - 12) / 11.5, (y + .5 - 13) / 8.5) <= 1 : x >= 9 && x <= 14;
                    if (!in) {
                        continue;
                    }
                    boolean mortar = y % 4 == 0 || (x + (y / 4 % 2) * 3) % 6 == 0;
                    s.p(x, y, mortar ? "#1e1614" : (x * 7 + y * 3) % 11 == 0 ? "#5a4640" : "#42322e");
                }
            }
            s.r(8, 0, 8, 2, "#2a201e");
            s.r(0, 30, 24, 2, "#1e1614");
            // the mouth: an arch full of fire
            for (int y = 15; y < 28; y++) {
                for (int x = 5; x < 19; x++) {
                    double d = y < 21 ? Math.hypot((x + .5 - 12) / 7, (y + .5 - 21) / 6) : Math.abs(x + .5 - 12) / 7;
                    if (d > 1) {
                        continue;
                    }
                    if (d > .78) {
                        s.p(x, y, "#16100e");
                        continue;
                    }
                    double hgt = (27 - y) / 12.0 + ((Util.hash(x / 2 + f * 5, y / 2 + f) % 100) / 100.0 - .5) * .5 + Math.abs(x - 11.5) / 14;
                    s.p(x, y, hgt < .3 ? "#fff8d0" : hgt < .55 ? "#ffd27a" : hgt < .8 ? "#ff8a2a" : hgt < 1 ? "#e0401a" : "#7a1a0e");
                }
            }
            // two blades heating in the coals, their handles sticking out
            s.ln(8, 25, 4, 29, "#8a8e96");
            s.ln(9, 24, 8, 25, "#ffd27a");
            s.ln(15, 25, 20, 29, "#8a8e96");
            s.ln(14, 24, 15, 25, "#ffd27a");
            s.r(3, 29, 2, 2, "#5a3a24");
            s.r(20, 29, 2, 2, "#5a3a24");
            return s.img("#0c0606");
        });
    }

    private static BufferedImage anvil() {
        return SPR.computeIfAbsent("anvil", k -> XBarrel.rows(new String[]{
            "LLLLLLLLLLLLLL..",
            "lkkkkkkkkkkkkkLl",
            ".dkkkkkkkkkkkkd.",
            "...dkkkkkkkd....",
            "....kkkkkkk.....",
            "....lkkkkkd.....",
            "...lkkkkkkkd....",
            "..lkkkkkkkkkd...",
            "..dddddddddddd.."}, XBarrel.pal("L", "#a8acb4", "l", "#7a7e86", "k", "#4a4e56", "d", "#2a2c32"), "#0c0606"));
    }

    private void smith(Prop p, double time) {
        BufferedImage im = smithSpr();
        S(furnace((int) Math.floor(time * 7) % 3), -24, -6, 1);
        for (int i = 0; i < 3; i++) { // sparks drift up out of the chimney
            double w = (time * .6 + i * .33 + p.wob) % 1;
            M.bA(1 - w);
            P(-26 + Math.round(Math.sin(w * 8 + i * 2) * 2) * 2, -74 - Math.round(w * 13) * 2, 1, 1, w < .5 ? "#ffd27a" : "#ff8a2a");
            M.bA(1);
        }
        // finished blades stand in a rack beside the anvil
        for (int i = 0; i < 3; i++) {
            P(52 + i * 4, -34 - i * 4, 1, 15 + i * 2, i == 1 ? "#d8dce0" : "#aab0b8");
            P(50 + i * 4, -4, 3, 1, "#c89a34");
            P(52 + i * 4, -2, 1, 3, "#5a3a24");
        }
        P(48, 4, 8, 1, "#3a2416");
        S(anvil(), 28, 4, 1);
        // the blade on the anvil: white-hot where the hammer falls
        double u = ((time + p.wob) / .95) % 1; // one blow every 0.95 s: lift, fall at .5, rest
        boolean hit = u > .5 && u < .62;
        P(14, -18, 2, 1, "#5a3a24");
        P(18, -18, 9, 1, "#ff8a2a");
        P(24, -18, 6, 1, "#ffd27a");
        P(30, -18, 3, 1, hit ? "#ffffff" : "#fff8d0");
        S(im, 4, 2, 1);
        if ((time + p.wob) % 4.3 < .12) { // he blinks
            O(im, 4, 2, 4, 4, 2, 1, "#b83a2a");
            O(im, 4, 2, 8, 4, 2, 1, "#b83a2a");
        }
        // his hammer arm: up and back, then down on the blade
        double up = u < .5 ? Math.sin(u / .5 * Math.PI / 2) : u < .56 ? 1 - (u - .5) / .06 : 0;
        double sx = 12, sy = -26, hx = Math.round((30 - up * 12) / 2) * 2, hy = Math.round((-24 - up * 24) / 2) * 2;
        for (int i = 0; i <= 6; i++) {
            double q = i / 6.0;
            P(Math.round((sx + (hx - sx) * q) / 2) * 2 - 2, Math.round((sy + (hy - sy) * q) / 2) * 2, 2, 2, i < 5 ? (i % 2 == 0 ? "#b83a2a" : "#e06a4a") : "#7a5234");
        }
        P(hx - 4, hy - 4, 4, 3, "#5a5e66"); // the hammer head
        P(hx - 4, hy - 4, 4, 1, "#a8acb4");
        if (u > .5 && u < .8) { // the blow: sparks fly off the anvil
            double q = (u - .5) / .3;
            for (int i = 0; i < 9; i++) {
                double a = -Math.PI * (i + .5) / 9 + Math.sin(i * 7.3 + Math.floor((time + p.wob) / .95)) * .2, r = q * (24 + (i % 3) * 10);
                M.bA(1 - q);
                P(30 + Math.cos(a) * r, -20 + Math.sin(a) * r * .8 + q * q * 22, 1, 1, i % 3 == 0 ? "#ffffff" : i % 3 == 1 ? "#ffd27a" : "#ff8a2a");
                M.bA(1);
            }
        }
    }
}
