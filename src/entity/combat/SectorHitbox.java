package entity.combat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;

/** Circular sector; direction and arc are stored in radians. */
public final class SectorHitbox implements Hitbox {
    private final double x,y,radius,direction,arc;
    public SectorHitbox(double x,double y,double radius,double direction,double arc){this.x=x;this.y=y;this.radius=radius;this.direction=direction;this.arc=arc;}
    @Override public boolean intersects(double px,double py,double targetRadius){double dx=px-x,dy=py-y,distance=Math.hypot(dx,dy);if(distance>radius+targetRadius)return false;if(distance<=targetRadius)return true;double angle=Math.atan2(dy,dx),delta=Math.atan2(Math.sin(angle-direction),Math.cos(angle-direction));return Math.abs(delta)<=arc/2;}
    @Override public void draw(Graphics2D g){int d=(int)(radius*2),sx=(int)(x-radius),sy=(int)(y-radius);g.setColor(new Color(255,80,50,55));g.fill(new Arc2D.Double(sx,sy,d,d,Math.toDegrees(-direction-arc/2),Math.toDegrees(arc),Arc2D.PIE));g.setColor(new Color(255,100,70,210));g.draw(new Arc2D.Double(sx,sy,d,d,Math.toDegrees(-direction-arc/2),Math.toDegrees(arc),Arc2D.PIE));}
}
