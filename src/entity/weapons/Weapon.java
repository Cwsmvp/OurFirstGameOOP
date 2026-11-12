package entity.weapons;

import entity.combat.Wielder;
import entity.combat.CombatContext;
import entity.skill.Skill;
import java.awt.Graphics2D;
import java.util.List;

/** Independent combat actor. It receives a read-only view of its wielder. */
public abstract class Weapon {
    public abstract String name();
    public abstract List<Skill> skills();
    public abstract void update(double dt, Wielder wielder, CombatContext context);
    public abstract void draw(Graphics2D g, Wielder wielder, CombatContext context);
    public void drawUnder(Graphics2D g, Wielder wielder, CombatContext context) { }
    /** Optional final weapon detail rendered above world effects. */
    public void drawTop(Graphics2D g, Wielder wielder, CombatContext context) { }
    /** Called before the play state is suspended. */
    public void onPause(Wielder wielder, CombatContext context) { }
    public abstract double energy();
    public abstract double maxEnergy();
    public abstract boolean cast(int slot, Wielder wielder);
    public void debugFillEnergy() { }
    public void onDamageDealt(double amount) { }
    public void setBasicAttackHeld(boolean held) { }
    public boolean canSwitchWeapon() { return true; }
}
