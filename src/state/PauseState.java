package state;

import Main.GamePanel;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;

public class PauseState extends GameState {
    private final PlayState playState;

    public PauseState(GameStateManager gsm, PlayState playState) {
        super(gsm);
        this.playState = playState;
    }

    @Override
    public void update() {
    }

    @Override
    public void draw(Graphics2D g2) {
        playState.draw(g2);
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
        g2.setColor(Color.WHITE);
        g2.drawString("TẠM DỪNG", 100, 100);
        g2.drawString("Nhấn Esc để tiếp tục", 100, 140);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE) {
            gsm.changeState(playState);
        }
    }

    @Override
    public void keyReleased(int k) {
    }
}
