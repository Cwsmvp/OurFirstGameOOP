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
    );

    public static final int HEART_BOX_HP_BONUS = 50;
    public static final int HARD_ARMOR_FLAT_REDUCTION = 10;
    public static final double HOURGLASS_COOLDOWN_SCALE = 0.90;
    public static final double GLOVES_ATTACK_SPEED_MULTIPLIER = 1.10;
    public static final double WIND_BOOTS_MOVE_SPEED_MULTIPLIER = 1.08;
    public static final double BERSERKER_DAMAGE_MULTIPLIER = 2.0;
    public static final double BATTERY_CHARGE_MULTIPLIER = 1.10;

    private final String displayName;
    private final String description;
    private final Color primaryColor;
    private final Color glowColor;

    Item(String displayName, String description, Color primaryColor, Color glowColor) {
        this.displayName = displayName;
        this.description = description;
        this.primaryColor = primaryColor;
        this.glowColor = glowColor;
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
}
