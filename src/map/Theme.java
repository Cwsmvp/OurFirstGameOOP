package map;

/** The look of each of the 5 levels: names, light colour, prop list and the pixel palettes for floors and walls. */
final class Theme {
    final String name, tone;
    final int light;
    final double dark;
    final String[] props;
    final int chestBody, chestTrim, chestRug;
    final Pal room, corr;

    /** Palette for one area type (room or corridor). */
    static final class Pal {
        int[] fl, wf;
        int fm, fh, fs, wh, wm, ws, cap, rim, rh, rs, out, rug, trim;
    }

    private Theme(String name, String tone, String light, double dark, String[] props, String body, String trim, String rug, String[] p) {
        this.name = name;
        this.tone = tone;
        this.light = Util.c(light);
        this.dark = dark;
        this.props = props;
        chestBody = Util.c(body);
        chestTrim = Util.c(trim);
        chestRug = Util.c(rug);
        room = new Pal();
        room.fl = new int[]{Util.c(p[0]), Util.c(p[1]), Util.c(p[2])};
        room.fm = Util.c(p[3]);
        room.fh = Util.c(p[4]);
        room.fs = Util.c(p[5]);
        room.wf = new int[]{Util.c(p[6]), Util.c(p[7]), Util.c(p[8])};
        room.wh = Util.c(p[9]);
        room.wm = Util.c(p[10]);
        room.ws = Util.c(p[11]);
        room.cap = Util.c(p[12]);
        room.rim = Util.c(p[13]);
        room.rh = Util.c(p[14]);
        room.rs = Util.c(p[15]);
        room.out = Util.c(p[16]);
        room.rug = chestRug;
        room.trim = chestTrim;
        // corridors are grey stone tinted a little with the level colour
        int t = this.light;
        corr = new Pal();
        corr.fl = new int[]{Util.mix(Util.c("#3a393f"), t, .07), Util.mix(Util.c("#35343a"), t, .07), Util.mix(Util.c("#403f45"), t, .09)};
        corr.fm = Util.mix(Util.c("#17161b"), t, .05);
        corr.fh = Util.mix(Util.c("#4c4b52"), t, .09);
        corr.fs = Util.mix(Util.c("#28272c"), t, .06);
        corr.wf = new int[]{Util.mix(Util.c("#5e5d64"), t, .13), Util.mix(Util.c("#67666d"), t, .13), Util.mix(Util.c("#56555c"), t, .11)};
        corr.wh = Util.mix(Util.c("#86858c"), t, .17);
        corr.wm = Util.mix(Util.c("#232227"), t, .1);
        corr.ws = Util.mix(Util.c("#45444a"), t, .12);
        corr.cap = Util.mix(Util.c("#131217"), t, .06);
        corr.rim = Util.mix(Util.c("#8c8b92"), t, .18);
        corr.rh = Util.mix(Util.c("#b0afb6"), t, .2);
        corr.rs = Util.mix(Util.c("#5c5b62"), t, .14);
        corr.out = Util.c("#09090b");
        corr.rug = chestRug;
        corr.trim = chestTrim;
    }

    static final Theme[] ALL = {
        new Theme("Hầm mộ Halloween", "Vàng cam", "#FF9A3A", .56,
            new String[]{"pumpkin", "candles", "pumpkinS", "bonepile", "candle", "pumpkin", "urn", "crate", "pumpkinS"},
            "#6a4a26", "#D9661F", "#3e1216",
            new String[]{"#3c2c24", "#382820", "#44322a", "#1e140f", "#503c30", "#2a1d17", "#8c4e26", "#99582c", "#804622", "#bc783c", "#3e1f0e", "#6a3818", "#1c120c", "#b87840", "#e0a466", "#7a4a22", "#120a06"}),
        new Theme("Lâu đài rừng rậm", "Xanh lá", "#B8E070", .56,
            new String[]{"bush", "pot", "mushroom", "crate", "flowers", "chomper", "rocks", "bush", "pot", "mstone", "mpeb"},
            "#4f5550", "#3D6B35", "#22341e",
            new String[]{"#2a3628", "#263224", "#2f3c2d", "#141c14", "#3c4c3a", "#1e281e", "#4a5e3e", "#536945", "#44573a", "#708a5a", "#1e2a1a", "#36482e", "#111910", "#7a9468", "#a0ba8a", "#4e6440", "#0a1008"}),
        new Theme("Lâu đài dưới biển", "Xanh biển", "#42D6FF", .56,
            new String[]{"barrel", "bottle", "shells", "snail", "coil", "kelp", "coral", "kelp", "shells", "pot"},
            "#5a3e22", "#C9A55A", "#12304c",
            new String[]{"#1a3a56", "#183652", "#1f425f", "#0c1c2c", "#2c5478", "#132c44", "#28587a", "#2d6185", "#245070", "#4c86ac", "#0e2638", "#1c4260", "#08131d", "#5a9ac0", "#8ec8e4", "#336a8c", "#040b12"}),
        new Theme("Hầm phù thủy", "Tím", "#C060FF", .58,
            new String[]{"vial", "jar", "urn", "candles", "book", "potion", "urn"},
            "#3c3a44", "#B65BD9", "#2e2040",
            new String[]{"#32283a", "#2e2436", "#382c41", "#17111c", "#463a50", "#241c2a", "#7a4c5c", "#855567", "#704454", "#ac7888", "#341c26", "#5c3644", "#150d13", "#b08494", "#d4aab8", "#7a5464", "#0d070b"}),
        new Theme("Tim núi lửa", "Đỏ", "#FF6A2A", .58,
            new String[]{"blackurn", "cage", "redcandle", "skullbox5", "crate", "blackurn"},
            "#1c1416", "#D1263A", "#3a0c10",
            new String[]{"#3a221e", "#351f1b", "#41271f", "#1a0c0a", "#502f27", "#2a1612", "#94441e", "#a14d23", "#883c1a", "#cf6e34", "#40180a", "#702e12", "#190a06", "#c47a44", "#eaa464", "#86461e", "#110504"}),
    };

    static final Theme TUTORIAL_VILLAGE = new Theme(
            "Ngôi làng đồng cỏ", "Xanh đồng cỏ", "#FFE699", .20,
            new String[]{"bush", "flowers", "rocks", "crate", "barrel"},
            "#6b4728", "#C89A54", "#3d6e35",
            new String[]{"#4e8d44", "#47833e", "#57984c", "#244a20", "#71b462", "#376a30",
                    "#7a5230", "#875c37", "#6d4829", "#a47348", "#3d2512", "#55361c",
                    "#2c1a0c", "#b58254", "#d6a474", "#6e4826", "#1a0e05"}
    );
}
