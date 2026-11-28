package entity.weapons;

import entity.combat.CombatContext;
import entity.combat.DamageInfo;
import entity.combat.SectorHitbox;
import entity.combat.Wielder;
import entity.skill.Skill;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Random;

/** Heavy guandao with a wide cleave, a shocking spin, and a rapid thrust combo. */
public final class GuanDao extends Weapon {
    private final Properties data = loadData();
    private final BufferedImage weaponSprite = loadImage(data.getProperty("sprite", "/Weapons/GuanDao/weapon_guandao.png"));
    private final BufferedImage spinFx = loadImage(data.getProperty("effect.spin", "/Weapons/GuanDao/effect_1.png"));
    private final BufferedImage sweepFx = loadImage(data.getProperty("effect.sweep", "/Weapons/GuanDao/effect_2.png"));
    private final BufferedImage thrustFx = loadImage(data.getProperty("effect.thrust", "/Weapons/GuanDao/effect_3.png"));
    private final HeavySweep attack = new HeavySweep();
    private final ElectricSpin qSkill = new ElectricSpin();
    private final SixteenThrusts ultimate = new SixteenThrusts();
    private final List<Skill> skills = List.of(attack, qSkill, ultimate);
    private final List<VisualEffect> visuals = new ArrayList<>();
    private final Random random = new Random();
    private double energy, attackElapsed, qElapsed;
    private double attackAngle, qAngle, ultimateAngle, ultimateElapsed;
    private double ultimateZoneX, ultimateZoneY;
    private int thrustCount;
    private double nextThrust;
    private boolean finalSweep;
    private boolean ultimateMovementLocked;
    private boolean finalSweepCameraZoom;
    private double finalSweepZoomRemaining;

    private Properties loadData() { return WeaponResources.loadProperties(GuanDao.class, "/data/weapons/guandao.properties", "Guan Dao"); }

    private BufferedImage loadImage(String resource) { return WeaponResources.loadImage(GuanDao.class, resource, "Guan Dao"); }

    private double number(String key, double fallback) {
        return WeaponResources.number(data, key, fallback);
    }

    private double aimAngle(Wielder wielder) { return Math.atan2(wielder.aimY() - (wielder.y() + 14), wielder.aimX() - (wielder.x() + 14)); }
    @Override public String name() { return data.getProperty("weapon.name", "Quan Đao Thanh Long"); }
    @Override public List<Skill> skills() { return skills; }
    @Override public double energy() { return energy; }
    @Override public double maxEnergy() { return number("ultimate.energy.max", 100); }
    @Override public void debugFillEnergy() { energy = maxEnergy(); }

    @Override public boolean cast(int slot, Wielder wielder) {
        if (ultimate.phase() == Skill.Phase.ACTIVE && slot != 2) return false;
        if (slot < 0 || slot >= skills.size()) return false;
        Skill skill = skills.get(slot);
        if (!skill.ready() || energy < skill.energyCost()) return false;
        if (skill.activate()) { energy = Math.max(0, energy - skill.energyCost()); return true; }
        return false;
    }

    @Override public void update(double dt, Wielder wielder, CombatContext context) {
        for (Skill skill : skills) skill.update(dt, wielder, context);
        if (finalSweepCameraZoom && (finalSweepZoomRemaining -= dt) <= 0) {
            context.control().setCameraZoom(1, .25);
            finalSweepCameraZoom = false;
        }
        if (ultimateMovementLocked && ultimate.phase() != Skill.Phase.ACTIVE) {
            context.control().unlockMovement();
            ultimateMovementLocked = false;
        }
        energy = Math.min(maxEnergy(), energy + scaleEnergyGain(maxEnergy() * number("ultimate.passiveRegenPercentPerSecond", .75) * .01 * dt));
        if (attack.phase() == Skill.Phase.ACTIVE) attackElapsed = Math.min(number("attack.duration", .58), attackElapsed + dt * attack.actionSpeedScale());
        if (ultimate.phase() == Skill.Phase.ACTIVE) ultimateElapsed = Math.min(number("ultimate.duration", 1.4), ultimateElapsed + dt);
        for (int i = visuals.size() - 1; i >= 0; i--) { VisualEffect fx = visuals.get(i); fx.life -= dt; if (fx.life <= 0) visuals.remove(i); }
    }

    @Override public void draw(Graphics2D g, Wielder wielder, CombatContext context) {
        double cx = wielder.x() + 14, cy = wielder.y() + 14, aim = aimAngle(wielder);
        boolean qActive = qSkill.phase() == Skill.Phase.ACTIVE;
        boolean ultActive = ultimate.phase() == Skill.Phase.ACTIVE;
        if (qActive && spinFx != null) {
            double spinDuration=number("skill.spinDuration",.2),radius=number("skill.radius",162);
            if(qElapsed<spinDuration) drawImage(g,spinFx,cx,cy,qAngle+qElapsed/spinDuration*Math.PI*2,
                    (int)(number("attack.range",145)*2),(int)(number("attack.range",145)*2),.82f);
            else {double grow=Math.min(1,(qElapsed-spinDuration)/number("skill.effectGrowDuration",.5));int size=(int)(20+(radius*2-20)*grow);drawImage(g,spinFx,cx,cy,0,size,size,(float)(.88*(1-grow*.2)));}
        }

        double rotation = aim + Math.PI / 2;
        double jabOffset = 0;
        if (attack.phase() == Skill.Phase.ACTIVE) rotation += -Math.PI / 2 + Math.PI * attackElapsed / number("attack.duration", .58);
        else if (qActive && qElapsed < number("skill.spinDuration", .2)) rotation += qElapsed / number("skill.spinDuration", .2) * Math.PI * 2;
        else if (ultActive && ultimateElapsed < number("ultimate.thrustDuration", 1)) {
            double cycle = ultimateElapsed * number("ultimate.thrusts", 16);
            jabOffset = Math.sin(cycle * Math.PI * 2) * number("ultimate.jabDistance", 13);
        } else if (ultActive && ultimateElapsed >= number("ultimate.thrustDuration", 1) + number("ultimate.sweepChargeDuration", 2)) {
            double sweep = Math.min(1, (ultimateElapsed - number("ultimate.thrustDuration", 1) - number("ultimate.sweepChargeDuration", 2)) / number("ultimate.sweepDuration", .32));
            rotation += -Math.PI / 2 + Math.PI * sweep;
        }

        if (weaponSprite != null) {
            int width = (int)number("weapon.drawWidth", 36), height = (int)number("weapon.drawHeight", 160);
            AffineTransform old = g.getTransform();
            RenderingHints hints = g.getRenderingHints();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.translate(cx + Math.cos(aim) * jabOffset, cy + Math.sin(aim) * jabOffset);
                g.rotate(rotation);
                // Grip anchor is near the lower third of the haft, away from the blade.
                g.drawImage(weaponSprite, -width / 2, (int)(-height * number("weapon.gripFromTop", .68)), width, height, null);
            } finally { g.setTransform(old); g.setRenderingHints(hints); }
        }

        for (VisualEffect fx : visuals) {
            BufferedImage image = fx.type == 0 ? thrustFx : sweepFx;
            if (image != null) {
                float alpha=(float)Math.max(0,Math.min(1,fx.life/fx.maxLife));
                if(fx.type==2)drawImage(g,image,fx.x,fx.y,fx.angle-.09,fx.width,fx.height,alpha*.32f);
                drawImage(g, image, fx.x, fx.y, fx.angle, fx.width, fx.height, alpha);
                if(fx.type==2)drawImage(g,image,fx.x,fx.y,fx.angle+.09,(int)(fx.width*.9),(int)(fx.height*.9),alpha*.48f);
            }
        }
        if (context.drawHitboxes()) {
            if (attack.phase() == Skill.Phase.ACTIVE) new SectorHitbox(cx, cy, number("attack.range", 145), attackAngle, Math.PI).draw(g);
            if (qActive) new SectorHitbox(cx, cy, number("skill.radius", 108), qAngle, Math.PI * 2).draw(g);
            if (ultActive && ultimateElapsed < number("ultimate.thrustDuration", 1)) new OrientedBoxHitbox(ultimateZoneX, ultimateZoneY, ultimateAngle,
                    number("ultimate.zoneLength",280),number("ultimate.zoneWidth",420)).draw(g);
            else if (ultActive && ultimateElapsed >= number("ultimate.thrustDuration", 1) + number("ultimate.sweepChargeDuration", 2)) new SectorHitbox(cx, cy, number("ultimate.sweepRange", 190) * 1.5, ultimateAngle, Math.PI).draw(g);
        }
    }

    private void drawImage(Graphics2D g, BufferedImage image, double x, double y, double angle, int width, int height, float alpha) {
        AffineTransform old = g.getTransform();
        var composite = g.getComposite();
        RenderingHints hints = g.getRenderingHints();
        try {
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.translate(x, y); g.rotate(angle);
            g.drawImage(image, -width / 2, -height / 2, width, height, null);
        } finally { g.setTransform(old); g.setComposite(composite); g.setRenderingHints(hints); }
    }

    private void damageFan(Wielder w, CombatContext c, double damage, double range, double angle, String source) {
        double cx = w.x() + 14, cy = w.y() + 14;
        c.hit(new SectorHitbox(cx, cy, range, angle, Math.PI), new DamageInfo(damage, source, DamageInfo.DamageType.PHYSICAL));
        c.burstPalette(cx + Math.cos(angle) * range * .65, cy + Math.sin(angle) * range * .65, 20,
                new Color(78, 242, 129), new Color(184, 255, 122), Color.WHITE);
    }

    private void thrust(Wielder w, CombatContext c) {
        double length = number("ultimate.zoneLength", 217.5);
        double width = number("ultimate.zoneWidth", 390);
        double cx = w.x() + 14 + Math.cos(ultimateAngle) * (length * 0.5 + 8);
        double cy = w.y() + 14 + Math.sin(ultimateAngle) * (length * 0.5 + 8);
        ultimateZoneX = cx;
        ultimateZoneY = cy;
        double along = (random.nextDouble() - 0.5) * length;
        double across = (random.nextDouble() - 0.5) * width;
        double fx = cx + Math.cos(ultimateAngle) * along - Math.sin(ultimateAngle) * across;
        double fy = cy + Math.sin(ultimateAngle) * along + Math.cos(ultimateAngle) * across;
        OrientedBoxHitbox hitbox = new OrientedBoxHitbox(cx, cy, ultimateAngle, length, width);
        c.hit(hitbox, new DamageInfo(number("ultimate.thrustDamage", 5), name() + " · liên chọc", DamageInfo.DamageType.PHYSICAL));
        visuals.add(new VisualEffect(fx, fy, ultimateAngle, 0,
                (int) number("ultimate.thrustFxWidth", 290),
                (int) number("ultimate.thrustFxHeight", 96), .11));
        c.burstPalette(fx, fy, 4, new Color(62, 230, 112), new Color(209, 255, 135));
    }

    private final class HeavySweep extends Skill {
        HeavySweep() { super("Thanh long quét", number("attack.windup", .12), number("attack.duration", .58), number("attack.recovery", .20), number("attack.cooldown", .72) * 2, 0); }
        @Override protected void onActiveStart(Wielder w, CombatContext c) {
            attackElapsed = 0; attackAngle = aimAngle(w);
            energy = Math.min(maxEnergy(), energy + scaleEnergyGain(maxEnergy() * number("attack.energyGainPercent", .06)));
            damageFan(w, c, number("attack.damage", 36), number("attack.range", 145), attackAngle, name());
            int hitboxDiameter=(int)(number("attack.range",145)*2);
            visuals.add(new VisualEffect(w.x()+14,w.y()+14,attackAngle,1,hitboxDiameter,hitboxDiameter,.22));
        }
    }

    private final class ElectricSpin extends Skill {
        ElectricSpin() { super("Lôi long chấn", .12, number("skill.duration", .7), .16, number("skill.cooldown", 6), 0); }
        private boolean qHitDone;
        @Override protected void onActiveStart(Wielder w, CombatContext c) {qElapsed=0;qAngle=aimAngle(w);qHitDone=false;c.burstPalette(w.x()+14,w.y()+14,15,new Color(48,238,112),new Color(187,255,106),new Color(109,245,255),Color.WHITE);}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){double previous=qElapsed;qElapsed=Math.min(number("skill.duration",.7),qElapsed+dt);double spin=number("skill.spinDuration",.2);if(!qHitDone&&previous<spin&&qElapsed>=spin){qHitDone=true;double cx=w.x()+14,cy=w.y()+14,radius=number("skill.radius",162);entity.combat.CircleHitbox hitbox=new entity.combat.CircleHitbox(cx,cy,radius);c.hit(hitbox,new DamageInfo(number("skill.damage",28),name(),DamageInfo.DamageType.MAGIC));if(c.target()!=null&&hitbox.intersects(c.target().x(),c.target().y(),c.target().radius()))c.stunAndKnockbackTarget(qAngle,number("skill.knockback",130),number("skill.knockbackSeconds",.24),number("skill.stunSeconds",.75));}}
    }

    private final class SixteenThrusts extends Skill {
        SixteenThrusts() { super("Thanh long phá quân", .18, number("ultimate.duration", 1.38), .24, number("ultimate.cooldown", 10), maxEnergy()); }
        @Override protected void onActiveStart(Wielder w, CombatContext c) {
            ultimateElapsed = 0;
            c.control().lockMovement(number("ultimate.immobilizeDuration", 4.0));
            ultimateMovementLocked = true;
            thrustCount = 0;
            nextThrust = 0;
            finalSweep = false;
            ultimateAngle = aimAngle(w);
            double halfLength = number("ultimate.zoneLength", 217.5) * 0.5 + 8;
            ultimateZoneX = w.x() + 14 + Math.cos(ultimateAngle) * halfLength;
            ultimateZoneY = w.y() + 14 + Math.sin(ultimateAngle) * halfLength;
        }
        @Override protected void onActiveUpdate(double dt, Wielder w, CombatContext c) {
            ultimateElapsed+=dt;
            double thrustDuration=number("ultimate.thrustDuration",1),interval=thrustDuration/number("ultimate.thrusts",16);
            while(thrustCount<(int)number("ultimate.thrusts",16)&&ultimateElapsed>=nextThrust){thrust(w,c);thrustCount++;nextThrust=thrustCount*interval;}
            double sweepStart=thrustDuration+number("ultimate.sweepChargeDuration",2);if(!finalSweep&&ultimateElapsed>=sweepStart){
                finalSweep=true;
                finalSweepCameraZoom=true;
                finalSweepZoomRemaining=.55;
                c.control().setCameraZoom(.78,.22);
                c.shakeScreen(1.0);
                damageFan(w,c,number("ultimate.sweepDamage",55),number("ultimate.sweepRange",190)*1.5,ultimateAngle,name()+" · quét cuối");
                double cx=w.x()+14,cy=w.y()+14;
                if(c.target()!=null&&new SectorHitbox(cx,cy,number("ultimate.sweepRange",190)*1.5,ultimateAngle,Math.PI).intersects(c.target().x(),c.target().y(),c.target().radius()))
                    c.stunAndKnockbackTarget(ultimateAngle,number("ultimate.launchDistance",235),number("ultimate.launchSeconds",.35),number("ultimate.launchStun",.65));
                visuals.add(new VisualEffect(cx,cy,ultimateAngle,2,(int)number("ultimate.sweepFxWidth",420)*2,(int)number("ultimate.sweepFxHeight",400)*2,number("ultimate.sweepDuration",.64)));
            }
        }
    }

    private static final class VisualEffect {
        final double x,y,angle,maxLife; final int type,width,height; double life;
        VisualEffect(double x,double y,double angle,int type,int width,int height,double life){this.x=x;this.y=y;this.angle=angle;this.type=type;this.width=width;this.height=height;this.life=life;this.maxLife=life;}
    }

    private static final class RectHitbox implements entity.combat.Hitbox {
        private final double x,y,angle,length,width;
        RectHitbox(double x,double y,double angle,double length,double width){this.x=x;this.y=y;this.angle=angle;this.length=length;this.width=width;}
        @Override public boolean intersects(double px,double py,double radius){double dx=px-x,dy=py-y,along=dx*Math.cos(angle)+dy*Math.sin(angle),across=-dx*Math.sin(angle)+dy*Math.cos(angle);return along>=-radius&&along<=length+radius&&Math.abs(across)<=width/2+radius;}
        @Override public void draw(Graphics2D g){AffineTransform old=g.getTransform();try{g.translate(x,y);g.rotate(angle);g.setColor(new Color(255,80,50,55));g.fillRect(0,(int)-width/2,(int)length,(int)width);g.setColor(new Color(255,100,70,210));g.drawRect(0,(int)-width/2,(int)length,(int)width);}finally{g.setTransform(old);}}
    }

    private static final class OrientedBoxHitbox implements entity.combat.Hitbox {
        private final double x,y,angle,length,width;
        OrientedBoxHitbox(double x,double y,double angle,double length,double width){this.x=x;this.y=y;this.angle=angle;this.length=length;this.width=width;}
        @Override public boolean intersects(double px,double py,double radius){double dx=px-x,dy=py-y,along=dx*Math.cos(angle)+dy*Math.sin(angle),across=-dx*Math.sin(angle)+dy*Math.cos(angle);return Math.abs(along)<=length/2+radius&&Math.abs(across)<=width/2+radius;}
        @Override public void draw(Graphics2D g){AffineTransform old=g.getTransform();try{g.translate(x,y);g.rotate(angle);g.setColor(new Color(255,80,50,55));g.fillRect((int)-length/2,(int)-width/2,(int)length,(int)width);g.setColor(new Color(255,100,70,210));g.drawRect((int)-length/2,(int)-width/2,(int)length,(int)width);}finally{g.setTransform(old);}}
    }
}
