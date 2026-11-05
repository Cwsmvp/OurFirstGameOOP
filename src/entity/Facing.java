package entity;

public enum Facing {
    DOWN(0, Math.PI / 2),
    UP(1, -Math.PI / 2),
    LEFT(2, Math.PI),
    RIGHT(3, 0);

    private final int spriteColumn;
    private final double bowAngle;

    Facing(int spriteColumn, double bowAngle) {
        this.spriteColumn = spriteColumn;
        this.bowAngle = bowAngle;
    }

    public int spriteColumn() {
        return spriteColumn;
    }

    public double bowAngle() {
        return bowAngle;
    }
}
