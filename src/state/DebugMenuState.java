package state;

import Main.GamePanel;
import entity.Player;
import entity.weapons.Weapon;
import entity.weapons.WeaponCatalog;
import entity.weapons.WeaponManager;
import item.Item;
import state.menu.MenuScreen;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;

/**
 * In-game Debug Menu (F1) to test levels, weapons, items, combat cheats, and room skips.
 */
public class DebugMenuState extends MenuScreen {
    private static final int CARD_X = 24;
    private static final int CARD_Y = 16;
    private static final int CARD_W = GamePanel.GAME_WIDTH - 48;
    private static final int CARD_H = GamePanel.GAME_HEIGHT - 32;
    private static final Color DIM = new Color(3, 12, 21, 190);
    private static final Color SECTION_LINE = new Color(172, 197, 185, 55);

    private final PlayState playState;
    private final BufferedImage pausedFrame;

    private int invincibleBtnIdx;
    private int hitboxBtnIdx;
    private final int[] weaponBtnIndices = new int[7];
    private final int[] weaponSlots = {1, 2, 3, 4, 5, 6, 7};
    private final int[] itemBtnIndices = new int[Item.values().length];
    private int buttonCount = 0;
    private String feedback = "Nhấn F1 hoặc ESC để quay lại game.";

    public DebugMenuState(GameStateManager gsm, PlayState playState) {
        super(gsm);
        this.playState = playState;

        pausedFrame = new BufferedImage(GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D frame = pausedFrame.createGraphics();
        try {
            playState.draw(frame);
        } finally {
            frame.dispose();
        }

        buildControls();
        refreshDynamicLabels();
    }

    private int addTrackedButton(int x, int y, int w, int h, String label, boolean primary, Runnable action) {
        int idx = buttonCount++;
        addButton(x, y, w, h, label, primary, action);
        return idx;
    }

    private void buildControls() {
        // === Cột 1: Nhân vật & Màn chơi ===
        int c1x = 42;
        int c1w = 276;

        invincibleBtnIdx = addTrackedButton(c1x, 110, c1w, 30, "", false, () -> {
            boolean on = playState.debugToggleInvincible();
            feedback = "Bất tử: " + (on ? "BẬT" : "TẮT");
            refreshDynamicLabels();
        });

        hitboxBtnIdx = addTrackedButton(c1x, 146, c1w, 30, "", false, () -> {
            boolean on = playState.debugToggleHitboxes();
            feedback = "Hiển thị Hitbox: " + (on ? "BẬT" : "TẮT");
            refreshDynamicLabels();
        });

        addTrackedButton(c1x, 182, c1w, 30, "Hồi đầy HP / Giáp / Ulti (F4)", false, () -> {
            playState.debugHealAll();
            feedback = "Đã hồi đầy HP, Giáp, Kỹ năng & Ulti!";
        });

        addTrackedButton(c1x, 218, c1w, 30, "Diệt quái phòng hiện tại (F5)", false, () -> {
            playState.debugKillRoomMonsters();
            feedback = "Đã tiêu diệt quái trong phòng!";
        });

        addTrackedButton(c1x, 254, 134, 30, "+500 Vàng", false, () -> {
            playState.debugGiveGold(500);
            feedback = "Đã thêm +500 Vàng!";
        });

        addTrackedButton(c1x + 142, 254, 134, 30, "+ Đồng minh", false, () -> {
            playState.debugSpawnAlly();
            feedback = "Đã triệu hồi quái đồng minh!";
        });

        addTrackedButton(c1x, 290, c1w, 30, "Tới phòng Boss màn này", false, () -> {
            playState.debugTeleportToBossRoom();
            gsm.changeState(playState);
        });

        for (int lvl = 0; lvl < 3; lvl++) {
            final int target = lvl;
            addTrackedButton(c1x + lvl * 94, 352, 88, 32, "Màn " + (lvl + 1), false, () -> {
                playState.jumpToLevel(target);
                gsm.changeState(playState);
            });
        }
        for (int lvl = 3; lvl < 5; lvl++) {
            final int target = lvl;
            addTrackedButton(c1x + (lvl - 3) * 141, 390, 135, 32, "Màn " + (lvl + 1), false, () -> {
                playState.jumpToLevel(target);
                gsm.changeState(playState);
            });
        }

        // === Cột 2: Vũ khí (7 loại) ===
        int c2x = 342;
        int c2w = 256;
        for (int i = 0; i < weaponSlots.length; i++) {
            final int slot = weaponSlots[i];
            weaponBtnIndices[i] = addTrackedButton(c2x, 110 + i * 38, c2w, 32, "", false, () -> {
                playState.debugEquipWeapon(slot);
                Weapon w = playState.getWeaponManager().getCatalog().get(slot);
                feedback = "Đã trang bị " + (w != null ? w.name() : "Vũ khí")
                        + " vào Ô " + playState.getWeaponManager().currentSlot();
                refreshDynamicLabels();
            });
        }

        for (int s = 1; s <= WeaponManager.MAX_EQUIPPED; s++) {
            final int slotIndex = s;
            addTrackedButton(c2x + (s - 1) * 87, 386, 82, 32, "Ô " + s, false, () -> {
                if (playState.getWeaponManager().selectEquipped(slotIndex)) {
                    feedback = "Đang chọn Ô vũ khí " + slotIndex;
                    refreshDynamicLabels();
                }
            });
        }

        // === Cột 3: Vật phẩm (12 loại) ===
        int c3x = 622;
        Item[] items = Item.values();
        for (int i = 0; i < items.length; i++) {
            final Item item = items[i];
            int col = i % 2;
            int row = i / 2;
            itemBtnIndices[i] = addTrackedButton(
                    c3x + col * 151, 110 + row * 38, 145, 32, "", false, () -> {
                        playState.debugGrantItem(item);
                        feedback = "Đã nhận: " + item.displayName();
                        refreshDynamicLabels();
                    });
        }

        addTrackedButton(c3x, 344, 296, 32, "Xóa toàn bộ Item", false, () -> {
            playState.debugClearItems();
            feedback = "Đã xóa toàn bộ Item trên người!";
            refreshDynamicLabels();
        });

        // === Đóng Debug Menu ===
        addTrackedButton(738, 468, 180, 36, "ĐÓNG (F1)", true, () -> gsm.changeState(playState));
    }

    private void refreshDynamicLabels() {
        Player p = gsm.gp.getPlayer();
        boolean inv = p != null && p.isInvincible();
        setButtonLabel(invincibleBtnIdx, "Bất tử (F6): " + (inv ? "BẬT" : "TẮT"));
        setButtonLabel(hitboxBtnIdx, "Hitbox (F3): " + (playState.isDrawHitboxes() ? "BẬT" : "TẮT"));

        WeaponManager wm = playState.getWeaponManager();
        WeaponCatalog catalog = wm.getCatalog();
        Weapon current = wm.current();
        for (int i = 0; i < weaponSlots.length; i++) {
            Weapon w = catalog.get(weaponSlots[i]);
            String name = w != null ? w.name() : ("Slot " + weaponSlots[i]);
            String prefix = (w == current) ? "★ " : "";
            setButtonLabel(weaponBtnIndices[i], prefix + name);
        }

        Item[] items = Item.values();
        for (int i = 0; i < items.length; i++) {
            int count = p != null ? p.getItems().count(items[i]) : 0;
            String suffix = count > 0 ? (" (x" + count + ")") : "";
            setButtonLabel(itemBtnIndices[i], items[i].displayName() + suffix);
        }
    }

    @Override
    protected void drawBackground(Graphics2D g2) {
        g2.drawImage(pausedFrame, 0, 0, null);
        g2.setColor(DIM);
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        drawCard(g2, CARD_X, CARD_Y, CARD_W, CARD_H);

        text(g2, "MENU DEBUG", 42, 46, 22, GOLD, true);

        Player p = gsm.gp.getPlayer();
        WeaponManager wm = playState.getWeaponManager();
        String status = String.format(
                "Màn %d (%s)  ·  HP %d/%d  ·  Giáp %d/%d  ·  Vàng %d  ·  Ô %d: %s",
                playState.getGameMap().getLevel() + 1,
                playState.getGameMap().getLevelName(),
                p != null ? p.hp : 0, p != null ? p.getMaxHp() : 0,
                p != null ? p.shield : 0, p != null ? p.getMaxShield() : 0,
                p != null ? p.getGold() : 0,
                wm.currentSlot(),
                wm.current() != null ? wm.current().name() : "?"
        );
        text(g2, status, 210, 44, 12, TEXT, false);

        g2.setColor(SECTION_LINE);
        g2.drawLine(42, 62, GamePanel.GAME_WIDTH - 42, 62);
        g2.drawLine(330, 82, 330, 444);
        g2.drawLine(610, 82, 610, 444);
        g2.drawLine(42, 454, GamePanel.GAME_WIDTH - 42, 454);

        text(g2, "NHÂN VẬT & CHIẾN ĐẤU", 42, 96, 12, GOLD, true);
        text(g2, "CHUYỂN MÀN NHANH", 42, 342, 12, GOLD, true);
        text(g2, "VŨ KHÍ (THAY VÀO Ô ĐANG CHỌN)", 342, 96, 12, GOLD, true);
        text(g2, "VẬT PHẨM (NHẬN NGAY)", 622, 96, 12, GOLD, true);

        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        text(g2, feedback, 42, 490, 12, MUTED, false);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE || k == KeyEvent.VK_F1) {
            gsm.changeState(playState);
        } else {
            super.keyPressed(k);
        }
    }
}
