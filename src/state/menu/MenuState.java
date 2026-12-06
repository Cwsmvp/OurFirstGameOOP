package state.menu;

import state.GameStateManager;

import java.awt.Color;
import java.awt.Graphics2D;

public class MenuState extends MenuScreen {

    public MenuState(GameStateManager gsm) {
        super(gsm);
        addButton(658, 270, 246, 44, "BẮT ĐẦU", true, gsm.gp::startGame);
        addButton(658, 326, 246, 44, "HƯỚNG DẪN CHƠI", false, gsm.gp::startTutorialGame);
        addButton(658, 382, 246, 44, "CÀI ĐẶT", false,
                () -> gsm.changeState(new SettingsState(gsm, this)));
        addButton(658, 438, 246, 44, "THOÁT GAME", false, gsm.gp::quitGame);
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        drawCard(g2, 636, 224, 290, 280);
        text(g2, "SẴN SÀNG PHIÊU LƯU?", 658, 254, 13, GOLD, true);
        text(g2, "MỘT HÀNH TRÌNH MỚI", 38, 460, 13, GOLD, true);
        text(g2, "Khám phá. Chiến đấu. Trở thành huyền thoại.", 38, 486, 14, TEXT, false);
        g2.setColor(new Color(172, 197, 185, 65));
        g2.drawLine(38, 502, 354, 502);
        text(g2, "WASD  Di chuyển     SHIFT  Chạy     ESC  Tạm dừng", 38, 523, 11, MUTED, false);
    }
}
