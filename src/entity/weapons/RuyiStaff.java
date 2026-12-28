package entity.weapons;

import entity.Monster;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;
import entity.combat.ObbHitbox;
import entity.combat.StatusEffect;
import entity.combat.Wielder;
import entity.skill.Skill;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Gậy Như Ý (Ruyi Jingu Bang).
 * GĐ1: Vũ khí độc lập, đo trục & hitbox từ kênh alpha, đánh thường quay mượt liên tục.
 * GĐ2: Skill Q: Vung ra sau, phình to 3x, đập xuống, hất tung/choáng, kháng của boss, telegraph, hiệu ứng.
 * GĐ3: Chiêu cuối Ulti: 4 phân thân triệu hồi, cùng quay 3s, lướt vây quanh mục tiêu và đập Q, tan thành khói,
 *      rồi bản thể phình 10x quét 360° với sweep-check, vệt cung khổng lồ, nháy trắng.
 */
public final class RuyiStaff extends Weapon {
    private static final Color COLOR_GOLD = new Color(255, 195, 49);
    private static final Color COLOR_ORANGE = new Color(255, 91, 43);
    private static final Color COLOR_YELLOW = new Color(255, 238, 128);
    private static final Color COLOR_DEBUG_REACH = new Color(255, 200, 50, 70);
    private static final Color COLOR_DEBUG_PIVOT = new Color(0, 255, 120, 220);
    private static final Color COLOR_DEBUG_AXIS = new Color(255, 255, 100, 180);

    private static final Color COLOR_TELEGRAPH_FILL = new Color(255, 80, 20);
    private static final Color COLOR_TELEGRAPH_BORDER = new Color(255, 210, 60, 220);
    private static final Color COLOR_CRACK_CORE = new Color(255, 160, 40);
    private static final Color COLOR_CRACK_DARK = new Color(35, 15, 10);
    private static final Color COLOR_SHADOW = new Color(0, 0, 0, 110);
    private static final Color COLOR_CLONE_GOLD = new Color(255, 215, 60);
    private static final Color COLOR_FINAL_RING = new Color(255, 185, 40, 180);

    private static final AlphaComposite GHOST_ALPHA_1 = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.28f);
    private static final AlphaComposite GHOST_ALPHA_2 = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.14f);
    private static final BasicStroke STROKE_TELEGRAPH = new BasicStroke(1.8f);
    private static final BasicStroke STROKE_SHOCKWAVE = new BasicStroke(3.2f);
    private static final BasicStroke STROKE_CRACK_CORE = new BasicStroke(2.0f);
    private static final BasicStroke STROKE_CRACK_OUTER = new BasicStroke(5.0f);
    private static final BasicStroke STROKE_FINAL_WARNING = new BasicStroke(3.5f);
    private static final BasicStroke STROKE_FINAL_SWEEP_TRAIL = new BasicStroke(24.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private final Properties data = loadData();
    private final BufferedImage rawSprite = loadImage(data.getProperty("sprite", "/Weapons/Staff/ruyi_staff.png"));
    private final BufferedImage spinEffect = loadImage(data.getProperty("effect.spin.sprite", "/Weapons/Staff/ruyi_spin.png"));
    private final BufferedImage playerIdleSheet = WeaponResources.loadImage(RuyiStaff.class, "/player/Idle.png", "Player Idle");
    private final BufferedImage goldenCloneSheet;
    private final BufferedImage croppedSprite;

    private final RenderingHints nnHints;

    // Kích thước đo từ alpha (toạ độ pixel game)
    private final double staffHalfLen;
    private final double staffHalfW;
    private final double spriteBaseAngle;
    private final int drawCropW;
    private final int drawCropH;

    // Hitbox tái sử dụng (tránh new trong update/draw)
    private final ObbHitbox currentHitbox = new ObbHitbox(0, 0, 0, 0, 0);
    private final ObbHitbox currentCloneHitbox = new ObbHitbox(0, 0, 0, 0, 0);

    // Danh sách mục tiêu đã trúng trong nửa vòng quay hiện tại
    private final Set<CombatTarget> hitThisHalf = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<CombatTarget> finalSweepHitTargets = Collections.newSetFromMap(new IdentityHashMap<>());

    // Trạng thái đánh thường (Basic Spin)
    private boolean basicAttackHeld;
    private double spinAngle;
    private double spinSpeed;
    private double halfRevAccumulator;
    private double terrainHitTimer;

    // Trạng thái Skill Q (QSlam)
    private enum QPhase { INACTIVE, WINDUP_GROW, SLAM, RECOVERY }
    private QPhase qPhase = QPhase.INACTIVE;
    private double qTimer;
    private double qSlamAngle;
    private double qCurrentAngle;
    private double qCurrentScale = 1.0;
    private double qWindupProgress;

    // Trạng thái Chiêu cuối Ulti (FullUltimate)
    public enum UltPhase {
        INACTIVE,
        SUMMON,          // 1. Triệu hồi 4 phân thân (~0.4s)
        SPIN,            // 2. Cùng quay gậy 3s (~3.0s)
        DASH_AND_Q,      // 3. Lướt vây quanh boss và đập Q lệch nhịp (~0.8s)
        DISAPPEAR,       // 4. Phân thân tan biến (~0.3s)
        FINAL_WINDUP,    // 5a. Bản thể đứng yên, phình 10x, lấy đà (~0.7s)
        FINAL_SWEEP      // 5b. Quét 360 độ quanh tay cầm với sweep check (~0.6s)
    }
    private UltPhase ultPhase = UltPhase.INACTIVE;
    private double ultTimer;
    private CombatTarget ultTarget;
    private double ultTargetX, ultTargetY;
    private double ultFinalAngle;
    private double ultFinalPrevAngle;
    private double ultWhiteFlashTimer;
    private final boolean[] ultStaggerDone = new boolean[5]; // 4 clones + 1 wielder

    // 4 Phân thân (Clones)
    private static final int CLONE_COUNT = 4;
    private final StaffClone[] clones = new StaffClone[CLONE_COUNT];

    // Context hiện tại
    private CombatContext currentCombatContext;

    // Pools hiệu ứng (zero new trong update/draw)
    private static final int MAX_CRACKS = 6;
    private final GroundCrack[] groundCracks = new GroundCrack[MAX_CRACKS];

    private static final int MAX_SHOCKWAVES = 6;
    private final Shockwave[] shockwaves = new Shockwave[MAX_SHOCKWAVES];

    private static final int MAX_KNOCKUPS = 16;
    private final KnockupRecord[] knockups = new KnockupRecord[MAX_KNOCKUPS];

    // 3 Kỹ năng
    private final BasicSpin basic = new BasicSpin();
    private final QSlam qSkill = new QSlam();
    private final FullUltimate ultimate = new FullUltimate();
    private final List<Skill> skills = List.of(basic, qSkill, ultimate);

    private double energy;

    public RuyiStaff() {
        nnHints = new RenderingHints(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        for (int i = 0; i < MAX_CRACKS; i++) groundCracks[i] = new GroundCrack();
        for (int i = 0; i < MAX_SHOCKWAVES; i++) shockwaves[i] = new Shockwave();
        for (int i = 0; i < MAX_KNOCKUPS; i++) knockups[i] = new KnockupRecord();
        for (int i = 0; i < CLONE_COUNT; i++) clones[i] = new StaffClone(i);

        // 1. Quét kênh alpha để đo trục thân gậy và cắt vừa khít (tight bounds)
        BufferedImage cropped = null;
        double measuredHalfLen = 65;
        double measuredHalfW = 6;
        double defaultBaseAngle = Math.PI / 2.0;

        if (rawSprite != null) {
            int w = rawSprite.getWidth();
            int h = rawSprite.getHeight();
            int minX = w, maxX = -1, minY = h, maxY = -1;

            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int alpha = (rawSprite.getRGB(x, y) >>> 24) & 0xFF;
                    if (alpha > 20) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }

            if (maxX >= minX && maxY >= minY) {
                int cropW = maxX - minX + 1;
                int cropH = maxY - minY + 1;
                cropped = rawSprite.getSubimage(minX, minY, cropW, cropH);

                double targetLength = number("staff.length", number("staff.drawHeight", 130));
                measuredHalfLen = targetLength / 2.0;

                double overrideW = number("hitboxWidthOverride", 0);
                if (overrideW > 0) {
                    measuredHalfW = overrideW / 2.0;
                } else {
                    double aspect = (double) Math.min(cropW, cropH) / Math.max(cropW, cropH);
                    measuredHalfW = Math.max(4.0, (targetLength * aspect) / 2.0);
                }

                if (cropW > cropH) {
                    defaultBaseAngle = 0.0;
                } else {
                    defaultBaseAngle = Math.PI / 2.0;
                }
            }
        }

        this.croppedSprite = cropped;
        this.staffHalfLen = measuredHalfLen;
        this.staffHalfW = measuredHalfW;
        this.spriteBaseAngle = number("staff.baseAngle", defaultBaseAngle);

        if (croppedSprite != null) {
            this.drawCropH = (int) Math.round(staffHalfLen * 2.0);
            double aspect = (double) croppedSprite.getWidth() / croppedSprite.getHeight();
            this.drawCropW = Math.max((int) Math.round(staffHalfW * 2.0), (int) Math.round(drawCropH * aspect));
        } else {
            this.drawCropH = (int) Math.round(staffHalfLen * 2.0);
            this.drawCropW = (int) Math.round(staffHalfW * 2.0);
        }

        // Tạo goldenCloneSheet từ playerIdleSheet: giữ nguyên kênh alpha, nhuộm vàng kim lấp lánh
        BufferedImage goldenSheet = null;
        if (playerIdleSheet != null) {
            int iw = playerIdleSheet.getWidth();
            int ih = playerIdleSheet.getHeight();
            goldenSheet = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
            for (int py = 0; py < ih; py++) {
                for (int px = 0; px < iw; px++) {
                    int argb = playerIdleSheet.getRGB(px, py);
                    int a = (argb >>> 24) & 0xFF;
                    if (a > 15) {
                        int r = (argb >>> 16) & 0xFF;
                        int g = (argb >>> 8) & 0xFF;
                        int b = argb & 0xFF;
                        int lum = (r * 299 + g * 587 + b * 114) / 1000;
                        int goldR = Math.min(255, (int) (lum * 1.10 + 45));
                        int goldG = Math.min(255, (int) (lum * 0.92 + 25));
                        int goldB = Math.max(0, (int) (lum * 0.20));
                        goldenSheet.setRGB(px, py, (a << 24) | (goldR << 16) | (goldG << 8) | goldB);
                    }
                }
            }
        }
        this.goldenCloneSheet = goldenSheet;
    }

    private Properties loadData() {
        return WeaponResources.loadProperties(RuyiStaff.class, "/data/weapons/ruyi_staff.properties", "Staff");
    }

    private BufferedImage loadImage(String resource) {
        return WeaponResources.loadImage(RuyiStaff.class, resource, "Staff");
    }

    private double number(String key, double fallback) {
        return WeaponResources.number(data, key, fallback);
    }

    private double aimAngle(Wielder wielder) {
        return Math.atan2(wielder.aimY() - (wielder.y() + 14), wielder.aimX() - (wielder.x() + 14));
    }

    @Override public String name() { return data.getProperty("weapon.name", "Gậy Như Ý"); }
    @Override public List<Skill> skills() { return skills; }
    @Override public double energy() { return energy; }
    @Override public double maxEnergy() { return number("ultimate.energy.max", 100); }
    @Override public void debugFillEnergy() {
        energy = maxEnergy();
        ultPhase = UltPhase.INACTIVE;
    }

    @Override
    public boolean canSwitchWeapon() {
        // Khóa đổi vũ khí suốt thời gian thi triển Ulti
        return ultPhase == UltPhase.INACTIVE;
    }

    @Override
    public void onDamageDealt(double amount) {
        // Nạp năng lượng khi gây sát thương
        if (amount > 0 && energy < maxEnergy()) {
            energy = Math.min(maxEnergy(), energy + scaleEnergyGain(amount * 0.15));
        }
    }

    @Override
    public void setBasicAttackHeld(boolean held) {
        this.basicAttackHeld = held;
    }

    @Override
    public boolean cast(int slot, Wielder wielder) {
        if (slot < 0 || slot >= skills.size()) return false;
        if (ultPhase != UltPhase.INACTIVE) return false;

        if (slot == 0) {
            basicAttackHeld = true;
            return true;
        }

        Skill skill = skills.get(slot);
        if (!skill.ready() || energy < skill.energyCost()) return false;

        if (slot == 1) {
            if (qPhase != QPhase.INACTIVE) return false;
            if (!skill.activate()) return false;
            energy = Math.max(0, energy - skill.energyCost());
            startQ(wielder, currentCombatContext);
            return true;
        }

        if (slot == 2) {
            if (!skill.activate()) return false;
            energy = 0;
            startUltimate(wielder, currentCombatContext);
            return true;
        }

        return false;
    }

    @Override
    public void update(double dt, Wielder wielder, CombatContext context) {
        this.currentCombatContext = context;
        terrainHitTimer = Math.max(0, terrainHitTimer - dt);
        for (Skill skill : skills) skill.update(dt, wielder, context);

        // Nạp năng lượng thụ động
        energy = Math.min(maxEnergy(), energy + scaleEnergyGain(maxEnergy() * number("ultimate.passiveRegenPercentPerSecond", 0.75) * 0.01 * dt));

        // Cập nhật hiệu ứng môi trường & knockup
        updateKnockups(dt);
        updateEnvironmentEffects(dt);

        // Cập nhật Flash trắng nếu có
        if (ultWhiteFlashTimer > 0) {
            ultWhiteFlashTimer = Math.max(0, ultWhiteFlashTimer - dt);
        }

        // Xử lý Chiêu cuối Ulti nếu đang chạy
        if (ultPhase != UltPhase.INACTIVE) {
            updateUltimate(dt, wielder, context);
            return;
        }

        // Nếu Q đang thực hiện, xử lý Q
        if (qPhase != QPhase.INACTIVE) {
            spinSpeed = 0;
            updateQ(dt, wielder, context);
            return;
        }

        // Cập nhật Đánh thường (Basic Spin)
        double maxRps = number("spinRevsPerSecond", 2.7) * skills.get(0).actionSpeedScale();
        double maxSpeed = maxRps * 2.0 * Math.PI;

        if (basicAttackHeld) {
            spinSpeed = Math.min(maxSpeed, spinSpeed + (maxSpeed / 0.12) * dt);
            double moveMultiplier = number("spinMoveSpeedMultiplier", 0.5);
            context.control().setMovementSpeedMultiplier(moveMultiplier, dt + 0.05);
        } else {
            spinSpeed = Math.max(0, spinSpeed - (maxSpeed / 0.20) * dt);
        }

        if (spinSpeed > 0) {
            double deltaAngle = spinSpeed * dt;
            spinAngle += deltaAngle;
            halfRevAccumulator += deltaAngle;

            while (halfRevAccumulator >= Math.PI) {
                halfRevAccumulator -= Math.PI;
                hitThisHalf.clear();
            }

            if (spinSpeed >= maxSpeed * 0.15) {
                checkSpinHit(wielder, context);
            }
        }
    }

    private void checkSpinHit(Wielder wielder, CombatContext context) {
        double cx = wielder.x() + 14;
        double cy = wielder.y() + 14;
        double pivotOffset = number("spinPivotOffset", 0);
        double px = cx + Math.cos(spinAngle) * pivotOffset;
        double py = cy + Math.sin(spinAngle) * pivotOffset;

        currentHitbox.set(px, py, staffHalfLen, staffHalfW, spinAngle);

        double damage = number("spinDamagePerHit", number("attack.damage", 15));
        if (terrainHitTimer <= 0) {
            context.damageTerrain(currentHitbox, damage);
            terrainHitTimer = number("spin.terrainHitInterval", 0.08);
        }
        double energyGain = number("attack.energyGainPercent", 0.03);

        for (CombatTarget candidate : context.targets()) {
            if (candidate == null || !candidate.isAlive() || hitThisHalf.contains(candidate)) {
                continue;
            }
            if (currentHitbox.intersects(candidate.x(), candidate.y(), candidate.radius())) {
                hitThisHalf.add(candidate);
                context.hitGolden(candidate, new DamageInfo(damage, name(), DamageInfo.DamageType.PHYSICAL));
                energy = Math.min(maxEnergy(), energy + scaleEnergyGain(maxEnergy() * energyGain));
                context.burstPalette(candidate.x(), candidate.y(), 4, COLOR_GOLD, COLOR_ORANGE, COLOR_YELLOW);
            }
        }
    }

    // ==========================================
    // LOGIC SKILL Q: CỰ BỔNG GIÁNG MA
    // ==========================================

    private void startQ(Wielder wielder, CombatContext context) {
        basicAttackHeld = false;
        spinSpeed = 0;
        hitThisHalf.clear();

        qSlamAngle = aimAngle(wielder);
        qCurrentAngle = qSlamAngle;
        qPhase = QPhase.WINDUP_GROW;
        qTimer = 0;
        qCurrentScale = 1.0;
        qWindupProgress = 0;

        if (context != null) {
            double windup = number("qWindupTime", 0.3);
            double slam = number("qSlamTime", 0.1);
            context.control().lockMovement(windup + slam + 0.05);
        }
    }

    private void updateQ(double dt, Wielder wielder, CombatContext context) {
        double windupTime = Math.max(0.01, number("qWindupTime", 0.3));
        double slamTime = Math.max(0.01, number("qSlamTime", 0.1));
        double recoveryTime = Math.max(0.01, number("qRecoveryTime", 0.35));
        double targetScale = number("qScale", 3.0);

        switch (qPhase) {
            case WINDUP_GROW -> {
                context.control().lockMovement(dt + 0.05);
                qTimer += dt;
                double t = Math.min(1.0, qTimer / windupTime);
                qWindupProgress = t;
                double ease = 1.0 - (1.0 - t) * (1.0 - t); // ease-out lấy đà ra sau lưng
                qCurrentAngle = qSlamAngle - Math.toRadians(125) * ease;
                qCurrentScale = 1.0 + (targetScale - 1.0) * ease;

                if (t >= 1.0) {
                    qPhase = QPhase.SLAM;
                    qTimer = 0;
                }
            }
            case SLAM -> {
                context.control().lockMovement(dt + 0.05);
                qTimer += dt;
                double t = Math.min(1.0, qTimer / slamTime);
                double ease = t * t; // ease-in tăng tốc đập cực nhanh xuống đất
                qCurrentAngle = (qSlamAngle - Math.toRadians(125)) + Math.toRadians(125) * ease;
                qCurrentScale = targetScale;

                if (t >= 1.0) {
                    qCurrentAngle = qSlamAngle;
                    performQSlamImpact(wielder, context);
                    qPhase = QPhase.RECOVERY;
                    qTimer = 0;
                }
            }
            case RECOVERY -> {
                qTimer += dt;
                double t = Math.min(1.0, qTimer / recoveryTime);
                qCurrentAngle = qSlamAngle;

                // Nửa sau thời gian hồi phục: thu nhỏ gậy từ 3x về 1x
                if (t > 0.4) {
                    double shrinkT = (t - 0.4) / 0.6;
                    qCurrentScale = targetScale - (targetScale - 1.0) * shrinkT;
                } else {
                    qCurrentScale = targetScale;
                }

                if (t >= 1.0) {
                    qPhase = QPhase.INACTIVE;
                    qCurrentScale = 1.0;
                    qSkill.beginCooldown(number("skill.cooldown", 8.0));
                }
            }
            case INACTIVE -> { }
        }
    }

    private void performQSlamImpact(Wielder wielder, CombatContext context) {
        double cx = wielder.x() + 14;
        double cy = wielder.y() + 14;
        double qScale = number("qScale", 3.0);
        double halfLen = staffHalfLen * qScale;
        double halfW = Math.max(staffHalfW * qScale, 18.0);

        double hitCenterX = cx + Math.cos(qSlamAngle) * halfLen * 0.9;
        double hitCenterY = cy + Math.sin(qSlamAngle) * halfLen * 0.9;

        currentHitbox.set(hitCenterX, hitCenterY, halfLen, halfW, qSlamAngle);

        double damage = number("qDamage", 150);
        context.damageTerrain(currentHitbox, damage);
        double ccDuration = number("qCcDuration", 0.8);
        String ccType = data.getProperty("qCcType", "knockup");
        double knockupHeight = number("qKnockupHeight", 60);

        for (CombatTarget target : context.targets()) {
            if (target == null || !target.isAlive()) continue;
            if (currentHitbox.intersects(target.x(), target.y(), target.radius())) {
                context.hitGolden(target, new DamageInfo(damage, name() + " · Cự Bổng Giáng Ma", DamageInfo.DamageType.PHYSICAL));

                if (target.crowdControlImmune()) {
                    target.apply(new StatusEffect(StatusEffect.Type.STUNNED, 0.35, 1));
                } else {
                    if ("knockup".equalsIgnoreCase(ccType)) {
                        target.apply(new StatusEffect(StatusEffect.Type.STUNNED, ccDuration, 1));
                        target.apply(new StatusEffect(StatusEffect.Type.AIRBORNE, ccDuration, 1));
                        addKnockup(target, ccDuration, knockupHeight);
                    } else {
                        target.apply(new StatusEffect(StatusEffect.Type.STUNNED, ccDuration, 1));
                    }
                }
            }
        }

        context.shakeScreen(number("qShakeIntensity", 10.0));
        context.hitStop(number("qHitStop", 0.06));

        for (int i = 1; i <= 4; i++) {
            double burstDist = (halfLen * 1.8) * (i / 4.0);
            double bx = cx + Math.cos(qSlamAngle) * burstDist;
            double by = cy + Math.sin(qSlamAngle) * burstDist;
            context.burstPalette(bx, by, 7, COLOR_GOLD, COLOR_ORANGE, COLOR_YELLOW, Color.WHITE);
        }

        addGroundCrack(cx, cy, qSlamAngle, halfLen * 1.8);
        addShockwave(hitCenterX, hitCenterY, halfLen * 0.85);
    }

    // ==========================================
    // LOGIC CHIÊU CUỐI ULTI: ĐỊNH HẢI THẦN CHÂM
    // ==========================================

    private void startUltimate(Wielder wielder, CombatContext context) {
        basicAttackHeld = false;
        spinSpeed = 0;
        hitThisHalf.clear();
        finalSweepHitTargets.clear();
        qPhase = QPhase.INACTIVE;

        ultPhase = UltPhase.SUMMON;
        ultTimer = 0;

        double cx = wielder.x() + 14;
        double cy = wielder.y() + 14;
        double radius = number("ultCloneRadius", 80.0);

        // Khởi tạo 4 phân thân ở 4 hướng quanh wielder
        for (int i = 0; i < CLONE_COUNT; i++) {
            double angle = (Math.PI * 2.0 / CLONE_COUNT) * i + Math.PI / 4.0;
            clones[i].active = true;
            clones[i].targetOffsetX = Math.cos(angle) * radius;
            clones[i].targetOffsetY = Math.sin(angle) * radius;
            clones[i].x = cx + clones[i].targetOffsetX;
            clones[i].y = cy + clones[i].targetOffsetY;
            clones[i].spinAngle = 0;
            clones[i].alpha = 0;
            clones[i].isSlamming = false;
            clones[i].currentScale = 1.0;
            clones[i].pivotFraction = 0.5;
            clones[i].impactDone = false;
            clones[i].hitSet.clear();
            clones[i].halfRevAcc = 0;

            if (context != null) {
                context.burstPalette(clones[i].x, clones[i].y, 14, COLOR_GOLD, COLOR_YELLOW, Color.WHITE);
            }
        }
    }

    private void updateUltimate(double dt, Wielder wielder, CombatContext context) {
        double cx = wielder.x() + 14;
        double cy = wielder.y() + 14;

        // Cập nhật phân thân vào hàng đợi Y-sort của PlayState
        for (StaffClone clone : clones) {
            if (clone.active && clone.alpha > 0.01f) {
                context.addExtraEntity(clone);
            }
        }

        switch (ultPhase) {
            case SUMMON -> {
                double summonTime = Math.max(0.01, number("ultSummonTime", 0.4));
                ultTimer += dt;
                float progress = (float) Math.min(1.0, ultTimer / summonTime);

                for (StaffClone clone : clones) {
                    clone.alpha = progress * 0.70f;
                }

                if (ultTimer >= summonTime) {
                    ultPhase = UltPhase.SPIN;
                    ultTimer = 0;
                    double maxRps = number("spinRevsPerSecond", 2.7);
                    spinSpeed = maxRps * 2.0 * Math.PI;
                }
            }

            case SPIN -> {
                double spinDuration = Math.max(0.01, number("ultSpinTime", 3.0));
                ultTimer += dt;

                // Người chơi di chuyển tự do (ultSpinMoveSpeedMultiplier = 1.0)
                double speedMult = number("ultSpinMoveSpeedMultiplier", 1.0);
                context.control().setMovementSpeedMultiplier(speedMult, dt + 0.05);

                // Bản thể tự quay gậy
                double maxRps = number("spinRevsPerSecond", 2.7);
                spinSpeed = maxRps * 2.0 * Math.PI;
                double deltaAngle = spinSpeed * dt;
                spinAngle += deltaAngle;
                halfRevAccumulator += deltaAngle;
                while (halfRevAccumulator >= Math.PI) {
                    halfRevAccumulator -= Math.PI;
                    hitThisHalf.clear();
                }
                checkSpinHit(wielder, context);

                // Cả 4 phân thân bám theo người chơi và cùng quay gậy
                double cloneDamageRatio = number("ultCloneDamageRatio", 0.7);
                double cloneDamage = number("spinDamagePerHit", 15) * cloneDamageRatio;

                for (StaffClone clone : clones) {
                    if (!clone.active) continue;
                    // Bám trễ nhẹ theo bản thể
                    double destX = cx + clone.targetOffsetX;
                    double destY = cy + clone.targetOffsetY;
                    clone.x += (destX - clone.x) * (1.0 - Math.exp(-12.0 * dt));
                    clone.y += (destY - clone.y) * (1.0 - Math.exp(-12.0 * dt));

                    // Quay gậy
                    clone.spinAngle += deltaAngle;
                    clone.halfRevAcc += deltaAngle;
                    while (clone.halfRevAcc >= Math.PI) {
                        clone.halfRevAcc -= Math.PI;
                        clone.hitSet.clear();
                    }

                    // Gây sát thương quay quanh phân thân
                    currentCloneHitbox.set(clone.x, clone.y, staffHalfLen, staffHalfW, clone.spinAngle);
                    for (CombatTarget candidate : context.targets()) {
                        if (candidate == null || !candidate.isAlive() || clone.hitSet.contains(candidate)) continue;
                        if (currentCloneHitbox.intersects(candidate.x(), candidate.y(), candidate.radius())) {
                            clone.hitSet.add(candidate);
                            context.hitGolden(candidate, new DamageInfo(cloneDamage, name() + " · Phân Thân", DamageInfo.DamageType.PHYSICAL));
                            context.burstPalette(candidate.x(), candidate.y(), 3, COLOR_GOLD, COLOR_YELLOW);
                        }
                    }
                }

                if (ultTimer >= spinDuration) {
                    beginUltPhase3(wielder, context);
                }
            }

            case DASH_AND_Q -> {
                if (number("ultLockMovementPhase3", 1.0) > 0.5) context.control().lockMovement(dt + 0.05);
                if (number("ultInvulnerablePhase3", 1.0) > 0.5) context.control().grantInvulnerability(dt + 0.05);

                ultTimer += dt;
                updateUltPhase3(dt, wielder, context);

                if (ultTimer >= 0.85) {
                    ultPhase = UltPhase.DISAPPEAR;
                    ultTimer = 0;
                }
            }

            case DISAPPEAR -> {
                if (number("ultLockMovementPhase3", 1.0) > 0.5) context.control().lockMovement(dt + 0.05);
                if (number("ultInvulnerablePhase3", 1.0) > 0.5) context.control().grantInvulnerability(dt + 0.05);

                double disTime = Math.max(0.01, number("ultDisappearTime", 0.3));
                double targetScale = number("qScale", 3.0);
                ultTimer += dt;
                float fade = (float) Math.max(0.0, 1.0 - ultTimer / disTime);

                // Thu nhỏ gậy bản thể dần về 1.0
                qCurrentScale = 1.0 + (targetScale - 1.0) * fade;

                for (StaffClone clone : clones) {
                    clone.alpha = fade * 0.70f;
                    clone.currentScale = 1.0 + (targetScale - 1.0) * fade;
                }

                if (ultTimer >= disTime) {
                    for (StaffClone clone : clones) {
                        if (clone.active) {
                            context.burstPalette(clone.x, clone.y, 8, COLOR_GOLD, COLOR_ORANGE, COLOR_YELLOW);
                            clone.active = false;
                        }
                    }
                    ultPhase = UltPhase.FINAL_WINDUP;
                    ultTimer = 0;
                    context.control().setCameraZoom(.9, .5);
                }
            }

            case FINAL_WINDUP -> {
                if (number("ultLockMovementPhase5", 1.0) > 0.5) context.control().lockMovement(dt + 0.05);
                if (number("ultInvulnerablePhase5", 1.0) > 0.5) context.control().grantInvulnerability(dt + 0.05);

                double windup = Math.max(0.01, number("ultFinalWindupTime", 0.7));
                ultTimer += dt;
                double t = Math.min(1.0, ultTimer / windup);
                double ease = 1.0 - (1.0 - t) * (1.0 - t);

                double finalScale = number("ultFinalScale", 10.0);
                qCurrentScale = 1.0 + (finalScale - 1.0) * ease;
                double baseAim = aimAngle(wielder);
                ultFinalAngle = baseAim - Math.toRadians(140) * ease;
                qCurrentAngle = ultFinalAngle;

                if (ultTimer >= windup) {
                    ultPhase = UltPhase.FINAL_SWEEP;
                    ultTimer = 0;
                    ultFinalPrevAngle = ultFinalAngle;
                    ultWhiteFlashTimer = 0.08;
                    finalSweepHitTargets.clear();
                }
            }

            case FINAL_SWEEP -> {
                if (number("ultLockMovementPhase5", 1.0) > 0.5) context.control().lockMovement(dt + 0.05);
                if (number("ultInvulnerablePhase5", 1.0) > 0.5) context.control().grantInvulnerability(dt + 0.05);

                double sweepTime = Math.max(0.01, number("ultFinalSweepTime", 0.6));
                ultTimer += dt;
                double t = Math.min(1.0, ultTimer / sweepTime);

                // Easing S-curve: bắt đầu chậm, tăng tốc quét mạnh, thu về cuối
                double sweepProgress = 3.0 * t * t - 2.0 * t * t * t;
                double sweepDegrees = number("ultFinalSweepDegrees", 360.0);
                double currentSweepAngle = (aimAngle(wielder) - Math.toRadians(140)) + Math.toRadians(sweepDegrees) * sweepProgress;

                qCurrentAngle = currentSweepAngle;
                qCurrentScale = number("ultFinalScale", 10.0);

                // KIỂM TRA VA CHẠM QUÉT (SWEEP CHECK): chia nhỏ từng bước 4 độ để không bỏ sót mục tiêu
                performFinalSweepCheck(cx, cy, ultFinalPrevAngle, currentSweepAngle, context);
                ultFinalPrevAngle = currentSweepAngle;

                // Rung màn hình tăng dần tới đỉnh
                double shake = number("ultFinalShake", 18.0) * Math.sin(t * Math.PI);
                context.shakeScreen(shake);

                if (ultTimer >= sweepTime) {
                    endUltimate(context);
                }
            }

            case INACTIVE -> { }
        }
    }

    private void beginUltPhase3(Wielder wielder, CombatContext context) {
        ultPhase = UltPhase.DASH_AND_Q;
        ultTimer = 0;
        spinSpeed = 0;
        for (int i = 0; i < 5; i++) ultStaggerDone[i] = false;

        // Chốt mục tiêu: ưu tiên Boss -> mục tiêu gần nhất -> điểm ngắm chuột
        CombatTarget chosen = null;
        for (CombatTarget candidate : context.targets()) {
            if (candidate != null && candidate.isAlive() && candidate.crowdControlImmune()) {
                chosen = candidate;
                break;
            }
        }
        if (chosen == null) {
            double bestDist = Double.MAX_VALUE;
            double cursorX = wielder.aimX();
            double cursorY = wielder.aimY();
            for (CombatTarget candidate : context.targets()) {
                if (candidate != null && candidate.isAlive()) {
                    double dist = Math.hypot(candidate.x() - cursorX, candidate.y() - cursorY);
                    if (dist < bestDist) {
                        bestDist = dist;
                        chosen = candidate;
                    }
                }
            }
        }

        this.ultTarget = chosen;
        if (chosen != null) {
            this.ultTargetX = chosen.x();
            this.ultTargetY = chosen.y();
        } else {
            this.ultTargetX = wielder.aimX();
            this.ultTargetY = wielder.aimY();
        }

        // Thiết lập vị trí đích bao vây cho 4 phân thân (bán kính 55px quanh mục tiêu)
        double surroundRadius = 55.0;
        for (int i = 0; i < CLONE_COUNT; i++) {
            double angle = (Math.PI * 2.0 / CLONE_COUNT) * i + Math.PI / 4.0;
            clones[i].targetSurroundX = ultTargetX + Math.cos(angle) * surroundRadius;
            clones[i].targetSurroundY = ultTargetY + Math.sin(angle) * surroundRadius;
            clones[i].baseSlamAngle = Math.atan2(ultTargetY - clones[i].targetSurroundY, ultTargetX - clones[i].targetSurroundX);
            clones[i].isSlamming = true;
            clones[i].currentAngle = clones[i].baseSlamAngle;
            clones[i].currentScale = 1.0;
            clones[i].pivotFraction = 0.5;
            clones[i].impactDone = false;
        }

        qSlamAngle = Math.atan2(ultTargetY - (wielder.y() + 14), ultTargetX - (wielder.x() + 14));
        qCurrentAngle = qSlamAngle;
        qCurrentScale = 1.0;
    }

    private void updateUltPhase3(double dt, Wielder wielder, CombatContext context) {
        // Phân thân lướt nhanh đến vị trí bao vây
        for (StaffClone clone : clones) {
            if (!clone.active) continue;
            clone.x += (clone.targetSurroundX - clone.x) * Math.min(1.0, 20.0 * dt);
            clone.y += (clone.targetSurroundY - clone.y) * Math.min(1.0, 20.0 * dt);
        }

        double staggerSec = number("ultPhase3StaggerMs", 50.0) * 0.001; // 0.05s
        double baseStartTime = 0.10;
        double windupDuration = 0.20;
        double slamDuration = 0.08;
        double targetScale = number("qScale", 3.0);

        // 1. Cập nhật animation và va chạm đập Q cho 4 phân thân (lệch nhau 50ms)
        for (int i = 0; i < CLONE_COUNT; i++) {
            StaffClone clone = clones[i];
            if (!clone.active) continue;

            double startTime = baseStartTime + i * staggerSec;
            double elapsed = ultTimer - startTime;

            if (elapsed < 0) {
                // Chưa đến lượt: gậy 1x chĩa về hướng boss
                clone.currentScale = 1.0;
                clone.currentAngle = clone.baseSlamAngle;
                clone.pivotFraction = 0.5;
            } else if (elapsed < windupDuration) {
                // Windup & Grow: phình to từ 1x -> 3x, vung ra sau lưng lấy đà 125 độ
                double t = elapsed / windupDuration;
                double ease = 1.0 - (1.0 - t) * (1.0 - t);
                clone.currentScale = 1.0 + (targetScale - 1.0) * ease;
                clone.currentAngle = clone.baseSlamAngle - Math.toRadians(125) * ease;
                clone.pivotFraction = 0.5 - (0.5 - 0.12) * ease;
            } else if (elapsed < windupDuration + slamDuration) {
                // Slam: đập cực nhanh xuống đất về phía mục tiêu
                double t = (elapsed - windupDuration) / slamDuration;
                double ease = t * t;
                clone.currentScale = targetScale;
                clone.currentAngle = (clone.baseSlamAngle - Math.toRadians(125)) + Math.toRadians(125) * ease;
                clone.pivotFraction = 0.12;
            } else {
                // Impact & Hold
                clone.currentScale = targetScale;
                clone.currentAngle = clone.baseSlamAngle;
                clone.pivotFraction = 0.12;

                if (!clone.impactDone) {
                    clone.impactDone = true;
                    ultStaggerDone[i] = true;
                    performCloneQSlam(clone, context);
                }
            }
        }

        // 2. Cập nhật animation và va chạm đập Q cho Bản thể (Striker thứ 5, i = 4)
        double wielderStartTime = baseStartTime + CLONE_COUNT * staggerSec;
        double wielderElapsed = ultTimer - wielderStartTime;

        if (wielderElapsed < 0) {
            qCurrentScale = 1.0;
            qCurrentAngle = qSlamAngle;
        } else if (wielderElapsed < windupDuration) {
            double t = wielderElapsed / windupDuration;
            double ease = 1.0 - (1.0 - t) * (1.0 - t);
            qCurrentScale = 1.0 + (targetScale - 1.0) * ease;
            qCurrentAngle = qSlamAngle - Math.toRadians(125) * ease;
        } else if (wielderElapsed < windupDuration + slamDuration) {
            double t = (wielderElapsed - windupDuration) / slamDuration;
            double ease = t * t;
            qCurrentScale = targetScale;
            qCurrentAngle = (qSlamAngle - Math.toRadians(125)) + Math.toRadians(125) * ease;
        } else {
            qCurrentScale = targetScale;
            qCurrentAngle = qSlamAngle;

            if (!ultStaggerDone[4]) {
                ultStaggerDone[4] = true;
                performQSlamImpact(wielder, context);
            }
        }
    }

    private void performCloneQSlam(StaffClone clone, CombatContext context) {
        double qScale = number("qScale", 3.0);
        double halfLen = staffHalfLen * qScale;
        double halfW = Math.max(staffHalfW * qScale, 18.0);
        double hitCenterX = clone.x + Math.cos(clone.baseSlamAngle) * halfLen * 0.9;
        double hitCenterY = clone.y + Math.sin(clone.baseSlamAngle) * halfLen * 0.9;

        currentCloneHitbox.set(hitCenterX, hitCenterY, halfLen, halfW, clone.baseSlamAngle);

        double qDamage = number("qDamage", 150);
        double damage = qDamage * number("ultQDamageRatio", 0.6);
        double ccDuration = number("qCcDuration", 0.8);

        for (CombatTarget target : context.targets()) {
            if (target == null || !target.isAlive()) continue;
            if (currentCloneHitbox.intersects(target.x(), target.y(), target.radius())) {
                context.hitGolden(target, new DamageInfo(damage, name() + " · Phân Thân Trảm", DamageInfo.DamageType.PHYSICAL));
                if (target.crowdControlImmune()) {
                    target.apply(new StatusEffect(StatusEffect.Type.STUNNED, 0.35, 1));
                } else {
                    target.apply(new StatusEffect(StatusEffect.Type.STUNNED, ccDuration, 1));
                    target.apply(new StatusEffect(StatusEffect.Type.AIRBORNE, ccDuration, 1));
                    addKnockup(target, ccDuration, number("qKnockupHeight", 60));
                }
            }
        }

        context.shakeScreen(5.0);
        context.burstPalette(hitCenterX, hitCenterY, 8, COLOR_GOLD, COLOR_YELLOW, Color.WHITE);
        addGroundCrack(clone.x, clone.y, clone.baseSlamAngle, halfLen * 1.5);
    }

    private void performFinalSweepCheck(double cx, double cy, double prevAngle, double currAngle, CombatContext context) {
        double qScale = number("ultFinalScale", 10.0);
        double totalLen = staffHalfLen * 2.0 * qScale;
        double halfLen = totalLen / 2.0;
        double halfW = Math.max(staffHalfW * qScale, 45.0);
        double damage = number("ultFinalDamage", 700.0);

        double angleDelta = currAngle - prevAngle;
        double stepDeg = Math.toRadians(4.0);
        int steps = Math.max(1, (int) Math.ceil(Math.abs(angleDelta) / stepDeg));
        double stepDelta = angleDelta / steps;

        for (int s = 1; s <= steps; s++) {
            double angle = prevAngle + stepDelta * s;
            double hitCenterX = cx + Math.cos(angle) * halfLen;
            double hitCenterY = cy + Math.sin(angle) * halfLen;

            currentHitbox.set(hitCenterX, hitCenterY, halfLen, halfW, angle);

            for (CombatTarget target : context.targets()) {
                if (target == null || !target.isAlive() || finalSweepHitTargets.contains(target)) continue;
                if (currentHitbox.intersects(target.x(), target.y(), target.radius())) {
                    finalSweepHitTargets.add(target);
                    context.hitGolden(target, new DamageInfo(damage, name() + " · Định Hải Thần Châm", DamageInfo.DamageType.MAGIC));
                    context.burstPalette(target.x(), target.y(), 16, COLOR_GOLD, COLOR_ORANGE, COLOR_YELLOW, Color.WHITE);
                }
            }
        }
    }

    private void endUltimate(CombatContext context) {
        ultPhase = UltPhase.INACTIVE;
        qCurrentScale = 1.0;
        context.control().unlockMovement();
        context.control().clearInvulnerability();
        context.control().setCameraZoom(1, .35);
        ultimate.beginCooldown(number("ultimate.cooldown", 15.0));
    }

    // ==========================================
    // QUẢN LÝ HIỆU ỨNG HẤT TUNG & MẶT ĐẤT
    // ==========================================

    private void addKnockup(CombatTarget target, double duration, double height) {
        if (!(target instanceof Monster m)) return;
        for (KnockupRecord kr : knockups) {
            if (!kr.active) {
                kr.active = true;
                kr.target = target;
                kr.monster = m;
                kr.elapsed = 0;
                kr.duration = duration;
                kr.maxHeight = height;
                kr.baseY = m.getY();
                return;
            }
        }
    }

    private void updateKnockups(double dt) {
        for (KnockupRecord kr : knockups) {
            if (!kr.active) continue;
            kr.elapsed += dt;

            if (!kr.target.isAlive() || kr.elapsed >= kr.duration) {
                kr.monster.setY(kr.baseY);
                kr.active = false;
                kr.target = null;
                kr.monster = null;
            } else {
                double t = kr.elapsed / kr.duration;
                double h = 4.0 * kr.maxHeight * t * (1.0 - t);
                kr.monster.setY(kr.baseY - (int) Math.round(h));
            }
        }
    }

    private void addGroundCrack(double x, double y, double angle, double length) {
        for (GroundCrack gc : groundCracks) {
            if (!gc.active) {
                gc.active = true;
                gc.x = x;
                gc.y = y;
                gc.angle = angle;
                gc.length = length;
                gc.life = 1.2;
                gc.maxLife = 1.2;
                return;
            }
        }
    }

    private void addShockwave(double x, double y, double maxRadius) {
        for (Shockwave sw : shockwaves) {
            if (!sw.active) {
                sw.active = true;
                sw.x = x;
                sw.y = y;
                sw.maxRadius = maxRadius;
                sw.life = 0.35;
                sw.maxLife = 0.35;
                return;
            }
        }
    }

    private void updateEnvironmentEffects(double dt) {
        for (GroundCrack gc : groundCracks) {
            if (gc.active) {
                gc.life -= dt;
                if (gc.life <= 0) gc.active = false;
            }
        }
        for (Shockwave sw : shockwaves) {
            if (sw.active) {
                sw.life -= dt;
                if (sw.life <= 0) sw.active = false;
            }
        }
    }

    // ==========================================
    // VẼ HIỆU ỨNG VÀ GẬY
    // ==========================================

    @Override
    public void drawUnder(Graphics2D g, Wielder wielder, CombatContext context) {
        double cx = wielder.x() + 14;
        double cy = wielder.y() + 14;

        // 1. Telegraph cảnh báo vòng tròn khổng lồ của Ulti phát cuối (Phase 5)
        if (ultPhase == UltPhase.FINAL_WINDUP) {
            double finalScale = number("ultFinalScale", 10.0);
            double totalRadius = staffHalfLen * 2.0 * finalScale;
            double windup = Math.max(0.01, number("ultFinalWindupTime", 0.7));
            float progress = (float) Math.min(1.0, ultTimer / windup);

            Composite oldComp = g.getComposite();
            try {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, progress * 0.25f));
                g.setColor(COLOR_TELEGRAPH_FILL);
                g.fillOval((int) Math.round(cx - totalRadius), (int) Math.round(cy - totalRadius),
                        (int) Math.round(totalRadius * 2.0), (int) Math.round(totalRadius * 2.0));

                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
                g.setColor(COLOR_FINAL_RING);
                g.setStroke(STROKE_FINAL_WARNING);
                g.drawOval((int) Math.round(cx - totalRadius), (int) Math.round(cy - totalRadius),
                        (int) Math.round(totalRadius * 2.0), (int) Math.round(totalRadius * 2.0));
            } finally {
                g.setComposite(oldComp);
            }
        }

        // 2. Bóng gậy khổng lồ xoay trên mặt đất trong cú quét cuối (GROUND_FX)
        if (ultPhase == UltPhase.FINAL_SWEEP) {
            double finalScale = number("ultFinalScale", 10.0);
            double halfLen = staffHalfLen * finalScale;
            double halfW = Math.max(staffHalfW * finalScale, 45.0);
            double shadowCenterX = cx + Math.cos(qCurrentAngle) * halfLen;
            double shadowCenterY = cy + Math.sin(qCurrentAngle) * halfLen + 18.0;

            AffineTransform old = g.getTransform();
            Composite oldComp = g.getComposite();
            try {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.40f));
                g.translate(shadowCenterX, shadowCenterY);
                g.rotate(qCurrentAngle);
                g.setColor(Color.BLACK);
                g.fillRect((int) -halfLen, (int) -halfW, (int) (halfLen * 2.0), (int) (halfW * 2.0));
            } finally {
                g.setTransform(old);
                g.setComposite(oldComp);
            }
        }

        // 3. Telegraph chữ nhật của Q (vẽ đúng kích thước hitbox tương lai)
        if (qPhase == QPhase.WINDUP_GROW) {
            double targetScale = number("qScale", 3.0);
            double halfLen = staffHalfLen * targetScale;
            double halfW = Math.max(staffHalfW * targetScale, 18.0);
            double totalLen = halfLen * 1.8;

            AffineTransform old = g.getTransform();
            Composite oldComp = g.getComposite();
            try {
                g.translate(cx, cy);
                g.rotate(qSlamAngle);

                float fillAlpha = (float) (0.15 + 0.35 * qWindupProgress);
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, fillAlpha));
                g.setColor(COLOR_TELEGRAPH_FILL);
                g.fillRect(0, (int) Math.round(-halfW), (int) Math.round(totalLen), (int) Math.round(halfW * 2.0));

                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
                g.setColor(COLOR_TELEGRAPH_BORDER);
                g.setStroke(STROKE_TELEGRAPH);
                g.drawRect(0, (int) Math.round(-halfW), (int) Math.round(totalLen), (int) Math.round(halfW * 2.0));

                int fillBarLen = (int) Math.round(totalLen * qWindupProgress);
                g.setColor(COLOR_YELLOW);
                g.fillRect(0, (int) Math.round(-halfW), fillBarLen, (int) Math.round(halfW * 2.0));
            } finally {
                g.setTransform(old);
                g.setComposite(oldComp);
            }
        }

        // 3b. Telegraph cảnh báo hướng đập Q của 4 phân thân & bản thể trong Phase 3 Ulti
        if (ultPhase == UltPhase.DASH_AND_Q) {
            double targetScale = number("qScale", 3.0);
            double halfLen = staffHalfLen * targetScale;
            double halfW = Math.max(staffHalfW * targetScale, 18.0);
            double totalLen = halfLen * 1.8;

            for (StaffClone clone : clones) {
                if (!clone.active || !clone.isSlamming || clone.impactDone) continue;
                AffineTransform old = g.getTransform();
                Composite oldComp = g.getComposite();
                try {
                    g.translate(clone.x, clone.y);
                    g.rotate(clone.baseSlamAngle);

                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.28f));
                    g.setColor(COLOR_TELEGRAPH_FILL);
                    g.fillRect(0, (int) Math.round(-halfW), (int) Math.round(totalLen), (int) Math.round(halfW * 2.0));

                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
                    g.setColor(COLOR_TELEGRAPH_BORDER);
                    g.setStroke(STROKE_TELEGRAPH);
                    g.drawRect(0, (int) Math.round(-halfW), (int) Math.round(totalLen), (int) Math.round(halfW * 2.0));
                } finally {
                    g.setTransform(old);
                    g.setComposite(oldComp);
                }
            }

            if (!ultStaggerDone[4]) {
                AffineTransform old = g.getTransform();
                Composite oldComp = g.getComposite();
                try {
                    g.translate(cx, cy);
                    g.rotate(qSlamAngle);

                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.28f));
                    g.setColor(COLOR_TELEGRAPH_FILL);
                    g.fillRect(0, (int) Math.round(-halfW), (int) Math.round(totalLen), (int) Math.round(halfW * 2.0));

                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
                    g.setColor(COLOR_TELEGRAPH_BORDER);
                    g.setStroke(STROKE_TELEGRAPH);
                    g.drawRect(0, (int) Math.round(-halfW), (int) Math.round(totalLen), (int) Math.round(halfW * 2.0));
                } finally {
                    g.setTransform(old);
                    g.setComposite(oldComp);
                }
            }
        }

        // 4. Vết nứt đất (GROUND_FX)
        for (GroundCrack gc : groundCracks) {
            if (!gc.active) continue;
            float fade = (float) Math.max(0.0, gc.life / gc.maxLife);
            AffineTransform old = g.getTransform();
            Composite oldComp = g.getComposite();
            try {
                g.translate(gc.x, gc.y);
                g.rotate(gc.angle);
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, fade * 0.9f));

                g.setColor(COLOR_CRACK_DARK);
                g.setStroke(STROKE_CRACK_OUTER);
                g.drawLine(0, 0, (int) Math.round(gc.length), 0);
                g.drawLine((int) Math.round(gc.length * 0.3), 0, (int) Math.round(gc.length * 0.45), -14);
                g.drawLine((int) Math.round(gc.length * 0.6), 0, (int) Math.round(gc.length * 0.75), 16);

                g.setColor(COLOR_CRACK_CORE);
                g.setStroke(STROKE_CRACK_CORE);
                g.drawLine(0, 0, (int) Math.round(gc.length), 0);
            } finally {
                g.setTransform(old);
                g.setComposite(oldComp);
            }
        }

        // 5. Sóng xung kích hình vòng (GROUND_FX / AIR_FX)
        for (Shockwave sw : shockwaves) {
            if (!sw.active) continue;
            double progress = 1.0 - (sw.life / sw.maxLife);
            double currentR = sw.maxRadius * progress;
            float alpha = (float) ((1.0 - progress) * 0.85);

            Composite oldComp = g.getComposite();
            try {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
                g.setColor(COLOR_YELLOW);
                g.setStroke(STROKE_SHOCKWAVE);
                g.drawOval((int) Math.round(sw.x - currentR), (int) Math.round(sw.y - currentR),
                        (int) Math.round(currentR * 2.0), (int) Math.round(currentR * 2.0));
            } finally {
                g.setComposite(oldComp);
            }
        }

        // 6. Bóng của quái vật bị hất tung dưới đất
        for (KnockupRecord kr : knockups) {
            if (!kr.active || kr.target == null) continue;
            double t = kr.elapsed / kr.duration;
            double h = 4.0 * kr.maxHeight * t * (1.0 - t);
            if (h <= 0) continue;

            int shadowW = (int) Math.max(12.0, kr.target.radius() * 1.8 * (1.0 - (h / (kr.maxHeight * 2.5))));
            int shadowH = Math.max(6, shadowW / 2);
            int sx = (int) Math.round(kr.target.x() - shadowW / 2.0);
            int sy = kr.baseY + 28 - shadowH / 2;

            Composite oldComp = g.getComposite();
            try {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
                g.setColor(COLOR_SHADOW);
                g.fillOval(sx, sy, shadowW, shadowH);
            } finally {
                g.setComposite(oldComp);
            }
        }
    }

    @Override
    public void drawTop(Graphics2D g, Wielder wielder, CombatContext context) {
        // Nháy trắng toàn màn hình lúc bắt đầu quét phát cuối Ulti
        if (ultWhiteFlashTimer > 0) {
            float alpha = (float) Math.min(1.0, ultWhiteFlashTimer / 0.08);
            Composite oldComp = g.getComposite();
            try {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha * 0.85f));
                g.setColor(Color.WHITE);
                g.fillRect((int) context.cameraX(), (int) context.cameraY(), 960, 540);
            } finally {
                g.setComposite(oldComp);
            }
        }
    }

    @Override
    public void draw(Graphics2D g, Wielder wielder, CombatContext context) {
        double cx = wielder.x() + 14;
        double cy = wielder.y() + 14;

        // Nếu Ulti phát cuối (Phase 5) đang chạy
        if (ultPhase == UltPhase.FINAL_WINDUP || ultPhase == UltPhase.FINAL_SWEEP) {
            // Vệt cung khổng lồ bám đầu gậy (AIR_FX)
            if (ultPhase == UltPhase.FINAL_SWEEP) {
                drawGiantSweepTrail(g, cx, cy);
            }
            drawStaffDirect(g, cx, cy, qCurrentAngle, qCurrentScale, 0.06);
            if (context.drawHitboxes()) {
                drawDebugFinal(g, cx, cy);
            }
            return;
        }

        // Nếu Ulti Phase 3 (DASH_AND_Q) hoặc Phase 4 (DISAPPEAR) đang chạy: bản thể đập Q cùng các phân thân
        if (ultPhase == UltPhase.DASH_AND_Q || ultPhase == UltPhase.DISAPPEAR) {
            drawStaffDirect(g, cx, cy, qCurrentAngle, qCurrentScale, 0.12);
            if (context.drawHitboxes()) {
                drawDebugQ(g, cx, cy);
            }
            return;
        }

        // Nếu Q đang chạy: vẽ Q slam
        if (qPhase != QPhase.INACTIVE) {
            drawQSlamStaff(g, cx, cy);
            if (context.drawHitboxes()) {
                drawDebugQ(g, cx, cy);
            }
            return;
        }

        // Nếu không thì vẽ Đánh thường (Basic Spin)
        double pivotOffset = number("spinPivotOffset", 0);
        double px = cx + Math.cos(spinAngle) * pivotOffset;
        double py = cy + Math.sin(spinAngle) * pivotOffset;

        double maxRps = number("spinRevsPerSecond", 2.7);
        double maxSpeed = Math.max(0.001, maxRps * 2.0 * Math.PI);
        double spinRatio = Math.min(1.0, spinSpeed / maxSpeed);

        if (spinEffect != null && spinRatio > 0.05) {
            drawSpinSprite(g, px, py, staffHalfLen * 2.0 * number("effect.spin.sizeMultiplier", 1.2),
                    spinAngle, (float) (spinRatio * 0.75));
        }

        int angleSteps = (int) Math.max(8, number("attack.angleSteps", 24));
        double step = (2.0 * Math.PI) / angleSteps;
        double currentAngle = (spinSpeed > 0) ? spinAngle : aimAngle(wielder);
        double quantizedAngle = Math.round(currentAngle / step) * step;

        if (spinRatio > 0.25) {
            drawStaffGhost(g, px, py, quantizedAngle - step, GHOST_ALPHA_1, 1.0, 0.5);
            drawStaffGhost(g, px, py, quantizedAngle - step * 2, GHOST_ALPHA_2, 1.0, 0.5);
        }

        drawStaffDirect(g, px, py, currentAngle, 1.0, 0.5);

        if (context.drawHitboxes()) {
            drawDebugBasic(g, px, py, currentAngle);
        }
    }

    private void drawGiantSweepTrail(Graphics2D g, double cx, double cy) {
        double finalScale = number("ultFinalScale", 10.0);
        double radius = staffHalfLen * 2.0 * finalScale;
        Composite oldComp = g.getComposite();
        try {
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
            g.setColor(COLOR_GOLD);
            g.setStroke(STROKE_FINAL_SWEEP_TRAIL);
            double arcDeg = Math.toDegrees(ultFinalAngle - ultFinalPrevAngle);
            g.draw(new Arc2D.Double(cx - radius, cy - radius, radius * 2.0, radius * 2.0,
                    -Math.toDegrees(qCurrentAngle), 45.0, Arc2D.OPEN));
        } finally {
            g.setComposite(oldComp);
        }
    }

    private void drawQSlamStaff(Graphics2D g, double cx, double cy) {
        drawStaffDirect(g, cx, cy, qCurrentAngle, qCurrentScale, 0.12);
    }

    private void drawStaffGhost(Graphics2D g, double x, double y, double angle, AlphaComposite composite,
                                double scale, double pivotFraction) {
        Composite old = g.getComposite();
        try {
            g.setComposite(composite);
            drawStaffDirect(g, x, y, angle, scale, pivotFraction);
        } finally {
            g.setComposite(old);
        }
    }

    private void drawStaffDirect(Graphics2D g, double x, double y, double angle, double scale, double pivotFraction) {
        AffineTransform old = g.getTransform();
        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHints(nnHints);
            g.translate(x, y);
            g.rotate(angle - spriteBaseAngle);

            int drawH = (int) Math.round(drawCropH * scale);
            int drawW = (int) Math.round(drawCropW * scale);
            int pivotOffsetY = (int) Math.round(-drawH * pivotFraction);

            if (croppedSprite != null) {
                g.drawImage(croppedSprite, -drawW / 2, pivotOffsetY, drawW, drawH, null);
            } else {
                g.setColor(new Color(160, 24, 24));
                g.fillRect(-drawW / 2, pivotOffsetY, drawW, drawH);
                g.setColor(new Color(235, 195, 45));
                g.fillRect(-drawW / 2 - 1, pivotOffsetY, drawW + 2, Math.max(6, drawH / 8));
                g.fillRect(-drawW / 2 - 1, pivotOffsetY + drawH - Math.max(6, drawH / 8), drawW + 2, Math.max(6, drawH / 8));
            }
        } finally {
            g.setTransform(old);
            g.setRenderingHints(oldHints);
        }
    }

    private void drawSpinSprite(Graphics2D g, double x, double y, double diameter, double rotation, float alpha) {
        AffineTransform old = g.getTransform();
        Composite oldComp = g.getComposite();
        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHints(nnHints);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.01f, Math.min(1.0f, alpha))));
            g.translate(x, y);
            g.rotate(rotation);
            int size = (int) Math.round(diameter);
            g.drawImage(spinEffect, -size / 2, -size / 2, size, size, null);
        } finally {
            g.setTransform(old);
            g.setComposite(oldComp);
            g.setRenderingHints(oldHints);
        }
    }

    private void drawClone(Graphics2D g, StaffClone clone) {
        int drawSize = 64;
        int dx = (int) Math.round(clone.x - drawSize / 2.0);
        int dy = (int) Math.round(clone.y - drawSize / 2.0);

        Composite oldComp = g.getComposite();
        try {
            // Bóng mờ vàng nhẹ dưới chân phân thân
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, clone.alpha * 0.40f));
            g.setColor(COLOR_GOLD);
            g.fillOval(dx + 16, dy + drawSize - 12, 32, 10);

            // Sprite phân thân nhuộm vàng hoàng kim
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, clone.alpha));

            if (goldenCloneSheet != null) {
                int col = (clone.cloneIndex % 4);
                int row = 0;
                int sx = col * 32, sy = row * 32;
                g.drawImage(goldenCloneSheet, dx, dy, dx + drawSize, dy + drawSize,
                        sx, sy, sx + 32, sy + 32, null);
            } else if (playerIdleSheet != null) {
                int col = (clone.cloneIndex % 4);
                int row = 0;
                int sx = col * 32, sy = row * 32;
                g.drawImage(playerIdleSheet, dx, dy, dx + drawSize, dy + drawSize,
                        sx, sy, sx + 32, sy + 32, null);
            } else {
                g.setColor(COLOR_CLONE_GOLD);
                g.fillOval(dx + 16, dy + 12, 32, 32);
            }
        } finally {
            g.setComposite(oldComp);
        }

        // Vẽ gậy của phân thân
        if (clone.isSlamming) {
            drawStaffDirect(g, clone.x, clone.y, clone.currentAngle, clone.currentScale, clone.pivotFraction);
        } else {
            // Vầng quay tròn rực rỡ vàng cam quanh gậy phân thân
            if (spinEffect != null && clone.alpha > 0.05f) {
                drawSpinSprite(g, clone.x, clone.y,
                        staffHalfLen * 2.0 * number("effect.spin.sizeMultiplier", 1.2),
                        clone.spinAngle, clone.alpha * 0.85f);
            }
            int angleSteps = (int) Math.max(8, number("attack.angleSteps", 24));
            double step = (2.0 * Math.PI) / angleSteps;
            drawStaffGhost(g, clone.x, clone.y, clone.spinAngle - step, GHOST_ALPHA_1, 1.0, 0.5);
            drawStaffGhost(g, clone.x, clone.y, clone.spinAngle - step * 2, GHOST_ALPHA_2, 1.0, 0.5);
            drawStaffDirect(g, clone.x, clone.y, clone.spinAngle, 1.0, 0.5);
        }
    }

    private void drawDebugBasic(Graphics2D g, double px, double py, double angle) {
        currentHitbox.set(px, py, staffHalfLen, staffHalfW, angle);
        currentHitbox.draw(g);

        g.setColor(COLOR_DEBUG_REACH);
        int r = (int) Math.round(staffHalfLen);
        g.drawOval((int) Math.round(px - r), (int) Math.round(py - r), r * 2, r * 2);

        g.setColor(COLOR_DEBUG_AXIS);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        g.drawLine((int) Math.round(px - cos * staffHalfLen), (int) Math.round(py - sin * staffHalfLen),
                (int) Math.round(px + cos * staffHalfLen), (int) Math.round(py + sin * staffHalfLen));

        g.setColor(COLOR_DEBUG_PIVOT);
        g.fillOval((int) Math.round(px - 3), (int) Math.round(py - 3), 6, 6);
    }

    private void drawDebugQ(Graphics2D g, double cx, double cy) {
        double halfLen = staffHalfLen * qCurrentScale;
        double halfW = Math.max(staffHalfW * qCurrentScale, 18.0);
        double hx = cx + Math.cos(qCurrentAngle) * halfLen * 0.9;
        double hy = cy + Math.sin(qCurrentAngle) * halfLen * 0.9;

        currentHitbox.set(hx, hy, halfLen, halfW, qCurrentAngle);
        currentHitbox.draw(g);

        g.setColor(COLOR_DEBUG_PIVOT);
        g.fillOval((int) Math.round(cx - 4), (int) Math.round(cy - 4), 8, 8);
    }

    private void drawDebugFinal(Graphics2D g, double cx, double cy) {
        double qScale = number("ultFinalScale", 10.0);
        double totalLen = staffHalfLen * 2.0 * qScale;
        double halfLen = totalLen / 2.0;
        double halfW = Math.max(staffHalfW * qScale, 45.0);
        double hx = cx + Math.cos(qCurrentAngle) * halfLen;
        double hy = cy + Math.sin(qCurrentAngle) * halfLen;

        currentHitbox.set(hx, hy, halfLen, halfW, qCurrentAngle);
        currentHitbox.draw(g);

        g.setColor(COLOR_DEBUG_PIVOT);
        g.fillOval((int) Math.round(cx - 6), (int) Math.round(cy - 6), 12, 12);
    }

    @Override
    public void onPause(Wielder wielder, CombatContext context) {
        basicAttackHeld = false;
        spinSpeed = 0;
        hitThisHalf.clear();
        // Không hủy timeline ulti hay q để khi resume game tiếp tục chạy
    }

    // ==========================================
    // CÁC CLASS SKILL (MÁY TRẠNG THÁI)
    // ==========================================

    private final class BasicSpin extends Skill {
        BasicSpin() {
            super("Như Ý Toàn Phong", 0, 0.05, 0, 0, 0);
        }
        @Override protected void onActiveStart(Wielder w, CombatContext c) { }
    }

    private final class QSlam extends Skill {
        QSlam() {
            super("Cự Bổng Giáng Ma", 0, 0.01, 0, number("skill.cooldown", 8.0), 0);
        }
        @Override protected void onActiveStart(Wielder w, CombatContext c) { }
    }

    private final class FullUltimate extends Skill {
        FullUltimate() {
            super("Định Hải Thần Châm", 0, 0.01, 0,
                    number("ultimate.cooldown", 15.0), number("ultimate.energy.max", 100));
        }
        @Override protected void onActiveStart(Wielder w, CombatContext c) { }
    }

    // ==========================================
    // PHÂN THÂN CỦA ULTI (EXTRA ENTITY Y-SORTED)
    // ==========================================

    private final class StaffClone implements CombatContext.ExtraEntity {
        final int cloneIndex;
        boolean active;
        double x, y;
        double targetOffsetX, targetOffsetY;
        double targetSurroundX, targetSurroundY;
        double spinAngle;
        float alpha;

        boolean isSlamming;
        double baseSlamAngle;
        double currentAngle;
        double currentScale = 1.0;
        double pivotFraction = 0.5;
        boolean impactDone;

        double halfRevAcc;
        final Set<CombatTarget> hitSet = Collections.newSetFromMap(new IdentityHashMap<>());

        StaffClone(int index) {
            this.cloneIndex = index;
        }

        @Override
        public double sortY() {
            return y + 16.0;
        }

        @Override
        public void draw(Graphics2D g) {
            if (!active || alpha <= 0.01f) return;
            drawClone(g, this);
        }
    }

    // ==========================================
    // POOL CẤU TRÚC DỮ LIỆU HIỆU ỨNG (ZERO ALLOCATION)
    // ==========================================

    private static final class GroundCrack {
        boolean active;
        double x, y, angle, length;
        double life, maxLife;
    }

    private static final class Shockwave {
        boolean active;
        double x, y, maxRadius;
        double life, maxLife;
    }

    private static final class KnockupRecord {
        boolean active;
        CombatTarget target;
        Monster monster;
        double elapsed, duration, maxHeight;
        int baseY;
    }
}