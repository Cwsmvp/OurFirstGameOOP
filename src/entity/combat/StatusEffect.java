package entity.combat;

public record StatusEffect(Type type, double remainingSeconds, double magnitude) {
    public enum Type { SLOW, STUNNED, ROOTED, AIRBORNE, INVISIBLE, UNTARGETABLE, DAMAGE_BOOST, ATTACK_SPEED, MARK }
}
