package state;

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
import entity.weapons.WeaponManager;

import java.awt.Graphics2D;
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
import map.Room;

public class PlayState extends GameState {
    private static final int ULTIMATE_KEY=KeyEvent.VK_R;
    private static final double MONSTER_VISUAL_SCALE = 1.10;
    private static final Comparator<Monster> MONSTER_DRAW_ORDER =
            Comparator.comparingInt((Monster monster) -> monster.y + GamePanel.TILE_SIZE);
    private static final Comparator<CombatContext.ExtraEntity> EXTRA_ENTITY_DRAW_ORDER =
            Comparator.comparingDouble(CombatContext.ExtraEntity::sortY);
    private final List<CombatTarget> combatTargets = new ArrayList<>();
    private final List<Monster> monsterDrawOrder = new ArrayList<>();
    private final EffectManager effects = new EffectManager();
    private final CombatHud hud = new CombatHud();
    private final WeaponManager weaponManager;
    private final GameMap gameMap;
    private final Map<Room, List<Monster>> roomMonsters = new HashMap<>();
    private final Map<Monster, MapStatus> mapMonsterStatuses = new HashMap<>();
    private double cameraX, cameraY;
    private double cameraZoom=1,cameraZoomStart=1,cameraZoomTarget=1,cameraZoomElapsed,cameraZoomDuration;
    private double mapSlowSeconds, mapStunSeconds, poisonSeconds, poisonTick;
    private String mapMessage = "";
    private double messageSeconds;
    private boolean finished;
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
        super(gsm);
        weaponManager = new WeaponManager();
        context = new CombatContext(combatTargets,effects,drawHitboxes,combatControl,this::onWeaponDamage,this::requestScreenShake,this::requestHitStop,this::requestSlowMotion);
        gameMap = gsm.gp.getGameMap();
        combatControl.player = gsm.gp.getPlayer();
        connectMap();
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
            public boolean hitByBullet(double x, double y, int damage) {
                return gameMap.hitByBullet(x, y, damage);
            }
            public void damageArea(Hitbox hitbox, int damage) {
                gameMap.damageArea(hitbox::intersects, damage);
            }
        });
        gameMap.setHooks(new MapHooks() {
            @Override public void onRoomEnter(Room room) { spawnRoomMonsters(room); }
            @Override public void damagePlayer(int amount, String source) {
                gsm.gp.getPlayer().takeDamage(amount);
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
                poisonSeconds = Math.max(poisonSeconds, seconds);
            }
            @Override public void onLevelChange(int level) {
                weaponManager.onPause(wielderView, context);
                gsm.gp.getMonsters().clear();
                roomMonsters.clear();
                combatTargets.clear();
                context.setTarget(null);
                mapSlowSeconds = mapStunSeconds = poisonSeconds = poisonTick = 0;
                mapMonsterStatuses.clear();
                combatControl.unlockMovement();
                combatControl.unlockCamera();
                gsm.gp.placePlayerAtSpawn();
                updateCamera();
            }
            @Override public void onGameFinished() {
                finished = true;
                cancelMouseInput();
                onMessage("Đã hoàn thành cả 5 màn! Nhấn Esc để về menu.");
            }
            @Override public void onMessage(String text) {
                mapMessage = text;
                messageSeconds = 4;
            }
        });
    }

    private void spawnRoomMonsters(Room room) {
        int level = gameMap.getLevel();
        int baseCount = switch (room.getType()) {
            case "large" -> 3;
            case "medium" -> 2;
            default -> 1;
        };
        int count = room.isBoss()
                ? 1 + (level >= 3 ? 3 : 2)
                : Math.max(5, baseCount + level / 2);
        List<Monster> spawned = new ArrayList<>();
        int index = 0;
        for (double[] point : gameMap.getSpawnPoints(room, count)) {
            boolean mainBoss = room.isBoss() && index == 0;
            Monster monster = MonsterCatalog.createEncounter(level, mainBoss, room.getPhase(), gsm.gp,
                    gsm.gp.getPlayer(), (int) Math.round(point[0] - GamePanel.TILE_SIZE / 2.0),
                    (int) Math.round(point[1] - (GamePanel.TILE_SIZE * .75 - 1)));
            if (room.isBoss() && !mainBoss) monster.increaseMaxHealth(1.25);
            monster.alertPlayer();
            spawned.add(monster);
            gsm.gp.getMonsters().add(monster);
            index++;
        }
        roomMonsters.put(room, spawned);
    }

    private void updateRoomProgress() {
        Room room = gameMap.getActiveRoom();
        if (room == null) return;
        List<Monster> occupants = roomMonsters.get(room);
        if (occupants == null) return;
        for (Monster monster : occupants) {
            if (monster.isAlive()) return;
        }
        gameMap.clearRoom();
        if (room.isCleared()) roomMonsters.remove(room);
        else spawnRoomMonsters(room); // The final boss has three phases.
    }

    private void updateCamera() {
        if (combatControl.cameraLocked()) {
            cameraX = combatControl.lockedCameraX;
            cameraY = combatControl.lockedCameraY;
            context.setCamera(cameraX, cameraY);
            return;
        }
        Player player = gsm.gp.getPlayer();
        cameraX = Math.max(0, Math.min(gameMap.getWidth() - GamePanel.GAME_WIDTH,
                player.getX() + GamePanel.TILE_SIZE / 2.0 - GamePanel.GAME_WIDTH / 2.0))
                + gameMap.getShakeX();
        cameraY = Math.max(0, Math.min(gameMap.getHeight() - GamePanel.GAME_HEIGHT,
                player.getY() + GamePanel.TILE_SIZE / 2.0 - GamePanel.GAME_HEIGHT / 2.0))
                + gameMap.getShakeY();
        context.setCamera(cameraX, cameraY);
    }

    @Override
    public void update(double deltaSeconds) {
        if(cameraZoomElapsed<cameraZoomDuration){cameraZoomElapsed=Math.min(cameraZoomDuration,cameraZoomElapsed+deltaSeconds);double t=cameraZoomDuration<=0?1:cameraZoomElapsed/cameraZoomDuration,e=t*t*(3-2*t);cameraZoom=cameraZoomStart+(cameraZoomTarget-cameraZoomStart)*e;}
        Player player = gsm.gp.getPlayer();
        if (player != null && player.hp <= 0) {
            gsm.changeState(new DeathState(gsm, this));
            return;
        }
        if (finished) return;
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
            double movementSpeed = combatControl.movementLocked()
                    ? 0
                    : combatControl.movementSpeedMultiplier() * (mapSlowSeconds > 0 ? .5 : 1);
            player.update(simulationDelta, movementSpeed);
        }
        gameMap.update(simulationDelta, player.getX() + GamePanel.TILE_SIZE / 2.0,
                player.getY() + GamePanel.TILE_SIZE / 2.0);
        updateCamera();
        // Cập nhật quái vật (khi pause, hàm này không được gọi nên quái đứng yên)
        gsm.gp.updateMonsters();
        refreshCombatTargets();
        if (player != null && !playerStunned()) weaponManager.update(simulationDelta,wielderView,context);
        updateRoomProgress();
        updateCamera();
        context.update(simulationDelta);
        effects.update(simulationDelta);
        if (player.hp <= 0) {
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
                gameMap.draw(world, cameraX, cameraY, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
                world.translate(-cameraX, -cameraY);

                // 2. GROUND_FX: ground shadows, telegraphs and weapon ground effects.
                weaponManager.drawUnder(world,wielderView,context);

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
                    double mY = mi < mSize ? (orderedMonsters.get(mi).y + GamePanel.TILE_SIZE) : Double.MAX_VALUE;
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
                        if (drawHitboxes) monster.drawDebugHitboxes(world);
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
                weaponManager.drawTop(world,wielderView,context);
                context.drawHitboxes(world);
                drawMapMonsterStatuses(g2);

                // 5. OVERLAY: map canopy/roof layer (currently map darkness and fog).
                world.translate(cameraX, cameraY);
                gameMap.drawOverlay(world, cameraX, cameraY, GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT);
                world.translate(-cameraX, -cameraY);

                // 6. WORLD_UI: monster health bars and floating damage numbers.
                gsm.gp.drawMonsterHealthBars(world);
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
        // 8. HUD: screen-space, drawn after all camera-space layers.
        drawBossHealthBar(g2);
        if (player != null) hud.draw(g2, weaponManager.current(), player);
        gameMap.drawMinimap(g2, GamePanel.GAME_WIDTH - 190, 44, 180, 128);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g2.setColor(new Color(10, 12, 18, 200));
        g2.fillRoundRect(GamePanel.GAME_WIDTH - 260, 178, 250, 28, 8, 8);
        g2.setColor(new Color(255, 231, 178));
        g2.drawString("Màn " + (gameMap.getLevel() + 1) + " · " + gameMap.getLevelName(),
                GamePanel.GAME_WIDTH - 250, 197);
        if (messageSeconds > 0 || finished) {
            int width = g2.getFontMetrics().stringWidth(mapMessage) + 24;
            int x = (GamePanel.GAME_WIDTH - width) / 2;
            g2.setColor(new Color(10, 12, 18, 210));
            g2.fillRoundRect(x, 92, width, 30, 10, 10);
            g2.setColor(Color.WHITE);
            g2.drawString(mapMessage, x + 12, 112);
        }
    }

    private void drawBossHealthBar(Graphics2D g) {
        Room room = gameMap.getActiveRoom();
        if (room == null || !room.isBoss()) return;
        List<Monster> occupants = roomMonsters.get(room);
        if (occupants == null) return;
        for (Monster monster : occupants) {
            if (!monster.isEncounterBoss() || !monster.isAlive()) continue;
            int width = Math.min(760, GamePanel.GAME_WIDTH - 120);
            int x = (GamePanel.GAME_WIDTH - width) / 2;
            MonsterHealthBar.drawBoss(g, x, 12, width, monster.getHpPercentage() / 100.0);
            return;
        }
    }

    @Override
    public void keyPressed(int k) {
        if (finished) {
            if (k == KeyEvent.VK_ESCAPE) gsm.showMenu();
            return;
        }
        if (k == KeyEvent.VK_ESCAPE) {
            Player player=gsm.gp.getPlayer();if(player!=null)weaponManager.onPause(wielderView,context);
            requestSlowMotion(0,1);
            gsm.changeState(new PauseState(gsm, this));
        } else if(k==KeyEvent.VK_Q){if(!playerStunned())weaponManager.cast(1,wielderView);
        } else if(k==ULTIMATE_KEY){if(!playerStunned())weaponManager.cast(2,wielderView);
        } else if(k==KeyEvent.VK_F3){drawHitboxes=!drawHitboxes;context.setDrawHitboxes(drawHitboxes);
        } else if(k==KeyEvent.VK_F4){weaponManager.debugFillEnergy();
        } else if(k>=KeyEvent.VK_1&&k<=KeyEvent.VK_7){weaponManager.select(k-KeyEvent.VK_0);
        }
    }

    @Override
    public void keyReleased(int k) {
    }

    @Override public void mouseMoved(int x,int y){aimX=x;aimY=y;selectCombatTarget();}
    @Override public void mousePressed(int x,int y){if(finished||playerStunned())return;aimX=x;aimY=y;selectCombatTarget();weaponManager.setBasicAttackHeld(true);weaponManager.cast(0,wielderView);}
    @Override public void mouseReleased(int x,int y){aimX=x;aimY=y;weaponManager.setBasicAttackHeld(false);}
    @Override public void cancelMouseInput(){weaponManager.setBasicAttackHeld(false);}

    private void onWeaponDamage(double amount){weaponManager.current().onDamageDealt(amount);}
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
            double anchorX = monster.x + GamePanel.TILE_SIZE / 2.0;
            double anchorY = monster.y + GamePanel.TILE_SIZE;
            g.translate(anchorX, anchorY);
            double scale = MONSTER_VISUAL_SCALE * (monster.isEncounterBoss() ? 1.20 : 1.0);
            g.scale(scale, scale);
            g.translate(-anchorX, -anchorY);
            monster.draw(g);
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
        public void teleport(double x,double y){if(player!=null)player.moveTo(x,y);}
        public void unlockMovement(){lockSeconds=0;}
        public void lockCamera(){lockedCameraX=PlayState.this.cameraX;lockedCameraY=PlayState.this.cameraY;cameraLocked=true;}
        public void focusCameraAt(double worldX,double worldY){lockedCameraX=Math.max(0,Math.min(gameMap.getWidth()-GamePanel.GAME_WIDTH,worldX-GamePanel.GAME_WIDTH/2.0));lockedCameraY=Math.max(0,Math.min(gameMap.getHeight()-GamePanel.GAME_HEIGHT,worldY-GamePanel.GAME_HEIGHT/2.0));cameraLocked=true;}
        public void setCameraZoom(double zoom,double seconds){cameraZoomStart=PlayState.this.cameraZoom;cameraZoomTarget=Math.max(.7,Math.min(1.35,zoom));cameraZoomElapsed=0;cameraZoomDuration=Math.max(0,seconds);if(cameraZoomDuration==0)PlayState.this.cameraZoom=cameraZoomTarget;}
        public void flashScreen(double seconds,double opacity){flashDuration=Math.max(.001,seconds);flashRemaining=flashDuration;flashOpacity=Math.max(0,Math.min(1,opacity));}
        public void unlockCamera(){cameraLocked=false;}
        boolean cameraLocked(){return cameraLocked;}
        public void setDamageReduction(double fraction,double seconds){damageReduction=Math.max(damageReduction,Math.max(0,Math.min(1,fraction)));damageReductionSeconds=Math.max(damageReductionSeconds,seconds);syncDamageReduction();}
        public double damageReduction(){return damageReductionSeconds>0?damageReduction:0;}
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
