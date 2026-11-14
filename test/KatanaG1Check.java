import entity.Facing;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;
import entity.combat.ObbHitbox;
import entity.combat.StatusEffect;
import entity.combat.SweptObbChecker;
import entity.combat.Wielder;
import entity.combat.WielderControl;
import entity.weapons.Katana;
import entity.weapons.Weapon;
import entity.weapons.WeaponCatalog;

import java.util.ArrayList;
import java.util.List;

public class KatanaG1Check {

    static class MockWielder implements Wielder {
        double x = 100, y = 100;
        Facing facing = Facing.DOWN;
        double aimX = 200, aimY = 100;

        @Override public double x() { return x; }
        @Override public double y() { return y; }
        @Override public Facing facing() { return facing; }
        @Override public double aimX() { return aimX; }
        @Override public double aimY() { return aimY; }
        @Override public boolean isDodging() { return false; }
        @Override public boolean isBlocking() { return false; }
        @Override public boolean isUntargetable() { return false; }
    }

    static class MockTarget implements CombatTarget {
        double x, y, r;
        boolean alive = true;
        double damageTaken = 0;

        MockTarget(double x, double y, double r) {
            this.x = x; this.y = y; this.r = r;
        }

        @Override public double x() { return x; }
        @Override public double y() { return y; }
        @Override public double radius() { return r; }
        @Override public long deathRevision() { return 1; }
        @Override public boolean crowdControlImmune() { return false; }
        @Override public boolean isAlive() { return alive; }
        @Override public void apply(StatusEffect effect) {}
        @Override public void removeStatus(StatusEffect.Type type) {}
        @Override public void knockback(double angle, double distance, double duration) {}
        @Override public void takeDamage(double amount) { damageTaken += amount; }
    }

    static class MockControl implements WielderControl {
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
    }

    public static void main(String[] args) {
        System.out.println("--- Running Katana G1 Verification Check ---");

        // 1. Verify Catalog loading
        WeaponCatalog catalog = new WeaponCatalog();
        Weapon w = catalog.get(7);
        if (!(w instanceof Katana katana)) {
            throw new AssertionError("Slot 7 must be Katana, got: " + w);
        }
        System.out.println("[PASS] Katana loaded from slot 7: " + katana.name());

        if (katana.skills().size() != 3) {
            throw new AssertionError("Katana must have 3 skills, got: " + katana.skills().size());
        }
        System.out.println("[PASS] Katana has 3 skills: " +
                katana.skills().get(0).name() + ", " +
                katana.skills().get(1).name() + ", " +
                katana.skills().get(2).name());

        // 2. Setup context & mock actors
        MockWielder wielder = new MockWielder();
        List<CombatTarget> targets = new ArrayList<>();
        MockTarget dummy = new MockTarget(150, 100, 15);
        targets.add(dummy);

        CombatContext context = new CombatContext(targets, new entity.combat.EffectManager(), true, new MockControl(),
                dmg -> {}, (shake, sec) -> {}, stop -> {}, (sec, f) -> {});

        // 3. Test Idle pose update across 4 facings
        for (Facing f : Facing.values()) {
            wielder.facing = f;
            katana.update(0.016, wielder, context);
        }
        System.out.println("[PASS] Katana idle pose updated across all 4 facings");

        // 4. Test Swept Collision Checker
        SweptObbChecker checker = new SweptObbChecker();
        // Pivot at (100, 100), blade along 0 to 60px. Target at (130, 100, r=10).
        // Rotate from -0.8 rad to +0.8 rad across the target angle (0.0 rad).
        boolean sweptHit = checker.checkSweptBladeRotation(
                100, 100, 31.0, 23.0, 8.0,
                -0.8, 0.8,
                dummy
        );
        if (!sweptHit) {
            throw new AssertionError("Swept collision check should detect target directly in swing path!");
        }
        System.out.println("[PASS] Swept collision detection correctly detected target in rotational path");

        // Target far outside swing path (e.g. at 300, 300)
        MockTarget farTarget = new MockTarget(300, 300, 15);
        boolean sweptMiss = checker.checkSweptBladeRotation(
                100, 100, 31.0, 23.0, 8.0,
                -0.8, 0.8,
                farTarget
        );
        if (sweptMiss) {
            throw new AssertionError("Swept collision should not hit far target!");
        }
        System.out.println("[PASS] Swept collision correctly misses out-of-range target");

        // 5. Test Combo Execution (Step 1 -> Step 2 -> Step 3)
        // Aim at dummy (150, 100) -> aimAngle is 0.0 rad (directly to the right)
        wielder.aimX = 150;
        wielder.aimY = 116; // center is at y = 116

        // Trigger Step 1 (Tap LMB: press + release)
        boolean cast1 = katana.cast(0, wielder);
        katana.setBasicAttackHeld(false);
        if (!cast1) throw new AssertionError("Cast combo step 1 should succeed!");

        // Simulate through windup and active
        double damageBefore = dummy.damageTaken;
        for (double t = 0; t < 0.25; t += 0.016) {
            katana.update(0.016, wielder, context);
        }
        if (dummy.damageTaken <= damageBefore) {
            throw new AssertionError("Dummy should have taken damage from combo step 1!");
        }
        System.out.println("[PASS] Combo step 1 hit dummy! Damage taken: " + dummy.damageTaken);

        // Advance to Step 2 (Tap LMB: press + release)
        boolean cast2 = katana.cast(0, wielder);
        katana.setBasicAttackHeld(false);
        if (!cast2) throw new AssertionError("Cast combo step 2 should succeed during window!");
        damageBefore = dummy.damageTaken;
        for (double t = 0; t < 0.25; t += 0.016) {
            katana.update(0.016, wielder, context);
        }
        if (dummy.damageTaken <= damageBefore) {
            throw new AssertionError("Dummy should have taken damage from combo step 2!");
        }
        System.out.println("[PASS] Combo step 2 hit dummy! Total damage: " + dummy.damageTaken);

        // Advance to Step 3 (Sheath return)
        boolean cast3 = katana.cast(0, wielder);
        katana.setBasicAttackHeld(false);
        if (!cast3) throw new AssertionError("Cast combo step 3 should succeed during window!");
        for (double t = 0; t < 0.35; t += 0.016) {
            katana.update(0.016, wielder, context);
        }
        System.out.println("[PASS] Combo step 3 sheath return completed cleanly!");

        // 6. Test Hold does not auto-repeat
        katana.setBasicAttackHeld(true);
        // After full combo, if held, skill(0).ready() should be false
        boolean readyWhileHeld = katana.skills().get(0).ready();
        if (readyWhileHeld) {
            throw new AssertionError("Katana basic attack should NOT be ready while held after combo!");
        }
        System.out.println("[PASS] Katana does not auto-repeat while mouse is held!");

        // Releasing mouse triggers tap combo; after completing, it returns to idle ready
        katana.setBasicAttackHeld(false);
        for (double t = 0; t < 0.9; t += 0.016) {
            katana.update(0.016, wielder, context);
        }
        boolean readyAfterRelease = katana.skills().get(0).ready();
        if (!readyAfterRelease) {
            throw new AssertionError("Katana basic attack should be ready after returning to idle!");
        }
        System.out.println("[PASS] Katana is ready for next combo after returning to idle!");

        System.out.println(">>> ALL KATANA G1 CHECKS PASSED SUCCESSFULLY! <<<");
    }
}
