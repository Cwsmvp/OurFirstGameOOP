package entity.weapons;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import Main.GamePanel;

/** Lớp cơ sở cho vũ khí được vẽ theo góc ngắm của người chơi. */
public class Weapon {
    protected final GamePanel gp;
    protected BufferedImage sprite;
    protected String name;
    protected int damage;
    protected int attackSpeed;

    public Weapon(GamePanel gp) {
        this.gp = gp;
    }

    public void getWeaponImage() {
        // Vũ khí con tự nạp sprite của nó.
    }

    public void draw(Graphics2D g2, int playerCenterX, int playerCenterY, double angle) {
        // Vũ khí con tự định nghĩa cách vẽ.
    }
}
