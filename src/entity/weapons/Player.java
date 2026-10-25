package entity.weapons;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;

import Main.GamePanel;
import Main.KeyHandler;
import Main.MouseHandler;

public class Player {
    GamePanel gp;
    KeyHandler keyH;
    MouseHandler mouseH;

    public int x, y, speed;
    public double angle;

    // Sprite Idle
    public BufferedImage idleSheet;
    public BufferedImage[] downFrames  = new BufferedImage[4];
    public BufferedImage[] upFrames    = new BufferedImage[4];
    public BufferedImage[] leftFrames  = new BufferedImage[4];
    public BufferedImage[] rightFrames = new BufferedImage[4];

    public String direction = "down";

    private int spriteCounter = 0;
    private int spriteNum = 0;

    // Vũ khí của Player (Cung cơ)
    public Weapon weapon;

    public Player(GamePanel gp, KeyHandler keyH, MouseHandler mouseH) {
        this.gp = gp;
        this.keyH = keyH;
        this.mouseH = mouseH;

        setDefaultValues();
        getPlayerImage();
        
        // Khởi tạo Cung
        weapon = new Weapon(gp);
    }

    public void setDefaultValues() {
        x = 100;
        y = 100;
        speed = 4;
    }

    public void getPlayerImage() {
        try {
            idleSheet = ImageIO.read(getClass().getResourceAsStream("/player/Idle.png"));

            int frameWidth = 16;
            int frameHeight = 16;

            for (int row = 0; row < 4; row++) {
                downFrames[row]  = idleSheet.getSubimage(0 * frameWidth, row * frameHeight, frameWidth, frameHeight);
                upFrames[row]    = idleSheet.getSubimage(1 * frameWidth, row * frameHeight, frameWidth, frameHeight);
                leftFrames[row]  = idleSheet.getSubimage(2 * frameWidth, row * frameHeight, frameWidth, frameHeight);
                rightFrames[row] = idleSheet.getSubimage(3 * frameWidth, row * frameHeight, frameWidth, frameHeight);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void update() {
        // 1. Di chuyển & Cập nhật hướng
        if (keyH.upPressed) { y -= speed; direction = "up"; }
        else if (keyH.downPressed) { y += speed; direction = "down"; }
        else if (keyH.leftPressed) { x -= speed; direction = "left"; }
        else if (keyH.rightPressed) { x += speed; direction = "right"; }

        // 2. Chuyển frame Animation Idle
        spriteCounter++;
        if (spriteCounter > 12) {
            spriteNum = (spriteNum + 1) % 4;
            spriteCounter = 0;
        }

        // 3. Tính góc ngắm Cung 360° theo chuột
        int centerX = x + gp.tileSize / 2;
        int centerY = y + gp.tileSize / 2;
        angle = Math.atan2(mouseH.mouseY - centerY, mouseH.mouseX - centerX);
    }

    public void draw(Graphics2D g2) {
        // 1. Vẽ Model Ninja
        BufferedImage currentFrame = null;
        switch (direction) {
            case "up":    currentFrame = upFrames[spriteNum];    break;
            case "down":  currentFrame = downFrames[spriteNum];  break;
            case "left":  currentFrame = leftFrames[spriteNum];  break;
            case "right": currentFrame = rightFrames[spriteNum]; break;
        }

        if (currentFrame != null) {
            g2.drawImage(currentFrame, x, y, gp.tileSize, gp.tileSize, null);
        }

        // 2. Vẽ Cung xoay 360° đè lên nhân vật
        int centerX = x + gp.tileSize / 2;
        int centerY = y + gp.tileSize / 2;
        if (weapon != null) {
            weapon.draw(g2, centerX, centerY, angle);
        }
    }
}
