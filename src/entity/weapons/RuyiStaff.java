package entity.weapons;

import entity.combat.CircleHitbox;
import entity.combat.CombatContext;
import entity.combat.DamageInfo;
import entity.combat.Hitbox;
import entity.combat.StatusEffect;
import entity.combat.Wielder;
import entity.skill.Skill;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Properties;

/** Ruyi staff with centered spinning attacks and a screen-length ultimate slam. */
public final class RuyiStaff extends Weapon {
    private final Properties data = loadData();
    private final BufferedImage sprite = loadImage(data.getProperty("sprite", "/Weapons/Staff/ruyi_staff.png"));
    private final BufferedImage spinEffect = loadImage(data.getProperty("effect.spin.sprite", "/Weapons/Staff/ruyi_spin.png"));
    private final BasicSpin basic = new BasicSpin();
    private final FourSpin qSkill = new FourSpin();
    private final LineSlam ultimate = new LineSlam();
    private final List<Skill> skills = List.of(basic, qSkill, ultimate);
    private double energy;
    private double basicElapsed, qElapsed;
    private double slamProgress;
    private double slamDirection;
    private int qHits;

    private Properties loadData() { return WeaponResources.loadProperties(RuyiStaff.class, "/data/weapons/ruyi_staff.properties", "Staff"); }

    private BufferedImage loadImage(String resource) { return WeaponResources.loadImage(RuyiStaff.class, resource, "Staff"); }

    private double number(String key, double fallback) {
        return WeaponResources.number(data, key, fallback);
    }

    private double aimAngle(Wielder wielder) {
        return Math.atan2(wielder.aimY() - (wielder.y() + 14), wielder.aimX() - (wielder.x() + 14));
    }

    @Override public String name() { return data.getProperty("weapon.name", "Gậy Như Ý"); }
    @Override public List<Skill> skills() { return skills; }
    @Override public double energy() { return energy; }
    @Override public double maxEnergy() { return number("ultimate.energy.max", 100); }
    @Override public void debugFillEnergy() { energy = maxEnergy(); }

    @Override
    public boolean cast(int slot, Wielder wielder) {
        if (slot < 0 || slot >= skills.size()) return false;
        Skill skill = skills.get(slot);
        if (!skill.ready() || energy < skill.energyCost()) return false;
        if (skill == ultimate) slamDirection = aimAngle(wielder);
        if (!skill.activate()) return false;
        energy = Math.max(0, energy - skill.energyCost());
        return true;
    }

    @Override
    public void update(double dt, Wielder wielder, CombatContext context) {
        for (Skill skill : skills) skill.update(dt, wielder, context);
        energy = Math.min(maxEnergy(), energy + maxEnergy() * number("ultimate.passiveRegenPercentPerSecond", .75) * .01 * dt);
        if (basic.phase() == Skill.Phase.ACTIVE) basicElapsed = Math.min(number("attack.spinSeconds", .42), basicElapsed + dt);
        if (qSkill.phase() == Skill.Phase.ACTIVE) qElapsed = Math.min(number("skill.duration", 2), qElapsed + dt);
        if (ultimate.phase() == Skill.Phase.WINDUP) {
            slamProgress = Math.min(1, slamProgress + dt / Math.max(.01, number("ultimate.windup", .45)));
        } else if (ultimate.phase() == Skill.Phase.READY || ultimate.phase() == Skill.Phase.COOLDOWN) {
            slamProgress = 0;
        }
    }

    @Override
    public void draw(Graphics2D g, Wielder wielder, CombatContext context) {
        double cx = wielder.x() + 14, cy = wielder.y() + 14;
        boolean inUltimate = ultimate.phase() == Skill.Phase.WINDUP || ultimate.phase() == Skill.Phase.ACTIVE;
        boolean inQ = qSkill.phase() == Skill.Phase.ACTIVE;
        double aim = inUltimate ? slamDirection : aimAngle(wielder);
        int revolutions = inQ ? 8 : 1;
        double elapsed = inQ ? qElapsed : basicElapsed;
        double duration = inQ ? number("skill.duration", 2) : number("attack.spinSeconds", .42);
        double progress = Math.min(1, elapsed / Math.max(.001, duration));
        double rotation = aim - Math.PI / 2 + (inUltimate ? 0 : progress * Math.PI * 2 * revolutions);
        double scale = inUltimate ? number("ultimate.staffScale", 4.5) : 1;
        double dropOffset = inUltimate ? -number("ultimate.dropHeight", 680) * (1 - slamProgress) : 0;

        if (inUltimate) drawSlamLane(g, cx, cy, aim, context.drawHitboxes());
        if (!inUltimate && (inQ || basic.phase() == Skill.Phase.ACTIVE)) {
            double radius = number("attack.radius", 70) * (inQ ? number("skill.radiusMultiplier", 1.25) : 1);
            drawSpinEffect(g, cx, cy, radius * 2 * number("effect.spin.sizeMultiplier", 1.2),
                    progress * Math.PI * 2 * revolutions);
        }
        if (sprite != null) {
            int width = inUltimate
                    ? (int)Math.round(number("attack.radius", 70) * 2)
                    : (int)Math.round(number("staff.drawWidth", 30) * scale);
            int height = (int)Math.round(number("staff.drawHeight", 140) * scale);
            AffineTransform old = g.getTransform();
            RenderingHints hints = g.getRenderingHints();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.translate(cx, cy + dropOffset);
                g.rotate(rotation);
                g.drawImage(sprite, -width / 2, -height / 2, width, height, null);
            } finally {
                g.setTransform(old);
                g.setRenderingHints(hints);
            }
        }

        if (context.drawHitboxes()) {
            if (inQ) spinHitbox(g, cx, cy, number("attack.radius", 70) * number("skill.radiusMultiplier", 1.25));
            else if (basic.phase() == Skill.Phase.ACTIVE) spinHitbox(g, cx, cy, number("attack.radius", 70));
        }
    }

    private void spinHitbox(Graphics2D g, double x, double y, double radius) {
        new CircleHitbox(x, y, radius).draw(g);
    }

    private void drawSpinEffect(Graphics2D g, double x, double y, double diameter, double rotation) {
        if (spinEffect == null) return;
        AffineTransform old = g.getTransform();
        RenderingHints hints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.translate(x, y);
            g.rotate(rotation);
            int size = (int)Math.round(diameter);
            g.drawImage(spinEffect, -size / 2, -size / 2, size, size, null);
        } finally {
            g.setTransform(old);
            g.setRenderingHints(hints);
        }
    }

    private void performSpinHit(Wielder wielder, CombatContext context, double damage, double radius, String source) {
        double cx = wielder.x() + 14, cy = wielder.y() + 14;
        context.hit(new CircleHitbox(cx, cy, radius), new DamageInfo(damage, source, DamageInfo.DamageType.PHYSICAL));
        context.burstPalette(cx, cy, 18, new Color(255, 195, 49), new Color(255, 91, 43), new Color(255, 238, 128));
    }

    private void drawSlamLane(Graphics2D g, double x, double y, double angle, boolean debug) {
        double length = number("ultimate.lineLength", 1400);
        double width = number("attack.radius", 70) * 2;
        AffineTransform old = g.getTransform();
        try {
            g.translate(x, y);
            g.rotate(angle);
            g.setColor(new Color(255, 165, 39, 35));
            g.fillRect((int)(-length / 2), (int)(-width / 2), (int)length, (int)width);
            g.setColor(new Color(255, 218, 91, debug ? 185 : 90));
            g.setStroke(new BasicStroke(debug ? 2.5f : 1.5f));
            g.drawRect((int)(-length / 2), (int)(-width / 2), (int)length, (int)width);
        } finally {
            g.setTransform(old);
        }
    }

    private final class BasicSpin extends Skill {
        private boolean secondHitDone;
        BasicSpin() {
            super("Xoay gậy", number("attack.windup", .06), number("attack.spinSeconds", .42),
                    number("attack.recovery", .12), number("attack.cooldown", .38), 0);
        }
        @Override protected void onActiveStart(Wielder wielder, CombatContext context) {
            basicElapsed = 0;
            secondHitDone = false;
            energy = Math.min(maxEnergy(), energy + maxEnergy() * number("attack.energyGainPercent", .06));
            performSpinHit(wielder, context, number("attack.damage", 12), number("attack.radius", 70), name());
        }
        @Override protected void onActiveUpdate(double dt, Wielder wielder, CombatContext context) {
            if (!secondHitDone && basicElapsed + dt >= number("attack.spinSeconds", .42) / 2) {
                secondHitDone = true;
                performSpinHit(wielder, context, number("attack.damage", 12), number("attack.radius", 70), name());
            }
        }
    }

    private final class FourSpin extends Skill {
        private double nextHit;
        FourSpin() {
            super("Tứ liên hoàn", number("skill.windup", .1), number("skill.duration", 2),
                    number("skill.recovery", .12), number("skill.cooldown", 4), 0);
        }
        @Override protected void onActiveStart(Wielder wielder, CombatContext context) {
            qElapsed = 0;
            qHits = 1;
            nextHit = number("skill.duration", 2) / 16;
            performSpinHit(wielder, context, number("skill.damage", 9),
                    number("attack.radius", 70) * number("skill.radiusMultiplier", 1.25), name());
        }
        @Override protected void onActiveUpdate(double dt, Wielder wielder, CombatContext context) {
            double interval = number("skill.duration", 2) / 16;
            while (qHits < 16 && qElapsed + dt >= nextHit) {
                qHits++;
                performSpinHit(wielder, context, number("skill.damage", 9),
                        number("attack.radius", 70) * number("skill.radiusMultiplier", 1.25), name());
                nextHit += interval;
            }
        }
    }

    private final class LineSlam extends Skill {
        private double impactX, impactY, elapsed;
        private boolean boomDone;
        LineSlam() {
            super("Định hải châm", number("ultimate.windup", .45), number("ultimate.active", .5),
                    number("ultimate.recovery", .22), number("ultimate.cooldown", 9), maxEnergy());
        }
        @Override protected void onActiveStart(Wielder wielder, CombatContext context) {
            impactX = wielder.x() + 14;
            impactY = wielder.y() + 14;
            elapsed = 0;
            boomDone = false;
            double angle = slamDirection, length = number("ultimate.lineLength", 1400);
            double width = number("attack.radius", 70) * 2;
            LineHitbox impactHitbox = new LineHitbox(impactX, impactY, angle, length, width);
            context.hit(impactHitbox,
                    new DamageInfo(number("ultimate.damage", 55), name(), DamageInfo.DamageType.MAGIC));
            if(context.target()!=null&&impactHitbox.intersects(context.target().x(),context.target().y(),context.target().radius()))
                context.target().apply(new StatusEffect(StatusEffect.Type.STUNNED,number("ultimate.stunSeconds",.6),1));
            context.burstPalette(impactX + Math.cos(angle) * 60, impactY + Math.sin(angle) * 60, 30,
                    new Color(255, 183, 42), new Color(255, 80, 39), new Color(255, 242, 127));
            context.shakeScreen(number("ultimate.shakeIntensity", 12));
            slamProgress = 1;
        }
        @Override protected void onActiveUpdate(double dt, Wielder wielder, CombatContext context) {
            elapsed += dt;
            if (!boomDone && elapsed >= number("ultimate.boomDelay", .16)) {
                boomDone = true;
                double angle = slamDirection;
                LineHitbox boomHitbox=new LineHitbox(impactX,impactY,angle,number("ultimate.lineLength",1400),number("attack.radius",70)*2);
                context.hit(boomHitbox,
                        new DamageInfo(number("ultimate.damage", 144), name() + " · dư chấn", DamageInfo.DamageType.MAGIC));
                if(context.target()!=null&&boomHitbox.intersects(context.target().x(),context.target().y(),context.target().radius()))
                    context.target().apply(new StatusEffect(StatusEffect.Type.STUNNED,number("ultimate.stunSeconds",.6),1));
                context.burstPalette(impactX + Math.cos(angle) * 90, impactY + Math.sin(angle) * 90, 42,
                        new Color(255, 226, 91), new Color(255, 95, 36), new Color(255, 246, 174), Color.WHITE);
                context.shakeScreen(number("ultimate.shakeIntensity", 12)
                        * number("ultimate.boomShakeMultiplier", 1.5));
            }
        }
    }

    private static final class LineHitbox implements Hitbox {
        private final double x, y, angle, halfLength, halfWidth;
        LineHitbox(double x, double y, double angle, double length, double width) {
            this.x = x; this.y = y; this.angle = angle; halfLength = length / 2; halfWidth = width / 2;
        }
        @Override public boolean intersects(double px, double py, double targetRadius) {
            double dx = px - x, dy = py - y;
            double along = dx * Math.cos(angle) + dy * Math.sin(angle);
            double across = -dx * Math.sin(angle) + dy * Math.cos(angle);
            return Math.abs(along) <= halfLength + targetRadius && Math.abs(across) <= halfWidth + targetRadius;
        }
        @Override public void draw(Graphics2D g) {
            AffineTransform old = g.getTransform();
            try {
                g.translate(x, y); g.rotate(angle);
                g.setColor(new Color(255, 80, 50, 55));
                g.fillRect((int)-halfLength, (int)-halfWidth, (int)(halfLength*2), (int)(halfWidth*2));
                g.setColor(new Color(255, 100, 70, 210));
                g.drawRect((int)-halfLength, (int)-halfWidth, (int)(halfLength*2), (int)(halfWidth*2));
            } finally { g.setTransform(old); }
        }
    }
}
