package entity.weapons;

import entity.Facing;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class Bow extends Weapon {
    public Bow(int tileSize) {
        super(tileSize);
        name = "Wood Bow";
        damage = 10;
        attackSpeed = 20;
        loadImage();
    }

    private void loadImage() {
        String resourcePath = "/Weapons/Bow/Sprite.png";

        try (InputStream stream = openImage(resourcePath)) {
            sprite = ImageIO.read(stream);
            if (sprite == null) {
                throw new IOException(resourcePath + " không phải ảnh hợp lệ");
            }
        } catch (IOException exception) {
            System.err.println("Không thể nạp sprite cung: " + exception.getMessage());
        }
    }

    private InputStream openImage(String resourcePath) throws IOException {
        InputStream stream = Bow.class.getResourceAsStream(resourcePath);
        if (stream != null) {
            return stream;
        }
        Path filePath = Path.of("res", "Weapons", "Bow", "Sprite.png");
        if (Files.isRegularFile(filePath)) {
            return Files.newInputStream(filePath);
        }
        throw new IOException("Không tìm thấy " + resourcePath + " trên classpath hoặc tại "
                + filePath.toAbsolutePath());
    }

    @Override
    public void draw(Graphics2D graphics, int playerCenterX, int playerCenterY, Facing facing) {
        if (sprite == null) {
            return;
        }
        AffineTransform original = graphics.getTransform();
        try {
            int width = tileSize / 2;
            int height = Math.max(1, width * sprite.getHeight() / sprite.getWidth());
            double facingAngle = facing.bowAngle();
            int forwardDistance = tileSize / 2;
            int bowCenterX = playerCenterX + (int) Math.round(Math.cos(facingAngle) * forwardDistance);
            int bowCenterY = playerCenterY + (int) Math.round(Math.sin(facingAngle) * forwardDistance);

            // Giữ tâm cung ở trước mặt; xoay sprite thêm 180 độ quanh tâm đó.
            graphics.translate(bowCenterX, bowCenterY);
            graphics.rotate(facingAngle + Math.PI / 2 + Math.PI);
            graphics.drawImage(sprite, -width / 2, -height / 2, width, height, null);
        } finally {
            graphics.setTransform(original);
        }
    }
}
