package entity.weapons;

import Main.GamePanel;
import entity.Facing;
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

    public enum CloneAnimState {
        IDLE,
        RUN,
        ATTACK
    }

    private static final int PLAYER_FRAME_SIZE = 32;
    private static final int PLAYER_FRAME_COUNT = 4;
    private static final double ANIM_FRAME_SECONDS = 0.2;
    private static final double BASE_SPEED = 6.0 * 60.0;
    private static final double ATTACK_RANGE = 70.0;
    private static final double STOP_DISTANCE = 42.0;
    private static final double ATTACK_INTERVAL = 0.28;
    private static final double BASE_DAMAGE = 15.0;
    public static final float CLONE_ALPHA = 0.75f;
    public static final Color AURA_GOLD = new Color(255, 215, 75, 110);
    public static final Color TINT_GOLD = new Color(255, 215, 75, 135);
    private static BufferedImage sharedTintBuffer;

    /**
     * Draws an entity into a reusable offscreen buffer, tints non-transparent pixels with the
     * clone gold palette via SrcAtop (preserving alpha), and composites at CLONE_ALPHA.
     */
    public static void drawTintedGold(Graphics2D target, double originX, double originY,
                                      int width, int height, java.util.function.Consumer<Graphics2D> drawer) {
        if (target == null || drawer == null || width <= 0 || height <= 0) return;
        if (sharedTintBuffer == null
                || sharedTintBuffer.getWidth() < width
                || sharedTintBuffer.getHeight() < height) {
            sharedTintBuffer = new BufferedImage(
                    Math.max(width, 480),
                    Math.max(height, 480),
                    BufferedImage.TYPE_INT_ARGB);
        }
        int ox = (int) Math.floor(originX);
        int oy = (int) Math.floor(originY);
        Graphics2D bg = sharedTintBuffer.createGraphics();
        try {
            bg.setComposite(AlphaComposite.Clear);
            bg.fillRect(0, 0, width, height);
            bg.setComposite(AlphaComposite.SrcOver);
            bg.translate(-ox, -oy);
            drawer.accept(bg);
            bg.setTransform(new AffineTransform());
            bg.setComposite(AlphaComposite.SrcAtop);
            bg.setColor(TINT_GOLD);
            bg.fillRect(0, 0, width, height);
        } finally {
            bg.dispose();
        }
        Composite oldComp = target.getComposite();
        try {
            target.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, CLONE_ALPHA));
            target.drawImage(sharedTintBuffer, ox, oy, ox + width, oy + height, 0, 0, width, height, null);
        } finally {
            target.setComposite(oldComp);
        }
    }

    private static final class CloneUnit {
        double x;
        double y;
        double spinAngle;
        double attackCooldown;
        double attackAnimTimer;
        CloneAnimState animState = CloneAnimState.IDLE;
        Facing facing = Facing.DOWN;
        boolean flipX;
        double animTime;
        int animFrame;

        CloneUnit(double x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    private final BufferedImage staffSprite = WeaponResources.loadImage(
            RuyiClone.class, "/Weapons/Staff/ruyi_staff.png", "RuyiClone");
    private final BufferedImage[][] idleFrames = loadPlayerFrames("/player/Idle.png");
    private final BufferedImage[][] walkFrames = loadPlayerFrames("/player/Walk.png");
    private final Deque<CloneUnit> clones = new ArrayDeque<>();
    private double summonTimer = SUMMON_INTERVAL_SECONDS;

    private static BufferedImage[][] loadPlayerFrames(String resourcePath) {
        BufferedImage[][] frames = new BufferedImage[Facing.values().length][PLAYER_FRAME_COUNT];
        BufferedImage sheet = WeaponResources.loadImage(RuyiClone.class, resourcePath, "RuyiClone");
        if (sheet == null
                || sheet.getWidth() < PLAYER_FRAME_SIZE * Facing.values().length
                || sheet.getHeight() < PLAYER_FRAME_SIZE * PLAYER_FRAME_COUNT) {
            return frames;
        }
        for (Facing dir : Facing.values()) {
            for (int f = 0; f < PLAYER_FRAME_COUNT; f++) {
                frames[dir.spriteColumn()][f] = sheet.getSubimage(
                        dir.spriteColumn() * PLAYER_FRAME_SIZE,
                        f * PLAYER_FRAME_SIZE,
                        PLAYER_FRAME_SIZE,
                        PLAYER_FRAME_SIZE
                );
            }
        }
        return frames;
    }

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

    public void teleportClone(int index, double nx, double ny) {
        if (index < 0 || index >= clones.size()) return;
        int i = 0;
        for (CloneUnit clone : clones) {
            if (i++ == index) {
                clone.x = nx;
                clone.y = ny;
                clone.attackCooldown = 0;
                clone.attackAnimTimer = 0;
                clone.animState = CloneAnimState.IDLE;
                return;
            }
        }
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
        clone.attackAnimTimer = Math.max(0, clone.attackAnimTimer - dt);

        double prevX = clone.x;
        double prevY = clone.y;
        boolean attackingNow = false;

        CombatTarget nearest = findNearestTarget(clone, context);
        if (nearest != null) {
            double dx = nearest.x() - clone.x;
            double dy = nearest.y() - clone.y;
            double dist = Math.hypot(dx, dy);
            updateFacingFromDelta(clone, dx, dy);

            if (dist > STOP_DISTANCE) {
                double step = Math.min(dist - STOP_DISTANCE, speed * dt);
                moveBy(clone, dx / dist * step, dy / dist * step, context);
            }
            clone.spinAngle += dt * 15.0;
            if (dist <= ATTACK_RANGE && clone.attackCooldown <= 0) {
                clone.attackCooldown = attackInterval;
                clone.attackAnimTimer = 0.24;
                attackingNow = true;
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
                updateFacingFromDelta(clone, dx, dy);
                double step = Math.min(dist - 8.0, speed * dt);
                moveBy(clone, dx / dist * step, dy / dist * step, context);
                clone.spinAngle += dt * 5.0;
            } else {
                clone.spinAngle += dt * 2.0;
            }
        }

        double moved = Math.hypot(clone.x - prevX, clone.y - prevY);
        CloneAnimState nextState = (attackingNow || clone.attackAnimTimer > 0)
                ? CloneAnimState.ATTACK
                : (moved > 0.25 ? CloneAnimState.RUN : CloneAnimState.IDLE);
        if (nextState != clone.animState) {
            clone.animState = nextState;
            clone.animTime = 0;
            clone.animFrame = 0;
        }
        double frameStep = nextState == CloneAnimState.ATTACK ? ANIM_FRAME_SECONDS * 0.55 : ANIM_FRAME_SECONDS;
        clone.animTime += dt;
        if (clone.animTime >= frameStep) {
            clone.animFrame = (clone.animFrame + 1) % PLAYER_FRAME_COUNT;
            clone.animTime %= frameStep;
        }
    }

    private static void updateFacingFromDelta(CloneUnit clone, double dx, double dy) {
        if (Math.abs(dx) < 1e-4 && Math.abs(dy) < 1e-4) return;
        if (Math.abs(dx) >= Math.abs(dy) * 0.75) {
            clone.flipX = dx < 0;
            clone.facing = dx < 0 ? Facing.LEFT : Facing.RIGHT;
        } else {
            clone.facing = dy < 0 ? Facing.UP : Facing.DOWN;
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
        int drawSize = GamePanel.TILE_SIZE + 36;
        try {
            for (CloneUnit clone : clones) {
                g.setTransform(oldTx);
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, CLONE_ALPHA));

                g.setColor(AURA_GOLD);
                g.fillOval((int) Math.round(clone.x - 16), (int) Math.round(clone.y + 4), 32, 14);

                BufferedImage[][] bank = clone.animState == CloneAnimState.IDLE ? idleFrames : walkFrames;
                BufferedImage frame = bank[clone.facing.spriteColumn()][clone.animFrame];
                if (frame != null) {
                    int drawX = (int) Math.round(clone.x - drawSize / 2.0);
                    int drawY = (int) Math.round(clone.y - drawSize / 2.0);
                    if (clone.flipX && clone.facing != Facing.LEFT) {
                        g.drawImage(frame, drawX + drawSize, drawY, -drawSize, drawSize, null);
                    } else {
                        g.drawImage(frame, drawX, drawY, drawSize, drawSize, null);
                    }
                } else {
                    g.setColor(new Color(255, 228, 120, 210));
                    g.fillOval((int) Math.round(clone.x - 10), (int) Math.round(clone.y - 10), 20, 20);
                }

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
