package entity.weapons;

import entity.combat.CombatContext;
import entity.combat.Wielder;
import entity.skill.Skill;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Owns the selected weapon and forwards its input and lifecycle calls. */
public final class WeaponManager {
    public static final int MAX_EQUIPPED = 3;
    private static final int BOSS_DROP_FLOORS = 4;
    private static final int INITIAL_SLOT = 1;

    private final WeaponCatalog catalog;
    private final Weapon[] equipped = new Weapon[MAX_EQUIPPED];
    private final List<Weapon> floorDrops = new ArrayList<>();
    private final boolean[] floorDropClaimed = new boolean[BOSS_DROP_FLOORS];
    private int currentSlotIndex;
    private Weapon current;
    private boolean basicAttackHeld;

    public WeaponManager() {
        catalog = new WeaponCatalog();
        for (int i = 0; i < MAX_EQUIPPED; i++) {
            equipped[i] = catalog.get(i + 1);
        }
        currentSlotIndex = INITIAL_SLOT - 1;
        current = equipped[currentSlotIndex] != null ? equipped[currentSlotIndex] : catalog.get(INITIAL_SLOT);
        if (current == null) {
            throw new IllegalStateException("No weapon config found in res/data/weapons");
        }
        for (Weapon weapon : catalog.all()) {
            if (weapon != null && !isEquipped(weapon)) {
                floorDrops.add(weapon);
            }
        }
        Collections.shuffle(floorDrops, new Random());
    }

    private boolean isEquipped(Weapon weapon) {
        for (Weapon w : equipped) {
            if (w == weapon) {
                return true;
            }
        }
        return false;
    }

    public Weapon current() {
        return current;
    }

    public int currentSlot() {
        return currentSlotIndex + 1;
    }

    public List<Weapon> equipped() {
        return Collections.unmodifiableList(Arrays.asList(equipped));
    }

    public BufferedImage icon(Weapon weapon) {
        return catalog.icon(weapon);
    }

    public WeaponCatalog getCatalog() {
        return catalog;
    }

    public boolean selectEquipped(int slot) {
        int index = slot - 1;
        if (index < 0 || index >= MAX_EQUIPPED) {
            return false;
        }
        if (current != null && !current.canSwitchWeapon()) {
            return false;
        }
        Weapon selected = equipped[index];
        if (selected == null) {
            return false;
        }
        setBasicAttackHeld(false);
        currentSlotIndex = index;
        current = selected;
        return true;
    }

    public boolean select(int slot) {
        if (slot >= 1 && slot <= MAX_EQUIPPED) {
            return selectEquipped(slot);
        }
        if (current != null && !current.canSwitchWeapon()) {
            return false;
        }
        Weapon selected = catalog.get(slot);
        if (selected == null) {
            return false;
        }
        setBasicAttackHeld(false);
        current = selected;
        return true;
    }

    /** Returns the unique boss weapon drop for floors 1..4 (0-indexed 0..3), or null on floor 5 or if already claimed. */
    public Weapon consumeFloorBossDrop(int level) {
        if (level < 0 || level >= BOSS_DROP_FLOORS || floorDropClaimed[level] || level >= floorDrops.size()) {
            return null;
        }
        floorDropClaimed[level] = true;
        return floorDrops.get(level);
    }

    /** Replaces the weapon at 0-based slotIndex (0..2) with newWeapon; the old weapon is discarded. */
    public Weapon replaceWeapon(int slotIndex, Weapon newWeapon) {
        if (slotIndex < 0 || slotIndex >= MAX_EQUIPPED || newWeapon == null) {
            return null;
        }
        Weapon old = equipped[slotIndex];
        equipped[slotIndex] = newWeapon;
        if (current == old || currentSlotIndex == slotIndex) {
            setBasicAttackHeld(false);
            current = newWeapon;
            currentSlotIndex = slotIndex;
        }
        return old;
    }

    public boolean cast(int slot, Wielder wielder) {
        return current.cast(slot, wielder);
    }

    public void setBasicAttackHeld(boolean held) {
        basicAttackHeld = held;
        current.setBasicAttackHeld(held);
    }

    public void update(double dt, Wielder wielder, CombatContext context) {
        current.update(dt, wielder, context);
        List<Skill> skills = current.skills();
        if (basicAttackHeld && !skills.isEmpty() && skills.get(0).ready()) {
            current.cast(0, wielder);
        }
    }

    public void drawUnder(Graphics2D g, Wielder wielder, CombatContext context) {
        current.drawUnder(g, wielder, context);
    }

    public void draw(Graphics2D g, Wielder wielder, CombatContext context) {
        current.draw(g, wielder, context);
    }

    public void drawTop(Graphics2D g, Wielder wielder, CombatContext context) {
        current.drawTop(g, wielder, context);
    }

    public void onPause(Wielder wielder, CombatContext context) {
        current.onPause(wielder, context);
    }

    public void debugFillEnergy() {
        for (Weapon w : catalog.all()) {
            if (w != null) {
                w.debugFillEnergy();
                for (Skill s : w.skills()) {
                    s.beginCooldown(0);
                }
            }
        }
    }

    public void fillAllUltimateEnergy() {
        for (Weapon w : catalog.all()) {
            if (w != null) {
                w.debugFillEnergy();
            }
        }
    }

    /** Syncs passive item modifiers (cooldown reduction, basic attack speed, ulti charge) across all weapons. */
    public void applyItemModifiers(double cooldownScale, double basicAttackSpeedMultiplier, double energyGainMultiplier) {
        for (Weapon w : catalog.all()) {
            if (w == null) continue;
            w.setEnergyGainMultiplier(energyGainMultiplier);
            List<Skill> skills = w.skills();
            for (int i = 0; i < skills.size(); i++) {
                Skill s = skills.get(i);
                s.setItemCooldownScale(cooldownScale);
                s.setActionSpeedScale(i == 0 ? basicAttackSpeedMultiplier : 1.0);
            }
        }
    }
}
