package entity;

import Main.GamePanel;

import java.awt.Color;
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

    // true : thân quái nằm đúng TÂM Ô (cả ngang lẫn dọc)
    // false: chân quái đứng đúng ĐÁY Ô (giống các quái khác)
    private static final boolean ANCHOR_TO_TILE_CENTER = true;

    // Vị trí "mặt đất" của cổng spell trong frame spell (tỉ lệ theo chiều cao).
    private static final double SPELL_GROUND_RATIO = 0.75;

    // Bật để vẽ đường đỏ tại tâm ô của quái (kiểm tra model có trùng tâm không)
    private static final boolean DEBUG_ANCHOR = false;

    private BufferedImage[][] idleFrames;
    private BufferedImage[][] walkFrames;
    private BufferedImage[][] attackFrames;
    private BufferedImage[][] hurtFrames;
    private BufferedImage[][] deadFrames;
    private BufferedImage[][] castFrames;

    // Spell không cần lật
    private BufferedImage[] spellFrames;

    /*
     * Điểm neo ngang của từng animation (pixel trong frame đã phóng to):
     * trọng tâm phần thân dưới của quái, tính tự động từ ảnh.
     * Frame trong file thường có quái KHÔNG nằm giữa ảnh, nên nếu căn giữa
     * theo bề rộng ảnh thì model bị lệch trái/phải. Dùng điểm neo này
     * để thân quái luôn trùng tâm ô, kể cả khi lật hướng.
     * Mảng [side]: SIDE_ORIGINAL / SIDE_FLIPPED.
     */
    private AnimInfo idleInfo;
    private AnimInfo walkInfo;
    private AnimInfo attackInfo;
    private AnimInfo hurtInfo;
    private AnimInfo deadInfo;
    private AnimInfo castInfo;
    private double spellAnchor;

    // Nửa chiều cao thân quái lúc Idle (từ tâm thân tới chân)
    private double bodyHalfHeight;

    // Điểm neo của frame đang được chọn (getCurrentFrame cập nhật)
    private double currentAnchorX = 0;
    private double currentBottomY = 0;

    // Thông tin căn chỉnh của một animation
    private static class AnimInfo {
        final double[] anchorX;   // [side] điểm neo ngang
        final double bottomY;     // mép dưới (chân) trung bình
        final double centerY;     // tâm dọc của thân trung bình

        AnimInfo(double[] anchorX, double bottomY, double centerY) {
            this.anchorX = anchorX;
            this.bottomY = bottomY;
            this.centerY = centerY;
        }
    }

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
    private long stateStartTime = now();

    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC, TẦM ĐÁNH, CAST
    // ==========================================

    private static final double DRAW_SCALE = 2.0;
    /** Do phong cua cong spell (2.0 = co goc; 3.3 = to bang luc truoc khi sua loi lech). Ban kinh sat thuong tu theo. */
    private static final double SPELL_SCALE = 3.3;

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
    private static final double SPELL_RADIUS = GamePanel.TILE_SIZE * 1.0 * (SPELL_SCALE / 2.0);

    // Sau khi hiện lại: đòn đánh kế tiếp mạnh hơn và gây choáng
    private static final double EMPOWERED_DAMAGE_MULTIPLIER = 1.5;
    // private static final long STUN_DURATION_MS = 1500;

    private final int spellDamage;

    private boolean casting = false;
    private long castStartTime = 0;
    private long lastCastEndTime = now();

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

        // Hitbox ôm sát model: tự đo từ frame idle.
        // Thân quái lúc Idle nằm giữa ô theo chiều dọc, nên hàng pixel nằm
        // ngay đáy ô = tâm thân + nửa ô.
        if (spritesLoaded && idleInfo != null) {
            fitCombatHitboxToSprite(
                    idleFrames[SIDE_ORIGINAL],
                    (int) Math.round(idleInfo.anchorX[SIDE_ORIGINAL]),
                    (int) Math.round(idleInfo.centerY + GamePanel.TILE_SIZE / 2.0),
                    1.0
            );
        }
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

            idleInfo = computeInfo(idleFrames);
            walkInfo = computeInfo(walkFrames);
            attackInfo = computeInfo(attackFrames);
            hurtInfo = computeInfo(hurtFrames);
            deadInfo = computeInfo(deadFrames);
            castInfo = computeInfo(castFrames);
            spellAnchor = averageCentroidX(spellFrames);

            bodyHalfHeight = idleInfo.bottomY - idleInfo.centerY;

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
    // 6. PHÓNG TO, LẬT FRAME VÀ TÍNH ĐIỂM NEO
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

    // Thông tin căn chỉnh cho cả ảnh gốc và ảnh lật của một animation
    private static AnimInfo computeInfo(BufferedImage[][] animation) {

        double[] vertical = averageVertical(animation[SIDE_ORIGINAL]);

        return new AnimInfo(
                new double[] {
                    averageCentroidX(animation[SIDE_ORIGINAL]),
                    averageCentroidX(animation[SIDE_FLIPPED])
                },
                vertical[0],
                vertical[1]
        );
    }

    // Trung bình {mép dưới, tâm dọc} của phần quái trên mọi frame
    private static double[] averageVertical(BufferedImage[] frames) {

        double sumBottom = 0;
        double sumCenter = 0;
        int count = 0;

        for (BufferedImage f : frames) {

            int w = f.getWidth();
            int h = f.getHeight();

            int minY = h;
            int maxY = -1;

            for (int py = 0; py < h; py++) {
                for (int px = 0; px < w; px++) {

                    if ((f.getRGB(px, py) >>> 24) > 32) {

                        if (py < minY) {
                            minY = py;
                        }

                        if (py > maxY) {
                            maxY = py;
                        }
                    }
                }
            }

            if (maxY < 0) {
                continue;
            }

            sumBottom += maxY + 1;
            sumCenter += (minY + maxY + 1) / 2.0;
            count++;
        }

        if (count == 0) {
            return new double[] { frames[0].getHeight(), frames[0].getHeight() / 2.0 };
        }

        return new double[] { sumBottom / count, sumCenter / count };
    }

    /*
     * Trọng tâm ngang của nửa DƯỚI phần quái (thân/áo choàng, không tính
     * cán lưỡi hái vươn ra), lấy trung bình trên mọi frame của animation
     * để quái không bị rung khi frame đổi.
     */
    private static double averageCentroidX(BufferedImage[] frames) {

        double sum = 0;
        int count = 0;

        for (BufferedImage f : frames) {

            int w = f.getWidth();
            int h = f.getHeight();

            int minY = h;
            int maxY = -1;

            for (int py = 0; py < h; py++) {
                for (int px = 0; px < w; px++) {

                    if ((f.getRGB(px, py) >>> 24) > 32) {

                        if (py < minY) {
                            minY = py;
                        }

                        if (py > maxY) {
                            maxY = py;
                        }
                    }
                }
            }

            if (maxY < 0) {
                continue;
            }

            int startY = minY + (maxY - minY) / 2;

            double sumX = 0;
            long pixels = 0;

            for (int py = startY; py <= maxY; py++) {
                for (int px = 0; px < w; px++) {

                    if ((f.getRGB(px, py) >>> 24) > 32) {
                        sumX += px + 0.5;
                        pixels++;
                    }
                }
            }

            if (pixels > 0) {
                sum += sumX / pixels;
                count++;
            }
        }

        if (count == 0) {
            return frames[0].getWidth() / 2.0;
        }

        return sum / count;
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
            stateStartTime = now();
        }
    }

    // Lấy frame và ghi nhớ điểm neo tương ứng
    private BufferedImage pick(
            BufferedImage[][] animation,
            AnimInfo info,
            int side,
            int index
    ) {

        BufferedImage[] frames = animation[side];

        currentAnchorX = info.anchorX[side];
        currentBottomY = info.bottomY;

        return frames[Math.max(0, Math.min(index, frames.length - 1))];
    }

    private BufferedImage getCurrentFrame() {

        int side = currentSide();

        long now = now();
        long elapsed = now - stateStartTime;

        // Đang Cast (không áp dụng khi bị đánh / chết)
        if (casting && state != MonsterState.HURT && state != MonsterState.DEAD) {

            int index = (int) ((now - castStartTime) / CAST_FRAME_MS);

            return pick(castFrames, castInfo, side, index);
        }

        switch (state) {

            case CHASE: {
                int index = (int) ((elapsed / WALK_FRAME_MS) % walkFrames[side].length);
                return pick(walkFrames, walkInfo, side, index);
            }

            case ATTACK: {
                // Một vòng 10 frame = một chu kỳ hồi chiêu
                long phase = elapsed % attackCooldown;

                int index = (int) (phase * attackFrames[side].length / attackCooldown);

                return pick(attackFrames, attackInfo, side, index);
            }

            case HURT: {
                long hurtElapsed = now - hurtStartTime;

                int index = (int) (hurtElapsed * hurtFrames[side].length / hurtDuration);

                return pick(hurtFrames, hurtInfo, side, index);
            }

            case DEAD: {
                long deadElapsed = now - deathStartTime;

                int index = (int) (deadElapsed / DEAD_FRAME_MS);

                return pick(deadFrames, deadInfo, side, index);
            }

            case IDLE:
            default: {
                int index = (int) ((elapsed / IDLE_FRAME_MS) % idleFrames[side].length);
                return pick(idleFrames, idleInfo, side, index);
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
        lastCastEndTime = now();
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
    public void onUpdate() {

        if (state == MonsterState.DEAD || hp <= 0) {
            spells.clear();
            casting = false;
            vanished = false;
            returnSpell = null;
            super.onUpdate();
            return;
        }

        long now = now();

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

            super.onUpdate();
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

        super.onUpdate();

        updateSide();
        syncStateTime();

        if (canStartCast(now)) {
            startCast(now);
        }
    }

        // ==========================================
    // 11. NHẬN SÁT THƯƠNG (miễn nhiễm khi đang Cast hoặc đang ẩn)
    // ==========================================

    @Override
    public void takeDamage(int damage) {

        if (damage >= 99999) {
            casting = false;
            vanished = false;
            super.takeDamage(damage);
            return;
        }

        // Từ lúc bắt đầu Cast tới lúc hiện lại (Cast -> ẩn -> hiện) đều không nhận sát thương
        if (isInvulnerable()) {
            return;
        }

        super.takeDamage(damage);
    }

    // Đang Cast hoặc đang ẩn thì miễn nhiễm sát thương
    // (public để Player / UI kiểm tra được, ví dụ hiện chữ "Immune")
    public boolean isInvulnerable() {
        return casting || vanished;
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

    // Cong spell nam o toa do the gioi (tam Player), khong duoc bi phong theo quai
    private void drawSpells(Graphics2D g2) {
        drawUnscaled(g2, this::paintSpells);
    }

    private void paintSpells(Graphics2D g2) {

        long now = now();

        for (Spell s : spells) {

            int index = (int) ((now - s.startTime) / SPELL_FRAME_MS);
            index = Math.max(0, Math.min(index, spellFrames.length - 1));

            BufferedImage frame = spellFrames[index];

            // Căn tâm cổng theo điểm neo (không theo bề rộng ảnh) để
            // cổng nằm đúng tâm Player
            int drawX = (int) Math.round(s.centerX - spellAnchor);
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

            long elapsed = now() - deathStartTime;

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

        int centerX = x + tileSize / 2;

        // Đường chân của quái:
        //  - ANCHOR_TO_TILE_CENTER: thân quái (lúc Idle) nằm giữa ô theo chiều dọc
        //  - ngược lại: chân đứng đúng đáy ô
        double feetY = ANCHOR_TO_TILE_CENTER
                ? y + tileSize / 2.0 + bodyHalfHeight + GROUND_OFFSET
                : y + tileSize + GROUND_OFFSET;

        int groundY = (int) Math.round(feetY);

        // Thân quái (điểm neo của frame) trùng với centerX,
        // chân quái (mép dưới của frame) nằm trên đường chân
        int drawX = centerX - (int) Math.round(currentAnchorX);
        int drawY = (int) Math.round(feetY - currentBottomY);

        g2.drawImage(frame, drawX, drawY, null);

        if (DEBUG_ANCHOR) {
            g2.setColor(Color.RED);
            g2.drawLine(centerX, y, centerX, y + tileSize);
            g2.drawLine(x, y + tileSize / 2, x + tileSize, y + tileSize / 2);
        }

        // Spell vẽ sau cùng để nằm đè lên quái
        drawSpells(g2);
    }
}