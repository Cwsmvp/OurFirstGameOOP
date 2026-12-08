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
import java.awt.Composite;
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
    private static final int HUD_SOURCE_WIDTH = 2172;
    private static final int HUD_SOURCE_HEIGHT = 724;
    private static final int HUD_WIDTH = 456;
    private static final int[] WEAPON_CENTER_X = {526, 1086, 1647};
    private static final int[] SKILL_X = {283, 448, 614, 843, 1010, 1177, 1403, 1570, 1737};
    private static final int SKILL_Y = 405;
    private static final int SKILL_WIDTH = 155;
    private static final int SKILL_HEIGHT = 155;
    private static final String[] SKILL_KEYS = {"LMB", "Q", "R"};

    private static final int BARS_SOURCE_WIDTH = 1024;
    private static final int BARS_SOURCE_HEIGHT = 341;
    private static final Rectangle BARS_HP_FILL = new Rectangle(198, 110, 696, 37);
    private static final Rectangle BARS_ULTI_FILL = new Rectangle(242, 198, 564, 34);

    private static final Color GOLD = new Color(255, 202, 104);
    private static final Color WHITE = new Color(255, 248, 226);
    private static final Color SHADOW = new Color(12, 8, 8, 205);
    private static final Color COOLDOWN_SHADE = new Color(6, 7, 12, 178);
    private static final Font BAR_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 10);
    private static final Font SLOT_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 8);
    private static final Font KEY_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 6);
    private static final Font COOLDOWN_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 8);
    private static final Font SMALL_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 9);

    private final BufferedImage weaponSkillHud = load("/ui/weapon_skill_hud.png");
    private final BufferedImage barsFill = load("/ui/player_bars_new.png");
    private final BufferedImage barsFrame = load("/ui/player_bars_new_frame.png");
    private final List<ItemSlotHitbox> itemHitboxes = new ArrayList<>();
    private int selectedSlotIndex = -1;
    private Rectangle popupBounds;

    private record ItemSlotHitbox(Rectangle bounds, int slotIndex, Item item) {}

    boolean hasSelectedItem() {
        return selectedSlotIndex >= 0;
    }

    int getSelectedSlotIndex() {
        return selectedSlotIndex;
    }

    void clearSelectedItem() {
        selectedSlotIndex = -1;
    }

    boolean handleClick(int mx, int my) {
        for (ItemSlotHitbox hit : itemHitboxes) {
            if (hit.bounds.contains(mx, my)) {
                selectedSlotIndex = (selectedSlotIndex == hit.slotIndex) ? -1 : hit.slotIndex;
                return true;
            }
        }
        if (selectedSlotIndex >= 0) {
            selectedSlotIndex = -1;
            return true;
        }
        return false;
    }

    void draw(Graphics2D g, WeaponManager weaponManager, Player player) {
        draw(g, weaponManager, player, null);
    }

    void draw(Graphics2D g, WeaponManager weaponManager, Player player, String nearbyGroundItemName) {
        Weapon weapon = weaponManager == null ? null : weaponManager.current();
        int barsWidth = 315;
        int barsHeight = (int) Math.round(BARS_SOURCE_HEIGHT * barsWidth / (double) BARS_SOURCE_WIDTH);
        int barsY = 4;
        drawPlayerBars(g, weapon, player, barsY, barsWidth, barsHeight);
        drawBossItems(g, player, 8, barsY + barsHeight + 2);
        drawWeaponSkillHud(g, weaponManager);
        drawControlsHint(g, GamePanel.GAME_WIDTH);

        if (selectedSlotIndex >= 0 && player != null && selectedSlotIndex < player.getItems().size()) {
            Item selectedItem = player.getItems().get(selectedSlotIndex);
            drawItemDetailPopup(g, selectedItem, player.getItems().count(selectedItem),
                    weapon, nearbyGroundItemName, 8, barsY + barsHeight + 28);
        } else {
            selectedSlotIndex = -1;
            popupBounds = null;
        }
    }

    private void drawBossItems(Graphics2D g, Player player, int x, int y) {
        itemHitboxes.clear();
        if (player == null) return;
        ItemInventory inv = player.getItems();
        List<Item> slots = inv.asList();
        if (slots.isEmpty()) return;

        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Font labelFont = new Font(Font.SANS_SERIF, Font.BOLD, 10);

        int slotSize = 26;
        int gap = 4;
        int paddingX = 6;
        int labelW = 36;
        int panelW = paddingX * 2 + labelW + slots.size() * slotSize + Math.max(0, slots.size() - 1) * gap;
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
        for (int i = 0; i < slots.size(); i++) {
            Item item = slots.get(i);
            boolean isSelected = (i == selectedSlotIndex);
            g.setColor(isSelected ? new Color(63, 42, 24, 240) : new Color(26, 22, 32, 220));
            g.fillRoundRect(ix, iy, slotSize, slotSize, 6, 6);
            g.setColor(isSelected ? GOLD : item.primaryColor());
            g.drawRoundRect(ix, iy, slotSize, slotSize, 6, 6);

            ItemBadgeRenderer.drawIcon(g, item, ix + slotSize / 2, iy + slotSize / 2, 16);
            itemHitboxes.add(new ItemSlotHitbox(new Rectangle(ix, iy, slotSize, slotSize), i, item));

            ix += slotSize + gap;
        }

        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    private void drawItemDetailPopup(Graphics2D g, Item item, int count, Weapon currentWeapon,
                                     String nearbyGroundItemName, int x, int y) {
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
        boolean hasSwapHint = nearbyGroundItemName != null && !nearbyGroundItemName.isEmpty();

        int lineH = bodyMetrics.getHeight();
        int height = 42 + baseLines.size() * lineH
                + (hasSynergy ? 8 + synergyLines.size() * lineH : 0)
                + (hasSwapHint ? 18 : 0)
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
        if (hasSwapHint) {
            g.setColor(new Color(130, 245, 165));
            g.drawString("Bấm [E] để đổi với " + nearbyGroundItemName + " dưới đất", x + 12, y + height - 22);
        }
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

    private void drawPlayerBars(Graphics2D g, Weapon weapon, Player player, int y, int width, int height) {
        int x = 8;
        int maxHp = player == null ? Player.MAX_HP : player.getMaxHp();
        double hpFraction = player == null ? 0 : clamp(player.hp / (double) maxHp);
        double energyFraction = weapon == null || weapon.maxEnergy() <= 0
                ? 0 : clamp(weapon.energy() / weapon.maxEnergy());

        double sx = width / (double) BARS_SOURCE_WIDTH;
        double sy = height / (double) BARS_SOURCE_HEIGHT;

        if (barsFrame != null) {
            g.drawImage(barsFrame, x, y, width, height, null);
        }

        if (barsFill != null) {
            int hpFx = x + (int) Math.round(BARS_HP_FILL.x * sx);
            int hpFy = y + (int) Math.round(BARS_HP_FILL.y * sy);
            int hpFw = (int) Math.round(BARS_HP_FILL.width * sx * hpFraction);
            int hpFh = Math.max(1, (int) Math.round(BARS_HP_FILL.height * sy));
            if (hpFw > 0) {
                Rectangle oldClip = g.getClipBounds();
                g.clipRect(hpFx, hpFy, hpFw, hpFh);
                g.drawImage(barsFill, x, y, width, height, null);
                g.setClip(oldClip);
            }

            int ulFx = x + (int) Math.round(BARS_ULTI_FILL.x * sx);
            int ulFy = y + (int) Math.round(BARS_ULTI_FILL.y * sy);
            int ulFw = (int) Math.round(BARS_ULTI_FILL.width * sx * energyFraction);
            int ulFh = Math.max(1, (int) Math.round(BARS_ULTI_FILL.height * sy));
            if (ulFw > 0) {
                Rectangle oldClip = g.getClipBounds();
                g.clipRect(ulFx, ulFy, ulFw, ulFh);
                g.drawImage(barsFill, x, y, width, height, null);
                g.setClip(oldClip);
            }
        }

        String health = player == null ? "HP 0 / " + maxHp
                : "HP  " + player.hp + " / " + maxHp;
        if (player != null && player.shield > 0) health += "   +" + player.shield;
        int hpCenterX = x + (int) Math.round((BARS_HP_FILL.x + BARS_HP_FILL.width / 2.0) * sx);
        int hpCenterY = y + (int) Math.round((BARS_HP_FILL.y + BARS_HP_FILL.height / 2.0) * sy) + 4;
        drawCenteredText(g, health, hpCenterX, hpCenterY, BAR_FONT, WHITE);

        String energy = weapon == null ? "ULTI  0%"
                : "ULTI  " + (int) Math.round(energyFraction * 100) + "%";
        int ulCenterX = x + (int) Math.round((BARS_ULTI_FILL.x + BARS_ULTI_FILL.width / 2.0) * sx);
        int ulCenterY = y + (int) Math.round((BARS_ULTI_FILL.y + BARS_ULTI_FILL.height / 2.0) * sy) + 3;
        drawCenteredText(g, energy, ulCenterX, ulCenterY, SMALL_FONT, WHITE);

        drawGoldCounter(g, player, x + width + 6, y + (int) Math.round(BARS_HP_FILL.y * sy) - 6);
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

    private void drawWeaponSkillHud(Graphics2D g, WeaponManager weaponManager) {
        if (weaponManager == null || weaponSkillHud == null) return;
        int width = Math.min(HUD_WIDTH, GamePanel.GAME_WIDTH - 24);
        double scale = width / (double) HUD_SOURCE_WIDTH;
        int height = (int) Math.round(HUD_SOURCE_HEIGHT * scale);
        int x = (GamePanel.GAME_WIDTH - width) / 2;
        int y = GamePanel.GAME_HEIGHT - height - 3;

        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(weaponSkillHud, x, y, width, height, null);
        } finally {
            g.setRenderingHints(oldHints);
        }

        List<Weapon> equipped = weaponManager.equipped();
        int activeSlot = weaponManager.currentSlot();
        for (int weaponIndex = 0; weaponIndex < WeaponManager.MAX_EQUIPPED; weaponIndex++) {
            Weapon weapon = weaponIndex < equipped.size() ? equipped.get(weaponIndex) : null;
            boolean active = weaponIndex + 1 == activeSlot;
            int centerX = x + (int) Math.round(WEAPON_CENTER_X[weaponIndex] * scale);
            drawWeaponCard(g, weaponManager, weapon, weaponIndex, active, centerX, y, scale);

            if (weapon == null) continue;
            List<Skill> skills = weapon.skills();
            for (int skillIndex = 0; skillIndex < Math.min(3, skills.size()); skillIndex++) {
                int slotIndex = weaponIndex * 3 + skillIndex;
                int slotX = x + (int) Math.round(SKILL_X[slotIndex] * scale);
                int slotY = y + (int) Math.round(SKILL_Y * scale);
                int slotWidth = (int) Math.round(SKILL_WIDTH * scale);
                int slotHeight = (int) Math.round(SKILL_HEIGHT * scale);
                drawHudSkillSlot(g, skills.get(skillIndex), SKILL_KEYS[skillIndex],
                        slotX, slotY, slotWidth, slotHeight, active);
            }
        }
    }

    private void drawWeaponCard(Graphics2D g, WeaponManager weaponManager, Weapon weapon,
                                int slot, boolean active, int centerX, int hudY, double scale) {
        Composite oldComposite = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive(active ? 1f : .78f));
        try {
            int badgeWidth = Math.max(11, (int) Math.round(48 * scale));
            int badgeHeight = Math.max(8, (int) Math.round(38 * scale));
            int badgeX = centerX - (int) Math.round(112 * scale);
            int badgeY = hudY + (int) Math.round(145 * scale);
            g.setColor(active ? new Color(155, 35, 45, 245) : new Color(48, 34, 25, 235));
            g.fillRoundRect(badgeX, badgeY, badgeWidth, badgeHeight, 4, 4);
            g.setColor(active ? new Color(255, 218, 172) : GOLD);
            g.drawRoundRect(badgeX, badgeY, badgeWidth, badgeHeight, 4, 4);
            FontMetrics keyMetrics = g.getFontMetrics(KEY_FONT);
            int keyBaseline = badgeY + (badgeHeight + keyMetrics.getAscent() - keyMetrics.getDescent()) / 2;
            drawCenteredText(g, String.valueOf(slot + 1), badgeX + badgeWidth / 2,
                    keyBaseline, KEY_FONT, WHITE);

            if (weapon == null) return;
            BufferedImage icon = weaponManager.icon(weapon);
            if (icon != null) {
                int iconSize = Math.max(17, (int) Math.round(112 * scale));
                drawFittedImage(g, icon, centerX - iconSize / 2,
                        hudY + (int) Math.round(164 * scale), iconSize, iconSize);
            }

            FontMetrics metrics = g.getFontMetrics(SLOT_FONT);
            String[] lines = wrapSkillName(weapon.name(), Math.max(22, (int) Math.round(220 * scale)), metrics);
            int baseline = hudY + (int) Math.round(302 * scale);
            if (lines.length > 1) baseline -= metrics.getHeight() / 2;
            for (String line : lines) {
                drawCenteredText(g, line, centerX, baseline, SLOT_FONT, active ? GOLD : WHITE);
                baseline += metrics.getHeight();
            }
        } finally {
            g.setComposite(oldComposite);
        }
    }

    private void drawFittedImage(Graphics2D g, BufferedImage image,
                                 int x, int y, int maxWidth, int maxHeight) {
        double scale = Math.min(maxWidth / (double) image.getWidth(), maxHeight / (double) image.getHeight());
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(image, x + (maxWidth - width) / 2, y + (maxHeight - height) / 2,
                    width, height, null);
        } finally {
            g.setRenderingHints(oldHints);
        }
    }

    private void drawHudSkillSlot(Graphics2D g, Skill skill, String key,
                                  int x, int y, int width, int height, boolean active) {
        Composite oldComposite = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive(active ? 1f : .72f));
        try {
            if (skill.cooldownFraction() > 0) {
                g.setColor(COOLDOWN_SHADE);
                g.fillRoundRect(x + 2, y + 2, width - 4, height - 4, 5, 5);
            }

            int badgeWidth = Math.max(13, (int) Math.round((key.length() * 5 + 7) * 0.65));
            int badgeHeight = 8;
            int badgeX = x + (width - badgeWidth) / 2;
            int badgeY = y + 2;
            g.setColor(active ? new Color(91, 39, 30, 235) : new Color(38, 27, 28, 225));
            g.fillRoundRect(badgeX, badgeY, badgeWidth, badgeHeight, 4, 4);
            g.setColor(active ? GOLD : new Color(204, 172, 124));
            g.drawRoundRect(badgeX, badgeY, badgeWidth, badgeHeight, 4, 4);
            FontMetrics keyMetrics = g.getFontMetrics(KEY_FONT);
            int keyBaseline = badgeY + (badgeHeight + keyMetrics.getAscent() - keyMetrics.getDescent()) / 2;
            drawCenteredText(g, key, badgeX + badgeWidth / 2, keyBaseline,
                    KEY_FONT, WHITE);

            FontMetrics metrics = g.getFontMetrics(SLOT_FONT);
            String[] lines = wrapSkillName(skill.name(), Math.max(15, width - 4), metrics);
            int textY = y + height - 3 - metrics.getHeight() * lines.length + metrics.getAscent();
            for (String line : lines) {
                drawCenteredText(g, line, x + width / 2, textY, SLOT_FONT, WHITE);
                textY += metrics.getHeight();
            }

            if (skill.cooldownFraction() > 0) {
                String remaining = String.format("%.1f", skill.cooldownRemaining());
                drawCenteredText(g, remaining, x + width / 2, y + height - 2,
                        COOLDOWN_FONT, GOLD);
            }
        } finally {
            g.setComposite(oldComposite);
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
