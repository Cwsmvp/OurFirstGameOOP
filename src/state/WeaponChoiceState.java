package state;

import Main.GamePanel;
import entity.skill.Skill;
import entity.weapons.Weapon;
import entity.weapons.WeaponManager;
import state.menu.MenuScreen;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.List;

/** Screen shown after defeating a floor 1-4 boss to replace 1 of the 3 held weapons. */
public class WeaponChoiceState extends MenuScreen {
    private static final int CARD_WIDTH = 680;
    private static final int CARD_HEIGHT = 446;
    private static final int CARD_X = (GamePanel.GAME_WIDTH - CARD_WIDTH) / 2;
    private static final int CARD_Y = (GamePanel.GAME_HEIGHT - CARD_HEIGHT) / 2;
    private static final Color DIM = new Color(3, 12, 21, 190);
    private static final Color BOX_BG = new Color(11, 22, 34, 235);
    private static final Color BOX_BORDER = new Color(214, 173, 86, 200);

    private final PlayState playState;
    private final WeaponManager weaponManager;
    private final Weapon newWeapon;
    private final int floorNumber;
    private final BufferedImage pausedFrame;

    public WeaponChoiceState(GameStateManager gsm, PlayState playState,
                             WeaponManager weaponManager, Weapon newWeapon, int floorNumber) {
        super(gsm);
        this.playState = playState;
        this.weaponManager = weaponManager;
        this.newWeapon = newWeapon;
        this.floorNumber = floorNumber;

        pausedFrame = new BufferedImage(GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D frame = pausedFrame.createGraphics();
        try {
            playState.draw(frame);
        } finally {
            frame.dispose();
        }

        List<Weapon> equipped = weaponManager.equipped();
        int btnWidth = 560;
        int btnX = (GamePanel.GAME_WIDTH - btnWidth) / 2;
        int startY = CARD_Y + 230;
        int activeSlot = weaponManager.currentSlot();
        for (int i = 0; i < WeaponManager.MAX_EQUIPPED; i++) {
            final int slotIndex = i;
            Weapon w = i < equipped.size() ? equipped.get(i) : null;
            String label = "[" + (i + 1) + "]  Thay thế: " + (w != null ? w.name() : "Trống");
            addButton(btnX, startY + i * 46, btnWidth, 38, label, (i + 1) == activeSlot,
                    () -> chooseReplacement(slotIndex));
        }
        addButton(btnX + 120, startY + 3 * 46 + 8, btnWidth - 240, 34,
                "Bỏ qua (Giữ nguyên)", false, this::skipReplacement);
    }

    private void chooseReplacement(int slotIndex) {
        Weapon oldWeapon = weaponManager.replaceWeapon(slotIndex, newWeapon);
        String oldName = oldWeapon != null ? oldWeapon.name() : "vũ khí cũ";
        playState.showMapMessage("Đã nhận " + newWeapon.name() + " (thay thế " + oldName + ")!");
        gsm.changeState(playState);
    }

    private void skipReplacement() {
        playState.showMapMessage("Đã bỏ qua " + newWeapon.name() + ", giữ nguyên 3 vũ khí hiện tại.");
        gsm.changeState(playState);
    }

    @Override
    protected void drawBackground(Graphics2D g2) {
        g2.drawImage(pausedFrame, 0, 0, null);
        g2.setColor(DIM);
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        drawCard(g2, CARD_X, CARD_Y, CARD_WIDTH, CARD_HEIGHT);
        centeredText(g2, "CHIẾN THẮNG BOSS TẦNG " + floorNumber, CARD_Y + 34, 13, GOLD, true);
        centeredText(g2, "BẠN NHẬN ĐƯỢC VŨ KHÍ MỚI!", CARD_Y + 64, 22, TEXT, true);

        int boxW = 560;
        int boxH = 92;
        int boxX = (GamePanel.GAME_WIDTH - boxW) / 2;
        int boxY = CARD_Y + 84;
        g2.setColor(BOX_BG);
        g2.fillRoundRect(boxX, boxY, boxW, boxH, 10, 10);
        g2.setColor(BOX_BORDER);
        g2.drawRoundRect(boxX, boxY, boxW, boxH, 10, 10);

        int iconBoxSize = 68;
        int iconBoxX = boxX + 16;
        int iconBoxY = boxY + (boxH - iconBoxSize) / 2;
        g2.setColor(new Color(22, 34, 48, 220));
        g2.fillRoundRect(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, 8, 8);
        g2.setColor(new Color(120, 148, 175, 140));
        g2.drawRoundRect(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, 8, 8);

        BufferedImage icon = weaponManager.icon(newWeapon);
        if (icon != null) {
            drawFittedIcon(g2, icon, iconBoxX + 6, iconBoxY + 6, iconBoxSize - 12, iconBoxSize - 12);
        }

        int infoX = iconBoxX + iconBoxSize + 18;
        text(g2, newWeapon.name(), infoX, boxY + 36, 18, GOLD, true);
        text(g2, formatSkills(newWeapon), infoX, boxY + 62, 12, MUTED, false);

        centeredText(g2, "Chọn 1 trong 3 vũ khí đang có để thay thế (vũ khí cũ sẽ mất đi):",
                CARD_Y + 210, 13, TEXT, false);
        centeredText(g2, "Nhấn phím 1–3 hoặc click để thay thế  ·  ESC để bỏ qua",
                CARD_Y + CARD_HEIGHT - 16, 11, MUTED, false);
    }

    private String formatSkills(Weapon weapon) {
        List<Skill> skills = weapon.skills();
        if (skills == null || skills.isEmpty()) {
            return "";
        }
        String[] keys = {"LMB", "Q", "R"};
        StringBuilder sb = new StringBuilder();
        int count = Math.min(3, skills.size());
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append("  ·  ");
            sb.append(keys[i]).append(": ").append(skills.get(i).name());
        }
        return sb.toString();
    }

    private void drawFittedIcon(Graphics2D g2, BufferedImage icon, int x, int y, int maxW, int maxH) {
        int iw = icon.getWidth();
        int ih = icon.getHeight();
        if (iw <= 0 || ih <= 0) return;
        double scale = Math.min(maxW / (double) iw, maxH / (double) ih);
        int dw = Math.max(1, (int) Math.round(iw * scale));
        int dh = Math.max(1, (int) Math.round(ih * scale));
        int dx = x + (maxW - dw) / 2;
        int dy = y + (maxH - dh) / 2;
        RenderingHints oldHints = g2.getRenderingHints();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(icon, dx, dy, dw, dh, null);
        g2.setRenderingHints(oldHints);
    }

    private void centeredText(Graphics2D g2, String value, int y, int size, Color color, boolean bold) {
        g2.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        FontMetrics fm = g2.getFontMetrics();
        int x = (GamePanel.GAME_WIDTH - fm.stringWidth(value)) / 2;
        text(g2, value, x, y, size, color, bold);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_1 || k == KeyEvent.VK_NUMPAD1) {
            chooseReplacement(0);
        } else if (k == KeyEvent.VK_2 || k == KeyEvent.VK_NUMPAD2) {
            chooseReplacement(1);
        } else if (k == KeyEvent.VK_3 || k == KeyEvent.VK_NUMPAD3) {
            chooseReplacement(2);
        } else if (k == KeyEvent.VK_ESCAPE) {
            skipReplacement();
        } else {
            super.keyPressed(k);
        }
    }
}
