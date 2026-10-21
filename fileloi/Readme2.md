# Readme 2 - Phân tích lỗi và cách học

## 1. Kết quả sau khi sửa

Project trong `src/Main` đã biên dịch được. Hình vuông màu trắng di chuyển bằng
`W`, `A`, `S`, `D` hoặc các phím mũi tên.

Luồng hoạt động hiện tại là:

```text
Main tạo cửa sổ
    -> GamePanel nhận bàn phím
    -> KeyHandler ghi nhớ phím đang được nhấn
    -> game loop gọi update()
    -> update() đổi playerX/playerY
    -> vẽ lại hình vuông
```

---

## 2. Lỗi trong `GamePanel.java`

### Lỗi 1: Đặt câu lệnh trực tiếp trong thân class

Code cũ có dạng:

```java
KeyHandler keyH = new KeyHandler();
this.addKeyListener(keyH);
this.setFocusable(true);
```

Khai báo biến ở thân class là hợp lệ, nhưng hai câu lệnh `this.addKeyListener(...)`
và `this.setFocusable(...)` không được đặt trực tiếp như vậy. Java chỉ cho phép
câu lệnh thực thi nằm trong constructor, method hoặc một block khởi tạo.

Vì vậy compiler thường báo lỗi kiểu:

```text
illegal start of type
```

hoặc:

```text
<identifier> expected
```

### Cách sửa

Đưa chúng vào constructor:

```java
private final KeyHandler keyH;

public GamePanel() {
    keyH = new KeyHandler();
    addKeyListener(keyH);
    setFocusable(true);
}
```

### Bài học

- Khai báo biến: đặt ở trong class.
- Khởi tạo và thực hiện hành động: đặt trong constructor hoặc method.
- `addKeyListener` là hành động, nên phải được gọi trong constructor/method.

---

### Lỗi 2: Có hai method `update()` và một method nằm sai cấu trúc

Code cũ đã có một method:

```java
private void update() {
    // code cũ
}
```

Sau đó lại thêm một method `update()` khác ở cuối file. Ngoài việc bị trùng tên,
phần method thứ hai còn bị đặt sau dấu `}` kết thúc class hoặc lẫn với các câu lệnh
khác.

Một class có thể có nhiều method cùng tên nếu tham số khác nhau, gọi là
overloading. Nhưng hai method `update()` không có tham số là giống hệt nhau,
nên Java không biết phải dùng method nào.

### Cách sửa

Chỉ giữ một method `update()` hợp lệ:

```java
private void update() {
    if (keyH.upPressed) {
        playerY -= playerSpeed;
    }
    if (keyH.downPressed) {
        playerY += playerSpeed;
    }
    if (keyH.leftPressed) {
        playerX -= playerSpeed;
    }
    if (keyH.rightPressed) {
        playerX += playerSpeed;
    }
}
```

### Bài học

Hãy kiểm tra các dấu `{` và `}` theo cặp. Một method phải có dạng:

```java
class TenClass {
    void tenMethod() {
        // câu lệnh
    }
}
```

Nên thụt lề code để dễ nhìn ra dấu ngoặc bị sai.

---

### Lỗi 3: Sai tên method `keyPressed`

Code cũ viết:

```java
public void KeyPressed(KeyEvent e)
```

Tên đúng phải là:

```java
public void keyPressed(KeyEvent e)
```

Java phân biệt chữ hoa và chữ thường. `KeyPressed` và `keyPressed` là hai tên
khác nhau hoàn toàn.

Vì class dùng `implements KeyListener`, method phải giống chính xác method trong
interface `KeyListener`. Nhờ `@Override`, compiler sẽ phát hiện lỗi này.

Lỗi thường nhận được là:

```text
method does not override or implement a method from a supertype
```

### Bài học về `@Override`

`@Override` nói với Java rằng method này phải ghi đè một method có sẵn. Đây là
công cụ giúp phát hiện lỗi viết sai tên, sai chữ hoa/thường hoặc sai tham số.

---

### Lỗi 4: Chưa kết nối `KeyHandler` với `GamePanel`

`KeyHandler` chỉ là nơi nhận sự kiện bàn phím. Nếu không có:

```java
addKeyListener(keyH);
```

thì `KeyHandler` không nhận được phím nào. Nếu không có:

```java
setFocusable(true);
```

thì `GamePanel` có thể không được phép nhận focus bàn phím.

Trong `Main`, sau khi cửa sổ hiển thị, ta gọi thêm:

```java
gamePanel.requestFocusInWindow();
```

Lệnh này yêu cầu bàn phím gửi sự kiện tới `GamePanel`.

---

## 3. Lỗi trong `KeyHandler.java`

### Vì sao cần hai method `keyPressed` và `keyReleased`?

- `keyPressed`: chạy một lần khi người chơi nhấn phím.
- `keyReleased`: chạy khi người chơi thả phím.

Ta không di chuyển ngay trong `keyPressed`. Thay vào đó, ta lưu trạng thái:

```java
upPressed = true;
```

Khi thả phím:

```java
upPressed = false;
```

Sau đó `update()` kiểm tra trạng thái này 60 lần mỗi giây. Cách này giúp chuyển
động liên tục và mượt hơn việc chỉ di chuyển một lần mỗi lần nhấn phím.

### Vì sao dùng `switch`?

Có thể dùng nhiều câu `if`, nhưng `switch` giúp nhóm các phím điều khiển rõ ràng:

```java
case KeyEvent.VK_W:
case KeyEvent.VK_UP:
    upPressed = true;
    break;
```

Hai phím `W` và mũi tên lên cùng thực hiện một hành động. `break` kết thúc nhánh
đang xử lý, tránh chạy nhầm sang nhánh tiếp theo.

---

## 4. Vì sao hình vuông không được đi ra ngoài màn hình?

Nếu chỉ viết:

```java
playerX += playerSpeed;
```

thì `playerX` sẽ tiếp tục tăng mãi. Hình vuông sẽ biến mất khỏi màn hình.

Code sửa dùng giới hạn:

```java
playerX = Math.max(0, Math.min(playerX, GAME_WIDTH - PLAYER_SIZE));
playerY = Math.max(0, Math.min(playerY, GAME_HEIGHT - PLAYER_SIZE));
```

Giải thích dòng đầu:

1. `Math.min(...)` không cho tọa độ lớn hơn cạnh phải.
2. `Math.max(0, ...)` không cho tọa độ nhỏ hơn cạnh trái.
3. Trừ `PLAYER_SIZE` vì `playerX`, `playerY` là góc trên bên trái của hình vuông.

---

## 5. Vì sao game loop gọi được `update()`?

Trong `run()`:

```java
while (running) {
    update();
    drawToTempScreen();
    drawToWindow();
}
```

- `update()` thay đổi dữ liệu game.
- `drawToTempScreen()` vẽ dữ liệu mới vào ảnh tạm.
- `drawToWindow()` gọi `repaint()` để Swing vẽ ảnh lên cửa sổ.

Nếu đặt `update()` ngoài `while`, nó chỉ chạy một lần hoặc không chạy đúng. Vì vậy
dấu ngoặc của game loop rất quan trọng.

---

## 6. Những điều cần nhớ khi tự viết tiếp

- Tên method override phải giống tuyệt đối, kể cả chữ hoa/thường.
- Mọi câu lệnh phải nằm trong constructor, method hoặc block hợp lệ.
- Mỗi dấu `{` cần có một dấu `}` tương ứng.
- Dữ liệu game nằm trong `update()`; hình ảnh nằm trong phần vẽ.
- Hằng số như `PLAYER_SIZE` và `playerSpeed` giúp chỉnh game dễ hơn.
- Khi thêm tính năng, nên biên dịch sau từng thay đổi nhỏ để biết lỗi nằm ở đâu.

## 7. Các phím điều khiển

| Phím | Hành động |
|---|---|
| `W` hoặc mũi tên lên | Đi lên |
| `S` hoặc mũi tên xuống | Đi xuống |
| `A` hoặc mũi tên trái | Đi sang trái |
| `D` hoặc mũi tên phải | Đi sang phải |

Muốn đổi tốc độ, chỉnh giá trị `playerSpeed` trong `GamePanel.java`.
