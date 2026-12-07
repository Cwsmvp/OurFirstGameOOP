package state;

import Main.GamePanel;
import entity.Player;
import entity.skill.Skill;
import entity.weapons.Weapon;
import entity.weapons.WeaponManager;
import item.Item;
import item.ItemBadgeRenderer;
import item.ItemInventory;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Sprite-backed skill hub and player status bars. */
final class CombatHud {
    private static final int HUB_SOURCE_WIDTH = 2172;
    private static final int HUB_SOURCE_HEIGHT = 724;
    private static final int[] SLOT_X = {324, 744, 1160};
    private static final int[] SLOT_WIDTH = {390, 390, 315};
    private static final int SLOT_Y = 235;
    private static final int SLOT_HEIGHT = 212;
    private static final String[] KEYS = {"LMB", "Q", "R"};

    private static final Rectangle LONG_BACKGROUND = new Rectangle(224, 151, 1724, 126);
    private static final Rectangle LONG_FRAME = new Rectangle(224, 278, 1724, 130);
    private static final Rectangle LONG_FILL = new Rectangle(400, 48, 1480, 66);
    private static final Rectangle SHORT_BACKGROUND = new Rectangle(268, 536, 1050, 98);
    private static final Rectangle SHORT_FRAME = new Rectangle(268, 632, 1050, 90);
    private static final Rectangle SHORT_FILL = new Rectangle(370, 432, 850, 82);

    private static final Color GOLD = new Color(255, 202, 104);
    private static final Color WHITE = new Color(255, 248, 226);
    private static final Color SHADOW = new Color(12, 8, 8, 205);
    private static final Color COOLDOWN_SHADE = new Color(6, 7, 12, 178);
    private static final Font BAR_FONT = new Font(Font.SERIF, Font.BOLD, 12);
    private static final Font SLOT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 10);
    private static final Font KEY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 8);
    private static final Font SMALL_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 9);

    private final BufferedImage hub = load("/ui/skill_hub.png");
    private final BufferedImage bars = load("/ui/player_bars.png");
    private final List<ItemSlotHitbox> itemHitboxes = new ArrayList<>();
    private Item selectedItem;
    private Rectangle popupBounds;

    private record ItemSlotHitbox(Rectangle bounds, Item item) {}

    boolean hasSelectedItem() {
        return selectedItem != null;
    }

    void clearSelectedItem() {
        selectedItem = null;
    }

    boolean handleClick(int mx, int my) {
        for (ItemSlotHitbox hit : itemHitboxes) {
            if (hit.bounds.contains(mx, my)) {
                selectedItem = (selectedItem == hit.item) ? null : hit.item;
                return true;
            }
        }
        if (selectedItem != null) {
            if (popupBounds != null && popupBounds.contains(mx, my)) {
                selectedItem = null;
                return true;
            }
            selectedItem = null;
            return true;
        }
        return false;
    }

    void draw(Graphics2D g, WeaponManager weaponManager, Player player) {
        Weapon weapon = weaponManager == null ? null : weaponManager.current();
        draw(g, weapon, player);
        if (weaponManager != null) {
            int hubWidth = 300;
            int hubHeight = (int) Math.round(HUB_SOURCE_HEIGHT * hubWidth / (double) HUB_SOURCE_WIDTH);
            int hubY = GamePanel.GAME_HEIGHT - hubHeight - 8;
            drawWeaponSlots(g, weaponManager, 8, hubY - 26);
        }
        if (selectedItem != null && player != null && player.getItems().has(selectedItem)) {
            drawItemDetailPopup(g, selectedItem, player.getItems().count(selectedItem), weapon, 8, 116);
        } else {
            selectedItem = null;
            popupBounds = null;
        }
    }

    void draw(Graphics2D g, Weapon weapon, Player player) {
        int screenWidth = GamePanel.GAME_WIDTH;
        int screenHeight = GamePanel.GAME_HEIGHT;
        int hubWidth = 300;
        int hubHeight = (int) Math.round(HUB_SOURCE_HEIGHT * hubWidth / (double) HUB_SOURCE_WIDTH);
        int energyY = 48;
        int hubY = screenHeight - hubHeight - 8;
        drawPlayerBars(g, weapon, player, 8, energyY);
        drawBossItems(g, player, 8, energyY + 28);
        drawSkillHub(g, weapon, 8, hubY, hubWidth);
        drawControlsHint(g, screenWidth);
    }

    private void drawBossItems(Graphics2D g, Player player, int x, int y) {
        itemHitboxes.clear();
        if (player == null) return;
        ItemInventory inv = player.getItems();
        Map<Item, Integer> entries = inv.entries();
        if (entries.isEmpty()) return;

        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Font labelFont = new Font(Font.SANS_SERIF, Font.BOLD, 10);
        Font countFont = new Font(Font.SANS_SERIF, Font.BOLD, 9);

        int slotSize = 26;
        int gap = 4;
        int paddingX = 6;
        int labelW = 36;
        int panelW = paddingX * 2 + labelW + entries.size() * slotSize + Math.max(0, entries.size() - 1) * gap;
        int panelH = slotSize + 8;

        g.setColor(new Color(14, 12, 18, 190));
        g.fillRoundRect(x, y, panelW, panelH, 8, 8);
        g.setColor(new Color(220, 175, 75, 190));
        g.drawRoundRect(x, y, panelW, panelH, 8, 8);

        g.setFont(labelFont);
        g.setColor(GOLD);
        g.drawString("ITEM", x + paddingX, y + panelH / 2 + 4);

        int ix = x + paddingX + labelW;
        int iy = y + 4;
        for (Map.Entry<Item, Integer> entry : entries.entrySet()) {
            Item item = entry.getKey();
            int count = entry.getValue();
            boolean isSelected = item == selectedItem;
            g.setColor(isSelected ? new Color(63, 42, 24, 240) : new Color(26, 22, 32, 220));
            g.fillRoundRect(ix, iy, slotSize, slotSize, 6, 6);
            g.setColor(isSelected ? GOLD : item.primaryColor());
            g.drawRoundRect(ix, iy, slotSize, slotSize, 6, 6);

            ItemBadgeRenderer.drawIcon(g, item, ix + slotSize / 2, iy + slotSize / 2, 16);
            itemHitboxes.add(new ItemSlotHitbox(new Rectangle(ix, iy, slotSize, slotSize), item));

            if (count > 1) {
                g.setFont(countFont);
                String tag = "x" + count;
                g.setColor(SHADOW);
                g.drawString(tag, ix + slotSize - 12, iy + slotSize - 2);
                g.setColor(WHITE);
                g.drawString(tag, ix + slotSize - 13, iy + slotSize - 3);
            }
            ix += slotSize + gap;
        }

        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    private void drawItemDetailPopup(Graphics2D g, Item item, int count, Weapon currentWeapon, int x, int y) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 12);
        Font bodyFont = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
        Font hintFont = new Font(Font.SANS_SERIF, Font.PLAIN, 10);

        int width = 320;
        int textWidth = width - 24;
        FontMetrics bodyMetrics = g.getFontMetrics(bodyFont);

        List<String> baseLines = wrapText(item.description(), textWidth, bodyMetrics);
        boolean hasSynergy = item.synergyWeapon() != null && !item.synergyWeapon().isEmpty();
        boolean synergyActive = hasSynergy && currentWeapon != null
                && item.synergyWeapon().equalsIgnoreCase(currentWeapon.name());
        List<String> synergyLines = hasSynergy
                ? wrapText("Cộng hưởng (" + item.synergyWeapon() + "): " + item.synergyDescription(), textWidth, bodyMetrics)
                : List.of();

        int lineH = bodyMetrics.getHeight();
        int height = 42 + baseLines.size() * lineH
                + (hasSynergy ? 8 + synergyLines.size() * lineH : 0)
                + 20;

        popupBounds = new Rectangle(x, y, width, height);
        g.setColor(new Color(12, 14, 22, 238));
        g.fillRoundRect(x, y, width, height, 10, 10);
        g.setColor(item.primaryColor());
        g.drawRoundRect(x, y, width, height, 10, 10);

        ItemBadgeRenderer.drawIcon(g, item, x + 20, y + 20, 20);
        g.setFont(titleFont);
        g.setColor(GOLD);
        String title = item.displayName() + (count > 1 ? " (x" + count + ")" : "");
        g.drawString(title, x + 38, y + 24);

        int ty = y + 44;
        g.setFont(bodyFont);
        g.setColor(WHITE);
        for (String line : baseLines) {
            g.drawString(line, x + 12, ty);
            ty += lineH;
        }
        if (hasSynergy) {
            ty += 6;
            g.setColor(synergyActive ? new Color(130, 245, 165) : new Color(255, 205, 110));
            for (String line : synergyLines) {
                g.drawString(line, x + 12, ty);
                ty += lineH;
            }
        }
        g.setFont(hintFont);
        g.setColor(new Color(165, 180, 200));
        g.drawString("Click vào item hoặc ESC để đóng", x + 12, y + height - 8);

        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    private List<String> wrapText(String text, int maxWidth, FontMetrics metrics) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) return lines;
        StringBuilder current = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (metrics.stringWidth(candidate) <= maxWidth || current.isEmpty()) {
                current.setLength(0);
                current.append(candidate);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        if (!current.isEmpty()) lines.add(current.toString());
        return lines;
    }

    private void drawPlayerBars(Graphics2D g, Weapon weapon, Player player, int hpY, int energyY) {
        int x = 8;
        int hpWidth = 300;
        int hpHeight = 36;
        int maxHp = player == null ? Player.MAX_HP : player.getMaxHp();
        double hpFraction = player == null ? 0 : clamp(player.hp / (double) maxHp);
        drawBar(g, LONG_BACKGROUND, LONG_FILL, LONG_FRAME, x, hpY, hpWidth, hpHeight, hpFraction);

        String health = player == null ? "HP 0 / " + maxHp
                : "HP  " + player.hp + " / " + maxHp;
        if (player != null && player.shield > 0) health += "   +" + player.shield;
        drawCenteredText(g, health, x + hpWidth / 2, hpY + 23, BAR_FONT, WHITE);

        int energyX = x;
        int energyWidth = 245;
        int energyHeight = 24;
        double energyFraction = weapon == null || weapon.maxEnergy() <= 0
                ? 0 : clamp(weapon.energy() / weapon.maxEnergy());
        drawBar(g, SHORT_BACKGROUND, SHORT_FILL, SHORT_FRAME,
                energyX, energyY, energyWidth, energyHeight, energyFraction);
        String energy = weapon == null ? "ULTI  0%"
                : "ULTI  " + (int) Math.round(energyFraction * 100) + "%";
        drawCenteredText(g, energy, energyX + energyWidth / 2, energyY + 17, SMALL_FONT, WHITE);

        drawGoldCounter(g, player, x + hpWidth + 8, hpY + 5);
    }

    private void drawGoldCounter(Graphics2D g, Player player, int x, int y) {
        int gold = player == null ? 0 : player.getGold();
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Font goldFont = new Font(Font.SANS_SERIF, Font.BOLD, 12);
        g.setFont(goldFont);
        String text = String.valueOf(gold);
        int textW = g.getFontMetrics().stringWidth(text);
        int width = Math.max(70, 32 + textW + 12);
        int height = 26;

        g.setColor(new Color(14, 12, 18, 205));
        g.fillRoundRect(x, y, width, height, 8, 8);
        g.setColor(new Color(235, 190, 65, 220));
        g.drawRoundRect(x, y, width, height, 8, 8);

        // Coin icon
        int cx = x + 15;
        int cy = y + height / 2;
        g.setColor(new Color(255, 200, 40));
        g.fillOval(cx - 7, cy - 7, 14, 14);
        g.setColor(new Color(255, 245, 155));
        g.drawOval(cx - 7, cy - 7, 14, 14);
        g.setColor(new Color(175, 115, 15));
        g.fillRect(cx - 1, cy - 4, 2, 8);

        g.setColor(GOLD);
        g.drawString(text, x + 28, y + 18);

        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    private void drawBar(Graphics2D g, Rectangle background, Rectangle fill, Rectangle frame,
                         int x, int y, int width, int height, double fraction) {
        drawRegion(g, bars, background, x, y, width, height);
        int insetX = Math.max(18, width / 10);
        int insetY = Math.max(5, height / 4);
        int fillX = x + insetX;
        int fillY = y + insetY;
        int fillWidth = Math.max(0, width - insetX * 2);
        int fillHeight = Math.max(1, height - insetY * 2);
        int visibleWidth = (int) Math.round(fillWidth * fraction);
        if (visibleWidth > 0 && bars != null) {
            Rectangle oldClip = g.getClipBounds();
            g.clipRect(fillX, fillY, visibleWidth, fillHeight);
            drawRegion(g, bars, fill, fillX, fillY, fillWidth, fillHeight);
            g.setClip(oldClip);
        }
        drawRegion(g, bars, frame, x, y, width, height);
    }

    private void drawSkillHub(Graphics2D g, Weapon weapon, int x, int y, int width) {
        if (weapon == null || hub == null) return;
        double scale = width / (double) HUB_SOURCE_WIDTH;
        int height = (int) Math.round(HUB_SOURCE_HEIGHT * scale);
        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(hub, x, y, width, height, null);
        } finally {
            g.setRenderingHints(oldHints);
        }

        g.setFont(SLOT_FONT);
        drawCenteredText(g, weapon.name(), x + (int) (width * .45), y + (int) (height * .265), SLOT_FONT, GOLD);
        int count = Math.min(3, weapon.skills().size());
        for (int i = 0; i < count; i++) {
            Skill skill = weapon.skills().get(i);
            int sx = x + (int) Math.round(SLOT_X[i] * scale);
            int sy = y + (int) Math.round(SLOT_Y * scale);
            int sw = (int) Math.round(SLOT_WIDTH[i] * scale);
            int sh = (int) Math.round(SLOT_HEIGHT * scale);
            drawSkillSlot(g, skill, KEYS[i], sx, sy, sw, sh);
        }
    }

    private void drawSkillSlot(Graphics2D g, Skill skill, String key,
                               int x, int y, int width, int height) {
        int pad = Math.max(4, width / 24);
        int innerX = x + pad;
        int innerY = y + pad;
        int innerWidth = width - pad * 2;
        int innerHeight = height - pad * 2;
        g.setColor(new Color(18, 13, 12, 184));
        g.fillRoundRect(innerX, innerY, innerWidth, innerHeight, 10, 10);

        int badgeWidth = Math.max(34, key.length() * 9 + 12);
        int badgeHeight = Math.max(18, height / 4);
        int badgeX = x + (width - badgeWidth) / 2;
        int badgeY = y + Math.max(5, height / 10);
        g.setColor(new Color(63, 31, 18, 235));
        g.fillRoundRect(badgeX, badgeY, badgeWidth, badgeHeight, 8, 8);
        g.setColor(GOLD);
        g.drawRoundRect(badgeX, badgeY, badgeWidth, badgeHeight, 8, 8);
        drawCenteredText(g, key, badgeX + badgeWidth / 2, badgeY + badgeHeight - 5, KEY_FONT, WHITE);

        String[] lines = wrapSkillName(skill.name(), Math.max(30, innerWidth - 12), g.getFontMetrics(SLOT_FONT));
        FontMetrics metrics = g.getFontMetrics(SLOT_FONT);
        int totalHeight = metrics.getHeight() * lines.length;
        int textY = y + (int) (height * .73) - totalHeight / 2 + metrics.getAscent();
        g.setFont(SLOT_FONT);
        for (String line : lines) {
            drawCenteredText(g, line, x + width / 2, textY, SLOT_FONT, WHITE);
            textY += metrics.getHeight();
        }

        if (skill.cooldownFraction() > 0) {
            int shadeHeight = (int) Math.round(innerHeight * clamp(skill.cooldownFraction()));
            g.setColor(COOLDOWN_SHADE);
            g.fillRoundRect(innerX, innerY + innerHeight - shadeHeight,
                    innerWidth, shadeHeight, 8, 8);
            String remaining = String.format("%.1f", skill.cooldownRemaining());
            drawCenteredText(g, remaining, x + width / 2,
                    y + height / 2 + g.getFontMetrics(KEY_FONT).getAscent() / 2,
                    KEY_FONT, WHITE);
        }
    }

    private String[] wrapSkillName(String value, int maxWidth, FontMetrics metrics) {
        if (metrics.stringWidth(value) <= maxWidth) return new String[]{value};
        String[] words = value.split("\\s+");
        String first = "";
        String second = "";
        for (String word : words) {
            String candidate = first.isEmpty() ? word : first + " " + word;
            if (metrics.stringWidth(candidate) <= maxWidth || first.isEmpty()) first = candidate;
            else second = second.isEmpty() ? word : second + " " + word;
        }
        return second.isEmpty() ? new String[]{first} : new String[]{first, second};
    }

    private void drawWeaponSlots(Graphics2D g, WeaponManager weaponManager, int x, int y) {
        java.util.List<Weapon> equipped = weaponManager.equipped();
        int activeSlot = weaponManager.currentSlot();
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Font slotFont = new Font(Font.SANS_SERIF, Font.BOLD, 10);
        g.setFont(slotFont);
        FontMetrics fm = g.getFontMetrics();

        int curX = x;
        int pillH = 22;
        for (int i = 0; i < equipped.size(); i++) {
            Weapon w = equipped.get(i);
            if (w == null) continue;
            boolean active = (i + 1) == activeSlot;
            String label = (i + 1) + ". " + w.name();
            int pillW = fm.stringWidth(label) + 14;

            g.setColor(active ? new Color(63, 31, 18, 235) : new Color(14, 12, 18, 195));
            g.fillRoundRect(curX, y, pillW, pillH, 6, 6);
            g.setColor(active ? GOLD : new Color(110, 125, 145, 170));
            g.drawRoundRect(curX, y, pillW, pillH, 6, 6);
            g.setColor(active ? GOLD : WHITE);
            g.drawString(label, curX + 7, y + 15);
            curX += pillW + 5;
        }

        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    private void drawControlsHint(Graphics2D g, int screenWidth) {
        String hint = "1–3 Đổi vũ khí  ·  F3 Hitbox  ·  F4 Nạp ulti";
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
        Font oldFont = g.getFont();
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        int width = metrics.stringWidth(hint) + 16;
        int x = screenWidth - width - 10;
        int y = 10;
        g.setColor(new Color(15, 11, 13, 170));
        g.fillRoundRect(x, y, width, 22, 9, 9);
        g.setColor(WHITE);
        g.drawString(hint, x + 8, y + 15);
        g.setFont(oldFont);
    }

    private void drawCenteredText(Graphics2D g, String text, int centerX, int baseline,
                                  Font font, Color color) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        int x = centerX - metrics.stringWidth(text) / 2;
        g.setColor(SHADOW);
        g.drawString(text, x + 1, baseline + 1);
        g.setColor(color);
        g.drawString(text, x, baseline);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    private void drawRegion(Graphics2D g, BufferedImage image, Rectangle source,
                            int x, int y, int width, int height) {
        if (image != null) {
            g.drawImage(image, x, y, x + width, y + height,
                    source.x, source.y, source.x + source.width, source.y + source.height, null);
        }
    }

    private double clamp(double value) { return Math.max(0, Math.min(1, value)); }

    private BufferedImage load(String resource) {
        try (var stream = CombatHud.class.getResourceAsStream(resource)) {
            if (stream != null) return ImageIO.read(stream);
            Path path = Path.of("res", resource.substring(1));
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            System.err.println("HUD image unavailable (" + resource + "): " + ex.getMessage());
        }
        return null;
    }
}
