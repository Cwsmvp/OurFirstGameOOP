package map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A map object standing on the floor: decor that breaks when shot, or cover that blocks. Positions in map units (32 per tile). */
final class Prop {

    /** Fixed data per kind. hp = infinity means it cannot be broken. thru = bullets fly through it. */
    static final class Def {
        final double r, hp;
        final boolean block, thru;
        final String[] deb;
        final String mat;

        Def(double r, double hp, boolean block, boolean thru, String mat, String... deb) {
            this.r = r;
            this.hp = hp;
            this.block = block;
            this.thru = thru;
            this.mat = mat;
            this.deb = deb;
        }
    }

    static final double INF = Double.POSITIVE_INFINITY;
    static final Map<String, Def> DEFS = new HashMap<>();

    private static void d(String k, double r, double hp, boolean block, boolean thru, String mat, String... deb) {
        DEFS.put(k, new Def(r, hp, block, thru, mat, deb));
    }

    static {
        d("pumpkin", 10, 2, false, false, "soft", "#D9661F", "#f2b04a", "#3f6a2a");
        d("pumpkinS", 7, 1, false, false, "soft", "#D9661F", "#f2b04a", "#3f6a2a");
        d("bonepile", 10, 1, false, false, "bone", "#D8CBA8", "#b8ab88");
        d("candles", 7, 1, false, false, "soft", "#e8dcc0", "#c8b890");
        d("candle", 5, 1, false, false, "soft", "#e8dcc0", "#c8b890");
        d("redcandle", 5, 1, false, false, "soft", "#8a1020", "#FF7A2E");
        d("rocks", 16, INF, true, false, "stone", "#6a6e60", "#4a4e44");
        d("mstone", 12, INF, true, false, "stone", "#6a6e60", "#468024");
        d("mpeb", 7, INF, false, true, "stone", "#6a6e60");
        d("snail", 5, 1, false, false, "bone", "#c88a4a", "#f0c080", "#b8c0a8");
        d("cauldron", 14, INF, true, false, "metal", "#2a2a30", "#B65BD9");
        d("table", 16, 4, true, false, "wood", "#9a6a3a", "#6a4424", "#c050ff");
        d("potion", 5, 1, false, false, "glass", "#B65BD9", "#d9a0f0");
        d("book", 5, 1, false, false, "wood", "#8a2a2a", "#efe4c8");
        d("urn", 9, 1, true, false, "clay", "#7a5a40", "#5c412c", "#D8CBA8");
        d("bush", 11, 2, false, false, "leaf", "#3D6B35", "#5c8f45", "#2a4a24");
        d("pot", 9, 1, true, false, "clay", "#8a5a3a", "#6a4028", "#3D6B35");
        d("mushroom", 8, 1, false, false, "soft", "#7FE0B0", "#c8f5e0");
        d("crate", 11, 3, true, false, "wood", "#5a4630", "#3a2e20");
        d("barrel", 11, 3, true, false, "wood", "#6b4a2a", "#4a3220", "#4F8FBF");
        d("bottle", 7, 1, false, false, "glass", "#9fd0e8", "#6fa8c8");
        d("shells", 9, 1, false, false, "bone", "#e6d6c0", "#d9b8a0", "#f4ece0");
        d("vial", 6, 1, false, false, "glass", "#B65BD9", "#d9a0f0");
        d("jar", 10, 2, true, false, "glass", "#7b5aa0", "#b0a0c8");
        d("blackurn", 9, 1, true, false, "clay", "#2a1c1e", "#555555", "#FF7A2E");
        d("cage", 11, 3, true, false, "metal", "#4a3434", "#6a5050");
        d("skullbox5", 10, 2, true, false, "wood", "#3a1a1e", "#24100f");
        d("pillar", 14, INF, true, false, "stone");
        d("pillar5", 14, 6, true, false, "stone", "#2A1418", "#401e24", "#555555");
        d("feature", 38, INF, true, false, "stone");
        d("xbarrel", 11, 1, true, false, "wood", "#6b4a2a", "#4a3220", "#2c2420");
        d("tree", 10, INF, true, false, "wood");
        d("cypress", 8, INF, true, false, "wood");
        d("flowers", 9, 1, false, false, "leaf", "#5aa9e6", "#2e6b3a", "#cfe8ff");
        d("chomper", 9, 2, false, false, "leaf", "#a8242c", "#2e6b3a", "#f4f0e0");
        d("glowfl", 7, 2, false, false, "leaf", "#5ab8ff", "#2e6b3a", "#cfe8ff");
        d("coil", 9, 1, false, false, "soft", "#b89a68", "#8a7048");
        d("kelp", 8, 2, false, false, "leaf", "#2e7a5a", "#3a9a6a");
        d("coral", 9, 2, false, false, "bone", "#e06a8a", "#f09a4a", "#f4e0d0");
        d("statue", 12, INF, true, false, "stone");
        d("tomb", 13, INF, true, false, "stone");
        d("coffin", 14, INF, true, false, "wood");
        d("fence", 14, INF, true, true, "metal");
        d("thorn", 13, INF, true, true, "leaf");
        d("boulder", 15, INF, true, false, "stone");
        d("stump", 19, INF, true, false, "wood");
        d("sbush", 14, INF, true, true, "leaf");
        d("vines", 14, INF, true, true, "leaf");
        d("apillar", 12, INF, true, false, "stone");
        d("adrum", 11, INF, true, false, "stone");
        d("kbed", 14, INF, true, true, "leaf");
        d("gcaul", 22, INF, true, false, "metal");
        d("fireplace", 15, INF, true, false, "stone");
        d("obsid", 13, INF, true, false, "stone");
        d("vrock", 15, INF, true, false, "stone");
        d("crack", 13, INF, true, true, "stone");
        d("gshroom", 8, 2, false, false, "leaf", "#5af0c0", "#2ab890", "#d8f0e0");
        d("dstatue", 26, INF, true, false, "stone");
        // detailed (HD) props of the web version
        d("anvil", 15, INF, true, false, "metal");
        // shoot-to-react props (Curios): L1 dracula, L3 sea / pirate pieces
        d("dracula", 13, INF, true, false, "wood");
        d("mermaid", 13, INF, true, false, "stone");
        d("treasure", 14, INF, true, false, "metal");
        d("helmet", 10, INF, true, false, "metal");
        d("cannon", 12, INF, true, false, "metal");
        d("gclam", 13, INF, true, false, "stone");
        d("anchor", 12, INF, true, false, "metal");
        d("wreck", 24, INF, true, false, "wood");
        d("fountain", 28, INF, true, false, "stone");
        d("ruby", 12, INF, true, false, "stone");
        d("oshard", 11, INF, true, false, "stone");
        d("gcoffin", 13, INF, true, false, "wood");
        d("pcaul", 12, INF, true, false, "soft");
        d("vknight", 13, INF, true, false, "stone");
        d("rootrock", 21, INF, true, false, "stone");
        d("anem", 6, INF, false, true, "leaf");
        d("starrock", 9, INF, false, true, "stone");
        d("broomc", 5, INF, false, true, "wood");
        d("orb", 11, INF, true, false, "stone");
        d("shelf", 13, 3, true, false, "wood", "#5a3e24", "#3a2616");
        d("armor", 10, 3, true, false, "metal", "#8a8e96", "#5a5e66", "#c8ccd4");
        // hidden scenes (Eggs): the scene itself, the invisible pieces that take up room around it, the portrait on the wall
        d("egg", 16, INF, true, false, "stone");
        d("eggB", 10, INF, true, false, "stone");
        d("eggPic", 4, INF, false, true, "wood");
    }

    /** Props that are drawn once for a whole run of cells (a long table, a coffin, a boulder of 4 cells...). */
    static final class Group {
        final List<Prop> props = new ArrayList<>();
        int seed;
        boolean busy;
        /** long tables: true = runs left to right, false = runs top to bottom */
        boolean hz = true;
    }

    final String kind;
    final Def d;
    double x, y, r, hp;
    boolean block, thru, lead;
    double hit, wob, shake;
    /** tree canopy radius / cypress height, canopy shake after a hit; fl = mirrored (the corner broom) */
    double cr, ch, shk;
    boolean fl;
    int v, pv, cc;
    boolean round, end;
    String heavy;
    Group grp;
    double look;
    /** Curios state: clam opening / open timer, cooldown, recoil and aim of a cannon, dracula tracking, mermaid song, helmet octopus hiding */
    double open, ot, cd, rec, dir, track, sing, hide;

    Prop(String kind, double x, double y) {
        this.kind = kind;
        this.d = DEFS.get(kind);
        if (d == null) {
            throw new IllegalArgumentException("unknown prop " + kind);
        }
        this.x = x;
        this.y = y;
        this.r = d.r;
        this.hp = d.hp;
        this.block = d.block;
        this.thru = d.thru;
    }

    boolean breakable() {
        return hp != INF;
    }
}
