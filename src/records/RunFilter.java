package records;

/** Modes the run list on the records page shows, switched with K. */
public enum RunFilter {
    /** Every run. */
    ALL(null),
    /** Campaign runs only. */
    CAMPAIGN(RunMode.CAMPAIGN),
    /** Infinite Mode runs only. */
    INFINITE(RunMode.INFINITE),
    /** Story runs only. */
    STORY(RunMode.STORY);

    /** The only mode shown, or null for every mode. */
    private final RunMode mode;

    RunFilter(final RunMode mode) {
        this.mode = mode;
    }

    /** @return the filter K switches to, wrapping around. */
    public RunFilter next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** @return whether the run is shown. */
    public boolean matches(final RunRecord run) {
        if (this.mode == null)
            return true;
        if (this.mode == RunMode.CAMPAIGN)
            return run.getMode().isCampaign();
        if (this.mode == RunMode.INFINITE)
            return run.getMode().isInfinite();
        return run.getMode() == this.mode;
    }
}
