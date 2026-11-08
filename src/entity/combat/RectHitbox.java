package entity.combat;

import java.awt.Color;
import java.awt.Graphics2D;

public final class RectHitbox implements Hitbox {
    private final double x,y,width,height;
    public RectHitbox(double x,double y,double width,double height){this.x=x;this.y=y;this.width=width;this.height=height;}
    @Override public boolean intersects(double px,double py,double radius){double cx=Math.max(x,Math.min(px,x+width)),cy=Math.max(y,Math.min(py,y+height)),dx=px-cx,dy=py-cy;return dx*dx+dy*dy<=radius*radius;}
    @Override public void draw(Graphics2D g){g.setColor(new Color(255,80,50,55));g.fillRect((int)x,(int)y,(int)width,(int)height);g.setColor(new Color(255,100,70,210));g.drawRect((int)x,(int)y,(int)width,(int)height);}
}
