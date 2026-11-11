package entity.combat;

public record DamageInfo(double amount, String source, DamageType type) {
    public enum DamageType { PHYSICAL, PROJECTILE, MAGIC }
}
