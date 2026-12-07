package state;

import Main.GamePanel;
import state.menu.MenuScreen;
import state.menu.SettingsState;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;

public class PauseState extends MenuScreen {
    private static final int CARD_WIDTH = 360;
    private static final int CARD_HEIGHT = 396;
    private static final int CARD_X = (GamePanel.GAME_WIDTH - CARD_WIDTH) / 2;
    private static final int CARD_Y = (GamePanel.GAME_HEIGHT - CARD_HEIGHT) / 2;
    private static final int BUTTON_WIDTH = 292;
    private static final int BUTTON_X = (GamePanel.GAME_WIDTH - BUTTON_WIDTH) / 2;
    private static final Color DIM = new Color(3, 12, 21, 175);

    private final PlayState playState;
    private final BufferedImage pausedFrame;

    public PauseState(GameStateManager gsm, PlayState playState) {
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
        addButton(BUTTON_X, CARD_Y + 96, BUTTON_WIDTH, 46, "TIẾP TỤC", true,
                () -> gsm.changeState(playState));
        addButton(BUTTON_X, CARD_Y + 152, BUTTON_WIDTH, 46, "MENU DEBUG (F1)", false,
                () -> gsm.changeState(new DebugMenuState(gsm, playState)));
        addButton(BUTTON_X, CARD_Y + 208, BUTTON_WIDTH, 46, "CÀI ĐẶT", false,
                () -> gsm.changeState(new SettingsState(gsm, this)));
        addButton(BUTTON_X, CARD_Y + 264, BUTTON_WIDTH, 46, "MAIN MENU", false, gsm::showMenu);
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
        centeredText(g2, "TẠM DỪNG", CARD_Y + 48, 28, GOLD, true);
        centeredText(g2, "Nghỉ một chút, rồi tiếp tục hành trình.", CARD_Y + 74, 13, MUTED, false);
        centeredText(g2, "ESC để tiếp tục", CARD_Y + 364, 12, MUTED, false);
    }

    private void centeredText(Graphics2D g2, String value, int y, int size, Color color, boolean bold) {
        g2.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        int x = (GamePanel.GAME_WIDTH - g2.getFontMetrics().stringWidth(value)) / 2;
        text(g2, value, x, y, size, color, bold);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE) {
            gsm.changeState(playState);
        } else {
            super.keyPressed(k);
        }
    }
}
