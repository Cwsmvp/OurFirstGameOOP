# Kế hoạch dự án game Java

## Vai trò và mục tiêu

Đóng vai **senior Java game developer** khi thiết kế và triển khai game hành động 2D góc nhìn từ trên xuống cho desktop. Phát triển trực tiếp từ bản Java Swing hiện có: nhân vật di chuyển, ngắm bằng chuột và cầm cung. Mục tiêu là một vòng chơi ngắn có thể chạy, chơi và kiểm thử; không tự mở rộng sang multiplayer, mobile, web hoặc hệ thống vật phẩm phức tạp.

## Hiện trạng và cấu trúc

Giữ mã Java trong `src/` và tài nguyên runtime trong `res/`. `src/Main/` chứa launcher, game loop và input; `src/entity/Player.java` chứa nhân vật; `src/entity/weapons/` chứa cung và lớp vũ khí nền. Có thể thêm package con trong `src/` khi cần nhưng không di chuyển hai thư mục gốc. `Ninja Adventure - Asset Pack/` là bộ tài nguyên gốc; giữ `LICENSE.txt` cùng bộ asset.

## Tech stack cố định

- **JDK 26.0.2**, phiên bản đang cài trên máy; dùng `javac` và `java` để build/chạy.
- **Java SE, Swing/AWT, ImageIO** và các thư viện chuẩn JDK để xử lý cửa sổ, vòng lặp, input, đồ họa và tài nguyên.
- Không dùng Gradle, libGDX, JUnit hoặc framework game khác. Nếu cần dependency mới, cập nhật tài liệu và xin quyết định trước.

Phiên bản tham chiếu: [JDK 26](https://www.oracle.com/java/technologies/javase/26-relnote-issues.html).

## Build, chạy và kiểm thử

Chạy từ thư mục gốc trong PowerShell:

```powershell
java -version
javac -encoding UTF-8 -d out (Get-ChildItem src -Recurse -Filter *.java).FullName
java -cp "out;res" Main.Main
```

Lệnh đầu phải cho thấy JDK 26.0.2. Lệnh thứ hai biên dịch toàn bộ `src/` vào `out/`; lệnh cuối mở game và đưa `res/` vào classpath. `out/` là sản phẩm build, không commit. Kiểm thử Java thuần nằm trong `test/`; sau lệnh build, chạy `javac -encoding UTF-8 -cp "out;res" -d out (Get-ChildItem test -Recurse -Filter *.java).FullName` rồi `java -cp "out;res" S2GameTest`. Thay đổi hình ảnh hoặc input cần chạy game để kiểm tra trực quan.

## Quy tắc triển khai và kiểm thử

Dùng bốn dấu cách, tên lớp `PascalCase`, hàm/biến `camelCase`, hằng `UPPER_SNAKE_CASE`. Giữ package hiện có khi sửa mã; package mới dùng chữ thường. Tách cập nhật trạng thái game khỏi render; dùng bước thời gian cố định để chuyển động không phụ thuộc FPS. Nạp tài nguyên từ classpath hoặc `res/` khi chạy từ thư mục gốc, và đóng tài nguyên đúng cách. Trước mỗi commit, biên dịch và kiểm tra đường chơi bị ảnh hưởng. Commit ngắn, mô tả đúng thay đổi; PR ghi mục tiêu, cách kiểm tra và ảnh/video nếu thay đổi hiển thị.

## Lộ trình và tiêu chí hoàn thành

| Bước | Công việc | Điều kiện hoàn thành |
| --- | --- | --- |
| S0 | Kiểm kê bản mẫu, ghi hành vi hiện có và giấy phép asset | Biên dịch/chạy được; xác định lớp nào thực sự được dùng và tài nguyên cần giữ |
| S1 | Chốt nền tảng Java Swing trên JDK 26.0.2, giữ `src/` và `res/` | Biên dịch sạch; sprite tải được; di chuyển và một khung hình được kiểm tra; launcher khởi chạy |
| S2 | Hoàn thiện game loop, input, chuyển động, animation và cung trong Swing | Điều khiển ổn định; trái/phải ưu tiên hướng mặt, cung ở trước mặt và xoay ngang khi nhìn lên/xuống; animation hoạt động; không có lớp trùng |
| S3 | Thêm bản đồ nhỏ, va chạm, tên bắn theo vị trí chuột, một loại địch và máu | Có vòng chơi: di chuyển, né, tấn công, thắng hoặc thua |
| S4 | Thêm UI tối thiểu, âm thanh, màn hình bắt đầu/kết thúc | Có thể chơi trọn một lượt, không lỗi tải asset |
| S5 | Đóng gói và rà soát chất lượng | Bản phân phối Java chạy được; kiểm tra đạt và ghi nhận lỗi còn lại |

## Trạng thái thực thi cho Codex

Khối YAML dưới đây là **nguồn trạng thái duy nhất**. Chỉ đánh dấu `done` khi tiêu chí của bước đã được kiểm chứng và ghi bằng chứng cụ thể vào `evidence`. Chỉ làm `active_step`, không bỏ qua bước hoặc tự đổi tech stack/cấu trúc. Nếu cần thay đổi phạm vi, ghi lý do vào `blocker` và xin quyết định trước khi làm phần phụ thuộc. Mỗi lần chỉ có tối đa một bước `in_progress`.

Kiểm kê S0: `Main.GamePanel` dùng `entity.Player`, lớp này dùng `entity.weapons.Bow` và `entity.weapons.Weapon`. Đã bỏ ba lớp trùng. Bản mẫu ban đầu có WASD/phím mũi tên, Shift, animation idle và cung xoay theo chuột; chưa có tên bắn hay sát thương. Sprite cần dùng ở S2 là `res/player/Idle.png`, `res/player/Walk.png` và `res/Weapons/Bow/Sprite.png`; `Arrow.png` dành cho S3. Bộ asset gốc có giấy phép CC0 1.0. S0 đã biên dịch và khởi chạy trên JDK 26.0.2.

Kết quả S2: game loop dùng bước cập nhật cố định trên luồng Swing; input được xóa khi mất focus; di chuyển chéo được chuẩn hóa tốc độ; animation chuyển giữa Walk/Idle. Phím trái/phải ưu tiên hướng mặt ngay cả khi đi chéo; cung giữ tâm ở trước mặt, nằm ngang khi nhìn lên/xuống và đã được xoay thêm 180° quanh tâm theo yêu cầu. Vị trí chuột vẫn được lưu cho hướng bắn tên ở S3. `S2GameTest` đạt với cả classpath có và không có `res/` (trường hợp sau tải trực tiếp từ thư mục gốc), launcher chạy ít nhất 3 giây và bản render bốn hướng đã được kiểm tra trực quan. Chưa thao tác thủ công các phím trong cửa sổ.

```yaml
schema: project-state/v1
active_step: S3
steps:
  S0: {status: done, evidence: "javac sạch: exit 0; headless smoke: sprite, di chuyển và vẽ frame đạt; launcher javaw chạy >=3 giây; kiểm kê mã/asset/license hoàn tất"}
  S1: {status: done, evidence: "JDK 26.0.2; javac sạch; smoke test sprite, phím D, render đạt; launcher chạy >=3 giây"}
  S2: {status: done, evidence: "javac sạch; S2GameTest đạt với và không với res trên classpath, gồm trái/phải ưu tiên hướng mặt và cung ở trước mặt; launcher chạy >=3 giây; đã xem render 4 hướng; cung xoay thêm 180° quanh tâm"}
  S3: {status: pending, evidence: ""}
  S4: {status: pending, evidence: ""}
  S5: {status: pending, evidence: ""}
blocker: ""
allowed_status: [pending, in_progress, done, blocked]
```

Quy trình chuyển trạng thái: `pending -> in_progress -> done`; dùng `blocked` khi không thể tiếp tục và ghi lý do. Chỉ chuyển `active_step` sang bước kế tiếp khi bước hiện tại `done`. Mọi thay đổi phạm vi phải được phản ánh trước trong tài liệu này và được người yêu cầu chấp thuận.
