package entity.combat;

/**
 * Utility for continuous collision detection (CCD) of rotating or translating blade OBBs.
 * Prevents tunneling through targets during high-speed swings and dashes.
 * Reusable and allocation-free.
 */
public final class SweptObbChecker {
    private final ObbHitbox workingObb = new ObbHitbox(0, 0, 0, 0, 0);

    /**
     * Tests if a blade rotating from prevAngle to currAngle around (pivotX, pivotY) hits target.
     *
     * @param pivotX world X of pivot
     * @param pivotY world Y of pivot
     * @param bladeCenterOffset distance from pivot to center of blade
     * @param bladeHalfLen half length of blade along blade axis
     * @param bladeHalfWidth half thickness of blade perpendicular to blade axis
     * @param prevAngle angle at previous frame (radians)
     * @param currAngle angle at current frame (radians)
     * @param target combat target to test
     * @return true if blade intersected target at any point during sweep
     */
    public boolean checkSweptBladeRotation(double pivotX, double pivotY,
                                          double bladeCenterOffset, double bladeHalfLen, double bladeHalfWidth,
                                          double prevAngle, double currAngle,
                                          CombatTarget target) {
        if (target == null || !target.isAlive()) return false;

        double tx = target.x();
        double ty = target.y();
        double tr = target.radius();

        // Check if target is roughly within radial range [offset - halfLen - tr, offset + halfLen + tr]
        double distPivot = Math.hypot(tx - pivotX, ty - pivotY);
        double minReach = Math.max(0, bladeCenterOffset - bladeHalfLen - bladeHalfWidth);
        double maxReach = bladeCenterOffset + bladeHalfLen + bladeHalfWidth;
        if (distPivot + tr < minReach || distPivot - tr > maxReach) {
            return false;
        }

        double diff = currAngle - prevAngle;
        while (diff > Math.PI) diff -= Math.PI * 2;
        while (diff <= -Math.PI) diff += Math.PI * 2;

        int steps = Math.max(1, (int) Math.ceil(Math.abs(diff) / 0.14)); // ~8 degrees step
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double a = prevAngle + diff * t;
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            double cx = pivotX + cos * bladeCenterOffset;
            double cy = pivotY + sin * bladeCenterOffset;
            workingObb.set(cx, cy, bladeHalfLen, bladeHalfWidth, a);
            if (workingObb.intersects(tx, ty, tr)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Tests if a blade translating from (x1, y1) to (x2, y2) hits target.
     */
    public boolean checkSweptBladeLinear(double x1, double y1, double x2, double y2,
                                         double bladeHalfLen, double bladeHalfWidth, double angle,
                                         CombatTarget target) {
        if (target == null || !target.isAlive()) return false;
        double tx = target.x();
        double ty = target.y();
        double tr = target.radius();

        double dist = Math.hypot(x2 - x1, y2 - y1);
        int steps = Math.max(1, (int) Math.ceil(dist / 8.0)); // 8px steps
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double cx = x1 + (x2 - x1) * t;
            double cy = y1 + (y2 - y1) * t;
            workingObb.set(cx, cy, bladeHalfLen, bladeHalfWidth, angle);
            if (workingObb.intersects(tx, ty, tr)) {
                return true;
            }
        }
        return false;
    }

    public ObbHitbox getWorkingObb() {
        return workingObb;
    }
}
