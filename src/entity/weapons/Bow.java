package entity.weapons;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import Main.GamePanel;

public class Bow extends Weapon {

    public Bow(GamePanel gp) {
        super(gp);
        this.name = "Wood Bow";
        this.damage = 10;
        this.attackSpeed = 20;
        getWeaponImage();
    }

    @Override
    public void getWeaponImage() {
        try (InputStream stream = openImage()) {
            sprite = ImageIO.read(stream);
            if (sprite == null) {
                throw new IOException("Sprite.png không phải là ảnh hợp lệ");
            }
        } catch (IOException e) {
            System.err.println("Không thể nạp res/Weapons/Bow/Sprite.png: " + e.getMessage());
        }
    }

    private InputStream openImage() throws IOException {
        InputStream stream = getClass().getResourceAsStream("/Weapons/Bow/Sprite.png");
        if (stream == null) stream = getClass().getResourceAsStream("/weapons/bow/Sprite.png");
        if (stream != null) return stream;

        Path path = Path.of("res", "Weapons", "Bow", "Sprite.png");
        if (Files.exists(path)) return Files.newInputStream(path);
        throw new IOException("không tìm thấy file tại " + path.toAbsolutePath());
    }

    @Override
    public void draw(Graphics2D g2, int playerCenterX, int playerCenterY, double angle) {
        if (sprite != null) {
            AffineTransform oldTransform = g2.getTransform();
            g2.translate(playerCenterX, playerCenterY);
            g2.rotate(angle);
            // Asset là cung 15x7, nên giữ đúng tỉ lệ khi phóng lên.
            int width = gp.tileSize / 2;
            int height = Math.max(1, width * sprite.getHeight() / sprite.getWidth());
            g2.drawImage(sprite, 10, -height / 2, width, height, null);
            g2.setTransform(oldTransform);
        }
    }
}
