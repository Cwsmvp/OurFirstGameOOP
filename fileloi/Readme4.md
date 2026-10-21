# Readme 4 - Sửa lỗi kết nối MouseHandler trong GamePanel

## 1. Kết quả sau khi sửa

Project đã biên dịch thành công bằng lệnh:

```powershell
javac -encoding UTF-8 -d .compile-check src/Main/*.java src/entity/*.java
```

Mã thoát sau khi biên dịch là `0`, nghĩa là các file Java hiện tại không còn lỗi cú pháp hoặc lỗi tham chiếu khiến chương trình không thể biên dịch.

Các file nguồn được kiểm tra:

- `src/Main/Main.java`
- `src/Main/GamePanel.java`
- `src/Main/KeyHandler.java`
- `src/Main/MouseHandler.java`
- `src/entity/Player.java`

## 2. Lỗi đã phát hiện

### Lỗi 1: Lệnh đăng ký mouse listener nằm ngoài phương thức

Ở cuối `GamePanel.java` có hai dòng:

```java
this.addMouseListener(mouseH);
this.addMouseMotionListener(mouseH);
```

Hai lệnh này nằm trực tiếp trong thân class, sau khi kết thúc phương thức `paintComponent()`. Java chỉ cho phép khai báo field, constructor, method hoặc block hợp lệ ở vị trí đó; không cho phép gọi method độc lập như hai dòng trên.

Vì vậy trình biên dịch báo các lỗi như:

```text
illegal start of type
';' expected
invalid method declaration; return type required
```

Đây là lỗi làm project không biên dịch được.

### Lỗi 2: `mouseH` chưa được khởi tạo đúng trong vòng đời của `GamePanel`

`setupGame()` truyền `mouseH` vào constructor của `Player`:

```java
player = new Player(this, keyH, mouseH);
```

Nhưng `mouseH` trước đó được khai báo và khởi tạo ở cuối class bằng cách không hợp lệ. Do đó việc đăng ký listener và việc truyền handler cho `Player` không được đặt trong một quy trình khởi tạo hợp lệ.

## 3. Cách đã sửa trong `GamePanel.java`

### Đưa `mouseH` thành field của class

Đã thay khai báo cũ bằng field cố định:

```java
private final MouseHandler mouseH;
```

Dùng `final` để thể hiện rằng `GamePanel` chỉ sử dụng một `MouseHandler` trong suốt vòng đời của panel.

### Khởi tạo và đăng ký listener trong constructor

Đã đưa các dòng sau vào constructor `GamePanel()`, sau khi panel được tạo:

```java
mouseH = new MouseHandler();
addMouseListener(mouseH);
addMouseMotionListener(mouseH);
```

Cách này bảo đảm rằng:

1. `mouseH` được khởi tạo trước khi được truyền cho `Player`.
2. `GamePanel` thực sự nhận được sự kiện click, nhấn và di chuyển chuột.
3. Các lệnh gọi method nằm trong một constructor hợp lệ.

### Xóa phần code sai ở cuối class

Đã xóa phần sau khỏi cuối `GamePanel.java`:

```java
public MouseHandler mouseH = new MouseHandler();
this.addMouseListener(mouseH);
this.addMouseMotionListener(mouseH);
```

Nếu giữ lại phần này thì sẽ vừa có khai báo trùng, vừa tiếp tục gây lỗi cú pháp.

## 4. Luồng khởi tạo sau khi sửa

```text
Main tạo GamePanel
    -> GamePanel tạo KeyHandler
    -> GamePanel tạo MouseHandler
    -> GamePanel đăng ký keyboard và mouse listener
    -> setupGame() tạo Player(this, keyH, mouseH)
    -> startGameThread() bắt đầu game loop
```

Nhờ đó `Player` nhận được các handler đã tồn tại, còn `GamePanel` chịu trách nhiệm đăng ký các listener với Swing.

## 5. Kiểm tra sau khi sửa

Đã biên dịch lại toàn bộ source bằng UTF-8:

```powershell
javac -encoding UTF-8 -d .compile-check src/Main/*.java src/entity/*.java
```

Kết quả:

```text
EXIT_CODE=0
```

Thư mục `.compile-check` chỉ được dùng làm thư mục tạm để kiểm tra biên dịch và đã được xóa sau khi kiểm tra.

## 6. Các file không cần thay đổi

`Main.java`, `KeyHandler.java`, `MouseHandler.java` và `Player.java` không có lỗi biên dịch cần sửa trong lần kiểm tra này. Logic di chuyển bằng phím, tăng tốc bằng `Shift`, giới hạn nhân vật trong màn hình và việc vẽ nhân vật vẫn được giữ nguyên.

