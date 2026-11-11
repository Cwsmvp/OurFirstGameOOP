package state;

import Main.GamePanel;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;

public class PauseState extends GameState {
    private static final Rectangle MAIN_MENU_BUTTON = new Rectangle(100, 172, 230, 42);
    private final PlayState playState;

    public PauseState(GameStateManager gsm, PlayState playState) {
        super(gsm);
        this.playState = playState;
    }

    @Override
    public void update(double deltaSeconds) {
    }

    @Override
    public void draw(Graphics2D g2) {
        playState.draw(g2);
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
        g2.setColor(Color.WHITE);
        g2.drawString("TẠM DỪNG", 100, 100);
        g2.drawString("Nhấn Esc để tiếp tục", 100, 140);
        g2.setColor(new Color(193, 151, 77));
        g2.fillRoundRect(MAIN_MENU_BUTTON.x, MAIN_MENU_BUTTON.y,
                MAIN_MENU_BUTTON.width, MAIN_MENU_BUTTON.height, 8, 8);
        g2.setColor(Color.WHITE);
        g2.drawString("Về màn hình chính", MAIN_MENU_BUTTON.x + 24, MAIN_MENU_BUTTON.y + 26);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE) {
            gsm.changeState(playState);
        }
    }

    @Override
    public void mouseReleased(int x, int y) {
        if (MAIN_MENU_BUTTON.contains(x, y)) {
            gsm.showMenu();
        }
    }

    @Override
    public void keyReleased(int k) {
    }
}
