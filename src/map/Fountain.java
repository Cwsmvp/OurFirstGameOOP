package map;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Level 3: stone fountains in some rooms of the seaside castle. A round basin of sea water whose surface ripples where
 * the water falls in (the rings of the streams run into each other) and glitters, with a few coins on the bottom; a
 * pillar with a shell-shaped bowl that overflows in thin streams; a glowing pearl on top that throws a jet of water up.
 * The water lights its corner of the room a little (cyan). Shoot it and the jet surges, the streams gush and drops of
 * water splash out onto the floor. It blocks the way (walk around it); bullets hit the stone.
 * Everything is drawn at twice the art resolution (one pixel per map unit) so the water moves smoothly.
 */
final class Fountain {
    /** vertical squash of every horizontal circle (the 3/4 view) */
    private static final double Q = .44;
    /** basin image: size and the basin centre in it; outer / water radius; height of the front wall */
    private static final int BW = 86, BH = 62, BX = 43, BY = 26;
    private static final double ORX = 37, IRX = 31, WALL = 11;
    /** pillar image: size and the basin centre in it */
    private static final int PW = 36, PH = 54, PX = 18, PY = 48;
    /** bowl: rim radius and height above the basin water; the pearl */
    private static final double BR = 15, BOWL = 31, PEARL = 43;
    /** front layer (streams, jet, spray): size and the basin centre in it */
    private static final int FW = 64, FH = 104, FX = 32, FY = 88;

    // palettes (dark to light)
    private static final int[] STONE = pal("#161e28", "#222d3a", "#2f3c4b", "#3f4e5f", "#536476", "#6a7d91", "#8597ab", "#a3b5c6");
    private static final int[] MOSS = pal("#173029", "#22443a", "#2e5a4c", "#3c7461");
    private static final int[] WATER = pal("#082436", "#0c3550", "#114a6c", "#17618a", "#2179a3", "#3b98bf", "#76c8e2", "#bdeefa", "#effdff");
    private static final int[] PEARL_C = pal("#1d6f8e", "#3aa6c8", "#7fdaf0", "#c8f6ff", "#ffffff");
    private static final int OUT = 0xFF0E141C;

    private static int[] pal(String... h) {
        int[] r = new int[h.length];
        for (int i = 0; i < h.length; i++) {
            r[i] = Util.c(h[i]);
        }
        return r;
    }

    /** palette colour for a light level 0..1, with a checker dither only in the middle of each step (keeps it crisp) */
    private static int shade(int[] p, double l, int x, int y) {
        double v = Util.clamp(l, 0, 1) * (p.length - 1);
        int i = (int) Math.floor(v);
        double f = v - i;
        if (i < p.length - 1 && (f > .68 || (f > .36 && ((x + y) & 1) == 0))) {
            i++;
        }
        return p[Math.min(p.length - 1, i)];
    }

    /** palette colour without dithering (clean bands for the water) */
    private static int band(int[] p, double l) {
        return p[(int) Math.round(Util.clamp(l, 0, 1) * (p.length - 1))];
    }

    private static final class St {
        BufferedImage base, pillar, water, front;
        int[] wpx, fpx;
        /** where the streams land on the basin water (floor units: x, depth) */
        double[] lx, lz;
        /** coins on the bottom {x, y} in basin image pixels */
        int[][] coins;
    }

    private final Level L;
    private final GameMap gm;
    private final Random rnd = new Random();
    private final Map<Prop, St> st = new HashMap<>();
    /** drops thrown out when shot {x, y, z, vx, vy, vz, t, life}; little splashes on the floor {x, y, t} */
    private final List<double[]> drops = new ArrayList<>(), splash = new ArrayList<>();

    Fountain(Level L, GameMap gm) {
        this.L = L;
        this.gm = gm;
    }

    private double rr(double a, double b) {
        return a + rnd.nextDouble() * (b - a);
    }

    /** how hard the water surges after a shot, 0..1 */
    private static double surge(Prop p) {
        double s = Math.min(1, p.ot / .7);
        return s * s * (3 - 2 * s);
    }

    // ------------------------------------------------------------ reactions

    void poke(Prop p) {
        p.hit = .1;
        boolean fresh = p.ot < .9;
        p.ot = 1.5;
        if (!fresh) {
            return;
        }
        for (int i = 0; i < 14; i++) { // water slops over the rim
            double a = rr(0, Math.PI * 2), r = ORX - 3, v = rr(40, 110);
            drops.add(new double[]{p.x + Math.cos(a) * r, p.y - 8 + Math.sin(a) * r * Q, rr(8, 14), Math.cos(a) * v, Math.sin(a) * v * .8, rr(90, 170), 0, 2});
        }
        for (int i = 0; i < 6; i++) { // and the jet spits drops far out
            double a = rr(0, Math.PI * 2), v = rr(50, 120);
            drops.add(new double[]{p.x + rr(-3, 3), p.y - 8, PEARL + 8, Math.cos(a) * v, Math.sin(a) * v * .7, rr(60, 140), 0, 2});
        }
    }

    void update(double dt) {
        for (Iterator<double[]> it = drops.iterator(); it.hasNext(); ) {
            double[] d = it.next();
            d[6] += dt;
            d[0] += d[3] * dt;
            d[1] += d[4] * dt;
            d[5] -= 560 * dt;
            d[2] += d[5] * dt;
            if (d[2] <= 0) {
                if (!gm.solidMap(d[0], d[1], 1)) {
                    splash.add(new double[]{d[0], d[1], 0});
                }
                it.remove();
            } else if (d[6] > d[7]) {
                it.remove();
            }
        }
        for (Iterator<double[]> it = splash.iterator(); it.hasNext(); ) {
            double[] s = it.next();
            s[2] += dt;
            if (s[2] > .45) {
                it.remove();
            }
        }
        while (splash.size() > 80) {
            splash.remove(0);
        }
    }

    // ------------------------------------------------------------ pictures

    private St state(Prop p) {
        St s = st.get(p);
        if (s == null) {
            s = new St();
            Clusters.R R = Clusters.mkRng(Clusters.H2((int) p.x * 3 + 7, (int) p.y * 5 + 1));
            s.base = basin(R);
            s.pillar = pillar();
            s.water = new BufferedImage(BW, BH, BufferedImage.TYPE_INT_ARGB);
            s.wpx = ((DataBufferInt) s.water.getRaster().getDataBuffer()).getData();
            s.front = new BufferedImage(FW, FH, BufferedImage.TYPE_INT_ARGB);
            s.fpx = ((DataBufferInt) s.front.getRaster().getDataBuffer()).getData();
            s.lx = new double[STREAMS.length];
            s.lz = new double[STREAMS.length];
            for (int i = 0; i < STREAMS.length; i++) {
                double x = STREAMS[i], z = Math.sqrt(Math.max(0, BR * BR - x * x));
                s.lx[i] = x * 1.22;
                s.lz[i] = z * 1.22;
            }
            s.coins = new int[5][];
            for (int i = 0; i < s.coins.length; i++) {
                double a = R.n() * Math.PI * 2, r = 17 + R.n() * 10;
                s.coins[i] = new int[]{BX + (int) Math.round(Math.cos(a) * r), BY + (int) Math.round(Math.sin(a) * r * Q)};
            }
            st.put(p, s);
        }
        return s;
    }

    /** the x of each stream: the tips of the shell bowl's scallops */
    private static final double[] STREAMS = {-12.5, -7.5, -2.5, 2.5, 7.5, 12.5};

    /** the stone basin with its wet floor ring and shadow; the water inside is left clear */
    private static BufferedImage basin(Clusters.R R) {
        BufferedImage im = new BufferedImage(BW, BH, BufferedImage.TYPE_INT_ARGB);
        int[] px = ((DataBufferInt) im.getRaster().getDataBuffer()).getData();
        boolean[] solid = new boolean[BW * BH], hole = new boolean[BW * BH];
        double ory = ORX * Q, iry = IRX * Q;
        int sd = (int) (R.n() * 1000);
        for (int y = 0; y < BH; y++) {
            for (int x = 0; x < BW; x++) {
                double X = x + .5 - BX, Y = y + .5 - BY;
                int o = y * BW + x, c = 0;
                // wet floor around it and the contact shadow
                double wr = Math.pow(X / (ORX + 6), 2) + Math.pow((Y - 9) / (ory + 9), 2), sh = Math.pow((X - 2) / (ORX + 2), 2) + Math.pow((Y - 14) / 9.5, 2);
                if (wr < 1 + .18 * Util.vn(x, y, 4, sd)) {
                    c = Util.a(0x061420, .3);
                }
                if (sh < 1) {
                    c = Util.a(0x000000, .42 + .2 * (1 - sh));
                }
                double ro = Math.pow(X / ORX, 2) + Math.pow(Y / ory, 2), ri = Math.pow(X / IRX, 2) + Math.pow(Y / iry, 2);
                double yTop = Math.abs(X) <= ORX ? ory * Math.sqrt(1 - Math.pow(X / ORX, 2)) : -1e9;
                if (ri < 1) {
                    hole[o] = true;
                    c = 0;
                } else if (ro <= 1) { // the rim's top face
                    double a = Math.atan2(Y / Q, X), l = .66 + .16 * (Y / ory) - .1 * (X / ORX);
                    double seam = ((a / (Math.PI * 2) * 14 + 100) % 1);
                    if (seam < .07) {
                        l -= .2;
                    }
                    if (ro > .9 && Y < 0) {
                        l -= .08;
                    }
                    if (ri < 1.12 && Y < 0) {
                        l -= .25; // the back inner edge is in shadow
                    } else if (ri < 1.1 && Y > 0) {
                        l += .2; // the wet front lip catches the light
                    }
                    if (ro > .93 && Y > 0) {
                        l += .1;
                    }
                    c = shade(STONE, l, x, y);
                    solid[o] = true;
                } else if (Math.abs(X) <= ORX && Y > yTop && Y < yTop + WALL) { // the front wall
                    double nx = X / ORX, nz = Math.sqrt(Math.max(0, 1 - nx * nx)), d = (Y - yTop) / WALL;
                    double l = .2 + .62 * Math.max(0, -.55 * nx + .76 * nz) - .22 * d;
                    double th = Math.asin(Util.clamp(nx, -1, 1));
                    int row = d < .5 ? 0 : 1;
                    if (Math.abs(d - .5) < .07) {
                        l -= .16;
                    }
                    if (((th / Math.PI * 8 + row * .5 + 100) % 1) < .08) {
                        l -= .16;
                    }
                    if (Y - yTop < 1) {
                        l += .14;
                    }
                    if (d > .62 && Util.vn(x, y, 3, sd + 5) > .18) {
                        c = shade(MOSS, .2 + .6 * (1 - d) + .3 * Math.max(0, -nx), x, y);
                    } else {
                        c = shade(STONE, l, x, y);
                    }
                    solid[o] = true;
                }
                px[o] = c;
            }
        }
        // a dark outline around the stone (not around the water)
        int[] out = px.clone();
        for (int y = 0; y < BH; y++) {
            for (int x = 0; x < BW; x++) {
                int o = y * BW + x;
                if (solid[o] || hole[o]) {
                    continue;
                }
                boolean n = (x > 0 && solid[o - 1]) || (x < BW - 1 && solid[o + 1]) || (y > 0 && solid[o - BW]) || (y < BH - 1 && solid[o + BW]);
                if (n) {
                    out[o] = OUT;
                }
            }
        }
        System.arraycopy(out, 0, px, 0, px.length);
        // two little shells on the wall and a starfish on the rim
        for (int i = 0; i < 2; i++) {
            double X = (i == 0 ? -1 : 1) * (8 + R.n() * 18);
            int x = (int) Math.round(BX + X), y = (int) Math.round(BY + ory * Math.sqrt(1 - Math.pow(X / ORX, 2)) + 4 + R.n() * 4);
            put(px, x, y, 0xFFE2D4BC);
            put(px, x + 1, y, 0xFFE2D4BC);
            put(px, x - 1, y + 1, 0xFFB8A288);
            put(px, x, y + 1, 0xFFD0BCA0);
            put(px, x + 1, y + 1, 0xFFD0BCA0);
            put(px, x + 2, y + 1, 0xFFB8A288);
        }
        int sx = BX + 22 + (int) (R.n() * 6), sy = BY + 9;
        int[][] star = {{0, -2}, {0, -1}, {-2, 0}, {-1, 0}, {0, 0}, {1, 0}, {2, 0}, {-1, 1}, {1, 1}, {-2, 2}, {2, 2}};
        for (int[] q : star) {
            put(px, sx + q[0], sy + q[1], q[1] > 0 ? 0xFFB8502A : 0xFFE0783A);
        }
        put(px, sx, sy, 0xFFF0A060);
        return im;
    }

    private static void put(int[] px, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < BW && y < BH) {
            px[y * BW + x] = c;
        }
    }

    /** the pillar: a foot in the water, a column, the scalloped shell bowl and the pearl on its little stem */
    private static BufferedImage pillar() {
        BufferedImage im = new BufferedImage(PW, PH, BufferedImage.TYPE_INT_ARGB);
        int[] px = ((DataBufferInt) im.getRaster().getDataBuffer()).getData();
        boolean[] solid = new boolean[PW * PH];
        double bry = BR * Q;
        for (int y = 0; y < PH; y++) {
            for (int x = 0; x < PW; x++) {
                double X = x + .5 - PX, Y = y + .5 - PY;
                int o = y * PW + x, c = 0;
                // foot (radius 7, 3 high, standing in the water)
                double fty = -3, fr = 7;
                double fTop = Math.pow(X / fr, 2) + Math.pow((Y - fty) / (fr * Q), 2);
                boolean inFootWall = Math.abs(X) <= fr && Y > fty && Y < fty + 3 + fr * Q * Math.sqrt(Math.max(0, 1 - Math.pow(X / fr, 2)));
                // column (radius 4.5) from the foot up to the bowl
                double cr = 4.5;
                boolean inCol = Math.abs(X) <= cr && Y > -BOWL + 6 && Y <= fty;
                // bowl: rim ellipse at -BOWL, the shell underside below its front half
                double rim = Math.pow(X / BR, 2) + Math.pow((Y + BOWL) / bry, 2);
                double wat = Math.pow(X / (BR - 2.5), 2) + Math.pow((Y + BOWL + .5) / ((BR - 2.5) * Q), 2);
                boolean under = Math.abs(X) <= BR && Y > -BOWL && Y < -BOWL + (bry + 6.5) * Math.pow(Math.max(0, 1 - Math.pow(X / BR, 2)), .55);
                // little stem and the pearl
                boolean stem = Math.abs(X) <= 1.6 && Y > -PEARL + 2 && Y <= -BOWL - 1;
                double pr = Math.hypot(X, Y + PEARL);
                if (pr <= 3.2) {
                    double nx = X / 3.2, ny = (Y + PEARL) / 3.2, nz = Math.sqrt(Math.max(0, 1 - nx * nx - ny * ny));
                    c = shade(PEARL_C, .25 + .75 * Math.max(0, -.45 * nx - .55 * ny + .7 * nz), x, y);
                    solid[o] = true;
                } else if (stem) {
                    c = shade(STONE, .45 - .2 * X / 1.6, x, y);
                    solid[o] = true;
                } else if (wat < 1) {
                    double l = .45 + .25 * ((Y + BOWL) / bry) - .15 * Math.abs(X) / BR;
                    c = shade(WATER, l, x, y);
                    solid[o] = true;
                } else if (rim <= 1) {
                    double l = .7 + .18 * ((Y + BOWL) / bry) - .1 * (X / BR);
                    if (Y + BOWL < 0 && wat < 1.25) {
                        l -= .22;
                    }
                    c = shade(STONE, l, x, y);
                    solid[o] = true;
                } else if (under) {
                    double ly = Y + BOWL, yE = bry * Math.sqrt(Math.max(0, 1 - Math.pow(X / BR, 2)));
                    double nx = X / BR, nz = Math.sqrt(Math.max(0, 1 - nx * nx));
                    double l = .28 + .55 * Math.max(0, -.55 * nx + .76 * nz) - .22 * Math.max(0, (ly - yE) / 7);
                    double phi = Math.atan2(Y + BOWL - 9, X); // ribs fan out from the foot of the shell
                    if (Math.cos((phi + Math.PI / 2) * 11) > .62) {
                        l -= .14;
                    }
                    if (ly - yE < 1.3) {
                        l += .16; // the lip
                    }
                    c = shade(STONE, l, x, y);
                    solid[o] = true;
                } else if (inCol) {
                    double nx = X / cr, nz = Math.sqrt(Math.max(0, 1 - nx * nx));
                    double l = .22 + .6 * Math.max(0, -.55 * nx + .76 * nz);
                    if (((int) Math.floor(Y + 100) % 7) == 0) {
                        l -= .1;
                    }
                    c = shade(STONE, l, x, y);
                    solid[o] = true;
                } else if (fTop <= 1) {
                    c = shade(STONE, .62 - .1 * X / fr, x, y);
                    solid[o] = true;
                } else if (inFootWall) {
                    double nx = X / fr, nz = Math.sqrt(Math.max(0, 1 - nx * nx));
                    c = shade(STONE, .25 + .5 * Math.max(0, -.55 * nx + .76 * nz), x, y);
                    solid[o] = true;
                }
                px[o] = c;
            }
        }
        int[] out = px.clone();
        for (int y = 0; y < PH; y++) {
            for (int x = 0; x < PW; x++) {
                int o = y * PW + x;
                if (solid[o]) {
                    continue;
                }
                boolean n = (x > 0 && solid[o - 1]) || (x < PW - 1 && solid[o + 1]) || (y > 0 && solid[o - PW]) || (y < PH - 1 && solid[o + PW]);
                double Y = y + .5 - PY;
                if (n && Y < -1) { // no outline where the foot meets the water
                    out[o] = OUT;
                }
            }
        }
        // the water line around the foot
        for (int x = 0; x < PW; x++) {
            double X = x + .5 - PX;
            if (Math.abs(X) <= 7.5) {
                int y = (int) Math.round(PY + 0 + 7 * Q * Math.sqrt(Math.max(0, 1 - Math.pow(X / 7.5, 2))));
                if (y >= 0 && y < PH) {
                    out[y * PW + x] = (x & 1) == 0 ? WATER[7] : WATER[6];
                }
            }
        }
        System.arraycopy(out, 0, px, 0, px.length);
        return im;
    }

    // ------------------------------------------------------------ live water

    /** the basin's water surface: rings from every stream run into each other, crests glitter, coins on the bottom */
    private void renderWater(St s, double time, double sg, double ph) {
        int[] w = s.wpx;
        double iry = IRX * Q, sp = 5.2 + 3.5 * sg, amp = 1 + .6 * sg;
        for (int y = 0; y < BH; y++) {
            for (int x = 0; x < BW; x++) {
                double X = x + .5 - BX, Y = y + .5 - BY;
                int o = y * BW + x;
                double ri = Math.pow(X / IRX, 2) + Math.pow(Y / iry, 2);
                if (ri >= 1) {
                    w[o] = 0;
                    continue;
                }
                double Z = Y / Q, h = 0, dmin = 1e9;
                int kmin = 0;
                for (int k = 0; k < s.lx.length; k++) {
                    double dx = X - s.lx[k], dz = Z - s.lz[k], d = Math.sqrt(dx * dx + dz * dz);
                    h += Math.sin(d * .78 - time * sp + k * 1.7 + ph) * (1 / (1 + d * .085 + d * d * .0036));
                    if (d < dmin) {
                        dmin = d;
                        kmin = k;
                    }
                }
                h = h * .42 * amp + .25 * Math.sin(X * .21 + Z * .13 + time * 1.3 + ph);
                double r = Math.hypot(X, Z), l = .5 + .1 * (Y / iry) - .08 * (X / IRX);
                if (Y < 0 && ri > .74) {
                    l -= .26 * (ri - .74) / .26 + .1; // the rim's shadow on the back of the water
                }
                if (h > .62) {
                    l += .2;
                } else if (h > .3) {
                    l += .09;
                } else if (h < -.55) {
                    l -= .08;
                }
                int c = band(WATER, l);
                // foam where the streams hit
                if (dmin < 2.6 + sg * 1.5 && ((Util.hash(x * 7 + (int) (time * 14), y * 13 + kmin) & 3) != 0)) {
                    c = WATER[dmin < 1.4 ? 8 : 7];
                }
                if (h > .5 && (Util.hash(x * 31 + (int) Math.floor(time * 7 + (x ^ y) * .13), y * 17) % 37) == 0) {
                    c = WATER[8]; // glints on the crests
                }
                if (r < 9) {
                    c = band(WATER, l - .05);
                }
                w[o] = c;
            }
        }
        for (int[] cn : s.coins) { // coins on the bottom, seen through the water
            int o = cn[1] * BW + cn[0];
            if (o >= 0 && o + 1 < w.length && w[o] != 0 && w[o + 1] != 0) {
                w[o] = 0xFF8C7A3C;
                w[o + 1] = 0xFF6E6032;
                if (((int) Math.floor(time * 1.7 + cn[0] * .3) % 5) == 0) {
                    w[o] = 0xFFE8D890;
                }
            }
        }
    }

    /** blend a colour into the front layer (keeps the streams see-through) */
    private void fblend(St s, double X, double Y, int rgb, double a) {
        int x = (int) Math.floor(X + FX), y = (int) Math.floor(Y + FY);
        if (x < 0 || y < 0 || x >= FW || y >= FH || a <= 0) {
            return;
        }
        int o = y * FW + x, d = s.fpx[o];
        double da = (d >>> 24) / 255.0, na = a + da * (1 - a);
        if (na <= 0) {
            return;
        }
        int r = (int) Math.round((((rgb >> 16) & 255) * a + ((d >> 16) & 255) * da * (1 - a)) / na);
        int g = (int) Math.round((((rgb >> 8) & 255) * a + ((d >> 8) & 255) * da * (1 - a)) / na);
        int b = (int) Math.round(((rgb & 255) * a + (d & 255) * da * (1 - a)) / na);
        s.fpx[o] = ((int) Math.round(na * 255) << 24) | (r << 16) | (g << 8) | b;
    }

    /** the streams pouring from the bowl, the jet over the pearl and its spray (coordinates from the basin centre) */
    private void renderFront(St s, Prop p, double time, double sg) {
        java.util.Arrays.fill(s.fpx, 0);
        double flow = 52 + 50 * sg;
        for (int k = 0; k < STREAMS.length; k++) {
            double x0 = STREAMS[k], z0 = Math.sqrt(Math.max(0, BR * BR - x0 * x0));
            double yA = -BOWL + z0 * Q + 1.5, xL = s.lx[k], yB = s.lz[k] * Q;
            int n = (int) Math.ceil(yB - yA);
            for (int i = 0; i <= n; i++) {
                double u = i / (double) Math.max(1, n), X = x0 + (xL - x0) * u * u, Y = yA + i;
                double stripe = ((Y - time * flow + k * 3.1) % 7 + 7) % 7;
                int c = stripe < 1.6 ? WATER[8] : stripe < 3.5 ? WATER[7] : WATER[6];
                double a = .62 + .2 * sg + (stripe < 1.6 ? .25 : 0);
                fblend(s, X, Y, c & 0xFFFFFF, Math.min(1, a));
                if (Math.abs(x0) < 10 || sg > .3) {
                    fblend(s, X + (x0 < 0 ? -1 : 1), Y, WATER[6] & 0xFFFFFF, .38 + .3 * sg);
                }
            }
            // a little splash where it lands
            for (int i = 0; i < 3; i++) {
                double u = ((time * 2.6 + i / 3.0 + k * .37) % 1);
                double sx = xL + (i - 1) * (1.5 + u * 2.5), sy = yB - 1 - Math.sin(u * Math.PI) * (2.5 + 3 * sg);
                fblend(s, sx, sy, WATER[8] & 0xFFFFFF, .8 * (1 - u));
            }
        }
        // the lip of the bowl shines where the water runs over it
        for (double x = -BR + 1; x <= BR - 1; x += 1) {
            double y = -BOWL + Q * Math.sqrt(BR * BR - x * x) + .5;
            if (((int) Math.floor(x + time * 9) & 3) == 0) {
                fblend(s, x, y, WATER[8] & 0xFFFFFF, .7);
            }
        }
        // the jet over the pearl
        double top = -PEARL - 4, hj = 12 + 2.2 * Math.sin(time * 2.7 + p.wob) + 20 * sg;
        for (int i = 0; i < hj; i++) {
            double Y = top - i, stripe = ((Y + time * 90) % 6 + 6) % 6, a = i > hj - 3 ? .5 : .9;
            fblend(s, -1, Y, (stripe < 2 ? WATER[8] : WATER[7]) & 0xFFFFFF, a);
            fblend(s, 0, Y, (stripe < 2 ? WATER[7] : WATER[8]) & 0xFFFFFF, a);
            if (i < hj * .6) {
                fblend(s, i % 2 == 0 ? -2 : 1, Y, WATER[6] & 0xFFFFFF, .35);
            }
        }
        // spray falling back into the bowl
        int N = 16 + (int) (12 * sg);
        for (int i = 0; i < N; i++) {
            long hsh = Util.hash(i * 17 + 3, (int) (p.wob * 100));
            double r1 = (hsh & 1023) / 1023.0, r2 = ((hsh >> 10) & 1023) / 1023.0, r3 = ((hsh >> 20) & 1023) / 1023.0;
            double life = .55 + .25 * r3, u = ((time / life + i / (double) N + r1) % 1);
            double t = u * life, vx = (r2 - .5) * (30 + 40 * sg), vy = -(26 + 34 * r1) * (1 + .6 * sg);
            double X = vx * t, Y = top - hj + vy * t + .5 * 260 * t * t;
            double floorY = Math.abs(X) < BR - 3 ? -BOWL - 1 : Q * Math.sqrt(Math.max(0, IRX * IRX - X * X)) * .5;
            if (Y > floorY) {
                continue;
            }
            fblend(s, X, Y, WATER[8] & 0xFFFFFF, .95);
            fblend(s, X, Y - 1, WATER[7] & 0xFFFFFF, .5);
        }
        // mist rising off the falling water
        for (int i = 0; i < 7; i++) {
            double u = ((time * .35 + i / 7.0 + p.wob) % 1), k = s.lx[i % s.lx.length];
            double X = k + Math.sin(u * 6 + i) * 3, Y = s.lz[i % s.lz.length] * Q - 3 - u * 22;
            fblend(s, X, Y, 0xDFF8FF, .32 * Math.sin(u * Math.PI));
        }
        // a sparkle on the bowl water now and then
        double gp = (time * .9 + p.wob) % 1;
        if (gp < .3) {
            double X = Math.sin(time * .7 + p.wob) * 8, Y = -BOWL - .5 + Math.cos(time * .9) * 2;
            double a = Math.sin(gp / .3 * Math.PI);
            fblend(s, X, Y, 0xFFFFFF, a);
            fblend(s, X - 1, Y, 0xBDEEFA, a * .6);
            fblend(s, X + 1, Y, 0xBDEEFA, a * .6);
        }
    }

    // ------------------------------------------------------------ drawing

    void draw(MapRenderer M, Prop p, double x, double time) {
        St s = state(p);
        double sg = surge(p), cx = Math.round(x), cy = Math.round(p.y - 8);
        M.imgW(s.base, cx - BX, cy - BY, BW, BH, 1, false);
        renderWater(s, time, sg, p.wob);
        M.imgW(s.water, cx - BX, cy - BY, BW, BH, 1, false);
        M.imgW(s.pillar, cx - PX, cy - PY, PW, PH, 1, false);
        renderFront(s, p, time, sg);
        M.imgW(s.front, cx - FX, cy - FY, FW, FH, 1, false);
    }

    /** drops thrown out by a shot and the little splashes where they land */
    void drawFx(MapRenderer M) {
        for (double[] d : drops) {
            if (!M.inViewW(d[0], d[1], 20)) {
                continue;
            }
            M.hRa(d[0] - 1, d[1] - d[2] - 1, 2, 2, "#bdeefa", .95);
            M.hRa(d[0] - d[3] * .02, d[1] - d[2] + d[5] * .02, 1, 1, "#76c8e2", .7);
            M.hRa(d[0] - 1, d[1], 2, 1, "#000000", .25);
        }
        for (double[] s : splash) {
            if (!M.inViewW(s[0], s[1], 12)) {
                continue;
            }
            double u = s[2] / .45, r = 1.5 + u * 6, a = (1 - u) * .8;
            for (int i = 0; i < 10; i++) {
                double an = i * Math.PI / 5;
                M.hRa(s[0] + Math.cos(an) * r, s[1] + Math.sin(an) * r * .5, 1, 1, "#9fe2f4", a);
            }
            if (u < .5) {
                M.hRa(s[0] - 1, s[1] - 2 - u * 6, 2, 2, "#effdff", 1 - u * 2);
            }
        }
    }

    void glows(MapRenderer M, MapRenderer.GlowFn glow, double time) {
        for (Prop p : L.props) {
            if (!"fountain".equals(p.kind) || !M.inViewW(p.x, p.y, 90)) {
                continue;
            }
            double sg = surge(p), pu = .5 + .5 * Math.sin(time * 1.6 + p.wob);
            glow.at(p.x, p.y - 10, 62, 0x3FC8F0, .13 + .06 * pu + .1 * sg);
            glow.at(p.x, p.y - 8 - PEARL, 18 + 6 * sg, 0xC8F6FF, .4 + .15 * pu);
        }
    }

    void holes(MapRenderer M, Ambient.HoleFn f) {
        for (Prop p : L.props) {
            if ("fountain".equals(p.kind) && M.inViewW(p.x, p.y, 140)) {
                f.at(p.x, p.y - 16, 100 + 24 * surge(p), .72);
            }
        }
    }
}
