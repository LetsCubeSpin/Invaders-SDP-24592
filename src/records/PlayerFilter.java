package records;

/** Player counts the run list on the records page shows, switched with P. */
public enum PlayerFilter {
    /** Every run. */
    ALL,
    /** Runs played by one player. */
    ONE_PLAYER,
    /** Runs played by two players. */
    TWO_PLAYERS;

    /** @return the filter P switches to, wrapping around. */
    public PlayerFilter next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** @return whether this filter shows the given run. */
    public boolean matches(final RunRecord run) {
        return this == ALL
                || (this == TWO_PLAYERS) == run.getMode().isTwoPlayer();
    }
}
