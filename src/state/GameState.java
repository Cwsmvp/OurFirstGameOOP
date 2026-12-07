package state;

import java.awt.Graphics2D;

public abstract class GameState {
    protected final GameStateManager gsm;

    protected GameState(GameStateManager gsm) {
        this.gsm = gsm;
    }

    public abstract void update(double deltaSeconds);
    public abstract void draw(Graphics2D g2);

    /** Vẽ lớp HUD/UI ở độ phân giải thực của panel (tách khỏi buffer pixel art). */
    public void drawHud(Graphics2D g2) {
    }

    public abstract void keyPressed(int k);
    public abstract void keyReleased(int k);

    public void mouseMoved(int x, int y) {
    }

    public void mousePressed(int x, int y) {
    }

    public void mouseReleased(int x, int y) {
    }

    public void cancelMouseInput() {
    }
}
