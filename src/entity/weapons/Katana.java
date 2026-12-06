package entity.weapons;

import Main.GamePanel;
import entity.combat.CircleHitbox;
import entity.combat.CombatContext;
import entity.combat.DamageInfo;
import entity.combat.Hitbox;
import entity.combat.ObbHitbox;
import entity.combat.SectorHitbox;
import entity.combat.StatusEffect;
import entity.combat.CombatTarget;
import entity.combat.Wielder;
import entity.skill.Skill;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;
import java.awt.BasicStroke;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** Draw-and-sheathe katana with a three-hit 140-degree combo. */
public final class Katana extends Weapon {
    private static final double ULTIMATE_TARGET_RANGE=960;
    private static final double ULTIMATE_COOLDOWN=8.0;
    private static final double ULTIMATE_LOCK_ON_SECONDS=.14;
    private static final double ULTIMATE_MAX_DURATION=4.0;
    private static final double ULTIMATE_DASH_SPEED=2300;
    private static final double ULTIMATE_DASH_MAX_SECONDS=.32;
    private static final double ULTIMATE_STOP_DISTANCE=22;
    private static final double ULTIMATE_COLLISION_STEP=4;
    private static final double ULTIMATE_WORLD_MARGIN=32;
    private static final double ULTIMATE_BARRAGE_FIRST_INTERVAL=.06;
    private static final double ULTIMATE_BARRAGE_LAST_INTERVAL=.025;
    private static final double ULTIMATE_BARRAGE_DAMAGE=7;
    private static final double ULTIMATE_SLASH_LIFE=.15;
    private static final double ULTIMATE_SLOW_SECONDS=.70;
    private static final double ULTIMATE_SLOW_FACTOR=.25;
    private static final double ULTIMATE_SHEATHE_SECONDS=.16;
    private static final double ULTIMATE_FINISHER_DAMAGE_AT=.24;
    private static final double ULTIMATE_FLASH_START=.19;
    private static final double ULTIMATE_FLASH_SECONDS=.06;
    private static final double ULTIMATE_FINISHER_DURATION=.58;
    private static final double ULTIMATE_FINISHER_DAMAGE=100;
    private static final double ULTIMATE_AOE_RADIUS=70;
    private static final double ULTIMATE_AOE_DAMAGE=36;
    private static final double ULTIMATE_RETARGET_RANGE=420;
    private static final double ULTIMATE_FINISHER_HITBOX_LENGTH=1400;
    private static final double ULTIMATE_FINISHER_HITBOX_WIDTH=70;
    private static final double ULTIMATE_FINISHER_SLASH_SCALE=1.75;
    private static final double ULTIMATE_FINISHER_SLASH_WIDTH_SCALE=8.0/3.0;
    private static final double ULTIMATE_FINISHER_SHAKE=8;
    private static final int ULTIMATE_BARRAGE_SLASHES=20;
    private final Properties data=loadData();
    private final BufferedImage source=loadImage();
    private final BufferedImage slashFx=loadSlash("effect.slash");
    private final BufferedImage reverseSlashFx=loadSlash("effect.reverseSlash");
    private final BufferedImage horizontalSlashFx=loadSlash("effect.horizontalSlash");
    private final BufferedImage whirlwindSlashFx=loadSlash("effect.whirlwindSlash");
    private final BufferedImage markFx=loadSlash("effect.mark");
    private final BufferedImage markCutFx=loadSlash("effect.markCut");
    private final BufferedImage pipFx=loadSlash("effect.pip");
    private final BufferedImage chargeSparkleFx=loadSlash("effect.chargeSparkle");
    private final List<BufferedImage> ultimateSlashFrames=loadUltimateSlashFrames();
    private final BufferedImage ultimateBarrageSlash=loadSlash("effect.ultimateBarrage");
    private final BufferedImage ultimateFinisherSlash=loadUltimateFinisherSlash();
    private final List<BurstFrame> ultimateBurstFrames=loadBurstFrames();
    private final BufferedImage blade=source==null?null:cropRow(0,250);
    private final BufferedImage guard=extractGuard(blade);
    private final BufferedImage bladeBody=removeGuard(blade);
    private final BufferedImage sheath=source==null?null:cropRow(255,165);
    private final BufferedImage assembled=source==null?null:cropRow(430,270);
    private final Combo combo=new Combo();
    private final DashComboSkill q=new DashComboSkill();
    private final Skill ultimate=new EmptySkill("Iaido Mastery",0);
    private final List<Skill> skills=List.of(combo,q,ultimate);
    private final Set<CombatTarget> dashHitTargets=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<CombatTarget> qSpinHitTargets=Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean qSpinActive;
    private double qSpinElapsed;
    private int qCharges=3;
    private double qChargeTimer=0;
    private final ObbHitbox bladeHitbox=new ObbHitbox(0,0,0,0,0);
    private Hitbox activeAttackHitbox;
    private static final class KatanaMark{int hitCount;double hitResetTimer;boolean hasMark;double markTimer;}
    private final Map<CombatTarget,KatanaMark> marks=new IdentityHashMap<>();
    private static final class DetonationSequence{CombatTarget target;double x,y;int cutsDone;double nextCutTimer;double damagePerCut;double cutInterval;}
    private final List<DetonationSequence> activeDetonations=new ArrayList<>();
    private static final class MarkCutVisual{final double x,y,angle;double life,maxLife;MarkCutVisual(double x,double y,double angle,double duration){this.x=x;this.y=y;this.angle=angle;this.life=duration;this.maxLife=duration;}}
    private final List<MarkCutVisual> activeCutVisuals=new ArrayList<>();
    private boolean basicAttackHeld;
    private boolean isCharging;
    private double holdTimer;
    private double chargeVisualTimer;
    private boolean pendingAttackCast;
    private boolean strongSlashActive;
    private double strongSlashVisible;
    private double strongSlashAngle;
    private Wielder lastWielder;
    private static final class UltiCutLine{CombatTarget target;double relX,relY;double angle;double length;double appearDelay;boolean appeared;boolean isMain;}
    private final List<UltiCutLine> ultiLines=new ArrayList<>();
    private final Set<CombatTarget> comboHitTargets=Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Afterimage> afterimages=new ArrayList<>();
    private final List<UltimateSlash> ultimateSlashes=new ArrayList<>();
    private final Set<CombatTarget> defeatedUltimateTargets=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<CombatTarget> rootedUltimateTargets=Collections.newSetFromMap(new IdentityHashMap<>());
    private double energy,bladeVisible,slashAngle,attackAnimationTime,sheathFlashTime;
    private double pendingDashAngle,dashAngle,dashElapsed,dashTravelled,qAnimationTime;
    private double ultimateTimer,ultimateTargetX,ultimateTargetY,ultimateAngle,ultimateDashTravelled,nextUltimateAfterimageDistance;
    private int hitIndex;
    private boolean attackAnimationActive,dashActive,dashStopped,dashFinished,qAnimationActive;
    private boolean comboHit1Done,comboHit2Done,comboHit3Done;
    private double dashStartX,dashStartY;
    private double ultStartX,ultStartY;
    private final List<CombatTarget> ultChainTargets=new ArrayList<>();
    private int ultChainIndex;
    private double ultChainTimer;
    private UltimatePhase ultimatePhase=UltimatePhase.END;
    private CombatContext currentCombatContext;
    private CombatTarget ultimateTarget;
    private boolean ultHasBoss;
    private CombatTarget ultBossTarget;
    private double ultBossTargetX,ultBossTargetY;
    private long ultimateTargetLife;
    private int ultimateSlashCount;
    private boolean finisherDamageDone,ultimateDashBlocked;
    private double burstElapsed,burstStartTimer,ultimateBurstTailRemaining;
    private boolean ultimateBurstStarted,ultimateBurstDamageDone;

    @Override public String name(){return data.getProperty("weapon.name","Sakura Katana");}
    @Override public BufferedImage icon(){return blade;}
    @Override public List<Skill> skills(){return skills;}
    @Override public double energy(){return energy;}
    @Override public double maxEnergy(){return n("ultimate.energy.max",100);}
    @Override public void debugFillEnergy(){energy=maxEnergy();ultimatePhase=UltimatePhase.END;}
    @Override public boolean canSwitchWeapon(){
        if(ultimatePhase!=UltimatePhase.END){
            endUltimate(currentCombatContext);
        }
        return !dashActive;
    }
    @Override public void setBasicAttackHeld(boolean held){
        basicAttackHeld=held;
        if(held){
            if(dashActive&&!qSpinActive&&currentCombatContext!=null&&lastWielder!=null){
                triggerSpinSlash(lastWielder,currentCombatContext);
            }
        }else{
            if(isCharging){
                isCharging=false;
                pendingAttackCast=false;
                if(currentCombatContext!=null&&lastWielder!=null){
                    releaseStrongSlash(lastWielder,currentCombatContext);
                }
            }else if(pendingAttackCast){
                pendingAttackCast=false;
                startCombo();
            }
        }
    }
    private void startCombo(){
        if(!combo.ready()||!combo.activate())return;
        attackAnimationActive=true;
        attackAnimationTime=0;
        comboHit1Done=false;
        comboHit2Done=false;
        comboHit3Done=false;
    }
    @Override public boolean cast(int slot,Wielder w){
        if(slot<0||slot>=skills.size()||ultimatePhase!=UltimatePhase.END)return false;
        if(slot==1)return castDash(w);
        if(slot==2){
            if(currentCombatContext==null)return false;
            if(energy<maxEnergy())return false;
            if(ultimate.phase()==Skill.Phase.COOLDOWN&&ultimate.cooldownRemaining()<=0)ultimate.update(0,w,currentCombatContext);
            return startUltimate(w,currentCombatContext);
        }
        if(slot==0){
            if(dashActive){
                if(!qSpinActive){
                    triggerSpinSlash(w,currentCombatContext);
                }
                return true;
            }
            if(!combo.ready()||attackAnimationActive||strongSlashVisible>0||qSpinActive)return false;
            if(pendingAttackCast||isCharging)return true;
            lastWielder=w;
            if(!basicAttackHeld){
                startCombo();
            }else{
                pendingAttackCast=true;
                holdTimer=0;
                isCharging=false;
            }
            return true;
        }
        return false;
    }
    private boolean castDash(Wielder w){
        if(qCharges<=0||dashActive)return false;
        if(attackAnimationActive){
            attackAnimationActive=false;
            attackAnimationTime=0;
            bladeVisible=0;
        }
        if(isCharging||pendingAttackCast){
            isCharging=false;
            pendingAttackCast=false;
            holdTimer=0;
        }
        pendingDashAngle=aim(w);
        q.beginCooldown(0);
        if(!q.activate())return false;
        qCharges--;
        return true;
    }
    @Override public void update(double dt,Wielder w,CombatContext c){
        currentCombatContext=c;
        lastWielder=w;
        for(Skill s:skills)s.update(dt,w,c);
        if(sheathFlashTime>0)sheathFlashTime=Math.max(0,sheathFlashTime-dt);

        int maxQCharges=(int)n("qMaxCharges",3);
        double chargeCd=n("qChargeCooldown",1.0)*q.itemCooldownScale();
        if(qCharges<maxQCharges){
            qChargeTimer+=dt;
            if(qChargeTimer>=chargeCd){
                qCharges++;
                qChargeTimer=0;
                if(!dashActive&&q.cooldownRemaining()>0){
                    q.beginCooldown(0);
                }
            }
        }else{
            qChargeTimer=0;
        }
        if(!dashActive){
            if(qCharges>0){
                if(q.phase()==Skill.Phase.COOLDOWN&&q.cooldownRemaining()>0){
                    q.beginCooldown(0);
                }
            }else{
                q.beginCooldown(Math.max(0.001,(chargeCd-qChargeTimer)/Math.max(0.1,q.itemCooldownScale())));
            }
        }

        if(dashActive&&basicAttackHeld&&!qSpinActive){
            triggerSpinSlash(w,c);
        }
        if(qSpinActive){
            double spinTime=n("qSpinTime",0.25);
            qSpinElapsed+=dt;
            checkSpinHit(w,c);
            if(qSpinElapsed>=spinTime){
                qSpinActive=false;
            }
        }

        if(pendingAttackCast){
            if(basicAttackHeld){
                holdTimer+=dt;
                if(holdTimer>=n("holdThreshold",0.35)){
                    pendingAttackCast=false;
                    isCharging=true;
                    chargeVisualTimer=0;
                }
            }else{
                pendingAttackCast=false;
                startCombo();
            }
        }
        if(isCharging){
            if(!basicAttackHeld){
                isCharging=false;
                pendingAttackCast=false;
                releaseStrongSlash(w,c);
            }else{
                chargeVisualTimer+=dt;
                if(c.control()!=null)c.control().setMovementSpeedMultiplier(n("chargeMoveSpeedMultiplier",0.5),dt+.05);
            }
        }
        if(strongSlashVisible>0){
            strongSlashVisible=Math.max(0,strongSlashVisible-dt);
            if(strongSlashVisible==0)strongSlashActive=false;
        }

        // Marks decay & reset
        for(var it=marks.entrySet().iterator();it.hasNext();){
            var entry=it.next();
            CombatTarget t=entry.getKey();
            KatanaMark m=entry.getValue();
            if(!t.isAlive()){
                it.remove();
                continue;
            }
            if(m.hasMark){
                m.markTimer-=dt;
                if(m.markTimer<=0){
                    m.hasMark=false;
                    t.removeStatus(StatusEffect.Type.MARK);
                }
            }else if(m.hitCount>0){
                m.hitResetTimer-=dt;
                if(m.hitResetTimer<=0){
                    m.hitCount=0;
                }
            }
            if(!m.hasMark&&m.hitCount==0){
                it.remove();
            }
        }

        // Detonations update
        int maxCuts=(int)n("markDetonateCuts",6);
        for(int i=activeDetonations.size()-1;i>=0;i--){
            DetonationSequence seq=activeDetonations.get(i);
            seq.nextCutTimer-=dt;
            if(seq.target.isAlive()){
                seq.x=seq.target.x();
                seq.y=seq.target.y();
            }
            double interval=seq.cutInterval>0?seq.cutInterval:n("markCutInterval",0.040);
            double cutDmg=seq.damagePerCut>0?seq.damagePerCut:n("markCutDamage",9.0);
            while(seq.nextCutTimer<=0&&seq.cutsDone<maxCuts){
                seq.cutsDone++;
                seq.nextCutTimer+=interval;
                if(seq.target.isAlive()){
                    double rad=seq.target.radius();
                    double offsetX=(ThreadLocalRandom.current().nextDouble()-0.5)*rad*1.0;
                    double offsetY=(ThreadLocalRandom.current().nextDouble()-0.5)*rad*1.0;
                    double cutX=seq.x+offsetX;
                    double cutY=seq.y+offsetY;
                    c.hitSakura(seq.target,new DamageInfo(cutDmg,name()+" · Dimensional Cut",DamageInfo.DamageType.PHYSICAL));
                    c.shakeScreen(0.05,0.05);
                    c.burstPalette(cutX,cutY,6,Color.WHITE,new Color(255,100,150),new Color(255,220,240));
                    boolean inView=(cutX>=c.cameraX()-100&&cutX<=c.cameraX()+GamePanel.GAME_WIDTH+100
                                 &&cutY>=c.cameraY()-100&&cutY<=c.cameraY()+GamePanel.GAME_HEIGHT+100);
                    if(inView){
                        double cutAngle=ThreadLocalRandom.current().nextDouble(-Math.PI,Math.PI);
                        double cutLife=n("markCutLife",0.35);
                        activeCutVisuals.add(new MarkCutVisual(cutX,cutY,cutAngle,cutLife));
                    }
                }
            }
            if(seq.cutsDone>=maxCuts||!seq.target.isAlive()){
                activeDetonations.remove(i);
            }
        }

        // Cut visuals decay
        for(int i=activeCutVisuals.size()-1;i>=0;i--){
            MarkCutVisual v=activeCutVisuals.get(i);
            v.life-=dt;
            if(v.life<=0)activeCutVisuals.remove(i);
        }

        if(attackAnimationActive){
            attackAnimationTime+=dt*combo.actionSpeedScale();
            double w1=n("combo.rhythm1.windup",.08),a1=n("combo.rhythm1.active",.10),r1=n("combo.rhythm1.recovery",.08);
            double w2=n("combo.rhythm2.windup",.04),a2=n("combo.rhythm2.active",.12),r2=n("combo.rhythm2.recovery",.10);
            double s3=n("combo.rhythm3.sheathe",.28),r3=n("combo.rhythm3.recovery",.16);
            double t1=w1;
            double t2=w1+a1+r1+w2;
            double t3=t2+a2+r2+s3;
            double total=t3+r3;
            if(!comboHit1Done&&attackAnimationTime>=t1){comboHit1Done=true;strike(w,c,1);}
            if(!comboHit2Done&&attackAnimationTime>=t2){comboHit2Done=true;strike(w,c,2);}
            if(!comboHit3Done&&attackAnimationTime>=t3){comboHit3Done=true;strike(w,c,3);}
            if(attackAnimationTime>=total){attackAnimationActive=false;attackAnimationTime=total;}
        }
        if(qAnimationActive){
            qAnimationTime+=dt;
            double dashDuration=n("qDashDuration",n("skill.dashDuration",.18));
            double postLock=n("qPostDashLock",.04);
            if(qAnimationTime>=dashDuration+postLock&&!qSpinActive)qAnimationActive=false;
        }
        updateUltimate(dt,w,c);
        for(int i=afterimages.size()-1;i>=0;i--){
            Afterimage image=afterimages.get(i);
            image.life-=dt;
            if(image.life<=0)afterimages.remove(i);
        }
        for(int i=ultimateSlashes.size()-1;i>=0;i--){
            UltimateSlash slash=ultimateSlashes.get(i);
            slash.life-=dt;
            if(slash.life<=0)ultimateSlashes.remove(i);
        }
        bladeVisible=Math.max(0,bladeVisible-dt);
    }
    @Override public void drawUnder(Graphics2D g,Wielder w,CombatContext c){for(Afterimage image:afterimages){float fade=(float)Math.max(0,image.life/n("skill.afterimageLife",.18)),alpha=Math.min(1,.78f*fade);AffineTransform oldTransform=g.getTransform();var oldComposite=g.getComposite();try{g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,alpha));g.translate(image.x,image.y);g.rotate(image.angle);drawDashAfterimage(g,fade);}finally{g.setTransform(oldTransform);g.setComposite(oldComposite);}}}
    private void drawDashAfterimage(Graphics2D g,float fade){double length=n("skill.afterimageLength",76),halfWidth=n("skill.afterimageWidth",13);Path2D.Double outer=new Path2D.Double();outer.moveTo(length*.52,0);outer.curveTo(length*.32,-halfWidth*.18,-length*.03,-halfWidth*1.08,-length*.38,-halfWidth*.72);outer.lineTo(-length*.14,-halfWidth*.18);outer.lineTo(-length*.60,-halfWidth*.44);outer.lineTo(-length*.20,0);outer.lineTo(-length*.60,halfWidth*.44);outer.lineTo(-length*.14,halfWidth*.18);outer.lineTo(-length*.38,halfWidth*.72);outer.curveTo(-length*.03,halfWidth*1.08,length*.32,halfWidth*.18,length*.52,0);outer.closePath();g.setColor(new Color(176,22,59,(int)(190*fade)));g.fill(outer);Path2D.Double core=new Path2D.Double();core.moveTo(length*.43,0);core.curveTo(length*.17,-halfWidth*.12,-length*.05,-halfWidth*.46,-length*.42,-halfWidth*.24);core.lineTo(-length*.08,0);core.lineTo(-length*.42,halfWidth*.24);core.curveTo(-length*.05,halfWidth*.46,length*.17,halfWidth*.12,length*.43,0);core.closePath();g.setColor(new Color(255,67,117,(int)(205*fade)));g.fill(core);Path2D.Double shine=new Path2D.Double();shine.moveTo(length*.34,0);shine.curveTo(length*.10,-halfWidth*.07,-length*.12,-halfWidth*.16,-length*.36,-halfWidth*.06);shine.lineTo(length*.22,0);shine.lineTo(-length*.36,halfWidth*.06);shine.curveTo(-length*.12,halfWidth*.16,length*.10,halfWidth*.07,length*.34,0);shine.closePath();g.setColor(new Color(255,218,231,(int)(220*fade)));g.fill(shine);g.setStroke(new BasicStroke((float)Math.max(1,halfWidth*.12),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.setColor(new Color(255,143,178,(int)(175*fade)));g.draw(new Line2D.Double(-length*.58,-halfWidth*.78,length*.12,-halfWidth*.33));g.draw(new Line2D.Double(-length*.52,halfWidth*.82,length*.06,halfWidth*.30));drawPetal(g,-length*.10,-halfWidth*.80,halfWidth*.34,fade);drawPetal(g,length*.16,halfWidth*.76,halfWidth*.28,fade);drawPetal(g,length*.29,-halfWidth*.48,halfWidth*.20,fade);}
    private void drawPetal(Graphics2D g,double x,double y,double size,float fade){Path2D.Double petal=new Path2D.Double();petal.moveTo(x,y-size);petal.quadTo(x+size*.88,y-size*.45,x+size,y);petal.quadTo(x+size*.45,y+size*.78,x,y+size);petal.quadTo(x-size*.82,y+size*.42,x,y-size);petal.closePath();g.setColor(new Color(255,226,235,(int)(220*fade)));g.fill(petal);g.setColor(new Color(207,38,82,(int)(220*fade)));g.draw(petal);}
    @Override public void draw(Graphics2D g,Wielder w,CombatContext c){
        double x=w.x()+14,y=w.y()+14,a=weaponAngle(w),pivotX=x+Math.cos(a)*n("weapon.pivotForwardOffset",5),pivotY=y+n("weapon.pivotDownOffset",9);
        double length=n("weapon.bladeLength",126),sheathLength=n("weapon.sheathedLength",104),thickness=n("weapon.bladeThickness",20);
        double turnProgress=bladeTurnProgressForDraw();
        drawPivotSprite(g,sheath,pivotX,pivotY,a,sheathLength,n("weapon.sheathThickness",24),n("weapon.sheathPivotX",.90));
        drawPivotSprite(g,bladeBody,pivotX,pivotY,a+Math.PI*turnProgress+bladeExtraAngle(),length,thickness,n("weapon.bladePivotX",.73));
        drawSlash(g,pivotX,pivotY);
        drawStrongSlash(g,pivotX,pivotY);
        drawWhirlwind(g,pivotX,pivotY);
        drawCutVisuals(g);
        drawUltimateSlashes(g);
        if(c!=null&&c.drawHitboxes()){
            if(activeAttackHitbox!=null&&(bladeVisible>0||strongSlashVisible>0||qSpinActive))activeAttackHitbox.draw(g);
            else bladeHitbox.draw(g);
        }
    }
    @Override public void drawTop(Graphics2D g,Wielder w,CombatContext c){
        double x=w.x()+14,y=w.y()+14,a=weaponAngle(w),pivotX=x+Math.cos(a)*n("weapon.pivotForwardOffset",5),pivotY=y+n("weapon.pivotDownOffset",9);
        drawGuard(g,pivotX,pivotY,a,n("weapon.bladeLength",126),n("weapon.bladeThickness",20));
        drawChargeVisuals(g,pivotX,pivotY);
        drawMarksAndPips(g);
        drawQCharges(g,w);
        drawMonochromeAndVignette(g,c);
        if(sheathFlashTime>0){
            double fade=sheathFlashTime/n("combo.sheathFlashDuration",0.18);
            var composite=g.getComposite();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)Math.min(1,fade)));
                int size=(int)Math.round(22*fade);
                g.setColor(Color.WHITE);
                g.drawLine((int)pivotX-size,(int)pivotY,(int)pivotX+size,(int)pivotY);
                g.drawLine((int)pivotX,(int)pivotY-size,(int)pivotX,(int)pivotY+size);
                g.setColor(new Color(255,140,180,(int)(220*fade)));
                g.fillOval((int)pivotX-4,(int)pivotY-4,8,8);
            }finally{
                g.setComposite(composite);
            }
        }
        if((ultimatePhase==UltimatePhase.BOSS_SLASH || (ultimatePhase==UltimatePhase.FADE_OUT && ultHasBoss && ultimateTimer<0.12)) && c!=null){
            double dur=n("ultBossSlashDuration",0.20);
            double flashP=ultimatePhase==UltimatePhase.BOSS_SLASH ? Math.max(0,1.0-(ultimateTimer/Math.max(0.001,dur))) : Math.max(0,1.0-(ultimateTimer/0.12))*0.45;
            if(flashP>0){
                var composite=g.getComposite();
                try{
                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)Math.min(1.0,0.95*flashP)));
                    g.setColor(Color.WHITE);
                    g.fillRect((int)c.cameraX(),(int)c.cameraY(),GamePanel.GAME_WIDTH+1,GamePanel.GAME_HEIGHT+1);
                }finally{
                    g.setComposite(composite);
                }
            }
        }
    }
    private void drawUltimateSlashes(Graphics2D g){for(UltimateSlash slash:ultimateSlashes){double fadeDuration=n("ultimate.finisherSlashFadeDuration",.35),alpha=slash.finisher?Math.min(1,slash.life/Math.max(.001,fadeDuration)):Math.max(0,slash.life/Math.max(.001,slash.duration));BufferedImage sprite=slash.finisher&&ultimateFinisherSlash!=null?ultimateFinisherSlash:!slash.finisher&&ultimateBarrageSlash!=null?ultimateBarrageSlash:ultimateSlashFrames.isEmpty()?null:ultimateSlashFrames.get(Math.min(slash.frame,ultimateSlashFrames.size()-1));if(sprite!=null){AffineTransform old=g.getTransform();var composite=g.getComposite();RenderingHints hints=g.getRenderingHints();try{g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)alpha));g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(slash.x,slash.y);g.rotate(slash.angle);double scale=slash.finisher?n("ultimate.finisherSlashScale",ULTIMATE_FINISHER_SLASH_SCALE):n("ultimate.barrageSlashScale",1.12);int width=(int)(n(slash.finisher?"ultimate.finisherSlashWidth":"ultimate.slashWidth",slash.finisher?320:235)*scale*(slash.finisher?n("ultimate.finisherSlashWidthScale",ULTIMATE_FINISHER_SLASH_WIDTH_SCALE):1.0)),height=(int)(n(slash.finisher?"ultimate.finisherSlashHeight":"ultimate.slashHeight",slash.finisher?74:44)*scale);g.drawImage(sprite,-width/2,-height/2,width,height,null);}finally{g.setTransform(old);g.setComposite(composite);g.setRenderingHints(hints);}}else{var old=g.getPaint();var stroke=g.getStroke();double scale=slash.finisher?n("ultimate.finisherSlashScale",ULTIMATE_FINISHER_SLASH_SCALE):1,widthScale=slash.finisher?n("ultimate.finisherSlashWidthScale",ULTIMATE_FINISHER_SLASH_WIDTH_SCALE):1,length=slash.finisher?n("ultimate.finisherSlashWidth",320)*scale*widthScale:180;g.setPaint(new GradientPaint((float)(slash.x-Math.cos(slash.angle)*length/2),(float)(slash.y-Math.sin(slash.angle)*length/2),new Color(255,70,110,0),(float)(slash.x+Math.cos(slash.angle)*length/2),(float)(slash.y+Math.sin(slash.angle)*length/2),new Color(255,235,240,(int)(220*alpha))));g.setStroke(new BasicStroke(slash.finisher?Math.max(3,(float)n("ultimate.finisherSlashHeight",74)*.12f*(float)scale):3,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(new Line2D.Double(slash.x-Math.cos(slash.angle)*length/2,slash.y-Math.sin(slash.angle)*length/2,slash.x+Math.cos(slash.angle)*length/2,slash.y+Math.sin(slash.angle)*length/2));g.setPaint(old);g.setStroke(stroke);}}}
    private double bladeTurnProgress(){if(!attackAnimationActive)return 0;double w1=n("combo.rhythm1.windup",.08),a1=n("combo.rhythm1.active",.10),r1=n("combo.rhythm1.recovery",.08);double w2=n("combo.rhythm2.windup",.04),a2=n("combo.rhythm2.active",.12),r2=n("combo.rhythm2.recovery",.10);double s3=n("combo.rhythm3.sheathe",.28);double t1End=w1+a1+r1;double t2End=t1End+w2+a2+r2;double t3End=t2End+s3;if(attackAnimationTime<w1)return easeOut(attackAnimationTime/Math.max(.001,w1));if(attackAnimationTime<t2End)return 1;if(attackAnimationTime<t3End){double p=(attackAnimationTime-t2End)/Math.max(.001,s3);return Math.max(0,1-easeIn(p));}return 0;}
    private double bladeExtraAngle(){
        if(qSpinActive){
            double spinProgress=Math.min(1.0,qSpinElapsed/Math.max(0.001,n("qSpinTime",0.25)));
            return spinProgress*Math.PI*2.0;
        }
        if(!attackAnimationActive)return 0;
        double w1=n("combo.rhythm1.windup",.08),a1=n("combo.rhythm1.active",.10),r1=n("combo.rhythm1.recovery",.08);
        double t1End=w1+a1+r1;
        double w2=n("combo.rhythm2.windup",.04),a2=n("combo.rhythm2.active",.12),r2=n("combo.rhythm2.recovery",.10);
        double t2End=t1End+w2+a2+r2;
        if(attackAnimationTime<t1End)return 0;
        if(attackAnimationTime<t2End){double p=(attackAnimationTime-t1End)/Math.max(.001,w2+a2+r2);return Math.sin(p*Math.PI)*Math.toRadians(40);}
        return 0;
    }
    private double weaponAngle(Wielder w){return ultimatePhase!=UltimatePhase.END?ultimateAngle:(qAnimationActive||qSpinActive)?dashAngle:aim(w);}
    private double bladeTurnProgressForDraw(){
        if(ultimatePhase==UltimatePhase.DARKEN)return 0;
        if(ultimatePhase==UltimatePhase.FLASH_CHAIN)return 1;
        if(ultimatePhase==UltimatePhase.DETONATE)return 0;
        if(ultimatePhase==UltimatePhase.BW_BUILDUP){
            double dur=n("ultBWDuration",0.50);
            return easeOut(ultimateTimer/Math.max(0.001,dur));
        }
        if(ultimatePhase==UltimatePhase.BOSS_SLASH)return 1;
        if(ultimatePhase==UltimatePhase.FADE_OUT){
            if(ultHasBoss){
                double dur=n("ultFadeOutDuration",0.35);
                return Math.max(0,1.0-easeIn(ultimateTimer/Math.max(0.001,dur)));
            }
            return 0;
        }
        if(qSpinActive)return 1;
        if(qAnimationActive)return qBladeTurnProgress();
        if(strongSlashVisible>0)return 1;
        if(isCharging||pendingAttackCast)return 0;
        return bladeTurnProgress();
    }
    private double qBladeTurnProgress(){double duration=n("qDashDuration",n("skill.dashDuration",.18)),lock=n("qPostDashLock",n("skill.postDashLock",.04));if(qAnimationTime<duration)return easeOut(qAnimationTime/Math.max(.001,duration));if(qAnimationTime<duration+lock)return 1-easeIn((qAnimationTime-duration)/Math.max(.001,lock));return 0;}
    private double easeOut(double t){t=Math.max(0,Math.min(1,t));return 1-(1-t)*(1-t);}
    private double easeIn(double t){t=Math.max(0,Math.min(1,t));return t*t;}
    private void drawPivotSprite(Graphics2D g,BufferedImage image,double pivotX,double pivotY,double angle,double length,double thickness,double pivotFraction){if(image==null)return;double scale=Math.min(length/image.getWidth(),thickness/image.getHeight());int drawWidth=(int)Math.round(image.getWidth()*scale),drawHeight=(int)Math.round(image.getHeight()*scale);AffineTransform old=g.getTransform();RenderingHints hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(pivotX,pivotY);g.rotate(angle);g.drawImage(image,(int)Math.round(-drawWidth*pivotFraction),(int)Math.round(-drawHeight*.5),drawWidth,drawHeight,null);}finally{g.setTransform(old);g.setRenderingHints(hints);}}
    private void drawGuard(Graphics2D g,double pivotX,double pivotY,double angle,double bladeLength,double bladeThickness){if(guard==null||blade==null)return;double scale=Math.min(bladeLength/blade.getWidth(),bladeThickness/blade.getHeight());int drawWidth=(int)Math.round(guard.getWidth()*scale),drawHeight=(int)Math.round(guard.getHeight()*scale);AffineTransform old=g.getTransform();RenderingHints hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(pivotX,pivotY);g.rotate(angle);g.drawImage(guard,-drawWidth/2,-drawHeight/2,drawWidth,drawHeight,null);}finally{g.setTransform(old);g.setRenderingHints(hints);}}
    private void drawSlash(Graphics2D g,double px,double py){
        if(bladeVisible<=0)return;
        double p=Math.max(0,Math.min(1,bladeVisible/n("attack.visualSeconds",.22)));
        double baseRadius=n("attack.slashRadius",110.0);
        double arcRad=Math.toRadians(n("attack.slashArcDegrees",70.0));
        BufferedImage fx=hitIndex==1?slashFx:hitIndex==2?(reverseSlashFx!=null?reverseSlashFx:slashFx):(horizontalSlashFx!=null?horizontalSlashFx:slashFx);
        if(fx!=null){
            double drawWidth,drawHeight,cx,cy;
            if(hitIndex<3){
                drawHeight=2.0*baseRadius*Math.sin(arcRad/2.0);
                drawWidth=drawHeight*((double)fx.getWidth()/Math.max(1,fx.getHeight()));
                cx=px+Math.cos(slashAngle)*(baseRadius-drawWidth/2.0);
                cy=py+Math.sin(slashAngle)*(baseRadius-drawWidth/2.0);
            }else{
                double reach=baseRadius*n("sheathHitRangeMultiplier",1.5);
                drawWidth=reach;
                drawHeight=n("sheathHitWidth",36.0);
                cx=px+Math.cos(slashAngle)*(reach/2.0);
                cy=py+Math.sin(slashAngle)*(reach/2.0);
            }
            AffineTransform old=g.getTransform();
            var composite=g.getComposite();
            RenderingHints hints=g.getRenderingHints();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)p));
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.translate(cx,cy);
                g.rotate(slashAngle);
                g.drawImage(fx,(int)Math.round(-drawWidth/2.0),(int)Math.round(-drawHeight/2.0),(int)Math.round(drawWidth),(int)Math.round(drawHeight),null);
            }finally{
                g.setTransform(old);
                g.setComposite(composite);
                g.setRenderingHints(hints);
            }
            return;
        }
        Color old=g.getColor();
        var oldStroke=g.getStroke();
        g.setColor(new Color(191,36,56,(int)(160*p)));
        g.setStroke(new BasicStroke(4));
        if(hitIndex<3){
            double d=baseRadius*2;
            g.draw(new Arc2D.Double(px-baseRadius,py-baseRadius,d,d,Math.toDegrees(-slashAngle-arcRad/2.0),Math.toDegrees(arcRad),Arc2D.OPEN));
        }else{
            double reach=baseRadius*n("sheathHitRangeMultiplier",1.5);
            g.drawLine((int)Math.round(px),(int)Math.round(py),(int)Math.round(px+Math.cos(slashAngle)*reach),(int)Math.round(py+Math.sin(slashAngle)*reach));
        }
        g.setColor(old);
        g.setStroke(oldStroke);
    }
    private void advanceDash(double dt, Wielder w, CombatContext c) {
        if (!dashActive) return;
        double duration = n("qDashDuration", n("skill.dashDuration", .18)), distance = n("qDashDistance", n("skill.dashDistance", 160));
        dashElapsed = Math.min(duration, dashElapsed + dt);
        double desiredTravel = distance * dashElapsed / Math.max(.001, duration);
        double dirX = Math.cos(dashAngle), dirY = Math.sin(dashAngle);
        while (!dashStopped && dashTravelled + 1e-6 < desiredTravel) {
            double step = Math.min(n("skill.collisionStep", 4), desiredTravel - dashTravelled);
            double oldX = w.x() + 14, oldY = w.y() + 14;
            double nextX = oldX + dirX * step, nextY = oldY + dirY * step;
            if (!c.canDash(nextX + 2, nextY + 2, 12)) {
                dashStopped = true;
                addAfterimage(oldX, oldY, dashAngle);
                break;
            }
            c.control().teleport(nextX - 14, nextY - 14);
            c.damageTerrain(new CircleHitbox(nextX, nextY, 18), n("skill.damage", 24));
            double movedX = w.x() + 14, movedY = w.y() + 14;
            checkDashHit(oldX, oldY, movedX, movedY, c);
            double moved = Math.hypot(movedX - oldX, movedY - oldY);
            dashTravelled += moved;
            if (moved < step - 1e-6) dashStopped = true;
            if (dashTravelled + 1e-6 >= nextAfterimageDistance) {
                addAfterimage(movedX, movedY, dashAngle);
                nextAfterimageDistance += n("skill.afterimageSpacing", 18);
            }
        }
        if (dashElapsed >= duration - 1e-6) finishDash(w, c);
    }
    private double nextAfterimageDistance;
    private void checkDashHit(double x1,double y1,double x2,double y2,CombatContext c){
        double dx=x2-x1,dy=y2-y1,length2=dx*dx+dy*dy;
        for(CombatTarget target:c.targets()){
            if(!target.isAlive()||dashHitTargets.contains(target))continue;
            double t=length2==0?0:((target.x()-x1)*dx+(target.y()-y1)*dy)/length2;
            t=Math.max(0,Math.min(1,t));
            double px=x1+t*dx,py=y1+t*dy,r=target.radius()+n("skill.hitRadius",14),ox=target.x()-px,oy=target.y()-py;
            if(ox*ox+oy*oy<=r*r){
                dashHitTargets.add(target);
                c.hitSakura(target,new DamageInfo(n("qPassDamage",n("skill.damage",24)),name()+" · Quick Draw",DamageInfo.DamageType.PHYSICAL));
                registerKatanaHit(target,c);
                energy=Math.min(maxEnergy(),energy+scaleEnergyGain(maxEnergy()*n("attack.energyGainPercent",.05)));
                c.burstPalette(target.x(),target.y(),12,new Color(255,91,136),new Color(255,205,154),new Color(255,248,222));
                c.hitStop(n("skill.hitStop",.05));
            }
        }
    }
    private void triggerSpinSlash(Wielder w,CombatContext c){
        if(qSpinActive)return;
        qSpinActive=true;
        qSpinElapsed=0;
        qSpinHitTargets.clear();
        double cx=w.x()+14,cy=w.y()+14;
        if(c!=null){
            c.burstPalette(cx,cy,14,new Color(255,120,160),Color.WHITE,new Color(255,200,220));
            c.shakeScreen(0.08,0.08);
        }
        addAfterimage(cx,cy,dashAngle);
        checkSpinHit(w,c);
    }
    private void checkSpinHit(Wielder w,CombatContext c){
        if(c==null)return;
        double cx=w.x()+14;
        double cy=w.y()+14;
        double radius=n("qSpinRadius",130.0);
        CircleHitbox spinCircle=new CircleHitbox(cx,cy,radius);
        activeAttackHitbox=spinCircle;

        for(CombatTarget target:c.targets()){
            if(target==null||!target.isAlive()||qSpinHitTargets.contains(target))continue;
            if(spinCircle.intersects(target.x(),target.y(),target.radius())){
                qSpinHitTargets.add(target);
                c.hitSakura(target,new DamageInfo(n("qSpinDamage",30.0),name()+" · Whirlwind",DamageInfo.DamageType.PHYSICAL));
                registerKatanaHit(target,c);
                energy=Math.min(maxEnergy(),energy+scaleEnergyGain(maxEnergy()*n("attack.energyGainPercent",.05)));
                c.burstPalette(target.x(),target.y(),12,new Color(255,120,160),Color.WHITE,new Color(255,200,220));
                c.shakeScreen(0.08,0.08);
            }
        }
    }
    private void drawWhirlwind(Graphics2D g,double pivotX,double pivotY){
        if(!qSpinActive)return;
        double spinTime=n("qSpinTime",0.25);
        double progress=Math.min(1.0,qSpinElapsed/Math.max(0.001,spinTime));
        double spinAngle=dashAngle+progress*Math.PI*2.0;
        float alpha=(float)Math.max(0,Math.min(1.0,1.0-progress*0.25));
        double size=n("qSpinVisualDiameter",260.0);
        if(whirlwindSlashFx!=null){
            AffineTransform old=g.getTransform();
            var comp=g.getComposite();
            RenderingHints hints=g.getRenderingHints();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,alpha));
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.translate(pivotX,pivotY);
                g.rotate(spinAngle);
                int isize=(int)Math.round(size);
                g.drawImage(whirlwindSlashFx,-isize/2,-isize/2,isize,isize,null);
            }finally{
                g.setTransform(old);
                g.setComposite(comp);
                g.setRenderingHints(hints);
            }
        }else{
            var oldColor=g.getColor();
            var oldStroke=g.getStroke();
            g.setColor(new Color(255,120,160,(int)(180*alpha)));
            g.setStroke(new BasicStroke(4));
            g.drawOval((int)(pivotX-size/2),(int)(pivotY-size/2),(int)size,(int)size);
            g.setColor(oldColor);
            g.setStroke(oldStroke);
        }
    }
    private void finishDash(Wielder w,CombatContext c){
        if(dashFinished)return;
        dashFinished=true;
        dashActive=false;
        ensureClearLanding(w,c);
        keepDashOutsideTarget(w,c);
        double cx=w.x()+14,cy=w.y()+14;
        addAfterimage(cx,cy,dashAngle);
        c.burstPalette(cx,cy,10,new Color(198,43,81),new Color(255,147,167),new Color(255,230,194));
        if(qCharges>0){
            q.beginCooldown(0);
        }else{
            double chargeCd=n("qChargeCooldown",1.0);
            q.beginCooldown(Math.max(0.001,chargeCd-qChargeTimer));
        }
    }
    private void ensureClearLanding(Wielder w,CombatContext c){
        double px=w.x()+14,py=w.y()+14;
        if(c.canStand(px+2,py+2,12))return;
        double dirX=Math.cos(dashAngle),dirY=Math.sin(dashAngle);
        for(double offset:new double[]{4,8,12,16,20,24,-4,-8,-12,-16,-20,-24}){
            double testX=px+dirX*offset;
            double testY=py+dirY*offset;
            if(c.canStand(testX+2,testY+2,12)){
                c.control().teleport(testX-14,testY-14);
                return;
            }
        }
    }
    private void keepDashOutsideTarget(Wielder w,CombatContext c){CombatTarget target=c.target();if(target==null)return;double cx=w.x()+14,cy=w.y()+14,clearance=target.radius()+n("skill.playerRadius",13)+1,dx=cx-target.x(),dy=cy-target.y();if(dx*dx+dy*dy>=clearance*clearance)return;double dirX=Math.cos(dashAngle),dirY=Math.sin(dashAngle),projection=(target.x()-(dashStartX+14))*dirX+(target.y()-(dashStartY+14))*dirY,travel=n("skill.dashDistance",156),margin=n("skill.worldMargin",14);double[] candidates={projection+clearance,Math.max(0,projection-clearance)};for(double candidate:candidates){if(candidate>travel+clearance)continue;double x=dashStartX+14+dirX*candidate,y=dashStartY+14+dirY*candidate;if(x>=margin&&x<=c.worldWidth()-margin&&y>=margin&&y<=c.worldHeight()-margin&&c.canStand(x+2,y+2,12)){c.control().teleport(x-14,y-14);return;}}}
    private void addAfterimage(double x,double y,double angle){afterimages.add(new Afterimage(x,y,angle,n("skill.afterimageLife",.18)));}
    private boolean isBoss(CombatTarget t){
        if(t==null||!t.isAlive())return false;
        if(t instanceof entity.Monster m)return m.isEncounterBoss();
        return t.crowdControlImmune();
    }
    private boolean startUltimate(Wielder w,CombatContext c){
        if(!ultimate.ready()||energy<maxEnergy())return false;
        boolean hasAliveTarget=false;
        CombatTarget bestBoss=null;
        double bestBossDist=Double.MAX_VALUE;
        double px=w.x()+14,py=w.y()+14;
        if(c!=null&&c.targets()!=null){
            for(CombatTarget t:c.targets()){
                if(t!=null&&t.isAlive()){
                    hasAliveTarget=true;
                    if(isBoss(t)){
                        double d=Math.hypot(t.x()-px,t.y()-py);
                        if(d<bestBossDist){
                            bestBossDist=d;
                            bestBoss=t;
                        }
                    }
                }
            }
        }
        if(!hasAliveTarget)return false;
        if(!ultimate.activate())return false;

        ultStartX=w.x();
        ultStartY=w.y();

        combo.cancelToCooldown();
        q.cancelToCooldown();
        attackAnimationActive=false;
        qAnimationActive=false;
        dashActive=false;
        bladeVisible=0;
        isCharging=false;
        pendingAttackCast=false;
        holdTimer=0;
        energy=0;
        rootedUltimateTargets.clear();
        ultimateSlashes.clear();
        ultChainTargets.clear();
        ultChainIndex=0;
        ultChainTimer=0;

        List<CombatTarget> initialPool=new ArrayList<>();
        if(c!=null&&c.targets()!=null){
            for(CombatTarget t:c.targets()){
                if(t!=null&&t.isAlive()){
                    initialPool.add(t);
                }
            }
        }
        if(bestBoss!=null&&bestBoss.isAlive()&&!initialPool.contains(bestBoss)){
            initialPool.add(bestBoss);
        }
        double cx=px,cy=py;
        while(!initialPool.isEmpty()){
            CombatTarget nearest=null;
            double nearestDistSq=Double.MAX_VALUE;
            for(CombatTarget t:initialPool){
                double dx=t.x()-cx;
                double dy=t.y()-cy;
                double d2=dx*dx+dy*dy;
                if(d2<nearestDistSq){
                    nearestDistSq=d2;
                    nearest=t;
                }
            }
            if(nearest!=null){
                ultChainTargets.add(nearest);
                cx=nearest.x();
                cy=nearest.y();
                initialPool.remove(nearest);
            }else{
                break;
            }
        }

        ultHasBoss=(bestBoss!=null);
        ultBossTarget=bestBoss;
        ultimateTarget=bestBoss;
        if(ultHasBoss){
            ultBossTargetX=ultBossTarget.x();
            ultBossTargetY=ultBossTarget.y();
            ultimateAngle=Math.atan2(ultBossTargetY-py,ultBossTargetX-px);
            lockUltimateTarget(ultBossTarget);
        }else{
            ultBossTargetX=px;
            ultBossTargetY=py;
            ultimateAngle=aim(w);
        }

        ultimateTimer=0;
        ultimatePhase=UltimatePhase.DARKEN;

        if(c!=null&&c.control()!=null){
            double totalDur=ultHasBoss?5.0:4.0;
            c.control().lockMovement(totalDur);
            c.control().grantInvulnerability(totalDur);
            c.control().setDamageReduction(1.0,totalDur);
            c.control().setUntargetable(true,totalDur);
        }
        if(c!=null){
            c.slowMotion(0.2,n("ultTimeScale",0.10));
        }
        return true;
    }
    @Override public void onPause(Wielder w,CombatContext c){
        c.slowMotion(0,1);
    }
    private void updateUltimate(double dt,Wielder w,CombatContext c){
        if(ultimatePhase==UltimatePhase.END)return;
        if(c!=null&&c.control()!=null){
            if(n("ultLockMovement",1.0)>0.5)c.control().lockMovement(dt+.05);
            if(n("ultInvulnerable",1.0)>0.5){
                c.control().grantInvulnerability(dt+.05);
                c.control().setDamageReduction(1.0,dt+.05);
                c.control().setUntargetable(true,dt+.05);
            }
        }
        if(c!=null){
            double timeScale=n("ultTimeScale",0.10);
            if(ultimatePhase==UltimatePhase.FADE_OUT){
                c.slowMotion(0.2,0.50);
            }else{
                c.slowMotion(0.2,timeScale);
            }
        }
        if(ultHasBoss&&(ultBossTarget==null||!ultBossTarget.isAlive())){
            if(ultimatePhase==UltimatePhase.BW_BUILDUP||ultimatePhase==UltimatePhase.BOSS_SLASH){
                ultimatePhase=UltimatePhase.FADE_OUT;
                ultimateTimer=0;
            }
        }
        switch(ultimatePhase){
            case DARKEN->updateDarken(dt,w,c);
            case FLASH_CHAIN->updateFlashChain(dt,w,c);
            case DETONATE->updateDetonate(dt,w,c);
            case BW_BUILDUP->updateBWBuildup(dt,w,c);
            case BOSS_SLASH->updateBossSlash(dt,w,c);
            case FADE_OUT->updateFadeOut(dt,w,c);
            case END->{}
        }
    }
    private void updateDarken(double dt,Wielder w,CombatContext c){
        ultimateTimer+=dt;
        double dur=n("ultDarkenDuration",0.10);
        if(ultimateTimer>=dur){
            beginFlashChain(w,c);
        }
    }
    private void beginFlashChain(Wielder w,CombatContext c){
        ultimatePhase=UltimatePhase.FLASH_CHAIN;
        ultimateTimer=0;
        ultChainTimer=0;
        ultChainIndex=0;

        ultChainTargets.removeIf(t->t==null||!t.isAlive());
        if(ultChainTargets.isEmpty()){
            executeReturnStep(w,c);
            return;
        }

        CombatTarget first=ultChainTargets.get(0);
        ultChainIndex=1;
        executeChainStep(first,w,c);
    }
    private void updateFlashChain(double dt,Wielder w,CombatContext c){
        ultimateTimer+=dt;
        ultChainTimer+=dt;
        double stepDur=n("ultChainStepDuration",0.08);
        while(ultChainTimer>=stepDur){
            ultChainTimer-=stepDur;
            if(ultChainIndex<ultChainTargets.size()){
                CombatTarget t=ultChainTargets.get(ultChainIndex);
                ultChainIndex++;
                executeChainStep(t,w,c);
            }else{
                executeReturnStep(w,c);
                break;
            }
        }
    }
    private void executeChainStep(CombatTarget t,Wielder w,CombatContext c){
        if(t==null||!t.isAlive())return;
        double px=w.x()+14,py=w.y()+14;
        double tx=t.x(),ty=t.y();
        double angle=Math.atan2(ty-py,tx-px);
        ultimateAngle=angle;
        slashAngle=angle;

        double passDist=35.0;
        double destX=tx+Math.cos(angle)*passDist;
        double destY=ty+Math.sin(angle)*passDist;
        if(c!=null){
            destX=Math.max(32,Math.min(c.worldWidth()-32,destX));
            destY=Math.max(32,Math.min(c.worldHeight()-32,destY));
            if(!c.canStand(destX,destY,12)){
                double frontX=tx-Math.cos(angle)*20.0;
                double frontY=ty-Math.sin(angle)*20.0;
                frontX=Math.max(32,Math.min(c.worldWidth()-32,frontX));
                frontY=Math.max(32,Math.min(c.worldHeight()-32,frontY));
                if(c.canStand(frontX,frontY,12)){
                    destX=frontX;
                    destY=frontY;
                }else{
                    destX=tx;
                    destY=ty;
                }
            }
            if(c.control()!=null){
                c.control().teleport(destX-14,destY-14);
            }
        }

        for(int i=0;i<=3;i++){
            double f=i/3.0;
            addAfterimage(px+(destX-px)*f,py+(destY-py)*f,angle);
        }

        addUltimateSlash(tx,ty,angle,2,false);
        double passDmg=n("ultChainPassDamage",30.0);
        c.hitSakura(t,new DamageInfo(passDmg,name()+" · Flash Strike",DamageInfo.DamageType.PHYSICAL));

        double markDur=n("markDuration",8.0);
        KatanaMark mark=marks.computeIfAbsent(t,k->new KatanaMark());
        mark.hasMark=true;
        mark.hitCount=0;
        mark.markTimer=markDur;
        t.apply(new StatusEffect(StatusEffect.Type.MARK,markDur,1));

        if(c!=null){
            c.burstPalette(tx,ty-t.radius(),12,new Color(255,60,100),Color.WHITE,new Color(255,180,210));
            c.shakeScreen(0.06,0.05);
        }
    }
    private void executeReturnStep(Wielder w,CombatContext c){
        double px=w.x()+14,py=w.y()+14;
        double dx=(ultStartX+14)-px;
        double dy=(ultStartY+14)-py;
        if(dx*dx+dy*dy>1.0){
            double returnAngle=Math.atan2(dy,dx);
            ultimateAngle=returnAngle;
            for(int i=0;i<=4;i++){
                double f=i/4.0;
                addAfterimage(px+dx*f,py+dy*f,returnAngle);
            }
        }
        if(c!=null&&c.control()!=null){
            c.control().teleport(ultStartX,ultStartY);
        }
        if(c!=null){
            c.burstPalette(ultStartX+14,ultStartY+14,16,new Color(255,120,160),Color.WHITE,new Color(255,200,230));
        }
        sheathFlashTime=n("combo.sheathFlashDuration",0.18);
        beginDetonate(w,c);
    }
    private void beginDetonate(Wielder w,CombatContext c){
        ultimatePhase=UltimatePhase.DETONATE;
        ultimateTimer=0;
        sheathFlashTime=n("combo.sheathFlashDuration",0.18);
        if(c!=null){
            c.shakeScreen(0.12,0.12);
            for(var entry:marks.entrySet()){
                CombatTarget t=entry.getKey();
                KatanaMark m=entry.getValue();
                if(m.hasMark&&t!=null&&t.isAlive()){
                    m.hasMark=false;
                    m.markTimer=0;
                    t.removeStatus(StatusEffect.Type.MARK);
                    DetonationSequence seq=new DetonationSequence();
                    seq.target=t;
                    seq.x=t.x();
                    seq.y=t.y();
                    seq.cutsDone=0;
                    seq.nextCutTimer=0;
                    seq.damagePerCut=n("ultDetonateCutDamage",18.0);
                    seq.cutInterval=n("ultCutInterval",0.025);
                    activeDetonations.add(seq);
                }
            }
        }
    }
    private void updateDetonate(double dt,Wielder w,CombatContext c){
        ultimateTimer+=dt;
        double dur=n("ultDetonateDuration",0.30);
        if(ultimateTimer>=dur){
            if(ultHasBoss&&ultBossTarget!=null&&ultBossTarget.isAlive()){
                beginBWBuildup(w,c);
            }else{
                beginFadeOut(w,c);
            }
        }
    }
    private void beginBWBuildup(Wielder w,CombatContext c){
        ultimatePhase=UltimatePhase.BW_BUILDUP;
        ultimateTimer=0;
        double dur=n("ultBWDuration",0.50);
        if(c!=null)c.slowMotion(dur,0.12);
        if(ultBossTarget!=null&&ultBossTarget.isAlive()){
            ultBossTargetX=ultBossTarget.x();
            ultBossTargetY=ultBossTarget.y();
            double px=w.x()+14,py=w.y()+14;
            ultimateAngle=Math.atan2(ultBossTargetY-py,ultBossTargetX-px);
            double standDist=65.0;
            double destX=ultBossTargetX-Math.cos(ultimateAngle)*standDist;
            double destY=ultBossTargetY-Math.sin(ultimateAngle)*standDist;
            if(c!=null){
                destX=Math.max(32,Math.min(c.worldWidth()-32,destX));
                destY=Math.max(32,Math.min(c.worldHeight()-32,destY));
                if(c.control()!=null){
                    c.control().teleport(destX-14,destY-14);
                }
            }
            for(int i=0;i<=4;i++){
                double f=i/4.0;
                addAfterimage(px+(destX-px)*f,py+(destY-py)*f,ultimateAngle);
            }
            if(c!=null){
                c.burstPalette(ultBossTargetX,ultBossTargetY,14,Color.WHITE,new Color(255,100,150),new Color(255,220,240));
            }
        }
    }
    private void updateBWBuildup(double dt,Wielder w,CombatContext c){
        ultimateTimer+=dt;
        if(ultBossTarget!=null&&ultBossTarget.isAlive()){
            ultBossTargetX=ultBossTarget.x();
            ultBossTargetY=ultBossTarget.y();
            ultimateAngle=Math.atan2(ultBossTargetY-(w.y()+14),ultBossTargetX-(w.x()+14));
        }
        double dur=n("ultBWDuration",0.50);
        if(ultimateTimer>=dur){
            beginBossSlash(w,c);
        }
    }
    private void beginBossSlash(Wielder w,CombatContext c){
        ultimatePhase=UltimatePhase.BOSS_SLASH;
        ultimateTimer=0;
        if(c!=null){
            c.slowMotion(0,1.0);
            if(c.control()!=null){
                c.control().flashScreen(n("ultBossSlashDuration",0.20),0.95);
            }
            c.shakeScreen(0.45,0.45);
            c.hitStop(0.15);
        }
        addUltimateSlash(ultBossTargetX,ultBossTargetY,ultimateAngle,4,true);

        if(c!=null&&ultBossTarget!=null&&ultBossTarget.isAlive()){
            double bossDmg=n("ultBossSlashDamage",250.0);
            c.hitSakura(ultBossTarget,new DamageInfo(bossDmg,name()+" · Kokoro",DamageInfo.DamageType.PHYSICAL));
            c.burstPalette(ultBossTarget.x(),ultBossTarget.y(),40,Color.WHITE,new Color(255,60,100),new Color(255,220,240));

            KatanaMark bm=marks.get(ultBossTarget);
            if(bm!=null&&bm.hasMark){
                bm.hasMark=false;
                bm.markTimer=0;
                ultBossTarget.removeStatus(StatusEffect.Type.MARK);
            }
        }
    }
    private void updateBossSlash(double dt,Wielder w,CombatContext c){
        ultimateTimer+=dt;
        double dur=n("ultBossSlashDuration",0.15);
        if(ultimateTimer>=dur){
            beginFadeOut(w,c);
        }
    }
    private void beginFadeOut(Wielder w,CombatContext c){
        ultimatePhase=UltimatePhase.FADE_OUT;
        ultimateTimer=0;
    }
    private void updateFadeOut(double dt,Wielder w,CombatContext c){
        ultimateTimer+=dt;
        double dur=n("ultFadeOutDuration",0.20);
        if(ultimateTimer>=dur){
            sheathFlashTime=n("combo.sheathFlashDuration",0.18);
            endUltimate(c);
        }
    }
    private void endUltimate(CombatContext c){
        for(CombatTarget target:new ArrayList<>(rootedUltimateTargets)){
            unlockUltimateTarget(target);
        }
        if(ultBossTarget!=null){
            unlockUltimateTarget(ultBossTarget);
        }
        for(var entry:marks.entrySet()){
            CombatTarget t=entry.getKey();
            KatanaMark m=entry.getValue();
            if(m.hasMark){
                m.hasMark=false;
                m.markTimer=0;
                if(t!=null)t.removeStatus(StatusEffect.Type.MARK);
            }
        }
        ultBossTarget=null;
        ultHasBoss=false;
        ultimateTarget=null;
        ultChainTargets.clear();
        ultChainIndex=0;
        ultChainTimer=0;
        ultimatePhase=UltimatePhase.END;
        ultimateTimer=0;
        if(c!=null&&c.control()!=null){
            c.control().unlockMovement();
            double postInvuln=n("ultPostInvulnerability",2.0);
            if(postInvuln>0){
                c.control().grantInvulnerability(postInvuln);
                c.control().setDamageReduction(1.0,postInvuln);
            }else{
                c.control().clearInvulnerability();
                c.control().setDamageReduction(0,0);
            }
            c.control().setUntargetable(false,0);
        }
        if(c!=null){
            c.slowMotion(0,1.0);
        }
        ultimate.beginCooldown(n("ultimate.cooldown",8.0));
        energy=0;
    }
    private void drawMonochromeAndVignette(Graphics2D g,CombatContext c){
        if(c==null)return;
        if(ultimatePhase==UltimatePhase.END)return;
        double camX=c.cameraX();
        double camY=c.cameraY();
        int gw=GamePanel.GAME_WIDTH;
        int gh=GamePanel.GAME_HEIGHT;

        if(ultimatePhase==UltimatePhase.DARKEN){
            double dur=n("ultDarkenDuration",0.32);
            float progress=(float)Math.min(1.0,ultimateTimer/Math.max(0.001,dur));
            float alpha=progress*0.72f;
            var comp=g.getComposite();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,alpha));
                g.setColor(new Color(8,6,12));
                g.fillRect((int)camX,(int)camY,gw+1,gh+1);
            }finally{
                g.setComposite(comp);
            }
        }else if(ultimatePhase==UltimatePhase.FLASH_CHAIN||ultimatePhase==UltimatePhase.DETONATE){
            var comp=g.getComposite();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,0.72f));
                g.setColor(new Color(8,6,12));
                g.fillRect((int)camX,(int)camY,gw+1,gh+1);
            }finally{
                g.setComposite(comp);
            }
        }else if(ultimatePhase==UltimatePhase.BW_BUILDUP||ultimatePhase==UltimatePhase.BOSS_SLASH){
            var comp=g.getComposite();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,0.68f));
                g.setColor(new Color(18,18,22));
                g.fillRect((int)camX,(int)camY,gw+1,gh+1);
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,0.90f));
                g.setColor(Color.BLACK);
                g.fillRect((int)camX,(int)camY,gw,48);
                g.fillRect((int)camX,(int)(camY+gh-48),gw,48);
            }finally{
                g.setComposite(comp);
            }
        }else if(ultimatePhase==UltimatePhase.FADE_OUT){
            double dur=n("ultFadeOutDuration",0.35);
            float fade=(float)Math.max(0,1.0-(ultimateTimer/Math.max(0.001,dur)));
            if(fade>0){
                var comp=g.getComposite();
                try{
                    if(ultHasBoss){
                        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,0.68f*fade));
                        g.setColor(new Color(18,18,22));
                        g.fillRect((int)camX,(int)camY,gw+1,gh+1);
                        int barH=(int)Math.round(48*fade);
                        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,0.90f*fade));
                        g.setColor(Color.BLACK);
                        g.fillRect((int)camX,(int)camY,gw,barH);
                        g.fillRect((int)camX,(int)(camY+gh-barH),gw,barH);
                    }else{
                        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,0.72f*fade));
                        g.setColor(new Color(8,6,12));
                        g.fillRect((int)camX,(int)camY,gw+1,gh+1);
                    }
                }finally{
                    g.setComposite(comp);
                }
            }
        }

        int vh=80,vw=90;
        g.setPaint(new GradientPaint((float)camX,(float)camY,new Color(0,0,0,190),(float)camX,(float)(camY+vh),new Color(0,0,0,0)));
        g.fillRect((int)camX,(int)camY,gw,vh);
        g.setPaint(new GradientPaint((float)camX,(float)(camY+gh-vh),new Color(0,0,0,0),(float)camX,(float)(camY+gh),new Color(0,0,0,190)));
        g.fillRect((int)camX,(int)(camY+gh-vh),gw,vh);
        g.setPaint(new GradientPaint((float)camX,(float)camY,new Color(0,0,0,190),(float)(camX+vw),(float)camY,new Color(0,0,0,0)));
        g.fillRect((int)camX,(int)camY,vw,gh);
        g.setPaint(new GradientPaint((float)(camX+gw-vw),(float)camY,new Color(0,0,0,0),(float)(camX+gw),(float)camY,new Color(0,0,0,190)));
        g.fillRect((int)(camX+gw-vw),(int)camY,vw,gh);
    }
    private void lockUltimateTarget(CombatTarget target){if(target==null||target.crowdControlImmune())return;target.apply(new entity.combat.StatusEffect(entity.combat.StatusEffect.Type.ROOTED,n("ultimate.maximumDuration",4.0),1));target.apply(new entity.combat.StatusEffect(entity.combat.StatusEffect.Type.STUNNED,n("ultimate.maximumDuration",4.0),1));rootedUltimateTargets.add(target);}
    private void unlockUltimateTarget(CombatTarget target){if(target==null)return;target.removeStatus(entity.combat.StatusEffect.Type.ROOTED);target.removeStatus(entity.combat.StatusEffect.Type.STUNNED);rootedUltimateTargets.remove(target);}
    private void addUltimateSlash(double x,double y,double angle,int frame,boolean finisher){double duration=finisher?n("ultimate.finisherSlashHold",1.0)+n("ultimate.finisherSlashFadeDuration",.35):n("ultimate.slashDuration",ULTIMATE_SLASH_LIFE);ultimateSlashes.add(new UltimateSlash(x,y,angle,frame,finisher,duration));}
    private static final class DirectionalHitbox implements entity.combat.Hitbox{private final double x,y,angle,halfLength,halfWidth;DirectionalHitbox(double x,double y,double angle,double length,double width){this.x=x;this.y=y;this.angle=angle;halfLength=length/2;halfWidth=width/2;}@Override public boolean intersects(double px,double py,double radius){double dx=px-x,dy=py-y,along=dx*Math.cos(angle)+dy*Math.sin(angle),across=-dx*Math.sin(angle)+dy*Math.cos(angle);return Math.abs(along)<=halfLength+radius&&Math.abs(across)<=halfWidth+radius;}@Override public void draw(Graphics2D g){AffineTransform old=g.getTransform();try{g.translate(x,y);g.rotate(angle);g.setColor(new Color(255,70,110,50));g.fillRect((int)-halfLength,(int)-halfWidth,(int)(halfLength*2),(int)(halfWidth*2));g.setColor(new Color(255,220,235,220));g.drawRect((int)-halfLength,(int)-halfWidth,(int)(halfLength*2),(int)(halfWidth*2));}finally{g.setTransform(old);}}}
    private enum UltimatePhase{DARKEN,FLASH_CHAIN,DETONATE,BW_BUILDUP,BOSS_SLASH,FADE_OUT,END}
    private static final class BurstFrame{final BufferedImage image;final double duration;BurstFrame(BufferedImage image,double duration){this.image=image;this.duration=duration;}}
    private static final class UltimateSlash{final double x,y,angle,duration;final int frame;final boolean finisher;double life;UltimateSlash(double x,double y,double angle,int frame,boolean finisher,double life){this.x=x;this.y=y;this.angle=angle;this.frame=frame;this.finisher=finisher;this.duration=life;this.life=life;}}
    private double aim(Wielder w){return Math.atan2(w.aimY()-(w.y()+14),w.aimX()-(w.x()+14));}
    private void strike(Wielder w,CombatContext c,int hit){
        hitIndex=hit;
        bladeVisible=n("attack.visualSeconds",.22);
        double angle=aim(w);
        slashAngle=angle;
        double x=w.x()+14,y=w.y()+14;
        double pivotX=x+Math.cos(angle)*n("weapon.pivotForwardOffset",5);
        double pivotY=y+n("weapon.pivotDownOffset",9);
        double baseRadius=n("attack.slashRadius",110.0);
        double arcRad=Math.toRadians(n("attack.slashArcDegrees",70.0));
        if(hit==1||hit==2){
            SectorHitbox sector=new SectorHitbox(pivotX,pivotY,baseRadius,angle,arcRad);
            activeAttackHitbox=sector;
            DamageInfo info=new DamageInfo(n("normalHitDamage",15),name()+" · slash",DamageInfo.DamageType.PHYSICAL);
            c.hitSakura(sector,info);
            c.shakeScreen(0.06,0.06);
            for(CombatTarget target:c.targets()){
                if(target!=null&&target.isAlive()&&sector.intersects(target.x(),target.y(),target.radius())){
                    registerKatanaHit(target,c);
                }
            }
        }else if(hit==3){
            if(n("sheathHitEnabled",1.0)>0.5){
                strikeSheath(w,c,pivotX,pivotY,angle,baseRadius);
            }
        }
        energy=Math.min(maxEnergy(),energy+scaleEnergyGain(maxEnergy()*n("attack.energyGainPercent",.05)));
    }
    private void strikeSheath(Wielder w,CombatContext c,double pivotX,double pivotY,double angle,double baseRadius){
        sheathFlashTime=n("combo.sheathFlashDuration",0.18);
        double reach=baseRadius*n("sheathHitRangeMultiplier",1.5);
        double halfWidth=n("sheathHitWidth",36.0)/2.0;
        double halfLen=reach/2.0;
        double cx=pivotX+Math.cos(angle)*halfLen;
        double cy=pivotY+Math.sin(angle)*halfLen;
        ObbHitbox sheathHitbox=new ObbHitbox(cx,cy,halfLen,halfWidth,angle);
        activeAttackHitbox=sheathHitbox;
        DamageInfo sheathDamage=new DamageInfo(n("sheathHitDamage",8),name()+" · sheathe",DamageInfo.DamageType.PHYSICAL);
        c.hitSakura(sheathHitbox,sheathDamage);
        for(CombatTarget target:c.targets()){
            if(target!=null&&target.isAlive()&&sheathHitbox.intersects(target.x(),target.y(),target.radius())){
                registerKatanaHit(target,c);
            }
        }
        c.burstPalette(pivotX,pivotY,14,new Color(255,230,240),new Color(255,100,150),Color.WHITE);
        c.shakeScreen(0.12,0.12);
    }
    private void registerKatanaHit(CombatTarget target,CombatContext c){
        if(target==null||!target.isAlive())return;
        KatanaMark mark=marks.computeIfAbsent(target,k->new KatanaMark());
        if(mark.hasMark)return;
        mark.hitCount++;
        mark.hitResetTimer=n("hitCountResetTime",4.0);
        if(mark.hitCount>=(int)n("markHitsRequired",3)){
            mark.hasMark=true;
            mark.hitCount=0;
            mark.markTimer=n("markDuration",8.0);
            target.apply(new StatusEffect(StatusEffect.Type.MARK,mark.markTimer,1));
            c.burstPalette(target.x(),target.y()-target.radius(),12,new Color(255,100,150),new Color(255,220,240),Color.WHITE);
        }
    }
    private void releaseStrongSlash(Wielder w,CombatContext c){
        strongSlashActive=true;
        strongSlashVisible=n("strongSlashVisualSeconds",.25);
        double angle=aim(w);
        strongSlashAngle=angle;
        double x=w.x()+14,y=w.y()+14;
        double pivotX=x+Math.cos(angle)*n("weapon.pivotForwardOffset",5);
        double pivotY=y+n("weapon.pivotDownOffset",9);
        double range=n("strongSlashRange",250.0);
        double arcRad=Math.toRadians(n("strongSlashArcDegrees",90.0));
        SectorHitbox strongHitbox=new SectorHitbox(pivotX,pivotY,range,angle,arcRad);
        activeAttackHitbox=strongHitbox;
        DamageInfo info=new DamageInfo(n("strongSlashDamage",60.0),name()+" · Iai Flash",DamageInfo.DamageType.PHYSICAL);
        c.hitSakura(strongHitbox,info);
        c.shakeScreen(0.20,0.20);
        c.burstPalette(pivotX,pivotY,20,Color.WHITE,new Color(255,120,160),new Color(180,20,60));
        for(CombatTarget target:c.targets()){
            if(target!=null&&target.isAlive()&&strongHitbox.intersects(target.x(),target.y(),target.radius())){
                registerKatanaHit(target,c);
            }
        }
        detonateAllMarkedEnemies(c);
        combo.beginCooldown(n("holdReleaseCooldown",1.2));
    }
    private void detonateAllMarkedEnemies(CombatContext c){
        List<CombatTarget> toDetonate=new ArrayList<>();
        for(var entry:marks.entrySet()){
            CombatTarget t=entry.getKey();
            KatanaMark m=entry.getValue();
            if(m.hasMark&&t!=null&&t.isAlive()){
                toDetonate.add(t);
                m.hasMark=false;
                m.markTimer=0;
                t.removeStatus(StatusEffect.Type.MARK);
            }
        }
        for(CombatTarget t:toDetonate){
            DetonationSequence seq=new DetonationSequence();
            seq.target=t;
            seq.x=t.x();
            seq.y=t.y();
            seq.cutsDone=0;
            seq.nextCutTimer=0;
            seq.damagePerCut=n("markCutDamage",6.0);
            seq.cutInterval=n("markCutInterval",0.065);
            activeDetonations.add(seq);
        }
    }
    private void drawStrongSlash(Graphics2D g,double pivotX,double pivotY){
        if(strongSlashVisible<=0)return;
        double p=Math.max(0,Math.min(1,strongSlashVisible/n("strongSlashVisualSeconds",.30)));
        double range=n("strongSlashRange",250.0);
        double arcRad=Math.toRadians(n("strongSlashArcDegrees",90.0));
        BufferedImage sfx=slashFx!=null?slashFx:whirlwindSlashFx;
        if(sfx!=null){
            double drawHeight=2.0*range*Math.sin(arcRad/2.0);
            double drawWidth=drawHeight*((double)sfx.getWidth()/Math.max(1,sfx.getHeight()));
            double cx=pivotX+Math.cos(strongSlashAngle)*(range-drawWidth/2.0);
            double cy=pivotY+Math.sin(strongSlashAngle)*(range-drawWidth/2.0);
            AffineTransform old=g.getTransform();
            var composite=g.getComposite();
            RenderingHints hints=g.getRenderingHints();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)p));
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.translate(cx,cy);
                g.rotate(strongSlashAngle);
                g.drawImage(sfx,(int)Math.round(-drawWidth/2.0),(int)Math.round(-drawHeight/2.0),(int)Math.round(drawWidth),(int)Math.round(drawHeight),null);
            }finally{
                g.setTransform(old);
                g.setComposite(composite);
                g.setRenderingHints(hints);
            }
        }
        if(horizontalSlashFx!=null){
            double cx=pivotX+Math.cos(strongSlashAngle)*(range*0.5);
            double cy=pivotY+Math.sin(strongSlashAngle)*(range*0.5);
            int bw=(int)range,bh=42;
            AffineTransform old=g.getTransform();
            var composite=g.getComposite();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)p));
                g.translate(cx,cy);
                g.rotate(strongSlashAngle);
                g.drawImage(horizontalSlashFx,-bw/2,-bh/2,bw,bh,null);
            }finally{
                g.setTransform(old);
                g.setComposite(composite);
            }
        }
    }
    private void drawCutVisuals(Graphics2D g){
        if(markCutFx==null||activeCutVisuals.isEmpty())return;
        double scale=n("markCutScale",2.0);
        int cutW=(int)Math.round(76*scale);
        int cutH=(int)Math.round(38*scale);
        for(MarkCutVisual v:activeCutVisuals){
            float alpha=(float)Math.max(0,Math.min(1,v.life/v.maxLife));
            AffineTransform old=g.getTransform();
            var comp=g.getComposite();
            RenderingHints hints=g.getRenderingHints();
            try{
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,alpha));
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.translate(v.x,v.y);
                g.rotate(v.angle);
                g.drawImage(markCutFx,-cutW/2,-cutH/2,cutW,cutH,null);
            }finally{
                g.setTransform(old);
                g.setComposite(comp);
                g.setRenderingHints(hints);
            }
        }
    }
    private void drawChargeVisuals(Graphics2D g,double pivotX,double pivotY){
        if((!isCharging&&ultimatePhase!=UltimatePhase.BW_BUILDUP)||chargeSparkleFx==null)return;
        int spSize=(int)n("chargeSparkleSize",28);
        AffineTransform old=g.getTransform();
        var comp=g.getComposite();
        try{
            double timer=isCharging?chargeVisualTimer:ultimateTimer;
            float alpha=(float)(.85+.15*Math.sin(timer*10));
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,Math.min(1f,alpha)));
            g.translate(pivotX,pivotY);
            g.rotate(timer*4.0);
            g.drawImage(chargeSparkleFx,-spSize/2,-spSize/2,spSize,spSize,null);
        }finally{
            g.setTransform(old);
            g.setComposite(comp);
        }
    }
    private void drawMarksAndPips(Graphics2D g){
        for(var entry:marks.entrySet()){
            CombatTarget target=entry.getKey();
            KatanaMark mark=entry.getValue();
            if(target==null||!target.isAlive())continue;
            int size=(int)n("markIconSize",32);
            double tx=target.x(),ty=target.y()-target.radius()-size/2.0-6;
            if(mark.hasMark){
                if(mark.markTimer<=2.0&&((int)(mark.markTimer*10))%2==0)continue;
                if(markFx!=null){
                    g.drawImage(markFx,(int)Math.round(tx-size/2.0),(int)Math.round(ty-size/2.0),size,size,null);
                }else{
                    g.setColor(new Color(255,50,90));
                    g.drawLine((int)tx-10,(int)ty-10,(int)tx+10,(int)ty+10);
                    g.drawLine((int)tx-9,(int)ty-10,(int)tx+11,(int)ty+10);
                }
            }else if(mark.hitCount>0&&n("showHitPips",1.0)>0.5){
                int pipSize=(int)n("pipIconSize",8);
                if(mark.hitCount==1){
                    drawPip(g,tx-pipSize/2.0,ty-pipSize/2.0,pipSize);
                }else if(mark.hitCount>=2){
                    drawPip(g,tx-pipSize-3,ty-pipSize/2.0,pipSize);
                    drawPip(g,tx+3,ty-pipSize/2.0,pipSize);
                }
            }
        }
    }
    private void drawPip(Graphics2D g,double px,double py,int size){
        if(pipFx!=null){
            g.drawImage(pipFx,(int)Math.round(px),(int)Math.round(py),size,size,null);
        }else{
            g.setColor(new Color(255,120,160));
            g.fillRect((int)Math.round(px),(int)Math.round(py),size,size);
        }
    }
    private void drawQCharges(Graphics2D g,Wielder w){
        int maxCharges=(int)n("qMaxCharges",3);
        double px=w.x()+14;
        double py=w.y()-12;
        int spacing=12;
        double startX=px-((maxCharges-1)*spacing)/2.0;
        for(int i=0;i<maxCharges;i++){
            double cx=startX+i*spacing;
            boolean ready=(i<qCharges);
            if(ready){
                g.setColor(new Color(255,100,150,220));
                g.fillOval((int)Math.round(cx-3.5),(int)Math.round(py-3.5),7,7);
                g.setColor(Color.WHITE);
                g.fillOval((int)Math.round(cx-1.5),(int)Math.round(py-1.5),3,3);
            }else{
                g.setColor(new Color(100,70,90,140));
                g.drawOval((int)Math.round(cx-3.5),(int)Math.round(py-3.5),7,7);
                if(i==qCharges&&qChargeTimer>0){
                    double chargeCd=n("qChargeCooldown",1.0);
                    float progress=(float)Math.min(1.0,qChargeTimer/Math.max(0.001,chargeCd));
                    g.setColor(new Color(255,140,180,(int)(190*progress)));
                    int fillSize=(int)Math.round(5*progress);
                    g.fillOval((int)Math.round(cx-fillSize/2.0),(int)Math.round(py-fillSize/2.0),fillSize,fillSize);
                }
            }
        }
    }
    private double n(String key,double fallback){return WeaponResources.number(data,key,fallback);}
    private Properties loadData(){return WeaponResources.loadProperties(Katana.class,"/data/weapons/katana.properties","Katana");}
    private BufferedImage loadImage(){return WeaponResources.loadImage(Katana.class,data.getProperty("sprite","/Weapons/Katana/katana_source.png"),"Katana");}
    private BufferedImage loadSlash(String key){BufferedImage image=WeaponResources.loadImage(Katana.class,data.getProperty(key,""),"Katana slash");return image==null?null:trim(image);}
    private List<BufferedImage> loadUltimateSlashFrames(){String path=data.getProperty("effect.ultimateSheet","");BufferedImage sheet=WeaponResources.loadImage(Katana.class,path,"Katana ultimate slash sheet");if(sheet==null)return List.of();List<BufferedImage> frames=new ArrayList<>();for(int i=0;i<5;i++){int top=i*sheet.getHeight()/5,bottom=(i+1)*sheet.getHeight()/5;frames.add(trim(sheet.getSubimage(0,top,sheet.getWidth(),bottom-top)));}return List.copyOf(frames);}
    private List<BurstFrame> loadBurstFrames(){String path=data.getProperty("effect.ultimateBurst","");if(path.isBlank())return List.of();try{InputStream stream=Katana.class.getResourceAsStream(path);ImageInputStream input=stream!=null?ImageIO.createImageInputStream(stream):ImageIO.createImageInputStream(Path.of("res"+path).toFile());if(input==null)return List.of();try(input){Iterator<ImageReader> readers=ImageIO.getImageReaders(input);if(!readers.hasNext())return List.of();ImageReader reader=readers.next();try{reader.setInput(input,false,false);int count=reader.getNumImages(true);List<BurstFrame> frames=new ArrayList<>();for(int i=0;i<count;i++){BufferedImage image=reader.read(i);IIOMetadata metadata=reader.getImageMetadata(i);double duration=.05;try{Node root=metadata.getAsTree("javax_imageio_gif_image_1.0");Node control=findNode(root,"GraphicControlExtension");if(control instanceof IIOMetadataNode node){String delay=node.getAttribute("delayTime");if(!delay.isBlank())duration=Math.max(.02,Double.parseDouble(delay)*.01);}}catch(Exception ignored){}frames.add(new BurstFrame(image,duration));}return List.copyOf(frames);}finally{reader.dispose();}}}catch(IOException ex){System.err.println("Katana burst animation unavailable: "+ex.getMessage());return List.of();}}
    private Node findNode(Node root,String name){if(root==null)return null;if(name.equals(root.getNodeName()))return root;for(Node child=root.getFirstChild();child!=null;child=child.getNextSibling()){Node match=findNode(child,name);if(match!=null)return match;}return null;}
    private BufferedImage loadUltimateFinisherSlash(){BufferedImage image=WeaponResources.loadImage(Katana.class,data.getProperty("effect.ultimateFinisher",""),"Katana finisher slash");return image==null?null:trim(image);}
    private BufferedImage cropRow(int y,int height){int top=Math.max(0,Math.min(source.getHeight()-1,y)),bottom=Math.max(top+1,Math.min(source.getHeight(),y+height));return trim(source.getSubimage(0,top,source.getWidth(),bottom-top));}
    private BufferedImage trim(BufferedImage image){int minX=image.getWidth(),minY=image.getHeight(),maxX=-1,maxY=-1;for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++)if((image.getRGB(x,y)>>>24)>12){minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);}return maxX<minX?image:image.getSubimage(minX,minY,maxX-minX+1,maxY-minY+1);}
    private BufferedImage extractGuard(BufferedImage image){if(image==null)return null;int left=(int)(image.getWidth()*n("weapon.guardLeft",.71)),right=(int)(image.getWidth()*n("weapon.guardRight",.79)),top=(int)(image.getHeight()*n("weapon.guardTop",.12)),bottom=(int)(image.getHeight()*n("weapon.guardBottom",.88));left=Math.max(0,Math.min(image.getWidth()-1,left));right=Math.max(left+1,Math.min(image.getWidth(),right));top=Math.max(0,Math.min(image.getHeight()-1,top));bottom=Math.max(top+1,Math.min(image.getHeight(),bottom));return image.getSubimage(left,top,right-left,bottom-top);}
    private BufferedImage removeGuard(BufferedImage image){if(image==null)return null;BufferedImage copy=new BufferedImage(image.getWidth(),image.getHeight(),BufferedImage.TYPE_INT_ARGB);Graphics2D g=copy.createGraphics();g.drawImage(image,0,0,null);g.dispose();double cx=image.getWidth()*n("weapon.guardCenterX",.75),cy=image.getHeight()*.5,rx=image.getWidth()*n("weapon.guardMaskRadiusX",.041),ry=image.getHeight()*n("weapon.guardMaskRadiusY",.40);for(int y=Math.max(0,(int)(cy-ry));y<Math.min(image.getHeight(),(int)(cy+ry+1));y++)for(int x=Math.max(0,(int)(cx-rx));x<Math.min(image.getWidth(),(int)(cx+rx+1));x++){double dx=(x-cx)/rx,dy=(y-cy)/ry;if(dx*dx+dy*dy<=1)copy.setRGB(x,y,0);}return copy;}
    private final class DashComboSkill extends Skill{
        DashComboSkill(){super("Quick Draw",0,n("qDashDuration",n("skill.dashDuration",.18)),n("qPostDashLock",.02),0,0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){
            dashAngle=pendingDashAngle;
            dashStartX=w.x();
            dashStartY=w.y();
            dashElapsed=0;
            dashTravelled=0;
            nextAfterimageDistance=n("skill.afterimageSpacing",18);
            dashStopped=false;
            dashFinished=false;
            dashActive=true;
            qAnimationActive=true;
            qAnimationTime=0;
            dashHitTargets.clear();
            qSpinActive=false;
            qSpinElapsed=0;
            qSpinHitTargets.clear();
            double duration=n("qDashDuration",n("skill.dashDuration",.18));
            double postLock=n("qPostDashLock",.02);
            if(c!=null&&c.control()!=null){
                c.control().lockMovement(duration+postLock);
                if(n("qInvulnerable",0)>0.5){
                    c.control().grantInvulnerability(duration);
                }else{
                    int invulnFrames=(int)n("qInvulnFrames",0);
                    if(invulnFrames>0){
                        c.control().grantInvulnerability(invulnFrames/60.0);
                    }
                }
            }
            double cx=w.x()+14,cy=w.y()+14;
            addAfterimage(cx,cy,dashAngle);
            if(c!=null)c.burstPalette(cx,cy,8,new Color(158,35,72),new Color(255,123,153),new Color(255,235,193));
        }
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){advanceDash(dt,w,c);}
    }
    private static final class Afterimage{final double x,y,angle;double life;Afterimage(double x,double y,double angle,double life){this.x=x;this.y=y;this.angle=angle;this.life=life;}}
    private final class Combo extends Skill{
        Combo(){
            super("Triple Draw",0,
                n("combo.rhythm1.windup",.08)+n("combo.rhythm1.active",.10)+n("combo.rhythm1.recovery",.08)
                +n("combo.rhythm2.windup",.04)+n("combo.rhythm2.active",.12)+n("combo.rhythm2.recovery",.10)
                +n("combo.rhythm3.sheathe",.28)+n("combo.rhythm3.recovery",.16),
                0,n("attack.cooldown",.05),0);
        }
        @Override protected void onActiveStart(Wielder w,CombatContext c){
            attackAnimationActive=true;
            attackAnimationTime=0;
            comboHit1Done=false;
            comboHit2Done=false;
            comboHit3Done=false;
        }
    }
    private final class EmptySkill extends Skill{
        EmptySkill(String name,double cooldown){super(name,0,0,0,cooldown,0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){}
    }
}
