// 스테이지 3 보스 초상화가 초록 선으로 그려지고 영상에서 본 포효, 눈 번쩍임, 기울임이 시각에 맞게 움직이는지 확인하는 테스트
package story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class BossPortraitTest {

    private static final int SIZE = (int) BossPortrait.SRC_W;
    /** ARGUS and NOX are the bosses that come back enhanced. */
    private static final int ENHANCED_BOSSES = 2;

    private static BufferedImage render(final int boss, final int size,
            final double seconds) {
        BufferedImage img = new BufferedImage(size, size,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, size, size);
        BossPortrait.draw(g, boss, 0, 0, size, size, seconds);
        g.dispose();
        return img;
    }

    private static BufferedImage renderEnhanced(final int boss, final int size,
            final double seconds) {
        BufferedImage img = new BufferedImage(size, size,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, size, size);
        BossPortrait.draw(g, boss, true, 0, 0, size, size, seconds);
        g.dispose();
        return img;
    }

    private static int[] pixels(final BufferedImage img) {
        return img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0,
                img.getWidth());
    }

    /** Lowest row, in the middle columns, that has a bright line pixel. */
    private static int lowestBrightRow(final BufferedImage img, final int fromX,
            final int toX) {
        for (int y = img.getHeight() - 1; y >= 0; y--) {
            for (int x = fromX; x < toX; x++) {
                if (((img.getRGB(x, y) >> 8) & 255) > 170) {
                    return y;
                }
            }
        }
        return -1;
    }

    @Test
    void thereIsAPortraitForEachOfTheFourBosses() {
        assertEquals(4, BossPortrait.count());
        assertEquals(7.0, BossPortrait.loopSeconds(0), 0.0);
        assertEquals(4.0, BossPortrait.loopSeconds(1), 0.0);
        assertEquals(6.0, BossPortrait.loopSeconds(2), 0.0);
        assertEquals(5.0, BossPortrait.loopSeconds(3), 0.0);
        assertThrows(IllegalArgumentException.class,
                () -> BossPortrait.loopSeconds(4));
        assertThrows(IllegalArgumentException.class,
                () -> BossPortrait.draw(null, -1, 0, 0, 1, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> BossPortrait.draw(null, 4, 0, 0, 1, 1, 0));
    }

    @Test
    void onlyArgusAndNoxHaveAnEnhancedForm() {
        assertThrows(IllegalArgumentException.class,
                () -> BossPortrait.draw(null, 2, true, 0, 0, 1, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> BossPortrait.draw(null, 3, true, 0, 0, 1, 1, 0));
    }

    @Test
    void theTracedLinesAreVectorLoopsInsideTheirSpace() {
        String[][] data = {BossPortraitData.LINES_0, BossPortraitData.LINES_1,
            BossPortraitData.LINES_2, BossPortraitData.LINES_3};
        for (int boss = 0; boss < data.length; boss++) {
            java.util.List<int[][]> loops = TracedLoops.parse(data[boss]);
            assertTrue(loops.size() > 20, "boss " + boss + " has loops: " + loops.size());
            TracedLoops.assertInside(loops, BossPortraitData.SPACE,
                    BossPortraitData.SPACE, "boss " + boss);
        }
        assertEquals(BossPortraitData.SPACE, 680);
    }

    @Test
    void noPictureFileIsNeededAnymore() {
        for (int boss = 0; boss < BossPortrait.count(); boss++) {
            assertEquals(null, BossPortraitTest.class
                    .getResource("/story/boss_" + boss + ".png"), "boss " + boss);
        }
    }

    @Test
    void theLinesStayVisibleAtAnySize() {
        // Vector lines are drawn again at each size instead of stretched, so
        // a big portrait has as many lines as a small one.
        for (int boss = 0; boss < BossPortrait.count(); boss++) {
            for (int size : new int[] {120, 160, 340, 680}) {
                double share = brightShare(render(boss, size, 0.3));
                assertTrue(share > 0.02 && share < 0.35,
                        "boss " + boss + " at " + size + ": " + share);
            }
        }
    }

    private static double brightShare(final BufferedImage img) {
        int bright = 0;
        for (int p : pixels(img)) {
            if (((p >> 8) & 255) > 140) {
                bright++;
            }
        }
        return bright / (double) (img.getWidth() * img.getHeight());
    }

    @Test
    void drawsGreenLinesOnly() {
        for (int boss = 0; boss < BossPortrait.count(); boss++) {
            int bright = 0;
            for (int p : pixels(render(boss, SIZE, 0.3))) {
                int r = (p >> 16) & 255;
                int g = (p >> 8) & 255;
                int b = p & 255;
                assertTrue(g >= r && g >= b, "every pixel stays green or gray");
                if (g > 170) {
                    bright++;
                }
            }
            assertTrue(bright > SIZE * SIZE / 40,
                    "boss " + boss + " lines are visible: " + bright);
        }
    }

    @Test
    void drawsAtTheSizeOfTheStoryDialogueToo() {
        // The dialogue portrait box is 160 high, and the boss's is square.
        for (int boss = 0; boss < BossPortrait.count(); boss++) {
            int bright = 0;
            for (int p : pixels(render(boss, 160, 0.3))) {
                if (((p >> 8) & 255) > 150) {
                    bright++;
                }
            }
            assertTrue(bright > 900, "boss " + boss + " small: " + bright);
        }
    }

    @Test
    void boss0RoarsThreeTimesInItsLoop() {
        assertTrue(BossPortrait.roar(0, 2.5) > 0.99);
        assertTrue(BossPortrait.roar(0, 4.7) > 0.99);
        assertTrue(BossPortrait.roar(0, 5.7) > 0.99);
        assertEquals(0.0, BossPortrait.roar(0, 0.5), 0.0);
        assertEquals(0.0, BossPortrait.roar(0, 3.6), 0.0);
        assertEquals(0.0, BossPortrait.roar(0, 6.6), 0.0);
        // Its eyes flash with the roars.
        assertEquals(BossPortrait.roar(0, 2.5), BossPortrait.eyeFlash(0, 2.5), 0.0);
        assertEquals(0.0, BossPortrait.eyeFlash(0, 0.5), 0.0);
    }

    @Test
    void boss1FlashesItsEyesTwiceAndSnarlsOnTheFirstFlash() {
        assertTrue(BossPortrait.eyeFlash(1, 1.35) > 0.99);
        assertTrue(BossPortrait.eyeFlash(1, 2.3) > 0.99);
        assertEquals(0.0, BossPortrait.eyeFlash(1, 0.3), 0.0);
        assertEquals(0.0, BossPortrait.eyeFlash(1, 3.0), 0.0);
        assertTrue(BossPortrait.roar(1, 1.45) > 0.99, "snarls with the first flash");
        assertEquals(0.0, BossPortrait.roar(1, 2.3), 0.0);
    }

    @Test
    void boss1TiltsItsHeadNearTheEndOfTheLoopAndStraightensAgain() {
        double tilted = BossPortrait.tilt(1, 3.45);
        assertTrue(Math.abs(tilted) > Math.toRadians(2.5), "tilted: " + tilted);
        assertTrue(Math.abs(BossPortrait.tilt(1, 1.0)) < Math.toRadians(1.0));
        // The loop ends straight, so it can start again without a jump.
        assertEquals(BossPortrait.tilt(1, 0.0) - 0.010 * Math.sin(0.0),
                BossPortrait.tilt(1, 4.0) - 0.010 * Math.sin(4.0 * 0.9), 1e-9);
    }

    @Test
    void theMovementsLoop() {
        for (int boss = 0; boss < BossPortrait.count(); boss++) {
            double loop = BossPortrait.loopSeconds(boss);
            for (double t = 0; t < loop; t += 0.25) {
                assertEquals(BossPortrait.roar(boss, t),
                        BossPortrait.roar(boss, t + loop), 1e-9);
                assertEquals(BossPortrait.eyeFlash(boss, t),
                        BossPortrait.eyeFlash(boss, t + 3 * loop), 1e-9);
            }
            // Any time gives a value from 0 to 1, even before the start.
            for (double t = -10; t < 20; t += 0.37) {
                double jaw = BossPortrait.jawOpening(boss, t);
                assertTrue(jaw >= 0 && jaw <= 1, "jaw " + jaw + " at " + t);
            }
        }
    }

    @Test
    void theJawOpensWideWhileItRoarsAndStaysNearlyShutOtherwise() {
        assertTrue(BossPortrait.jawOpening(0, 2.5) > 0.99);
        assertTrue(BossPortrait.jawOpening(0, 0.5) < 0.2);
        assertTrue(BossPortrait.jawOpening(1, 1.45) > 0.99);
        assertTrue(BossPortrait.jawOpening(1, 0.5) < 0.1);
    }

    @Test
    void boss0LowerJawReallyDropsWhenItRoars() {
        // The jaw is the lowest part of the picture in the middle columns.
        int rest = lowestBrightRow(render(0, SIZE, 0.5), 160, 240);
        int roar = lowestBrightRow(render(0, SIZE, 2.5), 160, 240);
        assertTrue(roar >= rest + 8,
                "the chin goes from row " + rest + " to " + roar);
    }

    @Test
    void theEyesFlashAndTheyDoNotWhenCalm() {
        // Boss 1's left eye is around (67, 100).
        int calm = brightness(render(1, SIZE, 0.3), 50, 90, 90, 112);
        int flash = brightness(render(1, SIZE, 1.35), 50, 90, 90, 112);
        assertTrue(flash > calm * 1.3, "calm " + calm + ", flash " + flash);
    }

    private static int brightness(final BufferedImage img, final int x0,
            final int y0, final int x1, final int y1) {
        int sum = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                sum += (img.getRGB(x, y) >> 8) & 255;
            }
        }
        return sum;
    }

    @Test
    void theTwoBossesLookDifferentAndEachMovesOverTime() {
        assertFalse(Arrays.equals(pixels(render(0, SIZE, 0.5)),
                pixels(render(1, SIZE, 0.5))));
        for (int boss = 0; boss < BossPortrait.count(); boss++) {
            assertFalse(Arrays.equals(pixels(render(boss, SIZE, 0.3)),
                    pixels(render(boss, SIZE, 1.4))), "boss " + boss);
        }
    }

    @Test
    void isDeterministicForTheSameTime() {
        assertEquals(Arrays.hashCode(pixels(render(0, SIZE, 2.5))),
                Arrays.hashCode(pixels(render(0, SIZE, 2.5))));
        assertEquals(Arrays.hashCode(pixels(render(1, SIZE, 3.45))),
                Arrays.hashCode(pixels(render(1, SIZE, 3.45))));
    }

    @Test
    void drawingWithTheEnhancedFlagOffIsTheBossOfStageThree() {
        for (int boss = 0; boss < BossPortrait.count(); boss++) {
            BufferedImage flagged = new BufferedImage(SIZE, SIZE,
                    BufferedImage.TYPE_INT_RGB);
            Graphics2D g = flagged.createGraphics();
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, SIZE, SIZE);
            BossPortrait.draw(g, boss, false, 0, 0, SIZE, SIZE, 1.1);
            g.dispose();
            assertTrue(Arrays.equals(pixels(render(boss, SIZE, 1.1)),
                    pixels(flagged)), "boss " + boss);
        }
    }

    @Test
    void theEnhancedBossesLookDifferentWithMoreLinesAndStayGreen() {
        for (int boss = 0; boss < ENHANCED_BOSSES; boss++) {
            BufferedImage plain = render(boss, SIZE, 0.3);
            BufferedImage enhanced = renderEnhanced(boss, SIZE, 0.3);
            assertFalse(Arrays.equals(pixels(plain), pixels(enhanced)),
                    "boss " + boss);
            assertTrue(brightShare(enhanced) > brightShare(plain) * 1.04,
                    "boss " + boss + " has more lines: "
                    + brightShare(plain) + " -> " + brightShare(enhanced));
            for (int p : pixels(enhanced)) {
                int g = (p >> 8) & 255;
                assertTrue(g >= ((p >> 16) & 255) && g >= (p & 255),
                        "boss " + boss + ": every pixel stays green or gray");
            }
        }
    }

    @Test
    void theEnhancedBossesAnimateAndAreDeterministic() {
        for (int boss = 0; boss < ENHANCED_BOSSES; boss++) {
            assertFalse(Arrays.equals(pixels(renderEnhanced(boss, SIZE, 0.3)),
                    pixels(renderEnhanced(boss, SIZE, 0.45))), "boss " + boss);
            assertEquals(Arrays.hashCode(pixels(renderEnhanced(boss, SIZE, 2.5))),
                    Arrays.hashCode(pixels(renderEnhanced(boss, SIZE, 2.5))));
        }
    }

    @Test
    void theEnhancedEyesAlwaysGlowEvenWhenCalm() {
        // Boss 1's left eye is around (67, 100); at 0.3 s it is not flashing.
        int plain = brightness(render(1, SIZE, 0.3), 50, 90, 90, 112);
        int enhanced = brightness(renderEnhanced(1, SIZE, 0.3), 50, 90, 90, 112);
        assertTrue(enhanced > plain * 1.05,
                "plain " + plain + ", enhanced " + enhanced);
    }

    @Test
    void theEnhancedBossesStayVisibleAtAnySize() {
        for (int boss = 0; boss < ENHANCED_BOSSES; boss++) {
            for (int size : new int[] {120, 160, 340, 680}) {
                double share = brightShare(renderEnhanced(boss, size, 0.3));
                assertTrue(share > 0.02 && share < 0.40,
                        "boss " + boss + " at " + size + ": " + share);
            }
        }
    }

    @Test
    void theEnhancementLinesAreInsideTheFrame() {
        double[][][] all = {BossEnhancementData.INK_0, BossEnhancementData.HOT_0,
            BossEnhancementData.INK_1, BossEnhancementData.HOT_1};
        for (double[][] lines : all) {
            assertTrue(lines.length >= 3, "there are lines");
            for (double[] line : lines) {
                assertTrue(line.length >= 4 && line.length % 2 == 0,
                        "a line has at least two points: " + line.length);
                for (int i = 0; i < line.length; i += 2) {
                    assertTrue(line[i] >= 0 && line[i] <= BossPortrait.SRC_W
                            && line[i + 1] >= 0 && line[i + 1] <= BossPortrait.SRC_H,
                            "point (" + line[i] + "," + line[i + 1] + ")");
                }
            }
        }
    }

    @Test
    void boss2FlashesItsEyesTwiceAndLungesOnTheSecondFlash() {
        assertTrue(BossPortrait.eyeFlash(2, 1.2) > 0.99);
        assertTrue(BossPortrait.eyeFlash(2, 3.0) > 0.99);
        assertEquals(0.0, BossPortrait.eyeFlash(2, 0.3), 0.0);
        assertEquals(0.0, BossPortrait.eyeFlash(2, 2.2), 0.0);
        assertTrue(BossPortrait.lunge(2, 3.0) > 0.99, "lunges with the second flash");
        assertEquals(0.0, BossPortrait.lunge(2, 1.2), 0.0);
        // It keeps its mouth shut and never roars.
        for (double t = 0; t < 12; t += 0.25) {
            assertEquals(0.0, BossPortrait.roar(2, t), 0.0);
            assertTrue(BossPortrait.jawOpening(2, t) < 0.1);
        }
        // Only boss 2 lunges.
        for (int boss : new int[] {0, 1, 3}) {
            assertEquals(0.0, BossPortrait.lunge(boss, 3.0), 0.0, "boss " + boss);
        }
    }

    @Test
    void boss2WeavesItsHeadAndLeansInWhenItLunges() {
        double most = 0;
        for (double t = 0; t < 6; t += 0.05) {
            most = Math.max(most, Math.abs(BossPortrait.tilt(2, t)));
        }
        assertTrue(most > Math.toRadians(1.5), "it weaves: " + most);
        // The lunge grows the picture from the bottom, so the lines rise.
        double calm = brightCenterRow(render(2, SIZE, 0.3));
        double lunging = brightCenterRow(render(2, SIZE, 3.0));
        assertTrue(lunging < calm - 4, "center row " + calm + " -> " + lunging);
    }

    @Test
    void boss3ChargesItsBeamFlashesAndFades() {
        assertEquals(0.0, BossPortrait.roar(3, 0.5), 0.0);
        double charging = BossPortrait.roar(3, 2.0);
        assertTrue(charging > 0.2 && charging < 0.6, "charging: " + charging);
        assertTrue(BossPortrait.roar(3, 3.3) > 0.99, "flash");
        assertEquals(0.0, BossPortrait.roar(3, 4.5), 0.0);
        // It has no eyes to flash, and its jaw follows the charge.
        for (double t = 0; t < 10; t += 0.25) {
            assertEquals(0.0, BossPortrait.eyeFlash(3, t), 0.0);
        }
        assertTrue(BossPortrait.jawOpening(3, 3.3) > 0.99);
        assertTrue(BossPortrait.jawOpening(3, 0.5) < 0.1);
    }

    @Test
    void boss3LowerJawReallyDropsWhenItFlashes() {
        int rest = lowestBrightRow(render(3, SIZE, 0.5), 140, 220);
        int flash = lowestBrightRow(render(3, SIZE, 3.3), 140, 220);
        assertTrue(flash >= rest + 8,
                "the jaw goes from row " + rest + " to " + flash);
    }

    @Test
    void theInsideOfBoss3MouthGlowsWhileItCharges() {
        // The tray of the jaw is around (178, 222).
        int calm = brightness(render(3, SIZE, 0.5), 150, 200, 210, 245);
        int charged = brightness(render(3, SIZE, 2.9), 150, 200, 210, 245);
        assertTrue(charged > calm * 1.1, "calm " + calm + ", charged " + charged);
    }

    /** Average row of the bright line pixels of a picture. */
    private static double brightCenterRow(final BufferedImage img) {
        long rows = 0;
        long count = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if (((img.getRGB(x, y) >> 8) & 255) > 170) {
                    rows += y;
                    count++;
                }
            }
        }
        return rows / (double) count;
    }
}
