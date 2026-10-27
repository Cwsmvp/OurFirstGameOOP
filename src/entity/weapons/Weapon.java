package entity.weapons;

import entity.Facing;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Vũ khí được vẽ theo hướng mặt của người chơi. */
public abstract class Weapon {
    protected final int tileSize;
    protected BufferedImage sprite;
    protected String name;
    protected int damage;
    protected int attackSpeed;

    protected Weapon(int tileSize) {
        this.tileSize = tileSize;
    }

    public abstract void draw(Graphics2D graphics, int playerCenterX, int playerCenterY, Facing facing);
}
