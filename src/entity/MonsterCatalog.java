package entity;

import Main.GamePanel;

import java.util.List;

/** Monsters available for the in-game test selector. */
public final class MonsterCatalog {
    private static final List<Entry> ENTRIES = List.of(
            new Entry("Big Minotaur", BigMinotaur::new, 190, 160, 64),
            new Entry("Bringer of Death", BringerOfDeath::new, 190, 160, 62),
            new Entry("Centaur", Centaur::new, 130, 104, 43),
            new Entry("Dark Elf", DarkElf::new, 126, 98, 39),
            new Entry("Flyeye", Flyeye::new, 176, 150, 56),
            new Entry("Goblin", Goblin::new, 112, 118, 31),
            new Entry("Golem", Golem1::new, 150, 132, 49),
            new Entry("Gollux", Gollux::new, 190, 160, 65),
            new Entry("King Lion", KingLion::new, 220, 188, 72),
            new Entry("King Oni", KingOni::new, 190, 164, 61),
            new Entry("Kitsune", Kitsune::new, 92, 82, 27),
            new Entry("Knight", Knight::new, 102, 92, 30),
            new Entry("Minotaur", Minotaur::new, 132, 120, 42),
            new Entry("Necromancer", Necromancer::new, 190, 170, 59),
            new Entry("Ninja", Ninja::new, 150, 132, 46),
            new Entry("Omukade", Omukade::new, 210, 182, 68),
            new Entry("Oni", Oni::new, 150, 138, 45),
            new Entry("Orc", Orc::new, 164, 148, 52),
            new Entry("Shardsoul", Shardsoul::new, 156, 144, 48),
            new Entry("Skeleton", Skeleton::new, 122, 118, 36),
            new Entry("Slime", Slime::new, 88, 78, 24),
            new Entry("Stone Golem", StoneGolem::new, 200, 190, 66),
            new Entry("Tengu", Tengu::new, 190, 170, 60),
            new Entry("Valentine", Valentine::new, 190, 170, 58),
            new Entry("Valentine Test", ValentineTest::new, 196, 178, 63),
            new Entry("Worm", Worm::new, 130, 108, 40)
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
        monster.setCombatHitRadius(entry.combatHitRadius);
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
