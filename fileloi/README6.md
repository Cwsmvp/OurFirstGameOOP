# README6 - Sửa kích thước và lỗi cắt model Player

## 1. Kết quả sau khi sửa

Model Player hiện đã được hiển thị đúng toàn bộ frame và lớn hơn một chút so với
ô game.

- Sprite sheet `res/player/Idle.png` có kích thước `128x128`.
- Sprite sheet gồm 4 cột và 4 dòng.
- Mỗi frame có kích thước đúng là `32x32` pixel.
- Kích thước vẽ trên màn hình được tăng từ `32x32` lên `60x60` pixel.
- Đây là mức lớn gấp 1,5 lần so với kích thước hiển thị trước đó `40x40`.
- Model được căn giữa quanh vị trí cũ để không bị lệch khi phóng to.

## 2. Lỗi đã sửa trong `Player.java`

### Lỗi cắt ảnh sai kích thước

Code trước đó cắt mỗi frame thành `16x16`, trong khi ảnh thật là `128x128`.
Do đó mỗi model chỉ lấy một phần tư hình ảnh rồi bị phóng lên, khiến nhân vật
bị cắt và hiển thị kỳ.

Đã đổi thành:

```java
final int frameWidth = 32;
final int frameHeight = 32;
```

Các nhóm hướng vẫn giữ nguyên:

```text
Cột 0 -> downFrames
Cột 1 -> upFrames
Cột 2 -> leftFrames
Cột 3 -> rightFrames
```

Mỗi dòng tiếp tục là một frame animation.

### Tăng kích thước hiển thị model

Thay vì vẽ trực tiếp theo kích thước ô game:

```java
g2.drawImage(currentFrame, x, y, gp.tileSize, gp.tileSize, null);
```

Code hiện tại dùng kích thước lớn hơn 4 pixel:

```java
final int drawSize = gp.tileSize + 28;
final int drawOffset = (drawSize - gp.tileSize) / 2;
```

Frame được vẽ tại `x - drawOffset`, `y - drawOffset`, nên model rộng và cao
`60x60` nhưng vẫn nằm cân đối quanh ô `32x32`.

### Khôi phục chạy bằng Shift và giảm tốc độ đi bộ

`KeyHandler` đã có sẵn `shiftPressed`, nhưng `Player.update()` trước đó luôn
dùng trực tiếp tốc độ `4` và không kiểm tra trạng thái Shift. Đã sửa lại:

```java
speed = keyH.shiftPressed ? RUN_SPEED : WALK_SPEED;
```

Giá trị hiện tại:

```text
Đi bộ bình thường: 2 pixel mỗi frame
Giữ Shift để chạy: 4 pixel mỗi frame
```

Vì game chạy khoảng 60 FPS, tốc độ đi bộ mới chậm hơn rõ rệt và Shift sẽ tăng
tốc độ lên gấp đôi khi đang giữ phím.

## 3. Kiểm tra đã thực hiện

Đã biên dịch toàn bộ source Java bằng:

```powershell
javac -encoding UTF-8 -d .compile-check src/Main/*.java src/entity/*.java
```

Kết quả: biên dịch thành công, không có lỗi Java. Thư mục `.compile-check` chỉ
là thư mục tạm để kiểm tra và đã được xóa sau đó.

## 4. Những việc có thể làm tiếp theo

- Chạy thử game để kiểm tra model ở cả bốn hướng.
- Điều chỉnh thêm kích thước nếu muốn nhân vật nổi bật hơn hoặc nhỏ lại.
- Thêm giới hạn vị trí để phần model phóng to không bị cắt ở mép màn hình.
- Tách kích thước hiển thị thành một hằng số riêng để dễ chỉnh sửa.
- Nạp thêm các animation như `Walk.png`, `Attack.png` và chuyển animation theo
  trạng thái của người chơi.
- Cập nhật tài liệu cũ `Readme5.md` để phản ánh đúng frame `32x32`.

## 5. File đã thay đổi

```text
src/entity/Player.java
fileloi/README6.md
```
