# Ghi chú sửa lỗi

## Kết quả

Đã sửa `src/Main/Main.java` và `src/Main/GamePanel.java` để project biên dịch được
và mở được cửa sổ game Swing với game loop 60 FPS.

## Những lỗi đã sửa

### `Main.java`

- Đưa việc tạo `JFrame` vào `SwingUtilities.invokeLater`, đúng cách dùng Swing.
- Xóa `gamePanel.config.loadConfig()` và `fullScreenOn` vì project chưa có `config`
  hoặc biến `fullScreenOn`.
- Giữ lại thứ tự khởi tạo: tạo cửa sổ, thêm panel, `pack`, hiển thị cửa sổ, khởi tạo
  game và chạy thread.

### `GamePanel.java`

- Sửa lỗi chính tả và tên biến không thống nhất: `gameHeigth` thành `gameHeight`.
- Khai báo đúng kích thước game (`GAME_WIDTH`, `GAME_HEIGHT`) thay cho các biến chưa tồn tại
  `windowWidth`, `windowHeigth` và `gameHeight`.
- Sửa `gamThread` thành `gameThread` và khai báo thread.
- Bổ sung các method còn thiếu: `setupGame`, `update`, `drawToTempScreen`, `drawToWindow`
  và `paintComponent`.
- Sửa dấu ngoặc của game loop: phần `update` và vẽ trước đây nằm ngoài `while`, nên không
  được chạy đúng.
- Thêm cờ `running` để thread chạy ổn định và không bị khởi động nhiều lần.
- Thêm xử lý ngủ theo thời gian frame để giữ tốc độ khoảng 60 FPS.
- Vẽ buffer tạm lên `JPanel` bằng `paintComponent`; hiện tại nhân vật mẫu là hình vuông trắng.

## Bạn sai ở đâu

1. Dùng nhiều tên biến chưa khai báo hoặc viết sai tên.
2. Gọi các thành phần (`config`, `fullScreenOn`) chưa được tạo trong project.
3. Gọi method chưa tồn tại.
4. Đặt sai dấu ngoặc trong `run()`, làm game loop không bao quanh phần cập nhật và vẽ.
5. Tạo giao diện Swing trực tiếp trong `main` thay vì trên Event Dispatch Thread.

## Ghi chú

Đây là bản khung chạy được. Phần `update()` hiện chưa có điều khiển nhân vật; có thể thêm
keyboard input, bản đồ và va chạm vào method này ở bước tiếp theo.
