// 스테이지 3 보스 두 명의 이름과 영어 등장 대사가 정해진 대로 있고 두 줄로 되어 있는지 확인하는 테스트
package story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.LanguageManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BossIntroLinesTest {

    private LanguageManager.Language previousLanguage;

    @BeforeEach
    void useEnglish() {
        previousLanguage = LanguageManager.getCurrentLanguage();
        LanguageManager.setCurrentLanguage(LanguageManager.Language.ENGLISH);
    }

    @AfterEach
    void restoreLanguage() {
        LanguageManager.setCurrentLanguage(previousLanguage);
    }

    @Test
    void theFourBossesHaveTheirNames() {
        assertEquals("ARGUS", StoryScript.bossName(0));
        assertEquals("NOX", StoryScript.bossName(1));
        assertEquals("VESPERA", StoryScript.bossName(2));
        assertEquals("OBELISK", StoryScript.bossName(3));
    }

    @Test
    void vesperaAndObeliskSpeakOnlyAtStageSeven() {
        assertEquals("That core is ours.\nGive it back, human.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 2));
        assertEquals("You walked into our nest.\nYou will not leave.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 3));
        assertNull(StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 2));
        assertNull(StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 3));
        for (LanguageManager.Language language : LanguageManager.Language.values()) {
            LanguageManager.setCurrentLanguage(language);
            for (int boss = 2; boss <= 3; boss++) {
                assertEquals(2, StoryScript.bossIntroLine(
                        StoryProgress.FINAL_BOSS_STAGE, boss).split("\n", -1).length,
                        language + ", boss " + boss);
            }
        }
        LanguageManager.setCurrentLanguage(LanguageManager.Language.KOREAN);
        assertEquals("베스페라", StoryScript.bossName(2));
        assertEquals("오벨리스크", StoryScript.bossName(3));
        assertEquals("그 코어는 우리 것이다.\n돌려놓아라, 인간.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 2));
        assertEquals("제 발로 둥지에 왔군.\n살아서 못 나간다.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 3));
    }

    @Test
    void eachBossSaysItsOwnTwoLinesWhenItAppears() {
        assertEquals("A worm of a puny planet...\nAnd you made it this far.",
                StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 0));
        assertEquals("There are no survivors.\nI will leave none alive.",
                StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 1));
    }

    @Test
    void everyLineIsWrittenAsExactlyTwoLines() {
        for (int boss = 0; boss <= 1; boss++) {
            String line = StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, boss);
            assertNotNull(line);
            String[] lines = line.split("\n", -1);
            assertEquals(2, lines.length, "boss " + boss);
            for (String one : lines) {
                assertTrue(!one.isBlank() && one.equals(one.strip()),
                        "no empty line and no spaces around: '" + one + "'");
            }
        }
    }

    @Test
    void theBossesSpeakKoreanWhenKoreanIsSelected() {
        LanguageManager.setCurrentLanguage(LanguageManager.Language.KOREAN);
        assertEquals("아르고스", StoryScript.bossName(0));
        assertEquals("녹스", StoryScript.bossName(1));
        assertEquals("하찮은 행성의 벌레가…\n여기까지 오다니.",
                StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 0));
        assertEquals("생존자는 없다.\n남겨두지 않는다.",
                StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 1));
        for (int boss = 0; boss <= 1; boss++)
            assertEquals(2, StoryScript.bossIntroLine(
                    StoryProgress.MID_BOSS_STAGE, boss).split("\n", -1).length);
    }

    @Test
    void theLinesAreEnglishTextTheGameFontCanDraw() {
        for (int stage : new int[] {StoryProgress.MID_BOSS_STAGE,
                StoryProgress.FINAL_BOSS_STAGE}) {
            for (int boss = 0; boss <= 3; boss++) {
                String line = StoryScript.bossIntroLine(stage, boss);
                if (line == null)
                    continue;
                for (char c : (line + StoryScript.bossName(boss)).toCharArray())
                    assertTrue(c < 128, "only ASCII, the game font has no other glyphs");
            }
        }
    }

    @Test
    void theEnhancedBossesSpeakAgainAtStageSeven() {
        assertEquals("You killed me once, worm.\nI came back stronger.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 0));
        assertEquals("You slipped away once.\nNot this time.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 1));
        for (LanguageManager.Language language : LanguageManager.Language.values()) {
            LanguageManager.setCurrentLanguage(language);
            for (int boss = 0; boss <= 1; boss++) {
                String line = StoryScript.bossIntroLine(
                        StoryProgress.FINAL_BOSS_STAGE, boss);
                assertEquals(2, line.split("\n", -1).length,
                        language + ", boss " + boss);
                assertNotEquals(line, StoryScript.bossIntroLine(
                        StoryProgress.MID_BOSS_STAGE, boss),
                        "it says something new: " + language + ", boss " + boss);
            }
        }
        LanguageManager.setCurrentLanguage(LanguageManager.Language.KOREAN);
        assertEquals("나를 쓰러뜨렸지, 벌레.\n더 강해져서 돌아왔다.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 0));
        assertEquals("한 번은 놓쳤다.\n이번엔 놓치지 않는다.",
                StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 1));
    }

    @Test
    void onlyTheBossStagesHaveABossLine() {
        for (int stage = 1; stage <= StoryProgress.TOTAL_STAGES; stage++) {
            if (stage != StoryProgress.MID_BOSS_STAGE
                    && stage != StoryProgress.FINAL_BOSS_STAGE) {
                assertNull(StoryScript.bossIntroLine(stage, 0), "stage " + stage);
                assertNull(StoryScript.bossIntroLine(stage, 1), "stage " + stage);
            }
        }
    }

    @Test
    void theTwoBossesSayDifferentThings() {
        assertNotEquals(StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 0),
                StoryScript.bossIntroLine(StoryProgress.MID_BOSS_STAGE, 1));
    }

    @Test
    void onlyTheBossesZeroToThreeAreAccepted() {
        assertThrows(IllegalArgumentException.class, () -> StoryScript.bossName(4));
        assertThrows(IllegalArgumentException.class, () -> StoryScript.bossName(-1));
        assertThrows(IllegalArgumentException.class,
                () -> StoryScript.bossIntroLine(StoryProgress.FINAL_BOSS_STAGE, 4));
    }
}
