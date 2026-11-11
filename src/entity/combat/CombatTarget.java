package entity.combat;

/** A live entity that can receive weapon damage and combat effects. */
public interface CombatTarget {
    double x();
    double y();
    double radius();
    long deathRevision();
    boolean crowdControlImmune();
    boolean isAlive();
    void apply(StatusEffect effect);
    void removeStatus(StatusEffect.Type type);
    /** Immobilizes this target for a guaranteed trap effect, even if it resists ordinary crowd control. */
    default void trapFor(double seconds) {
        apply(new StatusEffect(StatusEffect.Type.ROOTED, seconds, 1));
    }
    void knockback(double angle, double distance, double duration);
    void takeDamage(double amount);

    /** Point used to pick the target with the mouse; defaults to its hitbox center. */
    default double aimX() { return x(); }
    default double aimY() { return y(); }
}
