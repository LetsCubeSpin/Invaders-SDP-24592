package records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AchievementTrackTest {
    @TempDir Path temp;
    private RecordsService records;

    @AfterEach
    void close() {
        if (this.records != null)
            this.records.close();
    }

    private RecordsService service() {
        this.records = new RecordsService(this.temp.resolve("profile.properties"));
        return this.records;
    }

    private static RunRecord run(final String id, final RunMode mode,
            final int score, final int enemies, final long completed) {
        return new RunRecord(id, mode, score, enemies, 1000, completed,
                RunStats.EMPTY);
    }

    private static RunRecord campaignRun(final String id, final RunMode mode,
            final int clearedStages, final long completed) {
        List<StageClear> stages = new ArrayList<StageClear>();
        for (int stage = 1; stage <= clearedStages; stage++)
            stages.add(new StageClear(stage, 0, 0, 0, 0, 0, 0, 0, 0));
        return new RunRecord(id, mode, 0, 0, 1000, completed,
                RunStats.EMPTY, stages);
    }

    @Test
    void achievementCatalogsDifferByPlayerTrack() {
        assertEquals(Achievement.values().size() - 1,
                Achievement.valuesFor(AchievementTrack.ONE_PLAYER).size());
        assertEquals(Achievement.values().size() - 4,
                Achievement.valuesFor(AchievementTrack.TWO_PLAYERS).size());
        assertFalse(Achievement.valuesFor(AchievementTrack.TWO_PLAYERS)
                .contains(Achievement.FIRST_RUN));
        assertFalse(Achievement.valuesFor(AchievementTrack.TWO_PLAYERS)
                .contains(Achievement.FIRST_ENEMY));
        assertFalse(Achievement.valuesFor(AchievementTrack.TWO_PLAYERS)
                .contains(Achievement.ALL_ENDINGS));
        assertFalse(Achievement.valuesFor(AchievementTrack.TWO_PLAYERS)
                .contains(Achievement.UNTOUCHABLE));
        assertFalse(Achievement.valuesFor(AchievementTrack.ONE_PLAYER)
                .contains(Achievement.BETTER_TOGETHER));
        assertTrue(Achievement.valuesFor(AchievementTrack.TWO_PLAYERS)
                .contains(Achievement.BETTER_TOGETHER));
        assertTrue(Achievement.valuesFor(AchievementTrack.ONE_PLAYER)
                .contains(Achievement.FIRST_RUN));
    }

    @Test
    void completedRunProgressAndUnlocksStayInTheirPlayerTrack() {
        RecordsService current = service();
        current.completeRun(run("solo", RunMode.CAMPAIGN, 500, 1, 1000));
        current.completeRun(run("duo-first", RunMode.CAMPAIGN_2P, 1000, 20, 2000));
        current.completeRun(run("duo-best", RunMode.INFINITE_2P, 1200, 2, 3000));

        assertEquals(0, current.getProgress(AchievementTrack.ONE_PLAYER,
                Achievement.BETTER_TOGETHER));
        assertEquals(0, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(0, current.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertNull(current.getUnlockTime(
                AchievementTrack.TWO_PLAYERS, Achievement.BETTER_TOGETHER, 1));
        assertEquals(1, current.getProgress(AchievementTrack.ONE_PLAYER,
                Achievement.FIRST_RUN));
        assertEquals(0, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.FIRST_RUN));
        assertNull(current.getUnlockTime(AchievementTrack.TWO_PLAYERS,
                Achievement.FIRST_RUN, 1));
        assertEquals(1, current.getProgress(AchievementTrack.ONE_PLAYER,
                Achievement.TWENTY_ENEMIES));
        assertEquals(20, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.TWENTY_ENEMIES));
        assertNull(current.getUnlockTime(AchievementTrack.ONE_PLAYER,
                Achievement.BEAT_HIGH_SCORE, 1));
        assertNotNull(current.getUnlockTime(AchievementTrack.TWO_PLAYERS,
                Achievement.BEAT_HIGH_SCORE, 1));

        current.close();
        RecordsService reloaded = service();
        assertEquals(0, reloaded.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(0, reloaded.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(0, reloaded.getUnlockedTiers(AchievementTrack.ONE_PLAYER,
                Achievement.TWENTY_ENEMIES));
        assertEquals(1, reloaded.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.TWENTY_ENEMIES));
        assertEquals(0, reloaded.getUnlockedTiers(AchievementTrack.ONE_PLAYER,
                Achievement.BEAT_HIGH_SCORE));
        assertEquals(1, reloaded.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.BEAT_HIGH_SCORE));
    }

    @Test
    void betterTogetherCountsCampaignStagesInOneTwoPlayerRun() {
        RecordsService current = service();
        current.completeRun(campaignRun("solo-campaign", RunMode.CAMPAIGN,
                7, 1000));
        current.completeRun(campaignRun("duo-partial", RunMode.CAMPAIGN_2P,
                3, 2000));
        assertEquals(3, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(0, current.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));

        current.completeRun(run("duo-infinite", RunMode.INFINITE_2P,
                100, 10, 3000));
        assertEquals(3, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));

        current.completeRun(campaignRun("duo-more", RunMode.CAMPAIGN_2P,
                4, 4000));
        assertEquals(4, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(0, current.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));

        current.completeRun(campaignRun("duo-complete", RunMode.CAMPAIGN_2P,
                7, 5000));
        assertEquals(7, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(1, current.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(Long.valueOf(5000), current.getUnlockTime(
                AchievementTrack.TWO_PLAYERS, Achievement.BETTER_TOGETHER, 1));
        assertTrue(current.getCurrentRunUnlocks().contains(
                new AchievementUnlock(Achievement.BETTER_TOGETHER, 1)));

        current.close();
        RecordsService reloaded = service();
        assertEquals(7, reloaded.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
        assertEquals(1, reloaded.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.BETTER_TOGETHER));
    }

    @Test
    void previousBetterTogetherUnlockDoesNotSuppressCampaignClearNotice()
            throws Exception {
        Path profile = this.temp.resolve("profile.properties");
        String oldProfile = "version=3\nrecord.count=0\n"
                + "achievement.count=1\nachievement.0.id=better_together\n"
                + "achievement.0.track=TWO_PLAYERS\n"
                + "achievement.0.unlocked=1000\nending.count=0\n";
        Files.write(profile, oldProfile.getBytes(StandardCharsets.UTF_8));

        this.records = new RecordsService(profile);
        this.records.completeRun(campaignRun("duo-complete", RunMode.CAMPAIGN_2P,
                7, 5000));

        assertEquals(Long.valueOf(5000), this.records.getUnlockTime(
                AchievementTrack.TWO_PLAYERS, Achievement.BETTER_TOGETHER, 1));
        assertTrue(this.records.getCurrentRunUnlocks().contains(
                new AchievementUnlock(Achievement.BETTER_TOGETHER, 1)));
    }

    @Test
    void liveUnlockUsesTheActiveRunTrack() {
        RecordsService current = service();
        current.startRun("live-duo", RunMode.INFINITE_2P);

        assertTrue(current.enemyDefeated("live-duo", "enemy-1"));
        assertEquals(0, current.getUnlockedTiers(AchievementTrack.ONE_PLAYER,
                Achievement.FIRST_ENEMY));
        assertEquals(0, current.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.FIRST_ENEMY));

        current.close();
        RecordsService reloaded = service();
        assertEquals(0, reloaded.getUnlockedTiers(AchievementTrack.ONE_PLAYER,
                Achievement.FIRST_ENEMY));
        assertEquals(0, reloaded.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.FIRST_ENEMY));
    }

    @Test
    void versionTwoUnlocksLoadIntoOnePlayerTrack() throws Exception {
        Path profile = this.temp.resolve("profile.properties");
        String oldProfile = "version=2\nrecord.count=0\n"
                + "achievement.count=1\nachievement.0.id=first_run\n"
                + "achievement.0.unlocked=1234\nending.count=0\n";
        Files.write(profile, oldProfile.getBytes(StandardCharsets.UTF_8));

        RecordsService current = service();
        assertEquals(Long.valueOf(1234), current.getUnlockTime(
                AchievementTrack.ONE_PLAYER, Achievement.FIRST_RUN, 1));
        assertNull(current.getUnlockTime(AchievementTrack.TWO_PLAYERS,
                Achievement.FIRST_RUN, 1));
    }
}
