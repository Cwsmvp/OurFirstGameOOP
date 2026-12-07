package item;

import entity.weapons.Brush;
import entity.weapons.GuanDao;
import entity.weapons.Katana;
import entity.weapons.RuyiStaff;
import entity.weapons.Weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Tracks Boss-Chest-exclusive items owned by the player and computes their active modifiers.
 */
public final class ItemInventory {

    private final EnumMap<Item, Integer> counts = new EnumMap<>(Item.class);
    private final List<Item> order = new ArrayList<>();

    public void add(Item item) {
        if (item == null) return;
        int prev = counts.getOrDefault(item, 0);
        if (prev == 0) {
            order.add(item);
        }
        counts.put(item, prev + 1);
    }

    /** Consumes one charge of the given item (e.g. Revive Armor). Returns true if consumed. */
    public boolean consume(Item item) {
        if (item == null) return false;
        int prev = counts.getOrDefault(item, 0);
        if (prev <= 0) return false;
        if (prev == 1) {
            counts.remove(item);
            order.remove(item);
        } else {
            counts.put(item, prev - 1);
        }
        return true;
    }

    public boolean has(Item item) {
        return count(item) > 0;
    }

    public int count(Item item) {
        return item == null ? 0 : counts.getOrDefault(item, 0);
    }

    public boolean isEmpty() {
        return order.isEmpty();
    }

    public void clear() {
        counts.clear();
        order.clear();
    }

    /** Returns an ordered snapshot of owned items and their stack counts. */
    public Map<Item, Integer> entries() {
        Map<Item, Integer> snapshot = new LinkedHashMap<>();
        for (Item item : order) {
            int c = counts.getOrDefault(item, 0);
            if (c > 0) snapshot.put(item, c);
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /**
     * Rolls a random item from the 8 Boss-Chest-exclusive items.
     * Prefers items not yet owned so players see variety across bosses, and falls back to all 8 if all are owned.
     */
    public Item rollBossChestItem(Random rng) {
        Random random = rng != null ? rng : new Random();
        List<Item> pool = new ArrayList<>();
        for (Item candidate : Item.values()) {
            if (!has(candidate)) {
                pool.add(candidate);
            }
        }
        if (pool.isEmpty()) {
            Collections.addAll(pool, Item.values());
        }
        return pool.get(random.nextInt(pool.size()));
    }

    /** Rolls {@code count} distinct random items from all available items. */
    public List<Item> rollDistinctItems(int count, Random rng) {
        Random random = rng != null ? rng : new Random();
        List<Item> pool = new ArrayList<>();
        Collections.addAll(pool, Item.values());
        Collections.shuffle(pool, random);
        return new ArrayList<>(pool.subList(0, Math.min(Math.max(0, count), pool.size())));
    }

    public int getBonusMaxHp() {
        return count(Item.HEART_BOX) * Item.HEART_BOX_HP_BONUS;
    }

    public int getFlatDamageReduction() {
        return count(Item.HARD_ARMOR) * Item.HARD_ARMOR_FLAT_REDUCTION;
    }

    public double getCooldownScale() {
        int c = count(Item.HOURGLASS);
        return c <= 0 ? 1.0 : Math.pow(Item.HOURGLASS_COOLDOWN_SCALE, c);
    }

    public double getBasicAttackSpeedMultiplier() {
        int c = count(Item.GLOVES);
        return c <= 0 ? 1.0 : Math.pow(Item.GLOVES_ATTACK_SPEED_MULTIPLIER, c);
    }

    public double getMoveSpeedMultiplier() {
        return getMoveSpeedMultiplier(null);
    }

    public double getMoveSpeedMultiplier(Weapon currentWeapon) {
        double mult = 1.0;
        int boots = count(Item.WIND_BOOTS);
        if (boots > 0) mult *= Math.pow(Item.WIND_BOOTS_MOVE_SPEED_MULTIPLIER, boots);
        int headband = count(Item.GOLDEN_HEADBAND);
        if (headband > 0 && !(currentWeapon instanceof RuyiStaff)) {
            mult *= Math.pow(Item.GOLDEN_HEADBAND_SPEED_MULTIPLIER, headband);
        }
        int hare = count(Item.RED_HARE);
        if (hare > 0) mult *= Math.pow(Item.RED_HARE_SPEED_MULTIPLIER, hare);
        return mult;
    }

    public double getDamageDealtMultiplier() {
        return getDamageDealtMultiplier(null);
    }

    public double getDamageDealtMultiplier(Weapon currentWeapon) {
        double mult = 1.0;
        int helm = count(Item.BERSERKER_HELM);
        if (helm > 0) mult *= Math.pow(Item.BERSERKER_DAMAGE_MULTIPLIER, helm);
        int headband = count(Item.GOLDEN_HEADBAND);
        if (headband > 0 && !(currentWeapon instanceof RuyiStaff)) {
            mult *= Math.pow(Item.GOLDEN_HEADBAND_DAMAGE_MULTIPLIER, headband);
        }
        int hare = count(Item.RED_HARE);
        if (hare > 0 && currentWeapon instanceof GuanDao) {
            mult *= Math.pow(Item.RED_HARE_GUANDAO_DAMAGE_MULTIPLIER, hare);
        }
        int heart = count(Item.DEMON_HEART);
        if (heart > 0) {
            mult *= Math.pow(Item.DEMON_HEART_DAMAGE_MULTIPLIER, heart);
        }
        return mult;
    }

    public double getIncomingDamageMultiplier() {
        return getIncomingDamageMultiplier(null);
    }

    public double getIncomingDamageMultiplier(Weapon currentWeapon) {
        double mult = 1.0;
        int helm = count(Item.BERSERKER_HELM);
        if (helm > 0) mult *= Math.pow(Item.BERSERKER_DAMAGE_MULTIPLIER, helm);
        int headband = count(Item.GOLDEN_HEADBAND);
        if (headband > 0) mult *= Math.pow(Item.GOLDEN_HEADBAND_INCOMING_MULTIPLIER, headband);
        int hare = count(Item.RED_HARE);
        if (hare > 0 && currentWeapon instanceof GuanDao) {
            mult *= Math.pow(Item.RED_HARE_GUANDAO_INCOMING_MULTIPLIER, hare);
        }
        return mult;
    }

    public double getUltiChargeMultiplier() {
        return getUltiChargeMultiplier(null);
    }

    public double getUltiChargeMultiplier(Weapon currentWeapon) {
        double mult = 1.0;
        int battery = count(Item.BATTERY);
        if (battery > 0) mult *= Math.pow(Item.BATTERY_CHARGE_MULTIPLIER, battery);
        int heart = count(Item.DEMON_HEART);
        if (heart > 0) {
            double perStack = (currentWeapon instanceof Katana)
                    ? Item.DEMON_HEART_KATANA_CHARGE_MULTIPLIER
                    : Item.DEMON_HEART_CHARGE_MULTIPLIER;
            mult *= Math.pow(perStack, heart);
        }
        return mult;
    }

    public boolean hasEnvironmentalDamageImmunity() {
        return has(Item.RED_HARE);
    }

    public int getMaxShieldOverride(int baseMaxShield) {
        return has(Item.DAOIST_ROBE) ? Math.max(baseMaxShield, Item.DAOIST_ROBE_MAX_SHIELD) : baseMaxShield;
    }

    public boolean hasRuyiClone(Weapon currentWeapon) {
        return has(Item.GOLDEN_HEADBAND) && currentWeapon instanceof RuyiStaff;
    }

    public boolean hasBrushExecute(Weapon currentWeapon) {
        return has(Item.DAOIST_ROBE) && currentWeapon instanceof Brush;
    }

    public double getDemonHeartLifesteal(Weapon currentWeapon) {
        return (has(Item.DEMON_HEART) && currentWeapon instanceof Katana)
                ? Item.DEMON_HEART_KATANA_LIFESTEAL
                : 0.0;
    }

    public int getDemonHeartExtraMonsters(Weapon currentWeapon) {
        if (!has(Item.DEMON_HEART)) return 0;
        return (currentWeapon instanceof Katana) ? 4 : 2;
    }

    public double getDemonHeartMonsterDamageMultiplier(Weapon currentWeapon) {
        if (!has(Item.DEMON_HEART)) return 1.0;
        return (currentWeapon instanceof Katana) ? 1.30 : 1.15;
    }

    public double getDemonHeartMonsterHpMultiplier(Weapon currentWeapon) {
        if (!has(Item.DEMON_HEART)) return 1.0;
        return (currentWeapon instanceof Katana) ? 1.50 : 1.30;
    }
}
