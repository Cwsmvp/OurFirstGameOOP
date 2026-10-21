# Readme 5 - Sửa lỗi Player không hiển thị model

## 1. Kết quả sau khi sửa

Model của `Player` đã được sửa phần nạp ảnh. `Player` hiện có thể tìm `Idle.png` theo classpath hoặc theo đường dẫn file của project:

1. Classpath với đường dẫn `/player/Idle.png`.
2. Classpath với đường dẫn `/res/player/Idle.png`.
3. Đường dẫn file của project: `res/player/Idle.png`.

Sprite sheet hiện tại được cắt thành 4 cột và 4 dòng, mỗi frame có kích thước `16x16`, sau đó được phóng lên `32x32` khi vẽ trong `GamePanel`.

Project đã biên dịch thành công:

```powershell
javac -encoding UTF-8 -d .compile-check src/Main/*.java src/entity/*.java
```

Kết quả kiểm tra:

```text
EXIT_CODE=0
```

## 2. Lỗi đã phát hiện

### Lỗi 1: Đường dẫn ảnh chỉ kiểm tra classpath

Code cũ dùng:

```java
idleSheet = ImageIO.read(getClass().getResourceAsStream("/player/Idle.png"));
```

Trong project, ảnh nằm tại:

```text
res/player/Idle.png
```

Thư mục `res` không tự động trở thành classpath chỉ vì nó nằm trong project. Nếu chạy với classpath chỉ chứa các file `.class`, `getResourceAsStream("/player/Idle.png")` sẽ không tìm thấy ảnh và trả về `null`.

### Lỗi 2: Không xử lý trường hợp resource trả về `null`

Khi resource không tồn tại, `getResourceAsStream()` trả về `null`. Code cũ truyền trực tiếp giá trị này vào `ImageIO.read(...)`. Việc đó có thể làm `Player` lỗi ngay trong constructor, trước khi `draw()` được gọi, nên model không thể hiển thị.

Lỗi này cũng không được xử lý đầy đủ bởi `catch (IOException)`, vì resource null không phải là một lỗi đọc file thông thường.

### Lỗi 3: Chưa kiểm tra kích thước sprite sheet

Code cắt ảnh thành các vùng `16x16` mà không kiểm tra ảnh có đủ kích thước hay không. Nếu model mới không đúng kích thước tối thiểu `64x64`, `getSubimage()` sẽ gây lỗi khi cắt frame.

## 3. Cách đã sửa trong `Player.java`

### Thêm cơ chế tìm ảnh dự phòng

Đã thêm method:

```java
private InputStream openPlayerImage() throws IOException
```

Method này thử classpath trước:

```java
InputStream classpathStream = getClass().getResourceAsStream("/player/Idle.png");
```

Nếu không tìm thấy, method dùng đường dẫn của project:

```java
Path filePath = Path.of("res", "player", "Idle.png");
if (Files.exists(filePath)) {
    return Files.newInputStream(filePath);
}
```

Nhờ vậy chương trình hoạt động khi chạy theo cấu trúc project hiện tại, đồng thời vẫn hỗ trợ các cách đóng gói tài nguyên thường dùng trong IDE.

### Đóng resource đúng cách

Ảnh được đọc bằng `try-with-resources`:

```java
try (InputStream imageStream = openPlayerImage()) {
    idleSheet = ImageIO.read(imageStream);
    // cắt frame...
}
```

Input stream sẽ tự động được đóng sau khi đọc xong ảnh.

### Kiểm tra ảnh trước khi cắt frame

Đã thêm kiểm tra ảnh đọc được:

```java
if (idleSheet == null) {
    throw new IOException("File Idle.png không phải là ảnh hợp lệ.");
}
```

Và kiểm tra kích thước tối thiểu:

```java
if (idleSheet.getWidth() < frameWidth * 4
        || idleSheet.getHeight() < frameHeight * 4) {
    throw new IOException("Idle.png phải có kích thước tối thiểu 64x64 pixel.");
}
```

Nếu ảnh thiếu hoặc sai định dạng, chương trình sẽ ghi thông báo rõ ràng thay vì lỗi không xác định khi cắt frame.

## 4. Cách cắt model hiện tại

Ảnh `Idle.png` được xem là sprite sheet có cấu trúc:

```text
4 cột  x  4 dòng
1 frame = 16 x 16 pixel
```

Các cột được gán như sau:

```text
Cột 0 -> downFrames
Cột 1 -> upFrames
Cột 2 -> leftFrames
Cột 3 -> rightFrames
```

Mỗi dòng là một frame animation. `spriteNum` chạy từ `0` đến `3`, còn `direction` quyết định nhóm frame được chọn để vẽ.

Khi vẽ, frame `16x16` được phóng lên kích thước ô game `32x32`:

```java
g2.drawImage(currentFrame, x, y, gp.tileSize, gp.tileSize, null);
```

## 5. Luồng hiển thị sau khi sửa

```text
GamePanel.setupGame()
    -> tạo Player
    -> Player.getPlayerImage()
    -> tìm Idle.png trong classpath hoặc res/player
    -> kiểm tra kích thước ảnh
    -> cắt thành các frame theo hướng
    -> game loop gọi Player.update()
    -> game loop gọi Player.draw()
    -> vẽ frame hiện tại lên tempScreen
    -> GamePanel.repaint() hiển thị tempScreen
```

## 6. File đã thay đổi

Chỉ sửa:

```text
src/entity/Player.java
```

Các file khác và các model khác trong `res/player` không bị thay đổi.

