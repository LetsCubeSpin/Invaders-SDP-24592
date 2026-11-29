package records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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

    @Test
    void completedRunProgressAndUnlocksStayInTheirPlayerTrack() {
        RecordsService current = service();
        current.completeRun(run("solo", RunMode.CAMPAIGN, 500, 1, 1000));
        current.completeRun(run("duo-first", RunMode.CAMPAIGN_2P, 1000, 20, 2000));
        current.completeRun(run("duo-best", RunMode.INFINITE_2P, 1200, 2, 3000));

        assertEquals(1, current.getProgress(AchievementTrack.ONE_PLAYER,
                Achievement.FIRST_RUN));
        assertEquals(2, current.getProgress(AchievementTrack.TWO_PLAYERS,
                Achievement.FIRST_RUN));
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
    void liveUnlockUsesTheActiveRunTrack() {
        RecordsService current = service();
        current.startRun("live-duo", RunMode.INFINITE_2P);

        assertTrue(current.enemyDefeated("live-duo", "enemy-1"));
        assertEquals(0, current.getUnlockedTiers(AchievementTrack.ONE_PLAYER,
                Achievement.FIRST_ENEMY));
        assertEquals(1, current.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
                Achievement.FIRST_ENEMY));

        current.close();
        RecordsService reloaded = service();
        assertEquals(0, reloaded.getUnlockedTiers(AchievementTrack.ONE_PLAYER,
                Achievement.FIRST_ENEMY));
        assertEquals(1, reloaded.getUnlockedTiers(AchievementTrack.TWO_PLAYERS,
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
