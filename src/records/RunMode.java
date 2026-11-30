package records;

/**
 * Game mode a run was played in. The constant name is what the profile
 * stores, so renaming a constant breaks saved records.
 */
public enum RunMode {
	/** Campaign stages played in order. */
	CAMPAIGN("Campaign"),
	/** Endless waves with no stages. */
	INFINITE("Infinite"),
	/** The seven story stages with their questions and ending. */
	STORY("Story"),
	/** Campaign stages played by two players. */
	CAMPAIGN_2P("2P Campaign"),
	/** Endless waves played by two players. */
	INFINITE_2P("2P Infinite");

	/** Name shown to the player. */
	private final String displayName;

	RunMode(final String displayName) {
		this.displayName = displayName;
	}

	/** @return the name shown to the player. */
	public String getDisplayName() {
		return this.displayName;
	}

	/**
	 * @return whether runs in this mode have numbered stages.
	 */
	public boolean hasStages() {
		return isCampaign() || this == STORY;
	}

	/** @return whether this is a campaign run, in either player mode. */
	public boolean isCampaign() {
		return this == CAMPAIGN || this == CAMPAIGN_2P;
	}

	/** @return whether this is an infinite run, in either player mode. */
	public boolean isInfinite() {
		return this == INFINITE || this == INFINITE_2P;
	}

	/** @return whether this run was played by two players. */
	public boolean isTwoPlayer() {
		return this == CAMPAIGN_2P || this == INFINITE_2P;
	}
}
