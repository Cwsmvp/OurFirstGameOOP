package entity.combat;

import entity.Facing;

/** Read-only view of the character supplied to weapons. */
public interface Wielder {
    double x();
    double y();
    Facing facing();
    /** Pointer position in world pixels, after camera conversion. */
    double aimX();
    double aimY();
    boolean isDodging();
    boolean isBlocking();
    boolean isUntargetable();
}
