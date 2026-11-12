package state.menu;

import Main.GamePanel;
import state.GameState;
import state.GameStateManager;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Nền và nút dùng chung cho menu chính và cài đặt. */
public abstract class MenuScreen extends GameState {
    protected static final Color GOLD = new Color(247, 201, 105);
    protected static final Color TEXT = new Color(244, 239, 218);
    protected static final Color MUTED = new Color(164, 188, 185);
    private static final BufferedImage BACKGROUND = loadBackground();
    private final List<MenuButton> buttons = new ArrayList<>();
    private int selected;
    private int pressed = -1;
    private int ticks;

    protected MenuScreen(GameStateManager gsm) {
        super(gsm);
    }

    private static BufferedImage loadBackground() {
        try (InputStream stream = openBackground()) {
            BufferedImage image = ImageIO.read(stream);
            if (image == null) {
                throw new IOException("Định dạng ảnh không hợp lệ");
            }
            return image;
        } catch (IOException exception) {
            System.err.println("Không thể nạp /menu/Menu.png: " + exception.getMessage());
            return null;
        }
    }

    private static InputStream openBackground() throws IOException {
        InputStream stream = MenuScreen.class.getResourceAsStream("/menu/Menu.png");
        return stream != null ? stream : Files.newInputStream(Path.of("res", "menu", "Menu.png"));
    }

    protected final void addButton(int x, int y, int width, int height,
            String label, boolean primary, Runnable action) {
        buttons.add(new MenuButton(new Rectangle(x, y, width, height), label, primary, action));
    }

    protected final void setButtonLabel(int index, String label) {
        buttons.get(index).label = label;
    }

    @Override
    public void update(double deltaSeconds) {
        if (gsm.gp.isMenuEffectsEnabled()) {
            ticks = (ticks + 1) % 21600;
        }
        for (int i = 0; i < buttons.size(); i++) {
            MenuButton button = buttons.get(i);
            button.highlight += ((i == selected ? 1f : 0f) - button.highlight) * 0.22f;
        }
    }

    @Override
    public final void draw(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        drawBackground(g2);
        drawContent(g2);
        for (int i = 0; i < buttons.size(); i++) {
            drawButton(g2, buttons.get(i), i == pressed);
        }
    }

    protected void drawBackground(Graphics2D g2) {
        if (BACKGROUND != null) {
            double scale = Math.max((double) GamePanel.GAME_WIDTH / BACKGROUND.getWidth(),
                    (double) GamePanel.GAME_HEIGHT / BACKGROUND.getHeight());
            int width = (int) Math.ceil(BACKGROUND.getWidth() * scale);
            int height = (int) Math.ceil(BACKGROUND.getHeight() * scale);
            g2.drawImage(BACKGROUND, (GamePanel.GAME_WIDTH - width) / 2,
                    (GamePanel.GAME_HEIGHT - height) / 2, width, height, null);
        } else {
            g2.setColor(new Color(15, 35, 40));
            g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
        }
        g2.setPaint(new GradientPaint(0, 250, new Color(3, 13, 21, 0),
                0, 540, new Color(3, 13, 21, 210)));
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
        if (gsm.gp.isMenuEffectsEnabled()) {
            for (int i = 0; i < 18; i++) {
                double phase = ticks * 0.018 + i * 2.3;
                int x = (i * 157 + 39) % 940 + (int) (Math.sin(phase) * 10);
                int y = 530 - (int) ((ticks * (0.22 + i % 3 * 0.12) + i * 43) % 430);
                int alpha = 60 + (int) ((Math.sin(phase) + 1) * 65);
                g2.setColor(new Color(255, 222, 132, alpha));
                g2.fillRect(x, y, i % 3 == 0 ? 3 : 2, 2);
            }
        }
    }

    protected abstract void drawContent(Graphics2D g2);

    protected final void drawCard(Graphics2D g2, int x, int y, int width, int height) {
        g2.setColor(new Color(0, 0, 0, 75));
        g2.fillRoundRect(x + 4, y + 7, width, height, 18, 18);
        g2.setPaint(new GradientPaint(x, y, new Color(14, 34, 39, 242),
                x, y + height, new Color(6, 18, 28, 248)));
        g2.fillRoundRect(x, y, width, height, 18, 18);
        g2.setStroke(new BasicStroke(1));
        g2.setColor(new Color(207, 183, 117, 125));
        g2.drawRoundRect(x, y, width, height, 18, 18);
        g2.setColor(GOLD);
        g2.fillRect(x + 24, y, 34, 2);
    }

    protected final void text(Graphics2D g2, String value, int x, int y,
            int size, Color color, boolean bold) {
        g2.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        g2.setColor(color);
        g2.drawString(value, x, y);
    }

    private void drawButton(Graphics2D g2, MenuButton button, boolean down) {
        Rectangle r = button.bounds;
        int y = r.y + (down ? 2 : 0);
        boolean highlighted = button.highlight > 0.1f;
        g2.setColor(new Color(0, 0, 0, 90));
        g2.fillRoundRect(r.x, y + 4, r.width, r.height, 8, 8);
        if (button.primary) {
            g2.setPaint(new GradientPaint(r.x, y,
                    highlighted ? new Color(255, 224, 143) : new Color(239, 197, 108),
                    r.x, y + r.height, new Color(185, 127, 48)));
        } else {
            g2.setPaint(new GradientPaint(r.x, y,
                    highlighted ? new Color(44, 79, 80) : new Color(26, 48, 54),
                    r.x, y + r.height, new Color(14, 31, 40)));
        }
        g2.fillRoundRect(r.x, y, r.width, r.height, 8, 8);
        g2.setStroke(new BasicStroke(highlighted ? 2 : 1));
        g2.setColor(button.primary || highlighted ? GOLD : new Color(91, 119, 116));
        g2.drawRoundRect(r.x, y, r.width, r.height, 8, 8);
        g2.setColor(new Color(255, 255, 255, 40));
        g2.drawLine(r.x + 9, y + 2, r.x + r.width - 9, y + 2);
        text(g2, button.label, r.x + 20, y + (r.height + 15) / 2 - 2, 15,
                button.primary ? new Color(43, 31, 16) : TEXT, true);
        int arrowX = r.x + r.width - 24 + (int) (button.highlight * 3);
        int arrowY = y + r.height / 2;
        g2.setColor(button.primary ? new Color(69, 45, 21) : GOLD);
        g2.drawLine(arrowX - 4, arrowY - 4, arrowX, arrowY);
        g2.drawLine(arrowX, arrowY, arrowX - 4, arrowY + 4);
    }

    private int buttonAt(int x, int y) {
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i).bounds.contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void mouseMoved(int x, int y) {
        selected = buttonAt(x, y);
        gsm.gp.setCursor(Cursor.getPredefinedCursor(selected >= 0
                ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    @Override
    public void mousePressed(int x, int y) {
        pressed = buttonAt(x, y);
    }

    @Override
    public void mouseReleased(int x, int y) {
        int target = buttonAt(x, y);
        boolean activate = pressed >= 0 && pressed == target;
        pressed = -1;
        if (activate) {
            buttons.get(target).action.run();
        }
    }

    @Override
    public void cancelMouseInput() {
        pressed = -1;
        selected = -1;
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_UP || k == KeyEvent.VK_W) {
            selected = selected < 0 ? buttons.size() - 1
                    : (selected + buttons.size() - 1) % buttons.size();
        } else if (k == KeyEvent.VK_DOWN || k == KeyEvent.VK_S) {
            selected = (selected + 1) % buttons.size();
        } else if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) {
            buttons.get(Math.max(0, selected)).action.run();
        }
    }

    @Override
    public void keyReleased(int k) {
    }

    private static final class MenuButton {
        private final Rectangle bounds;
        private String label;
        private final boolean primary;
        private final Runnable action;
        private float highlight;

        private MenuButton(Rectangle bounds, String label, boolean primary, Runnable action) {
            this.bounds = bounds;
            this.label = label;
            this.primary = primary;
            this.action = action;
        }
    }
}
