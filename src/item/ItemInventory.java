package item;

import entity.weapons.Brush;
import entity.weapons.GuanDao;
import entity.weapons.Katana;
import entity.weapons.RuyiStaff;
import entity.weapons.Weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Tracks passive items owned by the player (up to MAX_ITEMS = 5, duplicates allowed)
 * and computes their active modifiers.
 */
public final class ItemInventory {

    public static final int MAX_ITEMS = 5;
    public static final double MIN_COOLDOWN_SCALE = 0.30; // max 70% cooldown reduction

    private final List<Item> slots = new ArrayList<>();

    public boolean add(Item item) {
        if (item == null || slots.size() >= MAX_ITEMS) return false;
        slots.add(item);
        return true;
    }

    public boolean isFull() {
        return slots.size() >= MAX_ITEMS;
    }

    public int size() {
        return slots.size();
    }

    public Item get(int index) {
        if (index < 0 || index >= slots.size()) return null;
        return slots.get(index);
    }

    public List<Item> asList() {
        return Collections.unmodifiableList(slots);
    }

    public Item removeAt(int index) {
        if (index < 0 || index >= slots.size()) return null;
        return slots.remove(index);
    }

    public Item replaceAt(int index, Item newItem) {
        if (newItem == null || index < 0 || index >= slots.size()) return null;
        Item old = slots.get(index);
        slots.set(index, newItem);
        return old;
    }

    /** Consumes one charge of the given item (e.g. Revive Armor). Returns true if consumed. */
    public boolean consume(Item item) {
        if (item == null) return false;
        int idx = slots.indexOf(item);
        if (idx < 0) return false;
        slots.remove(idx);
        return true;
    }

    public boolean has(Item item) {
        return count(item) > 0;
    }

    public int count(Item item) {
        if (item == null) return 0;
        int total = 0;
        for (Item owned : slots) {
            if (owned == item) total++;
        }
        return total;
    }

    public boolean isEmpty() {
        return slots.isEmpty();
    }

    public void clear() {
        slots.clear();
    }

    /** Returns an ordered snapshot of owned items and their stack counts. */
    public Map<Item, Integer> entries() {
        Map<Item, Integer> snapshot = new LinkedHashMap<>();
        for (Item item : slots) {
            snapshot.put(item, snapshot.getOrDefault(item, 0) + 1);
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /**
     * Rolls a random item from the 8 regular (non-resonance) items for Boss Chests.
     * Duplicates with items currently in the player's inventory are allowed.
     */
    public Item rollBossChestItem(Random rng) {
        Random random = rng != null ? rng : new Random();
        List<Item> pool = new ArrayList<>();
        for (Item candidate : Item.values()) {
            if (!candidate.isResonanceItem()) {
                pool.add(candidate);
            }
        }
        return pool.get(random.nextInt(pool.size()));
    }

    /**
     * Rolls a random item from the full Event Chest pool.
     * Duplicates with items currently in the player's inventory are allowed.
     */
    public Item rollEventChestItem(Random rng) {
        Random random = rng != null ? rng : new Random();
        Item[] all = Item.values();
        return all[random.nextInt(all.length)];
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
        if (c <= 0) return 1.0;
        return Math.max(MIN_COOLDOWN_SCALE, Math.pow(Item.HOURGLASS_COOLDOWN_SCALE, c));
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
        if (has(Item.RED_HARE) && currentWeapon instanceof GuanDao) {
            mult *= Item.RED_HARE_GUANDAO_DAMAGE_MULTIPLIER;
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
        if (has(Item.RED_HARE) && currentWeapon instanceof GuanDao) {
            mult *= Item.RED_HARE_GUANDAO_INCOMING_MULTIPLIER;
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
            if (currentWeapon instanceof Katana) {
                mult *= Item.DEMON_HEART_KATANA_CHARGE_MULTIPLIER;
                if (heart > 1) {
                    mult *= Math.pow(Item.DEMON_HEART_CHARGE_MULTIPLIER, heart - 1);
                }
            } else {
                mult *= Math.pow(Item.DEMON_HEART_CHARGE_MULTIPLIER, heart);
            }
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
