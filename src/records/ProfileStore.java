package records;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import story.Ending;

/**
 * Versioned UTF-8 profile storage with validation, backup, and atomic replace.
 *
 * <p>Version 3 is written; version 2 profiles are migrated when read. Other
 * versions are rejected like invalid data. Every record stores its mode and
 * play statistics.</p>
 *
 * <p>Each achievement entry is the unlock time of one tier. An entry
 * without a {@code tier} field is the first tier, the only one achievements
 * had before tiers existed, so those profiles load unchanged. Achievement
 * IDs are not checked against {@link Achievement#values()}: unknown ones are
 * kept, so a profile written by a build with more achievements still
 * loads.</p>
 *
 * <p>A record can also store the stages it cleared:
 * {@code record.N.stages} and one {@code record.N.stage.M} entry per stage
 * with the values of {@link StageClear}, separated by commas. Records
 * without them cleared no saved stages.</p>
 */
public final class ProfileStore {
    /** Version written by this class. */
    private static final String VERSION = "3";
    /** Version that stored achievement unlocks without a player track. */
    private static final String PREVIOUS_VERSION = "2";
    private final Path file;
    private final Path backup;
    private String loadWarning;

    public ProfileStore(final Path file) {
        this.file = file;
        this.backup = file.resolveSibling(file.getFileName().toString() + ".bak");
    }

    public ProfileSnapshot load() throws IOException {
        if (!Files.exists(this.file) && !Files.exists(this.backup))
            return new ProfileSnapshot(new ArrayList<RunRecord>(),
                    new LinkedHashMap<String, Long>());
        IOException primaryError = null;
        if (Files.exists(this.file)) {
            try {
                return read(this.file);
            } catch (IOException exception) {
                primaryError = exception;
                Path quarantine = quarantinePath();
                try {
                    Files.copy(this.file, quarantine);
                } catch (IOException copyError) {
                    exception.addSuppressed(copyError);
                }
            }
        }
        if (Files.exists(this.backup)) {
            try {
                ProfileSnapshot recovered = read(this.backup);
                write(recovered);
                this.loadWarning = "Profile was restored from backup; newer progress may be unavailable.";
                return recovered;
            } catch (IOException backupError) {
                if (primaryError != null)
                    backupError.addSuppressed(primaryError);
                throw backupError;
            }
        }
        throw primaryError == null ? new IOException("Profile is unavailable.")
                : primaryError;
    }

    public String getLoadWarning() { return this.loadWarning; }

    public synchronized void write(final ProfileSnapshot snapshot)
            throws IOException {
        Path parent = this.file.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Properties properties = new Properties();
        properties.setProperty("version", VERSION);
        properties.setProperty("record.count",
                Integer.toString(snapshot.getRecords().size()));
        int index = 0;
        for (RunRecord record : snapshot.getRecords()) {
            String prefix = "record." + index++ + ".";
            properties.setProperty(prefix + "id", record.getRunId());
            properties.setProperty(prefix + "score", Integer.toString(record.getScore()));
            properties.setProperty(prefix + "enemies", Integer.toString(record.getEnemiesDefeated()));
            properties.setProperty(prefix + "duration", Long.toString(record.getActiveDurationMillis()));
            properties.setProperty(prefix + "completed", Long.toString(record.getCompletionTimeMillis()));
            properties.setProperty(prefix + "mode", record.getMode().name());
            RunStats stats = record.getStats();
            properties.setProperty(prefix + "stage", Integer.toString(stats.getStageReached()));
            properties.setProperty(prefix + "waves", Integer.toString(stats.getWavesReached()));
            properties.setProperty(prefix + "shots", Integer.toString(stats.getShotsFired()));
            properties.setProperty(prefix + "hits", Integer.toString(stats.getHits()));
            properties.setProperty(prefix + "timesHit", Integer.toString(stats.getTimesHit()));
            properties.setProperty(prefix + "bosses", Integer.toString(stats.getBossesDefeated()));
            properties.setProperty(prefix + "items", Integer.toString(stats.getItemsUsed()));
            List<StageClear> stages = record.getStagesCleared();
            if (!stages.isEmpty()) {
                properties.setProperty(prefix + "stages", Integer.toString(stages.size()));
                for (int stage = 0; stage < stages.size(); stage++) {
                    StringBuilder values = new StringBuilder();
                    for (long value : stages.get(stage).toValues())
                        values.append(values.length() == 0 ? "" : ",").append(value);
                    properties.setProperty(prefix + "stage." + stage, values.toString());
                }
            }
        }
        int unlockCount = 0;
        for (AchievementTrack track : AchievementTrack.values())
            unlockCount += snapshot.getUnlockTimes(track).size();
        properties.setProperty("achievement.count",
                Integer.toString(unlockCount));
        index = 0;
        for (AchievementTrack track : AchievementTrack.values())
            for (Map.Entry<String, Long> entry
                    : snapshot.getUnlockTimes(track).entrySet()) {
                String prefix = "achievement." + index++ + ".";
                String key = entry.getKey();
                int separator = key.indexOf('#');
                properties.setProperty(prefix + "id",
                        separator < 0 ? key : key.substring(0, separator));
                if (separator >= 0)
                    properties.setProperty(prefix + "tier",
                            key.substring(separator + 1));
                properties.setProperty(prefix + "track", track.name());
                properties.setProperty(prefix + "unlocked",
                        Long.toString(entry.getValue()));
            }
        properties.setProperty("ending.count",
                Integer.toString(snapshot.getSeenEndings().size()));
        index = 0;
        for (Ending ending : snapshot.getSeenEndings())
            properties.setProperty("ending." + index++, ending.name());

        Path temporary = Files.createTempFile(parent, "profile-", ".tmp");
        boolean moved = false;
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary,
                    StandardCharsets.UTF_8)) {
                properties.store(writer, "Space Invaders local profile");
            }
            read(temporary);
            if (Files.exists(this.file)) {
                boolean validCurrent = true;
                try {
                    read(this.file);
                } catch (IOException invalidCurrent) {
                    validCurrent = false;
                }
                if (validCurrent) {
                    // A backup write failure must abort, rather than being
                    // mistaken for corruption and silently discarding protection.
                    Path backupTemporary = Files.createTempFile(parent, "backup-", ".tmp");
                    try {
                        Files.copy(this.file, backupTemporary,
                                StandardCopyOption.REPLACE_EXISTING);
                        read(backupTemporary);
                        replaceFile(backupTemporary, this.backup);
                    } finally {
                        Files.deleteIfExists(backupTemporary);
                    }
                } else {
                    Files.copy(this.file, quarantinePath());
                }
            }
            replaceFile(temporary, this.file);
            moved = true;
        } finally {
            if (!moved)
                Files.deleteIfExists(temporary);
        }
    }

    private static void replaceFile(final Path source, final Path target)
            throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static ProfileSnapshot read(final Path path) throws IOException {
        Properties properties = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(path,
                StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Profile contains invalid properties.", exception);
        }
        String version = properties.getProperty("version");
        if (!VERSION.equals(version) && !PREVIOUS_VERSION.equals(version))
            throw new IOException("Unsupported profile version.");
        int recordCount = count(properties, "record.count", 100000);
        List<RunRecord> records = new ArrayList<RunRecord>();
        Map<String, Boolean> ids = new LinkedHashMap<String, Boolean>();
        for (int i = 0; i < recordCount; i++) {
            String prefix = "record." + i + ".";
            String id = required(properties, prefix + "id");
            if (ids.put(id, Boolean.TRUE) != null)
                throw new IOException("Duplicate run ID in profile.");
            try {
                int score = Integer.parseInt(required(properties, prefix + "score"));
                int enemies = Integer.parseInt(required(properties, prefix + "enemies"));
                long duration = Long.parseLong(required(properties, prefix + "duration"));
                long completed = Long.parseLong(required(properties, prefix + "completed"));
                records.add(new RunRecord(id,
                        RunMode.valueOf(required(properties, prefix + "mode")),
                        score, enemies, duration, completed,
                        readStats(properties, prefix),
                        readStages(properties, prefix)));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid run record in profile.", exception);
            }
        }
        int achievementCount = count(properties, "achievement.count", 100000);
        Map<String, Long> onePlayerUnlocks = new LinkedHashMap<String, Long>();
        Map<String, Long> twoPlayerUnlocks = new LinkedHashMap<String, Long>();
        for (int i = 0; i < achievementCount; i++) {
            String prefix = "achievement." + i + ".";
            String id = required(properties, prefix + "id");
            if (!id.matches("[a-z0-9_]+"))
                throw new IOException("Invalid achievement ID.");
            int tier = 1;
            String tierValue = properties.getProperty(prefix + "tier");
            if (tierValue != null) {
                try {
                    tier = Integer.parseInt(tierValue.trim());
                } catch (NumberFormatException exception) {
                    throw new IOException("Invalid achievement tier.", exception);
                }
                if (tier < 2 || tier > Achievement.MAX_TIERS)
                    throw new IOException("Invalid achievement tier.");
            }
            AchievementTrack track = AchievementTrack.ONE_PLAYER;
            String trackValue = properties.getProperty(prefix + "track");
            if (trackValue != null) {
                try {
                    track = AchievementTrack.valueOf(trackValue.trim());
                } catch (IllegalArgumentException exception) {
                    throw new IOException("Invalid achievement track.", exception);
                }
            }
            // IDs this build does not define are kept rather than rejected,
            // so a profile shared with a build that has more achievements
            // still loads and keeps them.
            String key = Achievement.unlockKey(id, tier);
            Map<String, Long> unlocked = track == AchievementTrack.ONE_PLAYER
                    ? onePlayerUnlocks : twoPlayerUnlocks;
            if (unlocked.containsKey(key))
                throw new IOException("Duplicate achievement unlock.");
            long time;
            try {
                time = Long.parseLong(required(properties, prefix + "unlocked"));
            } catch (NumberFormatException exception) {
                throw new IOException("Invalid achievement time.", exception);
            }
            if (time <= 0)
                throw new IOException("Invalid achievement time.");
            unlocked.put(key, Long.valueOf(time));
        }
        return new ProfileSnapshot(records, onePlayerUnlocks, twoPlayerUnlocks,
                readEndings(properties));
    }

    /** Reads the statistics a record stores. */
    private static RunStats readStats(final Properties properties,
            final String prefix) throws IOException {
        return new RunStats(
                Integer.parseInt(required(properties, prefix + "stage")),
                Integer.parseInt(required(properties, prefix + "waves")),
                Integer.parseInt(required(properties, prefix + "shots")),
                Integer.parseInt(required(properties, prefix + "hits")),
                Integer.parseInt(required(properties, prefix + "timesHit")),
                Integer.parseInt(required(properties, prefix + "bosses")),
                Integer.parseInt(required(properties, prefix + "items")));
    }

    /**
     * Reads the stages a record cleared. Profiles written before stage
     * clears were stored have none; the field is optional in versions 2 and 3.
     */
    private static List<StageClear> readStages(final Properties properties,
            final String prefix) throws IOException {
        List<StageClear> stages = new ArrayList<StageClear>();
        if (properties.getProperty(prefix + "stages") == null)
            return stages;
        int count = count(properties, prefix + "stages", 10000);
        for (int stage = 0; stage < count; stage++) {
            String[] parts = required(properties, prefix + "stage." + stage).split(",");
            if (parts.length != StageClear.VALUE_COUNT)
                throw new IOException("Invalid stage clear in profile.");
            long[] values = new long[parts.length];
            for (int i = 0; i < parts.length; i++)
                values[i] = Long.parseLong(parts[i].trim());
            stages.add(StageClear.fromValues(values));
        }
        return stages;
    }

    /** Profiles saved before endings were stored have no ending entries. */
    private static Set<Ending> readEndings(final Properties properties)
            throws IOException {
        Set<Ending> endings = EnumSet.noneOf(Ending.class);
        if (properties.getProperty("ending.count") == null)
            return endings;
        int endingCount = count(properties, "ending.count", Ending.values().length);
        for (int i = 0; i < endingCount; i++) {
            Ending ending;
            try {
                ending = Ending.valueOf(required(properties, "ending." + i));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Unknown ending in profile.", exception);
            }
            if (!endings.add(ending))
                throw new IOException("Duplicate ending in profile.");
        }
        return endings;
    }

    private static int count(final Properties properties, final String key,
            final int maximum) throws IOException {
        try {
            int value = Integer.parseInt(required(properties, key));
            if (value < 0 || value > maximum)
                throw new IOException("Invalid count for " + key);
            return value;
        } catch (NumberFormatException exception) {
            throw new IOException("Invalid count for " + key, exception);
        }
    }

    private static String required(final Properties properties, final String key)
            throws IOException {
        String value = properties.getProperty(key);
        if (value == null || value.trim().length() == 0)
            throw new IOException("Missing profile field: " + key);
        return value;
    }

    private Path quarantinePath() {
        return this.file.resolveSibling(this.file.getFileName() + ".corrupt-"
                + UUID.randomUUID().toString());
    }
}
