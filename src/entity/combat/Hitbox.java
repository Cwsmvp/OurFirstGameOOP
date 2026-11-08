package entity.combat;

import java.awt.Graphics2D;

public interface Hitbox {
    boolean intersects(double x, double y, double radius);
    void draw(Graphics2D g);
}
