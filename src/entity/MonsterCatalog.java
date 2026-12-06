package entity;

import Main.GamePanel;

import java.util.List;

/** Monsters available for the in-game test selector. */
public final class MonsterCatalog {
    // Index = vi tri trong ENTRIES. Moi hang la 1 man (Man 1..4). Xep quai TO truoc, quai NHO sau.
    // Man 5 (stage 4) khong co pool rieng: quai thuong lay ngau nhien tu pool Man 1..4.
    private static final int[][] LEVEL_POOLS = {
            {19, 13, 17, 5, 4},     // Man 1: Skeleton, Necromancer | Orc, Goblin, Flyeye
            {18, 7, 6, 25, 11},     // Man 2: Shardsoul, Gollux | Golem1, Worm, Knight
            {2, 0, 20, 12, 3},      // Man 3: Centaur, BigMinotaur | Slime, Minotaur, DarkElf
            {9, 15, 16, 10, 14}     // Man 4: KingOni, Omukade | Oni, Kitsune, Ninja
    };
    /** So quai to o dau moi hang cua LEVEL_POOLS. */
    private static final int[] BIG_COUNT = {2, 2, 2, 2};
    /** Boss Man 1..4: BringerOfDeath, StoneGolem, KingLion, Tengu. Phan tu cuoi: Valentine (boss cuoi Man 5). */
    private static final int[] LEVEL_BOSSES = {1, 21, 8, 22, 23};
    /** Man 5: Valentine goi 4 boss Man 1..4 khi mau xuong duoi moc nay. */
    public static final double FINAL_BOSS_SUMMON_THRESHOLD = 0.50;
    /** Chi so (mau + sat thuong) cua 4 boss duoc Valentine goi: 0.5 = giam 50%. */
    public static final double SUMMONED_BOSS_STAT_MULT = 0.5;
    /** Man 5, phong phu: chi so cua boss Man 1..4 khi tro lai duoi dang quai to (1.0 = nhu quai to binh thuong cua man 5). */
    private static final double BIG_BOSS_STAT_MULT = 1.0;
    /** Ti le ra quai to khi khong chi dinh nhom (ham createEncounter ban cu). */
    private static final double BIG_MONSTER_CHANCE = 0.25;

    private static final List<Entry> ENTRIES = List.of(
            new Entry("Big Minotaur", BigMinotaur::new, 190, 160, 0),
            new Entry("Bringer of Death", BringerOfDeath::new, 190, 160, 0),
            new Entry("Centaur", Centaur::new, 130, 104, 0),
            new Entry("Dark Elf", DarkElf::new, 126, 98, 0),
            new Entry("Flyeye", Flyeye::new, 176, 150, 0),
            new Entry("Goblin", Goblin::new, 112, 118, 0),
            new Entry("Golem", Golem1::new, 150, 132, 0),
            new Entry("Gollux", Gollux::new, 190, 160, 0),
            new Entry("King Lion", KingLion::new, 220, 188, 0),
            new Entry("King Oni", KingOni::new, 190, 164, 0),
            new Entry("Kitsune", Kitsune::new, 92, 34, 27),
            new Entry("Knight", Knight::new, 102, 92, 0),
            new Entry("Minotaur", Minotaur::new, 132, 120, 0),
            new Entry("Necromancer", Necromancer::new, 190, 170, 0),
            new Entry("Ninja", Ninja::new, 150, 132, 0),
            new Entry("Omukade", Omukade::new, 210, 182, 0),
            new Entry("Oni", Oni::new, 150, 138, 0),
            new Entry("Orc", Orc::new, 164, 148, 0),
            new Entry("Shardsoul", Shardsoul::new, 156, 144, 0),
            new Entry("Skeleton", Skeleton::new, 122, 118, 0),
            new Entry("Slime", Slime::new, 88, 28, 24),
            new Entry("Stone Golem", StoneGolem::new, 200, 190, 0),
            new Entry("Tengu", Tengu::new, 190, 170, 0),
            new Entry("Valentine", Valentine::new, 190, 170, 0),
            new Entry("Valentine Test", ValentineTest::new, 196, 178, 0),
            new Entry("Worm", Worm::new, 130, 108, 0)
    );

    private MonsterCatalog() {
    }

    public static int size() {
        return ENTRIES.size();
    }

    public static String name(int index) {
        return ENTRIES.get(Math.floorMod(index, ENTRIES.size())).name;
    }

    public static Monster create(int index, GamePanel game, Player player, int x, int y) {
        Entry entry = ENTRIES.get(Math.floorMod(index, ENTRIES.size()));
        Monster monster = entry.factory.create(game, player, x, y);
        monster.setHealthBarLayout(entry.healthBarWidth, entry.topOffset);
        // Bán kính <= 0: để quái tự đo theo sprite (fitCombatHitboxToSprite)
        if (entry.combatHitRadius > 0) {
            monster.setCombatHitRadius(entry.combatHitRadius);
        }
        return monster;
    }

    // ===================== PHONG THUONG: 2 DOT QUAI =====================
    /** Ti le ra quai to cua moi dot: dot 1 = 25%, dot 2 = 50%. */
    private static final double[] WAVE_BIG_CHANCE = {0.25, 0.50};
    /** So dot quai moi phong thuong. */
    public static final int WAVES = WAVE_BIG_CHANCE.length;

    /** So quai cua mot dot theo loai phong ("small", "medium", "large", "event") va dot (0 hoac 1). */
    public static int monsterCount(String roomType, int wave) {
        int w = Math.max(0, Math.min(WAVES - 1, wave));
        int[] counts;                                  // {dot 1, dot 2}
        if (roomType == null) {
            counts = new int[]{4, 5};
        } else {
            counts = switch (roomType) {
                case "small" -> new int[]{3, 4};
                case "large" -> new int[]{5, 7};
                default -> new int[]{4, 5};            // medium, event
            };
        }
        return counts[w];
    }

    /** Xac suat mot con quai cua dot nay la quai to. */
    public static double bigChance(int wave) {
        return WAVE_BIG_CHANCE[Math.max(0, Math.min(WAVES - 1, wave))];
    }

    /** Dung cho moi con quai cua dot: true = chon nhom quai to. */
    public static boolean rollBig(int wave) {
        return Math.random() < bigChance(wave);
    }

    /** Nhu rollBig(wave), nhung Man 5 (level 4) khong co quai to o dot 1 (boss cu chi ra o dot 2). */
    public static boolean rollBig(int level, int wave) {
        if (level >= 4 && wave == 0) return false;
        return rollBig(wave);
    }

    // ===================== PHONG BOSS: QUAI PHU THEO MOC MAU =====================
    /** Khi mau boss tut xuong cac moc nay (chi con moc 50%) thi goi them quai phu. */
    public static final double[] BOSS_ADD_THRESHOLDS = {0.50};
    /** So quai phu moi moc va ti le nho : to = 6 : 4. */
    private static final int BOSS_ADD_COUNT = 5;
    private static final int BOSS_ADD_BIG = 2;

    public static int bossAddSmallCount() {
        return BOSS_ADD_COUNT - BOSS_ADD_BIG;           // 3
    }

    public static int bossAddBigCount() {
        return BOSS_ADD_BIG;                            // 2
    }

    /** Ban cu: tu random quai to / nho theo BIG_MONSTER_CHANCE. */
    public static Monster createEncounter(int level, boolean boss, int phase,
                                          GamePanel game, Player player, int x, int y) {
        return createEncounter(level, boss, phase, Math.random() < BIG_MONSTER_CHANCE,
                game, player, x, y);
    }

    /** So boss Man 1..4 (Valentine goi ra o Man 5). */
    public static final int SUMMONED_BOSS_COUNT = 4;

    /**
     * Boss Man 1..4 do Valentine triệu hồi o Man 5: chi so cua Man 5 nhung giam theo SUMMONED_BOSS_STAT_MULT.
     * @param bossIndex 0..3 = BringerOfDeath, StoneGolem, KingLion, Tengu
     */
    public static Monster createSummonedBoss(int bossIndex, GamePanel game, Player player, int x, int y) {
        int k = Math.max(0, Math.min(SUMMONED_BOSS_COUNT - 1, bossIndex));
        Monster monster = create(LEVEL_BOSSES[k], game, player, x, y);
        monster.scaleForEncounter(4, true, k);
        monster.scaleStats(SUMMONED_BOSS_STAT_MULT, SUMMONED_BOSS_STAT_MULT);
        return monster;
    }

    /**
     * @param level 0..4 (Man 1..5)
     * @param boss  true = tao boss. Man 5: luon la Valentine (4 boss con lai do Valentine triệu hồi)
     * @param big   true = chon trong nhom quai to, false = nhom quai nho (bo qua neu la boss).
     *              Man 5: nhom quai to = boss Man 1..4 tro lai duoi dang quai thuong
     */
    public static Monster createEncounter(int level, boolean boss, int phase, boolean big,
                                          GamePanel game, Player player, int x, int y) {
        int stage = Math.max(0, Math.min(4, level));
        int index;
        int scalePhase = phase;
        boolean bigBoss = false;
        if (boss) {
            if (stage == 4) {
                index = LEVEL_BOSSES[4];     // Man 5: chi Valentine
                scalePhase = 4;              // giu chi so Valentine nhu pha cuoi truoc day
            } else {
                index = LEVEL_BOSSES[stage];
            }
        } else if (stage == 4 && big) {
            // Man 5, phong phu: boss cua Man 1..4 xuat hien lai duoi dang quai to
            index = LEVEL_BOSSES[(int) (Math.random() * SUMMONED_BOSS_COUNT)];
            bigBoss = true;
        } else {
            int poolStage = (stage == 4) ? (int) (Math.random() * LEVEL_POOLS.length) : stage;
            int[] pool = LEVEL_POOLS[poolStage];
            int bigN = BIG_COUNT[poolStage];
            int smallN = pool.length - bigN;
            int pick = (big && bigN > 0)
                    ? (int) (Math.random() * bigN)
                    : bigN + (int) (Math.random() * smallN);
            index = pool[pick];
        }
        Monster monster = create(index, game, player, x, y);
        monster.scaleForEncounter(stage, boss, scalePhase);
        if (bigBoss && BIG_BOSS_STAT_MULT != 1.0) {
            monster.scaleStats(BIG_BOSS_STAT_MULT, BIG_BOSS_STAT_MULT);
        }
        return monster;
    }

    public static void select(int index, GamePanel game) {
        game.setSelectedMonsterIndex(Math.floorMod(index, ENTRIES.size()));
    }

    public static List<String> names() {
        return ENTRIES.stream().map(entry -> entry.name).toList();
    }

    @FunctionalInterface
    private interface Factory {
        Monster create(GamePanel game, Player player, int x, int y);
    }

    private static final class Entry {
        private final String name;
        private final Factory factory;
        private final int healthBarWidth;
        private final int topOffset;
        private final double combatHitRadius;

        private Entry(String name, Factory factory, int healthBarWidth, int topOffset,
                      double combatHitRadius) {
            this.name = name;
            this.factory = factory;
            this.healthBarWidth = healthBarWidth;
            this.topOffset = topOffset;
            this.combatHitRadius = combatHitRadius;
        }
    }
}