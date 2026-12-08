import Main.GamePanel;
import Main.KeyHandler;
import entity.Player;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;
import entity.combat.EffectManager;
import entity.combat.StatusEffect;
import entity.combat.WielderControl;
import entity.skill.Skill;
import entity.weapons.Bow;
import entity.weapons.WeaponManager;
import item.Item;
import map.GameMap;
import map.MapInteractionManager;
import map.Room;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Verifies the Boss-Chest-exclusive Item system and all 8 item effects.
 */
public class ItemSystemTest {

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    private static void assertClose(double actual, double expected, double eps, String msg) {
        if (Math.abs(actual - expected) > eps) {
            throw new AssertionError("FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    public static void main(String[] args) {
        testChestExclusivityAndNotification();
        testReviveArmor();
        testHeartBox();
        testHardArmor();
        testHourglassAndGloves();
        testWindBoots();
        testBerserkerHelm();
        testBattery();
        testMaxFiveItemsDuplicatesAndResonance();
        testGroundItemDropSwapAndLevelClear();
        testLootPoolRules();
        testShopPricing();
        System.out.println("All ItemSystemTest checks passed!");
    }

    private static void testChestExclusivityAndNotification() {
        KeyHandler kh = new KeyHandler();
        Player player = new Player(kh);
        GameMap map = new GameMap(GamePanel.TILE_SIZE);
        map.loadLevel(0, 12345L);

        Room normalRoom = null;
        Room bossRoom = null;
        for (Room r : map.getRooms()) {
            if (!"lobby".equals(r.getType()) && !r.isBoss() && normalRoom == null) {
                normalRoom = r;
            }
            if (r.isBoss() && bossRoom == null) {
                bossRoom = r;
            }
        }
        assertTrue(normalRoom != null && bossRoom != null, "Map must have normal and boss rooms");

        MapInteractionManager mgr = new MapInteractionManager();
        AtomicReference<Item> notified = new AtomicReference<>();
        mgr.setBossItemListener(notified::set);

        mgr.onRoomCleared(normalRoom, GamePanel.TILE_SIZE);
        double ncx = (normalRoom.getTileX() + normalRoom.getTileWidth() / 2.0) * GamePanel.TILE_SIZE;
        double ncy = (normalRoom.getTileY() + normalRoom.getTileHeight() / 2.0) * GamePanel.TILE_SIZE;
        assertTrue(mgr.interact(ncx, ncy, player, null, null, null), "Should open normal chest");
        assertTrue(player.getItems().isEmpty(), "Normal room chest must NOT grant any item");
        assertTrue(notified.get() == null, "Normal room chest must NOT notify boss item");

        mgr.onRoomCleared(bossRoom, GamePanel.TILE_SIZE);
        double bcx = (bossRoom.getTileX() + bossRoom.getTileWidth() / 2.0) * GamePanel.TILE_SIZE;
        double bcy = (bossRoom.getTileY() + bossRoom.getTileHeight() / 2.0) * GamePanel.TILE_SIZE;
        assertTrue(mgr.interact(bcx, bcy, player, null, null, null), "Should open boss chest");
        assertTrue(!player.getItems().isEmpty(), "Boss room chest MUST grant an item");
        assertTrue(notified.get() != null, "Boss room chest MUST notify listener");
        String msg = "Nhận được vật phẩm " + notified.get().displayName();
        assertTrue(msg.startsWith("Nhận được vật phẩm "), "Notification format check");
    }

    private static void testReviveArmor() {
        Player player = new Player(new KeyHandler());
        player.getItems().add(Item.REVIVE_ARMOR);
        assertTrue(player.getItems().has(Item.REVIVE_ARMOR), "Should own Revive Armor");

        player.shield = 0;
        player.hp = 20;
        player.takeDamage(50);
        assertTrue(player.hp == player.getMaxHp(), "Revive Armor must restore full HP");
        assertTrue(player.shield == player.getMaxShield(), "Revive Armor must restore shield");
        assertTrue(player.consumeRevivedNotice(), "Revive notice flag must be raised");
        assertTrue(!player.getItems().has(Item.REVIVE_ARMOR), "Revive Armor must disappear after use");

        // Advance past 2.5s revive invulnerability, then die without Revive Armor
        player.update(3.0, 1.0);
        player.shield = 0;
        player.hp = 20;
        player.takeDamage(50);
        assertTrue(player.hp == 0, "Without Revive Armor, lethal hit should reduce HP to 0");
    }

    private static void testHeartBox() {
        Player player = new Player(new KeyHandler());
        int baseMax = player.getMaxHp();
        player.hp = 100;
        player.getItems().add(Item.HEART_BOX);
        player.hp = Math.min(player.getMaxHp(), player.hp + Item.HEART_BOX_HP_BONUS);
        assertTrue(player.getMaxHp() == baseMax + Item.HEART_BOX_HP_BONUS, "Heart Box must increase max HP");
        assertTrue(player.hp == 100 + Item.HEART_BOX_HP_BONUS, "Heart Box should grant bonus HP");
    }

    private static void testHardArmor() {
        Player player = new Player(new KeyHandler());
        player.getItems().add(Item.HARD_ARMOR);
        player.shield = 0;
        player.hp = 200;
        player.takeDamage(25);
        assertTrue(player.hp == 185, "Hard Armor should reduce 25 damage by 10 -> 15 taken");

        player.takeDamage(10);
        assertTrue(player.hp == 184, "Hard Armor should reduce 10 damage to minimum 1 -> 184");
    }

    private static void testHourglassAndGloves() {
        WeaponManager wm = new WeaponManager();
        Player player = new Player(new KeyHandler());
        player.getItems().add(Item.HOURGLASS);
        player.getItems().add(Item.GLOVES);

        wm.applyItemModifiers(
                player.getItems().getCooldownScale(),
                player.getItems().getBasicAttackSpeedMultiplier(),
                player.getItems().getUltiChargeMultiplier()
        );

        Skill basic = wm.current().skills().get(0);
        Skill q = wm.current().skills().get(1);
        assertClose(basic.actionSpeedScale(), 1.10, 1e-6, "Gloves must boost basic attack speed by 10%");
        assertClose(q.actionSpeedScale(), 1.0, 1e-6, "Gloves must only boost basic attack, not Q");
        assertClose(q.itemCooldownScale(), 0.90, 1e-6, "Hourglass must reduce cooldown scale to 0.90");

        q.beginCooldown(10.0);
        assertClose(q.cooldownRemaining(), 9.0, 1e-6, "Hourglass must reduce 10s cooldown to 9s");
    }

    private static void testWindBoots() {
        KeyHandler kh = new KeyHandler();
        Player pBase = new Player(kh);
        Player pBoots = new Player(kh);
        pBoots.getItems().add(Item.WIND_BOOTS);
        assertClose(pBoots.getItems().getMoveSpeedMultiplier(), 1.08, 1e-6, "Wind Boots must boost move speed by 8%");
        assertTrue(pBase.getItems().getMoveSpeedMultiplier() == 1.0, "Base move speed multiplier is 1.0");
    }

    private static void testBerserkerHelm() {
        Player player = new Player(new KeyHandler());
        player.getItems().add(Item.BERSERKER_HELM);
        player.shield = 0;
        player.hp = 200;
        player.takeDamage(25);
        assertTrue(player.hp == 150, "Berserker Helm must double incoming damage (25 -> 50)");

        final double[] targetHp = {100.0};
        CombatTarget dummy = new CombatTarget() {
            @Override public double x() { return 0; }
            @Override public double y() { return 0; }
            @Override public double radius() { return 16; }
            @Override public long deathRevision() { return 0; }
            @Override public boolean crowdControlImmune() { return false; }
            @Override public boolean isAlive() { return targetHp[0] > 0; }
            @Override public void apply(StatusEffect effect) {}
            @Override public void removeStatus(StatusEffect.Type type) {}
            @Override public void knockback(double angle, double distance, double duration) {}
            @Override public void takeDamage(double amount) { targetHp[0] -= amount; }
        };
        List<CombatTarget> targets = new ArrayList<>();
        targets.add(dummy);
        WielderControl ctrl = new WielderControl() {
            @Override public void lockMovement(double seconds) {}
            @Override public void setOpacity(double opacity, double seconds) {}
            @Override public void grantInvulnerability(double seconds) {}
            @Override public void clearInvulnerability() {}
            @Override public void setUntargetable(boolean enabled, double seconds) {}
            @Override public void setMovementSpeedMultiplier(double multiplier, double seconds) {}
            @Override public void teleport(double x, double y) {}
            @Override public void unlockMovement() {}
            @Override public void setDamageReduction(double fraction, double seconds) {}
            @Override public double damageReduction() { return 0; }
        };
        CombatContext ctx = new CombatContext(
                targets,
                new EffectManager(),
                false,
                ctrl,
                d -> {},
                (s, d) -> {},
                d -> {},
                (f, d) -> {}
        );
        ctx.setDamageMultiplier(player.getItems().getDamageDealtMultiplier());
        ctx.hit(dummy, new DamageInfo(15, "test", DamageInfo.DamageType.PHYSICAL));
        assertClose(targetHp[0], 70.0, 1e-6, "Berserker Helm must double dealt damage (15 -> 30)");
    }

    private static void testBattery() {
        Bow bowBase = new Bow();
        Bow bowBattery = new Bow();
        bowBattery.setEnergyGainMultiplier(Item.BATTERY_CHARGE_MULTIPLIER);
        bowBase.addEnergy(10.0);
        bowBattery.addEnergy(10.0);
        assertClose(bowBase.energy(), 10.0, 1e-6, "Base ulti energy gain");
        assertClose(bowBattery.energy(), 11.0, 1e-6, "Battery must increase ulti charge by 10%");
    }

    private static void testMaxFiveItemsDuplicatesAndResonance() {
        Player player = new Player(new KeyHandler());
        for (int i = 0; i < 5; i++) {
            assertTrue(player.grantItem(Item.HOURGLASS), "Should add duplicate Hourglass #" + (i + 1));
        }
        assertTrue(player.getItems().isFull(), "Inventory should be full at 5 items");
        assertTrue(!player.grantItem(Item.GLOVES), "Should reject 6th item when bag is 5/5");
        assertTrue(player.getItems().size() == 5, "Inventory size must stay 5");
        assertTrue(player.getItems().count(Item.HOURGLASS) == 5, "Should hold 5 copies of Hourglass");
        assertClose(player.getItems().getCooldownScale(), Math.pow(0.90, 5), 1e-6, "5 Hourglasses stack multiplicatively");

        // Resonance items: holding 2 Red Hares with GuanDao only triggers 1x resonance (4x damage, 2x incoming)
        Player guanDaoPlayer = new Player(new KeyHandler());
        entity.weapons.GuanDao guanDao = new entity.weapons.GuanDao();
        guanDaoPlayer.grantItem(Item.RED_HARE);
        guanDaoPlayer.grantItem(Item.RED_HARE);
        assertClose(guanDaoPlayer.getItems().getDamageDealtMultiplier(guanDao), 4.0, 1e-6,
                "Multiple Red Hares must only trigger GuanDao damage resonance once");
        assertClose(guanDaoPlayer.getItems().getIncomingDamageMultiplier(guanDao), 2.0, 1e-6,
                "Multiple Red Hares must only trigger GuanDao incoming resonance once");
        assertClose(guanDaoPlayer.getItems().getMoveSpeedMultiplier(guanDao), 1.44, 1e-6,
                "Multiple Red Hares still stack base move speed");
    }

    private static void testGroundItemDropSwapAndLevelClear() {
        Player player = new Player(new KeyHandler());
        player.grantItem(Item.HEART_BOX);
        player.grantItem(Item.GLOVES);
        player.grantItem(Item.GLOVES);
        player.grantItem(Item.WIND_BOOTS);
        player.grantItem(Item.BATTERY);
        assertTrue(player.getItems().isFull(), "Player should have 5 items");
        player.hp = player.getMaxHp(); // 250

        MapInteractionManager mgr = new MapInteractionManager();
        mgr.giveOrDropItem(Item.HOURGLASS, player, 100, 100, "Test: ", false);
        assertTrue(mgr.getGroundItems().size() == 1, "6th item must spawn as GroundItem");
        assertTrue(mgr.getGroundItems().get(0).item == Item.HOURGLASS, "GroundItem must be Hourglass");

        // Swap slot 0 (HEART_BOX) with GroundItem (HOURGLASS)
        double gx = mgr.getGroundItems().get(0).x;
        double gy = mgr.getGroundItems().get(0).y;
        assertTrue(mgr.swapSelectedSlotWithGroundItem(0, gx, gy, player, null), "Swap should succeed");
        assertTrue(player.getItems().get(0) == Item.HOURGLASS, "Slot 0 must now hold Hourglass");
        assertTrue(player.getItems().get(1) == Item.GLOVES && player.getItems().get(2) == Item.GLOVES,
                "Duplicate Gloves in slots 1 and 2 must remain intact");
        assertTrue(player.hp <= player.getMaxHp(), "HP must be clamped after dropping Heart Box");
        assertTrue(mgr.getGroundItems().size() == 1 && mgr.getGroundItems().get(0).item == Item.HEART_BOX,
                "Old Heart Box must be dropped on the ground");

        // Level change must clear ground items
        mgr.onLevelChange(1, null, player);
        assertTrue(mgr.getGroundItems().isEmpty(), "GroundItems must be cleared on level change");
    }

    private static void testLootPoolRules() {
        item.ItemInventory inv = new item.ItemInventory();
        java.util.Random rng = new java.util.Random(42);
        // Fill inventory with regular items
        inv.add(Item.HEART_BOX);
        inv.add(Item.GLOVES);
        for (int i = 0; i < 100; i++) {
            Item bossRoll = inv.rollBossChestItem(rng);
            assertTrue(!bossRoll.isResonanceItem(), "Boss Chest must NEVER roll resonance items: " + bossRoll);
        }
        List<Item> sacrificeChoices = inv.rollDistinctItems(3, rng);
        assertTrue(sacrificeChoices.size() == 3, "Sacrifice must offer 3 choices");
        assertTrue(sacrificeChoices.get(0) != sacrificeChoices.get(1)
                && sacrificeChoices.get(1) != sacrificeChoices.get(2)
                && sacrificeChoices.get(0) != sacrificeChoices.get(2),
                "Sacrifice 3 choices must be distinct");
    }

    private static void testShopPricing() {
        assertTrue(MapInteractionManager.scaleShopPrice(100, 0) == 100, "Stage 1 scale is 1.0");
        assertTrue(MapInteractionManager.scaleShopPrice(100, 1) == 125, "Stage 2 scale is 1.25");
        assertTrue(MapInteractionManager.scaleShopPrice(100, 2) == 156, "Stage 3 scale is 1.25^2 = 1.5625 -> 156");
        assertTrue(MapInteractionManager.computeShopPassiveItemPrice(Item.GLOVES, 75, 0) == 75,
                "Regular item stage 1 price has no 1.6x multiplier");
        assertTrue(MapInteractionManager.computeShopPassiveItemPrice(Item.GOLDEN_HEADBAND, 75, 0) == 120,
                "Resonance item stage 1 price is 1.6x (75 * 1.6 = 120)");
        assertTrue(MapInteractionManager.computeShopPassiveItemPrice(Item.DEMON_HEART, 75, 1) == 150,
                "Resonance item stage 2 price is round(75 * 1.6 * 1.25) = 150");
    }
}
