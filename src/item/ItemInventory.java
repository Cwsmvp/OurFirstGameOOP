package item;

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
        int c = count(Item.WIND_BOOTS);
        return c <= 0 ? 1.0 : Math.pow(Item.WIND_BOOTS_MOVE_SPEED_MULTIPLIER, c);
    }

    public double getDamageDealtMultiplier() {
        int c = count(Item.BERSERKER_HELM);
        return c <= 0 ? 1.0 : Math.pow(Item.BERSERKER_DAMAGE_MULTIPLIER, c);
    }

    public double getIncomingDamageMultiplier() {
        int c = count(Item.BERSERKER_HELM);
        return c <= 0 ? 1.0 : Math.pow(Item.BERSERKER_DAMAGE_MULTIPLIER, c);
    }

    public double getUltiChargeMultiplier() {
        int c = count(Item.BATTERY);
        return c <= 0 ? 1.0 : Math.pow(Item.BATTERY_CHARGE_MULTIPLIER, c);
    }
}
