package Main;

import entity.Player;
import entity.Monster;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

// Panel hiển thị game và chạy game loop.
public class GamePanel extends JPanel implements Runnable {
    public static final int GAME_WIDTH = 960;
    public static final int GAME_HEIGHT = 540;
    public static final int TILE_SIZE = 32;
    private static final int FPS = 60;

    public final int gameWidth = GAME_WIDTH;
    public final int gameHeight = GAME_HEIGHT;
    public final int tileSize = TILE_SIZE;

    private final BufferedImage tempScreen;
    private final Graphics2D g2;
    private final KeyHandler keyH;
    private final MouseHandler mouseH;
    private Player player;
    private final List<Monster> monsters = new ArrayList<>();
    private Thread gameThread;
    private volatile boolean running;

    public GamePanel() {
        setPreferredSize(new Dimension(GAME_WIDTH, GAME_HEIGHT));
        setBackground(Color.BLACK);
        setDoubleBuffered(true);

        keyH = new KeyHandler();
        addKeyListener(keyH);
        setFocusable(true);

        mouseH = new MouseHandler();
        addMouseListener(mouseH);
        addMouseMotionListener(mouseH);

        tempScreen = new BufferedImage(GAME_WIDTH, GAME_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        g2 = tempScreen.createGraphics();
    }

    public void setupGame() {
        player = new Player(this, keyH, mouseH);
        // Tạo các quái vật với tốc độ và HP riêng
        //vd monsters.add(new Slime(this, player, 300, 200));
        
    }
    public void startGameThread() {
        if (running) {
            return;
        }
        running = true;
        gameThread = new Thread(this, "game-loop");
        gameThread.start();
    }

    @Override
    public void run() {
        final long frameTime = 1_000_000_000L / FPS;
        long nextFrame = System.nanoTime();

        while (running) {
            update();
            drawToTempScreen();
            drawToWindow();

            nextFrame += frameTime;
            long sleepTime = nextFrame - System.nanoTime();
            if (sleepTime > 0) {
                try {
                    Thread.sleep(sleepTime / 1_000_000L, (int) (sleepTime % 1_000_000L));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    running = false;
                }
            } else {
                nextFrame = System.nanoTime();
            }
        }
    }

    private void update() {
        if (player != null) {
            player.update();
        }
        for (Monster monster : monsters) {
            monster.update();
        }
    }

    private void drawToTempScreen() {
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, GAME_WIDTH, GAME_HEIGHT);
        if (player != null) {
            player.draw(g2);
        }
        for (Monster monster : monsters) {
            monster.draw(g2);
        }
    }

    private void drawToWindow() {
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        graphics.drawImage(tempScreen, 0, 0, getWidth(), getHeight(), null);
    }
}
