package entity.combat;

import java.awt.Color;
import java.awt.Graphics2D;

public final class CircleHitbox implements Hitbox {
    private final double x, y, radius;
    public CircleHitbox(double x, double y, double radius) { this.x = x; this.y = y; this.radius = radius; }
    @Override public boolean intersects(double px, double py, double targetRadius) {
        double dx = px - x, dy = py - y, reach = radius + targetRadius;
        return dx * dx + dy * dy <= reach * reach;
    }
    @Override public void draw(Graphics2D g) {
        g.setColor(new Color(255, 80, 50, 65));
        g.fillOval((int)(x-radius), (int)(y-radius), (int)(radius*2), (int)(radius*2));
        g.setColor(new Color(255, 100, 70, 210));
        g.drawOval((int)(x-radius), (int)(y-radius), (int)(radius*2), (int)(radius*2));
    }
}
