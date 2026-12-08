package map;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

import entity.Monster;
import entity.Player;
import entity.combat.EffectManager;
import entity.skill.Skill;
import entity.weapons.Weapon;
import entity.weapons.WeaponManager;
import item.Item;
import item.ItemBadgeRenderer;

/**
 * Quản lý toàn bộ hệ thống tương tác bản đồ với người chơi (Soul Knight style):
 * 1. Vật thể rơi (Loot Drops): Máu, Khiên, Năng lượng Ulti, Bùa Tốc Độ, Vàng, Bom bẫy nổ từ thùng & hòm gỗ vỡ.
 * 2. Bảo rương phòng (Interactive Chests): Xuất hiện ở giữa phòng khi dọn sạch quái (onRoomCleared).
 * 3. Suối Thần & Đài Tế (Interactive Shrines/Fountains): Hồi đầy máu/giáp hoặc ban phát trạng thái Cuồng Nộ.
 * 4. Tương tác địa hình theo tầng (Floor feedback): Bọt nước/băng trơn ở màn biển, lá cây ở màn rừng, tàn lửa ở màn nham thạch.
 * 5. Phím tương tác [E]: Hiển thị huy hiệu bấm phím mượt mà khi đứng gần.
 */
public final class MapInteractionManager {

    private static final Random RND = new Random();
    private static final Map<String, BufferedImage> SPRITE_CACHE = new HashMap<>();
    private static final Set<String> SPRITE_LOAD_ATTEMPTED = new HashSet<>();

    private static BufferedImage loadSprite(String relativePath) {
        if (relativePath == null) return null;
        if (SPRITE_LOAD_ATTEMPTED.contains(relativePath)) {
            return SPRITE_CACHE.get(relativePath);
        }
        SPRITE_LOAD_ATTEMPTED.add(relativePath);
        BufferedImage loaded = null;
        try (InputStream stream = MapInteractionManager.class.getResourceAsStream("/" + relativePath)) {
            if (stream != null) {
                loaded = ImageIO.read(stream);
            }
        } catch (IOException ignored) {
        }
        if (loaded == null) {
            File file = new File("res/" + relativePath);
            if (file.isFile()) {
                try {
                    loaded = ImageIO.read(file);
                } catch (IOException ignored) {
                }
            }
        }
        if (loaded != null) {
            SPRITE_CACHE.put(relativePath, loaded);
        }
        return loaded;
    }

    private static void drawPixelSprite(Graphics2D g2, BufferedImage sprite, int x, int y, int w, int h) {
        Object oldInterp = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        try {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.drawImage(sprite, x, y, w, h, null);
        } finally {
            if (oldInterp != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldInterp);
            }
        }
    }
    private static final Font PROMPT_FONT = new Font("SansSerif", Font.BOLD, 12);
    private static final Font FLOAT_FONT = new Font("SansSerif", Font.BOLD, 13);

    // =========================================================================
    // 1. LOOT DROPS (Vật phẩm rơi từ môi trường)
    // =========================================================================
    public enum DropType {
        HEART(new Color(255, 65, 95), new Color(255, 175, 195), "+25 HP"),
        SHIELD(new Color(60, 185, 255), new Color(185, 235, 255), "+20 Giáp"),
        ENERGY(new Color(255, 215, 0), new Color(255, 245, 140), "+Năng Lượng!"),
        SPEED(new Color(80, 245, 160), new Color(185, 255, 220), "+Tốc Độ!"),
        COIN(new Color(255, 195, 25), new Color(255, 240, 150), "+15 Vàng"),
        BOMB(new Color(255, 75, 45), new Color(255, 170, 120), "BÙM! 150 DMG");

        public final Color primary;
        public final Color highlight;
        public final String label;

        DropType(Color primary, Color highlight, String label) {
            this.primary = primary;
            this.highlight = highlight;
            this.label = label;
        }
    }

    private static final double COIN_MAGNET_RADIUS = 225.0; // ~4.7 tiles (48px/tile)
    private static final double COIN_MAGNET_MIN_SPEED = 460.0;
    private static final double COIN_MAGNET_ACCEL_BONUS = 260.0;
    private static final double DEFAULT_MAGNET_RADIUS = 75.0;
    private static final double DEFAULT_MAGNET_SPEED = 280.0;

    public static final class LootDrop {
        public double x, y, z;
        public double vx, vy, vz;
        public final DropType type;
        public final int goldValue;
        public double life = 35.0;
        public double animTimer = RND.nextDouble() * 6.28;
        public boolean collected = false;
        private boolean magnetActive = false;

        public LootDrop(double x, double y, DropType type) {
            this(x, y, type, type == DropType.COIN ? 15 : 0);
        }

        public LootDrop(double x, double y, DropType type, int goldValue) {
            this.x = x;
            this.y = y;
            this.type = type;
            this.goldValue = goldValue;
            this.z = 8.0 + RND.nextDouble() * 6.0;
            double angle = RND.nextDouble() * Math.PI * 2;
            double speed = 40.0 + RND.nextDouble() * 75.0;
            this.vx = Math.cos(angle) * speed;
            this.vy = Math.sin(angle) * speed;
            this.vz = 80.0 + RND.nextDouble() * 90.0;
        }

        public void update(double dt, double px, double py) {
            life -= dt;
            animTimer += dt * 4.0;

            // Vật lý rơi và nảy
            if (z > 0) {
                vz -= 420.0 * dt;
                z += vz * dt;
                x += vx * dt;
                y += vy * dt;
                vx *= (1.0 - 2.5 * dt);
                vy *= (1.0 - 2.5 * dt);
                if (z <= 0) {
                    z = 0;
                    vz = -vz * 0.45;
                    if (Math.abs(vz) < 25) vz = 0;
                }
            } else {
                vx *= (1.0 - 4.0 * dt);
                vy *= (1.0 - 4.0 * dt);
                x += vx * dt;
                y += vy * dt;

                // Hiệu ứng nam châm hút về người chơi khi lại gần (bay thẳng xuyên tường/vật cản)
                double dx = px - x;
                double dy = py - y;
                double dist = Math.hypot(dx, dy);
                if (type == DropType.COIN) {
                    if (dist < COIN_MAGNET_RADIUS) {
                        magnetActive = true;
                    }
                    if (magnetActive && dist > 1.0) {
                        double closeness = Math.max(0.0, Math.min(1.0, 1.0 - dist / COIN_MAGNET_RADIUS));
                        double pull = COIN_MAGNET_MIN_SPEED + closeness * COIN_MAGNET_ACCEL_BONUS;
                        double step = Math.min(dist, pull * dt);
                        x += (dx / dist) * step;
                        y += (dy / dist) * step;
                    }
                } else if (dist < DEFAULT_MAGNET_RADIUS && dist > 1.0) {
                    double pull = (DEFAULT_MAGNET_RADIUS - dist) / DEFAULT_MAGNET_RADIUS * DEFAULT_MAGNET_SPEED;
                    x += (dx / dist) * pull * dt;
                    y += (dy / dist) * pull * dt;
                }
            }
        }

        public void draw(Graphics2D g2) {
            double floatY = y - z - Math.sin(animTimer) * 2.5;

            int ix = (int) Math.round(x);
            int iy = (int) Math.round(floatY);
            int gy = (int) Math.round(y); // Mặt đất

            // 1. Bóng đổ 16-bit Pixel Dithered Shadow dưới đất
            int sw = Math.max(4, (int) (6 - z * 0.15));
            g2.setColor(new Color(0, 0, 0, Math.max(30, 90 - (int) (z * 3.0))));
            g2.fillRect(ix - sw, gy - 1, sw * 2 + 1, 2);
            g2.fillRect(ix - Math.max(2, sw - 2), gy - 2, Math.max(2, sw - 2) * 2 + 1, 4);

            // 2. Biểu tượng vật phẩm 16-bit Pixel Art:
            BufferedImage dropSprite = loadSprite("items/drops/" + type.name().toLowerCase(Locale.ROOT) + ".png");
            if (dropSprite != null) {
                drawPixelSprite(g2, dropSprite, ix - 11, iy - 11, 22, 22);
                return;
            }
            switch (type) {
                case HEART -> {
                    // TRÁI TIM 16-BIT (10x9 pixels)
                    // 1px viền đen
                    g2.setColor(new Color(25, 5, 8));
                    g2.fillRect(ix - 4, iy - 4, 3, 1);
                    g2.fillRect(ix + 1, iy - 4, 3, 1);
                    g2.fillRect(ix - 5, iy - 3, 10, 3);
                    g2.fillRect(ix - 4, iy, 8, 2);
                    g2.fillRect(ix - 3, iy + 2, 6, 1);
                    g2.fillRect(ix - 2, iy + 3, 4, 1);
                    g2.fillRect(ix - 1, iy + 4, 2, 1);

                    // Thân đỏ rực
                    g2.setColor(type.primary);
                    g2.fillRect(ix - 4, iy - 3, 3, 1);
                    g2.fillRect(ix + 1, iy - 3, 3, 1);
                    g2.fillRect(ix - 4, iy - 2, 8, 2);
                    g2.fillRect(ix - 3, iy, 6, 2);
                    g2.fillRect(ix - 2, iy + 2, 4, 1);
                    g2.fillRect(ix - 1, iy + 3, 2, 1);

                    // Bóng sẫm góc phải-dưới
                    g2.setColor(new Color(150, 10, 30));
                    g2.fillRect(ix + 2, iy - 1, 2, 2);
                    g2.fillRect(ix + 1, iy + 1, 2, 1);
                    g2.fillRect(ix, iy + 2, 1, 1);

                    // Điểm sáng lóe trắng 2x2 góc trên-trái
                    g2.setColor(Color.WHITE);
                    g2.fillRect(ix - 3, iy - 2, 2, 2);
                }
                case SHIELD -> {
                    // KHIÊN GIÁP 16-BIT (9x11 pixels)
                    // 1px viền xanh sẫm
                    g2.setColor(new Color(8, 16, 28));
                    g2.fillRect(ix - 4, iy - 5, 9, 5);
                    g2.fillRect(ix - 3, iy, 7, 3);
                    g2.fillRect(ix - 2, iy + 3, 5, 2);
                    g2.fillRect(ix - 1, iy + 5, 3, 1);

                    // Thân thép cyan
                    g2.setColor(type.primary);
                    g2.fillRect(ix - 3, iy - 4, 7, 4);
                    g2.fillRect(ix - 2, iy, 5, 3);
                    g2.fillRect(ix - 1, iy + 3, 3, 2);

                    // Bóng thép xanh dương đậm bên phải
                    g2.setColor(new Color(15, 65, 110));
                    g2.fillRect(ix + 1, iy - 3, 2, 4);
                    g2.fillRect(ix + 1, iy + 1, 1, 2);

                    // Sống khiên phản quang trắng
                    g2.setColor(type.highlight);
                    g2.fillRect(ix - 1, iy - 4, 2, 7);
                    g2.setColor(Color.WHITE);
                    g2.fillRect(ix - 2, iy - 3, 2, 2);
                }
                case ENERGY -> {
                    // TINH THỂ NĂNG LƯỢNG 16-BIT (9x11 pixels)
                    // 1px viền hổ phách sẫm
                    g2.setColor(new Color(40, 20, 5));
                    g2.fillRect(ix - 1, iy - 5, 3, 11);
                    g2.fillRect(ix - 3, iy - 3, 7, 7);
                    g2.fillRect(ix - 4, iy - 1, 9, 3);

                    // Mặt ngọc cam/vàng
                    g2.setColor(type.primary);
                    g2.fillRect(ix - 1, iy - 4, 3, 9);
                    g2.fillRect(ix - 2, iy - 2, 5, 5);
                    g2.fillRect(ix - 3, iy - 1, 7, 3);

                    // Giác ngọc sáng vàng bên trái
                    g2.setColor(new Color(255, 220, 60));
                    g2.fillRect(ix - 2, iy - 3, 2, 4);
                    g2.fillRect(ix - 1, iy - 4, 1, 2);

                    // Điểm lóe trắng
                    g2.setColor(Color.WHITE);
                    g2.fillRect(ix - 1, iy - 2, 2, 2);
                }
                case SPEED -> {
                    // GIÀY TỐC ĐỘ 16-BIT CÓ CÁNH (12x10 pixels)
                    // Viền da giày
                    g2.setColor(new Color(10, 30, 15));
                    g2.fillRect(ix - 5, iy - 4, 5, 7);
                    g2.fillRect(ix - 5, iy + 1, 10, 4);

                    // Thân da xanh ngọc lục bảo
                    g2.setColor(type.primary);
                    g2.fillRect(ix - 4, iy - 3, 3, 5);
                    g2.fillRect(ix - 4, iy + 1, 8, 3);

                    // Đế giày da nâu sẫm
                    g2.setColor(new Color(80, 50, 20));
                    g2.fillRect(ix - 4, iy + 3, 8, 1);

                    // Lông vũ cánh bay 16-bit vểnh ra sau gót
                    g2.setColor(Color.WHITE);
                    g2.fillRect(ix - 7, iy - 5, 3, 2);
                    g2.fillRect(ix - 8, iy - 3, 4, 2);
                    g2.fillRect(ix - 6, iy - 1, 2, 1);
                    g2.setColor(type.highlight);
                    g2.fillRect(ix - 6, iy - 4, 2, 1);
                }
                case COIN -> {
                    // ĐỒNG TIỀN VÀNG 16-BIT XOAY 3D (Animated 4-Frame Coin Spin)
                    int frame = (int) ((animTimer * 5.0) % 4.0);
                    int coinW = switch (frame) {
                        case 0 -> 9;  // Mặt thẳng
                        case 1 -> 7;  // Xoay 3/4
                        case 2 -> 3;  // Cạnh nghiêng
                        default -> 7; // Xoay 3/4 bên kia
                    };
                    int half = coinW / 2;

                    // Viền vàng sẫm / đen
                    g2.setColor(new Color(50, 35, 5));
                    g2.fillRect(ix - half - 1, iy - 4, coinW + 2, 9);
                    g2.fillRect(ix - half, iy - 5, coinW, 11);

                    // Mặt vàng óng
                    g2.setColor(type.primary);
                    g2.fillRect(ix - half, iy - 4, coinW, 9);
                    g2.fillRect(ix - Math.max(1, half - 1), iy - 4, Math.max(1, coinW - 2), 9);

                    // Vạch sáng dọc và rãnh tiền xu
                    if (frame == 0) {
                        g2.setColor(new Color(255, 240, 140));
                        g2.fillRect(ix - 2, iy - 3, 1, 7);
                        g2.setColor(new Color(160, 110, 10));
                        g2.fillRect(ix, iy - 2, 1, 5);
                    } else if (frame == 2) {
                        g2.setColor(Color.WHITE);
                        g2.fillRect(ix - 1, iy - 3, 1, 7);
                    } else {
                        g2.setColor(new Color(255, 240, 140));
                        g2.fillRect(ix - 1, iy - 3, 1, 7);
                    }
                }
                case BOMB -> {
                    // QUẢ BOM TRÒN 16-BIT VỚI NGÒI CHÁY NHẤP NHÁY
                    // Thân bom gang viền đen
                    g2.setColor(new Color(15, 15, 20));
                    g2.fillRect(ix - 3, iy - 5, 7, 11);
                    g2.fillRect(ix - 5, iy - 3, 11, 7);
                    g2.fillRect(ix - 4, iy - 4, 9, 9);

                    // Kim loại gang đen xám
                    g2.setColor(new Color(45, 48, 55));
                    g2.fillRect(ix - 2, iy - 4, 5, 9);
                    g2.fillRect(ix - 4, iy - 2, 9, 5);
                    g2.fillRect(ix - 3, iy - 3, 7, 7);

                    // Điểm sáng phản chiếu sắt 2x2
                    g2.setColor(new Color(130, 138, 150));
                    g2.fillRect(ix - 2, iy - 3, 2, 2);
                    g2.setColor(Color.WHITE);
                    g2.fillRect(ix - 2, iy - 3, 1, 1);

                    // Cổ ngòi bằng đồng
                    g2.setColor(new Color(160, 110, 45));
                    g2.fillRect(ix - 1, iy - 6, 3, 2);

                    // Dây ngòi uốn cong
                    g2.setColor(new Color(200, 160, 90));
                    g2.fillRect(ix + 1, iy - 7, 2, 1);
                    g2.fillRect(ix + 2, iy - 8, 2, 2);

                    // Tia lửa ngòi nổ 16-bit nhấp nháy 2x2
                    if ((int) (animTimer * 10.0) % 2 == 0) {
                        g2.setColor(new Color(255, 220, 50));
                        g2.fillRect(ix + 3, iy - 10, 3, 3);
                        g2.setColor(new Color(255, 60, 20));
                        g2.fillRect(ix + 4, iy - 9, 1, 1);
                    } else {
                        g2.setColor(new Color(255, 70, 20));
                        g2.fillRect(ix + 3, iy - 9, 2, 2);
                    }
                }
            }
        }
    }

    // =========================================================================
    // 2. INTERACTIVE CHEST (Bảo rương xuất hiện khi dọn sạch phòng)
    // =========================================================================
    public static final class Chest {
        public final double x, y;
        public final boolean isBossChest;
        public boolean opened = false;
        public double openProgress = 0.0;
        public double animTimer = 0.0;

        private static final Color SHADOW_COLOR = new Color(0, 0, 0, 80);
        private static final Color BOSS_WOOD_LIGHT = new Color(135, 30, 30);
        private static final Color NORM_WOOD_LIGHT = new Color(135, 82, 42);
        private static final Color BOSS_WOOD_MID   = new Color(100, 20, 20);
        private static final Color NORM_WOOD_MID   = new Color(105, 60, 30);
        private static final Color BOSS_WOOD_DARK  = new Color(65, 12, 12);
        private static final Color NORM_WOOD_DARK  = new Color(70, 38, 18);
        private static final Color BOSS_GOLD_TRIM  = new Color(255, 215, 60);
        private static final Color NORM_GOLD_TRIM  = new Color(230, 180, 40);
        private static final Color BOSS_RIVET_GOLD = new Color(255, 245, 160);
        private static final Color NORM_RIVET_GOLD = new Color(255, 230, 130);
        private static final Color BORDER_DARK     = new Color(20, 12, 8);

        public Chest(double x, double y, boolean isBossChest) {
            this.x = x;
            this.y = y;
            this.isBossChest = isBossChest;
        }

        public void update(double dt) {
            animTimer += dt;
            if (opened && openProgress < 1.0) {
                openProgress = Math.min(1.0, openProgress + dt * 4.0);
            }
        }

        public void draw(Graphics2D g2, boolean canInteract) {
            int cx = (int) Math.round(x);
            int cy = (int) Math.round(y);

            // 1. Bóng đổ 16-bit Pixel Dithered Shadow
            g2.setColor(SHADOW_COLOR);
            g2.fillRect(cx - 16, cy + 9, 32, 3);
            g2.fillRect(cx - 13, cy + 8, 26, 5);

            String chestPath = (isBossChest ? "objects/chest_boss_" : "objects/chest_normal_")
                    + (opened ? "open.png" : "closed.png");
            BufferedImage chestSprite = loadSprite(chestPath);
            if (chestSprite != null) {
                drawPixelSprite(g2, chestSprite, cx - 48, cy - 40, 96, 72);
                if (canInteract && !opened) {
                    drawPromptBadge(g2, cx, cy - 52, isBossChest ? "Rương Boss Hoàng Kim" : "Mở Rương Báu");
                }
                return;
            }

            Color woodLight = isBossChest ? BOSS_WOOD_LIGHT : NORM_WOOD_LIGHT;
            Color woodMid   = isBossChest ? BOSS_WOOD_MID   : NORM_WOOD_MID;
            Color woodDark  = isBossChest ? BOSS_WOOD_DARK  : NORM_WOOD_DARK;
            Color goldTrim  = isBossChest ? BOSS_GOLD_TRIM  : NORM_GOLD_TRIM;
            Color rivetGold = isBossChest ? BOSS_RIVET_GOLD : NORM_RIVET_GOLD;

            if (!opened) {
                // RƯƠNG ĐÓNG 16-BIT (32x22 pixels)
                // 1px viền đen ngoài
                g2.setColor(BORDER_DARK);
                g2.fillRect(cx - 16, cy - 11, 32, 22);

                // 3 tấm ván gỗ ngang
                g2.setColor(woodLight);
                g2.fillRect(cx - 15, cy - 10, 30, 6); // Ván trên
                g2.setColor(woodMid);
                g2.fillRect(cx - 15, cy - 3, 30, 7);  // Ván giữa
                g2.setColor(woodDark);
                g2.fillRect(cx - 15, cy + 5, 30, 5);  // Ván dưới

                // Rãnh phân tách ván 1px
                g2.setColor(new Color(25, 14, 8));
                g2.fillRect(cx - 15, cy - 4, 30, 1);
                g2.fillRect(cx - 15, cy + 4, 30, 1);

                // 2 nẹp kim loại vàng chạy dọc rương
                g2.setColor(goldTrim);
                g2.fillRect(cx - 11, cy - 10, 4, 20);
                g2.fillRect(cx + 7, cy - 10, 4, 20);

                // Viền vàng trên đỉnh và dưới đáy rương
                g2.fillRect(cx - 15, cy - 10, 30, 2);
                g2.fillRect(cx - 15, cy + 8, 30, 2);

                // Đinh tán kim loại (Rivets) 1px
                g2.setColor(rivetGold);
                g2.fillRect(cx - 10, cy - 8, 2, 2);
                g2.fillRect(cx - 10, cy + 6, 2, 2);
                g2.fillRect(cx + 8, cy - 8, 2, 2);
                g2.fillRect(cx + 8, cy + 6, 2, 2);

                // Ổ khóa vàng chính giữa (6x7 pixels)
                g2.setColor(new Color(20, 12, 8));
                g2.fillRect(cx - 4, cy - 4, 8, 8); // Viền khóa
                g2.setColor(goldTrim);
                g2.fillRect(cx - 3, cy - 3, 6, 6); // Mặt khóa
                g2.setColor(new Color(20, 12, 8));
                g2.fillRect(cx - 1, cy - 2, 2, 4); // Lỗ khóa

                // Tia lấp lánh pixel 3x3 thi thoảng nháy ở góc ổ khóa
                if (((int) (animTimer * 4.0)) % 4 == 0) {
                    g2.setColor(Color.WHITE);
                    g2.fillRect(cx + 3, cy - 5, 3, 1);
                    g2.fillRect(cx + 4, cy - 6, 1, 3);
                }
            } else {
                // RƯƠNG MỞ 16-BIT (Nắp hất ra sau, châu báu ngọc ngà tràn miệng)
                // Thân rương dưới
                g2.setColor(new Color(20, 12, 8));
                g2.fillRect(cx - 16, cy - 3, 32, 14);

                g2.setColor(woodMid);
                g2.fillRect(cx - 15, cy - 2, 30, 6);
                g2.setColor(woodDark);
                g2.fillRect(cx - 15, cy + 5, 30, 5);

                // Nẹp vàng thân dưới
                g2.setColor(goldTrim);
                g2.fillRect(cx - 11, cy - 2, 4, 12);
                g2.fillRect(cx + 7, cy - 2, 4, 12);
                g2.fillRect(cx - 15, cy + 8, 30, 2);

                // Lòng rương tối đen
                g2.setColor(new Color(15, 8, 4));
                g2.fillRect(cx - 14, cy - 6, 28, 5);

                // Nắp rương hất ngược lên
                int lidY = cy - 10 - (int) (openProgress * 6);
                g2.setColor(new Color(20, 12, 8));
                g2.fillRect(cx - 16, lidY, 32, 6);
                g2.setColor(woodLight);
                g2.fillRect(cx - 15, lidY + 1, 30, 4);
                g2.setColor(goldTrim);
                g2.fillRect(cx - 11, lidY, 4, 6);
                g2.fillRect(cx + 7, lidY, 4, 6);

                // Châu báu 16-bit tràn đầy miệng rương (Tiền vàng, Hồng ngọc, Lam ngọc, Lục bảo)
                g2.setColor(new Color(255, 215, 0));
                g2.fillRect(cx - 12, cy - 4, 24, 4);
                g2.fillRect(cx - 8, cy - 6, 16, 3);

                // Các hạt đá quý lấp lánh 16-bit
                g2.setColor(new Color(255, 40, 50)); // Hồng ngọc
                g2.fillRect(cx - 7, cy - 5, 2, 2);
                g2.fillRect(cx + 5, cy - 4, 2, 2);

                g2.setColor(new Color(40, 160, 255)); // Lam ngọc
                g2.fillRect(cx - 2, cy - 6, 2, 2);
                g2.fillRect(cx + 8, cy - 5, 2, 2);

                g2.setColor(new Color(50, 240, 100)); // Lục bảo
                g2.fillRect(cx + 2, cy - 5, 2, 2);
                g2.fillRect(cx - 10, cy - 4, 2, 2);

                // Điểm sáng lóe pixel trắng
                g2.setColor(Color.WHITE);
                g2.fillRect(cx - 5, cy - 5, 1, 1);
                g2.fillRect(cx + 4, cy - 6, 1, 1);
            }

            // Huy hiệu tương tác [E] 16-bit
            if (canInteract && !opened) {
                drawPromptBadge(g2, cx, cy - 28, isBossChest ? "Rương Boss Hoàng Kim" : "Mở Rương Báu");
            }
        }
    }

    // =========================================================================
    // 3. INTERACTIVE SHRINES / FOUNTAINS (Suối Thần & Đài Tế)
    // =========================================================================
    public enum ShrineType {
        HEALING_FOUNTAIN("Suối Sinh Mệnh", "Uống Nước Suối (+100% HP & Giáp)", new Color(60, 240, 210)),
        FURY_ALTAR("Đài Chiến Thần", "Cầu Nguyện (+Ulti & Cuồng Nộ)", new Color(255, 70, 60));

        public final String name;
        public final String action;
        public final Color themeColor;

        ShrineType(String name, String action, Color themeColor) {
            this.name = name;
            this.action = action;
            this.themeColor = themeColor;
        }
    }

    public static final class Shrine {
        public final double x, y;
        public final ShrineType type;
        public boolean used = false;
        public double animTimer = 0.0;

        public Shrine(double x, double y, ShrineType type) {
            this.x = x;
            this.y = y;
            this.type = type;
        }

        public void update(double dt) {
            animTimer += dt;
        }

        public void draw(Graphics2D g2, boolean canInteract) {
            int sx = (int) Math.round(x);
            int sy = (int) Math.round(y);

            // 1. Bóng đổ 16-bit Pixel Dithered Shadow
            g2.setColor(new Color(0, 0, 0, 75));
            g2.fillRect(sx - 20, sy + 10, 40, 4);
            g2.fillRect(sx - 16, sy + 9, 32, 6);

            String shrinePath = (type == ShrineType.HEALING_FOUNTAIN ? "objects/shrine_healing_" : "objects/shrine_fury_")
                    + (used ? "used.png" : "active.png");
            BufferedImage shrineSprite = loadSprite(shrinePath);
            if (shrineSprite != null) {
                if (type == ShrineType.HEALING_FOUNTAIN) {
                    drawPixelSprite(g2, shrineSprite, sx - 64, sy - 44, 128, 76);
                } else {
                    drawPixelSprite(g2, shrineSprite, sx - 72, sy - 76, 144, 100);
                }
                if (canInteract && !used) {
                    int badgeY = (type == ShrineType.HEALING_FOUNTAIN) ? (sy - 54) : (sy - 86);
                    drawPromptBadge(g2, sx, badgeY, type.action);
                }
                return;
            }

            if (type == ShrineType.HEALING_FOUNTAIN) {
                // SUỐI SINH MỆNH 16-BIT (Bể đá chạm trổ chứa nước thần ngọc bích)
                // 1px viền đen ngoài
                g2.setColor(new Color(15, 20, 25));
                g2.fillRect(sx - 19, sy - 9, 38, 20);
                g2.fillRect(sx - 21, sy - 5, 42, 13);

                // Thành bể đá xám phân tầng
                g2.setColor(new Color(55, 65, 75));
                g2.fillRect(sx - 18, sy - 8, 36, 18);
                g2.setColor(new Color(85, 100, 115));
                g2.fillRect(sx - 18, sy - 8, 36, 3); // Gờ đá sáng trên
                g2.fillRect(sx - 20, sy - 4, 40, 2);

                // Lòng bể nước thần
                if (!used) {
                    // Nước ngọc bích sâu thẳm
                    g2.setColor(new Color(10, 60, 70));
                    g2.fillRect(sx - 14, sy - 4, 28, 11);

                    // Mặt nước phát quang xanh ngọc 16-bit
                    g2.setColor(new Color(30, 185, 195));
                    g2.fillRect(sx - 13, sy - 3, 26, 8);

                    // Gợn sóng nước pixel (Ripple lines)
                    int waveShift = ((int) (animTimer * 4.0)) % 6;
                    g2.setColor(new Color(180, 255, 245));
                    g2.fillRect(sx - 10 + waveShift, sy - 2, 4, 1);
                    g2.fillRect(sx + 3 - waveShift, sy + 1, 5, 1);

                    // Bọt khí/giọt sương pixel 2x2 bay lên
                    int b1Y = (sy - 6) - (int) ((animTimer * 20.0) % 18.0);
                    int b1X = sx - 6 + ((int) (animTimer * 5.0) % 12);
                    g2.setColor(new Color(150, 255, 240));
                    g2.fillRect(b1X, b1Y, 2, 2);
                    g2.setColor(Color.WHITE);
                    g2.fillRect(b1X, b1Y, 1, 1);
                } else {
                    // Khi đã dùng: Bể cạn, nước xám xịt trầm tĩnh
                    g2.setColor(new Color(35, 45, 55));
                    g2.fillRect(sx - 14, sy - 4, 28, 11);
                    g2.setColor(new Color(45, 60, 70));
                    g2.fillRect(sx - 12, sy - 2, 24, 7);
                }
            } else {
                // ĐÀI CHIẾN THẦN 16-BIT (Cột đá Hắc Diện Thạch Runic & Viên Hồng Ngọc Cuồng Nộ)
                // 1px viền đen trụ đá
                g2.setColor(new Color(15, 10, 18));
                g2.fillRect(sx - 13, sy - 17, 26, 28);
                g2.fillRect(sx - 15, sy + 5, 30, 7); // Bệ đá chân

                // Thân đá Hắc Diện Thạch tím than
                g2.setColor(new Color(40, 30, 45));
                g2.fillRect(sx - 12, sy - 16, 24, 26);
                g2.setColor(new Color(65, 50, 70));
                g2.fillRect(sx - 12, sy - 16, 3, 26); // Sống đá chiếu sáng
                g2.fillRect(sx - 14, sy + 6, 28, 5);  // Bệ sáng

                // Ký tự cổ Ma thuật đỏ rực khắc trên thân đá
                if (!used) {
                    g2.setColor(new Color(230, 40, 50));
                    g2.fillRect(sx - 4, sy - 12, 8, 2);
                    g2.fillRect(sx - 1, sy - 10, 2, 8);
                    g2.fillRect(sx - 5, sy - 4, 10, 2);
                    g2.fillRect(sx - 3, sy + 1, 6, 2);

                    // VIÊN HỒNG NGỌC CUỒNG NỘ 16-BIT lơ lửng bồng bềnh
                    int gemY = (int) Math.round(sy - 28 + Math.sin(animTimer * 3.5) * 3.0);

                    // 1px viền đen ngọc
                    g2.setColor(new Color(30, 5, 10));
                    g2.fillRect(sx - 1, gemY - 6, 3, 13);
                    g2.fillRect(sx - 3, gemY - 4, 7, 9);
                    g2.fillRect(sx - 5, gemY - 2, 11, 5);

                    // Thân ngọc đỏ rực
                    g2.setColor(new Color(255, 45, 55));
                    g2.fillRect(sx - 1, gemY - 5, 3, 11);
                    g2.fillRect(sx - 3, gemY - 3, 7, 7);
                    g2.fillRect(sx - 4, gemY - 1, 9, 3);

                    // Giác ngọc sáng vàng
                    g2.setColor(new Color(255, 160, 80));
                    g2.fillRect(sx - 2, gemY - 3, 2, 4);

                    // Điểm lóe trắng 2x2
                    g2.setColor(Color.WHITE);
                    g2.fillRect(sx - 1, gemY - 2, 2, 2);

                    // Tàn lửa pixel 2x2 bốc lên
                    int emberY = gemY - 6 - (int) ((animTimer * 16.0) % 14.0);
                    int emberX = sx - 3 + ((int) (animTimer * 6.0) % 7);
                    g2.setColor(new Color(255, 200, 40));
                    g2.fillRect(emberX, emberY, 2, 2);
                } else {
                    // Khi đã dùng: Đá tắt ánh sáng, ngọc biến mất
                    g2.setColor(new Color(30, 25, 32));
                    g2.fillRect(sx - 4, sy - 10, 8, 12);
                }
            }

            // Huy hiệu tương tác [E] 16-bit
            if (canInteract && !used) {
                drawPromptBadge(g2, sx, sy - 44, type.action);
            }
        }
    }

    // =========================================================================
    // 4. FLOATING TEXTS (Chữ bay hiệu ứng)
    // =========================================================================
    public static final class FloatingNotification {
        public double x, y;
        public final String text;
        public final Color color;
        public double life = 1.3;

        public FloatingNotification(double x, double y, String text, Color color) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
        }

        public void update(double dt) {
            y -= 38.0 * dt;
            life -= dt;
        }

        public void draw(Graphics2D g2) {
            if (life <= 0) return;
            float alpha = (float) Math.min(1.0, life / 0.4);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g2.setFont(FLOAT_FONT);
            FontMetrics fm = g2.getFontMetrics();
            int tx = (int) (x - fm.stringWidth(text) / 2.0);
            int ty = (int) y;

            // Đổ bóng đen viền chữ
            g2.setColor(new Color(0, 0, 0, 220));
            g2.drawString(text, tx - 1, ty);
            g2.drawString(text, tx + 1, ty);
            g2.drawString(text, tx, ty - 1);
            g2.drawString(text, tx, ty + 1);

            // Chữ chính
            g2.setColor(color);
            g2.drawString(text, tx, ty);
        }
    }

    // =========================================================================
    // TRẠNG THÁI & DANH SÁCH THỰC THỂ
    // =========================================================================
    private final List<LootDrop> drops = new ArrayList<>();
    private final List<WeaponDrop> weaponDrops = new ArrayList<>();
    private final List<GroundItem> groundItems = new ArrayList<>();
    private final List<Chest> chests = new ArrayList<>();
    private final List<Shrine> shrines = new ArrayList<>();
    private final List<EventNode> eventNodes = new ArrayList<>();
    private final List<ShopItem> shopItems = new ArrayList<>();
    private final List<TutorialSign> tutorialSigns = new ArrayList<>();
    private final List<FloatingNotification> notifications = new ArrayList<>();
    private static final Object PORTAL_TOKEN = new Object();
    private final java.awt.image.BufferedImage shopCounterSprite = loadShopCounterSprite();
    private boolean hasShopCounter;
    private double shopCounterX, shopCounterY;

    // Buffs người chơi
    private double speedBuffTimer = 0.0;
    private double berserkTimer = 0.0;
    private double floorStepTimer = 0.0;
    private int currentLevel = 0;
    private GameMap currentGameMap;
    private Consumer<Item> bossItemListener;
    private Consumer<String> messageListener;
    private Consumer<double[]> tameSummonListener;
    private Consumer<List<Item>> sacrificeChoiceListener;

    public MapInteractionManager() {
    }

    public void setBossItemListener(Consumer<Item> listener) {
        this.bossItemListener = listener;
    }

    public void setMessageListener(Consumer<String> listener) {
        this.messageListener = listener;
    }

    public void setTameSummonListener(Consumer<double[]> listener) {
        this.tameSummonListener = listener;
    }

    public void setSacrificeChoiceListener(Consumer<List<Item>> listener) {
        this.sacrificeChoiceListener = listener;
    }

    private static java.awt.image.BufferedImage loadShopCounterSprite() {
        String[] paths = {"/map/shop_counter.png", "/ui/shop_counter.png"};
        for (String path : paths) {
            try (var stream = MapInteractionManager.class.getResourceAsStream(path)) {
                if (stream != null) {
                    var img = javax.imageio.ImageIO.read(stream);
                    if (img != null) return img;
                }
            } catch (Exception ignored) {
            }
            java.nio.file.Path file = java.nio.file.Path.of("res" + path);
            if (java.nio.file.Files.isRegularFile(file)) {
                try {
                    var img = javax.imageio.ImageIO.read(file.toFile());
                    if (img != null) return img;
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    private enum ShopItemKind {
        HP_POTION,
        SHIELD_POTION,
        PASSIVE_ITEM
    }

    private static final class ShopItem {
        final double x, y;
        final ShopItemKind kind;
        final Item item;
        final int price;
        double bobPhase;

        ShopItem(double x, double y, ShopItemKind kind, Item item, int price) {
            this.x = x;
            this.y = y;
            this.kind = kind;
            this.item = item;
            this.price = price;
        }

        void update(double dt) {
            bobPhase += dt * 3.0;
        }

        String displayName() {
            return switch (kind) {
                case HP_POTION -> "Bình Máu";
                case SHIELD_POTION -> "Bình Khiên";
                case PASSIVE_ITEM -> item != null ? item.displayName() : "Vật phẩm";
            };
        }

        String shortDescription() {
            return switch (kind) {
                case HP_POTION -> "Hồi đầy 100% HP ngay lập tức";
                case SHIELD_POTION -> "Hồi đầy 100% Khiên/Giáp ngay lập tức";
                case PASSIVE_ITEM -> item != null ? item.description() : "";
            };
        }

        void draw(Graphics2D g2, boolean showDetail) {
            int cx = (int) Math.round(x);
            int cy = (int) Math.round(y);
            int bobY = (int) Math.round(Math.sin(bobPhase) * 2.0);

            g2.setColor(new Color(0, 0, 0, 105));
            g2.fillOval(cx - 14, cy + 7, 28, 9);
            g2.setColor(new Color(22, 28, 38, 215));
            g2.fillRoundRect(cx - 16, cy - 16 + bobY, 32, 32, 8, 8);
            g2.setColor(showDetail ? new Color(255, 215, 70) : new Color(95, 195, 220, 200));
            g2.drawRoundRect(cx - 16, cy - 16 + bobY, 32, 32, 8, 8);

            switch (kind) {
                case HP_POTION -> {
                    g2.setColor(new Color(225, 50, 75));
                    g2.fillOval(cx - 8, cy - 5 + bobY, 16, 15);
                    g2.setColor(new Color(255, 165, 180));
                    g2.fillRect(cx - 3, cy - 11 + bobY, 6, 7);
                    g2.setColor(new Color(255, 235, 240));
                    g2.fillOval(cx - 4, cy - 2 + bobY, 4, 4);
                }
                case SHIELD_POTION -> {
                    g2.setColor(new Color(65, 175, 245));
                    g2.fillOval(cx - 8, cy - 5 + bobY, 16, 15);
                    g2.setColor(new Color(180, 230, 255));
                    g2.fillRect(cx - 3, cy - 11 + bobY, 6, 7);
                    g2.setColor(Color.WHITE);
                    g2.fillOval(cx - 4, cy - 2 + bobY, 4, 4);
                }
                case PASSIVE_ITEM -> {
                    if (item != null) {
                        ItemBadgeRenderer.drawIcon(g2, item, cx, cy + bobY, 20);
                    }
                }
            }

            Font oldFont = g2.getFont();
            Font priceFont = new Font(Font.SANS_SERIF, Font.BOLD, 10);
            g2.setFont(priceFont);
            String priceText = price + " G";
            FontMetrics fm = g2.getFontMetrics();
            int pw = fm.stringWidth(priceText) + 10;
            int px = cx - pw / 2;
            int py = cy + 18;
            g2.setColor(new Color(14, 16, 24, 225));
            g2.fillRoundRect(px, py, pw, 15, 5, 5);
            g2.setColor(new Color(225, 180, 55));
            g2.drawRoundRect(px, py, pw, 15, 5, 5);
            g2.setColor(new Color(255, 225, 90));
            g2.drawString(priceText, px + 5, py + 11);

            if (showDetail) {
                Font nameFont = new Font(Font.SANS_SERIF, Font.BOLD, 11);
                Font descFont = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
                String name = displayName();
                String desc = shortDescription();
                int nw = g2.getFontMetrics(nameFont).stringWidth(name);
                int dw = g2.getFontMetrics(descFont).stringWidth(desc);
                int boxW = Math.max(nw, dw) + 18;
                int boxH = 38;
                int bx = cx - boxW / 2;
                int by = cy - 66;
                g2.setColor(new Color(14, 18, 28, 240));
                g2.fillRoundRect(bx, by, boxW, boxH, 6, 6);
                g2.setColor(new Color(255, 215, 70));
                g2.drawRoundRect(bx, by, boxW, boxH, 6, 6);
                g2.setFont(nameFont);
                g2.setColor(new Color(255, 215, 90));
                g2.drawString(name, bx + (boxW - nw) / 2, by + 15);
                g2.setFont(descFont);
                g2.setColor(Color.WHITE);
                g2.drawString(desc, bx + (boxW - dw) / 2, by + 30);
                drawPromptBadge(g2, cx, cy - 80, "Mua (" + price + " Vàng)");
            }
            g2.setFont(oldFont);
        }
    }

        private static final class TutorialSign {
            final double x, y;
            final String title;
            final String[] lines;

            TutorialSign(double x, double y, String title, String... lines) {
                this.x = x;
                this.y = y;
                this.title = title;
                this.lines = lines;
            }

            void draw(Graphics2D g2, double px, double py) {
                int cx = (int) Math.round(x);
                int cy = (int) Math.round(y);
                g2.setColor(new Color(0, 0, 0, 95));
                g2.fillOval(cx - 10, cy + 7, 20, 7);
                // Wooden post
                g2.setColor(new Color(85, 52, 26));
                g2.fillRect(cx - 2, cy - 2, 4, 13);
                // Wooden board
                g2.setColor(new Color(142, 92, 46));
                g2.fillRect(cx - 13, cy - 15, 26, 15);
                g2.setColor(new Color(65, 38, 16));
                g2.drawRect(cx - 13, cy - 15, 26, 15);
                g2.setColor(new Color(210, 170, 110));
                g2.fillRect(cx - 10, cy - 11, 20, 2);
                g2.fillRect(cx - 10, cy - 7, 16, 2);

                if (Math.hypot(px - x, py - y) <= 105.0) {
                    drawTooltip(g2, cx, cy - 24);
                }
            }

            private void drawTooltip(Graphics2D g2, int anchorX, int bottomY) {
                Font oldFont = g2.getFont();
                Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 11);
                Font bodyFont = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
                FontMetrics tm = g2.getFontMetrics(titleFont);
                FontMetrics bm = g2.getFontMetrics(bodyFont);

                int maxW = tm.stringWidth(title);
                for (String line : lines) {
                    maxW = Math.max(maxW, bm.stringWidth(line));
                }
                int boxW = maxW + 20;
                int lineH = bm.getHeight();
                int boxH = 22 + lines.length * lineH + 6;
                int bx = anchorX - boxW / 2;
                int by = bottomY - boxH;

                g2.setColor(new Color(10, 12, 18));
                g2.fillRect(bx - 1, by - 1, boxW + 2, boxH + 2);
                g2.setColor(new Color(20, 26, 38, 240));
                g2.fillRect(bx, by, boxW, boxH);
                g2.setColor(new Color(240, 200, 75));
                g2.drawRect(bx, by, boxW, boxH);

                g2.setFont(titleFont);
                g2.setColor(new Color(255, 215, 90));
                g2.drawString(title, bx + 10, by + 16);

                g2.setFont(bodyFont);
                g2.setColor(new Color(240, 244, 250));
                int ty = by + 32;
                for (String line : lines) {
                    g2.drawString(line, bx + 10, ty);
                    ty += lineH;
                }
                g2.setFont(oldFont);
            }
        }

        private static final class WeaponDrop {
            double x, y;
            final Weapon weapon;
            double bobPhase;

            WeaponDrop(double x, double y, Weapon weapon) {
                this.x = x;
                this.y = y;
                this.weapon = weapon;
            }

            void update(double dt) {
                bobPhase += dt * 3.5;
            }

            void draw(Graphics2D g2, java.awt.image.BufferedImage icon, boolean showPrompt) {
                int cx = (int) Math.round(x);
                int cy = (int) Math.round(y);
                int bobY = (int) Math.round(Math.sin(bobPhase) * 2.5);

                g2.setColor(new Color(0, 0, 0, 110));
                g2.fillOval(cx - 15, cy + 6, 30, 10);
                g2.setColor(new Color(255, 215, 70, 95));
                g2.fillOval(cx - 16, cy - 12 + bobY, 32, 32);
                g2.setColor(new Color(255, 225, 115, 210));
                g2.drawOval(cx - 16, cy - 12 + bobY, 32, 32);

                if (icon != null && icon.getWidth() > 0 && icon.getHeight() > 0) {
                    double scale = Math.min(24.0 / icon.getWidth(), 24.0 / icon.getHeight());
                    int dw = Math.max(1, (int) Math.round(icon.getWidth() * scale));
                    int dh = Math.max(1, (int) Math.round(icon.getHeight() * scale));
                    g2.drawImage(icon, cx - dw / 2, cy + 4 - dh / 2 + bobY, dw, dh, null);
                } else {
                    g2.setColor(new Color(255, 215, 70));
                    g2.fillRect(cx - 8, cy - 4 + bobY, 16, 16);
                }

                if (showPrompt) {
                    drawPromptBadge(g2, cx, cy - 26, "Đổi: " + weapon.name());
                }
            }
        }

        /** Item bị động rơi dưới đất (khi túi 5/5 hoặc vừa được hoán đổi). */
        public static final class GroundItem {
            public double x, y;
            public final Item item;
            private final double startX, startY;
            private double scatterTime = 0.0;
            private static final double SCATTER_DURATION = 0.22;
            private double bobPhase;

            public GroundItem(double startX, double startY, double targetX, double targetY, Item item) {
                this.startX = startX;
                this.startY = startY;
                this.x = targetX;
                this.y = targetY;
                this.item = item;
                this.bobPhase = RND.nextDouble() * 6.28;
            }

            void update(double dt) {
                bobPhase += dt * 3.5;
                if (scatterTime < SCATTER_DURATION) {
                    scatterTime = Math.min(SCATTER_DURATION, scatterTime + dt);
                }
            }

            void draw(Graphics2D g2, boolean showPrompt, boolean inventoryFull) {
                double t = scatterTime >= SCATTER_DURATION ? 1.0 : (scatterTime / SCATTER_DURATION);
                double ease = 1.0 - (1.0 - t) * (1.0 - t);
                double vx = startX + (x - startX) * ease;
                double vy = startY + (y - startY) * ease - Math.sin(t * Math.PI) * 14.0;
                int cx = (int) Math.round(vx);
                int cy = (int) Math.round(vy);
                int bobY = (int) Math.round(Math.sin(bobPhase) * 2.5);

                g2.setColor(new Color(0, 0, 0, 110));
                g2.fillOval(cx - 14, cy + 6, 28, 9);
                Color glow = item.glowColor();
                g2.setColor(new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), 85));
                g2.fillOval(cx - 15, cy - 11 + bobY, 30, 30);
                g2.setColor(item.primaryColor());
                g2.drawOval(cx - 15, cy - 11 + bobY, 30, 30);

                ItemBadgeRenderer.drawIcon(g2, item, cx, cy + 4 + bobY, 20);

                if (showPrompt) {
                    String badge = inventoryFull
                            ? item.displayName() + " (Chọn ô + [E] để đổi)"
                            : "[E] Nhặt: " + item.displayName();
                    drawPromptBadge(g2, cx, cy - 26, badge);
                }
            }
        }

    private static final class EventNode {
        final double x, y;
        final Room.EventVariant variant;
        boolean used;
        double pulse;

        EventNode(double x, double y, Room.EventVariant variant) {
            this.x = x;
            this.y = y;
            this.variant = variant;
        }

        void update(double dt) {
            pulse += dt * 3.2;
        }

        String promptLabel() {
            return switch (variant) {
                case TREASURE -> "Mở Rương Sự Kiện";
                case SACRIFICE -> "Hiến Tế (-50 Max HP -> Item)";
                case PORTAL -> "Dịch Chuyển Màn Sau";
                case SUPPLY -> "Trạm Tiếp Tế (Hồi 100%)";
                case TAMING -> "Thuần Thú Đồng Minh";
            };
        }

        void draw(Graphics2D g2, boolean canInteract) {
            int cx = (int) Math.round(x);
            int cy = (int) Math.round(y);
            int floatY = used ? 0 : (int) Math.round(Math.sin(pulse) * 2.0);
            int drawY = cy + floatY;

            g2.setColor(new Color(0, 0, 0, 100));
            g2.fillOval(cx - 18, cy + 8, 36, 12);

            String eventPath = "objects/events/event_" + variant.name().toLowerCase(Locale.ROOT)
                    + (used ? "_used.png" : "_active.png");
            BufferedImage eventSprite = loadSprite(eventPath);
            if (eventSprite != null) {
                drawPixelSprite(g2, eventSprite, cx - 48, drawY - 56, 96, 96);
                if (canInteract && !used) {
                    drawPromptBadge(g2, cx, drawY - 64, promptLabel());
                }
                return;
            }

            switch (variant) {
                case TREASURE -> {
                    g2.setColor(used ? new Color(75, 65, 55) : new Color(210, 155, 40));
                    g2.fillRoundRect(cx - 16, drawY - 12, 32, 22, 6, 6);
                    g2.setColor(used ? new Color(110, 100, 90) : new Color(255, 225, 95));
                    g2.drawRoundRect(cx - 16, drawY - 12, 32, 22, 6, 6);
                    g2.fillRect(cx - 16, drawY - 3, 32, 4);
                    g2.fillRect(cx - 3, drawY - 5, 6, 8);
                }
                case SACRIFICE -> {
                    g2.setColor(used ? new Color(70, 70, 78) : new Color(120, 40, 50));
                    g2.fillRect(cx - 14, drawY + 2, 28, 10);
                    g2.fillRoundRect(cx - 9, drawY - 16, 18, 20, 6, 6);
                    g2.setColor(used ? new Color(110, 110, 120) : new Color(255, 85, 95));
                    g2.drawRoundRect(cx - 9, drawY - 16, 18, 20, 6, 6);
                    if (!used) {
                        g2.fillOval(cx - 4, drawY - 12, 8, 8);
                    }
                }
                case PORTAL -> {
                    g2.setColor(used ? new Color(60, 70, 85) : new Color(55, 165, 255, 190));
                    g2.fillOval(cx - 16, drawY - 18, 32, 34);
                    g2.setColor(used ? new Color(100, 110, 125) : new Color(185, 240, 255));
                    g2.drawOval(cx - 16, drawY - 18, 32, 34);
                    if (!used) {
                        g2.fillOval(cx - 8, drawY - 9, 16, 16);
                    }
                }
                case SUPPLY -> {
                    g2.setColor(used ? new Color(60, 75, 70) : new Color(45, 185, 130));
                    g2.fillRoundRect(cx - 14, drawY - 14, 28, 26, 8, 8);
                    g2.setColor(used ? new Color(105, 120, 115) : new Color(195, 255, 225));
                    g2.drawRoundRect(cx - 14, drawY - 14, 28, 26, 8, 8);
                    g2.fillRect(cx - 2, drawY - 8, 4, 14);
                    g2.fillRect(cx - 7, drawY - 3, 14, 4);
                }
                case TAMING -> {
                    g2.setColor(used ? new Color(70, 75, 80) : new Color(185, 135, 45));
                    g2.fillOval(cx - 16, drawY - 6, 32, 18);
                    g2.setColor(used ? new Color(105, 110, 115) : new Color(255, 225, 110));
                    g2.drawOval(cx - 16, drawY - 6, 32, 18);
                    g2.setColor(used ? new Color(90, 95, 100) : new Color(105, 235, 215));
                    g2.fillOval(cx - 6, drawY - 16, 12, 12);
                }
            }

            if (canInteract && !used) {
                drawPromptBadge(g2, cx, drawY - 30, promptLabel());
            }
        }
    }

    public double getSpeedMultiplier() {
        if (berserkTimer > 0) return 1.45;
        if (speedBuffTimer > 0) return 1.35;
        return 1.0;
    }

    public boolean isBerserkActive() {
        return berserkTimer > 0;
    }

    public boolean isSpeedBuffActive() {
        return speedBuffTimer > 0;
    }

    public void addFloatingText(double x, double y, String text, Color color) {
        notifications.add(new FloatingNotification(x, y, text, color));
    }

    // =========================================================================
    // UPDATE CYCLE
    // =========================================================================
    public void update(double dt, double px, double py, Player player, WeaponManager wm,
                       EffectManager effects, List<Monster> monsters, int level) {
        currentLevel = level;

        if (speedBuffTimer > 0) speedBuffTimer = Math.max(0, speedBuffTimer - dt);
        if (berserkTimer > 0) berserkTimer = Math.max(0, berserkTimer - dt);

        // Hiệu ứng bước chân môi trường
        floorStepTimer += dt;
        if (floorStepTimer >= 0.22) {
            floorStepTimer = 0;
            spawnFloorFootprint(px, py, level, effects);
        }

        // Cập nhật Shrines, Chests, EventNodes, ShopItems & WeaponDrops
        for (Chest chest : chests) chest.update(dt);
        for (Shrine shrine : shrines) shrine.update(dt);
        for (EventNode eventNode : eventNodes) eventNode.update(dt);
        for (ShopItem si : shopItems) si.update(dt);
        for (WeaponDrop wd : weaponDrops) wd.update(dt);
        for (GroundItem gi : groundItems) gi.update(dt);

        // Cập nhật Loot Drops & Nhặt đồ
        for (Iterator<LootDrop> it = drops.iterator(); it.hasNext(); ) {
            LootDrop drop = it.next();
            drop.update(dt, px, py);

            if (drop.life <= 0) {
                it.remove();
                continue;
            }

            // Nhặt khi người chơi chạm vào
            double dist = Math.hypot(px - drop.x, py - drop.y);
            if (dist < 26.0 && drop.z < 6.0) {
                collectDrop(drop, player, wm, effects, monsters);
                it.remove();
            }
        }

        // Cập nhật Chữ bay
        for (Iterator<FloatingNotification> it = notifications.iterator(); it.hasNext(); ) {
            FloatingNotification notif = it.next();
            notif.update(dt);
            if (notif.life <= 0) it.remove();
        }
    }

    private void collectDrop(LootDrop drop, Player player, WeaponManager wm, EffectManager effects, List<Monster> monsters) {
        switch (drop.type) {
            case HEART -> {
                player.hp = Math.min(player.getMaxHp(), player.hp + 25);
                addFloatingText(drop.x, drop.y - 12, "+25 HP", drop.type.primary);
                if (effects != null) {
                    effects.burstPalette(drop.x, drop.y, 14, drop.type.primary, drop.type.highlight, Color.WHITE);
                }
            }
            case SHIELD -> {
                player.shield = Math.min(player.getMaxShield(), player.shield + 20);
                addFloatingText(drop.x, drop.y - 12, "+20 Giáp", drop.type.primary);
                if (effects != null) {
                    effects.burstPalette(drop.x, drop.y, 14, drop.type.primary, drop.type.highlight, Color.WHITE);
                }
            }
            case ENERGY -> {
                if (wm != null) {
                    for (Weapon w : wm.getCatalog().all()) {
                        if (w != null) {
                            for (Skill s : w.skills()) {
                                s.beginCooldown(Math.max(0, s.cooldownRemaining() - 2.0));
                            }
                        }
                    }
                }
                addFloatingText(drop.x, drop.y - 12, "+Năng Lượng & Giảm Cooldown", drop.type.primary);
                if (effects != null) {
                    effects.burstPalette(drop.x, drop.y, 16, drop.type.primary, drop.type.highlight, Color.WHITE);
                }
            }
            case SPEED -> {
                speedBuffTimer = 7.0;
                addFloatingText(drop.x, drop.y - 12, "+35% Tốc Độ (7s)", drop.type.primary);
                if (effects != null) {
                    effects.burstPalette(drop.x, drop.y, 15, drop.type.primary, drop.type.highlight, Color.WHITE);
                }
            }
            case COIN -> {
                int val = drop.goldValue > 0 ? drop.goldValue : 15;
                if (player != null) {
                    player.addGold(val);
                }
                addFloatingText(drop.x, drop.y - 12, "+" + val + " Vàng", drop.type.primary);
                if (effects != null) {
                    effects.burstPalette(drop.x, drop.y, 12, drop.type.primary, drop.type.highlight, Color.WHITE);
                }
            }
            case BOMB -> {
                addFloatingText(drop.x, drop.y - 12, "BÙM! 150 SÁT THƯƠNG", drop.type.primary);
                if (effects != null) {
                    effects.burstPalette(drop.x, drop.y, 35,
                            new Color(255, 60, 40), new Color(255, 180, 50), new Color(255, 240, 120), Color.WHITE);
                }
                if (monsters != null) {
                    for (Monster m : monsters) {
                        if (m != null && m.isAlive()) {
                            if (Math.hypot(m.x() - drop.x, m.y() - drop.y) <= 160.0 + m.radius()) {
                                m.takeDamage(150);
                            }
                        }
                    }
                }
            }
        }
    }

    private void spawnFloorFootprint(double px, double py, int level, EffectManager effects) {
        if (effects == null) return;
        switch (level) {
            case 1 -> { // Màn rừng: Lá cây bay nhẹ
                effects.burstPalette(px, py + 12, 2, new Color(75, 155, 65), new Color(135, 205, 85));
            }
            case 2 -> { // Màn biển/băng: Giọt nước văng
                effects.burstPalette(px, py + 12, 3, new Color(70, 195, 255), new Color(190, 245, 255));
            }
            case 4 -> { // Màn dung nham: Tàn lửa than hồng
                effects.burstPalette(px, py + 12, 2, new Color(255, 95, 30), new Color(255, 215, 60));
            }
        }
    }

    private Object findClosestInteractable(double px, double py) {
        Object best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        for (WeaponDrop wd : weaponDrops) {
            double d = Math.hypot(px - wd.x, py - wd.y);
            if (d <= 65.0 && d < bestDist) {
                bestDist = d;
                best = wd;
            }
        }
        for (GroundItem gi : groundItems) {
            double d = Math.hypot(px - gi.x, py - gi.y);
            if (d <= 60.0 && d < bestDist) {
                bestDist = d;
                best = gi;
            }
        }
        for (Chest chest : chests) {
            if (chest.opened) continue;
            double d = Math.hypot(px - chest.x, py - chest.y);
            if (d <= 65.0 && d < bestDist) {
                bestDist = d;
                best = chest;
            }
        }
        for (Shrine shrine : shrines) {
            if (shrine.used) continue;
            double d = Math.hypot(px - shrine.x, py - shrine.y);
            if (d <= 70.0 && d < bestDist) {
                bestDist = d;
                best = shrine;
            }
        }
        for (EventNode node : eventNodes) {
            if (node.used) continue;
            double d = Math.hypot(px - node.x, py - node.y);
            if (d <= 70.0 && d < bestDist) {
                bestDist = d;
                best = node;
            }
        }
        for (ShopItem si : shopItems) {
            double d = Math.hypot(px - si.x, py - si.y);
            if (d <= 56.0 && d < bestDist) {
                bestDist = d;
                best = si;
            }
        }
        if (currentGameMap != null) {
            double[] portal = currentGameMap.getPortalWorldPosition();
            if (portal != null) {
                double d = Math.hypot(px - portal[0], py - portal[1]);
                if (d <= 68.0 && d < bestDist) {
                    bestDist = d;
                    best = PORTAL_TOKEN;
                }
            }
        }
        return best;
    }

    // =========================================================================
    // INTERACTION (PHÍM [E])
    // =========================================================================
    public boolean interact(double px, double py, Player player, WeaponManager wm,
                            EffectManager effects, List<Monster> monsters) {
        Object target = findClosestInteractable(px, py);
        if (target == null) return false;

        if (target instanceof WeaponDrop wd) {
            if (wm == null || wd.weapon == null) return false;
            Weapon oldWeapon = wm.current();
            int activeIndex = Math.max(0, wm.currentSlot() - 1);
            wm.replaceWeapon(activeIndex, wd.weapon);
            weaponDrops.remove(wd);
            if (oldWeapon != null) {
                weaponDrops.add(new WeaponDrop(px, py, oldWeapon));
            }
            addFloatingText(px, py - 24, "Trang bị: " + wd.weapon.name(), new Color(255, 225, 95));
            if (messageListener != null) {
                messageListener.accept("Đã đổi sang " + wd.weapon.name()
                        + (oldWeapon != null ? " (rơi " + oldWeapon.name() + " xuống đất)" : ""));
            }
            if (effects != null) {
                effects.burstPalette(px, py, 20,
                        new Color(255, 215, 70), new Color(255, 245, 175), Color.WHITE);
            }
            return true;
        }

        if (target instanceof GroundItem gi) {
            if (player == null || gi.item == null) return false;
            if (!player.getItems().isFull()) {
                player.grantItem(gi.item);
                groundItems.remove(gi);
                addFloatingText(px, py - 24, "Nhặt: " + gi.item.displayName(), gi.item.glowColor());
                if (bossItemListener != null) {
                    bossItemListener.accept(gi.item);
                }
                if (effects != null) {
                    effects.burstPalette(px, py, 18, gi.item.primaryColor(), gi.item.glowColor(), Color.WHITE);
                }
            } else {
                addFloatingText(gi.x, gi.y - 26,
                        "Túi đầy (5/5)! Chọn ô Item trên HUD rồi bấm [E] để đổi",
                        new Color(255, 215, 110));
            }
            return true;
        }

        if (target instanceof Chest chest) {
            chest.opened = true;
            if (chest.isBossChest && player != null) {
                Item reward = player.getItems().rollBossChestItem(RND);
                giveOrDropItem(reward, player, chest.x, chest.y + 12, "Nhận được vật phẩm ", true);
                if (wm != null) {
                    Weapon bossWeapon = wm.consumeFloorBossDrop(currentLevel);
                    if (bossWeapon != null) {
                        weaponDrops.add(new WeaponDrop(chest.x, chest.y + 18, bossWeapon));
                        addFloatingText(chest.x, chest.y - 46,
                                "Rơi vũ khí: " + bossWeapon.name(), new Color(255, 225, 90));
                    }
                }
            } else {
                addFloatingText(chest.x, chest.y - 25,
                        "Mở Bảo Rương Thành Công!",
                        new Color(255, 215, 0));
            }

            if (effects != null) {
                effects.burstPalette(chest.x, chest.y, 32,
                        new Color(255, 215, 0), new Color(255, 245, 140), new Color(255, 160, 40), Color.WHITE);
            }

            int dropCount = chest.isBossChest ? 7 : 4;
            DropType[] options = {DropType.HEART, DropType.SHIELD, DropType.ENERGY, DropType.SPEED, DropType.COIN};
            for (int i = 0; i < dropCount; i++) {
                DropType dt = (i == 0) ? DropType.HEART : (i == 1) ? DropType.SHIELD : options[RND.nextInt(options.length)];
                drops.add(new LootDrop(chest.x, chest.y, dt));
            }
            if (!chest.isBossChest) {
                spawnGoldCoins(chest.x, chest.y, 5 + RND.nextInt(6), 2);
            }
            return true;
        }

        if (target instanceof ShopItem si) {
            return interactShopItem(si, player, effects);
        }

        if (target instanceof Shrine shrine) {
            shrine.used = true;
            if (shrine.type == ShrineType.HEALING_FOUNTAIN) {
                player.hp = player.getMaxHp();
                player.shield = player.getMaxShield();
                addFloatingText(shrine.x, shrine.y - 30, "Suối Thần: Đã hồi phục toàn bộ HP & Giáp!", shrine.type.themeColor);
                if (effects != null) {
                    effects.burstPalette(shrine.x, shrine.y, 40,
                            new Color(60, 240, 210), new Color(180, 255, 245), Color.WHITE);
                }
            } else if (shrine.type == ShrineType.FURY_ALTAR) {
                berserkTimer = 14.0;
                if (wm != null) wm.debugFillEnergy();
                addFloatingText(shrine.x, shrine.y - 30, "Đài Chiến Thần: Cuồng Nộ Bùng Nổ (+Tốc độ & Giáp)!", shrine.type.themeColor);
                if (effects != null) {
                    effects.burstPalette(shrine.x, shrine.y, 40,
                            new Color(255, 60, 60), new Color(255, 160, 50), new Color(255, 240, 100), Color.WHITE);
                }
            }
            return true;
        }

        if (target instanceof EventNode node) {
            return interactEventNode(node, player, wm, effects);
        }
        if (target == PORTAL_TOKEN) {
            return currentGameMap != null && currentGameMap.interactPortal();
        }
        return false;
    }

    private boolean interactEventNode(EventNode node, Player player, WeaponManager wm, EffectManager effects) {
        switch (node.variant) {
            case TREASURE -> {
                node.used = true;
                if (player != null) {
                    Item reward = player.getItems().rollEventChestItem(RND);
                    giveOrDropItem(reward, player, node.x, node.y + 12, "Rương Sự Kiện: ", true);
                }
                if (effects != null) {
                    effects.burstPalette(node.x, node.y, 32,
                            new Color(255, 215, 0), new Color(255, 245, 160), Color.WHITE);
                }
                return true;
            }
            case SACRIFICE -> {
                if (player == null || player.getMaxHp() <= 50) {
                    String msg = "Không đủ máu tối đa (cần > 50 HP tối đa) để hiến tế!";
                    addFloatingText(node.x, node.y - 28, msg, new Color(255, 95, 95));
                    if (messageListener != null) messageListener.accept(msg);
                    return true;
                }
                if (!player.reduceMaxHp(50)) {
                    return true;
                }
                node.used = true;
                List<Item> choices = player.getItems().rollDistinctItems(3, RND);
                addFloatingText(node.x, node.y - 28,
                        "Hiến tế -50 Max HP: Chọn 1 vật phẩm!", new Color(255, 215, 95));
                if (effects != null) {
                    effects.burstPalette(node.x, node.y, 36,
                            new Color(220, 45, 65), new Color(255, 195, 95), Color.WHITE);
                }
                if (sacrificeChoiceListener != null) {
                    sacrificeChoiceListener.accept(choices);
                } else if (!choices.isEmpty()) {
                    Item reward = choices.get(0);
                    player.grantItem(reward);
                    if (bossItemListener != null) bossItemListener.accept(reward);
                }
                return true;
            }
            case PORTAL -> {
                node.used = true;
                addFloatingText(node.x, node.y - 28, "Dịch chuyển sang màn tiếp theo!", new Color(115, 225, 255));
                if (effects != null) {
                    effects.burstPalette(node.x, node.y, 32,
                            new Color(65, 175, 255), new Color(195, 245, 255), Color.WHITE);
                }
                if (currentGameMap != null) {
                    currentGameMap.advanceToNextLevel();
                }
                return true;
            }
            case SUPPLY -> {
                node.used = true;
                if (player != null) {
                    player.hp = player.getMaxHp();
                    player.shield = player.getMaxShield();
                }
                if (wm != null) {
                    wm.fillAllUltimateEnergy();
                }
                String msg = "Trạm Tiếp Tế: Hồi đầy 100% Máu, Giáp & Ultimate!";
                addFloatingText(node.x, node.y - 28, msg, new Color(95, 245, 165));
                if (messageListener != null) messageListener.accept(msg);
                if (effects != null) {
                    effects.burstPalette(node.x, node.y, 36,
                            new Color(60, 235, 155), new Color(195, 255, 225), Color.WHITE);
                }
                return true;
            }
            case TAMING -> {
                node.used = true;
                addFloatingText(node.x, node.y - 28, "Thuần thú thành công!", new Color(255, 225, 95));
                if (tameSummonListener != null) {
                    tameSummonListener.accept(new double[]{node.x, node.y});
                }
                if (effects != null) {
                    effects.burstPalette(node.x, node.y, 34,
                            new Color(255, 215, 75), new Color(110, 240, 220), Color.WHITE);
                }
                return true;
            }
        }
        return false;
    }

    // =========================================================================
    // MAP HOOKS INTEGRATION
    // =========================================================================
    public void onRoomCleared(Room room, int tileSize) {
        if (room == null || "lobby".equals(room.getType())) return;

        // Tọa độ tâm phòng tính theo pixel
        double cx = (room.getTileX() + room.getTileWidth() / 2.0) * tileSize;
        double cy = (room.getTileY() + room.getTileHeight() / 2.0) * tileSize;

        // Sinh rương báu phòng
        boolean isBoss = room.isBoss();
        chests.add(new Chest(cx, cy, isBoss));
        addFloatingText(cx, cy - 35, isBoss ? "⭐ RƯƠNG BOSS HOÀNG KIM ⭐" : "BẢO RƯƠNG XUẤT HIỆN!",
                isBoss ? new Color(255, 70, 70) : new Color(255, 220, 40));
    }

    private boolean interactShopItem(ShopItem si, Player player, EffectManager effects) {
        if (player == null) return false;
        if (si.kind == ShopItemKind.HP_POTION && player.hp >= player.getMaxHp()) {
            addFloatingText(si.x, si.y - 24, "Đã đầy", new Color(255, 195, 115));
            return true;
        }
        if (si.kind == ShopItemKind.SHIELD_POTION && player.shield >= player.getMaxShield()) {
            addFloatingText(si.x, si.y - 24, "Đã đầy", new Color(150, 220, 255));
            return true;
        }
        if (player.getGold() < si.price) {
            addFloatingText(si.x, si.y - 24, "Không đủ vàng", new Color(255, 95, 95));
            return true;
        }
        player.spendGold(si.price);
        switch (si.kind) {
            case HP_POTION -> {
                player.hp = player.getMaxHp();
                addFloatingText(si.x, si.y - 24, "Hồi đầy 100% HP!", new Color(255, 110, 130));
            }
            case SHIELD_POTION -> {
                player.shield = player.getMaxShield();
                addFloatingText(si.x, si.y - 24, "Hồi đầy 100% Khiên!", new Color(115, 210, 255));
            }
            case PASSIVE_ITEM -> {
                giveOrDropItem(si.item, player, si.x, si.y, "Đã mua ", true);
            }
        }
        if (effects != null) {
            effects.burstPalette(si.x, si.y, 20, new Color(255, 215, 70), Color.WHITE);
        }
        shopItems.remove(si);
        return true;
    }

    public void onMonsterKilled(double x, double y, boolean isBoss) {
        if (isBoss) {
            int totalGold = 20 + RND.nextInt(11);
            spawnGoldCoins(x, y, totalGold, 4);
        } else {
            int totalGold = 1 + RND.nextInt(3);
            spawnGoldCoins(x, y, totalGold, 1);
        }
    }

    public void spawnGoldCoins(double x, double y, int totalGold, int coinCount) {
        if (totalGold <= 0) return;
        int n = Math.max(1, Math.min(totalGold, coinCount));
        int base = totalGold / n;
        int rem = totalGold % n;
        for (int i = 0; i < n; i++) {
            int val = base + (i < rem ? 1 : 0);
            drops.add(new LootDrop(x, y, DropType.COIN, val));
        }
    }

    public void onTutorialRoom1Cleared(Room room, int tileSize) {
        if (room == null) return;
        double cx = (room.getTileX() + room.getTileWidth() / 2.0) * tileSize;
        double cy = (room.getTileY() + room.getTileHeight() / 2.0) * tileSize;
        double minSeparation = tileSize * 3.5; // > 65 + 70 interact radii so hitboxes never overlap
        double[] chestPos = findWalkableTutorialSpot(room, tileSize,
                cx - 2.0 * tileSize, cy - 1.5 * tileSize, Double.NaN, Double.NaN, 0);
        double[] supplyPos = findWalkableTutorialSpot(room, tileSize,
                cx + 2.0 * tileSize, cy - 1.5 * tileSize, chestPos[0], chestPos[1], minSeparation);
        chests.add(new Chest(chestPos[0], chestPos[1], false));
        eventNodes.add(new EventNode(supplyPos[0], supplyPos[1], Room.EventVariant.SUPPLY));
        addFloatingText(cx, cy - 35, "Xuất hiện Rương thường & Hộp Tiếp Tế!", new Color(115, 245, 175));
    }

    private double[] findWalkableTutorialSpot(Room room, int tileSize, double targetX, double targetY,
                                              double avoidX, double avoidY, double minSep) {
        if (isValidTutorialSpot(room, tileSize, targetX, targetY, avoidX, avoidY, minSep)) {
            return new double[]{targetX, targetY};
        }
        int minCol = room.getTileX() + 2;
        int maxCol = room.getTileX() + room.getTileWidth() - 3;
        int minRow = room.getTileY() + 2;
        int maxRow = room.getTileY() + room.getTileHeight() - 3;
        double bestX = targetX;
        double bestY = targetY;
        double bestDist = Double.POSITIVE_INFINITY;
        for (int row = minRow; row <= maxRow; row++) {
            for (int col = minCol; col <= maxCol; col++) {
                double wx = (col + 0.5) * tileSize;
                double wy = (row + 0.5) * tileSize;
                if (!isValidTutorialSpot(room, tileSize, wx, wy, avoidX, avoidY, minSep)) continue;
                double d = Math.hypot(wx - targetX, wy - targetY);
                if (d < bestDist) {
                    bestDist = d;
                    bestX = wx;
                    bestY = wy;
                }
            }
        }
        return new double[]{bestX, bestY};
    }

    private boolean isValidTutorialSpot(Room room, int tileSize, double wx, double wy,
                                        double avoidX, double avoidY, double minSep) {
        if (minSep > 0 && !Double.isNaN(avoidX) && Math.hypot(wx - avoidX, wy - avoidY) < minSep) {
            return false;
        }
        for (TutorialSign sign : tutorialSigns) {
            if (Math.hypot(wx - sign.x, wy - sign.y) < tileSize * 2.0) return false;
        }
        // Keep clear of the horizontal door centerline near room left/right edges
        double doorY = (room.getTileY() + room.getTileHeight() / 2.0) * tileSize;
        double leftDoorX = (room.getTileX() + 1.5) * tileSize;
        double rightDoorX = (room.getTileX() + room.getTileWidth() - 1.5) * tileSize;
        if (Math.hypot(wx - leftDoorX, wy - doorY) < tileSize * 2.0
                || Math.hypot(wx - rightDoorX, wy - doorY) < tileSize * 2.0) {
            return false;
        }
        if (currentGameMap != null) {
            int col = (int) Math.floor(wx / tileSize);
            int row = (int) Math.floor(wy / tileSize);
            return currentGameMap.isWalkableTile(col, row) && currentGameMap.canStand(wx, wy, 20);
        }
        return true;
    }

    public void onTutorialBossCleared(Room room, int tileSize) {
        if (room == null) return;
        double cx = (room.getTileX() + room.getTileWidth() / 2.0) * tileSize;
        double cy = (room.getTileY() + room.getTileHeight() / 2.0) * tileSize;
        chests.add(new Chest(cx, cy, true));
        tutorialSigns.add(new TutorialSign(
                cx - 78, cy - 28,
                "PHÒNG 4 · RƯƠNG BOSS & CỔNG",
                "• Mở Rương Boss [E]: nhận 1 Item & rơi 1 Vũ khí mới",
                "• Lại gần vũ khí dưới đất, bấm [E] để đổi trực tiếp",
                "• Đủ 5/5 Item: lại gần Item rơi, click ô Item trên HUD rồi bấm [E] để đổi",
                "• Lại gần Cổng và bấm [E] để hoàn thành hướng dẫn!"
        ));
        addFloatingText(cx, cy - 38, "⭐ RƯƠNG BOSS HOÀNG KIM ⭐", new Color(255, 70, 70));
    }

    public void onPropBreak(String kind, double x, double y) {
        // Tỷ lệ rơi vật phẩm khi người chơi bắn/chém vỡ đồ vật trên bản đồ
        if (kind == null) return;

        if (kind.startsWith("pumpkin")) { // Bí ngô rơi kẹo tốc độ + máu
            drops.add(new LootDrop(x, y, DropType.SPEED));
            if (RND.nextDouble() < 0.5) drops.add(new LootDrop(x, y, DropType.HEART));
        } else if (kind.equals("cage")) { // Phá lồng sắt cứu đồng minh: rơi cả máu và năng lượng
            drops.add(new LootDrop(x, y, DropType.HEART));
            drops.add(new LootDrop(x, y, DropType.ENERGY));
            drops.add(new LootDrop(x, y, DropType.SPEED));
        } else if (kind.equals("armor")) { // Giáp vỡ rơi mảnh khiên
            drops.add(new LootDrop(x, y, DropType.SHIELD));
        } else if (kind.equals("potion") || kind.equals("vial") || kind.equals("bottle")) { // Bình phép
            drops.add(new LootDrop(x, y, RND.nextBoolean() ? DropType.ENERGY : DropType.HEART));
        } else if (kind.equals("crate") || kind.equals("barrel") || kind.equals("pot") || kind.equals("urn")) {
            if (RND.nextDouble() < 0.50) {
                DropType[] pool = {DropType.HEART, DropType.SHIELD, DropType.ENERGY, DropType.COIN, DropType.BOMB};
                drops.add(new LootDrop(x, y, pool[RND.nextInt(pool.length)]));
            }
        } else if (kind.equals("shelf") || kind.equals("table")) {
            if (RND.nextDouble() < 0.45) {
                drops.add(new LootDrop(x, y, RND.nextBoolean() ? DropType.ENERGY : DropType.COIN));
            }
        } else if (kind.equals("bonepile")) {
            if (RND.nextDouble() < 0.30) {
                drops.add(new LootDrop(x, y, DropType.SHIELD));
            }
        }
    }

    public void onLevelChange(int level, GameMap gameMap) {
        onLevelChange(level, gameMap, null);
    }

    public void onLevelChange(int level, GameMap gameMap, Player player) {
        currentLevel = level;
        currentGameMap = gameMap;
        drops.clear();
        weaponDrops.clear();
        groundItems.clear();
        chests.clear();
        shrines.clear();
        eventNodes.clear();
        shopItems.clear();
        hasShopCounter = false;
        tutorialSigns.clear();
        notifications.clear();
        speedBuffTimer = 0;
        berserkTimer = 0;

        if (gameMap == null) return;
        List<Room> rooms = gameMap.getRooms();
        if (rooms == null || rooms.isEmpty()) return;

        int ts = gameMap.getTileSize();

        if (gameMap.isTutorial()) {
            double spawnX = gameMap.getSpawnX();
            double spawnY = gameMap.getSpawnY();
            tutorialSigns.add(new TutorialSign(
                    spawnX - 56, spawnY - 22,
                    "PHÒNG 1 · DI CHUYỂN & VŨ KHÍ",
                    "• W, A, S, D: Di chuyển  |  SHIFT: Chạy nhanh",
                    "• Phím 1, 2, 3: Đổi giữa 3 vũ khí đang cầm",
                    "• Đi qua cửa bên phải để sang Phòng 2"
            ));
            if (rooms.size() > 1) {
                Room r1 = rooms.get(1);
                double r1y = (r1.getTileY() + r1.getTileHeight() / 2.0) * ts;
                tutorialSigns.add(new TutorialSign(
                        (r1.getTileX() + 3.5) * ts, r1y - 44,
                        "PHÒNG 2 · TẤN CÔNG & KỸ NĂNG",
                        "• Chuột Trái (LMB): Tấn công thường",
                        "• Phím Q: Tung Kỹ năng vũ khí",
                        "• Diệt hết quái để nhận Rương & Hộp Tiếp Tế!"
                ));
            }
            if (rooms.size() > 2) {
                Room r2 = rooms.get(2);
                double r2y = (r2.getTileY() + r2.getTileHeight() / 2.0) * ts;
                tutorialSigns.add(new TutorialSign(
                        (r2.getTileX() + 3.5) * ts, r2y - 44,
                        "PHÒNG 3 · TUYỆT CHIÊU ULTIMATE",
                        "• Phím R: Kích hoạt Ultimate (đã sạc 100% ở phòng 2)",
                        "• Hạ hết quái để mở đường sang Phòng Boss!"
                ));
            }
            return;
        }

        // 1. Đặt Suối Sinh Mệnh ở Phòng Sảnh (Lobby) gần điểm xuất phát
        Room lobby = rooms.get(0);
        double spawnX = gameMap.getSpawnX();
        double spawnY = gameMap.getSpawnY();
        // Đặt suối cách điểm xuất phát 70px để tiện tương tác trước khi vào ải
        double sx = spawnX + 80.0;
        double sy = spawnY - 30.0;
        shrines.add(new Shrine(sx, sy, ShrineType.HEALING_FOUNTAIN));

        // 2. Đặt Đài Chiến Thần ở một phòng khác trong màn
        if (rooms.size() > 2) {
            Room specialRoom = rooms.get(Math.min(2, rooms.size() - 2));
            double ax = (specialRoom.getTileX() + specialRoom.getTileWidth() / 2.0) * ts;
            double ay = (specialRoom.getTileY() + specialRoom.getTileHeight() / 2.0) * ts;
            shrines.add(new Shrine(ax, ay, ShrineType.FURY_ALTAR));
        }

        // 3. Đặt đối tượng sự kiện ở giữa các Phòng Event & Quầy hàng ở Phòng Shop
        for (Room r : rooms) {
            if (r.isEvent() && r.getEventVariant() != null) {
                double ex = (r.getTileX() + r.getTileWidth() / 2.0) * ts;
                double ey = (r.getTileY() + r.getTileHeight() / 2.0) * ts;
                eventNodes.add(new EventNode(ex, ey, r.getEventVariant()));
            } else if (r.isShop()) {
                populateShopRoom(r, ts, level, player);
            }
        }
    }

    private void populateShopRoom(Room room, int ts, int level, Player player) {
        double cx = (room.getTileX() + room.getTileWidth() / 2.0) * ts;
        double cy = (room.getTileY() + room.getTileHeight() / 2.0) * ts;
        hasShopCounter = true;
        shopCounterX = cx;
        shopCounterY = cy - 48.0;

        int totalWanted = 4 + RND.nextInt(3); // 4..6 items
        int hpPrice = scaleShopPrice(20 + RND.nextInt(11), level);
        int shieldPrice = scaleShopPrice(20 + RND.nextInt(11), level);

        List<ShopItemSpec> specs = new ArrayList<>();
        specs.add(new ShopItemSpec(ShopItemKind.HP_POTION, null, hpPrice));
        specs.add(new ShopItemSpec(ShopItemKind.SHIELD_POTION, null, shieldPrice));

        List<Item> available = new ArrayList<>();
        java.util.Collections.addAll(available, Item.values());
        java.util.Collections.shuffle(available, RND);
        int passiveWanted = Math.min(totalWanted - 2, available.size());
        for (int i = 0; i < passiveWanted; i++) {
            Item candidate = available.get(i);
            int regularBasePrice = 70 + RND.nextInt(11);
            int price = computeShopPassiveItemPrice(candidate, regularBasePrice, level);
            specs.add(new ShopItemSpec(ShopItemKind.PASSIVE_ITEM, candidate, price));
        }

        double spacing = 56.0;
        double startX = cx - ((specs.size() - 1) * spacing) / 2.0;
        double itemY = cy + 16.0;
        for (int i = 0; i < specs.size(); i++) {
            ShopItemSpec spec = specs.get(i);
            shopItems.add(new ShopItem(startX + i * spacing, itemY, spec.kind, spec.item, spec.price));
        }
    }

    public static int computeShopPassiveItemPrice(Item item, int regularBasePrice, int level) {
        double effectiveBase = (item != null && item.isResonanceItem())
                ? regularBasePrice * 1.6
                : regularBasePrice;
        return scaleShopPrice(effectiveBase, level);
    }

    public static int scaleShopPrice(double baseStage1Price, int level) {
        int stageMinusOne = Math.max(0, level);
        return (int) Math.round(baseStage1Price * Math.pow(1.25, stageMinusOne));
    }

    private record ShopItemSpec(ShopItemKind kind, Item item, int price) {}

    /** Trả về danh sách POI để vẽ lên Minimap: [x, y, type] (type 1.0 = Chest, 2.0 = Shrine) */
    public List<double[]> getPoiPositions() {
        List<double[]> list = new ArrayList<>();
        for (Chest c : chests) {
            if (!c.opened) list.add(new double[]{c.x, c.y, 1.0});
        }
        for (Shrine s : shrines) {
            if (!s.used) list.add(new double[]{s.x, s.y, 2.0});
        }
        for (EventNode e : eventNodes) {
            if (!e.used) list.add(new double[]{e.x, e.y, 2.0});
        }
        for (WeaponDrop wd : weaponDrops) {
            list.add(new double[]{wd.x, wd.y, 1.0});
        }
        for (GroundItem gi : groundItems) {
            list.add(new double[]{gi.x, gi.y, 1.0});
        }
        return list;
    }

    public GroundItem findClosestGroundItem(double px, double py) {
        GroundItem best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        for (GroundItem gi : groundItems) {
            double d = Math.hypot(px - gi.x, py - gi.y);
            if (d <= 60.0 && d < bestDist) {
                bestDist = d;
                best = gi;
            }
        }
        return best;
    }

    public String getNearbyGroundItemName(double px, double py) {
        GroundItem gi = findClosestGroundItem(px, py);
        return gi != null && gi.item != null ? gi.item.displayName() : null;
    }

    public boolean swapSelectedSlotWithGroundItem(int slotIndex, double px, double py,
                                                  Player player, EffectManager effects) {
        if (player == null) return false;
        GroundItem gi = findClosestGroundItem(px, py);
        if (gi == null || gi.item == null) return false;
        Item newItem = gi.item;
        Item oldItem = player.swapItemAt(slotIndex, newItem);
        if (oldItem == null) return false;
        groundItems.remove(gi);
        spawnGroundItemAt(oldItem, px, py);
        addFloatingText(px, py - 24,
                "Đổi: " + oldItem.displayName() + " ↔ " + newItem.displayName(),
                newItem.glowColor());
        if (messageListener != null) {
            messageListener.accept("Đã đổi " + oldItem.displayName() + " lấy " + newItem.displayName() + ".");
        }
        if (effects != null) {
            effects.burstPalette(px, py, 20, newItem.primaryColor(), newItem.glowColor(), Color.WHITE);
        }
        return true;
    }

    public void giveOrDropItem(Item item, Player player, double px, double py,
                               String sourcePrefix, boolean notifyListener) {
        if (item == null || player == null) return;
        if (player.grantItem(item)) {
            addFloatingText(px, py - 28, sourcePrefix + item.displayName(), item.glowColor());
            if (notifyListener && bossItemListener != null) {
                bossItemListener.accept(item);
            }
        } else {
            spawnGroundItemNearPlayer(item, px, py);
            addFloatingText(px, py - 28,
                    "Túi đầy (5/5)! Rơi " + item.displayName() + " xuống đất",
                    new Color(255, 205, 100));
            if (messageListener != null) {
                messageListener.accept("Túi đầy (5/5)! " + item.displayName() + " đã rơi xuống đất.");
            }
        }
    }

    public GroundItem spawnGroundItemNearPlayer(Item item, double px, double py) {
        if (item == null) return null;
        double[] spot = findSafeGroundItemSpot(px, py, false);
        GroundItem gi = new GroundItem(px, py, spot[0], spot[1], item);
        groundItems.add(gi);
        return gi;
    }

    private GroundItem spawnGroundItemAt(Item item, double px, double py) {
        if (item == null) return null;
        double[] spot = isGroundItemSpotValid(px, py, 56.0, 0.0)
                ? new double[]{px, py}
                : findSafeGroundItemSpot(px, py, true);
        GroundItem gi = new GroundItem(px, py, spot[0], spot[1], item);
        groundItems.add(gi);
        return gi;
    }

    private double[] findSafeGroundItemSpot(double px, double py, boolean allowOriginFirst) {
        if (allowOriginFirst && isGroundItemSpotValid(px, py, 56.0, 32.0)) {
            return new double[]{px, py};
        }
        double[] radii = {40.0, 56.0, 72.0, 26.0, 88.0};
        for (double minGroundGap : new double[]{32.0, 0.0}) {
            for (double minShopGap : new double[]{60.0, 44.0}) {
                for (double r : radii) {
                    for (int i = 0; i < 16; i++) {
                        double angle = (Math.PI * 2.0 * i) / 16.0;
                        double cx = px + Math.cos(angle) * r;
                        double cy = py + Math.sin(angle) * r;
                        if (isGroundItemSpotValid(cx, cy, minShopGap, minGroundGap)) {
                            return new double[]{cx, cy};
                        }
                    }
                }
            }
        }
        return new double[]{px, py};
    }

    private boolean isGroundItemSpotValid(double cx, double cy, double minShopGap, double minGroundGap) {
        if (currentGameMap != null && !currentGameMap.canStand(cx, cy, 14.0)) {
            return false;
        }
        if (minShopGap > 0) {
            for (ShopItem si : shopItems) {
                if (Math.hypot(cx - si.x, cy - si.y) < minShopGap) {
                    return false;
                }
            }
        }
        if (minGroundGap > 0) {
            for (GroundItem gi : groundItems) {
                if (Math.hypot(cx - gi.x, cy - gi.y) < minGroundGap) {
                    return false;
                }
            }
        }
        return true;
    }

    public List<GroundItem> getGroundItems() {
        return java.util.Collections.unmodifiableList(groundItems);
    }

    // =========================================================================
    // DRAWING
    // =========================================================================
    public void draw(Graphics2D g2, double px, double py) {
        draw(g2, px, py, null, false);
    }

    public void draw(Graphics2D g2, double px, double py, WeaponManager wm) {
        draw(g2, px, py, wm, false);
    }

    public void draw(Graphics2D g2, double px, double py, WeaponManager wm, boolean inventoryFull) {
        var oldComp = g2.getComposite();
        var oldHints = g2.getRenderingHints();
        // Chuẩn thẩm mỹ 16-bit Pixel Art: Tắt khử răng cưa vector, giữ pixel sắc nét
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        Object closest = findClosestInteractable(px, py);

        // 1. Vẽ Đài Tế / Suối Thần
        for (Shrine shrine : shrines) {
            shrine.draw(g2, shrine == closest);
        }

        // 1.5 Vẽ đối tượng Phòng Event
        for (EventNode eventNode : eventNodes) {
            eventNode.draw(g2, eventNode == closest);
        }

        // 2. Vẽ Bảo Rương
        for (Chest chest : chests) {
            chest.draw(g2, chest == closest);
        }

        // 2.5 Vẽ Vũ Khí & Item Rơi Dưới Đất
        for (WeaponDrop wd : weaponDrops) {
            wd.draw(g2, wm != null ? wm.icon(wd.weapon) : null, wd == closest);
        }
        GroundItem closestGround = findClosestGroundItem(px, py);
        for (GroundItem gi : groundItems) {
            gi.draw(g2, gi == closestGround, inventoryFull);
        }

        // 2.6 Vẽ Quầy Cửa Hàng & Vật Phẩm Đang Bán
        if (hasShopCounter) {
            drawShopCounter(g2);
        }
        for (ShopItem si : shopItems) {
            si.draw(g2, si == closest);
        }

        // 2.8 Vẽ Gợi Ý Tương Tác Cổng Chuyển Màn
        if (closest == PORTAL_TOKEN && currentGameMap != null) {
            double[] portal = currentGameMap.getPortalWorldPosition();
            if (portal != null) {
                String label = currentGameMap.isTutorial() ? "Hoàn Thành Hướng Dẫn" : "Qua Màn Mới";
                drawPromptBadge(g2, (int) Math.round(portal[0]), (int) Math.round(portal[1]) - 36, label);
            }
        }

        // 2.9 Vẽ Biển Báo Hướng Dẫn
        for (TutorialSign sign : tutorialSigns) {
            sign.draw(g2, px, py);
        }

        // 3. Vẽ Vật Phẩm Rơi
        for (LootDrop drop : drops) {
            drop.draw(g2);
        }

        // 4. Vẽ Chữ Bay
        for (FloatingNotification notif : notifications) {
            notif.draw(g2);
        }

        g2.setComposite(oldComp);
        g2.setRenderingHints(oldHints);
    }

    private void drawShopCounter(Graphics2D g2) {
        int cx = (int) Math.round(shopCounterX);
        int cy = (int) Math.round(shopCounterY);
        if (shopCounterSprite != null) {
            int w = 180;
            int h = Math.max(48, (int) Math.round(shopCounterSprite.getHeight() * (w / (double) shopCounterSprite.getWidth())));
            g2.drawImage(shopCounterSprite, cx - w / 2, cy - h / 2, w, h, null);
            return;
        }
        // Clean 16-bit pixel-art wooden shop counter + striped awning fallback
        int w = 172;
        int h = 64;
        int x = cx - w / 2;
        int y = cy - h / 2;
        // Shadow
        g2.setColor(new Color(0, 0, 0, 105));
        g2.fillRect(x + 4, y + h - 4, w - 8, 8);
        // Wooden counter base
        g2.setColor(new Color(65, 38, 18));
        g2.fillRect(x + 8, y + 28, w - 16, 32);
        g2.setColor(new Color(132, 82, 42));
        g2.fillRect(x + 10, y + 30, w - 20, 26);
        g2.setColor(new Color(175, 118, 65));
        g2.fillRect(x + 6, y + 26, w - 12, 7);
        // Striped awning canopy (red & cream)
        int stripes = 8;
        int sw = w / stripes;
        for (int i = 0; i < stripes; i++) {
            g2.setColor((i % 2 == 0) ? new Color(195, 52, 48) : new Color(245, 232, 200));
            g2.fillRect(x + i * sw, y, sw, 22);
            g2.setColor((i % 2 == 0) ? new Color(145, 32, 28) : new Color(205, 188, 150));
            g2.fillRect(x + i * sw, y + 20, sw, 5);
        }
        g2.setColor(new Color(35, 20, 10));
        g2.drawRect(x, y, w, 25);
        g2.drawRect(x + 8, y + 28, w - 16, 32);
    }

    private static void drawPromptBadge(Graphics2D g2, int x, int y, String label) {
        g2.setFont(PROMPT_FONT);
        FontMetrics fm = g2.getFontMetrics();
        int keyW = 18, keyH = 16;
        int textW = fm.stringWidth(label);
        int totalW = keyW + textW + 16;
        int totalH = 22;
        int bx = x - totalW / 2;
        int by = y - totalH / 2;

        // 1. Khung hộp thoại 16-bit Pixel RPG UI Box
        // 1px viền đen ngoài
        g2.setColor(new Color(10, 12, 18));
        g2.fillRect(bx - 1, by - 1, totalW + 2, totalH + 2);

        // Nền đá phiến xanh đen đậm
        g2.setColor(new Color(18, 24, 34, 245));
        g2.fillRect(bx, by, totalW, totalH);

        // Viền gờ kim loại 16-bit (Highlight góc trên-trái, Shadow góc dưới-phải)
        g2.setColor(new Color(240, 200, 60)); // Vàng sáng
        g2.fillRect(bx, by, totalW, 1);
        g2.fillRect(bx, by, 1, totalH);
        g2.setColor(new Color(110, 75, 15)); // Nâu đồng bóng
        g2.fillRect(bx, by + totalH - 1, totalW, 1);
        g2.fillRect(bx + totalW - 1, by, 1, totalH);

        // 2. Phím [E] nổi 16-bit Pixel Button
        int kx = bx + 3;
        int ky = by + 3;
        g2.setColor(new Color(10, 12, 18));
        g2.fillRect(kx - 1, ky - 1, keyW + 2, keyH + 2); // Viền nút
        g2.setColor(new Color(220, 170, 35)); // Mặt nút
        g2.fillRect(kx, ky, keyW, keyH);
        // Bevel 3D nút nổi
        g2.setColor(new Color(255, 240, 130)); // Cạnh sáng trên & trái
        g2.fillRect(kx, ky, keyW, 1);
        g2.fillRect(kx, ky, 1, keyH);
        g2.setColor(new Color(130, 90, 15));  // Cạnh tối dưới & phải
        g2.fillRect(kx, ky + keyH - 1, keyW, 1);
        g2.fillRect(kx + keyW - 1, ky, 1, keyH);

        // Chữ "E" pixel đậm
        g2.setColor(new Color(20, 20, 25));
        g2.drawString("E", kx + 5, ky + 12);

        // 3. Nhãn văn bản kèm đổ bóng đen 1px
        int tx = bx + keyW + 8;
        int ty = by + 15;
        g2.setColor(new Color(0, 0, 0, 220));
        g2.drawString(label, tx + 1, ty + 1);
        g2.setColor(Color.WHITE);
        g2.drawString(label, tx, ty);

        // 4. Mũi tên pixel chỉ xuống (16-bit Stepped Pixel Arrow)
        int arrowY = by + totalH;
        g2.setColor(new Color(10, 12, 18));
        g2.fillRect(x - 4, arrowY, 9, 1);
        g2.fillRect(x - 3, arrowY + 1, 7, 1);
        g2.fillRect(x - 2, arrowY + 2, 5, 1);
        g2.fillRect(x - 1, arrowY + 3, 3, 1);
        g2.fillRect(x, arrowY + 4, 1, 1);

        g2.setColor(new Color(240, 200, 60));
        g2.fillRect(x - 3, arrowY, 7, 1);
        g2.fillRect(x - 2, arrowY + 1, 5, 1);
        g2.fillRect(x - 1, arrowY + 2, 3, 1);
        g2.fillRect(x, arrowY + 3, 1, 1);
    }
}
