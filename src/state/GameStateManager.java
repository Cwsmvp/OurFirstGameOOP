package state;

import Main.GamePanel;
import state.menu.MenuState;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.util.Objects;

public class GameStateManager {
    private GameState currentState;
    public final GamePanel gp;

    public GameStateManager(GamePanel gp) {
        this.gp = gp;
        showMenu();
    }

    public void showMenu() {
        changeState(new MenuState(this));
    }

    public void changeState(GameState newState) {
        if (currentState != null) {
            currentState.cancelMouseInput();
        }
        currentState = Objects.requireNonNull(newState, "Game state must not be null");
        gp.setCursor(Cursor.getDefaultCursor());
    }

    public void update(double deltaSeconds) {
        currentState.update(deltaSeconds);
    }

    public void draw(Graphics2D g2) {
        currentState.draw(g2);
    }

    public void drawHud(Graphics2D g2) {
        currentState.drawHud(g2);
    }

    public void keyPressed(int k) {
        currentState.keyPressed(k);
    }

    public void keyReleased(int k) {
        currentState.keyReleased(k);
    }

    public void mouseMoved(int x, int y) {
        currentState.mouseMoved(x, y);
    }

    public void mousePressed(int x, int y) {
        currentState.mousePressed(x, y);
    }

    public void mouseReleased(int x, int y) {
        currentState.mouseReleased(x, y);
    }

    public void cancelMouseInput() {
        currentState.cancelMouseInput();
        gp.setCursor(Cursor.getDefaultCursor());
    }
}
