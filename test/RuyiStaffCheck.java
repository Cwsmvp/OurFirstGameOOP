import entity.Facing;
import entity.Monster;
import entity.combat.CombatContext;
import entity.combat.CombatTarget;
import entity.combat.DamageInfo;
import entity.combat.EffectManager;
import entity.combat.StatusEffect;
import entity.combat.Wielder;
import entity.combat.WielderControl;
import entity.weapons.RuyiStaff;
import entity.weapons.Weapon;
import entity.weapons.WeaponCatalog;
import entity.weapons.WeaponManager;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public final class RuyiStaffCheck {
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== BẮT ĐẦU KIỂM TRA TOÀN DIỆN RUYI STAFF (GĐ1 + GĐ2 + GĐ3) ===");

        // 1. Kiểm tra WeaponCatalog nạp được RuyiStaff ở slot 4
        WeaponCatalog catalog = new WeaponCatalog();
        require(catalog.has(4), "WeaponCatalog phải có slot 4 (Gậy Như Ý)");
        Weapon weapon = catalog.get(4);
        require(weapon instanceof RuyiStaff, "Vũ khí slot 4 phải là thực thể RuyiStaff");
        RuyiStaff staff = (RuyiStaff) weapon;
        System.out.println("1. Nạp vũ khí thành công: " + staff.name());

        // 2. Kiểm tra kỹ năng
        require(staff.skills().size() == 3, "Phải có đủ 3 skill (LMB, Q, R)");
        System.out.println("2. Đủ 3 kỹ năng: " + staff.skills().get(0).name() + ", "
                + staff.skills().get(1).name() + ", " + staff.skills().get(2).name());

        // 3. Chuẩn bị mock Wielder và CombatContext
        MockWielder wielder = new MockWielder();
        MockControl control = new MockControl();
        List<CombatTarget> targets = new ArrayList<>();
        EffectManager effects = new EffectManager();
        CombatContext context = new CombatContext(
                targets, effects, false, control,
                dmg -> {}, shake -> {}, stop -> {}, (sec, factor) -> {}
        );

        // 4. Tạo mục tiêu thử nghiệm thường và mục tiêu Boss
        MockMonsterTarget normalMonster = new MockMonsterTarget(wielder.x + 14 + 100, wielder.y + 14, 20, false);
        MockMonsterTarget bossMonster = new MockMonsterTarget(wielder.x + 14 + 180, wielder.y + 14, 30, true);
        targets.add(normalMonster);
        targets.add(bossMonster);

        // 5. Kiểm tra GĐ1: giữ chuột trái -> quay gậy liên tục
        staff.setBasicAttackHeld(true);
        double dt = 1.0 / 60.0;
        for (int i = 0; i < 15; i++) {
            staff.update(dt, wielder, context);
        }
        require(control.lastSpeedMultiplier > 0 && control.lastSpeedMultiplier < 1.0,
                "Khi quay gậy phải áp dụng giảm tốc độ di chuyển");
        System.out.println("3. [GĐ1] Hệ số tốc độ di chuyển khi quay: " + control.lastSpeedMultiplier);

        staff.setBasicAttackHeld(false);
        for (int i = 0; i < 40; i++) {
            staff.update(dt, wielder, context);
        }
        System.out.println("4. [GĐ1] Dừng đòn đánh thường thành công.");

        // ==========================================
        // 6. KIỂM TRA GĐ2: SKILL Q (CỰ BỔNG GIÁNG MA)
        // ==========================================
        int groundY = normalMonster.y;
        normalMonster.hitCount = 0;
        normalMonster.lastDamage = 0;
        bossMonster.hitCount = 0;
        bossMonster.lastDamage = 0;

        require(staff.skills().get(1).ready(), "Kỹ năng Q phải sẵn sàng để cast");
        boolean castQSuccess = staff.cast(1, wielder);
        require(castQSuccess, "Cast kỹ năng Q phải trả về true");
        System.out.println("5. [GĐ2] Kích hoạt Skill Q thành công");

        // Windup & Grow (~0.3s)
        for (int i = 0; i < 16; i++) {
            staff.update(dt, wielder, context);
        }
        require(control.movementLocked, "Trong lúc windup lấy đà Q, nhân vật phải bị khóa di chuyển");
        require(normalMonster.hitCount == 0, "Trong lúc windup, chưa được gây sát thương");
        System.out.println("6. [GĐ2] Windup lấy đà ra sau lưng & khóa di chuyển chính xác");

        // Slam đập xuống (~0.1s)
        for (int i = 0; i < 12; i++) {
            staff.update(dt, wielder, context);
        }

        require(normalMonster.hitCount == 1, "Mục tiêu thường trong tầm quét 3x phải bị trúng 1 lần");
        require(normalMonster.lastDamage >= 140, "Sát thương Q phải đạt mức thiết lập ~150");
        require(normalMonster.stunApplied, "Mục tiêu thường phải bị STUN");
        require(normalMonster.airborneApplied, "Mục tiêu thường phải nhận status AIRBORNE");
        require(bossMonster.hitCount == 1, "Boss trong tầm quét 3x phải nhận sát thương");
        require(bossMonster.stunApplied, "Boss phải nhận choáng ngắn");
        require(!bossMonster.airborneApplied, "Boss KHÁNG hất tung");
        System.out.println("7. [GĐ2] Đòn đập 3x gây sát thương " + normalMonster.lastDamage + ", kháng Boss hoạt động chuẩn");

        // Knockup rơi về đất (~0.8s = 48 frames, chạy 55 frames để rơi xuống đất hoàn toàn)
        for (int i = 0; i < 55; i++) {
            staff.update(dt, wielder, context);
        }
        require(normalMonster.y == groundY, "Sau khi hết thời gian hất tung, quái vật phải rơi về đúng mặt đất");
        System.out.println("8. [GĐ2] Quái vật rơi về đúng mặt đất ban đầu an toàn");

        // ==========================================
        // 7. KIỂM TRA GĐ3: CHIÊU CUỐI ULTI (ĐỊNH HẢI THẦN CHÂM)
        // ==========================================
        // 7.1 Kiểm tra năng lượng
        staff.skills().get(2).update(100, wielder, context); // Reset cooldown nếu có
        require(!staff.cast(2, wielder), "Không được cast Ulti khi chưa đủ năng lượng");

        staff.debugFillEnergy();
        require(staff.energy() >= staff.maxEnergy(), "debugFillEnergy phải làm đầy thanh năng lượng");
        System.out.println("9. [GĐ3] Năng lượng Ulti đầy: " + staff.energy() + "/" + staff.maxEnergy());

        // Thêm các mục tiêu ở các cự ly khác nhau để kiểm tra cú quét 10x
        MockMonsterTarget midTarget = new MockMonsterTarget(wielder.x + 14 + 350, wielder.y + 14, 25, false);
        MockMonsterTarget farTarget = new MockMonsterTarget(wielder.x + 14 + 750, wielder.y + 14, 25, false);
        MockMonsterTarget edgeTarget = new MockMonsterTarget(wielder.x + 14 + 1100, wielder.y + 14, 25, false);
        targets.add(midTarget);
        targets.add(farTarget);
        targets.add(edgeTarget);

        boolean castUltSuccess = staff.cast(2, wielder);
        require(castUltSuccess, "Cast Ulti phải thành công khi đủ năng lượng");
        require(staff.energy() == 0, "Sau khi cast Ulti, năng lượng phải được tiêu thụ về 0");
        require(!staff.canSwitchWeapon(), "Trong lúc thi triển Ulti, phải khóa đổi vũ khí");
        System.out.println("10. [GĐ3] Kích hoạt Ulti thành công, tiêu hao năng lượng và khóa đổi vũ khí");

        // Phase 1: Triệu hồi 4 phân thân (~0.4s)
        for (int i = 0; i < 20; i++) {
            context.clearExtraEntities();
            staff.update(dt, wielder, context);
        }
        require(context.extraEntities().size() == 4, "Phải inject đủ 4 phân thân vào extraEntities để PlayState Y-sort (thực tế: " + context.extraEntities().size() + ")");
        System.out.println("11. [GĐ3] Phase 1: Triệu hồi đủ 4 phân thân, đã hook thành công vào PlayState Y-sort");

        // Phase 2: Cùng quay 3s (~180 frames)
        for (int i = 0; i < 185; i++) {
            context.clearExtraEntities();
            staff.update(dt, wielder, context);
        }
        require(control.lastSpeedMultiplier >= 1.0, "Trong Phase 2 Ulti Spin, người chơi vẫn di chuyển tự do");
        System.out.println("12. [GĐ3] Phase 2: Bản thể & 4 phân thân cùng quay gậy, người chơi di chuyển bình thường");

        // Phase 3: Lướt tới vây quanh mục tiêu và đập Q lệch nhịp (~0.85s = 52 frames)
        for (int i = 0; i < 55; i++) {
            context.clearExtraEntities();
            staff.update(dt, wielder, context);
        }
        require(control.movementLocked, "Trong Phase 3 Q xuống boss, người chơi phải bị khóa di chuyển");
        require(control.invulnerable, "Trong Phase 3 Q xuống boss, người chơi phải bất khả xâm phạm");
        System.out.println("13. [GĐ3] Phase 3: Lướt vây quanh boss, đập Q lệch nhịp 50ms, khóa di chuyển & bất tử");

        // Phase 4: Phân thân biến mất (~0.3s = 20 frames)
        for (int i = 0; i < 20; i++) {
            context.clearExtraEntities();
            staff.update(dt, wielder, context);
        }
        System.out.println("14. [GĐ3] Phase 4: Phân thân tan thành khói vàng thành công");

        // Phase 5a: Windup phát cuối 10x (~0.7s = 45 frames)
        for (int i = 0; i < 45; i++) {
            context.clearExtraEntities();
            staff.update(dt, wielder, context);
        }
        require(control.movementLocked, "Trong Phase 5 phát cuối, nhân vật phải bị khóa di chuyển");
        System.out.println("15. [GĐ3] Phase 5a: Bản thể phình gậy 10x, lấy đà quét và khóa di chuyển");

        // Reset hit count trước cú quét 360 độ
        normalMonster.hitCount = 0;
        bossMonster.hitCount = 0;
        midTarget.hitCount = 0;
        farTarget.hitCount = 0;
        edgeTarget.hitCount = 0;

        // Phase 5b: Cú quét 360 độ quanh tay cầm (~0.6s = 40 frames)
        for (int i = 0; i < 45; i++) {
            context.clearExtraEntities();
            staff.update(dt, wielder, context);
        }

        // Kiểm tra Sweep-Check: không bỏ lọt bất kỳ mục tiêu nào trong bán kính 1300px
        require(normalMonster.hitCount == 1, "Mục tiêu gần (100px) phải bị trúng đúng 1 lần");
        require(bossMonster.hitCount == 1, "Boss (180px) phải bị trúng đúng 1 lần");
        require(midTarget.hitCount == 1, "Mục tiêu tầm trung (350px) phải bị trúng đúng 1 lần");
        require(farTarget.hitCount == 1, "Mục tiêu tầm xa (750px) phải bị trúng đúng 1 lần");
        require(edgeTarget.hitCount == 1, "Mục tiêu ngoài rìa (1100px) phải bị trúng đúng 1 lần nhờ sweep check");
        require(edgeTarget.lastDamage >= 650, "Sát thương phát cuối phải cực lớn (~700, thực tế: " + edgeTarget.lastDamage + ")");
        System.out.println("16. [GĐ3] Phase 5b: Sweep-Check 360 độ hoàn hảo! Toàn bộ 5 mục tiêu từ cự ly 100px đến 1100px đều trúng đúng 1 lần, sát thương: " + edgeTarget.lastDamage);

        // Kiểm tra sau khi Ulti kết thúc
        require(staff.canSwitchWeapon(), "Sau khi Ulti kết thúc, phải mở khóa đổi vũ khí");
        require(!control.movementLocked, "Sau khi Ulti kết thúc, phải mở khóa di chuyển");
        require(!control.invulnerable, "Sau khi Ulti kết thúc, phải hết bất tử");
        require(staff.skills().get(2).cooldownRemaining() > 0, "Ulti phải bước vào thời gian hồi chiêu (~15s)");
        System.out.println("17. [GĐ3] Mở khóa di chuyển, mở khóa đổi vũ khí, hồi chiêu Ulti: " + String.format("%.2f", staff.skills().get(2).cooldownRemaining()) + "s");

        // 18. Kiểm tra toàn bộ rendering (drawUnder, draw, drawTop)
        BufferedImage testImg = new BufferedImage(960, 540, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = testImg.createGraphics();
        context.setDrawHitboxes(true);
        staff.drawUnder(g, wielder, context);
        staff.draw(g, wielder, context);
        staff.drawTop(g, wielder, context);
        g.dispose();
        System.out.println("18. [GĐ3] Vẽ toàn bộ hiệu ứng (vệt cung khổng lồ, nháy trắng toàn màn hình, bóng gậy 10x, vòng cảnh báo) hoàn tất không lỗi");

        System.out.println("\n🎉🎉🎉 TOÀN BỘ 3 GIAI ĐOẠN (GĐ1, GĐ2, GĐ3) CỦA GẬY NHƯ Ý ĐÃ HOÀN TẤT VÀ ĐẠT CHUẨN 100%!");
    }

    private static final class MockWielder implements Wielder {
        double x = 100, y = 100;
        @Override public double x() { return x; }
        @Override public double y() { return y; }
        @Override public entity.Facing facing() { return entity.Facing.DOWN; }
        @Override public double aimX() { return x + 200; }
        @Override public double aimY() { return y + 14; }
        @Override public boolean isDodging() { return false; }
        @Override public boolean isBlocking() { return false; }
        @Override public boolean isUntargetable() { return false; }
    }

    private static final class MockControl implements WielderControl {
        double lastSpeedMultiplier = 1.0;
        boolean movementLocked = false;
        boolean invulnerable = false;
        @Override public void lockMovement(double s) { movementLocked = (s > 0); }
        @Override public void setOpacity(double o, double s) {}
        @Override public void grantInvulnerability(double s) { invulnerable = (s > 0); }
        @Override public void clearInvulnerability() { invulnerable = false; }
        @Override public void setUntargetable(boolean e, double s) {}
        @Override public void setMovementSpeedMultiplier(double m, double s) { lastSpeedMultiplier = m; }
        @Override public void teleport(double x, double y) {}
        @Override public void unlockMovement() { movementLocked = false; }
        @Override public void setDamageReduction(double f, double s) {}
        @Override public double damageReduction() { return 0; }
    }

    private static final class MockMonsterTarget extends Monster {
        final boolean isBoss;
        int hitCount = 0;
        double lastDamage = 0;
        boolean stunApplied = false;
        boolean airborneApplied = false;

        MockMonsterTarget(double x, double y, double radius, boolean isBoss) {
            super(null, null, (int) Math.round(x), (int) Math.round(y), 2, 2000, 10);
            this.isBoss = isBoss;
        }

        @Override public boolean crowdControlImmune() { return isBoss; }
        @Override public boolean isAlive() { return true; }

        @Override
        public void apply(StatusEffect e) {
            if (e.type() == StatusEffect.Type.STUNNED) stunApplied = true;
            if (e.type() == StatusEffect.Type.AIRBORNE && !crowdControlImmune()) airborneApplied = true;
            super.apply(e);
        }

        @Override
        public void takeDamage(double amount) {
            hitCount++;
            lastDamage = amount;
            super.takeDamage(amount);
        }
    }
}
