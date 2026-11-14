import entity.Facing;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;
import entity.combat.EffectManager;
import entity.combat.StatusEffect;
import entity.combat.Wielder;
import entity.combat.WielderControl;
import entity.weapons.Katana;
import entity.weapons.KatanaMarkManager;

import java.util.ArrayList;
import java.util.List;

public class KatanaG2Check {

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
        int hitCount = 0;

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
        @Override public void takeDamage(double amount) { damageTaken += amount; hitCount++; }
    }

    static class MockControl implements WielderControl {
        double speedMultiplier = 1.0;
        @Override public void lockMovement(double seconds) {}
        @Override public void setOpacity(double opacity, double seconds) {}
        @Override public void grantInvulnerability(double seconds) {}
        @Override public void clearInvulnerability() {}
        @Override public void setUntargetable(boolean enabled, double seconds) {}
        @Override public void setMovementSpeedMultiplier(double multiplier, double seconds) { speedMultiplier = multiplier; }
        @Override public void teleport(double x, double y) {}
        @Override public void unlockMovement() {}
        @Override public void setDamageReduction(double fraction, double seconds) {}
        @Override public double damageReduction() { return 0; }
    }

    public static void main(String[] args) {
        System.out.println("--- Running Katana G2 Verification Check ---");

        Katana katana = new Katana();
        KatanaMarkManager markMgr = katana.getMarkManager();

        MockTarget targetA = new MockTarget(150, 100, 16);
        MockTarget targetB = new MockTarget(500, 400, 16); // Far target
        MockTarget targetOffscreen = new MockTarget(2500, 1800, 16); // Way off-screen target

        List<CombatTarget> targets = new ArrayList<>(List.of(targetA, targetB, targetOffscreen));
        MockControl control = new MockControl();
        MockWielder wielder = new MockWielder();
        CombatContext context = new CombatContext(targets, new EffectManager(), true, control,
                dmg -> {}, (s, d) -> {}, st -> {}, (s, f) -> {});

        // 1. Verify Mark Logic (3 hits = 1 mark)
        System.out.println("1. Testing Mark hit counter and accumulation...");
        markMgr.registerHit(targetA);
        KatanaMarkManager.MarkData dataA = markMgr.getMarkData(targetA);
        if (dataA.hitCount != 1 || dataA.hasMark) {
            throw new AssertionError("Hit 1 should yield hitCount=1, hasMark=false");
        }

        markMgr.registerHit(targetA);
        if (dataA.hitCount != 2 || dataA.hasMark) {
            throw new AssertionError("Hit 2 should yield hitCount=2, hasMark=false");
        }

        markMgr.registerHit(targetA);
        if (dataA.hitCount != 0 || !dataA.hasMark || dataA.markDurationTimer <= 7.0) {
            throw new AssertionError("Hit 3 should apply Mark and reset counter! Got: hasMark=" + dataA.hasMark);
        }
        System.out.println("[PASS] 3 hits applied Mark correctly (duration = " + dataA.markDurationTimer + "s)");

        // 2. Extra hits while marked do not increment counter
        markMgr.registerHit(targetA);
        if (dataA.hitCount != 0 || !dataA.hasMark) {
            throw new AssertionError("Extra hits on marked target should not change hitCount!");
        }
        System.out.println("[PASS] Extra hits on marked target do not reset counter");

        // 3. Mark duration and hit counter timeout
        MockTarget targetTimeout = new MockTarget(80, 80, 10);
        markMgr.registerHit(targetTimeout);
        // Simulate 4.5s
        markMgr.update(4.5);
        if (markMgr.getMarkData(targetTimeout).hitCount != 0) {
            throw new AssertionError("Hit counter should reset to 0 after 4s timeout!");
        }
        System.out.println("[PASS] Hit counter timeout reset after 4s");

        // 4. Hold-to-Charge "nhập đao"
        System.out.println("2. Testing Hold-to-Charge and Slowdown...");
        wielder.aimX = 150;
        wielder.aimY = 116; // aiming at targetA

        // Start hold
        katana.cast(0, wielder);
        katana.setBasicAttackHeld(true);

        // Update for 0.4s (exceeds holdThreshold 0.35s)
        for (double t = 0; t < 0.40; t += 0.016) {
            katana.update(0.016, wielder, context);
        }

        if (control.speedMultiplier > 0.6) {
            throw new AssertionError("Movement speed should be reduced to 0.5 during charge! Got: " + control.speedMultiplier);
        }
        System.out.println("[PASS] Hold-to-Charge entered: speed reduced to " + control.speedMultiplier);

        // 5. Release Charge: Strong Slash + Map-wide Detonation
        System.out.println("3. Testing Strong Slash and Map-wide Detonation...");
        // Setup marks: mark targetB and targetOffscreen as well
        markMgr.applyMarkInstantly(targetB);
        markMgr.applyMarkInstantly(targetOffscreen);

        if (!markMgr.hasMark(targetA) || !markMgr.hasMark(targetB) || !markMgr.hasMark(targetOffscreen)) {
            throw new AssertionError("Targets A, B, and Offscreen must be marked before detonation test!");
        }

        double dmgABefore = targetA.damageTaken;
        double dmgBBefore = targetB.damageTaken;
        double dmgOffBefore = targetOffscreen.damageTaken;

        // Release mouse to fire Strong Slash + Detonate
        katana.setBasicAttackHeld(false);

        // Target A is in front, so it should receive Strong Slash (72 dmg) immediately
        double dmgAAfterSlash = targetA.damageTaken - dmgABefore;
        if (dmgAAfterSlash < 70) {
            throw new AssertionError("Target A in front should take ~72 dmg from Strong Slash! Got: " + dmgAAfterSlash);
        }
        System.out.println("[PASS] Strong Slash hit target A for " + dmgAAfterSlash + " damage");

        // Marks should now be consumed
        if (markMgr.hasMark(targetA) || markMgr.hasMark(targetB) || markMgr.hasMark(targetOffscreen)) {
            throw new AssertionError("All marks should be consumed upon detonation!");
        }
        System.out.println("[PASS] All marks consumed upon detonation trigger");

        // Simulate 0.35s of time for 6 cuts @ 40ms to complete across all targets
        for (double t = 0; t < 0.35; t += 0.016) {
            katana.update(0.016, wielder, context);
        }

        double cutsA = targetA.damageTaken - dmgABefore - dmgAAfterSlash;
        double cutsB = targetB.damageTaken - dmgBBefore;
        double cutsOff = targetOffscreen.damageTaken - dmgOffBefore;

        System.out.println("Detonation damage results: Target A cuts=" + cutsA + ", Target B cuts=" + cutsB + ", Target Offscreen cuts=" + cutsOff);

        if (cutsB < 60 || cutsB > 72) {
            throw new AssertionError("Target B should receive 6 cuts x 11 dmg = 66 dmg! Got: " + cutsB);
        }
        if (cutsOff < 60 || cutsOff > 72) {
            throw new AssertionError("Off-screen Target should also receive 6 cuts x 11 dmg = 66 dmg! Got: " + cutsOff);
        }
        System.out.println("[PASS] All marked targets across whole map (including off-screen) took full 6 cuts (66 dmg)!");

        // 6. Hold Release Cooldown
        System.out.println("4. Testing Hold Release Cooldown...");
        boolean castDuringCd = katana.cast(0, wielder);
        if (castDuringCd) {
            throw new AssertionError("Cannot cast during holdReleaseCooldown!");
        }
        System.out.println("[PASS] Attack blocked during hold release cooldown");

        // 7. Debug Action F6 and F7
        System.out.println("5. Testing F6 and F7 Debug Tools...");
        katana.debugAction(2, wielder, context); // F7: reset cooldown
        boolean castAfterReset = katana.cast(0, wielder);
        if (!castAfterReset) {
            throw new AssertionError("F7 should reset cooldown and allow casting!");
        }
        katana.setBasicAttackHeld(false);

        // F6: instantly mark closest target
        katana.debugAction(1, wielder, context);
        if (!markMgr.hasMark(targetA)) {
            throw new AssertionError("F6 should apply mark instantly to closest target (targetA)!");
        }
        System.out.println("[PASS] F6 instantly marked closest target, F7 reset cooldown");

        System.out.println(">>> ALL KATANA G2 CHECKS PASSED SUCCESSFULLY! <<<");
    }
}
