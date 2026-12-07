package entity.weapons;

import entity.combat.CircleHitbox;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;
import entity.combat.SectorHitbox;
import entity.combat.Wielder;
import entity.skill.Skill;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Properties;
import java.util.ArrayList;

/** Quick short-range weapon prototype with a cloak and a marked-area multi-slash ultimate. */
public final class Dagger extends Weapon {
    private final Properties data=loadData();
    private final QuickSlash quickSlash=new QuickSlash();
    private final Cloak cloak=new Cloak();
    private final ShadowDance shadowDance=new ShadowDance();
    private final List<Skill> skills=List.of(quickSlash,cloak,shadowDance);
    private final BufferedImage sprite;
    private final BufferedImage[] ultimateSlashes={
            loadImage(data.getProperty("ultimate.effect.1","/Weapons/Dagger/ult_slash_1.png")),
            loadImage(data.getProperty("ultimate.effect.2","/Weapons/Dagger/ult_slash_2.png")),
            loadImage(data.getProperty("ultimate.effect.3","/Weapons/Dagger/ult_slash_3.png"))
    };
    private final List<SlashFx> slashEffects=new ArrayList<>();
    private double energy,slashTime;
    private boolean alternateHand,nextAttackCritical;

    public Dagger(){sprite=loadImage(data.getProperty("sprite","/Weapons/Dagger/weapon_dagger.png"));}
    private Properties loadData(){return WeaponResources.loadProperties(Dagger.class,"/data/weapons/dagger.properties","Dagger");}
    private BufferedImage loadImage(String resource){return WeaponResources.loadImage(Dagger.class,resource,"Dagger");}
    private double number(String key,double fallback){return WeaponResources.number(data,key,fallback);}
    private double angle(Wielder w){return Math.atan2(w.aimY()-(w.y()+14),w.aimX()-(w.x()+14));}
    @Override public String name(){return data.getProperty("weapon.name","Dao găm bóng");}
    @Override public List<Skill> skills(){return skills;}
    @Override public double energy(){return energy;}
    @Override public double maxEnergy(){return number("ultimate.energy.max",100);}
    @Override public void debugFillEnergy(){energy=maxEnergy();}
    @Override public boolean cast(int slot,Wielder wielder){if(slot<0||slot>=skills.size())return false;Skill skill=skills.get(slot);if(!skill.ready()||energy<skill.energyCost())return false;energy-=skill.energyCost();return skill.activate();}
    @Override public void update(double dt,Wielder wielder,CombatContext context){for(Skill skill:skills)skill.update(dt,wielder,context);energy=Math.min(maxEnergy(),energy+scaleEnergyGain(maxEnergy()*number("ultimate.passiveRegenPercentPerSecond",.75)*.01*dt));slashTime=Math.max(0,slashTime-dt);for(int i=slashEffects.size()-1;i>=0;i--){SlashFx effect=slashEffects.get(i);effect.life-=dt;if(effect.life<=0)slashEffects.remove(i);}}
    @Override public void onPause(Wielder wielder,CombatContext context){
        Skill.Phase phase=shadowDance.phase();
        if(phase!=Skill.Phase.READY&&phase!=Skill.Phase.COOLDOWN){
            shadowDance.cancelToCooldown();
            if(phase==Skill.Phase.ACTIVE||phase==Skill.Phase.RECOVERY)context.control().teleport(shadowDance.startX,shadowDance.startY);
            context.control().setOpacity(1,0);
            context.control().setUntargetable(false,0);
            context.control().unlockMovement();
            context.control().unlockCamera();
        }
    }
    @Override public void draw(Graphics2D g,Wielder wielder,CombatContext context){
        if(sprite==null)return;
        double a=angle(wielder),swing=slashTime>0?Math.sin((1-slashTime/number("attack.animationSeconds",.18))*Math.PI)*Math.toRadians(35):0;
        double offset=number("weapon.drawOffset",21),cx=wielder.x()+14+Math.cos(a)*offset,cy=wielder.y()+14+Math.sin(a)*offset;
        double scale=number("weapon.drawScale",.68);int width=(int)Math.round(sprite.getWidth()*scale),height=(int)Math.round(sprite.getHeight()*scale);
        drawBlade(g,cx,cy,a+swing,width,height);
        if(slashTime>0){Path2D trail=new Path2D.Double();trail.moveTo(wielder.x()+14+Math.cos(a-.52)*13,wielder.y()+14+Math.sin(a-.52)*13);trail.quadTo(wielder.x()+14+Math.cos(a)*42,wielder.y()+14+Math.sin(a)*42,wielder.x()+14+Math.cos(a+.52)*13,wielder.y()+14+Math.sin(a+.52)*13);g.setColor(new Color(223,82,255,65));g.setStroke(new BasicStroke(9,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(trail);g.setColor(new Color(255,149,249,220));g.setStroke(new BasicStroke(3,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(trail);}
        if(context.drawHitboxes())new SectorHitbox(wielder.x()+14,wielder.y()+14,number("attack.range",38),a,Math.toRadians(number("attack.arcDegrees",68))).draw(g);
        shadowDance.drawCircle(g);
        drawUltimateEffects(g);
    }
    private void drawBlade(Graphics2D g,double x,double y,double angle,int width,int height){AffineTransform old=g.getTransform();RenderingHints hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(x,y);g.rotate(angle+number("weapon.baseAngle",Math.PI));g.drawImage(sprite,-width/2,-height/2,width,height,null);}finally{g.setTransform(old);g.setRenderingHints(hints);}}
    private void cancelCloak(Wielder w,CombatContext c){Skill skill=skills.get(1);if(skill.phase()==Skill.Phase.ACTIVE){skill.cancelToCooldown();c.control().setOpacity(1,0);c.control().setUntargetable(false,0);c.control().setMovementSpeedMultiplier(1,0);}}

    private void drawUltimateEffects(Graphics2D g){for(SlashFx effect:slashEffects){BufferedImage image=ultimateSlashes[effect.variant];if(image==null)continue;AffineTransform old=g.getTransform();var composite=g.getComposite();RenderingHints hints=g.getRenderingHints();try{g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)Math.max(0,Math.min(1,effect.life/effect.maxLife))));g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(effect.x,effect.y);g.rotate(effect.angle);int width=(int)number("ultimate.effect.width",64),height=(int)number("ultimate.effect.height",160);g.drawImage(image,-width/2,-height/2,width,height,null);}finally{g.setTransform(old);g.setComposite(composite);g.setRenderingHints(hints);}}}
    private static final class SlashFx{final double x,y,angle,maxLife;double life;final int variant;SlashFx(double x,double y,double angle,int variant,double life){this.x=x;this.y=y;this.angle=angle;this.variant=variant;this.life=life;maxLife=life;}}

    private final class QuickSlash extends Skill{
        QuickSlash(){super("Chém nhanh",number("attack.windup",.025),number("attack.active",.07),number("attack.recovery",.065),number("attack.cooldown",.12),0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){cancelCloak(w,c);alternateHand=!alternateHand;slashTime=number("attack.animationSeconds",.16);energy=Math.min(maxEnergy(),energy+scaleEnergyGain(maxEnergy()*number("attack.energyGainPercent",.06)));double a=angle(w),damage=number("attack.damage",8);boolean critical=nextAttackCritical;if(critical){damage*=number("skill.criticalMultiplier",2);nextAttackCritical=false;}SectorHitbox hitbox=new SectorHitbox(w.x()+14,w.y()+14,number("attack.range",46),a,Math.toRadians(number("attack.arcDegrees",60)));c.hit(hitbox,new DamageInfo(damage,name()+(critical?" CRIT":""),DamageInfo.DamageType.PHYSICAL));c.burstPalette(w.x()+14+Math.cos(a)*36,w.y()+14+Math.sin(a)*36,critical?16:11,new Color(245,99,255),new Color(125,85,255),new Color(110,255,228),new Color(255,171,117),Color.WHITE);}
    }
    private final class Cloak extends Skill{
        private double particleTimer; private int particleIndex;
        Cloak(){super("Tàng ảnh",.12,number("skill.duration",4),.15,number("skill.cooldown",8),maxEnergy()*number("skill.energyCostPercent",.25));}
        @Override protected void onActiveStart(Wielder w,CombatContext c){nextAttackCritical=true;c.control().setOpacity(number("skill.opacity",.38),number("skill.duration",4));c.control().setUntargetable(true,number("skill.duration",4));c.control().setMovementSpeedMultiplier(number("skill.moveSpeedMultiplier",2),number("skill.duration",4));}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){particleTimer-=dt;while(particleTimer<=0){double a=particleIndex++*.83,x=w.x()+14+Math.cos(a)*20,y=w.y()+14+Math.sin(a)*22;c.burstPalette(x,y,3,new Color(178,81,255),new Color(108,228,255),new Color(255,99,205));particleTimer+=.09;}}
        @Override protected void onRecoveryStart(Wielder w,CombatContext c){c.control().setOpacity(1,0);c.control().setUntargetable(false,0);c.control().setMovementSpeedMultiplier(1,0);}
    }
    private final class ShadowDance extends Skill{
        private double centerX,centerY,startX,startY,elapsed;
        private CombatTarget activeTarget;
        ShadowDance(){super("Bão song nhận",.18,number("ultimate.duration",10),.22,number("ultimate.cooldown",8),maxEnergy());}
        @Override protected void onActiveStart(Wielder w,CombatContext c){activeTarget=c.target();if(activeTarget==null)activeTarget=nearestTarget(c,w.x()+14,w.y()+14);double px=w.x()+14,py=w.y()+14,dx=w.aimX()-px,dy=w.aimY()-py,distance=Math.hypot(dx,dy),range=number("ultimate.range",180);if(activeTarget!=null){dx=activeTarget.x()-px;dy=activeTarget.y()-py;distance=Math.hypot(dx,dy);}if(distance>range){dx=dx/distance*range;dy=dy/distance*range;}centerX=activeTarget==null?px+dx:activeTarget.x();centerY=activeTarget==null?py+dy:activeTarget.y();startX=w.x();startY=w.y();elapsed=0;slashEffects.clear();c.control().setCameraZoom(1.12,number("ultimate.duration",5)+.35);c.control().focusCameraAt(centerX,centerY);c.control().lockMovement(number("ultimate.duration",10)+number("ultimate.recovery",.22));c.control().setOpacity(number("ultimate.opacity",.22),number("ultimate.duration",10)+.3);c.control().setUntargetable(true,number("ultimate.duration",10)+.3);c.burstPalette(centerX,centerY,24,new Color(128,77,255),new Color(245,77,232),new Color(86,241,255));}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){elapsed+=dt;if(activeTarget==null||!activeTarget.isAlive()){activeTarget=nearestTarget(c,centerX,centerY);if(activeTarget==null)return;}centerX=activeTarget.x();centerY=activeTarget.y();c.control().focusCameraAt(centerX,centerY);double dashTime=number("ultimate.dashSeconds",.24),radius=number("ultimate.radius",54),progress=Math.min(1,(elapsed%dashTime)/dashTime),ease=progress*progress*(3-2*progress);int pass=(int)(elapsed/dashTime);double direction=pass*Math.PI/4.0,travel=(ease*2-1)*radius,dx=Math.cos(direction)*travel,dy=Math.sin(direction)*travel;c.control().teleport(centerX+dx-14,centerY+dy-14);c.burstPalette(centerX+dx,centerY+dy,3,new Color(109,63,206),new Color(243,76,234),new Color(102,234,255));if(progress<dt/dashTime){slashEffects.add(new SlashFx(centerX,centerY,direction-Math.PI/2,pass%ultimateSlashes.length,number("ultimate.effect.life",.2)));c.hit(new CircleHitbox(centerX,centerY,radius),new DamageInfo(number("ultimate.damagePerPass",8),name(),DamageInfo.DamageType.PHYSICAL));c.burstPalette(centerX,centerY,14,new Color(109,63,206),new Color(243,76,234),new Color(102,234,255),new Color(255,175,103));}}
        private CombatTarget nearestTarget(CombatContext c,double x,double y){CombatTarget nearest=null;double distance=Double.POSITIVE_INFINITY;for(CombatTarget candidate:c.targets())if(candidate!=null&&candidate.isAlive()){double d=Math.hypot(candidate.x()-x,candidate.y()-y);if(d<distance){distance=d;nearest=candidate;}}return nearest;}
        @Override protected void onRecoveryStart(Wielder w,CombatContext c){c.control().teleport(startX,startY);c.control().setOpacity(1,0);c.control().setUntargetable(false,0);c.control().unlockMovement();c.control().unlockCamera();c.control().setCameraZoom(1,.35);}
        void drawCircle(Graphics2D g){if(phase()==Skill.Phase.ACTIVE||phase()==Skill.Phase.WINDUP){int r=(int)number("ultimate.radius",54);g.setColor(new Color(180,72,255,65));g.fillOval((int)centerX-r,(int)centerY-r,2*r,2*r);g.setColor(new Color(128,238,255,220));g.setStroke(new BasicStroke(2));g.drawOval((int)centerX-r,(int)centerY-r,2*r,2*r);}}
    }
}
