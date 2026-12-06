package entity.weapons;

import entity.Player;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Manages Monkey King clones summoned when holding RuyiStaff with Golden Headband:
 * summons 1 clone every 7 seconds (max 3), each with 50% of the player's stats;
 * when a new clone spawns at capacity, it replaces the oldest clone.
 */
public final class RuyiClone {
    public static final int MAX_CLONES = 3;
    public static final double SUMMON_INTERVAL_SECONDS = 7.0;
    public static final double STAT_RATIO = 0.5;

    private static final double BASE_SPEED = 6.0 * 60.0;
    private static final double ATTACK_RANGE = 70.0;
    private static final double STOP_DISTANCE = 42.0;
    private static final double ATTACK_INTERVAL = 0.28;
    private static final double BASE_DAMAGE = 15.0;
    private static final Color AURA_GOLD = new Color(255, 215, 75, 125);
    private static final Color BODY_GOLD = new Color(255, 228, 120, 210);

    private static final class CloneUnit {
        double x;
        double y;
        double spinAngle;
        double attackCooldown;

        CloneUnit(double x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    private final BufferedImage staffSprite = WeaponResources.loadImage(
            RuyiClone.class, "/Weapons/Staff/ruyi_staff.png", "RuyiClone");
    private final Deque<CloneUnit> clones = new ArrayDeque<>();
    private double summonTimer = SUMMON_INTERVAL_SECONDS;

    public void reset(Player player) {
        clones.clear();
        summonTimer = SUMMON_INTERVAL_SECONDS;
    }

    public void deactivate() {
        clones.clear();
        summonTimer = SUMMON_INTERVAL_SECONDS;
    }

    public boolean isActive() {
        return !clones.isEmpty();
    }

    public int count() {
        return clones.size();
    }

    public void update(double dt, Player player, Weapon weapon, CombatContext context) {
        if (player == null || context == null) {
            deactivate();
            return;
        }

        summonTimer -= dt;
        while (summonTimer <= 0) {
            summonTimer += SUMMON_INTERVAL_SECONDS;
            spawnClone(player, context);
        }

        if (clones.isEmpty()) {
            return;
        }

        double speed = BASE_SPEED * STAT_RATIO * player.getItems().getMoveSpeedMultiplier(weapon);
        double damage = BASE_DAMAGE * STAT_RATIO;
        double attackInterval = ATTACK_INTERVAL / Math.max(0.5, player.getItems().getBasicAttackSpeedMultiplier());

        int index = 0;
        for (CloneUnit clone : clones) {
            updateClone(clone, index++, dt, speed, damage, attackInterval, player, context);
        }
    }

    private void spawnClone(Player player, CombatContext context) {
        if (clones.size() >= MAX_CLONES) {
            clones.removeFirst();
        }
        double offsetAngle = clones.size() * (Math.PI * 2.0 / MAX_CLONES);
        double sx = player.getX() + 16 + Math.cos(offsetAngle) * 28;
        double sy = player.getY() + 16 + Math.sin(offsetAngle) * 28;
        clones.addLast(new CloneUnit(sx, sy));
        context.burstPalette(sx, sy, 12, new Color(255, 220, 80), new Color(255, 245, 190), Color.WHITE);
    }

    private void updateClone(CloneUnit clone, int index, double dt, double speed, double damage,
                             double attackInterval, Player player, CombatContext context) {
        clone.attackCooldown = Math.max(0, clone.attackCooldown - dt);
        CombatTarget nearest = findNearestTarget(clone, context);
        if (nearest != null) {
            double dx = nearest.x() - clone.x;
            double dy = nearest.y() - clone.y;
            double dist = Math.hypot(dx, dy);
            if (dist > STOP_DISTANCE) {
                double step = Math.min(dist - STOP_DISTANCE, speed * dt);
                moveBy(clone, dx / dist * step, dy / dist * step, context);
            }
            clone.spinAngle += dt * 15.0;
            if (dist <= ATTACK_RANGE && clone.attackCooldown <= 0) {
                clone.attackCooldown = attackInterval;
                for (CombatTarget target : context.targets()) {
                    if (target == null || !target.isAlive()) continue;
                    if (Math.hypot(target.x() - clone.x, target.y() - clone.y) <= ATTACK_RANGE + target.radius()) {
                        context.hit(target, new DamageInfo(
                                damage, "Phân Thân · Gậy Như Ý", DamageInfo.DamageType.PHYSICAL));
                    }
                }
                context.burstPalette(clone.x, clone.y, 5, new Color(255, 220, 80), new Color(255, 245, 180));
            }
        } else {
            double angle = index * (Math.PI * 2.0 / MAX_CLONES);
            double px = player.getX() + 16 + Math.cos(angle) * 44;
            double py = player.getY() + 16 + Math.sin(angle) * 44;
            double dx = px - clone.x;
            double dy = py - clone.y;
            double dist = Math.hypot(dx, dy);
            if (dist > 14.0) {
                double step = Math.min(dist - 8.0, speed * dt);
                moveBy(clone, dx / dist * step, dy / dist * step, context);
                clone.spinAngle += dt * 5.0;
            } else {
                clone.spinAngle += dt * 2.0;
            }
        }
    }

    private void moveBy(CloneUnit clone, double dx, double dy, CombatContext context) {
        if (context.canStand(clone.x + dx, clone.y, 10)) clone.x += dx;
        if (context.canStand(clone.x, clone.y + dy, 10)) clone.y += dy;
    }

    private CombatTarget findNearestTarget(CloneUnit clone, CombatContext context) {
        CombatTarget best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        for (CombatTarget target : context.targets()) {
            if (target == null || !target.isAlive()) continue;
            double d = Math.hypot(target.x() - clone.x, target.y() - clone.y);
            if (d < bestDist) {
                bestDist = d;
                best = target;
            }
        }
        return best;
    }

    public void draw(Graphics2D g) {
        if (clones.isEmpty()) return;
        Composite oldComp = g.getComposite();
        Color oldColor = g.getColor();
        AffineTransform oldTx = g.getTransform();
        try {
            for (CloneUnit clone : clones) {
                g.setTransform(oldTx);
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.80f));
                g.setColor(AURA_GOLD);
                g.fillOval((int) Math.round(clone.x - 16), (int) Math.round(clone.y - 16), 32, 32);
                g.setColor(BODY_GOLD);
                g.fillOval((int) Math.round(clone.x - 10), (int) Math.round(clone.y - 10), 20, 20);
                g.setColor(new Color(255, 250, 210));
                g.drawOval((int) Math.round(clone.x - 10), (int) Math.round(clone.y - 10), 20, 20);

                if (staffSprite != null) {
                    g.translate(clone.x, clone.y);
                    g.rotate(clone.spinAngle);
                    g.drawImage(staffSprite, -10, -44, 20, 88, null);
                }
            }
        } finally {
            g.setTransform(oldTx);
            g.setComposite(oldComp);
            g.setColor(oldColor);
        }
    }
}
