package entity.weapons;

import entity.combat.CombatContext;
import entity.combat.Projectile;
import entity.combat.Wielder;
import entity.skill.Skill;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Properties;
import java.util.ArrayList;
import java.util.List;

/** First independent weapon implementation used to exercise the combat framework. */
public final class Bow extends Weapon {
    private final Properties data=loadData();
    private final List<Skill> skills=List.of(new BasicShot(),new FanShot(),new ArrowStorm());
    private final List<Projectile> projectiles=new ArrayList<>();
    private final BufferedImage sprite;
    private final BufferedImage arrowSprite;
    private double energy=0, volleyTimer;

    public Bow(){sprite=loadImage(data.getProperty("sprite","/Weapons/Bow/Sprite.png"));arrowSprite=loadImage(data.getProperty("projectile.sprite","/Weapons/Bow/Arrow.png"));}
    private BufferedImage loadImage(String resource){return WeaponResources.loadImage(Bow.class,resource,"Bow");}
    private Properties loadData(){return WeaponResources.loadProperties(Bow.class,"/data/weapons/bow.properties","Bow");}
    private double number(String key,double fallback){return WeaponResources.number(data,key,fallback);}
    @Override public String name(){return data.getProperty("weapon.name","Wood Bow");}
    @Override public List<Skill> skills(){return skills;}
    @Override public double energy(){return energy;}
    @Override public double maxEnergy(){return number("ultimate.energy.max",100);}
    @Override public void debugFillEnergy(){energy=maxEnergy();}
    public void addEnergy(double amount){energy=Math.min(maxEnergy(),energy+scaleEnergyGain(amount));}
    @Override public boolean cast(int slot,Wielder wielder){if(slot<0||slot>=skills.size())return false;Skill skill=skills.get(slot);if(!skill.ready()||energy<skill.energyCost())return false;energy-=skill.energyCost();return skill.activate();}
    @Override public void update(double dt,Wielder wielder,CombatContext context){for(Skill skill:skills)skill.update(dt,wielder,context);addEnergy(maxEnergy()*number("ultimate.passiveRegenPercentPerSecond",.75)*.01*dt);for(int i=projectiles.size()-1;i>=0;i--){Projectile p=projectiles.get(i);p.update(dt,context);if(!p.isActive())projectiles.remove(i);}}
    @Override public void draw(Graphics2D g,Wielder wielder,CombatContext context){
        if(sprite!=null){AffineTransform old=g.getTransform();RenderingHints oldHints=g.getRenderingHints();try{double angle=aimAngle(wielder),ux=Math.cos(angle),uy=Math.sin(angle),offset=number("weapon.drawOffset",19);int width=(int)number("weapon.drawWidth",18),height=(int)number("weapon.drawHeight",28);g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.translate(wielder.x()+14+ux*offset,wielder.y()+14+uy*offset);g.rotate(angle+number("weapon.baseAngle",Math.PI*1.5));g.drawImage(sprite,-width/2,-height/2,width,height,null);}finally{g.setTransform(old);g.setRenderingHints(oldHints);}}
        for(Projectile p:projectiles){p.draw(g);if(context.drawHitboxes())p.drawHitbox(g);}
    }
    private double aimAngle(Wielder w){return Math.atan2(w.aimY()-(w.y()+14),w.aimX()-(w.x()+14));}
    private double muzzleOffset(){return number("projectile.muzzleOffset",82);}
    private void shoot(Wielder w,double angle,double damage,CombatContext c,boolean homing){shoot(w,angle,damage,c,homing,1,1.5);}
    private void shoot(Wielder w,double angle,double damage,CombatContext c,boolean homing,double sizeScale){shoot(w,angle,damage,c,homing,sizeScale,1.5,0);}
    private void shoot(Wielder w,double angle,double damage,CombatContext c,boolean homing,double sizeScale,double lifetime){shoot(w,angle,damage,c,homing,sizeScale,lifetime,0);}
    private void shoot(Wielder w,double angle,double damage,CombatContext c,boolean homing,double sizeScale,double lifetime,double lateral){double cx=w.x()+14,cy=w.y()+14,ux=Math.cos(angle),uy=Math.sin(angle),muzzle=muzzleOffset(),mx=cx+ux*muzzle-Math.sin(angle)*lateral,my=cy+uy*muzzle+Math.cos(angle)*lateral;projectiles.add(new Projectile(mx,my,angle,number("projectile.speed",330),damage,arrowSprite,homing,sizeScale,lifetime));c.burstPalette(mx,my,5,new java.awt.Color(165,255,136),new java.awt.Color(104,250,230),new java.awt.Color(255,244,157));}
    private void shootTriad(Wielder w,double damage,CombatContext c,boolean homing,double scale,double lifetime){double angle=aimAngle(w),spread=Math.toRadians(60),spacing=number("projectile.triadSpacing",8);for(int i=-1;i<=1;i++)shoot(w,angle+i*spread,damage,c,homing,scale,lifetime,i*spacing);}
    private final class BasicShot extends Skill{
        BasicShot(){super("Bắn tên",number("attack.windup",.06),number("attack.active",.04),number("attack.recovery",.12),number("attack.cooldown",.32),0);}
        @Override protected void onActiveStart(Wielder w,CombatContext c){addEnergy(maxEnergy()*number("attack.energyGainPercent",.06));shoot(w,aimAngle(w),number("attack.damage",12),c,false);}
    }
    private final class FanShot extends Skill{
        private int arrowsFired;private double shotTimer;
        FanShot(){super("Đại tiễn truy kích",number("skill.windup",.18),number("skill.active",.30),number("skill.recovery",.22),number("skill.cooldown",3.2),maxEnergy()*number("skill.energyCostPercent",0));}
        @Override protected void onActiveStart(Wielder w,CombatContext c){arrowsFired=1;shotTimer=number("skill.arrowInterval",.10);fireQArrow(w,c,arrowsFired);}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){shotTimer-=dt;while(arrowsFired<3&&shotTimer<=0){arrowsFired++;fireQArrow(w,c,arrowsFired);shotTimer+=number("skill.arrowInterval",.10);}}
        private void fireQArrow(Wielder w,CombatContext c,int arrowNumber){double angle=aimAngle(w),baseSize=number("skill.arrowScale",5),size=arrowNumber<3?baseSize*number("skill.firstArrowsScaleMultiplier",.8):baseSize;shoot(w,angle,number("skill.damage",84),c,false,size,number("skill.projectileLifetime",3));double recoil=arrowNumber==3?number("skill.thirdArrowRecoil",3):number("skill.arrowRecoil",2);c.control().teleport(w.x()-Math.cos(angle)*recoil,w.y()-Math.sin(angle)*recoil);}
    }
    private final class ArrowStorm extends Skill{
        ArrowStorm(){super("Mưa tên",number("ultimate.windup",.2),number("ultimate.active",2.4),number("ultimate.recovery",.25),number("ultimate.cooldown",7.5),maxEnergy());}
        @Override protected void onActiveStart(Wielder w,CombatContext c){volleyTimer=number("ultimate.volleyInterval",.1);}
        @Override protected void onActiveUpdate(double dt,Wielder w,CombatContext c){volleyTimer-=dt;while(volleyTimer<=0){shootTriad(w,number("ultimate.damage",10),c,true,1,number("ultimate.projectileLifetime",3.0));volleyTimer+=number("ultimate.volleyInterval",.2);}}
    }
}
