import entity.Facing;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.EffectManager;
import entity.combat.Hitbox;
import entity.combat.StatusEffect;
import entity.combat.Wielder;
import entity.combat.WielderControl;
import entity.weapons.Katana;
import entity.weapons.KatanaMarkManager;

import java.util.ArrayList;
import java.util.List;

public class KatanaG3Check {

    static class MockWielder implements Wielder {
        double x = 100, y = 100;
        Facing facing = Facing.RIGHT;
        double aimX = 300, aimY = 100; // aiming right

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
        MockWielder wielder;
        boolean locked = false;
        double speedMultiplier = 1.0;

        MockControl(MockWielder wielder) {
            this.wielder = wielder;
        }

        @Override public void lockMovement(double seconds) { locked = true; }
        @Override public void setOpacity(double opacity, double seconds) {}
        @Override public void grantInvulnerability(double seconds) {}
        @Override public void clearInvulnerability() {}
        @Override public void setUntargetable(boolean enabled, double seconds) {}
        @Override public void setMovementSpeedMultiplier(double multiplier, double seconds) { speedMultiplier = multiplier; }
        @Override public void teleport(double x, double y) { wielder.x = x; wielder.y = y; }
        @Override public void unlockMovement() { locked = false; }
        @Override public void setDamageReduction(double fraction, double seconds) {}
        @Override public double damageReduction() { return 0; }
    }

    static class MockTerrain implements CombatContext.Terrain {
        double solidStartX = 999999;

        @Override public int width() { return 2000; }
        @Override public int height() { return 2000; }
        @Override public boolean canStand(double x, double y, double radius) {
            return x < solidStartX;
        }
        @Override public boolean hitByBullet(double x, double y, int damage) { return false; }
    }

    public static void main(String[] args) {
        System.out.println("--- Running Katana G3 Verification Check ---");

        Katana katana = new Katana();
        KatanaMarkManager markMgr = katana.getMarkManager();

        MockWielder wielder = new MockWielder();
        MockControl control = new MockControl(wielder);
        MockTerrain terrain = new MockTerrain();

        // Target A is directly on the dash path from x=116 to x=296
        MockTarget targetOnPath = new MockTarget(180, 116, 16);
        List<CombatTarget> targets = new ArrayList<>(List.of(targetOnPath));

        CombatContext context = new CombatContext(targets, new EffectManager(), true, control,
                dmg -> {}, (s, d) -> {}, st -> {}, (s, f) -> {});
        context.setTerrain(terrain);

        // 1. Test Dash Cast
        System.out.println("1. Testing Q Dash execution and Pass-through...");
        wielder.x = 100;
        wielder.y = 100;
        wielder.aimX = 300;
        wielder.aimY = 116; // aim directly right

        boolean castQ = katana.cast(1, wielder);
        if (!castQ) {
            throw new AssertionError("Q cast should succeed when ready!");
        }
        if (!katana.isDashActive()) {
            throw new AssertionError("Dash should be active immediately after Q cast!");
        }
        System.out.println("[PASS] Q Dash started successfully");

        // Update through full dash duration (0.18s)
        double startX = wielder.x;
        for (double t = 0; t < 0.22; t += 0.016) {
            katana.update(0.016, wielder, context);
        }

        // Check distance travelled (~180px)
        double distMoved = wielder.x - startX;
        System.out.println("Dash moved distance: " + distMoved + "px");
        if (distMoved < 150) {
            throw new AssertionError("Player should have dashed ~180px! Got: " + distMoved);
        }
        if (katana.isDashActive()) {
            throw new AssertionError("Dash should finish after qDashTime!");
        }

        // Check target on path took qPassDamage (27)
        if (targetOnPath.damageTaken != 27.0) {
            throw new AssertionError("Target on path should take 27 pass damage! Got: " + targetOnPath.damageTaken);
        }
        KatanaMarkManager.MarkData markA = markMgr.getMarkData(targetOnPath);
        if (markA == null || markA.hitCount != 1) {
            throw new AssertionError("Target on path should have 1 hit added to mark counter! Got: " + (markA != null ? markA.hitCount : 0));
        }
        System.out.println("[PASS] Dash passed through target and dealt 27 dmg + 1 mark hit");

        // 2. Test Cooldown
        System.out.println("2. Testing Q Cooldown...");
        boolean castWhileCd = katana.cast(1, wielder);
        if (castWhileCd) {
            throw new AssertionError("Q should be on cooldown (1.5s)!");
        }
        System.out.println("[PASS] Q is correctly on cooldown");

        // 3. Test Terrain collision stops dash
        System.out.println("3. Testing Terrain stops Dash...");
        katana.debugAction(2, wielder, context); // F7: reset cooldown
        terrain.solidStartX = wielder.x + 16.0 + 50.0; // wall 50px ahead

        startX = wielder.x;
        katana.cast(1, wielder);
        for (double t = 0; t < 0.22; t += 0.016) {
            katana.update(0.016, wielder, context);
        }

        double distStopped = wielder.x - startX;
        System.out.println("Dash stopped at wall distance: " + distStopped + "px (wall was at 50px)");
        if (distStopped > 55.0) {
            throw new AssertionError("Dash should have stopped at the terrain wall! Moved: " + distStopped);
        }
        System.out.println("[PASS] Dash correctly stopped by terrain obstacle");

        // Reset terrain
        terrain.solidStartX = 999999;
        katana.debugAction(2, wielder, context);

        // 4. Test Dash + Spin 360° combo
        System.out.println("4. Testing Dash-Spin 360° combination...");
        wielder.x = 100;
        wielder.y = 100;
        wielder.aimX = 300;
        wielder.aimY = 116;

        MockTarget targetSpin = new MockTarget(160, 116, 16);
        targets.clear();
        targets.add(targetSpin);

        // Start Q Dash
        katana.cast(1, wielder);

        // Update 1 frame, then click basic attack during dash!
        katana.update(0.016, wielder, context);
        katana.cast(0, wielder); // Click attack to trigger Dash-Spin!

        if (!katana.isSpinActive()) {
            throw new AssertionError("Clicking attack during dash should activate Dash-Spin!");
        }
        System.out.println("[PASS] Dash-Spin activated while dashing");

        // Update through remaining dash and spin
        for (double t = 0; t < 0.30; t += 0.016) {
            katana.update(0.016, wielder, context);
        }

        // Target was hit by BOTH Dash-Pass (27) AND Dash-Spin (36) = 63 damage!
        System.out.println("Target Spin total damage: " + targetSpin.damageTaken);
        if (targetSpin.damageTaken != 63.0) {
            throw new AssertionError("Target should take both pass (27) and spin (36) damage = 63! Got: " + targetSpin.damageTaken);
        }
        KatanaMarkManager.MarkData markSpin = markMgr.getMarkData(targetSpin);
        if (markSpin == null || markSpin.hitCount != 2) {
            throw new AssertionError("Target should receive 2 mark hits from pass + spin! Got: " + (markSpin != null ? markSpin.hitCount : 0));
        }
        System.out.println("[PASS] Target received 63 damage (27 pass + 36 spin) and 2 mark hits!");

        // 5. Seamless transition to basic attack after dash
        System.out.println("5. Testing transition into basic attack after Dash...");
        // Place target within melee blade reach (~50px) of player center (296, 116)
        targetSpin.x = 250;
        targetSpin.y = 116;
        wielder.aimX = 250;
        wielder.aimY = 116;
        katana.cast(0, wielder);
        katana.setBasicAttackHeld(false);
        // Step 1 should initiate cleanly
        for (double t = 0; t < 0.20; t += 0.016) {
            katana.update(0.016, wielder, context);
        }
        // Target took another hit: 63 + 18 = 81 damage! And 2 + 1 = 3 hits -> MARK TRIGGERED!
        if (targetSpin.damageTaken != 81.0) {
            throw new AssertionError("Basic attack right after dash should hit! Got: " + targetSpin.damageTaken);
        }
        if (!markMgr.hasMark(targetSpin)) {
            throw new AssertionError("Target should now have MARK triggered by 2 hits from dash-spin + 1 from combo slash!");
        }
        System.out.println("[PASS] Seamlessly chained from Dash-Spin into basic attack combo, triggering MARK!");

        System.out.println(">>> ALL KATANA G3 CHECKS PASSED SUCCESSFULLY! <<<");
    }
}
