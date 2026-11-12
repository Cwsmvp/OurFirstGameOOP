package state;

import Main.GamePanel;
import state.menu.MenuScreen;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;

/** Simple game-over screen over the final gameplay frame. */
public final class DeathState extends MenuScreen {
    private static final int CARD_WIDTH = 380;
    private static final int CARD_HEIGHT = 300;
    private static final int CARD_X = (GamePanel.GAME_WIDTH - CARD_WIDTH) / 2;
    private static final int CARD_Y = (GamePanel.GAME_HEIGHT - CARD_HEIGHT) / 2;
    private static final int BUTTON_WIDTH = 292;
    private static final int BUTTON_X = (GamePanel.GAME_WIDTH - BUTTON_WIDTH) / 2;
    private static final Color DIM = new Color(7, 6, 12, 190);

    private final BufferedImage finalFrame;

    public DeathState(GameStateManager gsm, PlayState playState) {
        super(gsm);
        finalFrame = new BufferedImage(GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D frame = finalFrame.createGraphics();
        try {
            playState.draw(frame);
        } finally {
            frame.dispose();
        }

        addButton(BUTTON_X, CARD_Y + 132, BUTTON_WIDTH, 46, "THỬ LẠI", true,
                gsm.gp::startGame);
        addButton(BUTTON_X, CARD_Y + 192, BUTTON_WIDTH, 46, "VỀ MENU CHÍNH", false,
                gsm::showMenu);
    }

    @Override
    protected void drawBackground(Graphics2D g2) {
        g2.drawImage(finalFrame, 0, 0, null);
        g2.setColor(DIM);
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        drawCard(g2, CARD_X, CARD_Y, CARD_WIDTH, CARD_HEIGHT);
        centeredText(g2, "BẠN ĐÃ GỤC NGÃ", CARD_Y + 54, 27, GOLD, true);
        centeredText(g2, "Hành trình này đã kết thúc.", CARD_Y + 82, 14, MUTED, false);
        centeredText(g2, "ENTER: thử lại     ESC: về menu", CARD_Y + 270, 12, MUTED, false);
    }

    private void centeredText(Graphics2D g2, String value, int y, int size,
            Color color, boolean bold) {
        g2.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        int x = (GamePanel.GAME_WIDTH - g2.getFontMetrics().stringWidth(value)) / 2;
        text(g2, value, x, y, size, color, bold);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE) {
            gsm.showMenu();
        } else if (k == KeyEvent.VK_ENTER) {
            gsm.gp.startGame();
        } else {
            super.keyPressed(k);
        }
    }
}
