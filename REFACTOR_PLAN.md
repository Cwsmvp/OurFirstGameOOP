# Weapon/Skill Refactor Plan

## Phạm vi và nguyên tắc

Audit/refactor chỉ chạm vào code quản lý vũ khí, skill, combat context/effects và các điểm nối input/update/render trong `PlayState`. Giữ nguyên phím/chuột, chỉ số, animation, tài nguyên, hành vi Bow và Katana. Không thêm vũ khí, địch, map hay dependency. Mỗi pha phải biên dịch và khởi chạy bằng `run.ps1` trước khi sang pha sau. Nếu không thể chạy GUI do môi trường, ghi rõ và dừng pha đó.

## Sơ đồ hiện tại

```text
Main.GamePanel
  ├── Player (movement + sprite animation; nhận KeyHandler)
  ├── KeyHandler / MouseHandler
  └── GameStateManager → PlayState
                         ├── WeaponCatalog → Weapon instances từ res/data/weapons/*.properties
                         ├── current Weapon (Bow mặc định; phím 1–7 đổi weapon)
                         ├── CombatContext → TargetDummy, EffectManager, WielderControl, callbacks
                         ├── CombatHud
                         └── Player adapter Wielder (tọa độ, hướng, aim, trạng thái)

Weapon (abstract)
  ├── Bow, Dagger, Sword, RuyiStaff, GuanDao, Brush, Katana
  └── mỗi weapon sở hữu 3 Skill object (thường là inner class kế thừa Skill)
       └── Skill quản lý READY/WINDUP/ACTIVE/RECOVERY/COOLDOWN theo delta time

entity.combat
  ├── Hitbox: CircleHitbox / RectHitbox / SectorHitbox
  ├── DamageInfo, StatusEffect + manager
  ├── Projectile
  ├── EffectManager (particle pool + damage numbers)
  └── TargetDummy (đối tượng thử nghiệm hiện dùng trực tiếp bởi CombatContext)
```

## Phát hiện audit

### Đã đúng hướng, không cần viết lại

- `Player` hiện không import, tạo hoặc vẽ `Bow`/weapon; nó xử lý WASD, hướng mặt, tốc độ và sprite animation. Có `moveTo` cho các skill di chuyển qua `WielderControl.teleport`.
- `PlayState` sở hữu weapon song song với `Player`; `WeaponCatalog` nạp class/slot từ properties. Thêm một class + properties + sprite không yêu cầu sửa `Player` hay `GamePanel`.
- Các vũ khí đã sở hữu ba `Skill` object riêng; `Skill` có state machine theo delta time. Các hình học hitbox, status, projectile, energy, effects và HUD nền tảng đã tồn tại.
- Bow và Katana dùng tài nguyên được nạp ở lúc tạo weapon, không đọc file trong update/render. Giữ nguyên cơ chế và data của chúng.

### Vấn đề có bằng chứng trong code hiện tại

- `PlayState` vừa quản lý weapon/catalog/chuyển slot, vừa chuyển input, gọi update/render, vừa quản lý player adapter, thời gian hitstop/slow motion, shake, target dummy, effect manager và `CombatControl`. Đây là coupling chính và phần phù hợp nhất để tách.
- Mỗi `wielder(player)` tạo anonymous object mới; `combatContext()` cũng tạo context và callback mới trong update, draw và input. `CombatContext.targets()` dựng list khi được gọi. Đây là cấp phát tránh được trên đường nóng.
- Tải properties, parse số, tìm resource và đọc sprite bị lặp lại trong các weapon. Catalog cũng scan file và khởi tạo class bằng reflection, bắt `Exception` chung và có thể ghi đè slot trùng mà không báo rõ.
- Mỗi weapon tự lặp vòng update cho skills và tự giữ energy, vẽ skill/weapon, visual và cooldown. Các skill là object riêng nhưng thường là inner class gắn chặt với state của weapon; hiện chưa có điểm render chung cho Skill. Không tách hàng loạt inner class nếu việc đó chỉ làm tăng số file mà không giảm coupling.
- `PlayState` sở hữu slow motion/hitstop; `EffectManager` đã có pool cho particle nhưng tạo particle mới khi pool rỗng, còn các render loop tạo `Color` mới theo particle/frame. Vũ khí tạo visual-list objects và xóa phần tử trực tiếp; một số slash/trail vẽ bằng `Path2D`/`BasicStroke` mới.
- Nhiều hằng số vẫn nằm rải trong code bên cạnh properties; các đòn đặc thù dùng timer/delta time và một số vòng animation dùng số frame làm chỉ số sprite. `GamePanel` chạy fixed update 60 Hz; `Player` nhân tốc độ với 60 để giữ giá trị tốc độ cũ. Không thay đổi nhịp game trong refactor.
- `CombatContext` hiện chỉ cung cấp một `TargetDummy`; `hit(Hitbox, DamageInfo)` dereference target mà không kiểm tra null. Đây là lỗi rõ ràng khi context được tạo không có target. Không triển khai hệ địch mới.
- Có một số import/comment/dead fields cần xác nhận bằng compiler và tham chiếu trước khi xóa; chỉ xóa khi không dùng.

### Hành vi/giới hạn cần bảo toàn

- Bow vẫn là mặc định; giữ phím 1–7, chuột trái giữ để đánh, Q/R, F3 hitbox, F4 nạp ulti, Esc pause.
- Giữ thứ tự update/draw, cách hitbox/damage, các thông số trong properties, GIF/sprite Katana và cooldown/energy hiện tại.
- `Player` giữ movement/facing/sprite animation. Skill chỉ đổi vị trí qua `WielderControl`, không đụng field Player.
- Không xây hệ địch tổng quát, không di chuyển package lớn, không thay `run.ps1`/game loop/settings.

## Kế hoạch theo pha

### Pha 0 — Baseline sau audit

- Giữ nguyên code; build và chạy `run.ps1` để xác nhận điểm bắt đầu.
- Ghi kết quả launcher/build và các giới hạn GUI vào đây.

### Pha 1 — Tách điều phối weapon

- Thêm `WeaponManager` nhỏ trong `entity.weapons` làm chủ `WeaponCatalog`, weapon hiện tại, chọn slot, input cast, basic-attack-held, update/draw, pause/debug fill.
- `PlayState` giữ Player, Wielder/CombatContext, mục tiêu, effects, time/shake và chỉ chuyển sự kiện/update/render cho manager.
- Không đổi phím, weapon mặc định, trình tự update/render hay logic cast của weapon.
- Sau pha: `run.ps1` build và mở game; kiểm tra màn chơi vào được và selector/weapon HUD còn hoạt động.

### Pha 2 — Giảm cấp phát ở ranh giới combat

- Giữ adapter `Wielder` dùng lại thay vì tạo anonymous object mỗi frame; cache `CombatContext` cho mỗi tick/render hoặc cập nhật context hiện tại có kiểm soát.
- Giữ danh sách targets ổn định trong context và làm hitbox hit an toàn khi không có target (bug rõ ràng).
- Chỉ tối ưu cấp phát render/effect có chứng cứ, ưu tiên `EffectManager`; không thay đổi visual/lifetime/particle count.
- Sau pha: `run.ps1` build và mở game.

### Pha 3 — Chuẩn hóa dùng chung vừa đủ

- Tách loader properties/sprite/number parsing trùng thành helper dùng chung với fallback classpath + `res/`; giữ cache theo resource path nếu không đổi thứ tự/alpha/lifetime ảnh.
- Rà lại vòng đời `Skill` và các đoạn có cooldown/energy được xử lý riêng; chỉ chuyển phần thật sự lặp vào API chung, giữ skill đặc thù trong weapon hiện tại.
- Dọn imports/code chết đã xác minh; không đổi tuning hoặc tách mọi skill thành nhiều file theo hình thức.
- Sau pha: `run.ps1` build và mở game.

### Pha 4 — Tài liệu và chốt

- Cập nhật `AGENTS.md` và `PROJECT.md` theo kiến trúc thực tế, build/run, vị trí mới và hướng mở rộng.
- Ghi các bug đã sửa, phần cố ý giữ lại và lý do; ghi hướng dẫn thêm weapon/skill.
- Build/run cuối bằng `run.ps1`.

## Trạng thái thực hiện

- Bước 1 audit: hoàn tất; chưa sửa source.
- Baseline: `run.ps1 -BuildOnly` biên dịch thành công; `run.ps1` đầy đủ khởi chạy và giữ tiến trình Swing sống cho tới khi chủ động dừng bằng Ctrl+C (PowerShell ExecutionPolicy Bypass do môi trường chặn script trực tiếp).
- Pha 1: hoàn tất. `WeaponManager` hiện sở hữu catalog/weapon hiện tại và nhận chọn slot, cast, giữ đánh thường, update, draw, pause, debug fill; `PlayState` chỉ nối input/update/render vào manager. Build + chạy qua `run.ps1` thành công; tiến trình Swing còn hoạt động tới khi dừng thủ công.
- Pha 2: hoàn tất. Dùng lại một `Wielder`/`CombatContext` xuyên suốt PlayState, cache target list trong context, thêm null guard cho hitbox, và cache alpha composite/màu/font của effect, bia tập, HUD. Build + chạy qua `run.ps1` thành công.
- Pha 3: hoàn tất. Gom nạp properties/ảnh và parse số thành `WeaponResources`; catalog kiểm tra kiểu class, slot không hợp lệ và slot trùng, không âm thầm ghi đè. Giữ loader GIF riêng vì nó cần giải mã frame/metadata; không thêm cache toàn cục vì mỗi weapon được khởi tạo một lần và giữ ảnh ở instance. Skill state machine hiện có đã đủ dùng, không tách inner skills hàng loạt. Build + chạy qua `run.ps1` thành công.
- Pha 4: hoàn tất cập nhật `AGENTS.md` và viết lại `PROJECT.md` cho cấu trúc, lệnh chạy, điều khiển và hướng mở rộng mới. Build + chạy cuối qua `run.ps1` thành công; tiến trình Swing còn hoạt động tới khi dừng thủ công.
- Test suite: không có test/ hay S2GameTest.java trong checkout hiện tại; lệnh test cũ trong AGENTS.md không áp dụng, nên không có test source để chạy.
- Bug đã sửa: `CombatContext.hit(Hitbox, ...)` ném `NullPointerException` nếu chưa có target; catalog có thể ghi đè weapon cùng slot theo thứ tự file. Context giờ bỏ qua hit khi target null, catalog báo và bỏ qua cấu hình trùng/không hợp lệ.
- Giới hạn còn lại: hiện chỉ có `TargetDummy`, nên không thêm `Damageable` hay hệ địch tổng quát. `EffectManager` vẫn tạo particle mới khi pool cạn; một số weapon còn cấp phát visual/stroke trong các đường vẽ, chưa đổi vì cần kiểm tra pixel/lifetime để giữ nguyên hiệu ứng. `GamePanel` tiếp tục fixed-step 60 Hz; các vòng lặp skill/effect hiện dùng delta time.

## Hướng thêm nội dung sau refactor

- Weapon mới: tạo một class kế thừa `Weapon`, tạo `Skill` object cho slot LMB/Q/R, thêm một `*.properties` với `weapon.class`, `weapon.slot`, `weapon.name`, sprite và chỉ số, thêm ảnh vào `res/Weapons/<Name>/`. Catalog sẽ nạp file; `Player`, `GamePanel` và `PlayState` không cần chỉnh nếu dùng API chung.
- Skill mới: kế thừa `Skill`, đặt cooldown/windup/active/recovery/energy cost vào properties; triển khai hành vi trong `onActiveStart`/`onActiveUpdate`/`onRecoveryStart`, dùng `Wielder` chỉ-đọc để ngắm và `CombatContext`/`WielderControl` cho damage, status, effects, movement. Chỉ thêm class riêng khi skill cần state/lifecycle độc lập.
