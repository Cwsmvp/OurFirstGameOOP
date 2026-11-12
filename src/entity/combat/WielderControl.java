package entity.combat;

/** Narrow command port; weapons cannot reach or mutate Player fields. */
public interface WielderControl {
    void lockMovement(double seconds);
    void setOpacity(double opacity, double seconds);
    void grantInvulnerability(double seconds);
    void clearInvulnerability();
    void setUntargetable(boolean enabled, double seconds);
    void setMovementSpeedMultiplier(double multiplier, double seconds);
    void teleport(double x, double y);
    void unlockMovement();
    /** Fraction of incoming damage absorbed while a defensive weapon skill is active. */
    void setDamageReduction(double fraction, double seconds);
    double damageReduction();

    /** Keep the gameplay camera at its current position for a short cinematic action. */
    default void lockCamera() { }
    default void focusCameraAt(double worldX, double worldY) { }
    default void setCameraZoom(double zoom, double seconds) { }
    default void flashScreen(double seconds, double opacity) { }

    /** Release a camera lock requested by a weapon action. */
    default void unlockCamera() { }
}
