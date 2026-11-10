package state.menu;

import Main.GamePanel;
import state.GameState;
import state.GameStateManager;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;

public class SettingsState extends MenuScreen {
    private final GameState returnState;

    public SettingsState(GameStateManager gsm, GameState returnState) {
        super(gsm);
        this.returnState = returnState;
        addButton(270, 170, 420, 44, fpsLabel(), false, () -> {
            gsm.gp.setShowFps(!gsm.gp.isShowFps());
            setButtonLabel(0, fpsLabel());
        });
        addButton(270, 240, 420, 44, effectsLabel(), false, () -> {
            gsm.gp.setMenuEffectsEnabled(!gsm.gp.isMenuEffectsEnabled());
            setButtonLabel(1, effectsLabel());
        });
        addButton(270, 310, 420, 44, monsterLabel(), false,
                () -> gsm.changeState(new MonsterSelectState(gsm, this)));
        addButton(270, 420, 420, 44, returnState instanceof MenuState ? "QUAY LẠI MENU" : "QUAY LẠI", true,
                () -> gsm.changeState(returnState));
    }

    private String fpsLabel() {
        return "HIỂN THỊ FPS: " + (gsm.gp.isShowFps() ? "BẬT" : "TẮT");
    }

    private String effectsLabel() {
        return "HIỆU ỨNG NỀN: " + (gsm.gp.isMenuEffectsEnabled() ? "BẬT" : "TẮT");
    }

    private String monsterLabel() {
        return "QUÁI TEST: " + gsm.gp.getSelectedMonsterName() + "  ›";
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        g2.setColor(new Color(3, 12, 21, 160));
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
        drawCard(g2, 236, 70, 488, 412);
        text(g2, "CÀI ĐẶT", 270, 119, 26, GOLD, true);
        text(g2, "Tùy chỉnh cho hành trình của bạn.", 270, 147, 14, MUTED, false);
        text(g2, "Hiện số khung hình mỗi giây trong game.", 274, 231, 12, MUTED, false);
        text(g2, "Bật hoặc tắt các đốm sáng chuyển động trên menu.", 274, 301, 12, MUTED, false);
        text(g2, "Chọn quái trong danh sách cho lượt test tiếp theo.", 274, 373, 12, MUTED, false);
        text(g2, "ĐIỀU KHIỂN", 274, 395, 11, GOLD, true);
        text(g2, "WASD / Mũi tên: di chuyển · Shift: chạy · Esc: tạm dừng", 274, 412,
                12, TEXT, false);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE) {
            gsm.changeState(returnState);
        } else {
            super.keyPressed(k);
        }
    }
}
