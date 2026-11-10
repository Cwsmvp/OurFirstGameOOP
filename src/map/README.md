# Bản đồ (package `map`)

Toàn bộ phần bản đồ của game nằm gọn trong thư mục `src/map/`, không sửa file nào của nhóm khác. Mọi hình vẽ đều vẽ bằng code (không cần thêm ảnh vào `res/`), theo phong cách pixel khối to, 16 điểm ảnh mỗi ô.

Có gì trong bản đồ:

- 5 màn theo thứ tự: Hầm mộ Halloween (vàng cam), Lâu đài rừng rậm (xanh lá), Lâu đài dưới biển (xanh biển), Hầm phù thủy (tím), Tim núi lửa (đỏ).
- Mỗi màn có sảnh (nơi xuất hiện, không có quái), 4–5 phòng đánh và phòng boss có cổng sang màn sau.
- Khi nhân vật qua hẳn ngưỡng cửa phòng chưa dọn, mọi lối ra đóng lại và chặn cả di chuyển lẫn đạn. `onRoomEnter` báo nhóm quái thả quái; chỉ khi quái chết hết và gọi `clearRoom()` thì cửa mở, ấn khóa tan ra và hiện thông báo hoàn thành. Boss màn 5 giữ khóa suốt cả 3 pha. Sảnh và phòng đã dọn luôn mở. Chỉ một phòng được giao chiến tại một thời điểm; nhân vật không bị kẹp khi còn đứng giữa ngưỡng cửa. Bản đồ không thả đồ: nhóm vật phẩm tự thả đồ qua `onRoomCleared`.
- Cửa theo chủ đề: mặt quỷ và bụi/tàn lửa (hầm mộ); golem rêu, dây leo và lá (rừng); thần biển, nước và bong bóng (biển); mắt ma thuật và tia phép tím (phù thủy); tượng quỷ giương/hạ kiếm chéo, khói và tàn lửa (núi lửa). Cửa hai bên dùng khối đá trượt có cùng màu và hiệu ứng. Vòng ấn cùng màu màn xuất hiện khi khóa và lan ra rồi biến mất lúc mở; khung cửa trang trí vẫn giữ lại.
- Bản đồ không vẽ nhân vật. Nhóm nhân vật vẽ nhân vật giữa `draw` và `drawOverlay`.
- Có vật cản (chặn cả đạn hoặc cho đạn bay xuyên qua), đồ trang trí bắn vỡ được, đồ treo tường lắc khi trúng đạn, sinh vật nhỏ chạy quanh (cua bị bắn thì lật ngửa, ếch nhảy xuống nước, cá sấu lặn), đồ vật phản ứng khi bị bắn (Dracula nhỏ quay đầu nhìn theo người chơi ở màn 1; ở màn 3 con trai khổng lồ mở vỏ, tượng tiên cá hát, mũ lặn có bạch tuộc, khẩu pháo bắn đạn ngang phòng), thùng TNT nổ theo kiểu riêng của từng màn, tháp độc ở màn 4, dung nham trào lên ở màn 5, cùng bóng tối, đuốc sáng và sương che phòng chưa khám phá.

Tất cả đi qua đúng một lớp là `GameMap`. Các lớp khác trong package là phần bên trong, nhóm không cần đụng tới.

## Biên dịch

`src/map/` tự được biên dịch cùng `src/` bằng lệnh build quen thuộc của dự án, không cần thêm gì:

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem src -Recurse -Filter *.java).FullName
```

## Gắn vào game (GamePanel)

Mọi tọa độ trong `GameMap` đều là pixel của game, cùng đơn vị với vị trí nhân vật, và tính ở **tâm** nhân vật. Một ô bản đồ rộng đúng `tileSize` pixel.

```java
import map.GameMap;

// 1. Tạo bản đồ một lần (ví dụ trong constructor của GamePanel)
GameMap map = new GameMap(tileSize);          // tileSize của game, ví dụ 48
player.x = map.getSpawnX();                   // tâm nhân vật
player.y = map.getSpawnY();

// 2. Trong update() của mỗi bước thời gian
double[] p = map.move(player.x, player.y, dx, dy, playerRadius); // đi có va chạm, trượt theo tường
player.x = p[0];
player.y = p[1];
map.update(dt, player.x, player.y);           // dt tính bằng giây, ví dụ 1.0 / 60

// 3. Trong paintComponent(): vẽ bản đồ trước, rồi nhân vật và quái, rồi lớp bóng tối sau cùng
double camX = player.x - getWidth() / 2.0;    // mép trái màn hình trong tọa độ bản đồ
double camY = player.y - getHeight() / 2.0;
map.draw(g2, camX, camY, getWidth(), getHeight());
// ... vẽ nhân vật, quái, đạn với vị trí màn hình = (x - camX, y - camY) ...
map.drawOverlay(g2, camX, camY, getWidth(), getHeight());
map.drawMinimap(g2, getWidth() - 230, 10, 220, 140); // tùy chọn
```

Nếu nhân vật đang lưu tọa độ góc trên trái thay vì tâm, hãy cộng thêm nửa kích thước nhân vật khi gọi các hàm trên.

### Đạn và vũ khí (nhóm vũ khí)

```java
// với mỗi viên đạn, ở mỗi bước bay (mỗi bước không quá khoảng 8 pixel)
if (map.hitByBullet(bullet.x, bullet.y, damage)) {
    bullet.dead = true;                       // trúng tường, vật cản hoặc đồ vật
}
map.damageArea(x, y, radius, damage);         // đòn chém hoặc vụ nổ của vũ khí: làm vỡ đồ trong vòng tròn
```

Vật cản loại bắn xuyên (hàng rào, bụi gai, dây leo, kệ sách) để đạn bay qua, nên `hitByBullet` trả về `false` ở đó. Nếu chỉ muốn hỏi mà không làm vỡ gì, dùng `map.blocksBullet(x, y)`.

### Quái (nhóm quái)

```java
map.setAutoClear(false);                      // khi đã có quái thật: phòng chỉ tính là dọn xong khi quái chết hết
// khi người chơi vào phòng, onRoomEnter(room) được gọi (xem MapHooks bên dưới)
List<double[]> spots = map.getSpawnPoints(room, 6); // chỗ trống trong phòng để thả quái
double[] q = map.move(monster.x, monster.y, mdx, mdy, monsterRadius); // quái đi cũng có va chạm
map.clearRoom();                              // gọi khi quái trong phòng chết hết
```

Boss màn 5 có 3 pha, nên cần gọi `clearRoom()` 3 lần. Mỗi lần gọi, vành dung nham tiến vào gần hơn và hai cột đá sụp.

### Nối các nhóm khác qua MapHooks

Bản đồ chỉ quyết định **ở đâu và khi nào** có chuyện xảy ra. Còn chuyện đó tác động gì lên nhân vật, quái, vật phẩm thì do nhóm tương ứng viết. Chỉ cần viết những hàm mình dùng, các hàm còn lại đã có sẵn bản rỗng.

```java
map.setHooks(new MapHooks() {
    @Override public void onRoomEnter(Room room) { monsters.spawnFor(room, map.getSpawnPoints(room, 6)); }
    @Override public void onRoomCleared(Room room) { items.dropReward((room.getTileX() + room.getTileWidth() / 2.0) * tileSize, (room.getTileY() + room.getTileHeight() / 2.0) * tileSize); }
    @Override public void damagePlayer(int amount, String source) { player.hurt(amount); }
    @Override public void poisonPlayer(double seconds, String source) { player.poison(seconds); }
    @Override public void slowPlayer(double seconds, String source) { player.slow(seconds); }
    @Override public void damageMonstersInRadius(double x, double y, double r, int amount, String source) { monsters.hurtIn(x, y, r, amount); }
    @Override public void onLevelChange(int level) { player.x = map.getSpawnX(); player.y = map.getSpawnY(); }
    @Override public void onMessage(String text) { ui.toast(text); }
});
```

| Hook | Khi nào được gọi | Nhóm |
| --- | --- | --- |
| `onRoomEnter(room)` | Người chơi đã vào hẳn phòng đánh, mọi lối ra đã khóa | Quái |
| `onRoomCleared(room)` | Phòng đã dọn: nhóm vật phẩm thả đồ ở đây | Vật phẩm |
| `onPropBreak(kind, x, y)` | Một đồ trang trí bị vỡ | Hiệu ứng / âm thanh |
| `onExplosion(x, y, radius, source)` | Thùng TNT nổ, đạn pháo màn 3 nổ | Hiệu ứng / âm thanh |
| `damagePlayer(amount, source)` | Nổ TNT, trúng đạn pháo màn 3, đứng trên dung nham (tối đa mỗi 0,7 giây một lần) | Nhân vật |
| `poisonPlayer(seconds, source)` | Mây tháp độc, vũng độc (gọi lại mỗi giây khi còn đứng trong đó, nên coi là gia hạn chứ không cộng dồn) | Nhân vật |
| `slowPlayer(seconds, source)` | Gai do thùng nổ ở màn 2 | Nhân vật |
| `damageMonstersInRadius(x, y, r, amount, source)` | Vụ nổ trúng quái quanh đó | Quái |
| `onLevelChange(level)` | Đi qua cổng, màn mới đã tạo: đưa nhân vật về `getSpawnX/Y` | Nhân vật |
| `onGameFinished()` | Đi qua cổng của màn cuối | Giao diện |
| `onMessage(text)` | Câu thông báo ngắn bằng tiếng Việt, ví dụ "Boss đã gục. Cổng sang màn mới đã xuất hiện" | Giao diện |

## Các hàm khác của GameMap

| Hàm | Ý nghĩa |
| --- | --- |
| `loadLevel(level)`, `loadLevel(level, seed)` | Tạo màn 0..4 (cùng seed thì ra cùng bản đồ, tiện khi báo lỗi) |
| `getLevel()`, `getLevelName()`, `getSeed()` | Màn hiện tại |
| `getWidth()`, `getHeight()`, `getTileSize()` | Kích thước bản đồ (pixel) |
| `canStand(x, y, r)`, `isWalkableTile(col, row)` | Hỏi chỗ đó có đứng được không |
| `getCurrentRoom()`, `getActiveRoom()`, `getRoomAt(x, y)`, `getRooms()` | Thông tin phòng (`Room`: loại, ô, trạng thái) |
| `getClearedRooms()` | Số phòng đã dọn trong màn |
| `isPortalOpen()`, `getBossPhase()` | Cổng sang màn sau, pha boss |
| `resetActiveRoom()` | Người chơi gục: đặt lại phòng đang đánh để thử lại |
| `setAutoClear`, `setFog`, `setDarkness`, `setNoclip` | Các công tắc: tự dọn phòng khi chưa có quái, sương mù, bóng tối, chế độ xuyên tường để kiểm tra |

## Danh sách file

Mọi file đều nằm trong `src/map/`.

| File | Nội dung |
| --- | --- |
| `GameMap.java` | Lớp duy nhất các nhóm dùng: tạo màn, va chạm, đạn, phòng, vẽ |
| `MapHooks.java` | Chỗ nối sang các nhóm khác |
| `Room.java` | Phòng: loại, ô, trạng thái |
| `LevelGen.java`, `Level.java`, `Prop.java`, `Theme.java` | Sinh bản đồ, dữ liệu màn, đồ vật, màu từng màn |
| `TilePainter.java`, `Sprites.java`, `MapRenderer.java`, `Spr.java`, `Pix.java`, `Util.java` | Vẽ pixel bằng code |
| `StaticLighting.java`, `LightmapScaler.java` | Cache ánh sáng cố định theo vùng; nội suy lightmap 4 lần và ghép ảnh đúng kích thước màn hình |
| `Clusters.java`, `ClusterArt.java` | Các cụm vật cản lớn giữa phòng (bia mộ, bụi tre, rạn san hô, kệ sách, đá núi lửa) |
| `Gates.java`, `XBarrel.java` | Cửa đá trượt của từng màn, thùng TNT và vụ nổ theo màn |
| `WallDeco.java`, `Lamps.java` | Đồ treo tường (tranh, cờ, khiên, đầu hươu, vòi dung nham…), đuốc, chậu lửa, nến |
| `Decals.java`, `Ponds.java` | Chi tiết trên sàn từng màn, hồ thủy triều màn 3 |
| `HdProps.java` | Đồ vật chi tiết cao (vẽ gấp đôi độ phân giải): quan tài có ma, nồi bí ngô, tượng hiệp sĩ, đá rễ cây, hải quỳ, sao biển, chổi, quả cầu pha lê, đe rèn, quặng hồng ngọc, tượng quỷ trong vòng dung nham |
| `Ambient.java` | Sinh vật trang trí: ma, dơi, đom đóm, cá sấu, ếch, cua, đàn cá, sứa, cá kiếm, sách bay, linh hồn lửa, tàn lửa; bắn vào rạn san hô làm sinh vật chui ra |
| `Curios.java` | Đồ vật bắn vào thì phản ứng: Dracula nhỏ (màn 1); con trai khổng lồ, tượng tiên cá, đống vàng chìm (chỉ trang trí, không phải phần thưởng), mũ lặn, khẩu pháo, mỏ neo, xác tàu (màn 3) |
| `Cv.java` | Bút vẽ hình vector ở độ phân giải pixel |

## Kiểm tra khóa phòng

`Room.isLocked()` phản ánh trạng thái khóa hiện tại. Khóa có hiệu lực ngay khi trận đấu bắt đầu; lớp ấn sáng thể hiện mặt phẳng va chạm trong lúc khối cửa đang hạ. Khi hoàn thành, va chạm được gỡ ngay trong lúc cửa trượt lên và ấn sáng tan ra. `resetActiveRoom()` cũng gỡ khóa để có thể thử lại.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1 -BuildOnly
javac -encoding UTF-8 -cp 'out;res' -d out test/RoomGateIntegrationCheck.java test/MapIntegrationCheck.java
java '-Djava.awt.headless=true' -cp 'out;res' map.RoomGateIntegrationCheck
java '-Djava.awt.headless=true' -cp 'out;res' MapIntegrationCheck
```

Kiểm tra ngưỡng cửa không kẹp người, mọi ô cửa chặn cơ thể/đạn khi khóa, di chuyển nhanh không xuyên cửa, không mở trận khác khi còn giao chiến, hiệu ứng đóng/mở từng chủ đề, hoàn thành phòng, các pha boss và reset. Ảnh đối chiếu 5 chủ đề ở `out/room-gates.png`; ảnh mở cửa và cửa bên ở `out/room-gate-opening-level-*.png` và `out/room-gate-side-level-*.png`.

## Kiểm tra ánh sáng

Lightmap dùng alpha premultiplied và nội suy bilinear, giữ viền sáng mềm. Cache có tối đa 48 vùng, mỗi vùng 128×128 pixel lightmap cùng viền đệm để camera di chuyển không lộ đường nối. Cache tạo lại khi đổi màn hoặc tỉ lệ vẽ. Đuốc nhấp nháy, sinh vật phát sáng, đồ vật có thể phá, cổng và hiệu ứng vẫn cập nhật từng khung; vị trí sáng của cụm tinh thể được lấy sau khi hình cụm đã tạo.

Chạy từ thư mục gốc, không mở cửa sổ:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1 -BuildOnly
javac -encoding UTF-8 -cp 'out;res' -d out test/LightingIntegrationCheck.java
java '-Djava.awt.headless=true' -cp 'out;res' map.LightingIntegrationCheck
```

Kiểm tra đối chiếu nội suy với Java2D (sai số tối đa 2/255 mỗi kênh), đường nối cache ở tọa độ camera lẻ và âm, thay nguồn sáng/tỉ lệ vẽ, loại bỏ rồi tái tạo cache, nguồn sáng biến mất khi phá đồ, ánh sáng cổng mới mở, kích thước viewport lẻ, sương mù và tải cả 5 màn.
