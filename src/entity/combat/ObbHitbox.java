package entity.combat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;

/**
 * Oriented Bounding Box (hình chữ nhật xoay) cho hitbox thân gậy.
 * cx, cy: tâm OBB
 * halfLen: nửa chiều dài dọc trục gậy
 * halfW: nửa bề dày vuông góc trục gậy
 * angle: góc trục gậy (radian)
 */
public final class ObbHitbox implements Hitbox {
    private static final Color FILL_COLOR = new Color(255, 80, 50, 60);
    private static final Color BORDER_COLOR = new Color(255, 120, 70, 210);

    private double cx, cy;
    private double halfLen, halfW;
    private double angle;
    private double cosA, sinA;

    public ObbHitbox(double cx, double cy, double halfLen, double halfW, double angle) {
        set(cx, cy, halfLen, halfW, angle);
    }

    public void set(double cx, double cy, double halfLen, double halfW, double angle) {
        this.cx = cx;
        this.cy = cy;
        this.halfLen = halfLen;
        this.halfW = halfW;
        this.angle = angle;
        this.cosA = Math.cos(angle);
        this.sinA = Math.sin(angle);
    }

    public double cx() { return cx; }
    public double cy() { return cy; }
    public double halfLen() { return halfLen; }
    public double halfW() { return halfW; }
    public double angle() { return angle; }

    @Override
    public boolean intersects(double px, double py, double targetRadius) {
        double dx = px - cx;
        double dy = py - cy;
        double along = dx * cosA + dy * sinA;
        double across = -dx * sinA + dy * cosA;

        double clampedAlong = Math.max(-halfLen, Math.min(halfLen, along));
        double clampedAcross = Math.max(-halfW, Math.min(halfW, across));
        double diffAlong = along - clampedAlong;
        double diffAcross = across - clampedAcross;

        return diffAlong * diffAlong + diffAcross * diffAcross <= targetRadius * targetRadius;
    }

    @Override
    public void draw(Graphics2D g) {
        AffineTransform old = g.getTransform();
        try {
            g.translate(cx, cy);
            g.rotate(angle);
            g.setColor(FILL_COLOR);
            g.fillRect((int) Math.round(-halfLen), (int) Math.round(-halfW),
                    (int) Math.round(halfLen * 2), (int) Math.round(halfW * 2));
            g.setColor(BORDER_COLOR);
            g.drawRect((int) Math.round(-halfLen), (int) Math.round(-halfW),
                    (int) Math.round(halfLen * 2), (int) Math.round(halfW * 2));
        } finally {
            g.setTransform(old);
        }
    }
}
