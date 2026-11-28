package entity.weapons;

import entity.combat.CircleHitbox;
import entity.combat.CombatContext;
import entity.combat.DamageInfo;
import entity.combat.SectorHitbox;
import entity.combat.Wielder;
import entity.skill.Skill;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** A three-form sword. Its attacks and upgrades are independent of Player. */
public final class Sword extends Weapon {
    private final Properties data = loadData();
    private final BasicSlash basicSlash = new BasicSlash();
    private final FormTwo formTwo = new FormTwo();
    private final FormThree formThree = new FormThree();
    private final List<Skill> skills = List.of(basicSlash, formTwo, formThree);
    private final List<SwordWave> waves = new ArrayList<>();
    private final BufferedImage[] forms = {
            loadImage(data.getProperty("sprite.form1", "/Weapons/Sword/sword_form1.png")),
            loadImage(data.getProperty("sprite.form2", "/Weapons/Sword/sword_form2.png")),
            loadImage(data.getProperty("sprite.form3", "/Weapons/Sword/sword_form3.png"))
    };
    private final BufferedImage[] slashEffects = buildSlashVariants(
            loadImage(data.getProperty("effect.slash.sprite", "/Weapons/Sword/sword_slash.png")));
    private double energy;
    private double slashTime;
    private double slashDuration;
    private double slashDirection;
    private int combo;

    private Properties loadData() { return WeaponResources.loadProperties(Sword.class, "/data/weapons/sword.properties", "Sword"); }

    private BufferedImage loadImage(String resource) { return WeaponResources.loadImage(Sword.class, resource, "Sword"); }

    private double number(String key, double fallback) {
        return WeaponResources.number(data, key, fallback);
    }

    private BufferedImage[] buildSlashVariants(BufferedImage source) {
        if (source == null) return new BufferedImage[]{null, null, null};
        return new BufferedImage[]{recolorSlash(source, 0), recolorSlash(source, 1), recolorSlash(source, 2)};
    }

    private BufferedImage recolorSlash(BufferedImage source, int form) {
        BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        int[] pixels = source.getRGB(0, 0, source.getWidth(), source.getHeight(), null, 0, source.getWidth());
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i], alpha = pixel >>> 24;
            if (alpha == 0) continue;
            int red = (pixel >>> 16) & 255, green = (pixel >>> 8) & 255, blue = pixel & 255;
            int value = Math.max(red, Math.max(green, blue));
            int r, g, b;
            if (form == 0) { r = value; g = value; b = Math.min(255, value + 4); }
            else if (form == 1) { r = value / 4; g = (int)(value * .78); b = value; }
            else { r = value; g = (int)(value * .72); b = (int)(value * .2); }
            pixels[i] = (alpha << 24) | (r << 16) | (g << 8) | b;
        }
        result.setRGB(0, 0, source.getWidth(), source.getHeight(), pixels, 0, source.getWidth());
        return result;
    }

    private void drawEffectSprite(Graphics2D g, BufferedImage image, double x, double y,
                                  double angle, int width, int height) {
        if (image == null) return;
        AffineTransform oldTransform = g.getTransform();
        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.translate(x, y);
            g.rotate(angle);
            g.drawImage(image, -width / 2, -height / 2, width, height, null);
        } finally {
            g.setTransform(oldTransform);
            g.setRenderingHints(oldHints);
        }
    }

    private double aimAngle(Wielder wielder) {
        return Math.atan2(wielder.aimY() - (wielder.y() + 14), wielder.aimX() - (wielder.x() + 14));
    }

    private boolean isFormThree() { return formThree.phase() == Skill.Phase.ACTIVE; }
    private boolean isFormTwo() { return isFormThree() || formTwo.phase() == Skill.Phase.ACTIVE; }
    private int currentForm() { return isFormThree() ? 2 : isFormTwo() ? 1 : 0; }

    @Override public String name() { return data.getProperty("weapon.name", "Kiếm thăng hoa"); }
    @Override public List<Skill> skills() { return skills; }
    @Override public double energy() { return energy; }
    @Override public double maxEnergy() { return number("ultimate.energy.max", 100); }
    @Override public void debugFillEnergy() { energy = maxEnergy(); }

    @Override
    public boolean cast(int slot, Wielder wielder) {
        if (slot < 0 || slot >= skills.size()) return false;
        Skill skill = skills.get(slot);
        if (!skill.ready() || energy < skill.energyCost()) return false;
        if (skill.activate()) {
            energy = Math.max(0, energy - skill.energyCost());
            return true;
        }
        return false;
    }

    @Override
    public void update(double dt, Wielder wielder, CombatContext context) {
        for (Skill skill : skills) skill.update(dt, wielder, context);
        energy = Math.min(maxEnergy(), energy + scaleEnergyGain(maxEnergy() * number("ultimate.passiveRegenPercentPerSecond", .75) * .01 * dt));
        basicSlash.setCooldownMultiplier(isFormThree()
                ? 1 / number("form3.attackSpeedMultiplier", 2.0)
                : isFormTwo() ? 1 / number("form2.attackSpeedMultiplier", 1.4) : 1);
        slashTime = Math.max(0, slashTime - dt);
        for (int i = waves.size() - 1; i >= 0; i--) {
            SwordWave wave = waves.get(i);
            wave.update(dt, context);
            if (!wave.active) waves.remove(i);
        }

    }

    @Override
    public void draw(Graphics2D g, Wielder wielder, CombatContext context) {
        double px = wielder.x() + 14, py = wielder.y() + 14;
        double angle = aimAngle(wielder);
        int form = currentForm();
        BufferedImage sprite = forms[form] != null ? forms[form] : forms[0];
        double slashScale = currentRange() / number("attack.range", 166.5)
                * number("effect.slash.scale", 1.15);
        int slashWidth = (int) (number("effect.slash.width", 142) * slashScale);
        int slashHeight = (int) (number("effect.slash.height", 71) * slashScale);

        if (form > 0) drawAura(g, px, py, angle, form == 2);
        double drawAngle = angle;
        if (slashTime > 0) {
            double progress = Math.max(0, Math.min(1, 1 - slashTime / slashDuration));
            double eased = progress * progress * (3 - 2 * progress);
            drawAngle += Math.toRadians(-60 + 120 * eased);
        }
        if (sprite != null) {
            double offset = number("weapon.drawOffset", 22);
            int size = (int) Math.round(number(form == 2 ? "weapon.form3.drawSize" : form == 1 ? "weapon.form2.drawSize" : "weapon.form1.drawSize", 42));
            double gripX = px + Math.cos(angle) * offset;
            double gripY = py + Math.sin(angle) * offset;
            AffineTransform oldTransform = g.getTransform();
            RenderingHints oldHints = g.getRenderingHints();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.translate(gripX, gripY);
                // Source artwork points upper-right; this correction makes the blade tip follow the cursor.
                g.rotate(drawAngle + number("weapon.baseAngle", Math.PI / 4));
                // Rotate around the pommel at the tail of the grip, not around the sprite center.
                g.drawImage(sprite, (int) (-size * .08), (int) (-size * .90), size, size, null);
            } finally {
                g.setTransform(oldTransform);
                g.setRenderingHints(oldHints);
            }
        }

        // Draw the slash after the sword so the attack effect stays visible above it.
        if (slashTime > 0) {
            double progress = Math.max(0, Math.min(1, 1 - slashTime / slashDuration));
            double eased = progress * progress * (3 - 2 * progress);
            double effectAngle = slashDirection + Math.toRadians(-60 + 120 * eased);
            double effectX = px + Math.cos(slashDirection) * number("effect.slash.offset", 36);
            double effectY = py + Math.sin(slashDirection) * number("effect.slash.offset", 36);
            drawEffectSprite(g, slashEffects[form], effectX, effectY, effectAngle,
                    slashWidth, slashHeight);
        }

        for (SwordWave wave : waves) {
            wave.draw(g, slashEffects[2], slashWidth, slashHeight);
        }

        if (context.drawHitboxes() && (basicSlash.phase() == Skill.Phase.ACTIVE || slashTime > 0)) {
            new SectorHitbox(px, py, currentRange(), slashDirection, Math.toRadians(number("attack.arcDegrees", 120))).draw(g);
        }
    }

    private double currentRange() {
        double range = number("attack.range", 111);
        if (isFormThree()) return range * number("form3.rangeMultiplier", 1.4);
        range *= number("attack.hitboxScale", 0.5);
        return isFormTwo() ? range * number("form2.rangeMultiplier", 1.25) : range;
    }

    private void drawAura(Graphics2D g, double x, double y, double angle, boolean ultimate) {
        int alpha = ultimate ? 55 : 25;
        int radius = ultimate ? 28 : 21;
        g.setColor(ultimate ? new Color(255, 194, 63, alpha) : new Color(83, 174, 255, alpha));
        g.fillOval((int) x - radius, (int) y - radius, radius * 2, radius * 2);
        g.setColor(ultimate ? new Color(255, 235, 152, 150) : new Color(117, 196, 255, 100));
        g.setStroke(new BasicStroke(ultimate ? 2.0f : 1.2f));
        g.drawOval((int) x - radius, (int) y - radius, radius * 2, radius * 2);
        double bladeX = x + Math.cos(angle) * 32, bladeY = y + Math.sin(angle) * 32;
        g.setColor(ultimate ? new Color(255, 200, 74, 90) : new Color(110, 185, 255, 65));
        g.fillOval((int) bladeX - (ultimate ? 13 : 10), (int) bladeY - (ultimate ? 13 : 10), ultimate ? 26 : 20, ultimate ? 26 : 20);
        if (ultimate) {
            g.setColor(new Color(255, 237, 168, 175));
            g.setStroke(new BasicStroke(1.4f));
            g.drawLine((int) bladeX - 5, (int) bladeY, (int) bladeX + 5, (int) bladeY);
            g.drawLine((int) bladeX, (int) bladeY - 5, (int) bladeX, (int) bladeY + 5);
        }
    }

    private final class BasicSlash extends Skill {
        BasicSlash() {
            super("Chém kiếm", number("attack.windup", .045), number("attack.active", .06),
                    number("attack.recovery", .11), number("attack.cooldown", .34), 0);
        }

        @Override
        protected void onActiveStart(Wielder wielder, CombatContext context) {
            double aim = aimAngle(wielder);
            int beat = combo++ % 3;
            slashDirection = aim;
            slashDuration = number("attack.trailSeconds", .22);
            slashTime = slashDuration;
            energy = Math.min(maxEnergy(), energy + scaleEnergyGain(maxEnergy() * number("attack.energyGainPercent", .06)));

            double damage = number("attack.damage", 15);
            if (beat == 2) damage *= number("attack.comboFinisherMultiplier", 1.45);
            if (isFormThree()) damage *= number("form3.damageMultiplier", 1.25);
            else if (isFormTwo()) damage *= number("form2.damageMultiplier", 1.15);
            double range = currentRange();
            double arc = Math.toRadians(number("attack.arcDegrees", 120) + (beat == 2 ? number("attack.finisherArcBonus", 0) : 0));
            double px = wielder.x() + 14, py = wielder.y() + 14;
            context.hit(new SectorHitbox(px, py, range, slashDirection, arc),
                    new DamageInfo(damage, name() + " · nhát " + (beat + 1), DamageInfo.DamageType.PHYSICAL));

            Color[] colors = isFormThree()
                    ? new Color[]{new Color(255, 215, 86), new Color(111, 212, 255), Color.WHITE}
                    : isFormTwo() ? new Color[]{new Color(112, 191, 255), new Color(255, 217, 126), Color.WHITE}
                    : new Color[]{new Color(206, 221, 248), new Color(255, 255, 255)};
            double impactX = px + Math.cos(slashDirection) * range * .72;
            double impactY = py + Math.sin(slashDirection) * range * .72;
            context.burstPalette(impactX, impactY, beat == 2 ? 14 : 9, colors);

            if (isFormThree()) {
                waves.add(new SwordWave(px + Math.cos(aim) * 29, py + Math.sin(aim) * 29,
                        aim, number("ultimate.waveSpeed", 365), damage * number("ultimate.waveDamageMultiplier", .65),
                        number("ultimate.waveRadius", 12), number("ultimate.waveLifetime", .72)));
                context.burstPalette(px + Math.cos(aim) * 34, py + Math.sin(aim) * 34, 7,
                        new Color(255, 227, 115), new Color(126, 216, 255), Color.WHITE);
            }
        }
    }

    private final class FormTwo extends Skill {
        private double particleTimer;
        FormTwo() {
            super("Thức tỉnh II", number("form2.windup", .15), number("form2.duration", 10),
                    number("form2.recovery", .1), number("form2.cooldown", 8), 0);
        }
        @Override protected void onActiveStart(Wielder wielder, CombatContext context) {
            particleTimer = 0;
            context.burstPalette(wielder.x() + 14, wielder.y() + 14, 12,
                    new Color(103, 183, 255), new Color(255, 213, 118), new Color(225, 245, 255));
        }
        @Override protected void onActiveUpdate(double dt, Wielder wielder, CombatContext context) {
            particleTimer -= dt;
            if (particleTimer <= 0) {
                double angle = aimAngle(wielder);
                context.burstPalette(wielder.x() + 14 + Math.cos(angle) * 30,
                        wielder.y() + 14 + Math.sin(angle) * 30, 2,
                        new Color(108, 184, 255), new Color(255, 216, 124));
                particleTimer += number("form2.particleInterval", .34);
            }
        }
    }

    private final class FormThree extends Skill {
        FormThree() {
            super("Thiên kiếm (7s)", number("ultimate.windup", .2), number("ultimate.duration", 7),
                    number("ultimate.recovery", .16), number("ultimate.cooldown", 12), maxEnergy());
        }
        @Override protected void onActiveStart(Wielder wielder, CombatContext context) {
            context.burstPalette(wielder.x() + 14, wielder.y() + 14, 28,
                    new Color(255, 198, 66), new Color(88, 194, 255), new Color(255, 245, 174), Color.WHITE);
        }
        @Override protected void onActiveUpdate(double dt, Wielder wielder, CombatContext context) {
            // The form's continuing aura is emitted from Sword.update; attacks create the sword waves.
        }
    }

    private final class SwordWave {
        private double x, y, life;
        private final double angle, speed, damage, radius;
        private boolean active = true;
        private boolean hasHitTarget;
        SwordWave(double x, double y, double angle, double speed, double damage, double radius, double life) {
            this.x = x; this.y = y; this.angle = angle; this.speed = speed; this.damage = damage; this.radius = radius; this.life = life;
        }
        void update(double dt, CombatContext context) {
            if (!active) return;
            double previousX = x, previousY = y;
            x += Math.cos(angle) * speed * dt;
            y += Math.sin(angle) * speed * dt;
            life -= dt;
            if (context.target() != null) {
                double dx = x - previousX, dy = y - previousY;
                double lengthSquared = dx * dx + dy * dy;
                double t = lengthSquared == 0 ? 0 : ((context.target().x() - previousX) * dx
                        + (context.target().y() - previousY) * dy) / lengthSquared;
                t = Math.max(0, Math.min(1, t));
                double closestX = previousX + t * dx, closestY = previousY + t * dy;
                double hitRadius = radius + context.target().radius();
                double targetDx = context.target().x() - closestX, targetDy = context.target().y() - closestY;
                if (!hasHitTarget && targetDx * targetDx + targetDy * targetDy <= hitRadius * hitRadius) {
                    context.hit(new DamageInfo(damage, "Kiếm khí", DamageInfo.DamageType.MAGIC));
                    context.burstPalette(context.target().x(), context.target().y(), 14,
                            new Color(255, 224, 111), new Color(103, 207, 255), Color.WHITE);
                    hasHitTarget = true;
                }
            }
            if (life <= 0) {
                active = false;
            }
        }
        void draw(Graphics2D g, BufferedImage image, int width, int height) {
            Sword.this.drawEffectSprite(g, image, x, y, angle, width, height);
        }
    }
}
