package entity;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import Main.GamePanel;

/** Phần vẽ dùng chung của quái. Chỉ đọc trạng thái, không thay đổi logic. */
public final class MonsterRenderer {

    private static final Color[] STAGE_TELEGRAPH_COLORS = {
        new Color(175, 80, 255),
        new Color(40, 215, 130),
        new Color(50, 205, 255),
        new Color(255, 75, 175),
        new Color(255, 90, 30)
    };

    private MonsterRenderer() {
    }

    static void drawDefault(Graphics2D g2, Monster m) {
        if (!m.isBlinkVisible()) return;
        g2.setColor(Color.RED);
        g2.fillOval(m.x, m.y, GamePanel.TILE_SIZE, GamePanel.TILE_SIZE);
    }

    /** visualScale: quai dang duoc ve phong to quanh chan bao nhieu lan, thanh mau duoc nang len tuong ung. */
    public static void drawHealthBar(Graphics2D g2, Monster m, double visualScale) {
        if (!m.isAlive() || m.isEncounterBoss()) return;

        int healthBarWidth = m.healthBarWidth();
        double fittedSpriteTop = m.fittedSpriteTop();
        int barHeight = Math.max(9, healthBarWidth * (724 / 3) / 2172);
        int centerX = (int) Math.round(m.x());
        int barX = centerX - healthBarWidth / 2;
        double feetY = m.y + GamePanel.TILE_SIZE;
        int barY;
        if (!Double.isNaN(fittedSpriteTop)) {
            barY = (int) Math.round(feetY + fittedSpriteTop * visualScale) - barHeight - 6;
        } else {
            barY = m.getHealthBarY(barHeight);
            barY = (int) Math.round(feetY - (feetY - barY) * visualScale);
        }
        MonsterHealthBar.draw(g2, barX, barY, healthBarWidth, m.hp / (double) m.getMaxHp());
    }

    public static void drawDebugHitboxes(Graphics2D g, Monster m) {
        Color oldColor = g.getColor();
        java.awt.Stroke oldStroke = g.getStroke();
        try {
            g.setStroke(new BasicStroke(1.5f));

            // Hitbox va chạm tường (vòng chân) - màu đỏ
            g.setColor(new Color(255, 70, 70, 210));
            double fr = m.feetRadius();
            double fcx = m.feetX();
            double fcy = m.feetY();
            int fd = (int) Math.ceil(fr * 2);
            g.drawOval((int) Math.round(fcx - fr), (int) Math.round(fcy - fr), fd, fd);

            // Đường A* đang đi - màu xanh
            double[][] p = m.pathCopy();
            int pathIndex = m.pathIndex();
            if (p != null && pathIndex < p.length) {
                g.setColor(new Color(60, 220, 255, 220));
                int px = (int) Math.round(m.feetX());
                int py = (int) Math.round(m.feetY());
                for (int i = pathIndex; i < p.length; i++) {
                    int nx = (int) Math.round(p[i][0]);
                    int ny = (int) Math.round(p[i][1]);
                    g.drawLine(px, py, nx, ny);
                    g.drawOval(nx - 2, ny - 2, 4, 4);
                    px = nx;
                    py = ny;
                }
            }

            // Dòng chẩn đoán trên đầu quái
            boolean locked = m.isMovementLocked();
            String info = m.state
                    + (locked ? " LOCKED" : "")
                    + (m.isBlocked(m.x, m.y) ? " EMBEDDED" : "")
                    + (m.hasLineToTarget() ? " line:ok" : " line:BLOCKED")
                    + (p == null ? " path:none" : " path:" + p.length);
            int tx0 = m.x - 20;
            int ty0 = m.y - 6;
            g.setColor(Color.BLACK);
            g.drawString(info, tx0 + 1, ty0 + 1);
            g.setColor(Color.WHITE);
            g.drawString(info, tx0, ty0);

            // Hitbox trúng đòn - màu vàng
            g.setColor(new Color(255, 210, 40, 220));
            int diameter = (int) Math.ceil(m.radius() * 2);
            g.drawOval((int) Math.round(m.x() - m.radius()),
                    (int) Math.round(m.y() - m.radius()), diameter, diameter);
        } finally {
            g.setColor(oldColor);
            g.setStroke(oldStroke);
        }
    }

    public static void drawBulletHellTelegraph(Graphics2D g2, Monster m) {
        if (!m.isBulletHellCharging()) return;

        int mx = (int) Math.round(m.x + GamePanel.TILE_SIZE / 2.0);
        int my = (int) Math.round(m.y + GamePanel.TILE_SIZE / 2.0);

        int stageIdx = Math.max(0, Math.min(STAGE_TELEGRAPH_COLORS.length - 1, m.encounterStage()));
        Color stageColor = STAGE_TELEGRAPH_COLORS[stageIdx];

        double progress = m.bulletHellChargeProgress();
        int r = (int) Math.round(12.0 + progress * 22.0);
        int alpha = (int) Math.round(100 + (1.0 - progress) * 155);

        var oldComp = g2.getComposite();
        var oldHints = g2.getRenderingHints();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha / 255f));

        // 1. VÒNG MA PHÁP RETICLE 16-BIT (4 góc ngắm pixel co dần về tâm)
        int cornerLen = Math.max(4, r / 3);
        g2.setColor(stageColor);

        // Góc trên-trái
        g2.fillRect(mx - r, my - r, cornerLen, 2);
        g2.fillRect(mx - r, my - r, 2, cornerLen);

        // Góc trên-phải
        g2.fillRect(mx + r - cornerLen, my - r, cornerLen, 2);
        g2.fillRect(mx + r - 2, my - r, 2, cornerLen);

        // Góc dưới-trái
        g2.fillRect(mx - r, my + r - 2, cornerLen, 2);
        g2.fillRect(mx - r, my + r - cornerLen, 2, cornerLen);

        // Góc dưới-phải
        g2.fillRect(mx + r - cornerLen, my + r - 2, cornerLen, 2);
        g2.fillRect(mx + r - 2, my + r - cornerLen, 2, cornerLen);

        // 4 vạch ngắm pixel hướng chính (N, S, E, W)
        g2.fillRect(mx - 1, my - r - 3, 2, 4);
        g2.fillRect(mx - 1, my + r, 2, 4);
        g2.fillRect(mx - r - 3, my - 1, 4, 2);
        g2.fillRect(mx + r, my - 1, 4, 2);

        // Tâm cảnh báo điểm sáng pixel trắng
        g2.setColor(Color.WHITE);
        g2.fillRect(mx - 1, my - 1, 3, 3);

        // 2. BIỂU TƯỢNG CẢNH BÁO [ ! ] 16-BIT RETRO JRPG TRÊN ĐẦU QUÁI
        g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 1.0f));
        int alertX = mx;
        int alertY = (int) Math.round(my - GamePanel.TILE_SIZE * 0.75);

        // Hộp thoại pixel 1px viền đen
        g2.setColor(new Color(15, 10, 15));
        g2.fillRect(alertX - 5, alertY - 14, 11, 13);
        g2.fillRect(alertX - 1, alertY - 1, 3, 2); // Chóp nhọn trỏ xuống

        // Thân hộp thoại màu vàng tươi / màu theo màn
        g2.setColor(new Color(255, 220, 40));
        g2.fillRect(alertX - 4, alertY - 13, 9, 11);

        // Chấm than pixel màu đỏ sẫm đặc trưng
        g2.setColor(new Color(190, 20, 20));
        g2.fillRect(alertX - 1, alertY - 11, 3, 5); // Thân chấm than
        g2.fillRect(alertX - 1, alertY - 5, 3, 2);  // Chấm chân

        g2.setComposite(oldComp);
        g2.setRenderingHints(oldHints);
    }
}