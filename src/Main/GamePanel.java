package Main;

import entity.MonsterRenderer;
import entity.Monster;
import entity.MonsterCatalog;
import entity.MonsterState;
import entity.Player;
import map.GameMap;
import state.GameStateManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;

/**
 * Cập nhật và vẽ game trên Swing event dispatch thread.
 */
public class GamePanel extends JPanel {

    public static final int GAME_WIDTH = 960;
    public static final int GAME_HEIGHT = 540;
    public static final int TILE_SIZE = 32;
    private static final int MAP_TILE_SIZE = 48;

    private static final int FPS = 60;
    private static final long UPDATE_NANOS = 1_000_000_000L / FPS;
    private static final long MAX_ELAPSED_NANOS = 250_000_000L;
    private static final int MAX_UPDATES_PER_TICK = 5;

    private final GameStateManager gameStateManager = new GameStateManager(this);
    private final KeyHandler keyHandler = new KeyHandler(gameStateManager);
    private final MouseHandler mouseHandler = new MouseHandler(gameStateManager);
    private final Timer gameTimer;

    private Player player;
    private GameMap gameMap;

    // Danh sách quái vật
    private final List<Monster> monsters = new ArrayList<>();

    // Bộ đếm thời gian cập nhật game
    private long previousTickNanos;
    private long accumulatedNanos;
    private boolean showFps;
    private boolean menuEffectsEnabled = true;
    private int selectedMonsterIndex = 21;
    private long fpsSampleNanos;
    private int frameCount;
    private int currentFps;
    private boolean fullscreen;
    private Rectangle windowedBounds;
    private final BufferedImage backBuffer = new BufferedImage(GAME_WIDTH, GAME_HEIGHT, BufferedImage.TYPE_INT_ARGB);

    public GamePanel() {
        setPreferredSize(new Dimension(GAME_WIDTH, GAME_HEIGHT));
        setBackground(new Color(72, 72, 72));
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

    // Khởi tạo game
    public void setupGame() {
        player = new Player(keyHandler);

        gameStateManager.showMenu();
        repaint();
    }

    // =====================================
    // QUÁI VẬT
    // =====================================

    public void startGame() {
        player = new Player(keyHandler);
        gameMap = new GameMap(MAP_TILE_SIZE);
        placePlayerAtSpawn();
        monsters.clear();
        gameStateManager.changeState(new state.PlayState(gameStateManager));
        requestFocusInWindow();
    }

    public void startTutorialGame() {
        player = new Player(keyHandler);
        gameMap = new GameMap(MAP_TILE_SIZE);
        gameMap.loadTutorialLevel();
        placePlayerAtSpawn();
        monsters.clear();
        gameStateManager.changeState(new state.PlayState(gameStateManager, true));
        requestFocusInWindow();
    }

    public String getSelectedMonsterName() {
        return MonsterCatalog.name(selectedMonsterIndex);
    }

    public int getSelectedMonsterIndex() {
        return selectedMonsterIndex;
    }

    public void setSelectedMonsterIndex(int index) {
        selectedMonsterIndex = Math.floorMod(index, MonsterCatalog.size());
    }

    // Cho phép Player / đạn truy cập danh sách quái để gây sát thương
    // Ví dụ: for (Monster m : gp.getMonsters()) m.takeDamage(10);
    public List<Monster> getMonsters() {
        return Collections.unmodifiableList(monsters);   // chỉ đọc
    }

    public void addMonster(Monster monster) {
        monsters.add(monster);
    }

    public void clearMonsters() {
        monsters.clear();
    }

    // PlayState gọi mỗi lần update khi game đang chạy.
    // Khi pause, PlayState không gọi hàm này nên đồng hồ của quái đứng yên.
    public void updateMonsters() {

        for (Monster monster : monsters) {
            boolean crowdControlled = monster.prepareCombatEffects(1.0 / FPS);
            if (!crowdControlled) monster.update();
        }

        // Đẩy các quái đang chồng lên nhau ra xa
        separateMonsters();

        // Xóa quái vật sau khi hoàn tất hiệu ứng chết
        monsters.removeIf(Monster::isRemovalReady);
    }

    // PlayState gọi trong hàm draw (và cả khi pause nếu vẫn muốn thấy quái)
    public void drawMonsters(Graphics2D g2, boolean drawHitboxes) {

        for (Monster monster : monsters) {
            monster.draw(g2);
            //MonsterRenderer.drawHealthBar(g2, monster, 1.0);
            if (drawHitboxes) MonsterRenderer.drawDebugHitboxes(g2, monster);
        }
    }

    public void drawMonsterHealthBars(Graphics2D g2) {
        drawMonsterHealthBars(g2, 1.0);
    }

    // visualScale: he so phong to luc ve quai, de thanh mau nam tren dau quai da phong to
    public void drawMonsterHealthBars(Graphics2D g2, double visualScale) {
        for (Monster monster : monsters) MonsterRenderer.drawHealthBar(g2, monster, visualScale);
    }

    // Dùng chung va chạm map cho tuần tra, truy đuổi và đẩy lùi quái.
    public boolean isSolidAt(int px, int py) {
        return gameMap != null && !gameMap.canStand(px, py, 1);
    }

    public GameMap getGameMap() {
        return gameMap;
    }

    public KeyHandler getKeyHandler() {
        return keyHandler;
    }

    public void placePlayerAtSpawn() {
        double halfTile = TILE_SIZE / 2.0;
        player.setMovementResolver(null);
        player.moveTo(gameMap.getSpawnX() - halfTile, gameMap.getSpawnY() - halfTile);
        player.setMovementResolver((x, y, dx, dy) -> {
            double[] position = gameMap.move(x + halfTile, y + halfTile, dx, dy, 12);
            return new double[]{position[0] - halfTile, position[1] - halfTile};
        });
    }

    // Đẩy các quái đang chồng lên nhau ra xa, để chúng không dồn thành một
    private void separateMonsters() {

        // Khoảng cách tối thiểu giữa tâm hai quái (tăng nếu muốn thưa hơn)
        double minDistance = TILE_SIZE * 0.5;
        double minDistanceSquared = minDistance * minDistance;

        for (int i = 0; i < monsters.size(); i++) {

            Monster a = monsters.get(i);

            if (a.getState() == MonsterState.DEAD) {
                continue;
            }

            for (int j = i + 1; j < monsters.size(); j++) {

                Monster b = monsters.get(j);

                if (b.getState() == MonsterState.DEAD) {
                    continue;
                }

                double dx = b.getX() - a.getX();
                double dy = b.getY() - a.getY();
                double distanceSquared = dx * dx + dy * dy;

                if (distanceSquared >= minDistanceSquared) {
                    continue;
                }

                double distance = Math.sqrt(distanceSquared);

                double nx;
                double ny;

                if (distanceSquared < 0.000001) {
                    // Trùng hẳn một vị trí: chọn hướng đẩy khác nhau cho mỗi cặp
                    double angle = (i + 1) * 2.4 + j;
                    nx = Math.cos(angle);
                    ny = Math.sin(angle);
                    distance = 0;
                } else {
                    nx = dx / distance;
                    ny = dy / distance;
                }

                // Mỗi quái lùi ra một nửa phần chồng lên nhau
                double push = (minDistance - distance) / 2.0;

                int pushX = (int) Math.round(nx * push);
                int pushY = (int) Math.round(ny * push);

                // Đảm bảo luôn nhích ít nhất 1 pixel
                if (pushX == 0 && pushY == 0) {
                    if (Math.abs(nx) >= Math.abs(ny)) {
                        pushX = nx >= 0 ? 1 : -1;
                    } else {
                        pushY = ny >= 0 ? 1 : -1;
                    }
                }

                // push() có kiểm tra tường nên quái không bị đẩy xuyên tường
                a.push(-pushX, -pushY);
                b.push(pushX, pushY);

                slideAroundPlayer(a, b, i, j);
            }
        }
    }

    // Quái đứng sau (xa player hơn) trượt sang bên để đi vòng, không bị kẹt
    // xếp hàng ngay sau lưng quái đứng trước
    private void slideAroundPlayer(Monster a, Monster b, int indexA, int indexB) {

        if (player == null) {
            return;
        }

        double distA = Math.hypot(player.getX() - a.getX(), player.getY() - a.getY());
        double distB = Math.hypot(player.getX() - b.getX(), player.getY() - b.getY());

        Monster back = distA > distB ? a : b;
        int backIndex = distA > distB ? indexA : indexB;

        // Chỉ quái đang đuổi mới đi vòng, quái đang đánh thì đứng yên
        if (back.getState() != MonsterState.CHASE) {
            return;
        }

        double toPlayerX = player.getX() - back.getX();
        double toPlayerY = player.getY() - back.getY();
        double length = Math.hypot(toPlayerX, toPlayerY);

        if (length < 0.001) {
            return;
        }

        // Hướng vuông góc với hướng tới player; mỗi quái luôn trượt cùng một bên
        double sideX = -toPlayerY / length;
        double sideY = toPlayerX / length;
        int side = (backIndex % 2 == 0) ? 1 : -1;

        back.push(
                (int) Math.round(sideX * 2 * side),
                (int) Math.round(sideY * 2 * side)
        );
    }

    // =====================================
    // CÁC HÀM CỦA NHÓM (STATE, FPS, THOÁT GAME)
    // =====================================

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

    public boolean isFullscreen() {
        return fullscreen;
    }

    public void toggleFullscreen() {
        setFullscreen(!fullscreen);
    }

    /** Chuyển đổi qua lại giữa chế độ cửa sổ và Borderless Fullscreen, giữ focus đầu vào. */
    public void setFullscreen(boolean enable) {
        Window w = SwingUtilities.getWindowAncestor(this);
        if (!(w instanceof JFrame frame) || fullscreen == enable) return;
        fullscreen = enable;
        if (enable) {
            windowedBounds = frame.getBounds();
        }
        frame.dispose();
        frame.setUndecorated(enable);
        if (enable) {
            frame.setResizable(false);
            GraphicsConfiguration gc = frame.getGraphicsConfiguration();
            Rectangle screenBounds = gc != null
                    ? gc.getBounds()
                    : new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
            frame.setBounds(screenBounds);
            frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
        } else {
            frame.setExtendedState(JFrame.NORMAL);
            frame.setResizable(false);
            if (windowedBounds != null) {
                frame.setBounds(windowedBounds);
            } else {
                frame.pack();
                frame.setLocationRelativeTo(null);
            }
        }
        frame.setVisible(true);
        frame.toFront();
        requestFocusInWindow();
        SwingUtilities.invokeLater(this::requestFocusInWindow);
    }

    /** Quy đổi tọa độ X từ màn hình thực (sau letterbox/scale) về tọa độ logic của game. */
    public int toGameX(int screenX) {
        int panelW = getWidth();
        int panelH = getHeight();
        if (panelW <= 0 || panelH <= 0) return screenX;
        double scale = Math.min(panelW / (double) GAME_WIDTH, panelH / (double) GAME_HEIGHT);
        int drawW = Math.max(1, (int) Math.round(GAME_WIDTH * scale));
        int offsetX = (panelW - drawW) / 2;
        return (int) Math.floor((screenX - offsetX) * (double) GAME_WIDTH / drawW);
    }

    /** Quy đổi tọa độ Y từ màn hình thực (sau letterbox/scale) về tọa độ logic của game. */
    public int toGameY(int screenY) {
        int panelW = getWidth();
        int panelH = getHeight();
        if (panelW <= 0 || panelH <= 0) return screenY;
        double scale = Math.min(panelW / (double) GAME_WIDTH, panelH / (double) GAME_HEIGHT);
        int drawH = Math.max(1, (int) Math.round(GAME_HEIGHT * scale));
        int offsetY = (panelH - drawH) / 2;
        return (int) Math.floor((screenY - offsetY) * (double) GAME_HEIGHT / drawH);
    }

    public void quitGame() {
        stopGameLoop();
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
        }
    }

    // =====================================
    // VÒNG LẶP GAME
    // =====================================

    // Bắt đầu vòng lặp game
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

    // Dừng vòng lặp game
    public void stopGameLoop() {
        gameTimer.stop();
    }

    // Cập nhật trạng thái game
    private void tick() {
        long now = System.nanoTime();

        long elapsed = Math.min(
            now - previousTickNanos,
            MAX_ELAPSED_NANOS
        );

        previousTickNanos = now;
        if (now - fpsSampleNanos >= 1_000_000_000L) {
            currentFps = (int) Math.round(frameCount * 1_000_000_000.0 / (now - fpsSampleNanos));
            frameCount = 0;
            fpsSampleNanos = now;
        }
        accumulatedNanos += Math.max(0, elapsed);

        int updates = 0;
        while (accumulatedNanos >= UPDATE_NANOS && updates < MAX_UPDATES_PER_TICK) {
            gameStateManager.update(UPDATE_NANOS / 1_000_000_000.0);
            accumulatedNanos -= UPDATE_NANOS;
            updates++;
        }

        if (updates == MAX_UPDATES_PER_TICK
                && accumulatedNanos >= UPDATE_NANOS) {
            accumulatedNanos %= UPDATE_NANOS;
        }

        repaint();
    }

    // Vẽ game (việc vẽ chi tiết do state hiện tại đảm nhiệm)
    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (gameTimer.isRunning()) {
            frameCount++;
        }

        Graphics2D drawing = backBuffer.createGraphics();
        try {
            drawing.setColor(new Color(72, 72, 72));
            drawing.fillRect(0, 0, GAME_WIDTH, GAME_HEIGHT);
            drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_OFF);
            drawing.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            drawing.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            drawing.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                    RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
            gameStateManager.draw(drawing);
        } finally {
            drawing.dispose();
        }

        Graphics2D screen = (Graphics2D) graphics.create();
        try {
            int panelW = getWidth();
            int panelH = getHeight();
            screen.setColor(Color.BLACK);
            screen.fillRect(0, 0, panelW, panelH);

            double scale = Math.min(panelW / (double) GAME_WIDTH, panelH / (double) GAME_HEIGHT);
            int drawW = Math.max(1, (int) Math.round(GAME_WIDTH * scale));
            int drawH = Math.max(1, (int) Math.round(GAME_HEIGHT * scale));
            int offsetX = (panelW - drawW) / 2;
            int offsetY = (panelH - drawH) / 2;

            screen.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            screen.drawImage(backBuffer, offsetX, offsetY, drawW, drawH, null);

            // Vẽ HUD & text trực tiếp ở độ phân giải thực của panel với khử răng cưa cho chữ
            screen.setClip(offsetX, offsetY, drawW, drawH);
            screen.translate(offsetX, offsetY);
            screen.scale(drawW / (double) GAME_WIDTH, drawH / (double) GAME_HEIGHT);
            screen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            screen.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            screen.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            gameStateManager.drawHud(screen);
            if (showFps) {
                screen.setColor(new Color(5, 15, 25, 210));
                screen.fillRoundRect(14, 14, 82, 28, 10, 10);
                screen.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
                screen.setColor(new Color(166, 235, 196));
                screen.drawString("FPS " + currentFps, 26, 33);
            }
        } finally {
            screen.dispose();
        }
    }
}