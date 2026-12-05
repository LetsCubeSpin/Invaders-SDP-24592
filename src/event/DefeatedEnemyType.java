package event;

/**
 * Classification of a defeated enemy, carried by {@link EnemyDefeatedEvent}.
 *
 * <p>A listener reads this instead of deriving the kind of enemy from a
 * score, a colour or a sprite. The classification is recorded when the enemy
 * is created, so it stays valid after the animation frame has changed and
 * after destruction has replaced the sprite with an explosion.</p>
 */
public enum DefeatedEnemyType {
    /** Weakest normal enemy, either animation frame. */
    A,
    /** Medium normal enemy, either animation frame. */
    B,
    /** Strongest normal enemy, either animation frame. */
    C,
    /** Special enemy that crosses the top of the screen. */
    BONUS,
    /** Slow boss. */
    BOSS_A,
    /** Fast boss, stronger earlier. */
    BOSS_B,
    /** VESPERA, summons minions **/
    BOSS_C,
    /** Final boss of the Truce route (OBELISK). */
    BOSS_D,
    /** No classification was supplied by the caller. */
    UNKNOWN;

    /**
     * Maps a boss's stable identifier to the event classification used by
     * records and listeners.
     */
    public static DefeatedEnemyType forBossId(final String bossId) {
        if (bossId == null)
            return UNKNOWN;
        switch (bossId) {
        case "BOSS_A":
            return BOSS_A;
        case "BOSS_B":
            return BOSS_B;
        case "BOSS_C":
            return BOSS_C;
        case "BOSS_D":
            return BOSS_D;
        default:
            return UNKNOWN;
        }
    }
}
