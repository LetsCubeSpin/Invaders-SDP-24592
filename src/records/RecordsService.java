package records;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadFactory;

import story.Ending;

/**
 * Coordinates run records, achievements, notifications, and local saving.
 *
 * <p>Achievements are checked from their definitions in {@link Achievement}.
 * Only completed runs that meet an achievement's requirements count towards
 * it: a {@link Achievement.Scope#RUN} achievement uses the best of them and
 * a {@link Achievement.Scope#TOTAL} one adds them up, so abandoned runs
 * never count towards a total. RUN achievements that only use enemies
 * defeated and active seconds are also checked during play, and
 * {@link Achievement.Scope#STAGE} achievements when a stage is cleared
 * ({@link #stageCleared}). Stage clears are saved with their run, so
 * {@link Achievement.Scope#STAGE_TOTAL} achievements, like TOTAL ones,
 * only count completed runs.</p>
 */
public final class RecordsService {
    private final ProfileStore store;
    private final ExecutorService writer;
    /** Achievements checked and listed per player-count track. */
    private final Map<AchievementTrack, List<Achievement>> achievements =
            new EnumMap<AchievementTrack, List<Achievement>>(AchievementTrack.class);
    private final Map<String, RunRecord> records = new LinkedHashMap<String, RunRecord>();
    /**
     * Unlock time of each achievement tier, by {@link Achievement#unlockKey}.
     * Keys of achievements this build does not define are kept, so a
     * profile shared with a build that has more achievements keeps them.
     */
    private final Map<AchievementTrack, Map<String, Long>> unlockTimes =
            new EnumMap<AchievementTrack, Map<String, Long>>(AchievementTrack.class);
    private final Set<Ending> seenEndings = EnumSet.noneOf(Ending.class);
    private final Deque<AchievementUnlock> notifications = new ArrayDeque<AchievementUnlock>();
    private final List<AchievementUnlock> currentRunUnlocks = new ArrayList<AchievementUnlock>();
    private final Set<String> seenDefeatEvents = new HashSet<String>();
    /**
     * Progress of each achievement over the completed runs that count
     * towards it: the best run for RUN, the sum for TOTAL.
     */
    private final Map<AchievementTrack, Map<Achievement, Long>> progress =
            new EnumMap<AchievementTrack, Map<Achievement, Long>>(AchievementTrack.class);
    /** Values counted live in the run being played. */
    private StatTally activeRun = new StatTally();
    /** Highest score of completed runs in each achievement track. */
    private final Map<AchievementTrack, Integer> highestScores =
            new EnumMap<AchievementTrack, Integer>(AchievementTrack.class);
    private String activeRunId;
    private AchievementTrack activeTrack = AchievementTrack.ONE_PLAYER;
    private boolean writesBlocked;
    private boolean closed;
    private final String loadWarning;
    private volatile String saveError;
    private long saveRevision;

    public RecordsService(final Path file) {
        this(file, Achievement.values());
    }

    /**
     * Uses other achievement definitions; for tests of tiers, progress and
     * hidden achievements that the game does not define.
     */
    RecordsService(final Path file, final List<Achievement> achievements) {
        for (AchievementTrack track : AchievementTrack.values()) {
            List<Achievement> available = new ArrayList<Achievement>();
            for (Achievement achievement : achievements)
                if (achievement.isAvailableOn(track))
                    available.add(achievement);
            this.achievements.put(track,
                    Collections.unmodifiableList(available));
            this.unlockTimes.put(track, new LinkedHashMap<String, Long>());
            this.progress.put(track, new HashMap<Achievement, Long>());
        }
        this.store = new ProfileStore(file);
		this.writer = Executors.newSingleThreadExecutor(new ThreadFactory() {
			public Thread newThread(final Runnable runnable) {
				Thread thread = new Thread(runnable, "records-profile-writer");
				thread.setDaemon(true);
				return thread;
			}
		});
        try {
            ProfileSnapshot snapshot = this.store.load();
            for (RunRecord record : snapshot.getRecords())
                countRun(record, AchievementTrack.forMode(record.getMode()));
            for (AchievementTrack track : AchievementTrack.values())
                this.unlockTimes.get(track).putAll(snapshot.getUnlockTimes(track));
            this.seenEndings.addAll(snapshot.getSeenEndings());
            countEndings();
        } catch (IOException exception) {
            this.writesBlocked = true;
            this.saveError = "Profile load failed; existing files are protected: "
                    + exception.getMessage();
        }
        this.loadWarning = this.store.getLoadWarning();
    }

    public synchronized void startRun(final String runId) {
        startRun(runId, RunMode.CAMPAIGN);
    }

    public synchronized void startRun(final String runId, final RunMode mode) {
        if (this.closed) throw new IllegalStateException("Records service is closed.");
        if (runId == null || runId.trim().isEmpty()) throw new IllegalArgumentException("runId must not be blank.");
        if (mode == null) throw new IllegalArgumentException("mode must not be null.");
        this.activeRunId = runId;
        this.activeTrack = AchievementTrack.forMode(mode);
        this.activeRun = new StatTally();
        this.seenDefeatEvents.clear();
        this.currentRunUnlocks.clear();
    }

    public synchronized void abandonRun(final String runId) {
        if (runId != null && runId.equals(this.activeRunId)) {
            this.activeRunId = null;
            this.seenDefeatEvents.clear();
        }
    }

    /** Accepts each source event once; safe for a future shared enemy event hook. */
    public synchronized boolean enemyDefeated(final String runId,
            final String eventId) {
        if (this.closed || runId == null || !runId.equals(this.activeRunId)
                || eventId == null || eventId.trim().length() == 0
                || !this.seenDefeatEvents.add(eventId))
            return false;
        this.activeRun.set(Stat.ENEMIES_DEFEATED,
                this.activeRun.get(Stat.ENEMIES_DEFEATED) + 1);
        checkLive(this.activeTrack, System.currentTimeMillis());
        return true;
    }

    public synchronized void activeDuration(final String runId,
            final long durationMillis) {
        if (this.closed || runId == null || !runId.equals(this.activeRunId))
            return;
        this.activeRun.set(Stat.ACTIVE_SECONDS, Math.max(
                this.activeRun.get(Stat.ACTIVE_SECONDS), durationMillis / 1000));
        checkLive(this.activeTrack, System.currentTimeMillis());
    }

    /**
     * Unlocks {@link Achievement#ALL_ENDINGS}. {@link #endingSeen} unlocks
     * it as well once every ending is saved. Meant to be called for
     * {@code event.AllEndingsSeenEvent}, for example
     * {@code publisher.subscribe(AllEndingsSeenEvent.class, e -> records.allEndingsSeen())},
     * as {@code engine.Core} does when the game starts.
     */
    public synchronized void allEndingsSeen() {
        if (!this.closed)
            reach(AchievementTrack.ONE_PLAYER, Achievement.ALL_ENDINGS,
                    Achievement.ALL_ENDINGS.getTierCount(), System.currentTimeMillis());
    }

    /**
     * Saves that an ending was seen, so it is still seen after a restart.
     * Meant to be called for {@code event.EndingReachedEvent}, for example
     * {@code publisher.subscribe(EndingReachedEvent.class, e -> records.endingSeen(e.getEnding()))},
     * as {@code engine.Core} does when the game starts.
     *
     * @param ending
     *            Ending the player saw.
     * @return Whether the ending was new and is being saved.
     */
    public synchronized boolean endingSeen(final Ending ending) {
        if (ending == null)
            throw new IllegalArgumentException("ending must not be null.");
        if (this.closed || !this.seenEndings.add(ending))
            return false;
        countEndings();
        checkProgress(AchievementTrack.ONE_PLAYER, System.currentTimeMillis());
        enqueueSave();
        return true;
    }

    /**
     * @return Endings seen in this or an earlier session, in ending order;
     *         pass them to {@code EndingCollection.restore} on startup.
     */
    public synchronized Set<Ending> getSeenEndings() {
        return Collections.unmodifiableSet(EnumSet.copyOf(this.seenEndings));
    }

    public synchronized boolean completeRun(final RunRecord record) {
        if (this.closed || record == null || this.records.containsKey(record.getRunId()))
            return false;
        // Every save containing a completion achievement also contains its run.
        AchievementTrack track = AchievementTrack.forMode(record.getMode());
        countRun(record, track);
        // Progress covers every completed run, so a RUN achievement added
        // after an earlier run already reached it also unlocks now.
        checkProgress(track, record.getCompletionTimeMillis());
        if (record.getRunId().equals(this.activeRunId))
            this.activeRunId = null;
        enqueueSave();
        return true;
    }

    /** Adds a completed run to the records and to the achievement values. */
    private void countRun(final RunRecord record, final AchievementTrack track) {
        Integer previousHighScore = this.highestScores.get(track);
        boolean beatHighScore = previousHighScore != null
                && record.getScore() > previousHighScore.intValue();
        this.highestScores.put(track, Integer.valueOf(previousHighScore == null
                ? record.getScore()
                : Math.max(previousHighScore.intValue(), record.getScore())));
        this.records.put(record.getRunId(), record);
        StatTally run = StatTally.ofRun(record, beatHighScore);
        List<StatTally> stages = new ArrayList<StatTally>();
        for (StageClear stage : record.getStagesCleared())
            stages.add(stage.toTally());
        for (Achievement achievement : this.achievements.get(track)) {
            if (achievement.getStat().isProfileWide())
                continue;
            boolean perStage = achievement.getScope() == Achievement.Scope.STAGE
                    || achievement.getScope() == Achievement.Scope.STAGE_TOTAL;
            for (StatTally values : perStage ? stages
                    : Collections.singletonList(run))
                if (achievement.counts(values))
                        addProgress(track, achievement,
                                values.get(achievement.getStat()));
        }
    }

    /** Keeps the best value, or adds it up, as the achievement's scope says. */
    private void addProgress(final AchievementTrack track,
            final Achievement achievement, final long value) {
        long current = getProgress(track, achievement);
        boolean best = achievement.getScope() == Achievement.Scope.RUN
                || achievement.getScope() == Achievement.Scope.STAGE;
        this.progress.get(track).put(achievement,
                Long.valueOf(best ? Math.max(current, value)
                : Long.MAX_VALUE - current < value ? Long.MAX_VALUE : current + value));
    }

    /** Sets the progress of the achievements that count seen endings. */
    private void countEndings() {
        for (Achievement achievement : this.achievements.get(
                AchievementTrack.ONE_PLAYER))
            if (achievement.getStat() == Stat.ENDINGS_SEEN)
                this.progress.get(AchievementTrack.ONE_PLAYER).put(achievement,
                        Long.valueOf(this.seenEndings.size()));
    }

    /**
     * Checks the {@link Achievement.Scope#STAGE} achievements against a
     * stage that was just cleared, from {@link RunSession#stageCleared}, so
     * they unlock at once. Stage totals wait for the completed run, which
     * saves its stage clears. Meant to be called for
     * {@code event.LevelCompletedEvent}.
     *
     * @param runId
     *            Run the stage belongs to.
     * @param clear
     *            Values of the cleared stage.
     * @return whether the stage belongs to the active run and was checked.
     */
    public synchronized boolean stageCleared(final String runId,
            final StageClear clear) {
        if (this.closed || clear == null || runId == null
                || !runId.equals(this.activeRunId))
            return false;
        StatTally stage = clear.toTally();
        long now = System.currentTimeMillis();
        for (Achievement achievement : this.achievements.get(this.activeTrack))
            if (achievement.getScope() == Achievement.Scope.STAGE
                    && achievement.counts(stage))
                reach(this.activeTrack, achievement, achievement.tiersReached(
                        stage.get(achievement.getStat())), now);
        return true;
    }

    /** Unlocks every tier the progress of each achievement reaches. */
    private void checkProgress(final AchievementTrack track,
            final long timeMillis) {
        for (Achievement achievement : this.achievements.get(track))
            reach(track, achievement, achievement.tiersReached(
                    getProgress(track, achievement)), timeMillis);
    }

    /** Unlocks the tiers the run being played reaches, where known live. */
    private void checkLive(final AchievementTrack track, final long timeMillis) {
        for (Achievement achievement : this.achievements.get(track))
            if (achievement.isCheckedLive() && achievement.counts(this.activeRun))
                reach(track, achievement, achievement.tiersReached(
                        this.activeRun.get(achievement.getStat())), timeMillis);
    }

    /** Unlocks the first tiers of an achievement, lowest first. */
    private void reach(final AchievementTrack track,
            final Achievement achievement, final int tiers,
            final long timeMillis) {
        if (!achievement.isAvailableOn(track))
            return;
        for (int tier = 1; tier <= tiers; tier++)
            unlock(track, achievement, tier, timeMillis);
    }

    private void unlock(final AchievementTrack track,
            final Achievement achievement, final int tier,
            final long timeMillis) {
        String key = Achievement.unlockKey(achievement.getId(), tier);
        Map<String, Long> trackUnlocks = this.unlockTimes.get(track);
        if (trackUnlocks.containsKey(key))
            return;
        trackUnlocks.put(key, Long.valueOf(timeMillis));
        AchievementUnlock unlock = new AchievementUnlock(achievement, tier);
        this.currentRunUnlocks.add(unlock);
        this.notifications.addLast(unlock);
        enqueueSave();
    }


    private ProfileSnapshot snapshot() {
        return new ProfileSnapshot(new ArrayList<RunRecord>(this.records.values()),
                this.unlockTimes.get(AchievementTrack.ONE_PLAYER),
                this.unlockTimes.get(AchievementTrack.TWO_PLAYERS),
                this.seenEndings);
    }

    public synchronized AchievementUnlock pollNotification() {
        return this.notifications.pollFirst();
    }

    /** @return how many unlock notices wait for {@link #pollNotification}. */
    public synchronized int getPendingNotificationCount() {
        return this.notifications.size();
    }

    /** @return the tiers unlocked since the current run started, in order. */
    public synchronized List<AchievementUnlock> getCurrentRunUnlocks() {
        return Collections.unmodifiableList(
                new ArrayList<AchievementUnlock>(this.currentRunUnlocks));
    }

    /** @return the ten best completed runs, in {@link RunOrder#SCORE} order. */
    public synchronized List<RunRecord> getTopRuns() {
        List<RunRecord> result = getRuns(RunOrder.SCORE, RunFilter.ALL);
        return result.size() > 10 ? result.subList(0, 10) : result;
    }

    /**
     * @return every completed run the filter shows, in the given order, for
     *         the run list of the records page.
     */
    public synchronized List<RunRecord> getRuns(final RunOrder order,
            final RunFilter filter) {
        return getRuns(order, filter, PlayerFilter.ALL);
    }

    /**
     * @return every completed run matching both filters, in the given order.
     */
    public synchronized List<RunRecord> getRuns(final RunOrder order,
            final RunFilter filter, final PlayerFilter playerFilter) {
        if (order == null || filter == null || playerFilter == null)
            throw new IllegalArgumentException(
                    "order and filters must not be null.");
        List<RunRecord> result = new ArrayList<RunRecord>();
        for (RunRecord record : this.records.values())
            if (filter.matches(record) && playerFilter.matches(record))
                result.add(record);
        result.sort(order.comparator());
        return Collections.unmodifiableList(result);
    }

    /** @return the values of every completed run added up, for the stats tab. */
    public synchronized CumulativeStats getCumulativeStats() {
        return new CumulativeStats(this.records.values(), this.seenEndings.size(),
                Ending.values().length);
    }

    /** @return completed records played by one player. */
    public synchronized int getSinglePlayerRecordCount() {
        int count = 0;
        for (RunRecord record : this.records.values())
            if (!record.getMode().isTwoPlayer())
                count++;
        return count;
    }

    /** @return cumulative stats for one-player runs, for the records stats tab. */
    public synchronized CumulativeStats getSinglePlayerCumulativeStats() {
        return new CumulativeStats(singlePlayerRecords(), this.seenEndings.size(),
                Ending.values().length);
    }

    /** @return highest score among one-player runs. */
    public synchronized int getSinglePlayerHighestScore() {
        int result = 0;
        List<RunRecord> singlePlayerRecords = singlePlayerRecords();
        if (!singlePlayerRecords.isEmpty())
            result = Integer.MIN_VALUE;
        for (RunRecord record : singlePlayerRecords)
            result = Math.max(result, record.getScore());
        return result;
    }

    /** @return most enemies defeated in a one-player run. */
    public synchronized int getSinglePlayerMostEnemiesDefeated() {
        int result = 0;
        for (RunRecord record : singlePlayerRecords())
            result = Math.max(result, record.getEnemiesDefeated());
        return result;
    }

    /** @return longest one-player run, in milliseconds. */
    public synchronized long getSinglePlayerLongestSurvivalMillis() {
        long result = 0;
        for (RunRecord record : singlePlayerRecords())
            result = Math.max(result, record.getActiveDurationMillis());
        return result;
    }

    private List<RunRecord> singlePlayerRecords() {
        List<RunRecord> result = new ArrayList<RunRecord>();
        for (RunRecord record : this.records.values())
            if (!record.getMode().isTwoPlayer())
                result.add(record);
        return result;
    }

    public synchronized int getHighestScore() {
        int result = 0;
        if (!this.records.isEmpty())
            result = Integer.MIN_VALUE;
        for (RunRecord record : this.records.values())
            result = Math.max(result, record.getScore());
        return result;
    }

    public synchronized int getMostEnemiesDefeated() {
        int result = 0;
        for (RunRecord record : this.records.values())
            result = Math.max(result, record.getEnemiesDefeated());
        return result;
    }

    public synchronized long getLongestSurvivalMillis() {
        long result = 0;
        for (RunRecord record : this.records.values())
            result = Math.max(result, record.getActiveDurationMillis());
        return result;
    }

    /** @return when the first tier of an achievement unlocked, or null. */
    public synchronized Long getUnlockTime(final Achievement achievement) {
        return getUnlockTime(AchievementTrack.ONE_PLAYER, achievement, 1);
    }

    /** @return when a tier, from 1, of an achievement unlocked, or null. */
    public synchronized Long getUnlockTime(final Achievement achievement,
            final int tier) {
        return getUnlockTime(AchievementTrack.ONE_PLAYER, achievement, tier);
    }

    /** @return when a tier unlocked in the given player-count track, or null. */
    public synchronized Long getUnlockTime(final AchievementTrack track,
            final Achievement achievement, final int tier) {
        if (track == null || achievement == null)
            throw new IllegalArgumentException("track and achievement must not be null.");
        achievement.getTarget(tier);
        if (!achievement.isAvailableOn(track))
            return null;
        return this.unlockTimes.get(track).get(
                Achievement.unlockKey(achievement.getId(), tier));
    }

    /** @return how many tiers of an achievement are unlocked, lowest first. */
    public synchronized int getUnlockedTiers(final Achievement achievement) {
        return getUnlockedTiers(AchievementTrack.ONE_PLAYER, achievement);
    }

    public synchronized int getUnlockedTiers(final AchievementTrack track,
            final Achievement achievement) {
        if (track == null || achievement == null)
            throw new IllegalArgumentException("track and achievement must not be null.");
        if (!achievement.isAvailableOn(track))
            return 0;
        int tiers = 0;
        Map<String, Long> trackUnlocks = this.unlockTimes.get(track);
        while (tiers < achievement.getTierCount() && trackUnlocks.containsKey(
                Achievement.unlockKey(achievement.getId(), tiers + 1)))
            tiers++;
        return tiers;
    }

    /**
     * @return the current value of an achievement's stat over the completed
     *         runs that meet its requirements: the best run for a RUN
     *         achievement, the sum for a TOTAL one, and the same over the
     *         saved stage clears for STAGE and STAGE_TOTAL.
     */
    public synchronized long getProgress(final Achievement achievement) {
        return getProgress(AchievementTrack.ONE_PLAYER, achievement);
    }

    public synchronized long getProgress(final AchievementTrack track,
            final Achievement achievement) {
        if (track == null || achievement == null)
            throw new IllegalArgumentException("track and achievement must not be null.");
        Long value = this.progress.get(track).get(achievement);
        return value == null ? 0 : value.longValue();
    }

    /** @return what the records page shows for each achievement, in order. */
    public synchronized List<AchievementStatus> getAchievementStatuses() {
        return getAchievementStatuses(AchievementTrack.ONE_PLAYER);
    }

    /** @return achievement statuses for the given player-count track. */
    public synchronized List<AchievementStatus> getAchievementStatuses(
            final AchievementTrack track) {
        if (track == null)
            throw new IllegalArgumentException("track must not be null.");
        List<AchievementStatus> result = new ArrayList<AchievementStatus>();
        for (Achievement achievement : this.achievements.get(track)) {
            int tiers = getUnlockedTiers(track, achievement);
            result.add(new AchievementStatus(achievement, tiers,
                    getProgress(track, achievement),
                    tiers == 0 ? null : getUnlockTime(track, achievement, tiers)));
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized int getRecordCount() { return this.records.size(); }
    public synchronized boolean isWritesBlocked() { return this.writesBlocked; }
    public String getSaveError() { return this.saveError; }
    public String getLoadWarning() { return this.loadWarning; }

    public void close() {
        synchronized (this) {
            this.closed = true;
            this.writer.shutdown();
        }
        try {
            if (!this.writer.awaitTermination(10, TimeUnit.SECONDS)) {
                this.writer.shutdownNow();
                this.saveError = "Profile save did not finish before shutdown.";
            }
        } catch (InterruptedException exception) {
            this.writer.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void enqueueSave() {
        if (this.writesBlocked || this.closed) return;
        final ProfileSnapshot state=snapshot();
        final long revision=++this.saveRevision;
        this.saveError="Saving profile...";
        this.writer.execute(new Runnable() {
            public void run() {
                String error=null;
                try { store.write(state); }
                catch (IOException exception) { error="Save failed; previous data was preserved: "+exception.getMessage(); }
                synchronized (RecordsService.this) { if (revision==saveRevision) saveError=error; }
            }
        });
    }
}
