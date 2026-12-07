package Main;

import state.GameStateManager;

import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;

/** Lưu vị trí chuột để bước bắn tên dùng làm hướng ngắm. */
public class MouseHandler implements MouseListener, MouseMotionListener, FocusListener {
    private int mouseX;
    private int mouseY;
    private boolean mousePressed;
    private final GameStateManager gameStateManager;

    public MouseHandler() {
        this(null);
    }

    public MouseHandler(GameStateManager gameStateManager) {
        this.gameStateManager = gameStateManager;
    }

    public int getMouseX() {
        return mouseX;
    }

    public int getMouseY() {
        return mouseY;
    }

    public boolean isMousePressed() {
        return mousePressed;
    }

    @Override
    public void mouseMoved(MouseEvent event) {
        if (gameStateManager != null && gameStateManager.gp != null) {
            mouseX = gameStateManager.gp.toGameX(event.getX());
            mouseY = gameStateManager.gp.toGameY(event.getY());
        } else {
            mouseX = event.getX();
            mouseY = event.getY();
        }
        if (gameStateManager != null) {
            gameStateManager.mouseMoved(mouseX, mouseY);
        }
    }

    @Override
    public void mouseDragged(MouseEvent event) {
        mouseMoved(event);
    }

    @Override
    public void mousePressed(MouseEvent event) {
        mouseMoved(event);
        event.getComponent().requestFocusInWindow();
        if (event.getButton() == MouseEvent.BUTTON1) {
            mousePressed = true;
            if (gameStateManager != null) {
                gameStateManager.mousePressed(mouseX, mouseY);
            }
        }
    }

    @Override
    public void mouseReleased(MouseEvent event) {
        mouseMoved(event);
        if (event.getButton() == MouseEvent.BUTTON1) {
            mousePressed = false;
            if (gameStateManager != null) {
                gameStateManager.mouseReleased(mouseX, mouseY);
            }
        }
    }

    @Override
    public void focusLost(FocusEvent event) {
        mousePressed = false;
        if (gameStateManager != null) {
            gameStateManager.cancelMouseInput();
        }
    }

    @Override
    public void focusGained(FocusEvent event) {
    }

    @Override
    public void mouseClicked(MouseEvent event) {
    }

    @Override
    public void mouseEntered(MouseEvent event) {
        mouseMoved(event);
    }

    @Override
    public void mouseExited(MouseEvent event) {
        if (gameStateManager != null) {
            gameStateManager.cancelMouseInput();
        }
    }
}
