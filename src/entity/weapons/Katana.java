package entity.weapons;

import Main.GamePanel;
import entity.combat.CombatContext;
import entity.combat.DamageInfo;
import entity.combat.SectorHitbox;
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
    private final BufferedImage horizontalSlashFx=loadSlash("effect.horizontalSlash");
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
    private final List<Afterimage> afterimages=new ArrayList<>();
    private final List<UltimateSlash> ultimateSlashes=new ArrayList<>();
    private final Set<CombatTarget> defeatedUltimateTargets=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<CombatTarget> rootedUltimateTargets=Collections.newSetFromMap(new IdentityHashMap<>());
    private double energy,bladeVisible,slashAngle,attackAnimationTime;
    private double comboWindowRemaining,pendingDashAngle,dashAngle,dashElapsed,dashTravelled,qAnimationTime;
    private double ultimateTimer,ultimateTargetX,ultimateTargetY,ultimateAngle,ultimateDashTravelled,nextUltimateAfterimageDistance;
    private int hitIndex;
    private int comboStep=0,pendingDashStep;
    private boolean attackAnimationActive,dashActive,dashStopped,dashFinished,qAnimationActive,thirdCooldownPending,thirdCooldownStarted;
    private double dashStartX,dashStartY;
    private UltimatePhase ultimatePhase=UltimatePhase.END;
    private CombatContext currentCombatContext;
    private CombatTarget ultimateTarget;
    private long ultimateTargetLife;
    private int ultimateSlashCount;
    private boolean finisherDamageDone,ultimateDashBlocked;
    private double burstElapsed,burstStartTimer,ultimateBurstTailRemaining;
    private boolean ultimateBurstStarted,ultimateBurstDamageDone;

    @Override public String name(){return data.getProperty("weapon.name","Sakura Katana");}
    @Override public List<Skill> skills(){return skills;}
    @Override public double energy(){return energy;}
    @Override public double maxEnergy(){return n("ultimate.energy.max",100);}
    @Override public void debugFillEnergy(){energy=maxEnergy();}
    @Override public boolean cast(int slot,Wielder w){if(slot<0||slot>=skills.size()||ultimatePhase!=UltimatePhase.END)return false;if(slot==1)return castDash(w);if(slot==2){if(currentCombatContext==null)return false;if(ultimate.phase()==Skill.Phase.COOLDOWN&&ultimate.cooldownRemaining()<=0)ultimate.update(0,w,currentCombatContext);return startUltimate(w,currentCombatContext);}Skill s=skills.get(slot);if(!s.ready()||!s.activate())return false;if(slot==0){attackAnimationActive=true;attackAnimationTime=0;}return true;}
    private boolean castDash(Wielder w){if(!q.ready())return false;if(comboStep>0&&comboWindowRemaining<=0){expireCombo();return false;}pendingDashAngle=aim(w);pendingDashStep=comboStep+1;if(!q.activate())return false;comboStep=pendingDashStep;comboWindowRemaining=0;return true;}
    private void expireCombo(){comboStep=0;comboWindowRemaining=0;q.beginCooldown(n("skill.timeoutCooldown",2.0));}
    @Override public void update(double dt,Wielder w,CombatContext c){currentCombatContext=c;for(Skill s:skills)s.update(dt,w,c);if(attackAnimationActive){attackAnimationTime+=dt;double total=n("attack.windup",.12)+n("attack.active",.4)+n("attack.recovery",.5);if(combo.phase()==Skill.Phase.COOLDOWN||combo.phase()==Skill.Phase.READY||attackAnimationTime>=total){attackAnimationActive=false;attackAnimationTime=total;}}if(qAnimationActive){qAnimationTime+=dt;if(qAnimationTime>=n("skill.dashDuration",.16)+n("skill.postDashLock",.15))qAnimationActive=false;}if(comboWindowRemaining>0){comboWindowRemaining=Math.max(0,comboWindowRemaining-dt);if(comboWindowRemaining==0&&comboStep>0&&comboStep<3)expireCombo();}if(thirdCooldownPending&&q.phase()==Skill.Phase.READY){thirdCooldownPending=false;thirdCooldownStarted=true;q.beginCooldown(n("skill.thirdCooldown",5.0));}else if(thirdCooldownStarted&&q.phase()==Skill.Phase.READY){thirdCooldownStarted=false;comboStep=0;}updateUltimate(dt,w,c);for(int i=afterimages.size()-1;i>=0;i--){Afterimage image=afterimages.get(i);image.life-=dt;if(image.life<=0)afterimages.remove(i);}for(int i=ultimateSlashes.size()-1;i>=0;i--){UltimateSlash slash=ultimateSlashes.get(i);slash.life-=dt;if(slash.life<=0)ultimateSlashes.remove(i);}bladeVisible=Math.max(0,bladeVisible-dt);}
    @Override public void drawUnder(Graphics2D g,Wielder w,CombatContext c){for(Afterimage image:afterimages){float fade=(float)Math.max(0,image.life/n("skill.afterimageLife",.18)),alpha=Math.min(1,.78f*fade);AffineTransform oldTransform=g.getTransform();var oldComposite=g.getComposite();try{g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,alpha));g.translate(image.x,image.y);g.rotate(image.angle);drawDashAfterimage(g,fade);}finally{g.setTransform(oldTransform);g.setComposite(oldComposite);}}}
    private void drawDashAfterimage(Graphics2D g,float fade){double length=n("skill.afterimageLength",76),halfWidth=n("skill.afterimageWidth",13);Path2D.Double outer=new Path2D.Double();outer.moveTo(length*.52,0);outer.curveTo(length*.32,-halfWidth*.18,-length*.03,-halfWidth*1.08,-length*.38,-halfWidth*.72);outer.lineTo(-length*.14,-halfWidth*.18);outer.lineTo(-length*.60,-halfWidth*.44);outer.lineTo(-length*.20,0);outer.lineTo(-length*.60,halfWidth*.44);outer.lineTo(-length*.14,halfWidth*.18);outer.lineTo(-length*.38,halfWidth*.72);outer.curveTo(-length*.03,halfWidth*1.08,length*.32,halfWidth*.18,length*.52,0);outer.closePath();g.setColor(new Color(176,22,59,(int)(190*fade)));g.fill(outer);Path2D.Double core=new Path2D.Double();core.moveTo(length*.43,0);core.curveTo(length*.17,-halfWidth*.12,-length*.05,-halfWidth*.46,-length*.42,-halfWidth*.24);core.lineTo(-length*.08,0);core.lineTo(-length*.42,halfWidth*.24);core.curveTo(-length*.05,halfWidth*.46,length*.17,halfWidth*.12,length*.43,0);core.closePath();g.setColor(new Color(255,67,117,(int)(205*fade)));g.fill(core);Path2D.Double shine=new Path2D.Double();shine.moveTo(length*.34,0);shine.curveTo(length*.10,-halfWidth*.07,-length*.12,-halfWidth*.16,-length*.36,-halfWidth*.06);shine.lineTo(length*.22,0);shine.lineTo(-length*.36,halfWidth*.06);shine.curveTo(-length*.12,halfWidth*.16,length*.10,halfWidth*.07,length*.34,0);shine.closePath();g.setColor(new Color(255,218,231,(int)(220*fade)));g.fill(shine);g.setStroke(new BasicStroke((float)Math.max(1,halfWidth*.12),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.setColor(new Color(255,143,178,(int)(175*fade)));g.draw(new Line2D.Double(-length*.58,-halfWidth*.78,length*.12,-halfWidth*.33));g.draw(new Line2D.Double(-length*.52,halfWidth*.82,length*.06,halfWidth*.30));drawPetal(g,-length*.10,-halfWidth*.80,halfWidth*.34,fade);drawPetal(g,length*.16,halfWidth*.76,halfWidth*.28,fade);drawPetal(g,length*.29,-halfWidth*.48,halfWidth*.20,fade);}
    private void drawPetal(Graphics2D g,double x,double y,double size,float fade){Path2D.Double petal=new Path2D.Double();petal.moveTo(x,y-size);petal.quadTo(x+size*.88,y-size*.45,x+size,y);petal.quadTo(x+size*.45,y+size*.78,x,y+size);petal.quadTo(x-size*.82,y+size*.42,x,y-size);petal.closePath();g.setColor(new Color(255,226,235,(int)(220*fade)));g.fill(petal);g.setColor(new Color(207,38,82,(int)(220*fade)));g.draw(petal);}
    @Override public void draw(Graphics2D g,Wielder w,CombatContext c){double x=w.x()+14,y=w.y()+14,a=weaponAngle(w),pivotX=x+Math.cos(a)*n("weapon.pivotForwardOffset",5),pivotY=y+n("weapon.pivotDownOffset",9);double length=n("weapon.bladeLength",126),sheathLength=n("weapon.sheathedLength",104),thickness=n("weapon.bladeThickness",20);double turnProgress=bladeTurnProgressForDraw();drawPivotSprite(g,sheath,pivotX,pivotY,a,sheathLength,n("weapon.sheathThickness",24),n("weapon.sheathPivotX",.90));drawPivotSprite(g,bladeBody,pivotX,pivotY,a+Math.PI*turnProgress,length,thickness,n("weapon.bladePivotX",.73));drawSlash(g,x,y);drawUltimateSlashes(g);drawUltimateBurst(g);}
    @Override public void drawTop(Graphics2D g,Wielder w,CombatContext c){double x=w.x()+14,y=w.y()+14,a=weaponAngle(w),pivotX=x+Math.cos(a)*n("weapon.pivotForwardOffset",5),pivotY=y+n("weapon.pivotDownOffset",9);drawGuard(g,pivotX,pivotY,a,n("weapon.bladeLength",126),n("weapon.bladeThickness",20));if(ultimatePhase==UltimatePhase.FINISHER){double start=n("ultimate.flashStart",ULTIMATE_FLASH_START),duration=n("ultimate.flashDuration",ULTIMATE_FLASH_SECONDS),fade=Math.max(0,1-Math.abs(ultimateTimer-(start+duration*.5))/(duration*.5));if(fade>0){var composite=g.getComposite();g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)(.92*fade)));g.setColor(Color.WHITE);g.fillRect((int)c.cameraX(),(int)c.cameraY(),GamePanel.GAME_WIDTH+1,GamePanel.GAME_HEIGHT+1);g.setComposite(composite);}}}
    private void drawUltimateSlashes(Graphics2D g){for(UltimateSlash slash:ultimateSlashes){double fadeDuration=n("ultimate.finisherSlashFadeDuration",.35),alpha=slash.finisher?Math.min(1,slash.life/Math.max(.001,fadeDuration)):Math.max(0,slash.life/Math.max(.001,slash.duration));BufferedImage sprite=slash.finisher&&ultimateFinisherSlash!=null?ultimateFinisherSlash:!slash.finisher&&ultimateBarrageSlash!=null?ultimateBarrageSlash:ultimateSlashFrames.isEmpty()?null:ultimateSlashFrames.get(Math.min(slash.frame,ultimateSlashFrames.size()-1));if(sprite!=null){AffineTransform old=g.getTransform();var composite=g.getComposite();RenderingHints hints=g.getRenderingHints();try{g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)alpha));g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(slash.x,slash.y);g.rotate(slash.angle);double scale=slash.finisher?n("ultimate.finisherSlashScale",ULTIMATE_FINISHER_SLASH_SCALE):n("ultimate.barrageSlashScale",1.12);int width=(int)(n(slash.finisher?"ultimate.finisherSlashWidth":"ultimate.slashWidth",slash.finisher?320:235)*scale*(slash.finisher?n("ultimate.finisherSlashWidthScale",ULTIMATE_FINISHER_SLASH_WIDTH_SCALE):1.0)),height=(int)(n(slash.finisher?"ultimate.finisherSlashHeight":"ultimate.slashHeight",slash.finisher?74:44)*scale);g.drawImage(sprite,-width/2,-height/2,width,height,null);}finally{g.setTransform(old);g.setComposite(composite);g.setRenderingHints(hints);}}else{var old=g.getPaint();var stroke=g.getStroke();double scale=slash.finisher?n("ultimate.finisherSlashScale",ULTIMATE_FINISHER_SLASH_SCALE):1,widthScale=slash.finisher?n("ultimate.finisherSlashWidthScale",ULTIMATE_FINISHER_SLASH_WIDTH_SCALE):1,length=slash.finisher?n("ultimate.finisherSlashWidth",320)*scale*widthScale:180;g.setPaint(new GradientPaint((float)(slash.x-Math.cos(slash.angle)*length/2),(float)(slash.y-Math.sin(slash.angle)*length/2),new Color(255,70,110,0),(float)(slash.x+Math.cos(slash.angle)*length/2),(float)(slash.y+Math.sin(slash.angle)*length/2),new Color(255,235,240,(int)(220*alpha))));g.setStroke(new BasicStroke(slash.finisher?Math.max(3,(float)n("ultimate.finisherSlashHeight",74)*.12f*(float)scale):3,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(new Line2D.Double(slash.x-Math.cos(slash.angle)*length/2,slash.y-Math.sin(slash.angle)*length/2,slash.x+Math.cos(slash.angle)*length/2,slash.y+Math.sin(slash.angle)*length/2));g.setPaint(old);g.setStroke(stroke);}}}
    private double bladeTurnProgress(){if(!attackAnimationActive)return 0;double windup=n("attack.windup",.12),active=n("attack.active",.4),recovery=n("attack.recovery",.5);if(attackAnimationTime<windup)return easeOut(attackAnimationTime/Math.max(.001,windup));double recoveryStart=windup+active;if(attackAnimationTime<recoveryStart)return 1;return 1-easeIn((attackAnimationTime-recoveryStart)/Math.max(.001,recovery));}
    private double weaponAngle(Wielder w){return ultimatePhase!=UltimatePhase.END?ultimateAngle:qAnimationActive?dashAngle:aim(w);}
    private double bladeTurnProgressForDraw(){if(ultimatePhase==UltimatePhase.FINISHER)return Math.max(0,1-easeIn(ultimateTimer/Math.max(.001,n("ultimate.sheatheDuration",ULTIMATE_SHEATHE_SECONDS))));if(ultimatePhase!=UltimatePhase.END)return 1;if(qAnimationActive)return qBladeTurnProgress();return bladeTurnProgress();}
    private double qBladeTurnProgress(){double duration=n("skill.dashDuration",.16),lock=n("skill.postDashLock",.15);if(qAnimationTime<duration)return easeOut(qAnimationTime/Math.max(.001,duration));if(qAnimationTime<duration+lock)return 1-easeIn((qAnimationTime-duration)/Math.max(.001,lock));return 0;}
    private double easeOut(double t){t=Math.max(0,Math.min(1,t));return 1-(1-t)*(1-t);}
    private double easeIn(double t){t=Math.max(0,Math.min(1,t));return t*t;}
    private void drawPivotSprite(Graphics2D g,BufferedImage image,double pivotX,double pivotY,double angle,double length,double thickness,double pivotFraction){if(image==null)return;double scale=Math.min(length/image.getWidth(),thickness/image.getHeight());int drawWidth=(int)Math.round(image.getWidth()*scale),drawHeight=(int)Math.round(image.getHeight()*scale);AffineTransform old=g.getTransform();RenderingHints hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(pivotX,pivotY);g.rotate(angle);g.drawImage(image,(int)Math.round(-drawWidth*pivotFraction),(int)Math.round(-drawHeight*.5),drawWidth,drawHeight,null);}finally{g.setTransform(old);g.setRenderingHints(hints);}}
    private void drawGuard(Graphics2D g,double pivotX,double pivotY,double angle,double bladeLength,double bladeThickness){if(guard==null||blade==null)return;double scale=Math.min(bladeLength/blade.getWidth(),bladeThickness/blade.getHeight());int drawWidth=(int)Math.round(guard.getWidth()*scale),drawHeight=(int)Math.round(guard.getHeight()*scale);AffineTransform old=g.getTransform();RenderingHints hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(pivotX,pivotY);g.rotate(angle);g.drawImage(guard,-drawWidth/2,-drawHeight/2,drawWidth,drawHeight,null);}finally{g.setTransform(old);g.setRenderingHints(hints);}}
    private void drawSlash(Graphics2D g,double x,double y){if(bladeVisible<=0)return;double radius=n(hitIndex<3?"attack.visualRadius":"attack.thrustRange",hitIndex<3?76:138),p=Math.max(0,Math.min(1,bladeVisible/n("attack.visualSeconds",.22))),cx=x+Math.cos(slashAngle)*radius*.52,cy=y+Math.sin(slashAngle)*radius*.52;BufferedImage fx=hitIndex<3?slashFx:(horizontalSlashFx!=null?horizontalSlashFx:slashFx);if(fx!=null){AffineTransform old=g.getTransform();var composite=g.getComposite();RenderingHints hints=g.getRenderingHints();try{g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)p));g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(cx,cy);g.rotate(slashAngle);boolean arcSlash=hitIndex<3;int width=(int)n(arcSlash?"attack.slashWidth":"attack.horizontalSlashWidth",158),height=(int)n(arcSlash?"attack.slashHeight":"attack.horizontalSlashHeight",arcSlash?112:48);g.drawImage(fx,-width/2,-height/2,width,height,null);}finally{g.setTransform(old);g.setComposite(composite);g.setRenderingHints(hints);}return;}Color old=g.getColor();var oldStroke=g.getStroke();g.setColor(new Color(191,36,56,125));g.setStroke(new BasicStroke(4));g.draw(new Arc2D.Double(x-radius,y-radius,radius*2,radius*2,Math.toDegrees(-slashAngle)-25,50,Arc2D.OPEN));g.setColor(old);g.setStroke(oldStroke);}
    private void advanceDash(double dt, Wielder w, CombatContext c) {
        if (!dashActive) return;
        double duration = n("skill.dashDuration", .16), distance = n("skill.dashDistance", 156);
        dashElapsed = Math.min(duration, dashElapsed + dt);
        double desiredTravel = distance * dashElapsed / Math.max(.001, duration);
        double dirX = Math.cos(dashAngle), dirY = Math.sin(dashAngle);
        while (!dashStopped && dashTravelled + 1e-6 < desiredTravel) {
            double step = Math.min(n("skill.collisionStep", 4), desiredTravel - dashTravelled);
            double oldX = w.x() + 14, oldY = w.y() + 14;
            double nextX = oldX + dirX * step, nextY = oldY + dirY * step;
            if (!c.canStand(nextX + 2, nextY + 2, 12)) {
                dashStopped = true;
                addAfterimage(oldX, oldY, dashAngle);
                break;
            }
            c.control().teleport(nextX - 14, nextY - 14);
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
    private void checkDashHit(double x1,double y1,double x2,double y2,CombatContext c){double dx=x2-x1,dy=y2-y1,length2=dx*dx+dy*dy;for(CombatTarget target:c.targets()){if(!target.isAlive()||dashHitTargets.contains(target))continue;double t=length2==0?0:((target.x()-x1)*dx+(target.y()-y1)*dy)/length2;t=Math.max(0,Math.min(1,t));double px=x1+t*dx,py=y1+t*dy,r=target.radius()+n("skill.hitRadius",13),ox=target.x()-px,oy=target.y()-py;if(ox*ox+oy*oy<=r*r){dashHitTargets.add(target);c.hitSakura(target,new DamageInfo(n("skill.damage",24),name()+" · Quick Draw",DamageInfo.DamageType.PHYSICAL));c.burstPalette(target.x(),target.y(),12,new Color(255,91,136),new Color(255,205,154),new Color(255,248,222));c.hitStop(n("skill.hitStop",.05));}}}
    private void finishDash(Wielder w,CombatContext c){if(dashFinished)return;dashFinished=true;dashActive=false;keepDashOutsideTarget(w,c);double cx=w.x()+14,cy=w.y()+14;addAfterimage(cx,cy,dashAngle);c.burstPalette(cx,cy,10,new Color(198,43,81),new Color(255,147,167),new Color(255,230,194));if(pendingDashStep<3)comboWindowRemaining=n("skill.comboWindow",1.5);else thirdCooldownPending=true;}
    private void keepDashOutsideTarget(Wielder w,CombatContext c){CombatTarget target=c.target();if(target==null)return;double cx=w.x()+14,cy=w.y()+14,clearance=target.radius()+n("skill.playerRadius",13)+1,dx=cx-target.x(),dy=cy-target.y();if(dx*dx+dy*dy>=clearance*clearance)return;double dirX=Math.cos(dashAngle),dirY=Math.sin(dashAngle),projection=(target.x()-(dashStartX+14))*dirX+(target.y()-(dashStartY+14))*dirY,travel=n("skill.dashDistance",156),margin=n("skill.worldMargin",14);double[] candidates={projection+clearance,Math.max(0,projection-clearance)};for(double candidate:candidates){if(candidate>travel+clearance)continue;double x=dashStartX+14+dirX*candidate,y=dashStartY+14+dirY*candidate;if(x>=margin&&x<=c.worldWidth()-margin&&y>=margin&&y<=c.worldHeight()-margin&&c.canStand(x+2,y+2,12)){c.control().teleport(x-14,y-14);return;}}}
    private void addAfterimage(double x,double y,double angle){afterimages.add(new Afterimage(x,y,angle,n("skill.afterimageLife",.18)));}
    private boolean startUltimate(Wielder w,CombatContext c){if(!ultimate.ready())return false;defeatedUltimateTargets.clear();double cursorX=w.aimX(),cursorY=w.aimY();CombatTarget selected=null;double best=n("ultimate.targetRange",ULTIMATE_TARGET_RANGE);for(CombatTarget candidate:c.targets()){if(!candidate.isAlive())continue;double distance=Math.hypot(candidate.aimX()-cursorX,candidate.aimY()-cursorY);if(distance<=best){best=distance;selected=candidate;}}if(selected==null||!ultimate.activate())return false;combo.cancelToCooldown();q.cancelToCooldown();attackAnimationActive=false;qAnimationActive=false;dashActive=false;bladeVisible=0;rootedUltimateTargets.clear();ultimateSlashes.clear();burstElapsed=0;ultimateBurstStarted=false;ultimateBurstDamageDone=false;ultimateTarget=selected;ultimateTargetLife=selected.deathRevision();ultimateTargetX=selected.x();ultimateTargetY=selected.y();ultimateAngle=Math.atan2(ultimateTargetY-(w.y()+14),ultimateTargetX-(w.x()+14));ultimateSlashCount=0;ultimateTimer=0;finisherDamageDone=false;ultimateDashBlocked=false;ultimatePhase=UltimatePhase.LOCK_ON;lockUltimateTarget(selected);c.control().lockMovement(n("ultimate.maximumDuration",ULTIMATE_MAX_DURATION));c.control().grantInvulnerability(n("ultimate.maximumDuration",ULTIMATE_MAX_DURATION));return true;}
    @Override public void onPause(Wielder w,CombatContext c){if(ultimatePhase!=UltimatePhase.END){endUltimate(c);ultimateSlashes.clear();afterimages.clear();}c.slowMotion(0,1);}
    private void updateUltimate(double dt,Wielder w,CombatContext c){if(ultimatePhase==UltimatePhase.END)return;c.control().lockMovement(dt+.04);c.control().grantInvulnerability(dt+.04);switch(ultimatePhase){case LOCK_ON->updateLockOn(dt,w,c);case DASH_IN->updateUltimateDash(dt,w,c);case BARRAGE->updateBarrage(dt,w,c);case FINISHER->updateFinisher(dt,c);case END->{}}}
    private void updateLockOn(double dt,Wielder w,CombatContext c){if(checkUltimateTargetDeath(w,c))return;ultimateTimer+=dt;ultimateAngle=Math.atan2(ultimateTarget.y()-(w.y()+14),ultimateTarget.x()-(w.x()+14));if(ultimateTimer>=n("ultimate.lockOnDuration",ULTIMATE_LOCK_ON_SECONDS))beginUltimateDash(w,c);}
    private void beginUltimateDash(Wielder w,CombatContext c){ultimatePhase=UltimatePhase.DASH_IN;ultimateTimer=0;ultimateDashBlocked=false;ultimateDashTravelled=0;nextUltimateAfterimageDistance=n("skill.afterimageSpacing",18);addAfterimage(w.x()+14,w.y()+14,ultimateAngle);}
    private void updateUltimateDash(double dt, Wielder w, CombatContext c) {
        if (checkUltimateTargetDeath(w, c)) return;
        ultimateTimer += dt;
        double cx = w.x() + 14, cy = w.y() + 14;
        double dx = ultimateTarget.x() - cx, dy = ultimateTarget.y() - cy;
        double distance = Math.hypot(dx, dy);
        double stop = ultimateTarget.radius() + n("ultimate.stopDistance", ULTIMATE_STOP_DISTANCE);
        if (distance <= stop + 1 || ultimateDashBlocked) { beginBarrage(); return; }
        ultimateAngle = Math.atan2(dy, dx);
        double remaining = Math.min(distance - stop, n("ultimate.dashSpeed", ULTIMATE_DASH_SPEED) * dt);
        double dirX = Math.cos(ultimateAngle), dirY = Math.sin(ultimateAngle);
        while (remaining > 1e-6) {
            double step = Math.min(n("ultimate.collisionStep", ULTIMATE_COLLISION_STEP), remaining);
            double oldX = w.x() + 14, oldY = w.y() + 14;
            double nextX = oldX + dirX * step, nextY = oldY + dirY * step;
            if (!c.canStand(nextX + 2, nextY + 2, 12)) { ultimateDashBlocked = true; break; }
            c.control().teleport(nextX - 14, nextY - 14);
            double moved = Math.hypot(w.x() + 14 - oldX, w.y() + 14 - oldY);
            ultimateDashTravelled += moved;
            if (moved < step - 1e-6) { ultimateDashBlocked = true; break; }
            if (ultimateDashTravelled >= nextUltimateAfterimageDistance) {
                addAfterimage(w.x() + 14, w.y() + 14, ultimateAngle);
                nextUltimateAfterimageDistance += n("skill.afterimageSpacing", 18);
            }
            remaining -= step;
        }
        double afterX = ultimateTarget.x() - (w.x() + 14), afterY = ultimateTarget.y() - (w.y() + 14);
        if (Math.hypot(afterX, afterY) <= stop + 1 || ultimateDashBlocked
                || ultimateTimer >= n("ultimate.dashMaxDuration", ULTIMATE_DASH_MAX_SECONDS)) beginBarrage();
    }
    private void beginBarrage(){ultimatePhase=UltimatePhase.BARRAGE;ultimateTimer=0;ultimateSlashCount=0;ultimateBurstStarted=false;ultimateBurstDamageDone=false;burstElapsed=0;nextUltimateSlashTime=n("ultimate.firstSlashInterval",ULTIMATE_BARRAGE_FIRST_INTERVAL);}
    private double nextUltimateSlashTime;
    private void updateBarrage(double dt,Wielder w,CombatContext c){if(checkUltimateTargetDeath(w,c))return;ultimateTimer+=dt;if(ultimateBurstStarted)burstElapsed=ultimateTimer-burstStartTimer;int slashCount=(int)n("ultimate.barrageSlashes",ULTIMATE_BARRAGE_SLASHES);while(ultimateSlashCount<slashCount&&ultimateTimer+1e-9>=nextUltimateSlashTime){if(!ultimateBurstStarted){ultimateBurstStarted=true;burstStartTimer=ultimateTimer;burstElapsed=0;}performBarrageSlash(c);ultimateSlashCount++;if(ultimateSlashCount==slashCount)applyUltimateBurstDamage(c);if(checkUltimateTargetDeath(w,c))return;if(ultimateSlashCount>=slashCount){beginFinisher(c);return;}double t=(double)(ultimateSlashCount-1)/Math.max(1,slashCount-1);nextUltimateSlashTime+=n("ultimate.firstSlashInterval",ULTIMATE_BARRAGE_FIRST_INTERVAL)+(n("ultimate.lastSlashInterval",ULTIMATE_BARRAGE_LAST_INTERVAL)-n("ultimate.firstSlashInterval",ULTIMATE_BARRAGE_FIRST_INTERVAL))*t;}}
    private void applyUltimateBurstDamage(CombatContext c){if(ultimateBurstDamageDone)return;ultimateBurstDamageDone=true;if(ultimateTarget!=null){ultimateTargetX=ultimateTarget.x();ultimateTargetY=ultimateTarget.y();c.hitSakura(ultimateTarget,new DamageInfo(n("ultimate.burstDamage",n("ultimate.barrageDamage",ULTIMATE_BARRAGE_DAMAGE)),name()+" · burst",DamageInfo.DamageType.PHYSICAL));c.shakeScreen(n("ultimate.burstShake",.45));c.burstPalette(ultimateTargetX,ultimateTargetY,24,new Color(255,225,235),new Color(255,78,124),new Color(183,16,60));}}
    private double burstDuration(){double duration=0;for(BurstFrame frame:ultimateBurstFrames)duration+=frame.duration;return duration>0?duration:.65;}
    private void drawUltimateBurst(Graphics2D g){if(!ultimateBurstStarted||ultimateBurstFrames.isEmpty()||(ultimatePhase!=UltimatePhase.BARRAGE&&(ultimatePhase!=UltimatePhase.FINISHER||ultimateBurstTailRemaining<=0)))return;double barrageDuration=0;int slashCount=(int)n("ultimate.barrageSlashes",ULTIMATE_BARRAGE_SLASHES);for(int i=0;i<Math.max(0,slashCount-1);i++){double t=(double)i/Math.max(1,slashCount-1);barrageDuration+=n("ultimate.firstSlashInterval",ULTIMATE_BARRAGE_FIRST_INTERVAL)+(n("ultimate.lastSlashInterval",ULTIMATE_BARRAGE_LAST_INTERVAL)-n("ultimate.firstSlashInterval",ULTIMATE_BARRAGE_FIRST_INTERVAL))*t;}double progress=Math.max(0,Math.min(1,burstElapsed/Math.max(.001,barrageDuration))),elapsed=progress*burstDuration();BufferedImage frame=ultimateBurstFrames.get(ultimateBurstFrames.size()-1).image;for(BurstFrame candidate:ultimateBurstFrames){if(elapsed<candidate.duration){frame=candidate.image;break;}elapsed-=candidate.duration;}if(frame==null)return;int width=(int)n("ultimate.burstWidth",220),height=(int)Math.round(width*(double)frame.getHeight()/Math.max(1,frame.getWidth()));RenderingHints hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.drawImage(frame,(int)(ultimateTargetX-width/2.0),(int)(ultimateTargetY-height/2.0),width,height,null);}finally{g.setRenderingHints(hints);}}
    private void performBarrageSlash(CombatContext c){ultimateTargetX=ultimateTarget.x();ultimateTargetY=ultimateTarget.y();double angle=ThreadLocalRandom.current().nextDouble(Math.PI*2);int frame=ultimateSlashCount%4;addUltimateSlash(ultimateTargetX,ultimateTargetY,angle,frame,false);c.hitSakura(ultimateTarget,new DamageInfo(n("ultimate.barrageDamage",ULTIMATE_BARRAGE_DAMAGE),name()+" · barrage",DamageInfo.DamageType.PHYSICAL));c.shakeScreen(n("ultimate.barrageShake",.07));}
    private boolean checkUltimateTargetDeath(Wielder w,CombatContext c){if(ultimateTarget==null||ultimateTarget.deathRevision()==ultimateTargetLife)return false;double oldX=ultimateTarget.x(),oldY=ultimateTarget.y();defeatedUltimateTargets.add(ultimateTarget);unlockUltimateTarget(ultimateTarget);if(selectNextUltimateTarget(oldX,oldY,w,c)){lockUltimateTarget(ultimateTarget);ultimateTargetX=ultimateTarget.x();ultimateTargetY=ultimateTarget.y();ultimateTargetLife=ultimateTarget.deathRevision();ultimateAngle=Math.atan2(ultimateTargetY-(w.y()+14),ultimateTargetX-(w.x()+14));return false;}ultimateTarget=null;ultimateTargetX=oldX;ultimateTargetY=oldY;beginFinisher(c);return true;}
    private boolean selectNextUltimateTarget(double fromX,double fromY,Wielder w,CombatContext c){CombatTarget closest=null;double best=n("ultimate.retargetRange",ULTIMATE_RETARGET_RANGE);for(CombatTarget candidate:c.targets()){if(!candidate.isAlive()||defeatedUltimateTargets.contains(candidate))continue;double distance=Math.hypot(candidate.x()-fromX,candidate.y()-fromY);if(distance<=best){best=distance;closest=candidate;}}ultimateTarget=closest;if(closest==null)return false;ultimateTargetLife=closest.deathRevision();return true;}
    private void lockUltimateTarget(CombatTarget target){if(target==null||target.crowdControlImmune())return;target.apply(new entity.combat.StatusEffect(entity.combat.StatusEffect.Type.ROOTED,n("ultimate.maximumDuration",4.0),1));target.apply(new entity.combat.StatusEffect(entity.combat.StatusEffect.Type.STUNNED,n("ultimate.maximumDuration",4.0),1));rootedUltimateTargets.add(target);}
    private void unlockUltimateTarget(CombatTarget target){if(target==null)return;target.removeStatus(entity.combat.StatusEffect.Type.ROOTED);target.removeStatus(entity.combat.StatusEffect.Type.STUNNED);rootedUltimateTargets.remove(target);}
    private void beginFinisher(CombatContext c){if(ultimatePhase==UltimatePhase.FINISHER||ultimatePhase==UltimatePhase.END)return;ultimatePhase=UltimatePhase.FINISHER;ultimateTimer=0;ultimateBurstTailRemaining=ultimateBurstStarted?.025:0;finisherDamageDone=false;c.slowMotion(n("ultimate.slowMotionDuration",ULTIMATE_SLOW_SECONDS),n("ultimate.slowMotionFactor",ULTIMATE_SLOW_FACTOR));}
    private void updateFinisher(double dt,CombatContext c){ultimateTimer+=dt;ultimateBurstTailRemaining=Math.max(0,ultimateBurstTailRemaining-dt);if(!finisherDamageDone&&ultimateTimer>=n("ultimate.finisherDamageAt",ULTIMATE_FINISHER_DAMAGE_AT)){finisherDamageDone=true;c.control().setCameraZoom(.9,.18);c.control().flashScreen(n("ultimate.flashDuration",1.0),.92);addUltimateSlash(ultimateTargetX,ultimateTargetY,ultimateAngle,4,true);DamageInfo finisher=new DamageInfo(n("ultimate.finisherDamage",ULTIMATE_FINISHER_DAMAGE),name()+" · finisher",DamageInfo.DamageType.PHYSICAL);DirectionalHitbox hitbox=new DirectionalHitbox(ultimateTargetX,ultimateTargetY,ultimateAngle,n("ultimate.finisherHitboxLength",ULTIMATE_FINISHER_HITBOX_LENGTH),n("ultimate.finisherHitboxWidth",ULTIMATE_FINISHER_HITBOX_WIDTH));Set<CombatTarget> finisherHits=Collections.newSetFromMap(new IdentityHashMap<>());for(CombatTarget target:c.targets()){if(!defeatedUltimateTargets.contains(target)&&hitbox.intersects(target.x(),target.y(),target.radius())){c.hitSakura(target,finisher);finisherHits.add(target);}}double radius=n("ultimate.aoeRadius",ULTIMATE_AOE_RADIUS);for(CombatTarget target:c.targets()){if(finisherHits.contains(target)||defeatedUltimateTargets.contains(target))continue;if(Math.hypot(target.x()-ultimateTargetX,target.y()-ultimateTargetY)<=radius+target.radius())c.hitSakura(target,new DamageInfo(n("ultimate.aoeDamage",ULTIMATE_AOE_DAMAGE),name()+" · finisher AOE",DamageInfo.DamageType.PHYSICAL));}c.shakeScreen(n("ultimate.finisherShake",ULTIMATE_FINISHER_SHAKE),2.0);c.burstPalette(ultimateTargetX,ultimateTargetY,32,new Color(255,238,241),new Color(255,81,120),new Color(170,18,55));}if(ultimateTimer>=n("ultimate.finisherDuration",ULTIMATE_FINISHER_DURATION))endUltimate(c);}
    private void endUltimate(CombatContext c){for(CombatTarget target:new ArrayList<>(rootedUltimateTargets))unlockUltimateTarget(target);ultimateTarget=null;ultimatePhase=UltimatePhase.END;ultimateTimer=0;c.control().unlockMovement();c.control().clearInvulnerability();c.control().setCameraZoom(1,.3);ultimate.beginCooldown(n("ultimate.cooldown",ULTIMATE_COOLDOWN));}
    private void addUltimateSlash(double x,double y,double angle,int frame,boolean finisher){double duration=finisher?n("ultimate.finisherSlashHold",1.0)+n("ultimate.finisherSlashFadeDuration",.35):n("ultimate.slashDuration",ULTIMATE_SLASH_LIFE);ultimateSlashes.add(new UltimateSlash(x,y,angle,frame,finisher,duration));}
    private static final class DirectionalHitbox implements entity.combat.Hitbox{private final double x,y,angle,halfLength,halfWidth;DirectionalHitbox(double x,double y,double angle,double length,double width){this.x=x;this.y=y;this.angle=angle;halfLength=length/2;halfWidth=width/2;}@Override public boolean intersects(double px,double py,double radius){double dx=px-x,dy=py-y,along=dx*Math.cos(angle)+dy*Math.sin(angle),across=-dx*Math.sin(angle)+dy*Math.cos(angle);return Math.abs(along)<=halfLength+radius&&Math.abs(across)<=halfWidth+radius;}@Override public void draw(Graphics2D g){AffineTransform old=g.getTransform();try{g.translate(x,y);g.rotate(angle);g.setColor(new Color(255,70,110,50));g.fillRect((int)-halfLength,(int)-halfWidth,(int)(halfLength*2),(int)(halfWidth*2));g.setColor(new Color(255,220,235,220));g.drawRect((int)-halfLength,(int)-halfWidth,(int)(halfLength*2),(int)(halfWidth*2));}finally{g.setTransform(old);}}}
    private enum UltimatePhase{LOCK_ON,DASH_IN,BARRAGE,FINISHER,END}
    private static final class BurstFrame{final BufferedImage image;final double duration;BurstFrame(BufferedImage image,double duration){this.image=image;this.duration=duration;}}
    private static final class UltimateSlash{final double x,y,angle,duration;final int frame;final boolean finisher;double life;UltimateSlash(double x,double y,double angle,int frame,boolean finisher,double life){this.x=x;this.y=y;this.angle=angle;this.frame=frame;this.finisher=finisher;this.duration=life;this.life=life;}}
    private double aim(Wielder w){return Math.atan2(w.aimY()-(w.y()+14),w.aimX()-(w.x()+14));}
    private void strike(Wielder w,CombatContext c,int hit){double angle=aim(w);hitIndex=hit;bladeVisible=n("attack.visualSeconds",.22);if(hit<3){slashAngle=angle+(hit==1?-Math.toRadians(30):Math.toRadians(30));c.hitSakura(new SectorHitbox(w.x()+14,w.y()+14,n("attack.range",118),slashAngle,Math.toRadians(50)),new DamageInfo(n("attack.damage",14),name()+" · arc",DamageInfo.DamageType.PHYSICAL));}else{slashAngle=angle;c.hitSakura(new SectorHitbox(w.x()+14,w.y()+14,n("attack.thrustRange",92),angle,Math.toRadians(24)),new DamageInfo(n("attack.finisherDamage",22),name()+" · thrust",DamageInfo.DamageType.PHYSICAL));}energy=Math.min(maxEnergy(),energy+maxEnergy()*n("attack.energyGainPercent",.05));}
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
        DashComboSkill(){super("Quick Draw",0,n("skill.dashDuration",.16),n("skill.postDashLock",.15),0,0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){dashAngle=pendingDashAngle;dashStartX=w.x();dashStartY=w.y();dashElapsed=0;dashTravelled=0;nextAfterimageDistance=n("skill.afterimageSpacing",18);dashStopped=false;dashFinished=false;dashActive=true;qAnimationActive=true;qAnimationTime=0;dashHitTargets.clear();double duration=n("skill.dashDuration",.16);c.control().lockMovement(duration+n("skill.postDashLock",.15));c.control().grantInvulnerability(duration);double cx=w.x()+14,cy=w.y()+14;addAfterimage(cx,cy,dashAngle);c.burstPalette(cx,cy,8,new Color(158,35,72),new Color(255,123,153),new Color(255,235,193));}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){advanceDash(dt,w,c);}
    }
    private static final class Afterimage{final double x,y,angle;double life;Afterimage(double x,double y,double angle,double life){this.x=x;this.y=y;this.angle=angle;this.life=life;}}
    private final class Combo extends Skill{
        private double elapsed,nextHit;private int hits;
        Combo(){super("Triple Draw",n("attack.windup",.12),n("attack.active",.4),n("attack.recovery",.5),n("attack.cooldown",0),0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){elapsed=0;hits=1;nextHit=n("attack.hitInterval",.2);strike(w,c,hits);}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){elapsed+=dt;while(hits<3&&elapsed+1e-6>=nextHit){hits++;strike(w,c,hits);nextHit+=n("attack.hitInterval",.2);}}
    }
    private final class EmptySkill extends Skill{
        EmptySkill(String name,double cooldown){super(name,0,0,0,cooldown,0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){}
    }
}
