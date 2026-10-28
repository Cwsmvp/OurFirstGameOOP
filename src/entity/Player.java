package entity;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;


import Main.GamePanel;
import Main.KeyHandler;
import Main.MouseHandler;

public class Player {
    GamePanel gp;
    KeyHandler keyH;
    MouseHandler mouseH;

    public int x, y, speed;
    private static final int WALK_SPEED = 4;
    private static final int RUN_SPEED = 6;
    // ===== Hệ thống máu và khiên =====
    public static final int MAX_HP = 200;
    public int hp = MAX_HP;

    public static final int MAX_SHIELD = MAX_HP / 2;
    public int shield = MAX_SHIELD;
    // dkien kích hoạt khiên 
    private boolean firstShieldActivated = false;
    // tải model khien
    

    // Sprite Sheet chứa trạng thái Idle
    public BufferedImage idleSheet;
    private BufferedImage shieldImage;

    // Mảng chứa 4 frame animation cho 4 hướng
    public BufferedImage[] downFrames  = new BufferedImage[4];
    public BufferedImage[] upFrames    = new BufferedImage[4];
    public BufferedImage[] leftFrames  = new BufferedImage[4];
    public BufferedImage[] rightFrames = new BufferedImage[4];

    // Hướng nhìn mặc định
    public String direction = "down";
    private final Weapon weapon;
    private double angle;

    // Bộ đếm thời gian chuyển đổi Frame Animation
    private int spriteCounter = 0;
    private int spriteNum = 0; // Chạy từ 0 đến 3 (4 frames)

    public Player(GamePanel gp, KeyHandler keyH, MouseHandler mouseH) {
        this.gp = gp;
        this.keyH = keyH;
        this.mouseH = mouseH;
        setDefaultValues();
        getPlayerImage();
        getShieldImage();
        weapon = new Bow(gp);
    }
        private void getShieldImage() {
       try (InputStream is = openPlayerImage("shield.png")) {
            if (is == null) {
                throw new IOException("Không tìm thấy shield.png");
            }

            shieldImage = ImageIO.read(is);
            } catch (IOException e) {
                System.err.println("Lỗi tải ảnh khiên: " + e.getMessage());
            }
        }

    public void setDefaultValues() {
        x = 100;
        y = 100;
        speed = WALK_SPEED;
        hp = MAX_HP;
        shield = MAX_HP / 2;
    }

    // Đọc file Idle.png và cắt thành các ô 32x32 pixel.
    // Idle.png là sprite sheet 4 cột x 4 dòng, kích thước 128x128.
    public void getPlayerImage() {
        final int frameWidth = 32;
        final int frameHeight = 32;

        try (InputStream imageStream = openPlayerImage("Idle.png"))  {
            idleSheet = ImageIO.read(imageStream);
            if (idleSheet == null) {
                throw new IOException("File Idle.png không phải là ảnh hợp lệ.");
            }

            if (idleSheet.getWidth() < frameWidth * 4 || idleSheet.getHeight() < frameHeight * 4) {
                throw new IOException("Idle.png phải có kích thước tối thiểu 64x64 pixel.");
            }

            // Cắt 4 frame cho mỗi hướng: 4 cột, 4 dòng.
            for (int row = 0; row < 4; row++) {
                downFrames[row]  = idleSheet.getSubimage(0 * frameWidth, row * frameHeight, frameWidth, frameHeight);
                upFrames[row]    = idleSheet.getSubimage(1 * frameWidth, row * frameHeight, frameWidth, frameHeight);
                leftFrames[row]  = idleSheet.getSubimage(2 * frameWidth, row * frameHeight, frameWidth, frameHeight);
                rightFrames[row] = idleSheet.getSubimage(3 * frameWidth, row * frameHeight, frameWidth, frameHeight);
            }
        } catch (IOException e) {
            System.err.println("Không thể nạp res/player/Idle.png: " + e.getMessage());
            e.printStackTrace();
        }
    }
    private InputStream openPlayerImage(String fileName) throws IOException {
        InputStream s = getClass().getResourceAsStream("/player/" + fileName);
        if (s != null) return s;

        s = getClass().getResourceAsStream("/res/player/" + fileName);
        if (s != null) return s;

        Path filePath = Path.of("res", "player", fileName);
        if (Files.exists(filePath)) return Files.newInputStream(filePath);

        throw new IOException("Không tìm thấy ảnh: " + filePath.toAbsolutePath());
    }

    public void update() {
        // 1. Di chuyển nhân vật & Cập nhật hướng nhìn
        speed = keyH.shiftPressed ? RUN_SPEED : WALK_SPEED;

        if (keyH.upPressed) {
            y -= speed;
            direction = "up";
        } else if (keyH.downPressed) {
            y += speed;
            direction = "down";
        } else if (keyH.leftPressed) {
            x -= speed;
            direction = "left";
        } else if (keyH.rightPressed) {
            x += speed;
            direction = "right";
        }

        // 2. Chuyển frame Idle liên tục (mỗi 12 ticks ~ 0.2 giây đổi 1 hình nhún)
        spriteCounter++;
        if (spriteCounter > 12) {
            spriteNum = (spriteNum + 1) % 4; // Tự động lặp lại 0 -> 1 -> 2 -> 3 -> 0
            spriteCounter = 0;
        }

        int centerX = x + gp.tileSize / 2;
        int centerY = y + gp.tileSize / 2;
        angle = Math.atan2(mouseH.mouseY - centerY, mouseH.mouseX - centerX);
    }
    public void takeDamage(int damage) {
        if (damage <= 0 || hp <= 0) {
            return;
        }

        // Khiên hấp thụ sát thương trước
        int absorbedDamage = Math.min(shield, damage);
        shield -= absorbedDamage;

        // Phần sát thương còn lại trừ vào máu
        int remainingDamage = damage - absorbedDamage;
        hp = Math.max(0, hp - remainingDamage);

        // Kích hoạt khiên bổ sung khi máu dưới 50%
        if (hp < MAX_HP / 2 && !firstShieldActivated) {
            firstShieldActivated = true;
            shield = MAX_HP / 2;

            System.out.println("Khiên đã kích hoạt!");
        }
}

    public void draw(Graphics2D g2) {
        // Vẽ lớn hơn ô game một chút nhưng vẫn căn giữa trong ô.
        final int drawSize = gp.tileSize + 28;
        final int drawOffset = (drawSize - gp.tileSize) / 2;
        // 1. Vẽ khiên trước để nhân vật nằm bên trong
        if (shield > 0 && shieldImage != null) {
            int centerX = x + gp.tileSize / 2;
            int centerY = y + gp.tileSize / 2;

            int shieldSize = drawSize + 8;
            int shieldX = centerX - shieldSize / 2;
            int shieldY = centerY - shieldSize / 2;

            g2.drawImage(
                shieldImage,
                shieldX,
                shieldY,
                shieldSize,
                shieldSize,
                null
            );
        }
        // 1. Chọn frame Idle tương ứng với hướng hiện tại
        BufferedImage currentFrame = null;
        switch (direction) {
            case "up":    currentFrame = upFrames[spriteNum];    break;
            case "down":  currentFrame = downFrames[spriteNum];  break;
            case "left":  currentFrame = leftFrames[spriteNum];  break;
            case "right": currentFrame = rightFrames[spriteNum]; break;
        }

        

        // 2. Vẽ Model Ninja lên màn hình GamePanel
        if (currentFrame != null) {
            g2.drawImage(currentFrame, x - drawOffset, y - drawOffset,
                    drawSize, drawSize, null);
        } else {
            // Hiển thị dự phòng nếu chưa đọc được ảnh
            g2.setColor(Color.CYAN);
            g2.fillOval(x - drawOffset, y - drawOffset, drawSize, drawSize);
        }
        //  Vẽ khiên hình tròn nếu khiên còn điểm
        
        weapon.draw(g2, x + gp.tileSize / 2, y + gp.tileSize / 2, angle);
    }
}
