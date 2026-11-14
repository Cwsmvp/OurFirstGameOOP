package entity.weapons;

import entity.combat.CombatTarget;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages Katana hit counters, mark accumulation, expiration, and mark queries.
 * Fully decoupled from Monster. Zero allocation in update/query loops.
 */
public final class KatanaMarkManager {

    public static final class MarkData {
        public int hitCount = 0;
        public boolean hasMark = false;
        public double hitResetTimer = 0.0;
        public double markDurationTimer = 0.0;

        void reset() {
            hitCount = 0;
            hasMark = false;
            hitResetTimer = 0.0;
            markDurationTimer = 0.0;
        }
    }

    private final Map<CombatTarget, MarkData> marks = new IdentityHashMap<>();
    private final List<MarkData> pool = new ArrayList<>();
    private final List<CombatTarget> deadTargets = new ArrayList<>();
    private final List<CombatTarget> markedListCache = new ArrayList<>();

    private final int hitsRequired;
    private final double hitResetTime;
    private final double markDuration;

    public KatanaMarkManager(int hitsRequired, double hitResetTime, double markDuration) {
        this.hitsRequired = Math.max(1, hitsRequired);
        this.hitResetTime = Math.max(0.1, hitResetTime);
        this.markDuration = Math.max(0.1, markDuration);

        for (int i = 0; i < 32; i++) {
            pool.add(new MarkData());
        }
    }

    private MarkData obtainData() {
        return pool.isEmpty() ? new MarkData() : pool.remove(pool.size() - 1);
    }

    private void releaseData(MarkData data) {
        data.reset();
        pool.add(data);
    }

    /**
     * Registers a katana hit on target.
     * @return true if this hit triggered a NEW mark on the target
     */
    public boolean registerHit(CombatTarget target) {
        if (target == null || !target.isAlive()) return false;

        MarkData data = marks.get(target);
        if (data == null) {
            data = obtainData();
            marks.put(target, data);
        }

        // If target already has mark, extra hits do NOT restart or count
        if (data.hasMark) {
            return false;
        }

        data.hitCount++;
        data.hitResetTimer = hitResetTime;

        if (data.hitCount >= hitsRequired) {
            data.hasMark = true;
            data.hitCount = 0;
            data.markDurationTimer = markDuration;
            return true;
        }
        return false;
    }

    public void update(double dt) {
        deadTargets.clear();

        for (Map.Entry<CombatTarget, MarkData> entry : marks.entrySet()) {
            CombatTarget target = entry.getKey();
            MarkData data = entry.getValue();

            if (target == null || !target.isAlive()) {
                deadTargets.add(target);
                continue;
            }

            if (data.hasMark) {
                data.markDurationTimer -= dt;
                if (data.markDurationTimer <= 0) {
                    data.reset();
                }
            } else if (data.hitCount > 0) {
                data.hitResetTimer -= dt;
                if (data.hitResetTimer <= 0) {
                    data.hitCount = 0;
                }
            }
        }

        for (CombatTarget dead : deadTargets) {
            MarkData removed = marks.remove(dead);
            if (removed != null) {
                releaseData(removed);
            }
        }
    }

    public boolean hasMark(CombatTarget target) {
        if (target == null) return false;
        MarkData data = marks.get(target);
        return data != null && data.hasMark;
    }

    public MarkData getMarkData(CombatTarget target) {
        return marks.get(target);
    }

    public void consumeMark(CombatTarget target) {
        if (target == null) return;
        MarkData data = marks.get(target);
        if (data != null) {
            data.reset();
        }
    }

    public void applyMarkInstantly(CombatTarget target) {
        if (target == null || !target.isAlive()) return;
        MarkData data = marks.get(target);
        if (data == null) {
            data = obtainData();
            marks.put(target, data);
        }
        data.hasMark = true;
        data.hitCount = 0;
        data.markDurationTimer = markDuration;
    }

    /**
     * Returns a cached reusable list of all targets on map with active mark.
     */
    public List<CombatTarget> getActiveMarkedTargets() {
        markedListCache.clear();
        for (Map.Entry<CombatTarget, MarkData> entry : marks.entrySet()) {
            CombatTarget target = entry.getKey();
            MarkData data = entry.getValue();
            if (target != null && target.isAlive() && data.hasMark) {
                markedListCache.add(target);
            }
        }
        return markedListCache;
    }

    public void clear() {
        for (MarkData data : marks.values()) {
            releaseData(data);
        }
        marks.clear();
        markedListCache.clear();
        deadTargets.clear();
    }
}
