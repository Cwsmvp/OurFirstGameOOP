package entity.skill;

import entity.combat.CombatContext;
import entity.combat.Wielder;

/** Shared four phase skill timeline. Timings are seconds and damage is delegated to subclasses. */
public abstract class Skill {
    public enum Phase { READY, WINDUP, ACTIVE, RECOVERY, COOLDOWN }
    private final String name;
    private final double windup, active, recovery, cooldown, energyCost;
    private double cooldownMultiplier=1;
    private double itemCooldownScale=1;
    private double actionSpeedScale=1;
    private double dynamicCooldownDuration;
    private Phase phase = Phase.READY;
    private double phaseTime, cooldownRemaining;
    private int charges;

    protected Skill(String name,double windup,double active,double recovery,double cooldown,double energyCost){this.name=name;this.windup=windup;this.active=active;this.recovery=recovery;this.cooldown=cooldown;this.energyCost=energyCost;}
    public final String name(){return name;} public final Phase phase(){return phase;} public final double cooldownRemaining(){return cooldownRemaining;}
    public final double cooldownFraction(){double duration=dynamicCooldownDuration>0?dynamicCooldownDuration:cooldown*cooldownMultiplier*itemCooldownScale;return duration<=0?0:Math.min(1,cooldownRemaining/duration);} public final double energyCost(){return energyCost;}
    /** Adjust future cooldowns for temporary attack-speed effects. */
    public final void setCooldownMultiplier(double multiplier){cooldownMultiplier=Math.max(.1,multiplier);}
    /** Adjust future cooldowns from passive items (e.g. Hourglass). */
    public final void setItemCooldownScale(double scale){itemCooldownScale=Math.max(.1,scale);}
    public final double itemCooldownScale(){return itemCooldownScale;}
    /** Adjust execution and recovery speed from passive items (e.g. Gloves on basic attack). */
    public final void setActionSpeedScale(double scale){actionSpeedScale=Math.max(.1,scale);}
    public final double actionSpeedScale(){return actionSpeedScale;}
    public final boolean ready(){return phase==Phase.READY&&cooldownRemaining<=0;}
    public final boolean activate(){if(!ready())return false;phase=Phase.WINDUP;phaseTime=0;charges=0;return true;}
    public final void update(double dt,Wielder wielder,CombatContext context){
        double effectiveDt=dt*actionSpeedScale;
        if(cooldownRemaining>0)cooldownRemaining=Math.max(0,cooldownRemaining-effectiveDt);
        if(phase==Phase.READY)return;
        if(phase==Phase.COOLDOWN){if(cooldownRemaining<=0){phase=Phase.READY;dynamicCooldownDuration=0;}return;}
        phaseTime+=effectiveDt;
        if(phase==Phase.WINDUP&&phaseTime>=windup){phase=Phase.ACTIVE;phaseTime-=windup;charges=0;onActiveStart(wielder,context);}
        if(phase==Phase.ACTIVE){onActiveUpdate(effectiveDt,wielder,context);if(phaseTime>=active){phase=Phase.RECOVERY;phaseTime-=active;onRecoveryStart(wielder,context);}}
        if(phase==Phase.RECOVERY&&phaseTime>=recovery){phase=Phase.COOLDOWN;phaseTime-=recovery;cooldownRemaining=cooldown*cooldownMultiplier*itemCooldownScale;}
    }
    protected final boolean chargeOnce(){if(charges>0)return false;charges++;return true;}
    protected abstract void onActiveStart(Wielder wielder,CombatContext context);
    protected void onActiveUpdate(double dt,Wielder wielder,CombatContext context){}
    protected void onRecoveryStart(Wielder wielder,CombatContext context){}
    public final void cancelToCooldown(){if(phase==Phase.READY||phase==Phase.COOLDOWN)return;phase=Phase.COOLDOWN;phaseTime=0;cooldownRemaining=cooldown*cooldownMultiplier*itemCooldownScale;}
    /** Starts a runtime-sized cooldown, useful for combo skills with different finish states. */
    public final void beginCooldown(double seconds){double duration=seconds<=0?0:seconds*itemCooldownScale;phaseTime=0;if(duration<=0){phase=Phase.READY;cooldownRemaining=0;dynamicCooldownDuration=0;}else{phase=Phase.COOLDOWN;cooldownRemaining=duration;dynamicCooldownDuration=duration;}}
}
