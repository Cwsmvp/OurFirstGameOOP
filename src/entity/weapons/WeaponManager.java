package entity.weapons;

import entity.combat.CombatContext;
import entity.combat.Wielder;
import entity.skill.Skill;
import java.awt.Graphics2D;
import java.util.List;

/** Owns the selected weapon and forwards its input and lifecycle calls. */
public final class WeaponManager {
    private static final int INITIAL_SLOT = 1;

    private final WeaponCatalog catalog;
    private Weapon current;
    private boolean basicAttackHeld;

    public WeaponManager() {
        catalog = new WeaponCatalog();
        current = catalog.get(INITIAL_SLOT);
        if (current == null) {
            throw new IllegalStateException("No weapon config found in res/data/weapons");
        }
    }

    public Weapon current() {
        return current;
    }

    public WeaponCatalog getCatalog() {
        return catalog;
    }

    public boolean select(int slot) {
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
