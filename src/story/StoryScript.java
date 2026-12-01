// 스토리 모드 대사를 현재 선택된 언어로 제공하는 클래스
package story;

import engine.LanguageManager;

/**
 * Localized story mode narration and dialogue.
 */
public final class StoryScript {

    private StoryScript() {
    }

    /** @return Name shown above the pilot's lines in the selected language. */
    public static String pilotName() {
        return LanguageManager.get("story.pilotName");
    }

    /** @return Opening narration in the selected language. */
    public static String openingNarration() {
        return LanguageManager.get("story.openingNarration");
    }

    /**
     * @param stage
     *            Story stage that was just cleared.
     * @param firstChoice
     *            Answer to the first question, 0 or 1. Only the second
     *            question depends on it.
     * @return The question asked after the stage, or null when the stage is
     *         not followed by one. After the first answer 1 it starts with a
     *         notice, and the text is Sera's line.
     */
    public static StoryQuestion question(final int stage,
            final int firstChoice) {
        if (stage == StoryProgress.FIRST_QUESTION_STAGE)
            return question(null, "story.question.first.text",
                    "story.question.first.assault.title",
                    "story.question.first.rescue.title",
                    "story.question.first.assault.detail",
                    "story.question.first.rescue.detail");
        if (stage == StoryProgress.MID_BOSS_STAGE) {
            if (firstChoice == 0)
                return question(null, "story.question.assault.text",
                        "story.question.assault.absorb.title",
                        "story.question.assault.destroy.title",
                        "story.question.assault.absorb.detail",
                        "story.question.assault.destroy.detail");
            return question("story.question.rescue.lead",
                    "story.question.rescue.text",
                    "story.question.rescue.escort.title",
                    "story.question.rescue.infiltrate.title",
                    "story.question.rescue.escort.detail",
                    "story.question.rescue.infiltrate.detail");
        }
        return null;
    }

    private static StoryQuestion question(final String leadKey,
            final String textKey, final String firstTitleKey,
            final String secondTitleKey, final String firstDetailKey,
            final String secondDetailKey) {
        return new StoryQuestion(
                leadKey == null ? null : LanguageManager.get(leadKey),
                LanguageManager.get(textKey),
                new String[] { LanguageManager.get(firstTitleKey),
                        LanguageManager.get(secondTitleKey) },
                new String[] { LanguageManager.get(firstDetailKey),
                        LanguageManager.get(secondDetailKey) });
    }

    /**
     * @param stage
     *            Story stage that was just cleared.
     * @param firstChoice
     *            Answer to the first question, 0 or 1. Only the second
     *            question depends on it.
     * @return Who asks the question after the stage, as a conversation at the
     *         top of the board, or null when the stage has no question. The
     *         woman at the control tower asks the first question and the
     *         second one after the first answer 0; the second one after the
     *         answer 1 is Sera's, after a notice.
     */
    public static StorySpeaker questionSpeaker(final int stage,
            final int firstChoice) {
        if (stage == StoryProgress.FIRST_QUESTION_STAGE)
            return StorySpeaker.CONTROL;
        if (stage == StoryProgress.MID_BOSS_STAGE)
            return firstChoice == 0 ? StorySpeaker.CONTROL : StorySpeaker.SERA;
        return null;
    }

    /**
     * @param stage
     *            Story stage, starting at 1.
     * @param progress
     *            Answers given so far, or null when there are none. The line
     *            of stage 2 depends on the first answer, and the lines of
     *            stages 4 to 6 on the route.
     * @return What the pilot says when the stage begins, or null when the
     *         stage starts without a line: the bosses speak at stages 3
     *         and 7.
     */
    public static String stageIntroLine(final int stage,
            final StoryProgress progress) {
        String variant = "";
        if (progress != null && stage == 2 && progress.hasFirstChoice())
            variant = ".first" + progress.getFirstChoice();
        else if (progress != null && stage >= 4 && stage <= 6
                && progress.hasSecondChoice())
            variant = ".route" + progress.getRoute().getEndingNumber();
        String key = "story.stage" + stage + variant + "Line";
        String line = LanguageManager.get(key);
        // A stage without a line has no text under its key.
        return line.equals(key) ? null : line;
    }

    /**
     * @param boss
     *            The boss: 0 for ARGUS, 1 for NOX, 2 for VESPERA, 3 for
     *            OBELISK.
     * @return Name of the boss in the selected language.
     */
    public static String bossName(final int boss) {
        return LanguageManager.get("story.boss." + checkBoss(boss) + ".name");
    }

    /**
     * @param stage
     *            Story stage, starting at 1.
     * @param boss
     *            The boss that speaks: 0 for ARGUS, 1 for NOX, 2 for VESPERA,
     *            3 for OBELISK.
     * @return What the boss says when it appears at the start of the stage,
     *         in two lines that fit the dialogue box, or null when the boss
     *         does not speak on the stage. ARGUS and NOX speak at stage 3 and
     *         again, enhanced, at stage 7; VESPERA and OBELISK speak at
     *         stage 7.
     */
    public static String bossIntroLine(final int stage, final int boss) {
        checkBoss(boss);
        boolean firstTwo = boss <= 1;
        if (stage == StoryProgress.MID_BOSS_STAGE && firstTwo)
            return LanguageManager.get("story.boss." + boss + ".line");
        if (stage == StoryProgress.FINAL_BOSS_STAGE)
            return LanguageManager.get("story.boss." + boss
                    + (firstTwo ? ".line.enhanced" : ".line"));
        return null;
    }

    private static int checkBoss(final int boss) {
        if (boss < 0 || boss > 3)
            throw new IllegalArgumentException("boss must be 0 to 3.");
        return boss;
    }
}
