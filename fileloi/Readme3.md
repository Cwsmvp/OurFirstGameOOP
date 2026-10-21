# Readme 3 - Tách Player và kết nối với GamePanel

## 1. Kết quả sau khi sửa

`Player.java` đã được hoàn thiện và đặt trong `src/entity`. `GamePanel` hiện tạo
và sử dụng một đối tượng `Player` thay vì tự quản lý các biến `playerX`,
`playerY`. Nhân vật vẫn di chuyển bằng `W`, `A`, `S`, `D`, phím mũi tên và chạy
nhanh hơn khi giữ `Shift`.

Luồng hoạt động hiện tại là:

```text
Main tạo GamePanel
    -> GamePanel tạo Player(this, keyH) trong setupGame()
    -> KeyHandler lưu trạng thái phím
    -> game loop gọi GamePanel.update()
    -> Player.update() thay đổi vị trí
    -> Player.draw() vẽ nhân vật
```

---

## 2. Những thay đổi trong `Player.java`

### Đã thêm package và import

```java
package entity;

import Main.GamePanel;
import Main.KeyHandler;
```

Vì file nằm trong thư mục `src/entity`, package đúng là `entity`. `Player` dùng
`KeyHandler` để biết phím nào đang được nhấn.

### Đã thêm dữ liệu của nhân vật

`Player` tự lưu:

- `x`, `y`: vị trí góc trên bên trái.
- `speed`: tốc độ di chuyển.

Constructor của `Player` nhận `GamePanel` và `KeyHandler`:

```java
public Player(GamePanel gp, KeyHandler keyH)
```

Nhờ đó, Player có thể đọc phím và dùng `gp.tileSize`, `gp.GAME_WIDTH`,
`gp.GAME_HEIGHT`. Nhân vật bắt đầu tại `(100, 100)`, kích thước `32` và tốc độ
`4`.

### Đã thêm `update()` và `draw()`

- `update()` đọc trạng thái phím, đổi vị trí và giới hạn nhân vật trong màn hình.
- `draw()` vẽ nhân vật bằng `Graphics2D`.

Việc này giúp `Player` chịu trách nhiệm về hành vi và hình ảnh của chính nó,
còn `GamePanel` chỉ điều phối game loop.

---

## 3. Những thay đổi trong `GamePanel.java`

### Thêm đối tượng Player

```java
private Player player;
```

Trong `setupGame()`:

```java
player = new Player(this, keyH);
```

Trong game loop, `GamePanel` gọi:

```java
player.update();
player.draw(g2);
```

Các biến cũ `playerX`, `playerY`, `PLAYER_SIZE` và phần xử lý di chuyển trực
tiếp trong `GamePanel` đã được bỏ vì chúng thuộc về `Player`.

---

## 4. Vì sao cần gọi `setupGame()` trước khi chạy thread?

`player` chỉ được tạo trong `setupGame()`. `Main.java` gọi method này trước
`startGameThread()`, nên game loop luôn có nhân vật để cập nhật và vẽ.

Trong code cũng có kiểm tra `player != null` để tránh lỗi
`NullPointerException` nếu `update()` hoặc vẽ được gọi quá sớm.

`GamePanel` cung cấp kích thước ô nhân vật bằng:

```java
public final int tileSize = 32;
```

`Player.draw()` dùng `gp.tileSize` để vẽ hình vuông, còn `Player.update()` dùng
kích thước màn hình từ `GamePanel` để không cho nhân vật đi ra ngoài màn hình.

---

## 5. Cách biên dịch

Từ thư mục gốc project, có thể biên dịch bằng:

```powershell
javac -encoding UTF-8 -d out src/Main/*.java src/entity/*.java
```

Chạy chương trình bằng:

```powershell
java -cp out Main.Main
```

---

## 6. Bài học chính

- `GamePanel` quản lý cửa sổ, game loop và thứ tự gọi các thành phần.
- `Player` quản lý vị trí, di chuyển và cách vẽ nhân vật.
- `KeyHandler` chỉ nhận và lưu trạng thái bàn phím.
- Một class nên chịu trách nhiệm cho phần dữ liệu và hành vi liên quan trực tiếp
  đến nó.
- `import entity.Player;` là dòng kết nối `Player` với `GamePanel`.
