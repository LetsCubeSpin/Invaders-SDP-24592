// 오프닝 설정 문장과 스테이지별 조종사 대사가 올바르게 정의됐는지 확인하는 테스트
package story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.LanguageManager;
import engine.LanguageManager.Language;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StoryScriptTest {

    private Language previousLanguage;

    @BeforeEach
    void rememberLanguage() {
        previousLanguage = LanguageManager.getCurrentLanguage();
    }

    @AfterEach
    void restoreLanguage() {
        LanguageManager.setCurrentLanguage(previousLanguage);
    }

    @Test
    void openingNarrationUsesKoreanWhenKoreanIsSelected() {
        LanguageManager.setCurrentLanguage(Language.KOREAN);
        assertTrue(StoryScript.openingNarration().contains("화성"));
        assertEquals("조종사", StoryScript.pilotName());
        assertEquals("놈들을 전부 쓸어버리자.", StoryScript.stageIntroLine(1, null));
    }

    @Test
    void storyQuestionUsesKoreanWhenKoreanIsSelected() {
        LanguageManager.setCurrentLanguage(Language.KOREAN);
        StoryQuestion first = StoryScript.question(1, 0);
        assertTrue(first.getText().contains("신호"));
        assertEquals("공격", first.getTitle(0));
        assertEquals("적 지휘관을 먼저 공격하기", first.getDetail(0));
        assertEquals("달 기지 생존자들을 구하기", first.getDetail(1));

        StoryQuestion assault = StoryScript.question(3, 0);
        assertTrue(assault.getText().contains("아르고스"));
        assertEquals("흡수", assault.getTitle(0));
        assertEquals("코어를 흡수하기", assault.getDetail(0));
        assertEquals("코어를 파괴하기", assault.getDetail(1));

        StoryQuestion rescue = StoryScript.question(3, 1);
        assertTrue(rescue.getLead().contains("세라"));
        assertEquals("날 믿어. 모선으로 가는 길을 알려줄게.", rescue.getText());
        assertEquals("호위", rescue.getTitle(0));
        assertEquals("귀환 비행을 호위하기", rescue.getDetail(0));
        assertEquals("모선에 침투하기", rescue.getDetail(1));
    }

    @Test
    void openingNarrationIsEnglishText() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        String text = StoryScript.openingNarration();
        assertFalse(text.isBlank());
        assertTrue(text.contains("OCTO-1"));
        for (char c : text.toCharArray())
            assertTrue(c < 128, "only ASCII, the game font has no other glyphs");
    }

    private static StoryProgress answered(final StoryRoute route) {
        StoryProgress progress = new StoryProgress();
        progress.chooseFirst(route.getFirstChoice());
        progress.chooseSecond(route.getSecondChoice());
        return progress;
    }

    @Test
    void thePilotSpeaksAtEveryStageButTheBossStages() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        for (StoryRoute route : StoryRoute.values()) {
            StoryProgress progress = answered(route);
            for (int stage = 1; stage <= StoryProgress.TOTAL_STAGES; stage++) {
                String line = StoryScript.stageIntroLine(stage, progress);
                boolean speaks = stage != StoryProgress.MID_BOSS_STAGE
                        && stage != StoryProgress.FINAL_BOSS_STAGE;
                assertEquals(speaks, line != null, route + ", stage " + stage);
                if (line != null) {
                    assertFalse(line.isBlank());
                    for (char c : line.toCharArray())
                        assertTrue(c < 128 || c == '\n',
                                "only ASCII, the game font has no other glyphs");
                }
            }
        }
    }

    @Test
    void theLinesOfStageTwoFollowTheFirstAnswerAndTheOthersTheRoute() {
        for (Language language : Language.values()) {
            LanguageManager.setCurrentLanguage(language);
            assertNotEquals(
                    StoryScript.stageIntroLine(2, answered(StoryRoute.HYBRID)),
                    StoryScript.stageIntroLine(2, answered(StoryRoute.HOMECOMING)));
            // Both routes of one first answer say the same at stage 2.
            assertEquals(
                    StoryScript.stageIntroLine(2, answered(StoryRoute.HYBRID)),
                    StoryScript.stageIntroLine(2, answered(StoryRoute.HUMAN_VICTORY)));
            for (int stage = 4; stage <= 6; stage++) {
                java.util.Set<String> lines = new java.util.HashSet<String>();
                for (StoryRoute route : StoryRoute.values())
                    lines.add(StoryScript.stageIntroLine(stage, answered(route)));
                assertEquals(4, lines.size(), language + ", stage " + stage);
            }
        }
    }

    @Test
    void theLinesNeedTheAnswersTheyDependOn() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        StoryProgress none = new StoryProgress();
        assertNotNull(StoryScript.stageIntroLine(1, none));
        assertNull(StoryScript.stageIntroLine(2, none));
        assertNull(StoryScript.stageIntroLine(5, none));
        StoryProgress firstOnly = new StoryProgress();
        firstOnly.chooseFirst(0);
        assertNotNull(StoryScript.stageIntroLine(2, firstOnly));
        assertNull(StoryScript.stageIntroLine(5, firstOnly));
    }

    @Test
    void thePilotSpeaksKoreanAtTheStagesToo() {
        LanguageManager.setCurrentLanguage(Language.KOREAN);
        assertEquals("ARGUS, 아직 안 끝난 거냐.",
                StoryScript.stageIntroLine(6, answered(StoryRoute.HUMAN_VICTORY)));
        assertEquals("피할 곳은 없다. 지휘함까지 일직선으로 뚫는다.",
                StoryScript.stageIntroLine(2, answered(StoryRoute.HYBRID)));
    }

    @Test
    void pilotHasAName() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        assertEquals("PILOT", StoryScript.pilotName());
    }

    @Test
    void questionsFollowStageOneAndStageThreeOnly() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        for (int stage = 1; stage <= StoryProgress.TOTAL_STAGES; stage++) {
            boolean asked = stage == StoryProgress.FIRST_QUESTION_STAGE
                    || stage == StoryProgress.MID_BOSS_STAGE;
            assertEquals(asked, StoryScript.question(stage, 0) != null,
                    "stage " + stage);
        }
    }

    @Test
    void secondQuestionDependsOnTheFirstAnswer() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        StoryQuestion assault = StoryScript.question(3, 0);
        StoryQuestion rescue = StoryScript.question(3, 1);
        assertFalse(assault.getText().equals(rescue.getText()));
        assertEquals("ABSORB", assault.getTitle(0));
        assertEquals("INFILTRATE", rescue.getTitle(1));
    }

    @Test
    void afterTheAnswerOneSaraIsIntroducedByANoticeAndThenSpeaks() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        StoryQuestion rescue = StoryScript.question(3, 1);
        assertEquals("Among the people we rescued was a Swarm scientist, Sera.",
                rescue.getLead());
        assertEquals("Trust me. I will show you the way to the mothership.",
                rescue.getText());
        assertEquals(StorySpeaker.SERA,
                StoryScript.questionSpeaker(StoryProgress.MID_BOSS_STAGE, 1));
        // The other questions start with their text, without a notice.
        assertNull(StoryScript.question(3, 0).getLead());
        assertNull(StoryScript.question(1, 0).getLead());
    }

    @Test
    void theSpeakersHaveTheirNamesInBothLanguages() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        assertEquals("CONTROL", StorySpeaker.CONTROL.displayName());
        assertEquals("SERA", StorySpeaker.SERA.displayName());
        LanguageManager.setCurrentLanguage(Language.KOREAN);
        assertEquals("관제탑", StorySpeaker.CONTROL.displayName());
        assertEquals("세라", StorySpeaker.SERA.displayName());
    }

    @Test
    void everyQuestionHasASpeakerAndNoOtherStageHas() {
        for (int stage = 1; stage <= StoryProgress.TOTAL_STAGES; stage++)
            for (int first = 0; first < 2; first++)
                assertEquals(StoryScript.question(stage, first) != null,
                        StoryScript.questionSpeaker(stage, first) != null,
                        "stage " + stage + ", answer " + first);
    }

    @Test
    void questionTextsAreAscii() {
        LanguageManager.setCurrentLanguage(Language.ENGLISH);
        for (int stage : new int[] { 1, 3 })
            for (int first = 0; first < 2; first++) {
                StoryQuestion question = StoryScript.question(stage, first);
                String all = question.getText();
                if (question.getLead() != null)
                    all += question.getLead();
                for (int choice = 0; choice < 2; choice++)
                    all += question.getTitle(choice) + question.getDetail(choice);
                for (char c : all.toCharArray())
                    assertTrue(c < 128, "stage " + stage);
            }
    }
}
