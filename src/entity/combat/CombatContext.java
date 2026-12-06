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
    private final java.util.function.BiConsumer<Double, Double> screenShake;
    private final DoubleConsumer hitStop;
    private final BiConsumer<Double, Double> slowMotion;
    private double cameraX, cameraY, cameraZoom = 1.0, cameraCenterX = 480.0, cameraCenterY = 270.0;
    private double damageMultiplier = 1.0;
    private boolean brushExecuteUltimate;
    private Terrain terrain;
    private final List<ExtraEntity> extraEntities = new ArrayList<>();

    /** Drawable entity injected by a weapon for Y-sorted rendering in PlayState. */
    public interface ExtraEntity {
        double sortY();
        void draw(Graphics2D g);
    }

    /** Map services supplied by the play state, without coupling weapons to a map implementation. */
    public interface Terrain {
        int width();
        int height();
        boolean canStand(double x, double y, double radius);
        boolean hitByBullet(double x, double y, int damage);
        default void damageArea(Hitbox hitbox, int damage) { }
        default boolean canDash(double x, double y, double radius) {
            return canStand(x, y, radius);
        }
    }

    public CombatContext(List<CombatTarget> targets, EffectManager effects, boolean drawHitboxes,
                         WielderControl control, DoubleConsumer damageListener,
                         java.util.function.BiConsumer<Double, Double> screenShake, DoubleConsumer hitStop,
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
    public List<ExtraEntity> extraEntities() { return extraEntities; }
    public void addExtraEntity(ExtraEntity entity) { if (entity != null) extraEntities.add(entity); }
    public void clearExtraEntities() { extraEntities.clear(); }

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
    public void setCamera(double x, double y, double zoom, double viewW, double viewH) {
        cameraX = x;
        cameraY = y;
        cameraZoom = Math.max(0.1, zoom);
        cameraCenterX = viewW / 2.0;
        cameraCenterY = viewH / 2.0;
    }
    public void setDamageMultiplier(double multiplier) { damageMultiplier = Math.max(0.1, multiplier); }
    public double damageMultiplier() { return damageMultiplier; }
    public void setBrushExecuteUltimate(boolean enabled) { brushExecuteUltimate = enabled; }
    public boolean brushExecuteUltimate() { return brushExecuteUltimate; }
    public double worldX(double screenX) { return (screenX - cameraCenterX) / cameraZoom + cameraCenterX + cameraX; }
    public double worldY(double screenY) { return (screenY - cameraCenterY) / cameraZoom + cameraCenterY + cameraY; }
    public double cameraX() { return cameraX; }
    public double cameraY() { return cameraY; }
    public void setTerrain(Terrain terrain) { this.terrain = terrain; }
    public int worldWidth() { return terrain == null ? 960 : terrain.width(); }
    public int worldHeight() { return terrain == null ? 540 : terrain.height(); }
    public boolean canStand(double x, double y, double radius) {
        return x >= radius && y >= radius && x <= worldWidth() - radius && y <= worldHeight() - radius
                && (terrain == null || terrain.canStand(x, y, radius));
    }
    public boolean canDash(double x, double y, double radius) {
        return x >= radius && y >= radius && x <= worldWidth() - radius && y <= worldHeight() - radius
                && (terrain == null || terrain.canDash(x, y, radius));
    }
    public boolean hitTerrain(double x, double y, double damage) {
        return terrain != null && terrain.hitByBullet(x, y, Math.max(1, (int) Math.round(damage)));
    }

    /** Damage breakable map objects under a weapon hitbox without applying that hit to combat targets. */
    public void damageTerrain(Hitbox hitbox, double damage) {
        if (terrain != null && hitbox != null && damage > 0) {
            terrain.damageArea(hitbox, Math.max(1, (int) Math.round(damage)));
        }
    }

    public void hit(DamageInfo info) { hit(target, info); }

    public void hit(CombatTarget target, DamageInfo info) {
        hit(target, info, 0);
    }

    public void hitGolden(CombatTarget target, DamageInfo info) {
        hit(target, info, 1);
    }

    public void hitSakura(CombatTarget target, DamageInfo info) {
        hit(target, info, 2);
    }

    public void hitSakura(Hitbox hitbox, DamageInfo info) {
        hit(hitbox, info, 2);
    }

    private void hit(CombatTarget target, DamageInfo info, int hitStyle) {
        if (target == null || !target.isAlive() || info.amount() <= 0) return;
        double dealt = info.amount() * damageMultiplier;
        target.takeDamage(dealt);
        if (hitStyle == 2) effects.sakuraHitSprite(target.x(), target.y(), target.radius());
        else effects.hitSprite(target.x(), target.y(), target.radius(), hitStyle == 1);
        effects.damageNumber(target, target.x(), target.y() - target.radius(), dealt);
        effects.burstPalette(target.x(), target.y(), 5,
                new Color(255, 235, 180), new Color(255, 128, 90), Color.WHITE);
        damageListener.accept(dealt);
    }

    /** Each target inside the hitbox is damaged once by this hit. */
    public void hit(Hitbox hitbox, DamageInfo info) {
        hit(hitbox, info, 0);
    }

    private void hit(Hitbox hitbox, DamageInfo info, int hitStyle) {
        if (drawHitboxes) recentHitboxes.add(new DebugHitbox(hitbox));
        if (terrain != null && info.amount() > 0) {
            terrain.damageArea(hitbox, Math.max(1, (int) Math.round(info.amount() * damageMultiplier)));
        }
        for (CombatTarget candidate : targets) {
            if (candidate != null && candidate.isAlive()
                    && hitbox.intersects(candidate.x(), candidate.y(), candidate.radius())) {
                hit(candidate, info, hitStyle);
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
    public void shakeScreen(double intensity) { shakeScreen(intensity, .65); }
    public void shakeScreen(double intensity, double seconds) { screenShake.accept(Math.max(0, intensity), Math.max(0, seconds)); }
    public void hitStop(double seconds) { hitStop.accept(Math.max(0, seconds)); }
    public void slowMotion(double seconds, double factor) {
        slowMotion.accept(Math.max(0, seconds), Math.max(.05, Math.min(1, factor)));
    }
    public WielderControl control() { return control; }
}
