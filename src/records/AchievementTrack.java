package records;

/** Separate achievement progress for one-player and two-player runs. */
public enum AchievementTrack {
    ONE_PLAYER,
    TWO_PLAYERS;

    /** @return the achievement track of the given run mode. */
    public static AchievementTrack forMode(final RunMode mode) {
        if (mode == null)
            throw new IllegalArgumentException("mode must not be null.");
        return mode.isTwoPlayer() ? TWO_PLAYERS : ONE_PLAYER;
    }

    /** @return the other player-count track. */
    public AchievementTrack next() {
        return this == ONE_PLAYER ? TWO_PLAYERS : ONE_PLAYER;
    }
}
