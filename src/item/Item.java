package item;

import java.awt.Color;

/**
 * Exclusive items that can only be obtained from Boss Room chests.
 */
public enum Item {
    REVIVE_ARMOR(
            "Giáp hồi sinh",
            "Hồi sinh 1 lần sau khi chết (biến mất sau khi dùng)",
            new Color(255, 205, 70),
            new Color(255, 245, 170)
    ),
    HEART_BOX(
            "Hộp trái tim",
            "Tăng giới hạn máu (+50 HP tối đa)",
            new Color(255, 75, 110),
            new Color(255, 185, 200)
    ),
    HARD_ARMOR(
            "Giáp cứng",
            "Giảm sát thương nhận vào từng hit đi 10",
            new Color(120, 175, 235),
            new Color(205, 230, 255)
    ),
    HOURGLASS(
            "Đồng hồ cát",
            "Giảm thời gian hồi chiêu đi 10%",
            new Color(95, 225, 215),
            new Color(195, 255, 250)
    ),
    GLOVES(
            "Găng tay",
            "Tăng tốc đánh thường lên 10%",
            new Color(255, 145, 70),
            new Color(255, 220, 170)
    ),
    WIND_BOOTS(
            "Giày gió",
            "Tăng tốc độ đi bộ lên 8%",
            new Color(90, 240, 155),
            new Color(195, 255, 220)
    ),
    BERSERKER_HELM(
            "Mũ cuồng nhân",
            "Gây x2 sát thương nhưng nhận x2 sát thương",
            new Color(230, 55, 55),
            new Color(255, 165, 150)
    ),
    BATTERY(
            "Cục pin",
            "Sạc ulti nhanh hơn 10%",
            new Color(245, 220, 55),
            new Color(255, 250, 175)
    ),
    GOLDEN_HEADBAND(
            "Vòng kim cô",
            "Giảm 15% damage nhận vào, giảm 10% tốc độ, giảm 15% damage gây ra",
            new Color(255, 210, 65),
            new Color(255, 245, 175),
            "Gậy Như Ý",
            "Bỏ hết debuff tốc độ & sát thương; mỗi 7s triệu hồi 1 phân thân (tối đa 3, chỉ số = 50% bản thân, phân thân mới thay thế phân thân cũ nhất)"
    ),
    RED_HARE(
            "Ngựa xích thố",
            "Tăng 20% tốc độ, miễn nhiễm damage từ môi trường",
            new Color(225, 60, 45),
            new Color(255, 175, 120),
            "Azure Dragon Guan Dao",
            "Tăng 100% damage nhận vào nhưng tăng 300% damage gây ra"
    ),
    DAOIST_ROBE(
            "Đạo bào",
            "Tăng giới hạn giáp lên 200",
            new Color(85, 195, 235),
            new Color(195, 245, 255),
            "Calligraphy Brush",
            "Ultimate của Calligraphy Brush không chỉ định hình quái mà trực tiếp kết liễu luôn quái"
    ),
    DEMON_HEART(
            "Trái tim quỷ",
            "Sạc ultimate nhanh hơn 30%, tăng 10% damage gây ra; mỗi phòng trừ boss sinh thêm 2 quái, quái +15% damage & +30% máu",
            new Color(185, 35, 95),
            new Color(255, 115, 165),
            "The Demon-Cursed Katana",
            "Sạc ultimate nhanh hơn 50%, gây damage hồi 10% máu; mỗi phòng trừ boss sinh thêm 4 quái, quái +30% damage & +50% máu"
    );

    public static final int HEART_BOX_HP_BONUS = 50;
    public static final int HARD_ARMOR_FLAT_REDUCTION = 10;
    public static final double HOURGLASS_COOLDOWN_SCALE = 0.90;
    public static final double GLOVES_ATTACK_SPEED_MULTIPLIER = 1.10;
    public static final double WIND_BOOTS_MOVE_SPEED_MULTIPLIER = 1.08;
    public static final double BERSERKER_DAMAGE_MULTIPLIER = 2.0;
    public static final double BATTERY_CHARGE_MULTIPLIER = 1.10;
    public static final double GOLDEN_HEADBAND_INCOMING_MULTIPLIER = 0.85;
    public static final double GOLDEN_HEADBAND_SPEED_MULTIPLIER = 0.90;
    public static final double GOLDEN_HEADBAND_DAMAGE_MULTIPLIER = 0.85;
    public static final double RED_HARE_SPEED_MULTIPLIER = 1.20;
    public static final double RED_HARE_GUANDAO_INCOMING_MULTIPLIER = 2.0;
    public static final double RED_HARE_GUANDAO_DAMAGE_MULTIPLIER = 4.0;
    public static final int DAOIST_ROBE_MAX_SHIELD = 200;
    public static final double DEMON_HEART_CHARGE_MULTIPLIER = 1.30;
    public static final double DEMON_HEART_KATANA_CHARGE_MULTIPLIER = 1.50;
    public static final double DEMON_HEART_DAMAGE_MULTIPLIER = 1.10;
    public static final double DEMON_HEART_KATANA_LIFESTEAL = 0.10;

    private final String displayName;
    private final String description;
    private final Color primaryColor;
    private final Color glowColor;
    private final String synergyWeapon;
    private final String synergyDescription;

    Item(String displayName, String description, Color primaryColor, Color glowColor) {
        this(displayName, description, primaryColor, glowColor, "", "");
    }

    Item(String displayName, String description, Color primaryColor, Color glowColor,
         String synergyWeapon, String synergyDescription) {
        this.displayName = displayName;
        this.description = description;
        this.primaryColor = primaryColor;
        this.glowColor = glowColor;
        this.synergyWeapon = synergyWeapon;
        this.synergyDescription = synergyDescription;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    public Color primaryColor() {
        return primaryColor;
    }

    public Color glowColor() {
        return glowColor;
    }

    public String synergyWeapon() {
        return synergyWeapon;
    }

    public String synergyDescription() {
        return synergyDescription;
    }

    /** True for the 4 items that have weapon-specific resonance synergies. */
    public boolean isResonanceItem() {
        return synergyWeapon != null && !synergyWeapon.isEmpty();
    }
}
