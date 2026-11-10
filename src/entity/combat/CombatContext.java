package entity.combat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.DoubleConsumer;

/** Services a weapon may use without owning the game state. */
public final class CombatContext {
    private CombatTarget target;
    private final List<CombatTarget> targets;
    private final EffectManager effects;
    private boolean drawHitboxes;
    private final List<DebugHitbox> recentHitboxes = new ArrayList<>();
    private final WielderControl control;
    private final DoubleConsumer damageListener;
    private final DoubleConsumer screenShake;
    private final DoubleConsumer hitStop;
    private final BiConsumer<Double, Double> slowMotion;
    private double cameraX, cameraY;
    private Terrain terrain;

    /** Map services supplied by the play state, without coupling weapons to a map implementation. */
    public interface Terrain {
        int width();
        int height();
        boolean canStand(double x, double y, double radius);
        boolean hitByBullet(double x, double y, int damage);
        default void damageArea(Hitbox hitbox, int damage) { }
    }

    public CombatContext(List<CombatTarget> targets, EffectManager effects, boolean drawHitboxes,
                         WielderControl control, DoubleConsumer damageListener,
                         DoubleConsumer screenShake, DoubleConsumer hitStop,
                         BiConsumer<Double, Double> slowMotion) {
        this.targets = targets;
        this.effects = effects;
        this.drawHitboxes = drawHitboxes;
        this.control = control;
        this.damageListener = damageListener;
        this.screenShake = screenShake;
        this.hitStop = hitStop;
        this.slowMotion = slowMotion;
    }

    public CombatTarget target() { return target; }
    public List<CombatTarget> targets() { return targets; }
    public void setTarget(CombatTarget target) { this.target = target != null && target.isAlive() ? target : null; }
    public EffectManager effects() { return effects; }
    public boolean drawHitboxes() { return drawHitboxes; }
    public void setDrawHitboxes(boolean enabled) {
        drawHitboxes = enabled;
        if (!enabled) recentHitboxes.clear();
    }

    public void update(double dt) {
        if (!drawHitboxes) return;
        for (int i = recentHitboxes.size() - 1; i >= 0; i--) {
            DebugHitbox debug = recentHitboxes.get(i);
            debug.remaining -= dt;
            if (debug.remaining <= 0) recentHitboxes.remove(i);
        }
    }

    public void drawHitboxes(Graphics2D g) {
        if (!drawHitboxes) return;
        for (DebugHitbox debug : recentHitboxes) debug.hitbox.draw(g);
    }

    public void setCamera(double x, double y) { cameraX = x; cameraY = y; }
    public double worldX(double screenX) { return screenX + cameraX; }
    public double worldY(double screenY) { return screenY + cameraY; }
    public double cameraX() { return cameraX; }
    public double cameraY() { return cameraY; }
    public void setTerrain(Terrain terrain) { this.terrain = terrain; }
    public int worldWidth() { return terrain == null ? 960 : terrain.width(); }
    public int worldHeight() { return terrain == null ? 540 : terrain.height(); }
    public boolean canStand(double x, double y, double radius) {
        return x >= radius && y >= radius && x <= worldWidth() - radius && y <= worldHeight() - radius
                && (terrain == null || terrain.canStand(x, y, radius));
    }
    public boolean hitTerrain(double x, double y, double damage) {
        return terrain != null && terrain.hitByBullet(x, y, Math.max(1, (int) Math.round(damage)));
    }

    public void hit(DamageInfo info) { hit(target, info); }

    public void hit(CombatTarget target, DamageInfo info) {
        if (target == null || !target.isAlive() || info.amount() <= 0) return;
        target.takeDamage(info.amount());
        effects.damageNumber(target.x(), target.y() - target.radius(), info.amount());
        effects.burstPalette(target.x(), target.y(), 5,
                new Color(255, 235, 180), new Color(255, 128, 90), Color.WHITE);
        damageListener.accept(info.amount());
    }

    /** Each target inside the hitbox is damaged once by this hit. */
    public void hit(Hitbox hitbox, DamageInfo info) {
        if (drawHitboxes) recentHitboxes.add(new DebugHitbox(hitbox));
        if (terrain != null && info.amount() > 0) {
            terrain.damageArea(hitbox, Math.max(1, (int) Math.round(info.amount())));
        }
        for (CombatTarget candidate : targets) {
            if (candidate != null && candidate.isAlive()
                    && hitbox.intersects(candidate.x(), candidate.y(), candidate.radius())) {
                hit(candidate, info);
            }
        }
    }

    private static final class DebugHitbox {
        private final Hitbox hitbox;
        private double remaining = .16;

        private DebugHitbox(Hitbox hitbox) {
            this.hitbox = hitbox;
        }
    }

    public void slowTarget(double seconds) {
        if (target != null && target.isAlive()) {
            target.apply(new StatusEffect(StatusEffect.Type.SLOW, seconds, .5));
        }
    }

    public void stunAndKnockbackTarget(double angle, double distance, double duration, double stunSeconds) {
        if (target == null || !target.isAlive()) return;
        target.apply(new StatusEffect(StatusEffect.Type.STUNNED, stunSeconds, 1));
        target.knockback(angle, distance, duration);
    }

    public void burst(double x, double y, int count, Color color) { effects.burst(x, y, count, color); }
    public void burstPalette(double x, double y, int count, Color... colors) { effects.burstPalette(x, y, count, colors); }
    public void shakeScreen(double intensity) { screenShake.accept(Math.max(0, intensity)); }
    public void hitStop(double seconds) { hitStop.accept(Math.max(0, seconds)); }
    public void slowMotion(double seconds, double factor) {
        slowMotion.accept(Math.max(0, seconds), Math.max(.05, Math.min(1, factor)));
    }
    public WielderControl control() { return control; }
}
