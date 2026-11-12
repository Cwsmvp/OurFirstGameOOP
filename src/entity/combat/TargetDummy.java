package entity.combat;

import java.awt.Color;
import java.awt.Graphics2D;

public final class TargetDummy {
    private static final Color SHADOW = new Color(0, 0, 0, 65);
    private static final Color STUNNED = new Color(130, 232, 116);
    private static final Color SLOWED = new Color(102, 190, 230);
    private static final Color NORMAL = new Color(190, 92, 73);
    private static final Color DETAIL = new Color(50, 30, 30);
    private static final Color[] DAMAGE_PALETTE = {
            new Color(255, 238, 130), new Color(255, 138, 93), new Color(113, 255, 202)
    };
    private double x = 625, y = 270, health = 300;
    private final StatusEffectManager statuses=new StatusEffectManager();
    private double direction = 1;
    private double knockbackX,knockbackY,knockbackRemaining;
    private long deathRevision;
    private boolean crowdControlImmune;
    public double x(){return x;} public double y(){return y;} public double radius(){return 15;} public double health(){return health;}
    public long deathRevision(){return deathRevision;} public boolean crowdControlImmune(){return crowdControlImmune;} public void setCrowdControlImmune(boolean immune){crowdControlImmune=immune;}
    public void update(double dt){statuses.update(dt);if(knockbackRemaining>0){double step=Math.min(dt,knockbackRemaining);x+=knockbackX*step;y+=knockbackY*step;knockbackRemaining-=step;x=Math.max(24,Math.min(936,x));y=Math.max(28,Math.min(512,y));}else if(!statuses.has(StatusEffect.Type.SLOW)&&!statuses.has(StatusEffect.Type.STUNNED)&&!statuses.has(StatusEffect.Type.ROOTED)){x+=direction*18*dt;if(x<500){x=500;direction=1;}else if(x>860){x=860;direction=-1;}}}
    public void damage(DamageInfo info, EffectManager effects){health-=info.amount();effects.damageNumber(this,x,y-18,info.amount());effects.hitSprite(x,y,18);effects.burstPalette(x,y,9,DAMAGE_PALETTE);if(health<=0){deathRevision++;health=300;}}
    public void apply(StatusEffect effect){statuses.apply(effect);}
    public void removeStatus(StatusEffect.Type type){statuses.remove(type);}
    public void knockback(double angle,double distance,double duration){double safe=Math.max(.01,duration);knockbackX=Math.cos(angle)*distance/safe;knockbackY=Math.sin(angle)*distance/safe;knockbackRemaining=safe;}
    public void draw(Graphics2D g){g.setColor(SHADOW);g.fillOval((int)x-18,(int)y+10,36,10);g.setColor(statuses.has(StatusEffect.Type.STUNNED)?STUNNED:statuses.has(StatusEffect.Type.SLOW)?SLOWED:NORMAL);g.fillRoundRect((int)x-12,(int)y-18,24,36,7,7);g.setColor(DETAIL);g.drawLine((int)x,(int)y-10,(int)x,(int)y+10);g.setColor(Color.WHITE);g.drawString("DUMMY  "+(int)health,(int)x-28,(int)y-28);}
}
