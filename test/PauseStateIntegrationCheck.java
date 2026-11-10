import Main.GamePanel;
import Main.MouseHandler;
import map.GameMap;
import state.GameState;
import state.GameStateManager;
import state.PauseState;
import state.PlayState;
import state.menu.MenuState;
import state.menu.SettingsState;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Exercises real MouseHandler routing, pause navigation and return destinations without a window. */
public final class PauseStateIntegrationCheck {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                checkPause();
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
        System.out.println("Pause checks passed: mouse, keyboard, settings return, main menu and frozen gameplay");
    }

    private static void checkPause() throws Exception {
        GamePanel game = new GamePanel();
        game.setupGame();
        game.startGame();
        GameStateManager states = (GameStateManager) field(game, "gameStateManager");
        PlayState play = (PlayState) current(states);
        GameMap map = game.getGameMap();
        map.loadLevel(0, 12345);
        game.placePlayerAtSpawn();
        states.update(1.0 / 60);
        double time = (double) field(map, "time");
        double x = game.getPlayer().getX(), y = game.getPlayer().getY();
        states.keyPressed(KeyEvent.VK_ESCAPE);
        GameState pause = current(states);
        require(pause instanceof PauseState, "Esc must open pause");
        for (int i = 0; i < 12; i++) states.update(1.0 / 60);
        render(states, "out/pause-state.png");
        require((double) field(map, "time") == time, "Pause UI must not update game time");

        send(game, MouseEvent.MOUSE_MOVED, 480, 281);
        require(game.getCursor().getType() == Cursor.HAND_CURSOR, "Hover must use a hand cursor");
        send(game, MouseEvent.MOUSE_RELEASED, 480, 281);
        require(current(states) == pause, "Releasing without pressing must not activate a button");
        send(game, MouseEvent.MOUSE_PRESSED, 480, 219);
        send(game, MouseEvent.MOUSE_RELEASED, 480, 281);
        require(current(states) == pause, "Dragging between buttons must not activate either button");
        send(game, MouseEvent.MOUSE_PRESSED, 480, 219);
        ((MouseHandler) game.getMouseListeners()[0]).focusLost(new FocusEvent(game, FocusEvent.FOCUS_LOST));
        send(game, MouseEvent.MOUSE_RELEASED, 480, 219);
        require(current(states) == pause, "Focus loss must cancel a pending click");

        click(game, 480, 281);
        require(current(states) instanceof SettingsState, "Middle button must open SettingsState");
        states.update(1);
        render(states, "out/pause-settings-state.png");
        require((double) field(map, "time") == time, "Settings opened from pause must keep gameplay paused");
        click(game, 480, 442);
        require(current(states) == pause, "Settings back button must return to the original pause");
        click(game, 480, 219);
        require(current(states) == play, "Top button must resume the existing PlayState");
        require(game.getPlayer().getX() == x && game.getPlayer().getY() == y,
                "Pause and settings must preserve player position");

        states.keyPressed(KeyEvent.VK_ESCAPE);
        pause = current(states);
        states.keyPressed(KeyEvent.VK_DOWN);
        states.keyPressed(KeyEvent.VK_ENTER);
        require(current(states) instanceof SettingsState, "Keyboard navigation must open settings");
        states.keyPressed(KeyEvent.VK_ESCAPE);
        require(current(states) == pause, "Esc from settings must return to pause");
        states.keyPressed(KeyEvent.VK_ESCAPE);
        require(current(states) == play, "Esc from pause must resume gameplay");

        states.keyPressed(KeyEvent.VK_ESCAPE);
        click(game, 480, 343);
        require(current(states) instanceof MenuState, "Bottom button must return to MenuState");
        GameState menu = current(states);
        click(game, 780, 403);
        require(current(states) instanceof SettingsState, "Main menu settings must still work");
        states.keyPressed(KeyEvent.VK_ESCAPE);
        require(current(states) == menu, "Settings opened from menu must return to that menu");
    }

    private static void click(GamePanel game, int x, int y) {
        send(game, MouseEvent.MOUSE_PRESSED, x, y);
        send(game, MouseEvent.MOUSE_RELEASED, x, y);
    }

    private static void send(GamePanel game, int type, int x, int y) {
        game.dispatchEvent(new MouseEvent(game, type, System.currentTimeMillis(), 0,
                x, y, type == MouseEvent.MOUSE_MOVED ? 0 : 1, false,
                type == MouseEvent.MOUSE_MOVED ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1));
    }

    private static GameState current(GameStateManager states) throws Exception {
        return (GameState) field(states, "currentState");
    }

    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static void render(GameStateManager states, String filename) throws Exception {
        BufferedImage image = new BufferedImage(GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            states.draw(graphics);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(image, "png", Path.of(filename).toFile());
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
