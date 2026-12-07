package Main;

import state.GameStateManager;

import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.util.HashSet;
import java.util.Set;

public class KeyHandler implements KeyListener, FocusListener {
    private final Set<Integer> pressedKeys = new HashSet<>();
    private boolean ctrlDown;
    private boolean shiftDown;
    private int lastHorizontalPressed;
    private final GameStateManager gameStateManager;

    public KeyHandler() {
        this(null);
    }

    public KeyHandler(GameStateManager gameStateManager) {
        this.gameStateManager = gameStateManager;
    }

    public boolean isUpPressed() {
        return pressedKeys.contains(KeyEvent.VK_W) || pressedKeys.contains(KeyEvent.VK_UP);
    }

    public boolean isDownPressed() {
        return pressedKeys.contains(KeyEvent.VK_S) || pressedKeys.contains(KeyEvent.VK_DOWN);
    }

    public boolean isLeftPressed() {
        return pressedKeys.contains(KeyEvent.VK_A) || pressedKeys.contains(KeyEvent.VK_LEFT);
    }

    public boolean isRightPressed() {
        return pressedKeys.contains(KeyEvent.VK_D) || pressedKeys.contains(KeyEvent.VK_RIGHT);
    }

    public boolean isRunPressed() {
        return pressedKeys.contains(KeyEvent.VK_SHIFT) || shiftDown;
    }

    public boolean isCtrlDown() {
        return ctrlDown || pressedKeys.contains(KeyEvent.VK_CONTROL);
    }

    public boolean isShiftDown() {
        return shiftDown || pressedKeys.contains(KeyEvent.VK_SHIFT);
    }

    /** -1 cho trái, 1 cho phải; nếu giữ cả hai thì dùng phím nhấn sau. */
    public int horizontalFacing() {
        boolean left = isLeftPressed();
        boolean right = isRightPressed();
        if (left && right) {
            return lastHorizontalPressed;
        }
        if (left) {
            return -1;
        }
        return right ? 1 : 0;
    }

    @Override
    public void keyPressed(KeyEvent event) {
        ctrlDown = event.isControlDown() || event.getKeyCode() == KeyEvent.VK_CONTROL;
        shiftDown = event.isShiftDown() || event.getKeyCode() == KeyEvent.VK_SHIFT;
        boolean firstPress = pressedKeys.add(event.getKeyCode());
        switch (event.getKeyCode()) {
            case KeyEvent.VK_A:
            case KeyEvent.VK_LEFT:
                lastHorizontalPressed = -1;
                break;
            case KeyEvent.VK_D:
            case KeyEvent.VK_RIGHT:
                lastHorizontalPressed = 1;
                break;
            default:
                break;
        }
        if (firstPress && event.getKeyCode() == KeyEvent.VK_F11 && gameStateManager != null && gameStateManager.gp != null) {
            gameStateManager.gp.toggleFullscreen();
            return;
        }
        if (firstPress && gameStateManager != null) {
            gameStateManager.keyPressed(event.getKeyCode());
        }
    }

    @Override
    public void keyReleased(KeyEvent event) {
        pressedKeys.remove(event.getKeyCode());
        ctrlDown = event.isControlDown() && pressedKeys.contains(KeyEvent.VK_CONTROL);
        shiftDown = event.isShiftDown() && pressedKeys.contains(KeyEvent.VK_SHIFT);
        if (gameStateManager != null) {
            gameStateManager.keyReleased(event.getKeyCode());
        }
    }

    @Override
    public void keyTyped(KeyEvent event) {
    }

    @Override
    public void focusGained(FocusEvent event) {
    }

    @Override
    public void focusLost(FocusEvent event) {
        pressedKeys.clear();
        ctrlDown = false;
        shiftDown = false;
        lastHorizontalPressed = 0;
    }
}
