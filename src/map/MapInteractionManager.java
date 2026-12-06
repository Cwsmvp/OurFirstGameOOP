package map;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import entity.Monster;
import entity.Player;
import entity.combat.EffectManager;
import entity.skill.Skill;
import entity.weapons.Weapon;
import entity.weapons.WeaponManager;
import item.Item;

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

    public static final class LootDrop {
        public double x, y, z;
        public double vx, vy, vz;
        public final DropType type;
        public double life = 35.0;
        public double animTimer = RND.nextDouble() * 6.28;
        public boolean collected = false;

        public LootDrop(double x, double y, DropType type) {
            this.x = x;
            this.y = y;
            this.type = type;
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

                // Hiệu ứng nam châm hút về người chơi khi lại gần
                double dx = px - x;
                double dy = py - y;
                double dist = Math.hypot(dx, dy);
                if (dist < 75.0 && dist > 1.0) {
                    double pull = (75.0 - dist) / 75.0 * 280.0;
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
    private final List<Chest> chests = new ArrayList<>();
    private final List<Shrine> shrines = new ArrayList<>();
    private final List<EventNode> eventNodes = new ArrayList<>();
    private final List<FloatingNotification> notifications = new ArrayList<>();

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

        // Cập nhật Shrines, Chests & EventNodes
        for (Chest chest : chests) chest.update(dt);
        for (Shrine shrine : shrines) shrine.update(dt);
        for (EventNode eventNode : eventNodes) eventNode.update(dt);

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
                addFloatingText(drop.x, drop.y - 12, "+15 Vàng", drop.type.primary);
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

    // =========================================================================
    // INTERACTION (PHÍM [E])
    // =========================================================================
    public boolean interact(double px, double py, Player player, WeaponManager wm,
                            EffectManager effects, List<Monster> monsters) {
        // 1. Kiểm tra rương gần nhất (< 65px)
        for (Chest chest : chests) {
            if (!chest.opened && Math.hypot(px - chest.x, py - chest.y) <= 65.0) {
                chest.opened = true;
                if (chest.isBossChest && player != null) {
                    Item reward = player.grantBossChestItem(RND);
                    addFloatingText(chest.x, chest.y - 28,
                            "Nhận được vật phẩm " + reward.displayName(),
                            reward.glowColor());
                    if (bossItemListener != null) {
                        bossItemListener.accept(reward);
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

                // Phun ra 4 - 7 phần thưởng
                int dropCount = chest.isBossChest ? 7 : 4;
                DropType[] options = {DropType.HEART, DropType.SHIELD, DropType.ENERGY, DropType.SPEED, DropType.COIN};
                for (int i = 0; i < dropCount; i++) {
                    DropType dt = (i == 0) ? DropType.HEART : (i == 1) ? DropType.SHIELD : options[RND.nextInt(options.length)];
                    drops.add(new LootDrop(chest.x, chest.y, dt));
                }
                return true;
            }
        }

        // 2. Kiểm tra Đài Tế / Suối Thần gần nhất (< 70px)
        for (Shrine shrine : shrines) {
            if (!shrine.used && Math.hypot(px - shrine.x, py - shrine.y) <= 70.0) {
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
        }

        // 3. Kiểm tra Phòng Event (< 70px)
        for (EventNode node : eventNodes) {
            if (!node.used && Math.hypot(px - node.x, py - node.y) <= 70.0) {
                return interactEventNode(node, player, wm, effects);
            }
        }
        return false;
    }

    private boolean interactEventNode(EventNode node, Player player, WeaponManager wm, EffectManager effects) {
        switch (node.variant) {
            case TREASURE -> {
                node.used = true;
                if (player != null) {
                    Item reward = player.grantBossChestItem(RND);
                    addFloatingText(node.x, node.y - 28,
                            "Rương Sự Kiện: " + reward.displayName(), reward.glowColor());
                    if (bossItemListener != null) bossItemListener.accept(reward);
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
        currentLevel = level;
        currentGameMap = gameMap;
        drops.clear();
        chests.clear();
        shrines.clear();
        eventNodes.clear();
        notifications.clear();
        speedBuffTimer = 0;
        berserkTimer = 0;

        if (gameMap == null) return;
        List<Room> rooms = gameMap.getRooms();
        if (rooms == null || rooms.isEmpty()) return;

        int ts = gameMap.getTileSize();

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

        // 3. Đặt đối tượng sự kiện ở giữa các Phòng Event
        for (Room r : rooms) {
            if (r.isEvent() && r.getEventVariant() != null) {
                double ex = (r.getTileX() + r.getTileWidth() / 2.0) * ts;
                double ey = (r.getTileY() + r.getTileHeight() / 2.0) * ts;
                eventNodes.add(new EventNode(ex, ey, r.getEventVariant()));
            }
        }
    }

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
        return list;
    }

    // =========================================================================
    // DRAWING
    // =========================================================================
    public void draw(Graphics2D g2, double px, double py) {
        var oldComp = g2.getComposite();
        var oldHints = g2.getRenderingHints();
        // Chuẩn thẩm mỹ 16-bit Pixel Art: Tắt khử răng cưa vector, giữ pixel sắc nét
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // 1. Vẽ Đài Tế / Suối Thần
        for (Shrine shrine : shrines) {
            boolean canInteract = !shrine.used && Math.hypot(px - shrine.x, py - shrine.y) <= 70.0;
            shrine.draw(g2, canInteract);
        }

        // 1.5 Vẽ đối tượng Phòng Event
        for (EventNode eventNode : eventNodes) {
            boolean canInteract = !eventNode.used && Math.hypot(px - eventNode.x, py - eventNode.y) <= 70.0;
            eventNode.draw(g2, canInteract);
        }

        // 2. Vẽ Bảo Rương
        for (Chest chest : chests) {
            boolean canInteract = !chest.opened && Math.hypot(px - chest.x, py - chest.y) <= 65.0;
            chest.draw(g2, canInteract);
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
