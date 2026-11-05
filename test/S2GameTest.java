import Main.GamePanel;
import Main.KeyHandler;
import entity.Facing;
import entity.Player;
import entity.weapons.Bow;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;

/** Chạy bằng java -cp "out;out/test;res" S2GameTest. */
public final class S2GameTest {
    private static final JPanel SOURCE = new JPanel();

    public static void main(String[] args) throws Exception {
        KeyHandler keys = new KeyHandler();
        Player player = new Player(keys);
        check(player.getCurrentFrame() != null, "Idle sprite did not load");
        check(player.getFacing() == Facing.DOWN, "Initial facing should be down");
        BufferedImage idleFrame = player.getCurrentFrame();

        press(keys, KeyEvent.VK_D);
        player.update();
        check(close(player.getX(), 104), "Right movement should be 4 pixels per tick");
        check(player.getFacing() == Facing.RIGHT, "Facing should follow movement");
        check(player.isMoving() && player.getCurrentFrame() != idleFrame,
                "Moving should use Walk.png");

        BufferedImage firstWalkFrame = player.getCurrentFrame();
        for (int tick = 0; tick < 12; tick++) {
            player.update();
        }
        check(player.getCurrentFrame() != firstWalkFrame, "Walk animation did not advance");

        press(keys, KeyEvent.VK_W);
        double beforeX = player.getX();
        double beforeY = player.getY();
        player.update();
        check(close(Math.hypot(player.getX() - beforeX, player.getY() - beforeY), 4),
                "Diagonal movement must retain walk speed");
        check(player.getFacing() == Facing.RIGHT, "D should make the model face right while moving up");

        release(keys, KeyEvent.VK_D);
        player.update();
        check(player.getFacing() == Facing.UP, "With no horizontal key, W should face up");
        press(keys, KeyEvent.VK_A);
        player.update();
        check(player.getFacing() == Facing.LEFT, "A should make the model face left while moving up");
        press(keys, KeyEvent.VK_D);
        player.update();
        check(player.getFacing() == Facing.RIGHT, "Last horizontal key should decide facing");
        release(keys, KeyEvent.VK_A);

        press(keys, KeyEvent.VK_SHIFT);
        beforeX = player.getX();
        beforeY = player.getY();
        player.update();
        check(close(Math.hypot(player.getX() - beforeX, player.getY() - beforeY), 6),
                "Shift should use run speed");

        press(keys, KeyEvent.VK_UP);
        release(keys, KeyEvent.VK_W);
        check(keys.isUpPressed(), "Releasing W must not cancel a held Up arrow");
        press(keys, KeyEvent.VK_S);
        beforeY = player.getY();
        player.update();
        check(close(player.getY(), beforeY), "Opposite vertical directions should cancel");

        BufferedImage lastWalkFrame = player.getCurrentFrame();
        keys.focusLost(new FocusEvent(SOURCE, FocusEvent.FOCUS_LOST));
        check(!keys.isUpPressed() && !keys.isRightPressed() && !keys.isRunPressed(),
                "Focus loss must clear held keys");
        player.update();
        check(!player.isMoving() && player.getCurrentFrame() != lastWalkFrame,
                "Stopped player should return to Idle.png");

        Bow bow = new Bow(32);
        int[] rightBounds = bowBounds(bow, Facing.RIGHT);
        int[] downBounds = bowBounds(bow, Facing.DOWN);
        int[] leftBounds = bowBounds(bow, Facing.LEFT);
        int[] upBounds = bowBounds(bow, Facing.UP);
        check(rightBounds[0] > 60 && rightBounds[3] - rightBounds[1] > rightBounds[2] - rightBounds[0],
                "Facing right should hold the bow vertically in front");
        check(downBounds[1] > 60 && downBounds[2] - downBounds[0] > downBounds[3] - downBounds[1],
                "Facing down should hold the bow horizontally in front");
        check(leftBounds[2] < 60 && leftBounds[3] - leftBounds[1] > leftBounds[2] - leftBounds[0],
                "Facing left should hold the bow vertically in front");
        check(upBounds[3] < 60 && upBounds[2] - upBounds[0] > upBounds[3] - upBounds[1],
                "Facing up should hold the bow horizontally in front");

        testGameLoop();

        System.out.println("S2 passed: game loop, input, movement, animation, focus and bow facing");
    }

    private static void testGameLoop() throws Exception {
        GamePanel[] panel = new GamePanel[1];
        double[] startingX = new double[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new GamePanel();
            panel[0].setupGame();
            startingX[0] = panelPlayer(panel[0]).getX();
            press((KeyHandler) panel[0].getKeyListeners()[0], KeyEvent.VK_D);
            panel[0].startGameLoop();
        });
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() -> {
            panel[0].stopGameLoop();
            check(panelPlayer(panel[0]).getX() > startingX[0],
                    "Swing timer did not update the player");
        });
    }

    private static Player panelPlayer(GamePanel panel) {
        try {
            Field playerField = GamePanel.class.getDeclaredField("player");
            playerField.setAccessible(true);
            return (Player) playerField.get(panel);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Could not inspect GamePanel player", exception);
        }
    }

    private static int[] bowBounds(Bow bow, Facing facing) {
        BufferedImage canvas = new BufferedImage(120, 120, BufferedImage.TYPE_INT_ARGB);
        var graphics = canvas.createGraphics();
        try {
            bow.draw(graphics, 60, 60, facing);
        } finally {
            graphics.dispose();
        }
        int minX = canvas.getWidth();
        int minY = canvas.getHeight();
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < canvas.getHeight(); y++) {
            for (int x = 0; x < canvas.getWidth(); x++) {
                if ((canvas.getRGB(x, y) >>> 24) != 0) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        check(maxX >= 0, "Bow sprite did not load or draw");
        return new int[] {minX, minY, maxX, maxY};
    }

    private static void press(KeyHandler keys, int code) {
        keys.keyPressed(new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, 0, 0, code, KeyEvent.CHAR_UNDEFINED));
    }

    private static void release(KeyHandler keys, int code) {
        keys.keyReleased(new KeyEvent(SOURCE, KeyEvent.KEY_RELEASED, 0, 0, code, KeyEvent.CHAR_UNDEFINED));
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < 0.0001;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
