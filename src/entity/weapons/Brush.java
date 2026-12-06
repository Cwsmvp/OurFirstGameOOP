package entity.weapons;

import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;
import entity.combat.StatusEffect;
import entity.combat.Wielder;
import entity.skill.Skill;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ThreadLocalRandom;

/** Calligraphy brush weapon: ink shots, a defensive burning ward, and a rooted burn seal. */
public final class Brush extends Weapon {
    private final Properties data=loadData();
    private final List<Skill> skills=List.of(new InkStroke(),new SyllableWard(),new ErasureSeal());
    private final List<InkBolt> bolts=new ArrayList<>();
    private final List<InkParticle> qInkParticles=new ArrayList<>();
    private final BufferedImage brush,inkStroke,ultimateGlyph,ultimateCage,qGlyph,projectileGlyph;
    private final List<BufferedImage> flameFrames,shieldFrames,circleFrames;
    private double energy,visualTime,swipeRemaining;

    public Brush(){brush=loadImage("sprite");inkStroke=loadImage("effect.strokes");ultimateGlyph=loadImage("ultimate.glyph");ultimateCage=loadImage("ultimate.cage");qGlyph=loadImage("skill.glyph");projectileGlyph=loadImage("projectile.sprite");flameFrames=loadGif("effect.flame");shieldFrames=loadGif("effect.shield");circleFrames=loadGif("effect.circle");}
    @Override public String name(){return data.getProperty("weapon.name","Bút Thư Pháp");}
    @Override public List<Skill> skills(){return skills;}
    @Override public double energy(){return energy;}
    @Override public double maxEnergy(){return n("ultimate.energy.max",100);}
    @Override public void debugFillEnergy(){energy=maxEnergy();}
    @Override public boolean cast(int slot,Wielder w){if(slot<0||slot>=skills.size())return false;Skill s=skills.get(slot);if(!s.ready()||energy<s.energyCost())return false;energy-=s.energyCost();return s.activate();}
    @Override public void update(double dt,Wielder w,CombatContext c){
        visualTime+=dt;swipeRemaining=Math.max(0,swipeRemaining-dt);
        for(Skill skill:skills)skill.update(dt,w,c);
        energy=Math.min(maxEnergy(),energy+scaleEnergyGain(maxEnergy()*n("ultimate.passiveRegenPercentPerSecond",.5)*.01*dt));
        for(int i=bolts.size()-1;i>=0;i--){InkBolt bolt=bolts.get(i);bolt.update(dt,c);if(!bolt.active)bolts.remove(i);}
        for(int i=qInkParticles.size()-1;i>=0;i--){InkParticle particle=qInkParticles.get(i);particle.update(dt,c);if(!particle.active)qInkParticles.remove(i);}
    }
    @Override public void draw(Graphics2D g,Wielder w,CombatContext c){
        double cx=w.x()+14,cy=w.y()+14,angle=Math.atan2(w.aimY()-cy,w.aimX()-cx);
        if(brush!=null){AffineTransform old=g.getTransform();var hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(cx+Math.cos(angle)*n("weapon.offset",26),cy+Math.sin(angle)*n("weapon.offset",26));double swing=0;if(swipeRemaining>0){double p=Math.max(0,Math.min(1,1-swipeRemaining/n("attack.swipeDuration",.28)));swing=(p-.5)*n("attack.swipeAngle",1.45);}g.rotate(angle-Math.PI/2+swing);int width=(int)(n("weapon.width",20)*3),height=(int)(n("weapon.height",54)*3);g.drawImage(brush,-width/2,-height/2,width,height,null);}finally{g.setTransform(old);g.setRenderingHints(hints);}}
        for(InkBolt bolt:bolts)bolt.draw(g,c.drawHitboxes());
        for(InkParticle particle:qInkParticles)particle.draw(g);
        Skill ward=skills.get(1);if(ward.phase()==Skill.Phase.ACTIVE)drawWard(g,cx,cy,wardTime(ward),n("skill.radius",62),true);
        ErasureSeal seal=(ErasureSeal)skills.get(2);for(CombatTarget target:seal.lockedTargets){if(target==null)continue;if(seal.phase()==Skill.Phase.WINDUP)drawImage(g,ultimateCage,target.x(),target.y(),n("ultimate.radius",48)*5,n("ultimate.radius",48)*5);else if(seal.phase()==Skill.Phase.ACTIVE)drawSeal(g,target.x(),target.y(),seal.elapsed,n("ultimate.radius",48));}
    }
    @Override public void drawUnder(Graphics2D g,Wielder w,CombatContext c){ErasureSeal seal=(ErasureSeal)skills.get(2);if(seal.phase()==Skill.Phase.ACTIVE&&seal.elapsed>=n("ultimate.lockDuration",.5)+n("ultimate.glyphDuration",1))for(CombatTarget target:seal.lockedTargets)if(target!=null&&target.isAlive())drawGroundFire(g,target.x(),target.y()+14,n("ultimate.groundFireSize",138));}
    private double wardTime(Skill skill){return skill.phase()==Skill.Phase.ACTIVE?1:0;}
    private void drawWard(Graphics2D g,double x,double y,double t,double radius,boolean aroundPlayer){
        drawGif(g,circleFrames,x,y,radius*2.45,1.0);
        if(aroundPlayer)drawImage(g,qGlyph,x,y-radius-8,42,42);
    }
    private void drawSeal(Graphics2D g,double x,double y,double time,double radius){
        double burnStart=n("ultimate.lockDuration",.5)+n("ultimate.glyphDuration",.75);
        drawImage(g,ultimateCage,x,y,radius*5,radius*5);
        if(time>=n("ultimate.lockDuration",.5)&&time<burnStart)drawImage(g,ultimateGlyph,x,y,radius*3.0,radius*3.0);
        else if(time>=burnStart)drawGif(g,flameFrames,x,y-radius*.45,radius*2.6,1.0);
    }
    private void drawGroundFire(Graphics2D g,double x,double y,double size){drawGif(g,shieldFrames,x,y,size,1.0);}
    private void drawImage(Graphics2D g,BufferedImage image,double x,double y,double width,double height){if(image==null)return;var hints=g.getRenderingHints();try{g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.drawImage(image,(int)(x-width/2),(int)(y-height/2),(int)width,(int)height,null);}finally{g.setRenderingHints(hints);}}
    private void drawGlyph(Graphics2D g,String glyph,double x,double y,double size,Color color){
        Font old=g.getFont();Color oldColor=g.getColor();g.setFont(new Font("KaiTi",Font.BOLD,(int)size));int drawX=(int)(x-g.getFontMetrics().stringWidth(glyph)/2.0),drawY=(int)(y+g.getFontMetrics().getAscent()/2.8);g.setColor(new Color(20,20,20,210));g.drawString(glyph,drawX+1,drawY+2);g.setColor(color);g.drawString(glyph,drawX,drawY);g.setFont(old);g.setColor(oldColor);
    }
    private void drawGif(Graphics2D g,List<BufferedImage> frames,double x,double y,double size,double opacity){
        if(frames.isEmpty())return;int index=(int)(visualTime/0.07)%frames.size();BufferedImage frame=frames.get(index);var oldComposite=g.getComposite();var hints=g.getRenderingHints();try{g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)Math.max(0,Math.min(1,opacity))));g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.drawImage(frame,(int)(x-size/2),(int)(y-size/2),(int)size,(int)size,null);}finally{g.setComposite(oldComposite);g.setRenderingHints(hints);}
    }
    private double aimAngle(Wielder w){return Math.atan2(w.aimY()-(w.y()+14),w.aimX()-(w.x()+14));}
    private void shoot(Wielder w,CombatContext c,double damage){double a=aimAngle(w),cx=w.x()+14,cy=w.y()+14,px=-Math.sin(a),py=Math.cos(a);swipeRemaining=n("attack.swipeDuration",.28);for(int i=-1;i<=1;i++){double spread=(ThreadLocalRandom.current().nextDouble()*2-1)*n("attack.projectileSpread",.38),x=cx+Math.cos(a)*n("attack.muzzle",38)+px*i*n("attack.strokeSpacing",7),y=cy+Math.sin(a)*n("attack.muzzle",38)+py*i*n("attack.strokeSpacing",7);bolts.add(new InkBolt(x,y,a+spread,damage));}}
    private void burnTarget(CombatContext c,CombatTarget target,double seconds,double damage){if(target==null||!target.isAlive())return;c.hit(target,new DamageInfo(damage,"Calligraphy",DamageInfo.DamageType.MAGIC));target.apply(new StatusEffect(StatusEffect.Type.SLOW,seconds,.55));}
    private double n(String key,double fallback){return WeaponResources.number(data,key,fallback);}
    private String resource(String key){return data.getProperty(key,"");}
    private Properties loadData(){return WeaponResources.loadProperties(Brush.class,"/data/weapons/brush.properties","Brush");}
    private BufferedImage loadImage(String key){String path=resource(key);BufferedImage image=WeaponResources.loadImage(Brush.class,path,"Brush");if(image==null)return null;if(key.equals("effect.strokes")){int width=(int)(image.getWidth()/2.02),height=image.getHeight()/3;image=image.getSubimage(0,0,width,height);}return stripWhite(image);}
    private BufferedImage stripWhite(BufferedImage source){if(source==null)return null;BufferedImage out=new BufferedImage(source.getWidth(),source.getHeight(),BufferedImage.TYPE_INT_ARGB);for(int y=0;y<source.getHeight();y++)for(int x=0;x<source.getWidth();x++){int argb=source.getRGB(x,y),r=(argb>>16)&255,gg=(argb>>8)&255,b=argb&255;if(r>246&&gg>246&&b>246)argb&=0x00ffffff;out.setRGB(x,y,argb);}return out;}
    private List<BufferedImage> loadGif(String key){String path=resource(key);if(path.isBlank())return List.of();try{var stream=Brush.class.getResourceAsStream(path);ImageInputStream input=stream!=null?ImageIO.createImageInputStream(stream):ImageIO.createImageInputStream(Path.of("res"+path).toFile());if(input==null)return List.of();try(input){Iterator<ImageReader> readers=ImageIO.getImageReaders(input);if(!readers.hasNext())return List.of();ImageReader reader=readers.next();try{reader.setInput(input,false,false);List<BufferedImage> frames=new ArrayList<>();for(int i=0;i<reader.getNumImages(true);i++)frames.add(reader.read(i));return frames;}finally{reader.dispose();}}}catch(IOException ex){System.err.println("Brush animation unavailable ("+path+"): "+ex.getMessage());return List.of();}}

    private final class InkStroke extends Skill{
        InkStroke(){super("Mực loang",n("attack.windup",.08),n("attack.active",.05),n("attack.recovery",.14),n("attack.cooldown",.55),0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){energy=Math.min(maxEnergy(),energy+scaleEnergyGain(maxEnergy()*n("attack.energyGainPercent",.06)));shoot(w,c,n("attack.damage",14));}
    }
    private final class SyllableWard extends Skill{
        private double burnTimer;
        SyllableWard(){super("儒 · Hộ Mực",n("skill.windup",.2),n("skill.duration",4.5),n("skill.recovery",.2),n("skill.cooldown",8),0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){burnTimer=0;c.control().setDamageReduction(n("skill.damageReduction",.55),n("skill.duration",4.5));spawnQInk(w);}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){c.control().setDamageReduction(n("skill.damageReduction",.55),.15);burnTimer-=dt;if(burnTimer<=0){double cx=w.x()+14,cy=w.y()+14,radius=n("skill.radius",62);for(CombatTarget target:c.targets())if(target.isAlive()&&Math.hypot(target.x()-cx,target.y()-cy)<=radius+target.radius())burnTarget(c,target,n("skill.slowSeconds",1.2),n("skill.burnDamage",4));burnTimer+=n("skill.burnInterval",.55);}}
    }
    private void spawnQInk(Wielder w){qInkParticles.clear();double cx=w.x()+14,cy=w.y()+14,r=n("skill.inkParticleRadius",48);for(int i=0;i<12;i++){double angle=Math.PI*2*i/12.0;qInkParticles.add(new InkParticle(cx,cy,angle,r));}}
    private final class ErasureSeal extends Skill{
        private double elapsed,burnTimer;
        private final List<CombatTarget> lockedTargets=new ArrayList<>();
        ErasureSeal(){super("Phong Ấn · Mực Diệt",n("ultimate.windup",.45),n("ultimate.duration",5.25),n("ultimate.recovery",.4),n("ultimate.cooldown",12),maxEnergy());}
        @Override protected void onActiveStart(Wielder w,CombatContext c){elapsed=0;burnTimer=0;lockedTargets.clear();CombatTarget primary=c.target();if(primary==null)return;double radius=n("ultimate.radius",48);for(CombatTarget target:c.targets()){if(target==null||!target.isAlive())continue;if(target!=primary&&Math.hypot(target.x()-primary.x(),target.y()-primary.y())>radius*5)continue;lockedTargets.add(target);target.trapFor(n("ultimate.duration",5.25)+.1);if(lockedTargets.size()>=5)break;}for(CombatTarget target:lockedTargets)c.burstPalette(target.x(),target.y(),16,new Color(25,25,24),new Color(105,101,93),new Color(239,233,218));}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){double previous=elapsed;elapsed+=dt;double lock=n("ultimate.lockDuration",.5),burnStart=lock+n("ultimate.glyphDuration",.75);for(CombatTarget target:lockedTargets){if(target==null||!target.isAlive())continue;target.trapFor(Math.max(.05,n("ultimate.duration",5.25)-elapsed+.05));if(previous<lock&&elapsed>=lock)c.burstPalette(target.x(),target.y(),18,new Color(25,25,24),new Color(191,181,160),new Color(255,246,222));if(previous<burnStart&&elapsed>=burnStart){c.burstPalette(target.x(),target.y(),36,new Color(48,32,25),new Color(173,84,42),new Color(255,192,91),new Color(255,239,193));if(c.brushExecuteUltimate())c.hit(target,new DamageInfo(999999,name()+" · Kết Liễu",DamageInfo.DamageType.MAGIC));}}if(elapsed<burnStart)return;burnTimer-=dt;if(burnTimer<=0){for(CombatTarget target:lockedTargets)if(target!=null&&target.isAlive())burnTarget(c,target,.65,n("ultimate.burnDamage",9));burnTimer+=n("ultimate.burnInterval",.5);}}
    }
    private final class InkBolt{
        double x,y,vx,vy,life=3,age;final double damage,speed=n("projectile.speed",330);boolean active=true;
        InkBolt(double x,double y,double angle,double damage){this.x=x;this.y=y;this.damage=damage;vx=Math.cos(angle)*speed;vy=Math.sin(angle)*speed;}
        void update(double dt, CombatContext c) {
            CombatTarget target = c.target();
            age += dt;
            if (age >= n("projectile.homingDelay",.14) && target != null && target.isAlive()) {
                double desired = Math.atan2(target.y() - y, target.x() - x), current = Math.atan2(vy, vx);
                double diff = Math.atan2(Math.sin(desired - current), Math.cos(desired - current));
                current += Math.max(-n("projectile.turnRate", 8) * dt, Math.min(n("projectile.turnRate", 8) * dt, diff));
                vx = Math.cos(current) * speed;
                vy = Math.sin(current) * speed;
            }
            life -= dt;
            int steps = Math.max(1, (int) Math.ceil(speed * dt / 8));
            for (int step = 0; step < steps && active; step++) {
                double ox = x, oy = y;
                x += vx * dt / steps;
                y += vy * dt / steps;
                if (c.hitTerrain(x, y, damage)) { active = false; break; }
                double sx = x - ox, sy = y - oy, length = sx * sx + sy * sy;
                for (CombatTarget candidate : c.targets()) {
                    if (!candidate.isAlive()) continue;
                    double t = length == 0 ? 0 : Math.max(0, Math.min(1,
                            ((candidate.x() - ox) * sx + (candidate.y() - oy) * sy) / length));
                    double dx = candidate.x() - (ox + t * sx), dy = candidate.y() - (oy + t * sy);
                    double radius = candidate.radius() + n("projectile.hitRadius", 12) * 1.5;
                    if (dx * dx + dy * dy < radius * radius) {
                        burnTarget(c, candidate, n("attack.slowSeconds", 2.0), damage);
                        active = false;
                        break;
                    }
                }
            }
            if (life <= 0 || x < 0 || y < 0 || x > c.worldWidth() || y > c.worldHeight()) active = false;
        }
        void draw(Graphics2D g,boolean hitbox){double a=Math.atan2(vy,vx);AffineTransform old=g.getTransform();var hints=g.getRenderingHints();try{g.translate(x,y);g.rotate(a);g.scale(1.5,1.5);g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);if(projectileGlyph!=null){int width=(int)n("projectile.width",42),height=(int)n("projectile.height",31);g.drawImage(projectileGlyph,-width/2,-height/2,width,height,null);}else{g.setColor(new Color(28,28,28,220));g.fillOval(-16,-6,31,12);g.setColor(new Color(110,108,101,210));g.fillOval(-10,-3,22,6);if(inkStroke!=null)g.drawImage(inkStroke,-22,-9,44,18,null);}if(hitbox){g.setColor(Color.RED);g.drawOval(-12,-12,24,24);}}finally{g.setTransform(old);g.setRenderingHints(hints);}}
    }
    private final class InkParticle{
        double x,y,life=3.2,orbitAngle,orbitElapsed,centerX,centerY,orbitRadius;boolean active=true;
        InkParticle(double centerX,double centerY,double startAngle,double radius){this.centerX=centerX;this.centerY=centerY;orbitAngle=startAngle;orbitRadius=radius;x=centerX+Math.cos(startAngle)*radius;y=centerY+Math.sin(startAngle)*radius;}
        void update(double dt,CombatContext c){life-=dt;if(life<=0){active=false;return;}double orbitDuration=n("skill.inkOrbitDuration",.8);if(orbitElapsed<orbitDuration){orbitElapsed=Math.min(orbitDuration,orbitElapsed+dt);orbitAngle+=Math.PI*2*dt/orbitDuration;x=centerX+Math.cos(orbitAngle)*orbitRadius;y=centerY+Math.sin(orbitAngle)*orbitRadius;return;}CombatTarget target=c.target();if(target==null||!target.isAlive())return;double dx=target.x()-x,dy=target.y()-y,distance=Math.hypot(dx,dy);if(distance<target.radius()+8){burnTarget(c,target,.2,n("attack.damage",5));active=false;return;}if(distance>0){double step=Math.min(distance,n("skill.inkParticleSpeed",260)*dt);x+=dx/distance*step;y+=dy/distance*step;}}
        void draw(Graphics2D g){int alpha=(int)(210*Math.min(1,life/.25));g.setColor(new Color(25,25,24,alpha));g.fillOval((int)x-6,(int)y-6,12,12);g.setColor(new Color(177,170,153,alpha));g.fillRect((int)x-2,(int)y-2,4,4);}
    }
}
