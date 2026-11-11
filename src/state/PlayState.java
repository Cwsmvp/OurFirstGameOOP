package state;

import Main.GamePanel;
import entity.Player;
import entity.Facing;
import entity.Monster;
import entity.combat.CombatTarget;
import entity.combat.CombatContext;
import entity.combat.EffectManager;
import entity.combat.Wielder;
import entity.weapons.WeaponManager;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.Color;
import java.awt.AlphaComposite;
import java.util.ArrayList;
import java.util.List;
import entity.combat.WielderControl;

public class PlayState extends GameState {
    private static final int ULTIMATE_KEY=KeyEvent.VK_R;
    private final List<CombatTarget> combatTargets = new ArrayList<>();
    private final EffectManager effects = new EffectManager();
    private final CombatHud hud = new CombatHud();
    private final WeaponManager weaponManager;
    private int aimX = 620, aimY = 270;
    private boolean drawHitboxes;
    private double shakeRemaining, shakeStrength, shakePhase;
    private double hitStopRemaining;
    private double slowMotionRemaining,slowMotionFactor=1;
    private final CombatControl combatControl=new CombatControl();
    private final Wielder wielderView = new Wielder() {
        private Player player() { return gsm.gp.getPlayer(); }
        public double x() { return player().getX(); }
        public double y() { return player().getY(); }
        public Facing facing() { return player().getFacing(); }
        public double aimX() { return aimX; }
        public double aimY() { return aimY; }
        public boolean isDodging() { return false; }
        public boolean isBlocking() { return false; }
        public boolean isUntargetable() { return combatControl.untargetable(); }
    };
    private final CombatContext context;
    public PlayState(GameStateManager gsm) {
        super(gsm);
        weaponManager = new WeaponManager();
        context = new CombatContext(combatTargets,effects,drawHitboxes,combatControl,this::onWeaponDamage,this::requestScreenShake,this::requestHitStop,this::requestSlowMotion);
    }

    @Override
    public void update(double deltaSeconds) {
        if(hitStopRemaining>0){hitStopRemaining=Math.max(0,hitStopRemaining-deltaSeconds);return;}
        double simulationDelta=deltaSeconds;
        if(slowMotionRemaining>0){simulationDelta*=slowMotionFactor;slowMotionRemaining=Math.max(0,slowMotionRemaining-deltaSeconds);if(slowMotionRemaining==0)slowMotionFactor=1;}
        Player player = gsm.gp.getPlayer();
        combatControl.player=player;
        combatControl.update(simulationDelta);
        if (shakeRemaining > 0) shakeRemaining = Math.max(0, shakeRemaining - simulationDelta);
        else shakeStrength = 0;
        shakePhase += simulationDelta;
        if (player != null) {
            if(!combatControl.movementLocked())player.update(simulationDelta,combatControl.movementSpeedMultiplier());
        }
        // Cập nhật quái vật (khi pause, hàm này không được gọi nên quái đứng yên)
        gsm.gp.updateMonsters();
        refreshCombatTargets();
        if (player != null) weaponManager.update(simulationDelta,wielderView,context);
        context.update(simulationDelta);
        effects.update(simulationDelta);
    }

    @Override
    public void draw(Graphics2D g2) {
        Player player = gsm.gp.getPlayer();
        if (player != null) {
            Graphics2D world = (Graphics2D) g2.create();
            try {
                if (shakeRemaining > 0) {
                    double fade = shakeRemaining / .55;
                    world.translate(Math.sin(shakePhase * 43) * shakeStrength * fade,
                            Math.cos(shakePhase * 37) * shakeStrength * fade);
                }
                weaponManager.drawUnder(world,wielderView,context);
                var oldComposite=world.getComposite();
                world.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)combatControl.opacity()));
                player.draw(world);
                world.setComposite(oldComposite);
                world.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,(float)combatControl.opacity()));
                weaponManager.draw(world,wielderView,context);
                world.setComposite(oldComposite);
                if(drawHitboxes){
                    world.setColor(new Color(255,80,70,170));
                    world.drawOval(aimX-18,aimY-18,36,36);
                    world.drawLine((int)wielderView.x()+14,(int)wielderView.y()+14,aimX,aimY);
                    world.setColor(new Color(70,245,255,220));
                    world.drawRect((int)Math.round(player.getX()),(int)Math.round(player.getY()),
                            GamePanel.TILE_SIZE,GamePanel.TILE_SIZE);
                }
                effects.draw(world);
                weaponManager.drawTop(world,wielderView,context);
                context.drawHitboxes(world);
            } finally {
                world.dispose();
            }
        }

        // Vẽ quái vật
        gsm.gp.drawMonsters(g2, drawHitboxes);
        if (player != null) hud.draw(g2, weaponManager.current(), player);
    }

    @Override
    public void keyPressed(int k) {
        if (k == KeyEvent.VK_ESCAPE) {
            Player player=gsm.gp.getPlayer();if(player!=null)weaponManager.onPause(wielderView,context);
            requestSlowMotion(0,1);
            gsm.changeState(new PauseState(gsm, this));
        } else if(k==KeyEvent.VK_Q){weaponManager.cast(1,wielderView);
        } else if(k==ULTIMATE_KEY){weaponManager.cast(2,wielderView);
        } else if(k==KeyEvent.VK_F3){drawHitboxes=!drawHitboxes;context.setDrawHitboxes(drawHitboxes);
        } else if(k==KeyEvent.VK_F4){weaponManager.debugFillEnergy();
        } else if(k>=KeyEvent.VK_1&&k<=KeyEvent.VK_7){weaponManager.select(k-KeyEvent.VK_0);
        }
    }

    @Override
    public void keyReleased(int k) {
    }

    @Override public void mouseMoved(int x,int y){aimX=x;aimY=y;selectCombatTarget();}
    @Override public void mousePressed(int x,int y){aimX=x;aimY=y;selectCombatTarget();weaponManager.setBasicAttackHeld(true);weaponManager.cast(0,wielderView);}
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
    private void requestScreenShake(double intensity){shakeStrength=Math.max(shakeStrength,intensity);shakeRemaining=.55;}
    private void requestHitStop(double seconds){hitStopRemaining=Math.max(hitStopRemaining,seconds);}
    private void requestSlowMotion(double seconds,double factor){if(seconds<=0){slowMotionRemaining=0;slowMotionFactor=1;return;}slowMotionRemaining=Math.max(slowMotionRemaining,seconds);slowMotionFactor=Math.min(slowMotionFactor,factor);}
    private final class CombatControl implements WielderControl{
        private double lockSeconds,opacitySeconds=0,opacity=1,invulnerableSeconds,untargetableSeconds,damageReductionSeconds,damageReduction;
        private double movementSpeedMultiplier=1,movementSpeedSeconds;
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
        public void setDamageReduction(double fraction,double seconds){damageReduction=Math.max(damageReduction,Math.max(0,Math.min(1,fraction)));damageReductionSeconds=Math.max(damageReductionSeconds,seconds);syncDamageReduction();}
        public double damageReduction(){return damageReductionSeconds>0?damageReduction:0;}
        private void syncDamageReduction(){if(player!=null)player.setIncomingDamageReduction(damageReduction());}
    }
}
