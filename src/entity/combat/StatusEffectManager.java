package entity.combat;

import java.util.ArrayList;
import java.util.List;

/** Central duration and stacking rules for temporary combat effects. */
public final class StatusEffectManager {
    private final List<StatusEffect> active=new ArrayList<>();
    public void apply(StatusEffect next){
        for(int i=0;i<active.size();i++){StatusEffect old=active.get(i);if(old.type()==next.type()){active.set(i,new StatusEffect(old.type(),Math.max(old.remainingSeconds(),next.remainingSeconds()),Math.max(old.magnitude(),next.magnitude())));return;}}
        active.add(next);
    }
    public void remove(StatusEffect.Type type){active.removeIf(effect->effect.type()==type);}
    public void update(double dt){for(int i=active.size()-1;i>=0;i--){StatusEffect e=active.get(i);double remaining=e.remainingSeconds()-dt;if(remaining<=0)active.remove(i);else active.set(i,new StatusEffect(e.type(),remaining,e.magnitude()));}}
    public boolean has(StatusEffect.Type type){return active.stream().anyMatch(e->e.type()==type);}
    public double magnitude(StatusEffect.Type type){return active.stream().filter(e->e.type()==type).mapToDouble(StatusEffect::magnitude).max().orElse(0);}
    public List<StatusEffect> all(){return List.copyOf(active);}
}
