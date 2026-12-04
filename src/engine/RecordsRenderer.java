package engine;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import records.Achievement;
import records.AchievementStatus;
import records.AchievementTrack;
import records.CumulativeStats;
import records.PlayerFilter;
import records.RecordsService;
import records.RunFilter;
import records.RunOrder;
import records.RunRecord;
import records.RunRecordFormatter;
import screen.MenuScreen;
import screen.PlayerRecordsScreen;
import screen.Screen;
import vfx.Icon;
import vfx.RankBadge;

/** Renders the runs, achievements and statistics in the records screen. */
final class RecordsRenderer {
    private static final String[] TAB_KEYS = {
        "records.tabRuns", "records.tabAchievements", "records.tabStats"
    };
    private static final int RUN_DETAIL_LINES = 6;
    private static final int ACHIEVEMENT_MARGIN = 12;
    private static final int ACHIEVEMENT_ICON_COLUMN = 26;
    private static final int ACHIEVEMENT_BAR_HEIGHT = 3;
    private static final DateTimeFormatter ACHIEVEMENT_TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a", Locale.US);

    private final DrawingSupport drawing;
    private Font smallFont;
    private Font smallFontBase;

    RecordsRenderer(final DrawingSupport drawing) {
        this.drawing = drawing;
    }

    void drawRecordsPage(final Screen screen, final RecordsService service,
            final int tab, final RunOrder order, final RunFilter filter,
            final PlayerFilter playerFilter,
            final AchievementTrack achievementTrack, final int selectedRun,
            final int firstRun, final int firstAchievement) {
        drawRecordsTabBar(screen, tab);
        this.drawing.drawKeyHelp(screen, screen.getHeight() / 6,
                new int[] { MenuScreen.NONE, MenuScreen.BACK },
                "Left/Right", LanguageManager.get("records.changeTab"),
                "Esc/Space", LanguageManager.get("records.back"));
        if (tab == PlayerRecordsScreen.TAB_RECORDS)
            drawRunList(screen, service.getRuns(order, filter, playerFilter),
                    order, filter, playerFilter, selectedRun, firstRun);
        else if (tab == PlayerRecordsScreen.TAB_ACHIEVEMENTS)
            drawAchievementList(screen, service, achievementTrack,
                    firstAchievement);
        else
            drawRecordsStats(screen, service);
        this.drawing.graphics().setColor(Color.GRAY);
        String status = service.getSaveError();
        String message = status == null
                ? LanguageManager.get(service.getLoadWarning() == null
                        ? "records.profileReady" : "records.profileRestored")
                : LanguageManager.get(status.startsWith("Saving")
                        ? "records.profileSaving" : "records.profileError");
        this.drawing.drawCenteredRegularString(screen, message,
                screen.getHeight() - this.drawing.regularFontMetrics().getHeight());
    }

    int getRunsPerPage(final Screen screen) {
        int line = this.drawing.regularFontMetrics().getHeight();
        return Math.max(1, (runDetailsTop(screen) - line * 3 / 2
                - (runListTop(screen) + line)) / line + 1);
    }

    int getAchievementsPerPage(final Screen screen) {
        int bottom = screen.getHeight()
                - this.drawing.regularFontMetrics().getHeight() * 2;
        return Math.max(1, (bottom - achievementListTop(screen)
                - achievementConditionOffset()) / achievementRowHeight() + 1);
    }

    void drawAchievementList(final Screen screen, final RecordsService service,
            final AchievementTrack track, final int firstShown) {
        List<AchievementStatus> statuses = service.getAchievementStatuses(track);
        int perPage = getAchievementsPerPage(screen);
        int first = Math.max(0, Math.min(firstShown, statuses.size() - perPage));
        int unlocked = 0;
        for (AchievementStatus status : statuses)
            if (status.isUnlocked())
                unlocked++;
        this.drawing.graphics().setColor(Color.GRAY);
        String summary = String.format(Locale.ROOT,
                LanguageManager.get("records.achievementSummary"),
                unlocked, statuses.size());
        summary += "   " + LanguageManager.get("records.players") + ": "
                + getAchievementTrackName(track);
        if (statuses.size() > perPage)
            summary += "   " + String.format(Locale.ROOT,
                    LanguageManager.get("records.achievementScroll"), first + 1,
                    Math.min(statuses.size(), first + perPage));
        int top = this.drawing.recordsPageTop(screen);
        this.drawing.drawCenteredRegularString(screen, summary, top);
        this.drawing.drawKeyHelp(screen,
                top + this.drawing.regularFontMetrics().getHeight(),
                new int[] { PlayerRecordsScreen.PLAYER_FILTER, MenuScreen.NONE },
                "P", LanguageManager.get("records.playerFilterHelp"),
                "Up/Down", LanguageManager.get("records.select"));
        int y = achievementListTop(screen);
        for (int i = first; i < Math.min(statuses.size(), first + perPage); i++) {
            drawAchievementRow(screen, statuses.get(i), y);
            y += achievementRowHeight();
        }
    }

    private void drawAchievementRow(final Screen screen,
            final AchievementStatus status, final int y) {
        Graphics graphics = this.drawing.graphics();
        int left = ACHIEVEMENT_MARGIN + ACHIEVEMENT_ICON_COLUMN;
        int right = screen.getWidth() - ACHIEVEMENT_MARGIN;
        int middle = y + achievementConditionOffset() / 2 - 4;
        if (status.isUnlocked() && status.getAchievement().getTierCount() > 1)
            this.drawing.drawColorGrid(
                    RankBadge.forTier(status.getUnlockedTiers()),
                    ACHIEVEMENT_MARGIN, middle - RankBadge.HEIGHT, 2);
        else if (status.isUnlocked())
            this.drawing.drawIcon(Icon.HIGH_SCORES, ACHIEVEMENT_MARGIN,
                    middle - Icon.HIGH_SCORES.getHeight(), 2);
        else
            this.drawing.drawDimmedIcon(Icon.HIGH_SCORES, ACHIEVEMENT_MARGIN,
                    middle - Icon.HIGH_SCORES.getHeight(), 2);

        graphics.setFont(this.drawing.regularFont());
        graphics.setColor(status.isUnlocked() ? Color.GREEN : Color.WHITE);
        graphics.drawString(getAchievementStatusTitle(status), left, y);
        Long time = status.getLastUnlockTime();
        String corner = status.isComplete() && time != null
                ? ACHIEVEMENT_TIMESTAMP_FORMAT.format(
                        Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))
                : status.getProgressText();
        graphics.setColor(status.isComplete() ? Color.GREEN : Color.LIGHT_GRAY);
        graphics.drawString(corner,
                right - this.drawing.regularFontMetrics().stringWidth(corner), y);

        if (status.isRevealed()) {
            int barTop = y + 4;
            graphics.setColor(Color.DARK_GRAY);
            graphics.fillRect(left, barTop, right - left, ACHIEVEMENT_BAR_HEIGHT);
            graphics.setColor(status.isComplete() ? Color.GREEN : Color.WHITE);
            graphics.fillRect(left, barTop,
                    (int) Math.round((right - left) * status.getProgressFraction()),
                    ACHIEVEMENT_BAR_HEIGHT);
        }

        graphics.setFont(smallFont());
        graphics.setColor(Color.GRAY);
        graphics.drawString(this.drawing.getAchievementCondition(
                        status.getAchievement(),
                        Math.min(status.getUnlockedTiers() + 1,
                                status.getAchievement().getTierCount())),
                left, y + achievementConditionOffset());
    }

    private String getAchievementTrackName(final AchievementTrack track) {
        return LanguageManager.get("records.playerFilter."
                + track.name().toLowerCase(Locale.ROOT));
    }

    private String getAchievementStatusTitle(final AchievementStatus status) {
        if (!status.isRevealed())
            return status.getTitle();
        return this.drawing.getAchievementTitle(status.getAchievement(),
                status.getUnlockedTiers());
    }

    private Font smallFont() {
        Font regular = this.drawing.regularFont();
        if (this.smallFontBase != regular) {
            this.smallFontBase = regular;
            this.smallFont = regular.deriveFont(12f);
        }
        return this.smallFont;
    }

    private int achievementConditionOffset() {
        return this.drawing.regularFontMetrics().getHeight()
                + ACHIEVEMENT_BAR_HEIGHT + 3;
    }

    private int achievementRowHeight() {
        return achievementConditionOffset()
                + this.drawing.regularFontMetrics().getHeight() + 6;
    }

    private int achievementListTop(final Screen screen) {
        return this.drawing.recordsPageTop(screen)
                + this.drawing.regularFontMetrics().getHeight() * 2;
    }

    private void drawRecordsTabBar(final Screen screen, final int tab) {
        String[] tabs = getRecordsTabLabels();
        boolean big = tabBarWidth(this.drawing.bigFontMetrics(), tabs)
                <= screen.getWidth() - 16;
        FontMetrics metrics = big ? this.drawing.bigFontMetrics()
                : this.drawing.regularFontMetrics();
        Graphics graphics = this.drawing.graphics();
        graphics.setFont(big ? this.drawing.bigFont()
                : this.drawing.regularFont());
        int gap = metrics.stringWidth("  ");
        int x = (screen.getWidth() - tabBarWidth(metrics, tabs)) / 2;
        int y = screen.getHeight() / 9;
        for (int i = 0; i < tabs.length; i++) {
            int nameWidth = metrics.stringWidth(tabs[i]);
            this.drawing.menuTextTarget(screen, i, x, y, nameWidth, metrics);
            graphics.setColor(i == tab ? Color.GREEN : Color.GRAY);
            graphics.drawString(tabs[i], x, y);
            if (i == tab)
                graphics.fillRect(x, y + 4, nameWidth, 2);
            x += nameWidth + gap;
        }
    }

    private String[] getRecordsTabLabels() {
        String[] labels = new String[TAB_KEYS.length];
        for (int i = 0; i < TAB_KEYS.length; i++)
            labels[i] = LanguageManager.get(TAB_KEYS[i]);
        return labels;
    }

    private void drawRunList(final Screen screen, final List<RunRecord> runs,
            final RunOrder order, final RunFilter filter,
            final PlayerFilter playerFilter, final int selectedRun,
            final int firstRun) {
        Graphics graphics = this.drawing.graphics();
        FontMetrics metrics = this.drawing.regularFontMetrics();
        int line = metrics.getHeight();
        int y = getRecordsPageTop(screen);
        int selected = Math.max(0, Math.min(selectedRun, runs.size() - 1));
        String sortAndMode = LanguageManager.get("records.sort") + ": "
                + getRunOrderName(order) + "   "
                + LanguageManager.get("records.mode") + ": "
                + getRunFilterName(filter) + "   "
                + LanguageManager.get("records.players") + ": "
                + getPlayerFilterName(playerFilter);
        if (runs.isEmpty())
            drawCenteredSegments(screen, y, Color.WHITE, sortAndMode);
        else
            drawCenteredSegments(screen, y, Color.WHITE, sortAndMode,
                    Color.GRAY, "   " + (selected + 1) + "/" + runs.size());
        this.drawing.drawKeyHelp(screen, y + line,
                new int[] { PlayerRecordsScreen.SORT,
                        PlayerRecordsScreen.FILTER,
                        PlayerRecordsScreen.PLAYER_FILTER,
                        MenuScreen.NONE },
                "J", LanguageManager.get("records.sortHelp"),
                "K", LanguageManager.get("records.modeHelp"),
                "P", LanguageManager.get("records.playerFilterHelp"),
                "Up/Down", LanguageManager.get("records.select"));
        if (runs.isEmpty()) {
            graphics.setColor(Color.GRAY);
            String message = filter == RunFilter.ALL
                    && playerFilter == PlayerFilter.ALL
                    ? LanguageManager.get("records.noRuns")
                    : String.format(LanguageManager.get("records.noFilteredRuns"),
                            getRunFilterName(filter),
                            getPlayerFilterName(playerFilter));
            this.drawing.drawCenteredRegularString(screen, message, y + line * 3);
            return;
        }
        int perPage = getRunsPerPage(screen);
        int first = Math.max(0, Math.min(firstRun, runs.size() - perPage));
        if (selected < first)
            first = selected;
        else if (selected >= first + perPage)
            first = selected - perPage + 1;
        y = runListTop(screen);
        graphics.setColor(Color.GRAY);
        drawRunRow("#", LanguageManager.get("records.column.score"),
                LanguageManager.get("records.column.mode"),
                LanguageManager.get("records.column.date"), y, screen);
        DateFormat date = new SimpleDateFormat("yy-MM-dd HH:mm");
        for (int i = first; i < Math.min(runs.size(), first + perPage); i++) {
            RunRecord run = runs.get(i);
            y += line;
            graphics.setColor(i == selected ? Color.GREEN : Color.WHITE);
            if (screen instanceof MenuScreen menu)
                menu.menuTarget(PlayerRecordsScreen.TAB_COUNT + i, 8,
                        y - metrics.getAscent(), screen.getWidth() - 16, line);
            drawRunRow(Integer.toString(i + 1), Integer.toString(run.getScore()),
                    getRunModeName(run), date.format(
                            new Date(run.getCompletionTimeMillis())), y, screen);
        }
        drawSelectedRun(screen, runs.get(selected));
    }

    private void drawRunRow(final String number, final String score,
            final String mode, final String date, final int y,
            final Screen screen) {
        Graphics graphics = this.drawing.graphics();
        FontMetrics metrics = this.drawing.regularFontMetrics();
        int width = screen.getWidth();
        graphics.setFont(this.drawing.regularFont());
        graphics.drawString(number,
                width * 12 / 100 - metrics.stringWidth(number), y);
        graphics.drawString(score,
                width * 33 / 100 - metrics.stringWidth(score), y);
        graphics.drawString(mode, width * 38 / 100, y);
        graphics.drawString(date,
                width * 94 / 100 - metrics.stringWidth(date), y);
    }

    private void drawSelectedRun(final Screen screen, final RunRecord run) {
        Graphics graphics = this.drawing.graphics();
        FontMetrics metrics = this.drawing.regularFontMetrics();
        int line = metrics.getHeight();
        int y = runDetailsTop(screen);
        graphics.setColor(Color.GREEN);
        this.drawing.drawCenteredRegularString(screen, String.format(
                LanguageManager.get("records.runSummary"),
                run.getScore(), run.getEnemiesDefeated(),
                formatPlayTime(run.getActiveDurationMillis())), y);
        graphics.setColor(Color.WHITE);
        List<String> details = RunRecordFormatter.detailLines(run);
        int rows = RUN_DETAIL_LINES - 1;
        int width = screen.getWidth();
        for (int i = 0; i < details.size(); i++) {
            String[] parts = details.get(i).split(": ", 2);
            boolean left = i < rows;
            String value = parts.length > 1 ? parts[1] : "";
            if ("Mode".equals(parts[0]))
                value = getRunModeName(run);
            drawLabelValue(getRunDetailLabel(parts[0]), value,
                    width * (left ? 4 : 52) / 100,
                    width * (left ? 45 : 96) / 100,
                    y + line * (i % rows + 1));
        }
    }

    private String getRunModeName(final RunRecord run) {
        return LanguageManager.get("records.filter."
                + run.getMode().name().toLowerCase(Locale.ROOT));
    }

    private String getRunFilterName(final RunFilter filter) {
        return LanguageManager.get("records.filter."
                + filter.name().toLowerCase(Locale.ROOT));
    }

    private String getPlayerFilterName(final PlayerFilter filter) {
        return LanguageManager.get("records.playerFilter."
                + filter.name().toLowerCase(Locale.ROOT));
    }

    private String getRunOrderName(final RunOrder order) {
        return LanguageManager.get("records.order."
                + order.name().toLowerCase(Locale.ROOT));
    }

    private String getRunDetailLabel(final String label) {
        switch (label) {
        case "Mode": return LanguageManager.get("records.detail.mode");
        case "Stage reached": return LanguageManager.get("records.detail.stage");
        case "Waves reached": return LanguageManager.get("records.detail.waves");
        case "Shots fired": return LanguageManager.get("records.detail.shots");
        case "Hits": return LanguageManager.get("records.detail.hits");
        case "Accuracy": return LanguageManager.get("records.detail.accuracy");
        case "Times hit": return LanguageManager.get("records.detail.timesHit");
        case "Bosses defeated": return LanguageManager.get("records.detail.bosses");
        case "Items used": return LanguageManager.get("records.detail.items");
        default: return label;
        }
    }

    private void drawRecordsStats(final Screen screen,
            final RecordsService service) {
        Graphics graphics = this.drawing.graphics();
        FontMetrics metrics = this.drawing.regularFontMetrics();
        int line = metrics.getHeight();
        int y = getRecordsPageTop(screen);
        graphics.setColor(Color.GREEN);
        this.drawing.drawCenteredRegularString(screen,
                LanguageManager.get("records.personalBests"), y);
        int left = screen.getWidth() * 16 / 100;
        int right = screen.getWidth() * 84 / 100;
        graphics.setColor(Color.WHITE);
        if (service.getSinglePlayerRecordCount() == 0) {
            this.drawing.drawCenteredRegularString(screen,
                    LanguageManager.get("records.noRuns"), y + line);
            y += line * 2;
        } else {
            drawLabelValue(LanguageManager.get("records.highestScore"),
                    Integer.toString(service.getSinglePlayerHighestScore()),
                    left, right, y + line);
            drawLabelValue(LanguageManager.get("records.mostEnemies"),
                    Integer.toString(service.getSinglePlayerMostEnemiesDefeated()),
                    left, right, y + line * 2);
            drawLabelValue(LanguageManager.get("records.longestSurvival"),
                    formatPlayTime(service.getSinglePlayerLongestSurvivalMillis()),
                    left, right, y + line * 3);
            y += line * 4;
        }
        CumulativeStats stats = service.getSinglePlayerCumulativeStats();
        String[][] totals = {
            { LanguageManager.get("records.completedRuns"),
                    Integer.toString(stats.getRunsCompleted()) },
            { LanguageManager.get("records.enemiesDefeated"),
                    Long.toString(stats.getEnemiesDefeated()) },
            { LanguageManager.get("records.playTime"),
                    formatPlayTime(stats.getActiveDurationMillis()) },
            { LanguageManager.get("records.stagesCleared"),
                    Long.toString(stats.getStagesCleared()) },
            { LanguageManager.get("records.endingsSeen"),
                    stats.getEndingsSeen() + "/" + stats.getEndingCount() },
            { LanguageManager.get("records.shotsFired"),
                    Long.toString(stats.getShotsFired()) },
            { LanguageManager.get("records.hits"), stats.getHits()
                    + String.format(Locale.ROOT, " (%.1f%%)",
                            stats.getAccuracy() * 100) },
            { LanguageManager.get("records.timesHit"),
                    Long.toString(stats.getTimesHit()) },
            { LanguageManager.get("records.bossesDefeated"),
                    Long.toString(stats.getBossesDefeated()) },
            { LanguageManager.get("records.itemsUsed"),
                    Long.toString(stats.getItemsUsed()) }
        };
        y += line;
        graphics.setColor(Color.GREEN);
        this.drawing.drawCenteredRegularString(screen,
                LanguageManager.get("records.totals"), y);
        graphics.setColor(Color.WHITE);
        for (String[] total : totals) {
            y += line;
            drawLabelValue(total[0], total[1], left, right, y);
        }
    }

    private void drawCenteredSegments(final Screen screen, final int y,
            final Object... colorsAndTexts) {
        drawCenteredSegments(screen, y, this.drawing.regularFont(),
                colorsAndTexts);
    }

    private void drawCenteredSegments(final Screen screen, final int y,
            final Font font, final Object... colorsAndTexts) {
        Graphics graphics = this.drawing.graphics();
        graphics.setFont(font);
        FontMetrics metrics = graphics.getFontMetrics(font);
        int width = 0;
        for (int i = 1; i < colorsAndTexts.length; i += 2)
            width += metrics.stringWidth((String) colorsAndTexts[i]);
        int x = (screen.getWidth() - width) / 2;
        for (int i = 0; i < colorsAndTexts.length; i += 2) {
            String text = (String) colorsAndTexts[i + 1];
            graphics.setColor((Color) colorsAndTexts[i]);
            graphics.drawString(text, x, y);
            x += metrics.stringWidth(text);
        }
    }

    private void drawLabelValue(final String label, final String value,
            final int left, final int right, final int y) {
        Graphics graphics = this.drawing.graphics();
        graphics.setFont(this.drawing.regularFont());
        graphics.drawString(label, left, y);
        graphics.drawString(value,
                right - this.drawing.regularFontMetrics().stringWidth(value), y);
    }

    private int getRecordsPageTop(final Screen screen) {
        return this.drawing.recordsPageTop(screen);
    }

    private int runListTop(final Screen screen) {
        return getRecordsPageTop(screen)
                + this.drawing.regularFontMetrics().getHeight() * 5 / 2;
    }

    private int runDetailsTop(final Screen screen) {
        return screen.getHeight() - this.drawing.regularFontMetrics().getHeight()
                * (2 + RUN_DETAIL_LINES);
    }

    private static int tabBarWidth(final FontMetrics metrics,
            final String[] tabs) {
        int width = metrics.stringWidth("  ") * (tabs.length - 1);
        for (String name : tabs)
            width += metrics.stringWidth(name);
        return width;
    }

    private static String formatPlayTime(final long millis) {
        long seconds = millis / 1000;
        if (seconds < 60)
            return String.format(Locale.ROOT, LanguageManager.get("time.seconds"),
                    millis / 1000.0);
        if (seconds < 3600)
            return String.format(Locale.ROOT, LanguageManager.get("time.minutesSeconds"),
                    seconds / 60, seconds % 60);
        return String.format(Locale.ROOT, LanguageManager.get("time.hoursMinutes"),
                seconds / 3600, seconds / 60 % 60);
    }

    interface DrawingSupport {
        Graphics graphics();

        Font regularFont();

        FontMetrics regularFontMetrics();

        Font bigFont();

        FontMetrics bigFontMetrics();

        int recordsPageTop(Screen screen);

        void drawCenteredRegularString(Screen screen, String text, int y);

        void drawColorGrid(Color[][] pixels, int x, int y, int scale);

        void drawIcon(Icon icon, int x, int y, int scale);

        void drawDimmedIcon(Icon icon, int x, int y, int scale);

        String getAchievementTitle(Achievement achievement, int tier);

        String getAchievementCondition(Achievement achievement, int tier);

        void drawKeyHelp(Screen screen, int y, int[] targets,
                String... keysAndActions);

        boolean menuTextTarget(Screen screen, int id, int x, int baseline,
                int width, FontMetrics metrics);
    }
}
