package state;

import Main.GamePanel;
import entity.Player;
import item.Item;
import item.ItemBadgeRenderer;
import state.menu.MenuScreen;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Pause modal shown after interacting with the Sacrifice Statue to choose 1 of 3 random items. */
public class SacrificeItemChoiceState extends MenuScreen {
    private static final int MODAL_W = 760;
    private static final int MODAL_H = 400;
    private static final int MODAL_X = (GamePanel.GAME_WIDTH - MODAL_W) / 2;
    private static final int MODAL_Y = (GamePanel.GAME_HEIGHT - MODAL_H) / 2;
    private static final int ITEM_CARD_W = 216;
    private static final int ITEM_CARD_H = 250;
    private static final int ITEM_CARD_GAP = 18;
    private static final Color DIM = new Color(3, 12, 21, 195);

    private final PlayState playState;
    private final Player player;
    private final List<Item> choices;
    private final BufferedImage pausedFrame;
    private final List<Rectangle> cardBounds = new ArrayList<>();
    private int hoveredIndex = -1;

    public SacrificeItemChoiceState(GameStateManager gsm, PlayState playState, Player player, List<Item> choices) {
        super(gsm);
        this.playState = playState;
        this.player = player;
        this.choices = choices == null ? List.of() : List.copyOf(choices);

        pausedFrame = new BufferedImage(GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D frame = pausedFrame.createGraphics();
        try {
            playState.draw(frame);
        } finally {
            frame.dispose();
        }

        int totalW = this.choices.size() * ITEM_CARD_W + Math.max(0, this.choices.size() - 1) * ITEM_CARD_GAP;
        int startX = (GamePanel.GAME_WIDTH - totalW) / 2;
        int cardY = MODAL_Y + 96;
        for (int i = 0; i < this.choices.size(); i++) {
            cardBounds.add(new Rectangle(startX + i * (ITEM_CARD_W + ITEM_CARD_GAP), cardY, ITEM_CARD_W, ITEM_CARD_H));
        }
    }

    private void pickItem(int index) {
        if (index < 0 || index >= choices.size()) return;
        Item chosen = choices.get(index);
        if (player != null) {
            player.grantItem(chosen);
        }
        playState.showMapMessage("Hiến tế thành công (-50 Max HP): Nhận " + chosen.displayName() + "!");
        gsm.changeState(playState);
    }

    @Override
    protected void drawBackground(Graphics2D g2) {
        g2.drawImage(pausedFrame, 0, 0, null);
        g2.setColor(DIM);
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
    }

    @Override
    protected void drawContent(Graphics2D g2) {
        drawCard(g2, MODAL_X, MODAL_Y, MODAL_W, MODAL_H);
        centeredText(g2, "TƯỢNG HIẾN TẾ  ·  -50 MÁU TỐI ĐA", MODAL_Y + 34, 13, new Color(255, 115, 115), true);
        centeredText(g2, "CHỌN 1 TRONG 3 VẬT PHẨM", MODAL_Y + 66, 22, GOLD, true);

        Font nameFont = new Font(Font.SANS_SERIF, Font.BOLD, 14);
        Font descFont = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
        Font synFont = new Font(Font.SANS_SERIF, Font.BOLD, 10);

        for (int i = 0; i < choices.size(); i++) {
            Item item = choices.get(i);
            Rectangle r = cardBounds.get(i);
            boolean hovered = i == hoveredIndex;

            g2.setColor(hovered ? new Color(34, 46, 64, 245) : new Color(16, 24, 36, 235));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g2.setColor(hovered ? GOLD : item.primaryColor());
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);

            // Icon circle
            int iconCx = r.x + r.width / 2;
            int iconCy = r.y + 42;
            g2.setColor(new Color(26, 34, 48, 230));
            g2.fillOval(iconCx - 24, iconCy - 24, 48, 48);
            g2.setColor(item.primaryColor());
            g2.drawOval(iconCx - 24, iconCy - 24, 48, 48);
            ItemBadgeRenderer.drawIcon(g2, item, iconCx, iconCy, 28);

            // Name
            g2.setFont(nameFont);
            FontMetrics nm = g2.getFontMetrics();
            String title = "[" + (i + 1) + "] " + item.displayName();
            g2.setColor(GOLD);
            g2.drawString(title, r.x + (r.width - nm.stringWidth(title)) / 2, r.y + 92);

            // Description wrapped
            g2.setFont(descFont);
            FontMetrics dm = g2.getFontMetrics();
            List<String> lines = wrapText(item.description(), r.width - 24, dm);
            int ty = r.y + 116;
            g2.setColor(TEXT);
            for (int li = 0; li < Math.min(lines.size(), 5); li++) {
                g2.drawString(lines.get(li), r.x + 12, ty);
                ty += dm.getHeight();
            }

            if (item.synergyWeapon() != null && !item.synergyWeapon().isEmpty()) {
                g2.setFont(synFont);
                g2.setColor(new Color(140, 235, 185));
                g2.drawString("Cộng hưởng: " + item.synergyWeapon(), r.x + 12, r.y + r.height - 26);
            }

            g2.setFont(synFont);
            g2.setColor(hovered ? GOLD : MUTED);
            String pickHint = "Click để chọn";
            FontMetrics hm = g2.getFontMetrics();
            g2.drawString(pickHint, r.x + (r.width - hm.stringWidth(pickHint)) / 2, r.y + r.height - 10);
        }

        centeredText(g2, "Click vào thẻ hoặc nhấn phím 1–3 để nhận vật phẩm",
                MODAL_Y + MODAL_H - 16, 11, MUTED, false);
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

    private void centeredText(Graphics2D g2, String value, int y, int size, Color color, boolean bold) {
        g2.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        int x = (GamePanel.GAME_WIDTH - g2.getFontMetrics().stringWidth(value)) / 2;
        text(g2, value, x, y, size, color, bold);
    }

    @Override
    public void mouseMoved(int x, int y) {
        hoveredIndex = -1;
        for (int i = 0; i < cardBounds.size(); i++) {
            if (cardBounds.get(i).contains(x, y)) {
                hoveredIndex = i;
                break;
            }
        }
    }

    @Override
    public void mousePressed(int x, int y) {
        for (int i = 0; i < cardBounds.size(); i++) {
            if (cardBounds.get(i).contains(x, y)) {
                pickItem(i);
                return;
            }
        }
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_1 || k == KeyEvent.VK_NUMPAD1) {
            pickItem(0);
        } else if (k == KeyEvent.VK_2 || k == KeyEvent.VK_NUMPAD2) {
            pickItem(1);
        } else if (k == KeyEvent.VK_3 || k == KeyEvent.VK_NUMPAD3) {
            pickItem(2);
        }
    }
}
