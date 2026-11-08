package entity;

import Main.GamePanel;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.imageio.ImageIO;

public class BringerOfDeath extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Mỗi frame là một file ảnh riêng:
     *   res/Monster/Bringer-of-Death/<Thư mục>/Bringer-of-Death_<Thư mục>_<số>.png
     *
     *   Idle 8 | Walk 8 | Attack 10 | Hurt 3 | Dead 10 | Cast 9 | Spell 16
     *
     * Cast  : quái đứng yên truyền năng
     * Spell : cổng tròn xuất hiện tại vị trí Player khi Cast kết thúc
     *         (quái biến mất, hiện lại tại cổng khi Spell kết thúc)
     */

    private static final String SPRITE_FOLDER = "Monster/Bringer-of-Death";

    private static final int IDLE_COUNT = 8;
    private static final int WALK_COUNT = 8;
    private static final int ATTACK_COUNT = 10;
    private static final int HURT_COUNT = 3;
    private static final int DEAD_COUNT = 10;
    private static final int CAST_COUNT = 9;
    private static final int SPELL_COUNT = 16;

    // Sprite gốc quay sang TRÁI hay PHẢI? Nếu quái đi ngược hướng thì đổi giá trị này.
    private static final boolean SPRITE_FACES_LEFT = true;

    private static final int SIDE_ORIGINAL = 0;
    private static final int SIDE_FLIPPED = 1;

    // Vị trí chân quái trong frame (tỉ lệ theo chiều cao). Chỉnh nếu quái bị lệch.
    private static final double GROUND_RATIO = 0.80;

    // Vị trí "mặt đất" của cổng spell trong frame spell (tỉ lệ theo chiều cao).
    private static final double SPELL_GROUND_RATIO = 0.75;

    private BufferedImage[][] idleFrames;
    private BufferedImage[][] walkFrames;
    private BufferedImage[][] attackFrames;
    private BufferedImage[][] hurtFrames;
    private BufferedImage[][] deadFrames;
    private BufferedImage[][] castFrames;

    // Spell không cần lật
    private BufferedImage[] spellFrames;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 100;

    private static final long HURT_TIME_MS = 300;

    private static final long DEAD_FRAME_MS = 130;
    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private static final long CAST_FRAME_MS = 100;   // 9 frame = 900ms
    private static final long SPELL_FRAME_MS = 70;   // 16 frame = 1120ms

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC, TẦM ĐÁNH, CAST
    // ==========================================

    private static final double DRAW_SCALE = 2.0;
    private static final double SPELL_SCALE = 2.0;

    private static final int GROUND_OFFSET = 0;

    // Tầm đánh cận chiến
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 1.3;

    // Chỉ Cast khi Player nằm trong khoảng (ATTACK_REACH, CAST_MAX_RANGE]
    private static final double CAST_MAX_RANGE = GamePanel.TILE_SIZE * 8;

    // Thời gian chờ giữa hai lần Cast
    private static final long CAST_COOLDOWN_MS = 4000;

    // Spell gây sát thương ở frame này (đếm từ 0)
    private static final int SPELL_HIT_FRAME = 8;

    // Bán kính vùng sát thương của spell
    private static final double SPELL_RADIUS = GamePanel.TILE_SIZE * 1.0;

    // Sau khi hiện lại: đòn đánh kế tiếp mạnh hơn và gây choáng
    private static final double EMPOWERED_DAMAGE_MULTIPLIER = 1.5;
    // private static final long STUN_DURATION_MS = 1500;

    private final int spellDamage;

    private boolean casting = false;
    private long castStartTime = 0;
    private long lastCastEndTime = System.currentTimeMillis();

    private boolean vanished = false;         // đang biến mất (ẩn)
    private boolean empoweredNextHit = false; // đòn kế tiếp có choáng + tăng dame
    private Spell returnSpell = null;         // spell đánh dấu thời điểm quái hiện lại

    // Mỗi lần Cast xong tạo một Spell tại vị trí Player
    private static class Spell {
        final double centerX;
        final double centerY;
        final long startTime;
        boolean hitDone = false;

        Spell(double centerX, double centerY, long startTime) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.startTime = startTime;
        }
    }

    private final List<Spell> spells = new ArrayList<>();

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public BringerOfDeath(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 250, 20);
    }

    public BringerOfDeath(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {
        super(gp, player, x, y, speed, maxHp, damage);
        configureChaseSpeed(STANDARD_CHASE_SPEED);

        this.attackCooldown = 1000;
        this.spellDamage = damage * 2;

        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadSprites();
    }

    // ==========================================
    // 5. TẢI SPRITE
    // ==========================================

    private void loadSprites() {

        try {

            idleFrames = loadAnimation("Idle", IDLE_COUNT, true);
            walkFrames = loadAnimation("Walk", WALK_COUNT, true);
            attackFrames = loadAnimation("Attack", ATTACK_COUNT, true);
            hurtFrames = loadAnimation("Hurt", HURT_COUNT, true);
            deadFrames = loadAnimation("Dead", DEAD_COUNT, true);
            castFrames = loadAnimation("Cast", CAST_COUNT, true);

            spellFrames = loadAnimation("Spell", SPELL_COUNT, false)[SIDE_ORIGINAL];

            spritesLoaded = true;

            System.out.println("BringerOfDeath sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite BringerOfDeath: " + e.getMessage());
        }
    }

    private InputStream openImage(String folder, String fileName) throws IOException {

        InputStream stream = getClass().getResourceAsStream(
                "/" + SPRITE_FOLDER + "/" + folder + "/" + fileName
        );

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Bringer-of-Death", folder, fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // Đọc Bringer-of-Death_<name>_1.png ... _<count>.png
    private BufferedImage[][] loadAnimation(
            String name,
            int count,
            boolean withFlip
    ) throws IOException {

        double scale = name.equals("Spell") ? SPELL_SCALE : DRAW_SCALE;

        BufferedImage[][] result = new BufferedImage[2][count];

        for (int i = 0; i < count; i++) {

            String fileName = "Bringer-of-Death_" + name + "_" + (i + 1) + ".png";

            BufferedImage img;

            try (InputStream stream = openImage(name, fileName)) {
                img = ImageIO.read(stream);
            }

            if (img == null) {
                throw new IOException(fileName + " không phải ảnh hợp lệ");
            }

            BufferedImage scaled = scaleFrame(img, scale);

            result[SIDE_ORIGINAL][i] = scaled;

            if (withFlip) {
                result[SIDE_FLIPPED][i] = flipHorizontal(scaled);
            }
        }

        return result;
    }

    // ==========================================
    // 6. PHÓNG TO VÀ LẬT FRAME
    // ==========================================

    private static BufferedImage scaleFrame(BufferedImage src, double scale) {

        int w = (int) Math.round(src.getWidth() * scale);
        int h = (int) Math.round(src.getHeight() * scale);

        if (w == src.getWidth() && h == src.getHeight()) {
            return src;
        }

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        Graphics2D g = out.createGraphics();

        g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();

        return out;
    }

    private static BufferedImage flipHorizontal(BufferedImage src) {

        int w = src.getWidth();
        int h = src.getHeight();

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        Graphics2D g = out.createGraphics();
        g.drawImage(src, w, 0, -w, h, null);
        g.dispose();

        return out;
    }

    // ==========================================
    // 7. HƯỚNG TRÁI / PHẢI
    // ==========================================

    private void updateSide() {

        double horizontal = Math.cos(getFacingAngle());

        if (horizontal < -0.1) {
            facingLeft = true;
        } else if (horizontal > 0.1) {
            facingLeft = false;
        }
    }

    // Quái nhìn cùng hướng với sprite gốc thì dùng ảnh gốc, ngược lại dùng ảnh lật
    private int currentSide() {
        return (facingLeft == SPRITE_FACES_LEFT) ? SIDE_ORIGINAL : SIDE_FLIPPED;
    }

    // ==========================================
    // 8. CHỌN FRAME HIỆN TẠI
    // ==========================================

    private void syncStateTime() {

        if (state != lastState) {
            lastState = state;
            stateStartTime = System.currentTimeMillis();
        }
    }

    private BufferedImage getCurrentFrame() {

        int side = currentSide();

        long now = System.currentTimeMillis();
        long elapsed = now - stateStartTime;

        // Đang Cast (không áp dụng khi bị đánh / chết)
        if (casting && state != MonsterState.HURT && state != MonsterState.DEAD) {

            BufferedImage[] frames = castFrames[side];
            int index = (int) ((now - castStartTime) / CAST_FRAME_MS);

            return frames[Math.max(0, Math.min(index, frames.length - 1))];
        }

        switch (state) {

            case CHASE: {
                BufferedImage[] frames = walkFrames[side];
                return frames[(int) ((elapsed / WALK_FRAME_MS) % frames.length)];
            }

            case ATTACK: {
                // Một vòng 10 frame = một chu kỳ hồi chiêu
                long phase = elapsed % attackCooldown;

                BufferedImage[] frames = attackFrames[side];
                int index = (int) (phase * frames.length / attackCooldown);

                return frames[Math.min(index, frames.length - 1)];
            }

            case HURT: {
                long hurtElapsed = now - hurtStartTime;

                BufferedImage[] frames = hurtFrames[side];
                int index = (int) (hurtElapsed * frames.length / hurtDuration);

                return frames[Math.max(0, Math.min(index, frames.length - 1))];
            }

            case DEAD: {
                long deadElapsed = now - deathStartTime;

                BufferedImage[] frames = deadFrames[side];
                int index = (int) (deadElapsed / DEAD_FRAME_MS);

                return frames[Math.max(0, Math.min(index, frames.length - 1))];
            }

            case IDLE:
            default: {
                BufferedImage[] frames = idleFrames[side];
                return frames[(int) ((elapsed / IDLE_FRAME_MS) % frames.length)];
            }
        }
    }

    // ==========================================
    // 9. CAST + SPELL + BIẾN MẤT / HIỆN LẠI
    // ==========================================

    private double distanceToPlayer() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy);
    }

    // Chỉ Cast khi đang đuổi Player và Player chưa trong tầm đánh
    private boolean canStartCast(long now) {

        if (casting
                || vanished
                || state != MonsterState.CHASE
                || now - lastCastEndTime < CAST_COOLDOWN_MS) {
            return false;
        }

        double dist = distanceToPlayer();

        return dist > ATTACK_REACH && dist <= CAST_MAX_RANGE;
    }

    private void startCast(long now) {
        casting = true;
        castStartTime = now;
    }

    // Cast xong: mở cổng spell tại vị trí Player, quái biến mất
    private void finishCast(long now) {

        casting = false;
        lastCastEndTime = now;

        int tile = GamePanel.TILE_SIZE;

        double px = getPlayer().getX() + tile / 2.0;
        double py = getPlayer().getY() + tile / 2.0;

        Spell spell = new Spell(px, py, now);
        spells.add(spell);

        // Quái sẽ hiện lại khi spell này kết thúc
        returnSpell = spell;
        vanished = true;
    }

    private void cancelCast() {
        casting = false;
        lastCastEndTime = System.currentTimeMillis();
    }

    // Spell kết thúc: quái hiện lại tại vị trí cổng
    private void reappear(Spell s, long now) {

        int tile = GamePanel.TILE_SIZE;

        x = (int) Math.round(s.centerX - tile / 2.0);
        y = (int) Math.round(s.centerY - tile / 2.0);

        vanished = false;
        returnSpell = null;
        empoweredNextHit = true;

        lastCastEndTime = now;   // tính hồi chiêu Cast từ lúc hiện lại

        state = MonsterState.CHASE;
        lastState = MonsterState.CHASE;
        stateStartTime = now;
    }

    private void updateSpells(long now) {

        long spellDuration = SPELL_COUNT * SPELL_FRAME_MS;

        Iterator<Spell> it = spells.iterator();

        while (it.hasNext()) {

            Spell s = it.next();
            long elapsed = now - s.startTime;

            if (elapsed >= spellDuration) {
                it.remove();

                if (s == returnSpell) {
                    reappear(s, now);
                }
                continue;
            }

            int frameIndex = (int) (elapsed / SPELL_FRAME_MS);

            // Đến frame gây sát thương: Player còn trong vòng tròn thì mới bị trúng
            if (!s.hitDone && frameIndex >= SPELL_HIT_FRAME) {

                s.hitDone = true;

                int tile = GamePanel.TILE_SIZE;

                double dx = (getPlayer().getX() + tile / 2.0) - s.centerX;
                double dy = (getPlayer().getY() + tile / 2.0) - s.centerY;

                if (Math.sqrt(dx * dx + dy * dy) <= SPELL_RADIUS) {
                    getPlayer().takeDamage(spellDamage);
                }
            }
        }
    }

    // ==========================================
    // 10. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {
            spells.clear();
            casting = false;
            vanished = false;
            returnSpell = null;
            super.update();
            return;
        }

        long now = System.currentTimeMillis();

        // Spell chạy độc lập với quái
        updateSpells(now);

        // Đang ẩn: không di chuyển, không đánh, chờ spell kết thúc
        if (vanished) {
            return;
        }

        if (casting && updateCombatEffects(FRAME_MS / 1000.0)) {
            cancelCast();
            return;
        }

        // Bị đánh: hủy Cast, để Monster xử lý choáng
        if (state == MonsterState.HURT) {

            if (casting) {
                cancelCast();
            }

            super.update();
            updateSide();
            syncStateTime();
            return;
        }

        if (casting) {

            // Đứng yên khi Cast (không gọi super.update() nên không di chuyển)
            updateFacingDirection();
            updateSide();

            if (now - castStartTime >= CAST_COUNT * CAST_FRAME_MS) {
                finishCast(now);
            }

            return;
        }

        super.update();

        updateSide();
        syncStateTime();

        if (canStartCast(now)) {
            startCast(now);
        }
    }

    // ==========================================
    // 11. NHẬN SÁT THƯƠNG (miễn nhiễm khi đang ẩn)
    // ==========================================

    @Override
    public void takeDamage(int damage) {

        if (vanished) {
            return;
        }

        super.takeDamage(damage);
    }

    // ==========================================
    // 12. ĐÒN ĐÁNH MẠNH SAU KHI HIỆN LẠI
    // ==========================================

    // Monster gọi hàm này ngay trước khi trừ máu Player
    @Override
    public int getCurrentAttackDamage() {

        int base = super.getCurrentAttackDamage();

        if (empoweredNextHit) {
            return (int) Math.round(base * EMPOWERED_DAMAGE_MULTIPLIER);
        }

        return base;
    }
    
    // Monster gọi hàm này ngay sau khi trừ máu Player
    @Override
    protected void onAttackPerformed() {

        if (empoweredNextHit) {
            empoweredNextHit = false;
            // getPlayer().stun(STUN_DURATION_MS);
        }
    }

    // ==========================================
    // 13. VÙNG TẤN CÔNG
    // ==========================================

    @Override
    protected boolean isPlayerInAttackRange() {
        return distanceToPlayer() <= ATTACK_REACH;
    }

    // ==========================================
    // 14. DRAW
    // ==========================================

    private void drawSpells(Graphics2D g2) {

        long now = System.currentTimeMillis();

        for (Spell s : spells) {

            int index = (int) ((now - s.startTime) / SPELL_FRAME_MS);
            index = Math.max(0, Math.min(index, spellFrames.length - 1));

            BufferedImage frame = spellFrames[index];

            // Căn giữa frame theo tâm Player
            int drawX = (int) Math.round(s.centerX - frame.getWidth() / 2.0);
            int drawY = (int) Math.round(
                    s.centerY - frame.getHeight() * SPELL_GROUND_RATIO
            );

            g2.drawImage(frame, drawX, drawY, null);
        }
    }

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình mặc định
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        // Đang ẩn: chỉ vẽ cổng spell
        if (vanished) {
            drawSpells(g2);
            return;
        }

        if (state == MonsterState.DEAD) {

            long elapsed = System.currentTimeMillis() - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            long blinkStart = deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart) / blinkInterval) % 2 != 0) {
                return;
            }
        }

        syncStateTime();

        BufferedImage frame = getCurrentFrame();

        int tileSize = GamePanel.TILE_SIZE;

        // Điểm neo ở chân quái: giữa ô theo chiều ngang, đáy ô theo chiều dọc
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        int drawX = centerX - frame.getWidth() / 2;
        int drawY = groundY - (int) Math.round(frame.getHeight() * GROUND_RATIO);

        g2.drawImage(frame, drawX, drawY, null);

        // Spell vẽ sau cùng để nằm đè lên quái
        drawSpells(g2);
    }
}
