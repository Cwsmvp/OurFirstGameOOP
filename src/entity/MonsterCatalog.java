package entity;

import Main.GamePanel;

import java.util.List;

/** Monsters available for the in-game test selector. */
public final class MonsterCatalog {
    private static final int[][] LEVEL_POOLS = {
            {19, 20, 5, 11},       // Halloween tomb: skeletons, slimes, goblins, guards
            {5, 20, 6, 10, 12},    // Jungle castle: goblins, slimes, golems, kitsune, minotaurs
            {4, 15, 25, 2, 18},    // Underwater: fliers, giant worms, centipedes, ranged threats
            {3, 13, 18, 1, 22},    // Witch dungeon: dark casters, necromancers, shards, death bringers
            {16, 17, 9, 22, 7}     // Volcano heart: oni, orcs, tengu, gollux
    };
    private static final int[] LEVEL_BOSSES = {12, 0, 15, 1, 8};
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
            new Entry("Kitsune", Kitsune::new, 92, 82, 27),
            new Entry("Knight", Knight::new, 102, 92, 0),
            new Entry("Minotaur", Minotaur::new, 132, 120, 0),
            new Entry("Necromancer", Necromancer::new, 190, 170, 0),
            new Entry("Ninja", Ninja::new, 150, 132, 0),
            new Entry("Omukade", Omukade::new, 210, 182, 0),
            new Entry("Oni", Oni::new, 150, 138, 0),
            new Entry("Orc", Orc::new, 164, 148, 0),
            new Entry("Shardsoul", Shardsoul::new, 156, 144, 0),
            new Entry("Skeleton", Skeleton::new, 122, 118, 0),
            new Entry("Slime", Slime::new, 88, 78, 24),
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

    public static Monster createEncounter(int level, boolean boss, int phase,
                                          GamePanel game, Player player, int x, int y) {
        int stage = Math.max(0, Math.min(4, level));
        int index;
        if (boss) {
            if (stage == 4) {
                index = switch (phase) { case 0 -> 9; case 1 -> 22; default -> 8; };
            } else {
                index = LEVEL_BOSSES[stage];
            }
        } else {
            int[] pool = LEVEL_POOLS[stage];
            index = pool[(int) (Math.random() * pool.length)];
        }
        Monster monster = create(index, game, player, x, y);
        monster.scaleForEncounter(stage, boss, phase);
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
