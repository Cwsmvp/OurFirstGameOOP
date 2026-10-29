package Main;

import entity.Player;
import state.GameStateManager;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.event.WindowEvent;

/** Cập nhật và vẽ game trên Swing event dispatch thread. */
public class GamePanel extends JPanel {
    public static final int GAME_WIDTH = 960;
    public static final int GAME_HEIGHT = 540;
    public static final int TILE_SIZE = 32;
    private static final int FPS = 60;
    private static final long UPDATE_NANOS = 1_000_000_000L / FPS;
    private static final long MAX_ELAPSED_NANOS = 250_000_000L;
    private static final int MAX_UPDATES_PER_TICK = 5;

    private final GameStateManager gameStateManager = new GameStateManager(this);
    private final KeyHandler keyHandler = new KeyHandler(gameStateManager);
    private final MouseHandler mouseHandler = new MouseHandler(gameStateManager);
    private final Timer gameTimer;
    private Player player;
    private long previousTickNanos;
    private long accumulatedNanos;
    private boolean showFps;
    private boolean menuEffectsEnabled = true;
    private long fpsSampleNanos;
    private int frameCount;
    private int currentFps;

    public GamePanel() {
        setPreferredSize(new Dimension(GAME_WIDTH, GAME_HEIGHT));
        setBackground(Color.BLACK);
        setDoubleBuffered(true);
        setFocusable(true);

        addKeyListener(keyHandler);
        addFocusListener(keyHandler);
        addMouseListener(mouseHandler);
        addMouseMotionListener(mouseHandler);
        addFocusListener(mouseHandler);

        gameTimer = new Timer(1000 / FPS, event -> tick());
        gameTimer.setCoalesce(true);
    }

    public void setupGame() {
        player = new Player(keyHandler);
        gameStateManager.showMenu();
        repaint();
    }

    public Player getPlayer() {
        return player;
    }

    public boolean isShowFps() {
        return showFps;
    }

    public void setShowFps(boolean showFps) {
        this.showFps = showFps;
    }

    public boolean isMenuEffectsEnabled() {
        return menuEffectsEnabled;
    }

    public void setMenuEffectsEnabled(boolean enabled) {
        menuEffectsEnabled = enabled;
    }

    public void quitGame() {
        stopGameLoop();
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
        }
    }

    public void startGameLoop() {
        if (gameTimer.isRunning()) {
            return;
        }
        previousTickNanos = System.nanoTime();
        accumulatedNanos = 0;
        fpsSampleNanos = previousTickNanos;
        frameCount = 0;
        gameTimer.start();
    }

    public void stopGameLoop() {
        gameTimer.stop();
    }

    private void tick() {
        long now = System.nanoTime();
        long elapsed = Math.min(now - previousTickNanos, MAX_ELAPSED_NANOS);
        previousTickNanos = now;
        if (now - fpsSampleNanos >= 1_000_000_000L) {
            currentFps = (int) Math.round(frameCount * 1_000_000_000.0 / (now - fpsSampleNanos));
            frameCount = 0;
            fpsSampleNanos = now;
        }
        accumulatedNanos += Math.max(0, elapsed);

        int updates = 0;
        while (accumulatedNanos >= UPDATE_NANOS && updates < MAX_UPDATES_PER_TICK) {
            gameStateManager.update();
            accumulatedNanos -= UPDATE_NANOS;
            updates++;
        }
        if (updates == MAX_UPDATES_PER_TICK && accumulatedNanos >= UPDATE_NANOS) {
            accumulatedNanos %= UPDATE_NANOS;
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (gameTimer.isRunning()) {
            frameCount++;
        }
        Graphics2D drawing = (Graphics2D) graphics.create();
        try {
            gameStateManager.draw(drawing);
            if (showFps) {
                drawing.setColor(new Color(5, 15, 25, 210));
                drawing.fillRoundRect(14, 14, 82, 28, 10, 10);
                drawing.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
                drawing.setColor(new Color(166, 235, 196));
                drawing.drawString("FPS " + currentFps, 26, 33);
            }
        } finally {
            drawing.dispose();
        }
    }
}
