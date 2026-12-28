package state;

import entity.MonsterRenderer;
import Main.GamePanel;
import entity.Player;
import entity.Facing;
import entity.Monster;
import entity.MonsterCatalog;
import entity.MonsterHealthBar;
import entity.combat.CombatTarget;
import entity.combat.CombatContext;
import entity.combat.EffectManager;
import entity.combat.Hitbox;
import entity.combat.StatusEffect;
import entity.combat.Wielder;
import entity.combat.EnemyBulletManager;
import entity.weapons.RuyiClone;
import entity.weapons.Weapon;
import entity.weapons.WeaponManager;
import item.ItemInventory;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.Color;
import java.awt.AlphaComposite;
import java.awt.Font;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Comparator;
import entity.combat.WielderControl;
import map.GameMap;
import map.MapHooks;
import map.MapInteractionManager;
import map.Room;

public class PlayState extends GameState {
    private static final int ULTIMATE_KEY=KeyEvent.VK_R;
    /** Muc zoom mac dinh cua camera (< 1.0 = zoom out rong hon). */
    private static final double BASE_CAMERA_ZOOM = 0.85;
    /** He so phong to them cho moi quai (1.5 = to hon 1.5 lan so voi truoc). */
    private static final double MONSTER_SIZE_BOOST = 1.5;
    private static final double MONSTER_VISUAL_SCALE = 1.10 * MONSTER_SIZE_BOOST;
    private static final Comparator<Monster> MONSTER_DRAW_ORDER =
            Comparator.comparingInt((Monster monster) -> monster.getY() + GamePanel.TILE_SIZE);
    private static final Comparator<CombatContext.ExtraEntity> EXTRA_ENTITY_DRAW_ORDER =
            Comparator.comparingDouble(CombatContext.ExtraEntity::sortY);
    private final List<CombatTarget> combatTargets = new ArrayList<>();
    private final List<Monster> monsterDrawOrder = new ArrayList<>();
    private final List<Monster> tamedAllies = new ArrayList<>();
    private final java.util.Set<Monster> goldDroppedMonsters = new java.util.HashSet<>();
    private final EffectManager effects = new EffectManager();
    private final CombatHud hud = new CombatHud();
    private final WeaponManager weaponManager;
    private final RuyiClone ruyiClone = new RuyiClone();
    private final GameMap gameMap;
    private final MapInteractionManager mapInteraction = new MapInteractionManager();
    private final Map<Room, List<Monster>> roomMonsters = new HashMap<>();
    /** Dot quai hien tai cua tung phong thuong (0 = dot 1, 1 = dot 2). */
    private final Map<Room, Integer> roomWave = new HashMap<>();
    /** Da goi quai phu o moc 75% / 50% / 25% mau boss chua. */
    private final boolean[] bossAddDone = new boolean[MonsterCatalog.BOSS_ADD_THRESHOLDS.length];
    private final Map<Room, List<Monster>> preloadedMonsters = new HashMap<>();
    private final Map<Monster, MapStatus> mapMonsterStatuses = new HashMap<>();
    private double cameraX, cameraY;
    private double cameraZoom=BASE_CAMERA_ZOOM,cameraZoomStart=BASE_CAMERA_ZOOM,cameraZoomTarget=BASE_CAMERA_ZOOM,cameraZoomElapsed,cameraZoomDuration;
    private double mapSlowSeconds, mapStunSeconds, poisonSeconds, poisonTick;
    private String mapMessage = "";
    private double messageSeconds;
    private boolean finished;
    private final boolean tutorialMode;
    private double tutorialReturnTimer = -1;
    private boolean showLargeMap;
    private Room lastPlayerRoom;
    private int aimX = 620, aimY = 270;
    private boolean drawHitboxes;
    private double shakeRemaining, shakeStrength, shakePhase;
    private double flashRemaining, flashDuration, flashOpacity;
    private double hitStopRemaining;
    private double slowMotionRemaining,slowMotionFactor=1;
    private final CombatControl combatControl=new CombatControl();
    private final Wielder wielderView = new Wielder() {
        private Player player() { return gsm.gp.getPlayer(); }
        public double x() { return player().getX(); }
        public double y() { return player().getY(); }
        public Facing facing() { return player().getFacing(); }
        public double aimX() { return context.worldX(aimX); }
        public double aimY() { return context.worldY(aimY); }
        public boolean isDodging() { return false; }
        public boolean isBlocking() { return false; }
        public boolean isUntargetable() { return combatControl.untargetable(); }
    };
    private final CombatContext context;
    public PlayState(GameStateManager gsm) {
        this(gsm, false);
    }

    public PlayState(GameStateManager gsm, boolean tutorialMode) {
        super(gsm);
        this.tutorialMode = tutorialMode;
        weaponManager = new WeaponManager();
        context = new CombatContext(combatTargets,effects,drawHitboxes,combatControl,this::onWeaponDamage,this::requestScreenShake,this::requestHitStop,this::requestSlowMotion);
        gameMap = gsm.gp.getGameMap();
        combatControl.player = gsm.gp.getPlayer();
        connectMap();
        mapInteraction.setBossItemListener(item -> {
            mapMessage = "Nhận được vật phẩm " + item.displayName() + " — " + item.description();
            messageSeconds = 4.5;
        });
        mapInteraction.setMessageListener(this::showMapMessage);
        mapInteraction.setSacrificeChoiceListener(choices -> {
            weaponManager.onPause(wielderView, context);
            requestSlowMotion(0, 1);
            cancelMouseInput();
            gsm.changeState(new SacrificeItemChoiceState(
                    gsm, PlayState.this, gsm.gp.getPlayer(), choices));
        });
        mapInteraction.setTameSummonListener(pos -> {
            Player player = gsm.gp.getPlayer();
            if (player == null) return;
            Monster ally = MonsterCatalog.createEncounter(gameMap.getLevel(), false, 0, gsm.gp, player,
                    (int) Math.round(pos[0] - GamePanel.TILE_SIZE / 2.0),
                    (int) Math.round(pos[1] - (GamePanel.TILE_SIZE * .75 - 1)));
            ally.setAlly(true);
            tamedAllies.add(ally);
            showMapMessage("Đã thuần hóa quái đồng minh đi cùng bạn trong màn này!");
        });
        mapInteraction.onLevelChange(gameMap.getLevel(), gameMap, gsm.gp.getPlayer());
        lastPlayerRoom = gameMap.getCurrentRoom();
        preloadLevelMonsters();
        updateCamera();
    }

    private void connectMap() {
        gameMap.setAutoClear(false);
        context.setTerrain(new CombatContext.Terrain() {
            public int width() { return gameMap.getWidth(); }
            public int height() { return gameMap.getHeight(); }
            public boolean canStand(double x, double y, double radius) {
                return gameMap.canStand(x, y, radius);
            }
            @Override
            public boolean canDash(double x, double y, double radius) {
                return gameMap.canDash(x, y, radius);
            }
            public boolean hitByBullet(double x, double y, int damage) {
                return gameMap.hitByBullet(x, y, damage);
            }
            public void damageArea(Hitbox hitbox, int damage) {
                gameMap.damageArea(hitbox::intersects, damage);
                EnemyBulletManager.destroyBulletsInHitbox(hitbox, effects);
            }
        });
        gameMap.setHooks(new MapHooks() {
            @Override public void onRoomEnter(Room room) { roomWave.remove(room); spawnRoomMonsters(room); }
            @Override public void onRoomCleared(Room room) {
                if (tutorialMode) {
                    if (room.getId() == 1) {
                        mapInteraction.onTutorialRoom1Cleared(room, gameMap.getTileSize());
                    } else if (room.isBoss()) {
                        mapInteraction.onTutorialBossCleared(room, gameMap.getTileSize());
                    } else {
                        mapInteraction.onRoomCleared(room, gameMap.getTileSize());
                    }
                } else {
                    mapInteraction.onRoomCleared(room, gameMap.getTileSize());
                }
            }
            @Override public void onPropBreak(String kind, double x, double y) {
                mapInteraction.onPropBreak(kind, x, y);
            }
            @Override public void damagePlayer(int amount, String source) {
                Player p = gsm.gp.getPlayer();
                if (p != null && !p.getItems().hasEnvironmentalDamageImmunity()) {
                    p.takeDamage(amount);
                }
            }
            @Override public void damageMonstersInRadius(double x, double y, double radius,
                                                          int amount, String source) {
                for (Monster monster : gsm.gp.getMonsters()) {
                    if (monster.isAlive() && Math.hypot(monster.x() - x, monster.y() - y) <= radius + monster.radius()) {
                        monster.takeDamage(amount);
                    }
                }
            }
            @Override public void slowPlayer(double seconds, String source) {
                mapSlowSeconds = Math.max(mapSlowSeconds, seconds);
            }
            @Override public void stunPlayer(double seconds, String source) {
                if (seconds <= 0) return;
                mapStunSeconds = Math.max(mapStunSeconds, seconds);
                Player player = gsm.gp.getPlayer();
                if (player != null) player.stun(Math.round(seconds * 1000));
                combatControl.lockMovement(seconds);
                weaponManager.setBasicAttackHeld(false);
            }
            @Override public void pushPlayer(double dx, double dy, String source) {
                Player player = gsm.gp.getPlayer();
                if (player != null) {
                    player.knockback((int) Math.round(dx), (int) Math.round(dy));
                }
            }
            @Override public void stunMonstersInRadius(double x, double y, double radius,
                                                        double seconds, String source) {
                if (seconds <= 0) return;
                for (Monster monster : gsm.gp.getMonsters()) {
                    if (!monster.isAlive() || monster.crowdControlImmune()
                            || Math.hypot(monster.x() - x, monster.y() - y) > radius + monster.radius()) {
                        continue;
                    }
                    monster.apply(new StatusEffect(StatusEffect.Type.STUNNED, seconds, 1));
                    mapMonsterStatuses.computeIfAbsent(monster, ignored -> new MapStatus())
                            .applyStun(seconds, source);
                }
            }
            @Override public void poisonPlayer(double seconds, String source) {
                Player p = gsm.gp.getPlayer();
                if (p != null && p.getItems().hasEnvironmentalDamageImmunity()) return;
                poisonSeconds = Math.max(poisonSeconds, seconds);
            }
            @Override public void onLevelChange(int level) {
                weaponManager.onPause(wielderView, context);
                ruyiClone.reset(gsm.gp.getPlayer());
                tamedAllies.clear();
                goldDroppedMonsters.clear();
                gsm.gp.clearMonsters();
                roomMonsters.clear();
                roomWave.clear();
                combatTargets.clear();
                context.setTarget(null);
                mapSlowSeconds = mapStunSeconds = poisonSeconds = poisonTick = 0;
                mapMonsterStatuses.clear();
                EnemyBulletManager.clear();
                mapInteraction.onLevelChange(level, gameMap, gsm.gp.getPlayer());
                preloadLevelMonsters();
                combatControl.unlockMovement();
                combatControl.unlockCamera();
                gsm.gp.placePlayerAtSpawn();
                lastPlayerRoom = gameMap.getCurrentRoom();
                updateCamera();
            }
            @Override public void onGameFinished() {
                finished = true;
                cancelMouseInput();
                if (tutorialMode) {
                    tutorialReturnTimer = 2.0;
                    onMessage("Hoàn thành Màn Hướng Dẫn! Đang quay về Menu chính...");
                } else {
                    onMessage("Đã hoàn thành cả 5 màn! Nhấn Esc để về menu.");
                }
            }
            @Override public void onMessage(String text) {
                mapMessage = text;
                messageSeconds = 4;
            }
        });
    }

    /**
     * Tối ưu hóa triệt để giật lag: Preload quái vật của tất cả phòng ngay khi nạp tầng.
     * Khi bước qua cửa phòng, quái đã sẵn sàng trong RAM, loại bỏ hoàn toàn việc đọc ảnh từ ổ đĩa (0ms lag).
     */
    private void preloadLevelMonsters() {
        preloadedMonsters.clear();
        List<Room> rooms = gameMap.getRooms();
        if (rooms == null) return;
        for (Room room : rooms) {
            if (!room.isCombatRoom()) continue;
            preloadedMonsters.put(room, buildRoomMonsters(room, 0));
        }
    }

    /** Tao quai cho 1 dot cua phong. Phong boss luon chi co 1 boss (quai phu goi them theo moc mau). */
    private List<Monster> buildRoomMonsters(Room room, int wave) {
        int level = gameMap.getLevel();
        int count = room.isBoss() ? 1 : MonsterCatalog.monsterCount(room.getType(), wave);
        List<Monster> list = new ArrayList<>();
        int index = 0;
        List<double[]> spawnPoints = gameMap.getSpawnPoints(room, count);
        if (room.isBoss()) {
            // Boss xuat hien o chinh giua phong (neu giua phong bi vat can thi dung diem ngau nhien nhu cu)
            double[] center = gameMap.getRoomCenter(room);
            if (gameMap.canStand(center[0], center[1], 12)) {
                spawnPoints = java.util.Collections.singletonList(center);
            }
        }
        for (double[] point : spawnPoints) {
            boolean mainBoss = room.isBoss() && index == 0;
            // Man 5, dot 2: dam bao co it nhat 1 boss cu (quai to) trong moi phong thuong
            boolean forceBig = !room.isBoss() && level >= 4 && wave >= 1 && index == 0;
            boolean big = !room.isBoss() && (forceBig || MonsterCatalog.rollBig(level, wave));
            Monster monster = MonsterCatalog.createEncounter(level, mainBoss, room.getPhase(), big, gsm.gp,
                    gsm.gp.getPlayer(), (int) Math.round(point[0] - GamePanel.TILE_SIZE / 2.0),
                    (int) Math.round(point[1] - (GamePanel.TILE_SIZE * .75 - 1)));
            if (room.isBoss() && !mainBoss) monster.increaseMaxHealth(1.25);
            list.add(monster);
            index++;
        }
        return list;
    }

    private void spawnRoomMonsters(Room room) {
        int wave = roomWave.getOrDefault(room, 0);
        List<Monster> spawned = wave == 0 ? preloadedMonsters.remove(room) : null;
        if (spawned == null || spawned.isEmpty()) {
            spawned = buildRoomMonsters(room, wave);
        }
        if (room.isBoss()) java.util.Arrays.fill(bossAddDone, false);
        Player player = gsm.gp.getPlayer();
        Weapon currentWeapon = weaponManager.current();
        if (player != null && !room.isBoss()) {
            ItemInventory items = player.getItems();
            int extra = items.getDemonHeartExtraMonsters(currentWeapon);
            if (extra > 0) {
                int level = gameMap.getLevel();
                for (double[] point : gameMap.getSpawnPoints(room, extra)) {
                    Monster monster = MonsterCatalog.createEncounter(level, false, room.getPhase(), gsm.gp,
                            player, (int) Math.round(point[0] - GamePanel.TILE_SIZE / 2.0),
                            (int) Math.round(point[1] - (GamePanel.TILE_SIZE * .75 - 1)));
                    spawned.add(monster);
                }
            }
            double hpMult = items.getDemonHeartMonsterHpMultiplier(currentWeapon);
            double dmgMult = items.getDemonHeartMonsterDamageMultiplier(currentWeapon);
            if (hpMult > 1.0 || dmgMult > 1.0) {
                for (Monster monster : spawned) {
                    monster.applyDemonHeartBuff(hpMult, dmgMult);
                }
            }
        }
        for (Monster monster : spawned) {
            monster.alertPlayer();
            gsm.gp.addMonster(monster);
        }
        roomMonsters.put(room, spawned);
    }

    private void updateRoomProgress() {
        Room room = gameMap.getActiveRoom();
        if (room == null) return;
        List<Monster> occupants = roomMonsters.get(room);
        if (occupants == null) return;
        if (room.isBoss()) updateBossAdds(room, occupants);
        for (Monster monster : occupants) {
            if (monster.isAlive()) return;
        }
        if (!tutorialMode && !room.isBoss()) {
            int wave = roomWave.getOrDefault(room, 0);
            if (wave + 1 < MonsterCatalog.WAVES) {   // con dot tiep theo
                roomWave.put(room, wave + 1);
                spawnRoomMonsters(room);
                return;
            }
        }
        gameMap.clearRoom();
        if (room.isCleared()) {
            roomMonsters.remove(room);
            roomWave.remove(room);
        } else {
            spawnRoomMonsters(room); // Boss man 5 co nhieu phase (GameMap.FINAL_BOSS_PHASES).
        }
    }

    /** Man 5: Valentine duoi 50% mau thi trieu hoi 4 boss Man 1..4 (chi so giam 50%). Man 1..4: goi quai phu. */
    private void updateBossAdds(Room room, List<Monster> occupants) {
        Monster boss = null;
        for (Monster monster : occupants) {
            if (monster.isEncounterBoss() && monster.isAlive()) { boss = monster; break; }
        }
        if (boss == null) return;
        double ratio = boss.getHpPercentage() / 100.0;
        Player player = gsm.gp.getPlayer();
        if (gameMap.getLevel() == 4) {
            if (bossAddDone[0] || ratio > MonsterCatalog.FINAL_BOSS_SUMMON_THRESHOLD) return;
            bossAddDone[0] = true;
            List<double[]> points = gameMap.getSpawnPoints(room, MonsterCatalog.SUMMONED_BOSS_COUNT);
            for (int i = 0; i < points.size(); i++) {
                double[] point = points.get(i);
                Monster summoned = MonsterCatalog.createSummonedBoss(i, gsm.gp,
                        player, (int) Math.round(point[0] - GamePanel.TILE_SIZE / 2.0),
                        (int) Math.round(point[1] - (GamePanel.TILE_SIZE * .75 - 1)));
                summoned.alertPlayer();
                occupants.add(summoned);
                gsm.gp.addMonster(summoned);
            }
            return;
        }
        for (int k = 0; k < MonsterCatalog.BOSS_ADD_THRESHOLDS.length; k++) {
            if (bossAddDone[k] || ratio > MonsterCatalog.BOSS_ADD_THRESHOLDS[k]) continue;
            bossAddDone[k] = true;
            int small = MonsterCatalog.bossAddSmallCount();
            int total = small + MonsterCatalog.bossAddBigCount();
            List<double[]> points = gameMap.getSpawnPoints(room, total);
            for (int i = 0; i < points.size(); i++) {
                boolean big = i >= small;                       // nho truoc, to sau
                double[] point = points.get(i);
                Monster add = MonsterCatalog.createEncounter(gameMap.getLevel(), false, 0, big, gsm.gp,
                        player, (int) Math.round(point[0] - GamePanel.TILE_SIZE / 2.0),
                        (int) Math.round(point[1] - (GamePanel.TILE_SIZE * .75 - 1)));
                add.alertPlayer();
                occupants.add(add);
                gsm.gp.addMonster(add);
            }
        }
    }

    void debugKillRoomMonsters() {
        int killed = 0;
        Room room = gameMap.getActiveRoom();
        if (room != null && roomMonsters.containsKey(room)) {
            List<Monster> occupants = roomMonsters.get(room);
            if (occupants != null) {
                for (Monster monster : occupants) {
                    if (monster != null && monster.isAlive()) {
                        monster.takeDamage(999999);
                        killed++;
                    }
                }
            }
        }
        for (Monster monster : gsm.gp.getMonsters()) {
            if (monster != null && monster.isAlive()) {
                monster.takeDamage(999999);
                killed++;
            }
        }
        updateRoomProgress();
        refreshCombatTargets();
        if (killed > 0) {
            mapMessage = "F5: Đã tiêu diệt " + killed + " quái vật trong phòng!";
        } else {
            mapMessage = "F5: Không có quái vật nào trong phòng!";
        }
        messageSeconds = 2.5;
    }

    private void syncWeaponAndItemSynergies(Player player) {
        if (player == null) return;
        Weapon currentWeapon = weaponManager.current();
        player.setActiveWeapon(currentWeapon);
        ItemInventory items = player.getItems();
        context.setDamageMultiplier(items.getDamageDealtMultiplier(currentWeapon));
        context.setBrushExecuteUltimate(items.hasBrushExecute(currentWeapon));
        weaponManager.applyItemModifiers(
                items.getCooldownScale(),
                items.getBasicAttackSpeedMultiplier(),
                items.getUltiChargeMultiplier(currentWeapon)
        );
        if (!items.hasRuyiClone(currentWeapon)) {
            ruyiClone.deactivate();
        }
        player.hp = Math.min(player.hp, player.getMaxHp());
        player.shield = Math.min(player.shield, player.getMaxShield());
    }

    public void receiveSacrificeItem(item.Item chosen) {
        Player player = gsm.gp.getPlayer();
        if (player == null || chosen == null) return;
        double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
        double py = player.getY() + GamePanel.TILE_SIZE / 2.0;
        if (player.grantItem(chosen)) {
            syncWeaponAndItemSynergies(player);
            showMapMessage("Hiến tế thành công (-50 Max HP): Nhận " + chosen.displayName() + "!");
        } else {
            mapInteraction.spawnGroundItemNearPlayer(chosen, px, py);
            showMapMessage("Hiến tế thành công (-50 Max HP): Túi đầy (5/5), " + chosen.displayName() + " rơi xuống đất!");
        }
    }

    public void showMapMessage(String text) {
        mapMessage = text;
        messageSeconds = 4.0;
    }

    private void teleportCompanionsToRoom(Player player, Room room) {
        if (player == null || room == null) return;
        double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
        double py = player.getY() + GamePanel.TILE_SIZE / 2.0;
        int slot = 0;
        for (Monster ally : tamedAllies) {
            if (ally != null && ally.isAlive()) {
                double[] pos = findSafeCompanionSpot(px, py, room, Math.max(10.0, ally.radius()), slot++);
                ally.teleportAllyTo(pos[0], pos[1]);
            }
        }
        int cloneCount = ruyiClone.count();
        for (int i = 0; i < cloneCount; i++) {
            double[] pos = findSafeCompanionSpot(px, py, room, 10.0, slot++);
            ruyiClone.teleportClone(i, pos[0], pos[1]);
        }
    }

    private double[] findSafeCompanionSpot(double px, double py, Room room, double radius, int slotIndex) {
        int ts = gameMap.getTileSize();
        double rcx = (room.getTileX() + room.getTileWidth() / 2.0) * ts;
        double rcy = (room.getTileY() + room.getTileHeight() / 2.0) * ts;
        double dxToCenter = rcx - px;
        double dyToCenter = rcy - py;
        double distToCenter = Math.hypot(dxToCenter, dyToCenter);
        double nudge = Math.min(distToCenter, ts * 1.75);
        double anchorX = distToCenter > 1e-4 ? px + (dxToCenter / distToCenter) * nudge : px;
        double anchorY = distToCenter > 1e-4 ? py + (dyToCenter / distToCenter) * nudge : py;

        double margin = Math.max(ts * 1.5, radius + ts);
        double minX = room.getTileX() * ts + margin;
        double maxX = (room.getTileX() + room.getTileWidth()) * ts - margin;
        double minY = room.getTileY() * ts + margin;
        double maxY = (room.getTileY() + room.getTileHeight()) * ts - margin;
        if (minX > maxX) { minX = maxX = rcx; }
        if (minY > maxY) { minY = maxY = rcy; }

        double[] distances = {0.0, 26.0, 44.0, 62.0};
        for (double dist : distances) {
            int steps = dist == 0.0 ? 1 : 8;
            for (int step = 0; step < steps; step++) {
                double angle = ((step + slotIndex * 3) % 8) * (Math.PI / 4.0);
                double cx = anchorX + Math.cos(angle) * dist;
                double cy = anchorY + Math.sin(angle) * dist;
                if (cx >= minX && cx <= maxX && cy >= minY && cy <= maxY
                        && gameMap.getRoomAt(cx, cy) == room
                        && gameMap.canStand(cx, cy, radius)) {
                    return new double[]{cx, cy};
                }
            }
        }
        if (gameMap.canStand(rcx, rcy, radius)) {
            return new double[]{rcx, rcy};
        }
        return new double[]{px, py};
    }

    void jumpToLevel(int targetLevel) {
        if (targetLevel < 0 || targetLevel >= 5) return;
        finished = false;
        showLargeMap = false;
        gameMap.jumpToLevel(targetLevel);
        mapMessage = "Đã chuyển nhanh sang Màn " + (targetLevel + 1) + " · " + gameMap.getLevelName();
        messageSeconds = 3.5;
    }

    GameMap getGameMap() { return gameMap; }
    WeaponManager getWeaponManager() { return weaponManager; }
    boolean isDrawHitboxes() { return drawHitboxes; }

    void openDebugMenu() {
        Player player = gsm.gp.getPlayer();
        if (player != null) {
            weaponManager.onPause(wielderView, context);
        }
        requestSlowMotion(0, 1);
        cancelMouseInput();
        gsm.changeState(new DebugMenuState(gsm, this));
    }

    boolean debugToggleInvincible() {
        Player p = gsm.gp.getPlayer();
        if (p == null) return false;
        p.setInvincible(!p.isInvincible());
        mapMessage = "Debug: Bất tử " + (p.isInvincible() ? "BẬT" : "TẮT");
        messageSeconds = 2.5;
        return p.isInvincible();
    }

    boolean debugToggleHitboxes() {
        drawHitboxes = !drawHitboxes;
        context.setDrawHitboxes(drawHitboxes);
        mapMessage = "Debug: Hitbox " + (drawHitboxes ? "BẬT" : "TẮT");
        messageSeconds = 2.5;
        return drawHitboxes;
    }

    void debugHealAll() {
        weaponManager.debugFillEnergy();
        Player player = gsm.gp.getPlayer();
        if (player != null) {
            player.hp = player.getMaxHp();
            player.shield = player.getMaxShield();
        }
        mapMessage = "Debug: Đã hồi đầy HP, Giáp, Kỹ năng & Ulti!";
        messageSeconds = 2.5;
    }

    void debugGiveGold(int amount) {
        Player player = gsm.gp.getPlayer();
        if (player != null) {
            player.addGold(amount);
            mapMessage = "Debug: +" + amount + " Vàng";
            messageSeconds = 2.5;
        }
    }

    void debugEquipWeapon(int catalogSlot) {
        Weapon w = weaponManager.getCatalog().get(catalogSlot);
        if (w == null) return;
        weaponManager.replaceWeapon(weaponManager.currentSlot() - 1, w);
        syncWeaponAndItemSynergies(gsm.gp.getPlayer());
        mapMessage = "Debug: Đã trang bị " + w.name() + " vào ô " + weaponManager.currentSlot();
        messageSeconds = 2.5;
    }

    void debugGrantItem(item.Item item) {
        Player player = gsm.gp.getPlayer();
        if (player == null || item == null) return;
        if (player.grantItem(item)) {
            syncWeaponAndItemSynergies(player);
            mapMessage = "Debug: Đã nhận " + item.displayName();
        } else {
            double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
            double py = player.getY() + GamePanel.TILE_SIZE / 2.0;
            mapInteraction.spawnGroundItemNearPlayer(item, px, py);
            mapMessage = "Debug: Túi đầy (5/5), rơi " + item.displayName() + " xuống đất";
        }
        messageSeconds = 2.5;
    }

    void debugClearItems() {
        Player player = gsm.gp.getPlayer();
        if (player == null) return;
        player.getItems().clear();
        player.hp = Math.min(player.hp, player.getMaxHp());
        player.shield = Math.min(player.shield, player.getMaxShield());
        syncWeaponAndItemSynergies(player);
        mapMessage = "Debug: Đã xóa toàn bộ Item";
        messageSeconds = 2.5;
    }

    void debugSpawnAlly() {
        Player player = gsm.gp.getPlayer();
        if (player == null) return;
        Monster ally = MonsterCatalog.createEncounter(gameMap.getLevel(), false, 0, gsm.gp, player,
                (int) Math.round(player.getX() + GamePanel.TILE_SIZE),
                (int) Math.round(player.getY()));
        ally.setAlly(true);
        tamedAllies.add(ally);
        mapMessage = "Debug: Đã triệu hồi quái đồng minh!";
        messageSeconds = 2.5;
    }

    void debugTeleportToBossRoom() {
        Player player = gsm.gp.getPlayer();
        if (player == null) return;
        for (Room room : gameMap.getRooms()) {
            if (room.isBoss()) {
                int ts = gameMap.getTileSize();
                double cx = (room.getTileX() + room.getTileWidth() / 2.0) * ts;
                double cy = (room.getTileY() + room.getTileHeight() / 2.0) * ts;
                player.teleport(cx - GamePanel.TILE_SIZE / 2.0, cy - GamePanel.TILE_SIZE * 0.75);
                updateCamera();
                mapMessage = "Debug: Đã dịch chuyển tới phòng Boss!";
                messageSeconds = 2.5;
                return;
            }
        }
    }

    private void updateCamera() {
        if (combatControl.cameraLocked()) {
            cameraX = combatControl.lockedCameraX;
            cameraY = combatControl.lockedCameraY;
            context.setCamera(cameraX, cameraY, cameraZoom, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
            return;
        }
        Player player = gsm.gp.getPlayer();
        cameraX = Math.max(0, Math.min(gameMap.getWidth() - GamePanel.GAME_WIDTH,
                player.getX() + GamePanel.TILE_SIZE / 2.0 - GamePanel.GAME_WIDTH / 2.0))
                + gameMap.getShakeX();
        cameraY = Math.max(0, Math.min(gameMap.getHeight() - GamePanel.GAME_HEIGHT,
                player.getY() + GamePanel.TILE_SIZE / 2.0 - GamePanel.GAME_HEIGHT / 2.0))
                + gameMap.getShakeY();
        context.setCamera(cameraX, cameraY, cameraZoom, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
    }

    @Override
    public void update(double deltaSeconds) {
        if(cameraZoomElapsed<cameraZoomDuration){cameraZoomElapsed=Math.min(cameraZoomDuration,cameraZoomElapsed+deltaSeconds);double t=cameraZoomDuration<=0?1:cameraZoomElapsed/cameraZoomDuration,e=t*t*(3-2*t);cameraZoom=cameraZoomStart+(cameraZoomTarget-cameraZoomStart)*e;}
        Player player = gsm.gp.getPlayer();
        if (player != null && player.hp <= 0) {
            gsm.changeState(new DeathState(gsm, this));
            return;
        }
        if (finished) {
            if (tutorialMode && tutorialReturnTimer > 0) {
                tutorialReturnTimer -= deltaSeconds;
                if (tutorialReturnTimer <= 0) {
                    gsm.showMenu();
                }
            }
            return;
        }
        if (flashRemaining > 0) flashRemaining = Math.max(0, flashRemaining - deltaSeconds);
        if(hitStopRemaining>0){hitStopRemaining=Math.max(0,hitStopRemaining-deltaSeconds);return;}
        double simulationDelta=deltaSeconds;
        if(slowMotionRemaining>0){simulationDelta*=slowMotionFactor;slowMotionRemaining=Math.max(0,slowMotionRemaining-deltaSeconds);if(slowMotionRemaining==0)slowMotionFactor=1;}
        combatControl.player=player;
        combatControl.update(simulationDelta);
        mapStunSeconds = Math.max(0, mapStunSeconds - simulationDelta);
        updateMapMonsterStatuses(simulationDelta);
        messageSeconds = Math.max(0, messageSeconds - simulationDelta);
        mapSlowSeconds = Math.max(0, mapSlowSeconds - simulationDelta);
        if (poisonSeconds > 0) {
            double poisonedDelta = Math.min(poisonSeconds, simulationDelta);
            poisonSeconds = Math.max(0, poisonSeconds - simulationDelta);
            poisonTick += poisonedDelta;
            if (poisonTick >= 1) {
                player.takeDamage(1);
                poisonTick -= 1;
            }
        } else poisonTick = 0;
        if (shakeRemaining > 0) shakeRemaining = Math.max(0, shakeRemaining - simulationDelta);
        else shakeStrength = 0;
        shakePhase += simulationDelta;
        if (player != null && player.hp > 0) {
            syncWeaponAndItemSynergies(player);
            ItemInventory items = player.getItems();
            if (items.hasEnvironmentalDamageImmunity()) {
                poisonSeconds = 0;
            }
            if (mapInteraction.isBerserkActive()) {
                player.setIncomingDamageReduction(0.50);
            } else {
                player.setIncomingDamageReduction(0.0);
            }
            double movementSpeed = combatControl.movementLocked()
                    ? 0
                    : combatControl.movementSpeedMultiplier() * (mapSlowSeconds > 0 ? .5 : 1) * mapInteraction.getSpeedMultiplier();
            player.update(simulationDelta, movementSpeed);
            mapInteraction.update(simulationDelta,
                    player.getX() + GamePanel.TILE_SIZE / 2.0,
                    player.getY() + GamePanel.TILE_SIZE / 2.0,
                    player, weaponManager, effects, gsm.gp.getMonsters(), gameMap.getLevel());
        }
        gameMap.update(simulationDelta, player.getX() + GamePanel.TILE_SIZE / 2.0,
                player.getY() + GamePanel.TILE_SIZE / 2.0);
        Room currentRoom = gameMap.getCurrentRoom();
        if (currentRoom != null && currentRoom != lastPlayerRoom) {
            if (lastPlayerRoom != null) {
                teleportCompanionsToRoom(player, currentRoom);
            }
            lastPlayerRoom = currentRoom;
        }
        updateCamera();
        // Cập nhật quái vật (khi pause, hàm này không được gọi nên quái đứng yên)
        for (Monster m : gsm.gp.getMonsters()) {
            if (m != null && !m.isAlive() && !m.isAlly() && goldDroppedMonsters.add(m)) {
                mapInteraction.onMonsterKilled(m.feetX(), m.feetY(), m.isEncounterBoss());
            }
        }
        gsm.gp.updateMonsters();
        for (Monster ally : tamedAllies) {
            ally.updateAsAlly(simulationDelta, gsm.gp.getMonsters(), tamedAllies);
        }
        EnemyBulletManager.update(simulationDelta, player, gameMap, effects);
        refreshCombatTargets();
        if (player != null && !playerStunned()) weaponManager.update(simulationDelta,wielderView,context);
        if (player != null && player.getItems().hasRuyiClone(weaponManager.current())) {
            ruyiClone.update(simulationDelta, player, weaponManager.current(), context);
        } else {
            ruyiClone.deactivate();
        }
        updateRoomProgress();
        updateCamera();
        context.update(simulationDelta);
        effects.update(simulationDelta);
        if (player != null && player.consumeRevivedNotice()) {
            double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
            double py = player.getY() + GamePanel.TILE_SIZE / 2.0;
            effects.burstPalette(px, py, 42,
                    new Color(255, 225, 80), new Color(255, 250, 185), Color.WHITE);
            mapInteraction.addFloatingText(px, py - 28,
                    "Giáp hồi sinh đã kích hoạt!", new Color(255, 225, 80));
            mapMessage = "Giáp hồi sinh đã kích hoạt! (Vật phẩm đã biến mất)";
            messageSeconds = 3.5;
        }
        if (player != null && player.hp <= 0) {
            gsm.changeState(new DeathState(gsm, this));
        }
    }

    @Override
    public void draw(Graphics2D g2) {
        Player player = gsm.gp.getPlayer();
        if (player != null) {
            Graphics2D world = (Graphics2D) g2.create();
            try {
                world.translate(GamePanel.GAME_WIDTH/2.0,GamePanel.GAME_HEIGHT/2.0);world.scale(cameraZoom,cameraZoom);world.translate(-GamePanel.GAME_WIDTH/2.0,-GamePanel.GAME_HEIGHT/2.0);
                // 1. MAP: terrain and map props.
                if (shakeRemaining > 0) {
                    double fade = shakeRemaining / .55;
                    world.translate(Math.sin(shakePhase * 43) * shakeStrength * fade,
                            Math.cos(shakePhase * 37) * shakeStrength * fade);
                }
                int mapViewW = cameraZoom < 1.0
                        ? (int) Math.ceil(GamePanel.GAME_WIDTH / cameraZoom) + 4
                        : GamePanel.GAME_WIDTH;
                int mapViewH = cameraZoom < 1.0
                        ? (int) Math.ceil(GamePanel.GAME_HEIGHT / cameraZoom) + 4
                        : GamePanel.GAME_HEIGHT;
                double mapOffsetX = (GamePanel.GAME_WIDTH - mapViewW) / 2.0;
                double mapOffsetY = (GamePanel.GAME_HEIGHT - mapViewH) / 2.0;
                world.translate(mapOffsetX, mapOffsetY);
                gameMap.draw(world, cameraX + mapOffsetX, cameraY + mapOffsetY, mapViewW, mapViewH);
                world.translate(-mapOffsetX, -mapOffsetY);
                world.translate(-cameraX, -cameraY);

                // 2. GROUND_FX: ground shadows, telegraphs and weapon ground effects.
                weaponManager.drawUnder(world,wielderView,context);
                ruyiClone.draw(world);
                for (Monster ally : tamedAllies) {
                    if (ally.isAlive()) {
                        world.setColor(RuyiClone.AURA_GOLD);
                        world.fillOval((int) Math.round(ally.feetX() - 16), (int) Math.round(ally.feetY() - 6), 32, 12);
                        double anchorX = ally.getX() + GamePanel.TILE_SIZE / 2.0;
                        double anchorY = ally.getY() + GamePanel.TILE_SIZE;
                        RuyiClone.drawTintedGold(world, anchorX - 240, anchorY - 380, 480, 480,
                                g -> drawMonster(g, ally));
                    }
                }
                mapInteraction.draw(world, player.getX() + GamePanel.TILE_SIZE / 2.0,
                        player.getY() + GamePanel.TILE_SIZE / 2.0, weaponManager, player.getItems().isFull());

                // 3. ENTITY: interleave player, monsters and extra weapon entities by their feet Y.
                List<Monster> orderedMonsters = monsterDrawOrder;
                orderedMonsters.clear();
                orderedMonsters.addAll(gsm.gp.getMonsters());
                orderedMonsters.sort(MONSTER_DRAW_ORDER);
                List<CombatContext.ExtraEntity> extras = context.extraEntities();
                if (!extras.isEmpty()) {
                    extras.sort(EXTRA_ENTITY_DRAW_ORDER);
                }
                var oldComposite = world.getComposite();
                var playerComposite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
                        (float) combatControl.opacity());
                boolean playerDrawn = false;
                double playerFeetY = player.getY() + GamePanel.TILE_SIZE;
                int mi = 0, ei = 0;
                int mSize = orderedMonsters.size(), eSize = extras.size();
                while (mi < mSize || ei < eSize) {
                    double mY = mi < mSize ? (orderedMonsters.get(mi).getY() + GamePanel.TILE_SIZE) : Double.MAX_VALUE;
                    double eY = ei < eSize ? extras.get(ei).sortY() : Double.MAX_VALUE;
                    double nextY = Math.min(mY, eY);
                    if (!playerDrawn && playerFeetY <= nextY) {
                        world.setComposite(playerComposite);
                        player.draw(world);
                        weaponManager.draw(world, wielderView, context);
                        world.setComposite(oldComposite);
                        playerDrawn = true;
                    }
                    if (mY <= eY) {
                        Monster monster = orderedMonsters.get(mi++);
                        drawMonster(world, monster);
                        if (drawHitboxes) MonsterRenderer.drawDebugHitboxes(world, monster);
                    } else {
                        extras.get(ei++).draw(world);
                    }
                }
                if (!playerDrawn) {
                    world.setComposite(playerComposite);
                    player.draw(world);
                    weaponManager.draw(world, wielderView, context);
                    world.setComposite(oldComposite);
                }
                context.clearExtraEntities();
                if(drawHitboxes){
                    world.setColor(new Color(255,80,70,170));
                    int cursorX = (int) context.worldX(aimX), cursorY = (int) context.worldY(aimY);
                    world.drawOval(cursorX-18,cursorY-18,36,36);
                    world.drawLine((int)wielderView.x()+14,(int)wielderView.y()+14,cursorX,cursorY);
                    world.setColor(new Color(70,245,255,220));
                    world.drawRect((int)Math.round(player.getX()),(int)Math.round(player.getY()),
                            GamePanel.TILE_SIZE,GamePanel.TILE_SIZE);
                }
                // 4. AIR_FX: projectiles, particles, slashes and afterimages.
                effects.drawAirEffects(world);
                EnemyBulletManager.draw(world);
                weaponManager.drawTop(world,wielderView,context);
                context.drawHitboxes(world);
                drawMapMonsterStatuses(g2);

                // 5. OVERLAY: map canopy/roof layer (currently map darkness and fog).
                world.translate(cameraX + mapOffsetX, cameraY + mapOffsetY);
                gameMap.drawOverlay(world, cameraX + mapOffsetX, cameraY + mapOffsetY, mapViewW, mapViewH);
                world.translate(-(cameraX + mapOffsetX), -(cameraY + mapOffsetY));

                // 6. WORLD_UI: monster health bars and floating damage numbers.
                gsm.gp.drawMonsterHealthBars(world, MONSTER_VISUAL_SCALE);
                effects.drawWorldUi(world);
            } finally {
                world.dispose();
            }
        }

        // 7. SCREEN_FX
        if (flashRemaining > 0) {
            Graphics2D flash = (Graphics2D) g2.create();
            try {
                float alpha = (float) (flashOpacity * Math.min(1, flashRemaining / Math.max(.001, flashDuration * .35)));
                flash.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
                flash.setColor(Color.WHITE);
                flash.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
            } finally { flash.dispose(); }
        }
    }

    @Override
    public void drawHud(Graphics2D g2) {
        // 8. HUD: screen-space, drawn directly at panel resolution after pixel-art blit.
        Player player = gsm.gp.getPlayer();
        drawBossHealthBar(g2);
        if (player != null) {
            String nearbyGroundItem = mapInteraction.getNearbyGroundItemName(
                    player.getX() + GamePanel.TILE_SIZE / 2.0,
                    player.getY() + GamePanel.TILE_SIZE / 2.0);
            hud.draw(g2, weaponManager, player, nearbyGroundItem);
        }

        // --- Minimap: square 220×220, top-right corner ---
        final int MM_SIZE = 220;
        final int MM_X = GamePanel.GAME_WIDTH - MM_SIZE - 4;
        final int MM_Y = 44;
        java.util.List<double[]> monsterDots = new java.util.ArrayList<>();
        for (Monster m : gsm.gp.getMonsters()) {
            if (m.isAlive()) {
                monsterDots.add(new double[]{m.x(), m.y(), m.isEncounterBoss() ? 1.0 : 0.0});
            }
        }
        gameMap.drawMinimap(g2, MM_X, MM_Y, MM_SIZE, MM_SIZE, monsterDots, mapInteraction.getPoiPositions(), 3.5);

        // --- Level label below minimap ---
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g2.setColor(new Color(10, 12, 18, 200));
        g2.fillRoundRect(MM_X, MM_Y + MM_SIZE + 4, MM_SIZE, 38, 8, 8);
        g2.setColor(new Color(255, 231, 178));
        String levelTitle = tutorialMode
                ? "Hướng dẫn · " + gameMap.getLevelName()
                : "Màn " + (gameMap.getLevel() + 1) + " · " + gameMap.getLevelName();
        g2.drawString(levelTitle,
                MM_X + 8, MM_Y + MM_SIZE + 18);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        g2.setColor(new Color(180, 205, 235));
        g2.drawString("[M] Xem bản đồ lớn", MM_X + 8, MM_Y + MM_SIZE + 32);

        if (messageSeconds > 0 || finished) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            int width = g2.getFontMetrics().stringWidth(mapMessage) + 24;
            int x = (GamePanel.GAME_WIDTH - width) / 2;
            g2.setColor(new Color(10, 12, 18, 240));
            g2.fillRect(x - 1, 91, width + 2, 32);
            g2.setColor(new Color(24, 30, 44, 230));
            g2.fillRect(x, 92, width, 30);
            g2.setColor(new Color(90, 130, 180));
            g2.drawRect(x, 92, width, 30);
            g2.setColor(Color.WHITE);
            g2.drawString(mapMessage, x + 12, 112);
        }

        // 9. LARGE_MAP: full map overlay when M is pressed
        if (showLargeMap) {
            drawLargeMap(g2, monsterDots);
        }
    }

    private void drawLargeMap(Graphics2D g2, List<double[]> monsterDots) {
        // Nền tối mờ toàn cảnh
        g2.setColor(new Color(0, 0, 0, 195));
        g2.fillRect(0, 0, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);

        int mapW = 760, mapH = 460;
        int mapX = (GamePanel.GAME_WIDTH - mapW) / 2;
        int mapY = (GamePanel.GAME_HEIGHT - mapH) / 2;

        var oldHints = g2.getRenderingHints();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // KHUNG HỘP THOẠI 16-BIT RETRO WINDOW (Phẳng, viền chạm trổ kim loại)
        // 1px viền đen ngoài
        g2.setColor(new Color(10, 12, 18));
        g2.fillRect(mapX - 2, mapY - 2, mapW + 4, mapH + 4);

        // Nền đá phiến xanh đen đậm
        g2.setColor(new Color(16, 20, 30, 252));
        g2.fillRect(mapX, mapY, mapW, mapH);

        // Viền gờ kim loại 16-bit (Beveled frame: Sáng trên/trái, Tối dưới/phải)
        g2.setColor(new Color(100, 140, 190));
        g2.fillRect(mapX, mapY, mapW, 2);
        g2.fillRect(mapX, mapY, 2, mapH);
        g2.setColor(new Color(25, 35, 52));
        g2.fillRect(mapX, mapY + mapH - 2, mapW, 2);
        g2.fillRect(mapX + mapW - 2, mapY, 2, mapH);

        // 4 Đinh tán kim loại 16-bit (Rivets) ở 4 góc cửa sổ
        g2.setColor(new Color(255, 220, 80));
        g2.fillRect(mapX + 3, mapY + 3, 3, 3);
        g2.fillRect(mapX + mapW - 6, mapY + 3, 3, 3);
        g2.fillRect(mapX + 3, mapY + mapH - 6, 3, 3);
        g2.fillRect(mapX + mapW - 6, mapY + mapH - 6, 3, 3);

        // Thanh tiêu đề 16-bit (Header Bar)
        g2.setColor(new Color(24, 32, 48));
        g2.fillRect(mapX + 2, mapY + 2, mapW - 4, 32);
        g2.setColor(new Color(60, 80, 110));
        g2.fillRect(mapX + 2, mapY + 34, mapW - 4, 1); // Rãnh chia 1px

        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        g2.setColor(new Color(255, 230, 160));
        g2.drawString("BẢN ĐỒ TOÀN CẢNH · MÀN " + (gameMap.getLevel() + 1) + " - " + gameMap.getLevelName(),
                mapX + 16, mapY + 23);

        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g2.setColor(new Color(180, 200, 220));
        String closeHint = "[M] hoặc [ESC] để đóng";
        int hintW = g2.getFontMetrics().stringWidth(closeHint);
        g2.drawString(closeHint, mapX + mapW - hintW - 16, mapY + 23);

        // Khung nhìn bản đồ lõm 16-bit (Inset Viewport)
        int viewX = mapX + 14;
        int viewY = mapY + 44;
        int viewW = mapW - 28;
        int viewH = mapH - 80;

        // Viền lõm inset viewport
        g2.setColor(new Color(8, 12, 18));
        g2.fillRect(viewX - 2, viewY - 2, viewW + 4, viewH + 4);
        g2.setColor(new Color(20, 25, 36));
        g2.fillRect(viewX - 1, viewY - 1, viewW + 2, viewH + 2);

        gameMap.drawMinimap(g2, viewX, viewY, viewW, viewH, monsterDots, mapInteraction.getPoiPositions(), 1.0);

        g2.setRenderingHints(oldHints);

        // Bottom legend
        int legY = mapY + mapH - 12;
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));

        int lx = mapX + 16;

        // Lobby
        g2.setColor(new Color(120, 200, 140));
        g2.fillRect(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Sảnh", lx + 14, legY);
        lx += 55;

        // Normal Room
        g2.setColor(new Color(170, 170, 190));
        g2.fillRect(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Phòng quái", lx + 14, legY);
        lx += 85;

        // Cleared
        g2.setColor(new Color(110, 110, 130));
        g2.fillRect(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Đã dọn dẹp", lx + 14, legY);
        lx += 85;

        // Boss
        g2.setColor(new Color(200, 60, 50));
        g2.fillRect(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Phòng Boss", lx + 14, legY);
        lx += 82;

        // Event
        g2.setColor(new Color(255, 215, 0));
        g2.fillRect(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Event", lx + 14, legY);
        lx += 52;

        // Shop
        g2.setColor(new Color(55, 205, 225));
        g2.fillRect(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Shop", lx + 14, legY);
        lx += 48;

        // Player
        g2.setColor(new Color(60, 210, 255));
        g2.fillOval(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Bạn", lx + 14, legY);
        lx += 50;

        // Monster
        g2.setColor(new Color(255, 45, 45));
        g2.fillOval(lx, legY - 9, 10, 10);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Quái", lx + 14, legY);
        lx += 50;

        // Chest
        g2.setColor(new Color(255, 215, 0));
        int[] clx = {lx + 5, lx + 9, lx + 5, lx + 1};
        int[] cly = {legY - 9, legY - 5, legY - 1, legY - 5};
        g2.fillPolygon(clx, cly, 4);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Rương", lx + 13, legY);
        lx += 60;

        // Shrine
        g2.setColor(new Color(60, 240, 210));
        int[] slx = {lx + 5, lx + 9, lx + 5, lx + 1};
        int[] sly = {legY - 9, legY - 5, legY - 1, legY - 5};
        g2.fillPolygon(slx, sly, 4);
        g2.setColor(new Color(230, 230, 240));
        g2.drawString("Suối/Đài", lx + 13, legY);
    }

    private void drawBossHealthBar(Graphics2D g) {
        Room room = gameMap.getActiveRoom();
        if (room == null || !room.isBoss()) return;
        List<Monster> occupants = roomMonsters.get(room);
        if (occupants == null) return;
        for (Monster monster : occupants) {
            if (!monster.isEncounterBoss() || !monster.isAlive()) continue;
            int width = Math.min(380, (GamePanel.GAME_WIDTH - 120) / 2);
            int x = (GamePanel.GAME_WIDTH - width) / 2;
            MonsterHealthBar.drawBoss(g, x, 12, width, monster.getHpPercentage() / 100.0);
            return;
        }
    }

    @Override
    public void keyPressed(int k) {
        boolean ctrl = gsm.gp.getKeyHandler() != null && gsm.gp.getKeyHandler().isCtrlDown();
        boolean shift = gsm.gp.getKeyHandler() != null && gsm.gp.getKeyHandler().isShiftDown();

        if (ctrl && shift) {
            int targetLevel = -1;
            if (k == KeyEvent.VK_1 || k == KeyEvent.VK_NUMPAD1 || k == KeyEvent.VK_EXCLAMATION_MARK) targetLevel = 0;
            else if (k == KeyEvent.VK_2 || k == KeyEvent.VK_NUMPAD2 || k == KeyEvent.VK_AT) targetLevel = 1;
            else if (k == KeyEvent.VK_3 || k == KeyEvent.VK_NUMPAD3 || k == KeyEvent.VK_NUMBER_SIGN) targetLevel = 2;
            else if (k == KeyEvent.VK_4 || k == KeyEvent.VK_NUMPAD4 || k == KeyEvent.VK_DOLLAR) targetLevel = 3;
            else if (k == KeyEvent.VK_5 || k == KeyEvent.VK_NUMPAD5) targetLevel = 4;

            if (targetLevel >= 0) {
                jumpToLevel(targetLevel);
                return;
            }
        }

        if (finished) {
            if (k == KeyEvent.VK_ESCAPE
                    || (tutorialMode && (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE))) {
                gsm.showMenu();
            }
            return;
        }
        if (k == KeyEvent.VK_M) {
            showLargeMap = !showLargeMap;
            return;
        }
        if (k == KeyEvent.VK_ESCAPE) {
            if (hud.hasSelectedItem()) {
                hud.clearSelectedItem();
                return;
            }
            if (showLargeMap) {
                showLargeMap = false;
                return;
            }
            Player player=gsm.gp.getPlayer();if(player!=null)weaponManager.onPause(wielderView,context);
            requestSlowMotion(0,1);
            gsm.changeState(new PauseState(gsm, this));
            return;
        } else if (k == KeyEvent.VK_E) {
            if (!playerStunned() && !showLargeMap) {
                Player player = gsm.gp.getPlayer();
                if (player != null) {
                    double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
                    double py = player.getY() + GamePanel.TILE_SIZE / 2.0;
                    if (hud.hasSelectedItem()) {
                        if (mapInteraction.swapSelectedSlotWithGroundItem(
                                hud.getSelectedSlotIndex(), px, py, player, effects)) {
                            hud.clearSelectedItem();
                            syncWeaponAndItemSynergies(player);
                        }
                    } else if (mapInteraction.interact(px, py, player, weaponManager, effects, gsm.gp.getMonsters())) {
                        syncWeaponAndItemSynergies(player);
                    }
                }
            }
        } else if(k==KeyEvent.VK_Q){if(!playerStunned() && !showLargeMap)weaponManager.cast(1,wielderView);
        } else if(k==ULTIMATE_KEY){if(!playerStunned() && !showLargeMap)weaponManager.cast(2,wielderView);
        } else if(k==KeyEvent.VK_F1){openDebugMenu();
        } else if(k==KeyEvent.VK_F3){drawHitboxes=!drawHitboxes;context.setDrawHitboxes(drawHitboxes);
        } else if(k==KeyEvent.VK_F4){
            weaponManager.debugFillEnergy();
            Player player = gsm.gp.getPlayer();
            if (player != null) {
                player.hp = player.getMaxHp();
                player.shield = player.getMaxShield();
            }
            mapMessage = "F4: Đã hồi đầy Năng lượng Ulti, Kỹ năng, HP và Giáp!";
            messageSeconds = 2.5;
        } else if(k==KeyEvent.VK_F5){
            debugKillRoomMonsters();
        } else if(k==KeyEvent.VK_F6){
            Player p = gsm.gp.getPlayer();
            if (p != null) {
                p.setInvincible(!p.isInvincible());
                mapMessage = "F6: Bất tử " + (p.isInvincible() ? "BẬT" : "TẮT");
                messageSeconds = 2.5;
            }
        } else if(k>=KeyEvent.VK_1&&k<=KeyEvent.VK_3){
            if (weaponManager.selectEquipped(k-KeyEvent.VK_0)) {
                syncWeaponAndItemSynergies(gsm.gp.getPlayer());
            }
        }
    }

    @Override
    public void keyReleased(int k) {
    }

    @Override public void mouseMoved(int x,int y){aimX=x;aimY=y;selectCombatTarget();}
    @Override public void mousePressed(int x,int y){if(finished||showLargeMap)return;if(hud.handleClick(x,y))return;if(playerStunned())return;aimX=x;aimY=y;selectCombatTarget();weaponManager.setBasicAttackHeld(true);weaponManager.cast(0,wielderView);}
    @Override public void mouseReleased(int x,int y){aimX=x;aimY=y;weaponManager.setBasicAttackHeld(false);}
    @Override public void cancelMouseInput(){weaponManager.setBasicAttackHeld(false);}

    private void onWeaponDamage(double amount){
        weaponManager.current().onDamageDealt(amount);
        Player player = gsm.gp.getPlayer();
        if (player != null && amount > 0) {
            double lifesteal = player.getItems().getDemonHeartLifesteal(weaponManager.current());
            if (lifesteal > 0) {
                player.heal(Math.max(1, (int) Math.round(amount * lifesteal)));
            }
        }
    }
    private void refreshCombatTargets(){
        combatTargets.clear();
        for(Monster monster:gsm.gp.getMonsters())if(monster.isAlive())combatTargets.add(monster);
        selectCombatTarget();
    }
    private void selectCombatTarget(){
        CombatTarget closest=null;double best=Double.POSITIVE_INFINITY;
        double cursorX=context.worldX(aimX),cursorY=context.worldY(aimY);
        for(CombatTarget candidate:combatTargets){
            if(candidate==null||!candidate.isAlive())continue;
            double dx=candidate.aimX()-cursorX,dy=candidate.aimY()-cursorY,distance=dx*dx+dy*dy;
            if(distance<best){best=distance;closest=candidate;}
        }
        context.setTarget(closest);
    }
    private boolean playerStunned() {
        Player player = gsm.gp.getPlayer();
        return mapStunSeconds > 0 || (player != null && player.isStunned());
    }
    private void updateMapMonsterStatuses(double dt) {
        mapMonsterStatuses.entrySet().removeIf(entry -> {
            MapStatus status = entry.getValue();
            status.update(dt);
            return !entry.getKey().isAlive() || status.isExpired();
        });
    }
    private void drawMapMonsterStatuses(Graphics2D g2) {
        Graphics2D statusGraphics = (Graphics2D) g2.create();
        try {
            for (Map.Entry<Monster, MapStatus> entry : mapMonsterStatuses.entrySet()) {
                Monster monster = entry.getKey();
                int icon = entry.getValue().icon();
                if (monster.isAlive() && icon >= 0) {
                    gameMap.drawStatusIcon(statusGraphics, cameraX, cameraY, icon,
                            monster.aimX(), monster.aimY(), GamePanel.TILE_SIZE,
                            System.identityHashCode(monster));
                }
            }
        } finally {
            statusGraphics.dispose();
        }
    }
    private void drawMonster(Graphics2D g, Monster monster) {
        var old = g.getTransform();
        try {
            double anchorX = monster.getX() + GamePanel.TILE_SIZE / 2.0;
            double anchorY = monster.getY() + GamePanel.TILE_SIZE;
            g.translate(anchorX, anchorY);
            double scale = monster.usesGlobalVisualScale()
                    ? MONSTER_VISUAL_SCALE * (monster.isEncounterBoss() ? 1.20 : 1.0)
                    : 1.0;
            g.scale(scale, scale);
            g.translate(-anchorX, -anchorY);
            monster.setVisualScale(scale);   // hitbox phong theo hinh
            monster.draw(g);
            MonsterRenderer.drawBulletHellTelegraph(g, monster);
        } finally {
            g.setTransform(old);
        }
    }
    private void requestScreenShake(double intensity,double seconds){shakeStrength=Math.max(shakeStrength,intensity);shakeRemaining=Math.max(shakeRemaining,seconds);}
    private void requestHitStop(double seconds){hitStopRemaining=Math.max(hitStopRemaining,seconds);}
    private void requestSlowMotion(double seconds,double factor){if(seconds<=0){slowMotionRemaining=0;slowMotionFactor=1;return;}slowMotionRemaining=Math.max(slowMotionRemaining,seconds);slowMotionFactor=Math.min(slowMotionFactor,factor);}
    private final class CombatControl implements WielderControl{
        private double lockSeconds,opacitySeconds=0,opacity=1,invulnerableSeconds,untargetableSeconds,damageReductionSeconds,damageReduction;
        private double movementSpeedMultiplier=1,movementSpeedSeconds;
        private double lockedCameraX, lockedCameraY;
        private boolean cameraLocked;
        private boolean untargetable; private Player player;
        void update(double dt){lockSeconds=Math.max(0,lockSeconds-dt);opacitySeconds=Math.max(0,opacitySeconds-dt);invulnerableSeconds=Math.max(0,invulnerableSeconds-dt);untargetableSeconds=Math.max(0,untargetableSeconds-dt);damageReductionSeconds=Math.max(0,damageReductionSeconds-dt);movementSpeedSeconds=Math.max(0,movementSpeedSeconds-dt);if(movementSpeedSeconds==0)movementSpeedMultiplier=1;if(opacitySeconds==0)opacity=1;if(untargetableSeconds==0)untargetable=false;if(damageReductionSeconds==0)damageReduction=0;syncDamageReduction();}
        boolean movementLocked(){return lockSeconds>0;} double opacity(){return opacity;}
        boolean untargetable(){return untargetable;}
        double movementSpeedMultiplier(){return movementSpeedMultiplier;}
        public void lockMovement(double seconds){lockSeconds=Math.max(lockSeconds,seconds);}
        public void setOpacity(double value,double seconds){opacity=Math.max(.1,Math.min(1,value));opacitySeconds=seconds<=0?0:Math.max(opacitySeconds,seconds);}
        public void grantInvulnerability(double seconds){invulnerableSeconds=Math.max(invulnerableSeconds,seconds);}
        public void clearInvulnerability(){invulnerableSeconds=0;}
        public void setUntargetable(boolean enabled,double seconds){untargetable=enabled;untargetableSeconds=enabled?Math.max(untargetableSeconds,seconds):0;}
        public void setMovementSpeedMultiplier(double multiplier,double seconds){movementSpeedMultiplier=Math.max(.1,multiplier);movementSpeedSeconds=Math.max(0,seconds);}
        public void teleport(double x,double y){if(player!=null)player.teleport(x,y);}
        public void unlockMovement(){lockSeconds=0;}
        public void lockCamera(){lockedCameraX=PlayState.this.cameraX;lockedCameraY=PlayState.this.cameraY;cameraLocked=true;}
        public void focusCameraAt(double worldX,double worldY){lockedCameraX=Math.max(0,Math.min(gameMap.getWidth()-GamePanel.GAME_WIDTH,worldX-GamePanel.GAME_WIDTH/2.0));lockedCameraY=Math.max(0,Math.min(gameMap.getHeight()-GamePanel.GAME_HEIGHT,worldY-GamePanel.GAME_HEIGHT/2.0));cameraLocked=true;}
        public void setCameraZoom(double zoom,double seconds){cameraZoomStart=PlayState.this.cameraZoom;cameraZoomTarget=Math.max(.55,Math.min(1.35,BASE_CAMERA_ZOOM*zoom));cameraZoomElapsed=0;cameraZoomDuration=Math.max(0,seconds);if(cameraZoomDuration==0)PlayState.this.cameraZoom=cameraZoomTarget;}
        public void flashScreen(double seconds,double opacity){flashDuration=Math.max(.001,seconds);flashRemaining=flashDuration;flashOpacity=Math.max(0,Math.min(1,opacity));}
        public void unlockCamera(){cameraLocked=false;}
        boolean cameraLocked(){return cameraLocked;}
        public void setDamageReduction(double fraction,double seconds){damageReduction=Math.max(damageReduction,Math.max(0,Math.min(1,fraction)));damageReductionSeconds=Math.max(damageReductionSeconds,seconds);syncDamageReduction();}
        public double damageReduction(){return (invulnerableSeconds>0)?1.0:(damageReductionSeconds>0?damageReduction:0);}
        private void syncDamageReduction(){if(player!=null)player.setIncomingDamageReduction(damageReduction());}
    }
    private static final class MapStatus {
        private double shockSeconds;
        private double dizzySeconds;

        void applyStun(double seconds, String source) {
            dizzySeconds = Math.max(dizzySeconds, seconds);
            if ("lightning".equals(source)) {
                shockSeconds = Math.max(shockSeconds, .35);
            }
        }

        void update(double dt) {
            shockSeconds = Math.max(0, shockSeconds - dt);
            dizzySeconds = Math.max(0, dizzySeconds - dt);
        }

        int icon() {
            if (shockSeconds > 0) return GameMap.ICON_SHOCK;
            if (dizzySeconds > 0) return GameMap.ICON_DIZZY;
            return -1;
        }

        boolean isExpired() {
            return shockSeconds <= 0 && dizzySeconds <= 0;
        }
    }
}