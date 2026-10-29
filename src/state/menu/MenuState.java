package state.menu;

import state.GameStateManager;
import state.PlayState;

import java.awt.Color;
import java.awt.Graphics2D;

public class MenuState extends MenuScreen {

    public MenuState(GameStateManager gsm) {
        super(gsm);
        addButton(658, 322, 246, 46, "VÀO GAME", true,
                () -> gsm.changeState(new PlayState(gsm)));
        addButton(658, 380, 246, 46, "CÀI ĐẶT", false,
                () -> gsm.changeState(new SettingsState(gsm, this)));
        addButton(658, 438, 246, 46, "THOÁT GAME", false, gsm.gp::quitGame);
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        drawCard(g2, 636, 274, 290, 230);
        text(g2, "SẴN SÀNG PHIÊU LƯU?", 658, 304, 13, GOLD, true);
        text(g2, "MỘT HÀNH TRÌNH MỚI", 38, 460, 13, GOLD, true);
        text(g2, "Khám phá. Chiến đấu. Trở thành huyền thoại.", 38, 486, 14, TEXT, false);
        g2.setColor(new Color(172, 197, 185, 65));
        g2.drawLine(38, 502, 354, 502);
        text(g2, "WASD  Di chuyển     SHIFT  Chạy     ESC  Tạm dừng", 38, 523, 11, MUTED, false);
    }
}
