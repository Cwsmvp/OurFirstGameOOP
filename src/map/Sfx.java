package map;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * The map's own sounds, made in code like its pictures (no sound files): every sound is synthesised once from noise and
 * tones, three slightly different takes each, and played through one small software mixer on its own thread.
 * If the computer has no sound device the map simply stays silent.
 */
final class Sfx {
    static final int RATE = 22050;
    private static final int TAKES = 3, VOICES = 28;
    private static final Map<String, short[]> CACHE = new ConcurrentHashMap<>();
    private static Sfx inst;
    private static boolean failed;

    private static final class Voice {
        final short[] s;
        final float vol;
        int pos;

        Voice(short[] s, float vol) {
            this.s = s;
            this.vol = vol;
        }
    }

    private final List<Voice> voices = new ArrayList<>();
    private SourceDataLine line;

    private Sfx() {
    }

    /** play a sound at this loudness (0..1) */
    static void play(String id, double vol) {
        if (vol < .02 || failed) {
            return;
        }
        Sfx m = mixer();
        if (m == null) {
            return;
        }
        short[] s = take(id, (int) (Math.random() * TAKES));
        if (s == null) {
            return;
        }
        synchronized (m.voices) {
            if (m.voices.size() >= VOICES) {
                m.voices.remove(0);
            }
            m.voices.add(new Voice(s, (float) Math.min(1, vol)));
        }
    }

    private static synchronized Sfx mixer() {
        if (inst != null || failed) {
            return inst;
        }
        try {
            AudioFormat f = new AudioFormat(RATE, 16, 1, true, false);
            SourceDataLine l = AudioSystem.getSourceDataLine(f);
            l.open(f, 4096);
            l.start();
            Sfx m = new Sfx();
            m.line = l;
            Thread t = new Thread(m::run, "map-sfx");
            t.setDaemon(true);
            t.start();
            inst = m;
        } catch (Throwable e) { // no sound device (or no permission): stay silent
            failed = true;
        }
        return inst;
    }

    private void run() {
        int n = 512;
        float[] mix = new float[n];
        byte[] out = new byte[n * 2];
        while (true) {
            java.util.Arrays.fill(mix, 0);
            synchronized (voices) {
                for (int i = voices.size() - 1; i >= 0; i--) {
                    Voice v = voices.get(i);
                    int k = Math.min(n, v.s.length - v.pos);
                    for (int j = 0; j < k; j++) {
                        mix[j] += v.s[v.pos + j] * v.vol;
                    }
                    v.pos += k;
                    if (v.pos >= v.s.length) {
                        voices.remove(i);
                    }
                }
            }
            for (int j = 0; j < n; j++) { // a soft limiter, so many sounds at once never crackle
                double x = mix[j] / 32768.0;
                x = x / (1 + Math.abs(x) * .6);
                int q = (int) Math.round(Math.max(-1, Math.min(1, x)) * 32000);
                out[j * 2] = (byte) q;
                out[j * 2 + 1] = (byte) (q >> 8);
            }
            line.write(out, 0, out.length);
        }
    }

    /** the samples of one take of a sound (also used to put the sound into the demo videos) */
    static short[] take(String id, int k) {
        String key = id + "#" + Math.floorMod(k, TAKES);
        short[] s = CACHE.get(key);
        if (s == null) {
            float[] f = make(id, new Random(id.hashCode() * 31L + k));
            if (f == null) {
                return null;
            }
            s = new short[f.length];
            float peak = 1e-6f;
            for (float v : f) {
                peak = Math.max(peak, Math.abs(v));
            }
            float g = (peak > 1 ? 1 / peak : 1) * gain(id);
            for (int i = 0; i < f.length; i++) {
                s[i] = (short) Math.round(f[i] * g * 26000);
            }
            CACHE.put(key, s);
        }
        return s;
    }

    /** how loud each sound is next to the others: bullets ticking quietly, explosions the loudest */
    private static float gain(String id) {
        if (id.startsWith("hit_")) {
            return .55f;
        }
        switch (id) {
            case "debris": case "candy": case "bones": case "book": case "crab": case "rustle": return .6f;
            case "laser": return .42f;
            case "boom": case "cannon": case "thunder": case "shelf_crash": case "kraken_slam": return 1f;
            default: return .82f;
        }
    }

    // ------------------------------------------------------------------ building blocks

    private static float[] buf(double sec) {
        return new float[(int) (sec * RATE)];
    }

    /** envelope: rises in atk seconds, then dies away with time constant dec */
    private static double env(double t, double atk, double dec) {
        return t < atk ? t / atk : Math.exp(-(t - atk) / dec);
    }

    /** filtered noise from t0 for dur seconds; the low-pass cut-off slides from c0 to c1 Hz */
    private static void noise(float[] b, Random r, double t0, double dur, double c0, double c1, double amp, double atk, double dec) {
        int i0 = (int) (t0 * RATE), n = (int) (dur * RATE);
        double y = 0, y2 = 0;
        for (int i = 0; i < n && i0 + i < b.length; i++) {
            double t = i / (double) RATE, u = t / dur, c = c0 * Math.pow(c1 / c0, u), a = 1 - Math.exp(-2 * Math.PI * c / RATE);
            y += a * (r.nextDouble() * 2 - 1 - y);
            y2 += a * (y - y2);
            if (i0 + i >= 0) {
                b[i0 + i] += (float) (y2 * amp * 2.2 * env(t, atk, dec) * Math.min(1, (dur - t) * 60));
            }
        }
    }

    /** a tone sliding from f0 to f1 Hz. wave 0 sine, 1 square, 2 triangle, 3 saw */
    private static void tone(float[] b, double t0, double dur, double f0, double f1, double amp, int wave, double atk, double dec) {
        int i0 = (int) (t0 * RATE), n = (int) (dur * RATE);
        double ph = 0;
        for (int i = 0; i < n && i0 + i < b.length; i++) {
            double t = i / (double) RATE, f = f0 * Math.pow(f1 / f0, t / dur);
            ph += f / RATE;
            double p = ph - Math.floor(ph), v = wave == 0 ? Math.sin(ph * 2 * Math.PI) : wave == 1 ? (p < .5 ? .7 : -.7) : wave == 2 ? 4 * Math.abs(p - .5) - 1 : (2 * p - 1) * .8;
            if (i0 + i >= 0) {
                b[i0 + i] += (float) (v * amp * env(t, atk, dec) * Math.min(1, (dur - t) * 80));
            }
        }
    }

    /** struck metal or glass: a few partials that do not fit a scale, the high ones dying first */
    private static void ring(float[] b, double t0, double dur, double f, double amp, double dec, double... ratios) {
        for (int k = 0; k < ratios.length; k++) {
            tone(b, t0, dur, f * ratios[k], f * ratios[k] * .998, amp / (1 + k * .6), 0, .001, dec / (1 + k * .5));
        }
    }

    private static void clicks(float[] b, Random r, double t0, double span, int n, double f0, double f1, double amp, double len) {
        for (int i = 0; i < n; i++) {
            double t = t0 + r.nextDouble() * span, f = f0 + r.nextDouble() * (f1 - f0);
            tone(b, t, len, f, f * .8, amp * (.6 + r.nextDouble() * .4), 2, .0005, len / 3);
            noise(b, r, t, len * .6, 4000, 1500, amp * .5, .0005, len / 5);
        }
    }

    /** a rumble that wobbles in loudness, like something heavy and rough */
    private static void grind(float[] b, Random r, double t0, double dur, double cut, double amp) {
        float[] g = new float[b.length];
        noise(g, r, t0, dur, cut, cut * .7, amp, .05, dur * 2);
        for (int i = 0; i < b.length; i++) {
            double t = i / (double) RATE;
            b[i] += g[i] * (float) (.55 + .45 * Math.sin(t * 2 * Math.PI * (13 + 5 * Math.sin(t * 7))));
        }
    }

    // ------------------------------------------------------------------ the sounds

    private static float[] make(String id, Random r) {
        double p = .92 + r.nextDouble() * .16; // each take a little higher or lower
        float[] b;
        switch (id) {
            // ---- bullets striking things
            case "hit_wall":
            case "hit_stone":
                b = buf(.12);
                noise(b, r, 0, .1, 3200 * p, 600, .55, .001, .02);
                tone(b, 0, .05, 700 * p, 380 * p, .25, 2, .001, .015);
                return b;
            case "hit_door":
                b = buf(.3);
                noise(b, r, 0, .2, 1800 * p, 300, .5, .001, .03);
                tone(b, 0, .25, 150 * p, 90 * p, .6, 0, .002, .06);
                ring(b, 0, .25, 520 * p, .12, .06, 1, 2.4);
                return b;
            case "hit_soft":
                b = buf(.1);
                noise(b, r, 0, .08, 1400 * p, 400, .5, .001, .02);
                tone(b, 0, .06, 220 * p, 140 * p, .3, 0, .001, .02);
                return b;
            case "hit_wood":
                b = buf(.14);
                tone(b, 0, .12, 340 * p, 230 * p, .55, 2, .001, .03);
                noise(b, r, 0, .05, 3000, 900, .35, .001, .01);
                return b;
            case "hit_metal":
                b = buf(.45);
                noise(b, r, 0, .02, 6000, 3000, .3, .0005, .004);
                ring(b, 0, .45, 880 * p, .4, .12, 1, 1.47, 2.31, 3.1);
                return b;
            case "hit_bone":
                b = buf(.12);
                clicks(b, r, 0, .02, 2, 1300 * p, 1900 * p, .45, .035);
                return b;
            case "hit_leaf":
                b = buf(.18);
                noise(b, r, 0, .16, 5500, 2500, .3, .005, .05);
                return b;
            case "hit_clay":
                b = buf(.14);
                tone(b, 0, .1, 460 * p, 360 * p, .45, 0, .001, .03);
                noise(b, r, 0, .06, 2600, 800, .3, .001, .015);
                return b;
            case "hit_glass":
                b = buf(.25);
                ring(b, 0, .25, 2400 * p, .3, .05, 1, 1.52, 2.2);
                return b;
            // ---- things breaking
            case "break_wood":
                b = buf(.45);
                noise(b, r, 0, .35, 2600 * p, 400, .7, .001, .08);
                clicks(b, r, .01, .22, 5, 250 * p, 520 * p, .45, .06);
                return b;
            case "break_stone":
                b = buf(.6);
                noise(b, r, 0, .55, 1400 * p, 160, .8, .002, .14);
                clicks(b, r, .03, .4, 7, 500, 1100, .3, .04);
                return b;
            case "break_clay":
                b = buf(.45);
                noise(b, r, 0, .3, 3400 * p, 600, .6, .001, .06);
                clicks(b, r, 0, .3, 6, 520 * p, 900 * p, .5, .05);
                return b;
            case "break_glass":
                b = buf(.5);
                noise(b, r, 0, .2, 7000, 3000, .4, .0005, .03);
                for (int i = 0; i < 7; i++) {
                    ring(b, r.nextDouble() * .3, .2, 1900 + r.nextDouble() * 2200, .22, .04, 1, 1.6);
                }
                return b;
            case "break_soft": // a pumpkin bursting: wet and squelchy
                b = buf(.35);
                noise(b, r, 0, .25, 900 * p, 250, .7, .002, .06);
                tone(b, 0, .2, 210 * p, 80 * p, .5, 0, .002, .06);
                return b;
            case "break_bone":
                b = buf(.45);
                clicks(b, r, 0, .35, 9, 900 * p, 2000 * p, .5, .04);
                return b;
            case "break_leaf":
                b = buf(.4);
                noise(b, r, 0, .35, 5000, 1800, .45, .01, .1);
                return b;
            case "break_metal":
                b = buf(.8);
                ring(b, 0, .8, 420 * p, .5, .25, 1, 1.38, 2.05, 2.9);
                noise(b, r, 0, .06, 5000, 1500, .4, .0005, .015);
                return b;
            case "shelf_crash":
                b = buf(1.1);
                noise(b, r, 0, .9, 1600, 140, .9, .003, .25);
                clicks(b, r, .05, .7, 10, 180, 420, .45, .07);
                for (int i = 0; i < 6; i++) {
                    noise(b, r, .1 + r.nextDouble() * .8, .07, 700, 300, .4, .001, .02);
                }
                return b;
            // ---- loose things knocked about
            case "candy":
                b = buf(.22);
                for (int i = 0; i < 4; i++) {
                    double t = r.nextDouble() * .14, f = (2000 + r.nextDouble() * 1400) * p;
                    ring(b, t, .08, f, .18, .02, 1, 2.7);
                }
                return b;
            case "bones":
                b = buf(.18);
                clicks(b, r, 0, .12, 3, 1000 * p, 1700 * p, .35, .03);
                return b;
            case "book":
                b = buf(.14);
                noise(b, r, 0, .1, 700 * p, 250, .55, .002, .03);
                tone(b, 0, .08, 170 * p, 110 * p, .3, 0, .002, .02);
                return b;
            case "debris":
                b = buf(.1);
                clicks(b, r, 0, .05, 2, 1800, 3000, .2, .02);
                return b;
            // ---- explosions
            case "boom":
                b = buf(1.6);
                noise(b, r, 0, 1.5, 3000 * p, 90, 1, .002, .5);
                tone(b, 0, 1.2, 85 * p, 32 * p, .9, 0, .003, .4);
                noise(b, r, 0, .05, 8000, 4000, .5, .0005, .01);
                return b;
            case "pop": // a barrel bursting open, a cannonball landing
                b = buf(.7);
                noise(b, r, 0, .6, 2200 * p, 200, .8, .002, .14);
                tone(b, 0, .4, 160 * p, 55 * p, .7, 0, .002, .1);
                return b;
            case "bats":
                b = buf(1.0);
                for (int i = 0; i < 14; i++) { // many wings beating
                    double t = r.nextDouble() * .75;
                    for (int k = 0; k < 4; k++) {
                        noise(b, r, t + k * .045, .03, 1800, 900, .25, .003, .01);
                    }
                    if (i % 4 == 0) {
                        tone(b, t, .05, 3800 + r.nextDouble() * 1500, 3000, .08, 0, .002, .015);
                    }
                }
                return b;
            case "dracula": // a deep slow laugh: three breaths of a growling voice
                b = buf(1.3);
                for (int i = 0; i < 4; i++) {
                    double t = .05 + i * .26, f = (118 - i * 9) * p;
                    tone(b, t, .2, f, f * .92, .5, 3, .02, .08);
                    tone(b, t, .2, f * 2, f * 1.84, .2, 2, .02, .07);
                    noise(b, r, t, .18, 900, 500, .2, .02, .06);
                }
                return b;
            case "laser": // the Count's eyes: a hot buzzing hum for the whole sweep
                b = buf(1.9);
                for (int i = 0; i < b.length; i++) {
                    double t = i / (double) RATE, f = 210 + 14 * Math.sin(t * 2 * Math.PI * 6), ph = t * f;
                    double v = ((ph - Math.floor(ph)) * 2 - 1) * .35 + Math.sin(ph * 4 * Math.PI) * .25 + Math.sin(ph * 6.02 * Math.PI) * .12;
                    b[i] += (float) (v * Math.min(1, t * 20) * Math.min(1, (1.9 - t) * 6));
                }
                noise(b, r, 0, 1.9, 4000, 4000, .12, .05, 9);
                return b;
            case "pumpkin_hop":
                b = buf(.2);
                tone(b, 0, .16, 180 * p, 420 * p, .45, 0, .005, .08);
                return b;
            case "chomp": // the man-eating flower bites
                b = buf(.3);
                noise(b, r, 0, .05, 2500, 600, .7, .001, .015);
                noise(b, r, .09, .05, 2200, 500, .8, .001, .015);
                tone(b, .09, .16, 130 * p, 70 * p, .5, 1, .002, .05);
                return b;
            case "creepers": // thorny creepers shooting over the floor
                b = buf(.9);
                noise(b, r, 0, .85, 3500, 1400, .4, .03, .4);
                clicks(b, r, .05, .7, 8, 300, 700, .25, .05);
                return b;
            case "splash":
                b = buf(.8);
                noise(b, r, 0, .6, 3500 * p, 400, .7, .005, .15);
                for (int i = 0; i < 6; i++) {
                    double t = .05 + r.nextDouble() * .5, f = 500 + r.nextDouble() * 500;
                    tone(b, t, .06, f, f * 2.2, .2, 0, .002, .03);
                }
                return b;
            case "kraken_slam":
                b = buf(.8);
                noise(b, r, 0, .6, 900 * p, 120, 1, .003, .16);
                tone(b, 0, .4, 90 * p, 45 * p, .8, 0, .003, .12);
                noise(b, r, .04, .4, 3000, 600, .35, .01, .12);
                return b;
            case "thunder":
                b = buf(1.8);
                noise(b, r, 0, .12, 9000, 5000, .9, .0005, .03);
                noise(b, r, .04, 1.7, 900 * p, 70, .9, .05, .45);
                return b;
            case "zap": // lightning jumping round a body
                b = buf(.45);
                for (int i = 0; i < b.length; i++) {
                    double t = i / (double) RATE;
                    b[i] += (float) ((Math.sin(t * 2 * Math.PI * 120) > 0 ? .3 : -.3) * (.5 + .5 * Math.sin(t * 2 * Math.PI * 31)) * env(t, .005, .25));
                }
                noise(b, r, 0, .4, 7000, 4000, .4, .002, .15);
                return b;
            case "stun": // stars round the head: little falling chirps
                b = buf(.6);
                for (int i = 0; i < 3; i++) {
                    double f = (1900 - i * 260) * p;
                    tone(b, i * .14, .14, f, f * .82, .3, 0, .004, .05);
                }
                return b;
            case "poisoned": // glug glug
                b = buf(.45);
                for (int i = 0; i < 3; i++) {
                    tone(b, i * .12, .1, 260 * p, 560 * p, .45, 0, .004, .04);
                }
                noise(b, r, 0, .4, 900, 500, .15, .02, .2);
                return b;
            case "potion_burst":
                b = buf(.6);
                noise(b, r, 0, .12, 7000, 3000, .45, .0005, .03);
                ring(b, 0, .2, 2300 * p, .25, .05, 1, 1.6);
                noise(b, r, .03, .5, 1100, 300, .5, .01, .12);
                return b;
            case "lava": // lava landing on the floor and hissing
                b = buf(1.0);
                noise(b, r, 0, .3, 1500 * p, 200, .8, .003, .08);
                noise(b, r, .05, .9, 7000, 5000, .25, .05, .35);
                return b;
            case "sizzle":
                b = buf(.7);
                for (int i = 0; i < 12; i++) {
                    noise(b, r, r.nextDouble() * .6, .03, 7000, 5000, .25, .001, .01);
                }
                noise(b, r, 0, .65, 6000, 5000, .12, .05, .3);
                return b;
            // ---- doors, towers, wall pieces, creatures
            case "door": // a stone block sliding in its groove, a thud at the end
                b = buf(.9);
                grind(b, r, 0, .7, 380 * p, .7);
                tone(b, .68, .2, 95 * p, 60 * p, .55, 0, .003, .06);
                noise(b, r, .68, .15, 900, 200, .45, .002, .04);
                return b;
            case "clang": // the level 5 door swords crossing
                b = buf(1.0);
                noise(b, r, 0, .03, 9000, 5000, .5, .0005, .006);
                ring(b, 0, 1.0, 610 * p, .55, .3, 1, 1.41, 2.23, 3.37, 4.6);
                return b;
            case "hiss": // a poison tower lets out its cloud
                b = buf(1.2);
                noise(b, r, 0, 1.1, 6500, 3500, .3, .15, .45);
                return b;
            case "clank": // a trophy on the wall swinging
                b = buf(.4);
                ring(b, 0, .4, 700 * p, .3, .1, 1, 1.6, 2.6);
                noise(b, r, 0, .04, 2500, 900, .3, .001, .01);
                return b;
            case "crab":
                b = buf(.2);
                clicks(b, r, 0, .1, 3, 2200, 3200, .35, .02);
                return b;
            case "frog":
                b = buf(.3);
                for (int i = 0; i < b.length; i++) {
                    double t = i / (double) RATE;
                    b[i] += (float) (Math.sin(t * 2 * Math.PI * 140 * p) * (Math.sin(t * 2 * Math.PI * 28) > 0 ? .5 : .1) * env(t, .01, .1));
                }
                return b;
            case "rustle":
                b = buf(.3);
                noise(b, r, 0, .28, 5200, 2600, .35, .01, .08);
                return b;
            case "bubbles":
                b = buf(.5);
                for (int i = 0; i < 5; i++) {
                    double t = r.nextDouble() * .4, f = 380 + r.nextDouble() * 400;
                    tone(b, t, .07, f, f * 2.4, .25, 0, .002, .03);
                }
                return b;
            case "cannon":
                b = buf(1.0);
                noise(b, r, 0, .9, 2400 * p, 120, 1, .001, .2);
                tone(b, 0, .5, 110 * p, 40 * p, .8, 0, .002, .15);
                return b;
            case "clam":
                b = buf(.4);
                grind(b, r, 0, .25, 1200, .3);
                noise(b, r, .25, .06, 3000, 900, .5, .001, .015);
                return b;
            case "coins":
                b = buf(.4);
                for (int i = 0; i < 5; i++) {
                    ring(b, r.nextDouble() * .25, .15, 2600 + r.nextDouble() * 1600, .2, .04, 1, 1.9);
                }
                return b;
            case "song": // the mermaid statue hums a few notes
                b = buf(1.6);
                double[] nt = {523, 659, 784, 659};
                for (int i = 0; i < 4; i++) {
                    tone(b, i * .34, .5, nt[i] * p, nt[i] * p, .22, 0, .05, .25);
                    tone(b, i * .34, .5, nt[i] * p * 2.005, nt[i] * p * 2, .05, 0, .05, .2);
                }
                return b;
            case "hammer": // the smith's hammer on the anvil
                b = buf(.5);
                ring(b, 0, .5, 1250 * p, .35, .12, 1, 1.5, 2.7);
                noise(b, r, 0, .02, 6000, 3000, .3, .0005, .005);
                return b;
            default:
                return null;
        }
    }
}
