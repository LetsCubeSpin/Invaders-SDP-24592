package entity;

/** Bullet loadout metadata retained for Story route previews. */
public enum BulletType {
    NORMAL(-6, 1, 0),
    RAPID(-6, 2, 100),
    MULTI(-6, 3, 0);

    private final int speed;
    private final int shotCount;
    private final int shotDelay;

    BulletType(final int speed, final int shotCount, final int shotDelay) {
        this.speed = speed;
        this.shotCount = shotCount;
        this.shotDelay = shotDelay;
    }

    public int getSpeed() {
        return this.speed;
    }

    public int getShotCount() {
        return this.shotCount;
    }

    public int getShotDelay() {
        return this.shotDelay;
    }
}
