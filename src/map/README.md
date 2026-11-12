# Bản đồ (package `map`)

Toàn bộ phần bản đồ của game nằm gọn trong thư mục `src/map/`, không sửa file nào của nhóm khác. Mọi hình vẽ đều vẽ bằng code (không cần thêm ảnh vào `res/`), theo phong cách pixel khối to, 16 điểm ảnh mỗi ô.

Có gì trong bản đồ:

- 5 màn theo thứ tự: Hầm mộ Halloween (vàng cam), Lâu đài rừng rậm (xanh lá), Lâu đài dưới biển (xanh biển), Hầm phù thủy (tím), Tim núi lửa (đỏ).
- Mỗi màn có sảnh (nơi xuất hiện, không có quái), 4–5 phòng đánh và phòng boss có cổng sang màn sau.
- Không có phòng khóa: cửa đá chỉ trượt lên khi người chơi tới gần và hạ xuống sau lưng, không bao giờ khóa, kể cả phòng boss. Các phòng chia nhánh, nên người chơi may mắn có thể tới boss sớm, còn đi nhầm nhánh thì phải quay lại. Khi người chơi vào phòng, bản đồ báo `onRoomEnter` để nhóm quái thả quái; khi quái chết hết thì gọi `clearRoom()`. Bản đồ không thả đồ: nhóm vật phẩm tự thả đồ qua `onRoomCleared`.
- Bản đồ không vẽ nhân vật. Nhóm nhân vật vẽ nhân vật giữa `draw` và `drawOverlay`.
- Có vật cản (chặn cả đạn hoặc cho đạn bay xuyên qua), đồ trang trí bắn vỡ được, đồ treo tường lắc khi trúng đạn, sinh vật nhỏ chạy quanh (cua bị bắn thì lật ngửa, ếch nhảy xuống nước, cá sấu lặn), đồ vật phản ứng khi bị bắn (Dracula nhỏ quay đầu nhìn theo người chơi ở màn 1; ở màn 3 con trai khổng lồ mở vỏ, tượng tiên cá hát, mũ lặn có bạch tuộc, khẩu pháo bắn đạn ngang phòng), thùng nổ có nhiều kiểu nổ theo chủ đề từng màn và nổ dây chuyền, tủ sách ba loại ở màn 4, tháp độc ở màn 4, dung nham trào lên ở màn 5, cùng bóng tối, đuốc sáng và sương che phòng chưa khám phá.

Đồ hoạ và hiệu ứng:

- Ánh sáng như bản demo nhưng mượt hơn. Trong phòng sáng tối đa (sảnh sáng hơn chút). Ra đường nối thì vùng sáng quanh người chơi thu lại khoảng 70% màn hình, trời tối hơn, như đi vào hầm, và đuốc, nến, đèn lồng (màn 4), chậu lửa (màn 5) dọc đường soi lối đi. Mọi chuyển đổi đều chuyển dần, không giật.
- Ở trong phòng chỉ thấy phòng đó và đúng các cánh cửa của nó: phần tường nằm cạnh cửa và mọi thứ bên ngoài đều tối hẳn, kể cả khi cửa đang mở. Đứng ở đường nối thì vẫn thấy các phòng, nhưng phòng chỉ sáng khoảng 50% so với lúc đứng trong phòng.
- Khi đi từ phòng ra đường nối hoặc từ đường nối vào phòng, ánh sáng lan ra theo từng ô pixel (từng khối vuông bật sáng dần từ chỗ vừa bước vào), không loang mượt.
- Tủ sách chỉ có ở màn 4. Tủ sách và vạc độc là hai vật riêng, không bao giờ đứng chồng lên nhau. Vạc chặn cả đạn lẫn đường đi. Tủ sách có ba loại: khoảng 50% là tủ đặc (đạn không xuyên, không vỡ), 25% bắn nhiều phát thì vỡ, 25% có các quyển sách lòi ra, bắn vào thì sách rơi xuống sàn kèm hiệu ứng.
- Thùng nổ có nhiều kiểu theo chủ đề từng màn. Kiểu nổ của mỗi thùng nhìn nắp thùng là biết. Màn 1: nổ thường có dơi bay ra, hoặc văng ra chùm bí ngô nhỏ nảy đi rồi nổ lần lượt. Màn 2 (đều làm chậm): hoa ăn thịt màu đỏ chồm dậy đớp hai lần, gây sát thương và làm chậm một vùng, hoặc dây gai bò ra xung quanh làm chậm. Màn 3: bạch tuộc vung xúc tu đập hai đợt, hoặc đinh ba của thần biển cắm xuống toả sét ra xung quanh; vùng sắp bị đánh luôn được báo trước bằng màu đỏ để người chơi né. Màn 4: văng ra 3 lọ độc dược xanh lá, mỗi lọ rơi xuống vỡ thành vũng độc và văng tiếp 3 viên nhỏ màu khác. Màn 5: núi lửa phun, dung nham rơi xuống 10 ô ngẫu nhiên trong bán kính 3 ô (ô sắp bị rơi trúng được báo trước). Ở màn 3 và màn 4 vẫn có một số thùng nổ thường.
- Nổ dây chuyền: thùng nằm trong tầm nổ của thùng khác sẽ nổ theo. Một số thùng được đặt sát nhau thành cặp để tạo chuỗi nổ.
- Thùng nổ thường (chỉ có vụ nổ và sóng xung kích) đẩy lùi người chơi ra xa tâm nổ một chút. Thùng có kiểu nổ đặc biệt thì không có sóng xung kích, không đẩy.
- Đường nối có chủ đề riêng. Màn 2: lối đi như lạc vào rừng, dây leo phủ tường, cây mọc sát tường, rễ cây, dương xỉ, nấm và lá rơi. Màn 3: con sông chảy giữa đường nối. Màn 4: tranh phù thủy treo tường (mắt trong tranh loé sáng), vòng phép xoay trên sàn, đốm lửa phép bay lượn. Màn 5: rìu, lưỡi hái, lưỡi dao chém, móc sắt, lồng sắt treo dọc tường như lối vào địa ngục, sàn có các khe nứt chảy dung nham.
- Chi tiết bí mật (easter egg): mỗi màn có một cảnh đặc biệt nằm ở một góc của một phòng thường, chỉ để ngắm, không gây sát thương và không thả đồ. Màn 1: bá tước Dracula đứng cạnh quan tài dựng đứng; lại gần hoặc bắn vào thì ông ta hoá dơi chui vào quan tài và đóng nắp, đi xa thì bước ra lại. Một phòng khác treo tranh Dracula, mắt trong tranh dõi theo người chơi. Màn 2: thanh kiếm cắm trong tảng đá phủ rêu, loé sáng khi có người tới gần. Màn 3: thần biển Poseidon ngồi trên ngai vỏ sò, tay cầm đinh ba; lại gần thì mắt ông sáng lên và ông nện đinh ba xuống sàn. Màn 4: bà phù thủy đứng khuấy vạc, lần lượt thả ếch, con mắt, nấm, xương vào vạc, mỗi lần thả thì nước trong vạc đổi màu và bốc khói. Màn 5: thợ rèn địa ngục quai búa lên lưỡi kiếm nóng đỏ đặt trên đe, bên cạnh là lò nung vũ khí và giá để kiếm.
- Mọi thứ chuyển động mượt và liên tục. Tre, rong biển, cỏ, hải quỳ và cây trong chậu luôn lay theo gió (vẽ gấp đôi độ phân giải nên lay từng chút một, không nhảy ô); bắn vào thì quật mạnh. Tán cây màn 2 đung đưa, cá bơi và cua bò trong rong. Lá thu và bụi vàng (màn 1), lá xanh và phấn hoa (màn 2), bọt nước (màn 3), bào tử độc phát sáng (màn 4), tro rơi và tàn lửa bay lên (màn 5) trôi trong không khí. Đây là hạt bay thật, không phải lớp phủ màu.
- Màn 5: hai tượng quỷ gác cửa nhấc kiếm lên khi người chơi tới gần và bổ kiếm xuống khi người chơi đi xa. Hai lưỡi kiếm va nhau loé sáng, toé tia lửa, có vòng sóng xung kích và rung màn. Kiếm nảy lại rồi mới nằm yên, và tia lửa còn bắn ra khi hai lưỡi kiếm miết vào nhau.
- Màn 3: 2–3 đài phun nước mỗi màn, đặt trong phòng vừa và phòng lớn. Đài có bể đá, bát vỏ sò, vòi phun trên viên ngọc phát sáng, mặt nước gợn sóng và đồng xu dưới đáy. Đài toả sáng xanh nhẹ. Bắn vào thì nước vọt mạnh và văng ra sàn. Đài chặn đường đi (đi vòng quanh, luôn chừa lối rộng) và chặn đạn.
- Vụ nổ của thùng nổ thường to và bung hơn: cầu lửa lớn, các cục lửa nhỏ văng ra, mảnh vụn bay cao có vệt rồi nảy trên sàn, tia lửa vệt dài, hai vòng sóng xung kích, vòng bụi lăn trên sàn, khói bốc cao lâu tan, tàn lửa lơ lửng và ánh sáng bừng cả vùng. Đạn pháo màn 3 nổ cũng có lửa và khói.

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
double camX = player.x - getWidth() / 2.0 + map.getShakeX();  // mép trái màn hình trong tọa độ bản đồ (cộng độ rung)
double camY = player.y - getHeight() / 2.0 + map.getShakeY();
map.draw(g2, camX, camY, getWidth(), getHeight());
// ... vẽ nhân vật, quái, đạn với vị trí màn hình = (x - camX, y - camY) ...
map.drawOverlay(g2, camX, camY, getWidth(), getHeight());
map.drawMinimap(g2, getWidth() - 230, 10, 220, 140); // tùy chọn
```

Nếu nhân vật đang lưu tọa độ góc trên trái thay vì tâm, hãy cộng thêm nửa kích thước nhân vật khi gọi các hàm trên.

Mẹo cho hình mượt: truyền vào `update` thời gian thật đã trôi qua kể từ khung hình trước (`dt = (now - last) / 1e9`, giới hạn tối đa `1.0 / 30`), mỗi lần vẽ gọi `update` đúng một lần. Như vậy khung hình nào cũng có chuyển động mới, không bị lặp hình. Mọi hiệu ứng của bản đồ đều tính theo `dt`, nên `dt` dao động cũng không sao. Cửa sổ chạy thử làm đúng như vậy, và camera ở đó bám theo người chơi một cách mượt.

### Đạn và vũ khí (nhóm vũ khí)

```java
// với mỗi viên đạn, ở mỗi bước bay (mỗi bước không quá khoảng 8 pixel)
if (map.hitByBullet(bullet.x, bullet.y, damage)) {
    bullet.dead = true;                       // trúng tường, vật cản hoặc đồ vật
}
map.damageArea(x, y, radius, damage);         // đòn chém hoặc vụ nổ của vũ khí: làm vỡ đồ trong vòng tròn
```

Vật cản loại bắn xuyên (hàng rào, bụi gai, dây leo) để đạn bay qua, nên `hitByBullet` trả về `false` ở đó. Nếu chỉ muốn hỏi mà không làm vỡ gì, dùng `map.blocksBullet(x, y)`.

Cửa giữa phòng và đường nối luôn chặn đạn, dù cửa đang mở hay đóng: không ai đứng ở đường nối bắn vào phòng được, và quái trong phòng cũng không bắn ra được. Chỉ khi người chơi đứng đúng dưới một cánh cửa thì đạn mới qua được chính cửa đó.

Đồ rời trên sàn (kẹo rơi từ bí ngô, mảnh xương, sách rơi từ tủ ở màn 4, mảnh vụn) không chặn đạn, mà bị đạn bay qua cuốn theo hướng bay. Bản đồ tự đoán hướng bay từ các vị trí trước của viên đạn. Nếu nhóm vũ khí biết sẵn hướng thì gọi `map.hitByBullet(x, y, damage, dirX, dirY)` để mảnh vụn bay đúng theo đường đạn.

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
    @Override public void stunPlayer(double seconds, String source) { player.stun(seconds); }   // không đi, không bắn
    @Override public void stunMonstersInRadius(double x, double y, double r, double seconds, String source) { monsters.stunIn(x, y, r, seconds); }
    @Override public void pushPlayer(double dx, double dy, String source) { player.knockback(dx, dy); }
    @Override public void damageMonstersInRadius(double x, double y, double r, int amount, String source) { monsters.hurtIn(x, y, r, amount); }
    @Override public void onLevelChange(int level) { player.x = map.getSpawnX(); player.y = map.getSpawnY(); }
    @Override public void onMessage(String text) { ui.toast(text); }
});
```

| Hook | Khi nào được gọi | Nhóm |
| --- | --- | --- |
| `onRoomEnter(room)` | Người chơi vào phòng đánh (cửa không khóa) | Quái |
| `onRoomCleared(room)` | Phòng đã dọn: nhóm vật phẩm thả đồ ở đây | Vật phẩm |
| `onPropBreak(kind, x, y)` | Một đồ trang trí bị vỡ | Hiệu ứng / âm thanh |
| `onExplosion(x, y, radius, source)` | Thùng nổ, đạn pháo màn 3 nổ | Hiệu ứng / âm thanh |
| `damagePlayer(amount, source)` | Thùng nổ thường (`barrel`), tia laser từ mắt bá tước Dracula hiện ra sau thùng dơi màn 1 (`laser`), bí ngô nổ (`pumpkin`), hoa ăn thịt đớp (`maneater`), xúc tu bạch tuộc (`kraken`), đinh ba (`trident`) và sét của nó (`lightning`), dung nham do thùng màn 5 phun ra (`lava`), đạn pháo màn 3, đứng trên dung nham (tối đa mỗi 0,7 giây một lần) | Nhân vật |
| `poisonPlayer(seconds, source)` | Mây tháp độc (`poisonTower`), vũng độc (`poisonPuddle`), lọ độc dược của thùng màn 4 (`potion`), sóng xung kích độc của thùng nổ thường màn 4 (`barrelShock`). Bản đồ tự vẽ giọt máu tím trên đầu người chơi trong lúc trúng độc. Được gọi lại mỗi giây khi còn đứng trong đó, nên coi là gia hạn chứ không cộng dồn | Nhân vật |
| `slowPlayer(seconds, source)` | Thùng màn 2: hoa ăn thịt (`maneater`, 2,2 giây) và dây gai (`thorn`, 1,2 giây, gọi lại khi còn đứng trong gai) | Nhân vật |
| `stunPlayer(seconds, source)` | Màn 3: bạch tuộc đập xúc tu trúng người (`kraken`, 0,5 giây); sét của đinh ba (`lightning`, 0,6 giây, gọi khi tia sét quanh người vừa tắt). Bản đồ tự vẽ vòng xoáy choáng và sét giật trên người chơi | Nhân vật |
| `stunMonstersInRadius(x, y, r, seconds, source)` | Cùng các đòn đó trúng quái. Vẽ dấu hiệu trên đầu quái bằng `map.drawStatusIcon(...)` (`ICON_DIZZY`; với `lightning` thì `ICON_SHOCK` khoảng 0,35 giây rồi `ICON_DIZZY`) | Quái |
| `pushPlayer(dx, dy, source)` | Sóng xung kích của thùng nổ thường đẩy người chơi ra xa tâm nổ. `dx`, `dy` là quãng đẩy (pixel); nên chia ra vài khung hình và đi bằng `map.move` để không xuyên tường. Thùng có kiểu nổ đặc biệt không gọi hàm này | Nhân vật |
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
| `getShakeX()`, `getShakeY()` | Độ rung màn hình (pixel) khi thùng nổ hay đạn pháo nổ, pháo bắn, cửa đóng sập gần người chơi, kiếm của tượng quỷ màn 5 bổ vào nhau, boss màn 5 gầm. Cộng vào `camX`, `camY` trước khi vẽ để màn hình rung như bản demo |
| `drawStatusIcon(g, camX, camY, icon, x, y, height, id)` | Vẽ dấu hiệu của bản đồ trên đầu một nhân vật bất kỳ (cho nhóm quái): `ICON_DIZZY` vòng xoáy choáng có sao, `ICON_SHOCK` sét giật quanh người, `ICON_POISON` giọt máu tím. Gọi sau khi vẽ quái, cùng camera với `draw` |
| `setStatusIcons(on)`, `setPlayerHeight(px)`, `getPlayerStatus(icon)` | Bản đồ tự vẽ các dấu hiệu đó trên người chơi ở đầu `drawOverlay` (tắt nếu nhóm nhân vật tự vẽ); chiều cao hình nhân vật để dấu hiệu nằm ngay trên đầu; số giây còn lại của từng dấu hiệu |
| `setSoundEnabled(on)`, `setSoundVolume(0..1)` | Âm thanh của bản đồ: cửa đá trượt, đạn trúng tường, cửa và từng loại vật liệu, đồ vỡ, kẹo, xương, sách bị đá văng, mọi kiểu thùng nổ, tia laser, sấm sét, choáng, trúng độc, tháp độc, dung nham, pháo, con trai, tiên cá, ếch, cua... Tất cả được tạo bằng code (không có file âm thanh), càng gần người chơi càng to. Máy không có thiết bị âm thanh thì bản đồ im lặng, không báo lỗi |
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
| `Clusters.java`, `ClusterArt.java` | Các cụm vật cản lớn giữa phòng (bia mộ, bụi tre, rạn san hô, kệ sách, đá núi lửa) |
| `Gates.java`, `XBarrel.java` | Cửa đá trượt của từng màn, thùng nổ và vụ nổ thường theo màn |
| `BarrelFx.java` | Các kiểu nổ đặc biệt của thùng: chùm bí ngô, hoa ăn thịt, dây gai, bạch tuộc, đinh ba, lọ độc dược, núi lửa phun |
| `Shelves.java` | Tủ sách màn 4: tủ đặc, tủ bắn vỡ được, tủ rơi sách |
| `CorrDeco.java` | Trang trí đường nối: lối rừng màn 2, tranh phù thủy và vòng phép màn 4, vũ khí hành quyết và khe nứt dung nham màn 5 |
| `Eggs.java` | Cảnh bí mật của từng màn: Dracula và quan tài, tranh Dracula, kiếm cắm đá, Poseidon trên ngai, phù thủy nấu độc dược, thợ rèn bên lò |
| `WallDeco.java`, `Lamps.java` | Đồ treo tường (tranh, cờ, khiên, đầu hươu, vòi dung nham…), đuốc, chậu lửa, nến |
| `Decals.java`, `Ponds.java` | Chi tiết trên sàn từng màn, hồ thủy triều màn 3 |
| `HdProps.java` | Đồ vật chi tiết cao (vẽ gấp đôi độ phân giải): quan tài có ma, nồi bí ngô, tượng hiệp sĩ, đá rễ cây, hải quỳ, sao biển, chổi, quả cầu pha lê, đe rèn, quặng hồng ngọc, tượng quỷ trong vòng dung nham |
| `Ambient.java` | Sinh vật trang trí: ma, dơi, đom đóm, cá sấu, ếch, cua, đàn cá, sứa, cá kiếm, sách bay, linh hồn lửa, tàn lửa; bắn vào rạn san hô làm sinh vật chui ra |
| `Curios.java` | Vật trang trí giữa sảnh riêng từng màn (đầu lâu, gốc cây, vỏ sò, giếng phép, trái tim lửa), biển gỗ "MÀN n", con ma nhỏ ở sảnh màn 1 đi theo người chơi. Đồ vật bắn vào thì phản ứng: Dracula nhỏ (màn 1); con trai khổng lồ, tượng tiên cá, đống vàng chìm (chỉ trang trí, không phải phần thưởng), mũ lặn, khẩu pháo, mỏ neo, xác tàu (màn 3) |
| `Cv.java` | Bút vẽ hình vector ở độ phân giải pixel |
| `Sight.java` | Người chơi thấy được khu nào: phòng hoặc đường nối đang đứng, cửa của nó, ánh sáng lan ra khi bước vào, độ "trong phòng / ngoài hầm" để chỉnh ánh sáng |
| `Upscale.java` | Phóng lớp bóng tối lên 4 lần cho mịn (khi máy không có tăng tốc đồ hoạ) |
| `Sway.java` | Vẽ cây lay (tre, rong biển, cỏ), cá và cua trong rong ở độ phân giải gấp đôi |
| `Fountain.java` | Đài phun nước màn 3 |
| `Atmos.java` | Hạt bay trong không khí từng màn (lá, bụi, bọt nước, bào tử, tro, tàn lửa) |
| `Loose.java` | Đồ rời trên sàn bị đá văng khi đi qua và bị đạn cuốn theo: kẹo của bí ngô, mảnh xương, sách |
| `Status.java` | Dấu hiệu trên đầu nhân vật: vòng xoáy choáng, sét giật quanh người, giọt máu tím |
| `Sfx.java` | Âm thanh của bản đồ, tạo bằng code, và bộ trộn tiếng chạy trên luồng riêng |
