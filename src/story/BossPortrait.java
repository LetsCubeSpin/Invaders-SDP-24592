// 스토리 모드 보스 네 명(ARGUS, NOX, VESPERA, OBELISK)의 초상화를 벡터 선으로 그리고 각자의 움직임을 입히는 렌더러
package story;

import static story.PortraitStyle.BACK;
import static story.PortraitStyle.BRIGHT;
import static story.PortraitStyle.ease;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/**
 * Portraits of the four bosses of the story, in the same green phosphor style
 * as the pilot and the woman at the control tower. Bosses 0 and 1, ARGUS and
 * NOX, are the two bosses of stage 3, one for each answer to the first story
 * question, and they come back enhanced at stage 7 ({@link BossEnhancement}).
 * Bosses 2 and 3, VESPERA and OBELISK, are the final bosses of the two other
 * routes. The lines are vector outlines traced from a drawing
 * ({@link BossPortraitData}), so they stay sharp at any size; the scan lines,
 * the flicker and the movements are drawn here:
 * <ul>
 * <li>boss 0 roars three times in a loop of seven seconds: the lower jaw drops
 * and the inside of the mouth and the eyes flash, while the head shakes;</li>
 * <li>boss 1 flashes its eyes twice in a loop of four seconds and snarls on
 * the first flash, then tilts its head slowly and straightens it again;</li>
 * <li>boss 2 weaves its head like a snake in a loop of six seconds, flashes
 * its eyes twice and lunges at the viewer on the second flash;</li>
 * <li>boss 3 charges its beam in a loop of five seconds: the jaw slowly opens
 * and the inside of the mouth glows brighter, until a flash shakes the head.</li>
 * </ul>
 * All geometry lives in a {@link #SRC_W} x {@link #SRC_H} source space.
 */
public final class BossPortrait {

    /** Width of the source space. */
    public static final double SRC_W = 340;
    /** Height of the source space. */
    public static final double SRC_H = 340;

    private static final Color GLOW = new Color(120, 255, 140);

    /** Seconds after which the movements of each boss start again. */
    private static final double[] LOOP_SECONDS = {7.0, 4.0, 6.0, 5.0};

    /** Longest stretch of a line kept as one piece, so the jaw can bend it. */
    private static final double MAX_SEGMENT = 5;

    /** The traced lines of each boss, as loops around the ink. */
    private static final TracedLines[] LINES = {
        new TracedLines(BossPortraitData.LINES_0, BossPortraitData.SPACE,
                SRC_W, MAX_SEGMENT),
        new TracedLines(BossPortraitData.LINES_1, BossPortraitData.SPACE,
                SRC_W, MAX_SEGMENT),
        new TracedLines(BossPortraitData.LINES_2, BossPortraitData.SPACE,
                SRC_W, MAX_SEGMENT),
        new TracedLines(BossPortraitData.LINES_3, BossPortraitData.SPACE,
                SRC_W, MAX_SEGMENT)};

    /**
     * Where the jaw of each boss moves, as left edge, right edge, the rows
     * over which the jaw starts to follow (from, to), and the rows over which
     * it stops again (from, to), or -1 when it follows to the bottom. The
     * rows between the two start values are stretched, so the lines of the
     * mouth are pulled open instead of cut. Boss 0 drops its whole lower jaw,
     * boss 1 its chin and lower lip, boss 3 the tray of its lower jaw. Boss 2
     * keeps its mouth shut.
     */
    private static final int[][] JAW_ZONES = {
        {143, 262, 152, 212, -1, -1},
        {137, 227, 212, 236, 296, 322},
        {0, 0, 0, 0, -1, -1},
        {118, 236, 190, 222, -1, -1}};
    /** Pixels over which the jaw's pull fades out at its left and right edges. */
    private static final int FEATHER = 14;
    /** Most the jaws drop, in source pixels. */
    private static final double[] MAX_DROP = {17, 11, 0, 14};

    /** Inside of the mouth, which flashes. */
    private static final Ellipse2D[] MOUTH_GLOW = {
        new Ellipse2D.Double(150, 150, 90, 76),
        new Ellipse2D.Double(142, 214, 76, 20),
        new Ellipse2D.Double(0, 0, 1, 1),
        new Ellipse2D.Double(143, 192, 70, 60)};
    /** Eyes of each boss, which flash. */
    private static final Shape[][] EYES = {
        {new Ellipse2D.Double(131, 80, 20, 20),
            new Ellipse2D.Double(205, 67, 22, 22)},
        {eye(45.8, 96.8, 63.7, 91.1, 82.6, 94.4, 88.8, 110.5, 70.8, 111.4,
                51.9, 106.2),
            eye(313.0, 96.8, 295.1, 91.1, 276.2, 94.4, 270.0, 110.5, 288.0,
                    111.4, 306.9, 106.2)},
        {new Ellipse2D.Double(88, 88, 42, 24),
            new Ellipse2D.Double(206, 78, 40, 26)},
        {}};

    private BossPortrait() {
    }

    private static Shape eye(final double... xy) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) {
            path.lineTo(xy[i], xy[i + 1]);
        }
        path.closePath();
        return path;
    }

    /** @return how many bosses have a portrait. */
    public static int count() {
        return LOOP_SECONDS.length;
    }

    /**
     * @param boss
     *            Boss, 0 to 3: ARGUS, NOX, VESPERA or OBELISK.
     * @return seconds after which its movements start again.
     */
    public static double loopSeconds(final int boss) {
        return LOOP_SECONDS[checkBoss(boss)];
    }

    private static int checkBoss(final int boss) {
        if (boss < 0 || boss >= LOOP_SECONDS.length)
            throw new IllegalArgumentException("boss must be 0 to 3.");
        return boss;
    }

    /** A smooth pulse from 0 up to 1 and back, around a time. */
    private static double bump(final double t, final double center,
            final double width) {
        double d = Math.abs(t - center);
        return d >= width / 2 ? 0 : 0.5 * (1 + Math.cos(2 * Math.PI * d / width));
    }

    private static double loopTime(final int boss, final double seconds) {
        double loop = LOOP_SECONDS[boss];
        return ((seconds % loop) + loop) % loop;
    }

    /**
     * How strongly the boss roars or snarls, or charges its beam, from 0 to
     * 1: boss 0 roars at 2.5 s, 4.7 s and 5.7 s of its loop, boss 1 snarls at
     * 1.45 s, boss 2 never does, and boss 3 charges from 0.8 s until its flash
     * at 3.2 s.
     *
     * @param boss
     *            Boss, 0 to 3.
     * @param seconds
     *            Animation time.
     * @return the strength of the roar.
     */
    public static double roar(final int boss, final double seconds) {
        double t = loopTime(checkBoss(boss), seconds);
        if (boss == 0) {
            return Math.max(bump(t, 2.5, 0.9),
                    Math.max(bump(t, 4.7, 0.6), bump(t, 5.7, 0.6)));
        }
        if (boss == 2) {
            return 0;
        }
        if (boss == 3) {
            // The beam charges slowly, flashes at full strength, and fades.
            double charge = 0.6 * ease(t, 0.8, 3.2) * (1 - ease(t, 3.2, 3.9));
            return Math.max(charge, bump(t, 3.3, 0.6));
        }
        return bump(t, 1.45, 0.8);
    }

    /**
     * How strongly the eyes flash, from 0 to 1: boss 0 flashes them with its
     * roars, boss 1 at 1.35 s and 2.3 s of its loop, boss 2 at 1.2 s and
     * 3.0 s. Boss 3 has no eyes.
     *
     * @param boss
     *            Boss, 0 to 3.
     * @param seconds
     *            Animation time.
     * @return the strength of the flash.
     */
    public static double eyeFlash(final int boss, final double seconds) {
        double t = loopTime(checkBoss(boss), seconds);
        if (boss == 0) {
            return roar(0, seconds);
        }
        if (boss == 2) {
            return Math.max(bump(t, 1.2, 0.6), bump(t, 3.0, 0.7));
        }
        if (boss == 3) {
            return 0;
        }
        return Math.max(bump(t, 1.35, 0.6), bump(t, 2.3, 0.35));
    }

    /**
     * How far the boss lunges at the viewer, from 0 to 1: only boss 2 does,
     * at 3.0 s of its loop, together with its second flash of the eyes.
     *
     * @param boss
     *            Boss, 0 to 3.
     * @param seconds
     *            Animation time.
     * @return the strength of the lunge.
     */
    public static double lunge(final int boss, final double seconds) {
        double t = loopTime(checkBoss(boss), seconds);
        return boss == 2 ? bump(t, 3.0, 1.0) : 0;
    }

    /**
     * How far the lower jaw is open, from 0 (shut) to 1 (wide), counting the
     * small chatter of the teeth between roars.
     *
     * @param boss
     *            Boss, 0 to 3.
     * @param seconds
     *            Animation time.
     * @return how open the jaw is.
     */
    public static double jawOpening(final int boss, final double seconds) {
        double roar = roar(boss, seconds);
        double chatter = boss == 0
                ? 0.10 + 0.07 * Math.sin(seconds * 7.3) : 0.04;
        return Math.max(0, Math.min(1, chatter * (1 - roar) + roar));
    }

    /**
     * How far the head is tilted, in radians: a slow sway, plus a tilt of
     * boss 1 near the end of its loop, a shake of boss 0 while it roars, a
     * wide weaving of boss 2 and a shake of boss 3 as its beam flashes.
     *
     * @param boss
     *            Boss, 0 to 3.
     * @param seconds
     *            Animation time.
     * @return the tilt.
     */
    public static double tilt(final int boss, final double seconds) {
        double t = loopTime(checkBoss(boss), seconds);
        double sway = 0.010 * Math.sin(seconds * 0.9);
        if (boss == 0) {
            return sway + 0.012 * roar(0, seconds) * Math.sin(seconds * 26);
        }
        if (boss == 2) {
            return 0.035 * Math.sin(seconds * 1.3) + 0.01 * Math.sin(seconds * 3.1);
        }
        if (boss == 3) {
            return sway + 0.015 * bump(t, 3.3, 0.7) * Math.sin(seconds * 28);
        }
        return sway + 0.055 * bump(t, 3.45, 1.1);
    }

    /**
     * Draws the portrait into the given screen rectangle.
     *
     * @param g0 target graphics.
     * @param boss boss, 0 to 3.
     * @param x left edge of the frame.
     * @param y top edge of the frame.
     * @param w frame width.
     * @param h frame height.
     * @param seconds animation time.
     */
    public static void draw(final Graphics2D g0, final int boss, final int x,
            final int y, final int w, final int h, final double seconds) {
        draw(g0, boss, false, x, y, w, h, seconds);
    }

    /**
     * Draws the portrait into the given screen rectangle, as the boss of
     * stage 3 or as the enhanced boss that comes back at stage 7: with horns,
     * spikes and armor, glowing cracks, flame spikes and a halo, eyes that
     * always glow, and a stronger shake and tilt.
     *
     * @param g0 target graphics.
     * @param boss boss, 0 to 3.
     * @param enhanced whether to draw the enhanced boss of stage 7, which only
     *        ARGUS and NOX have.
     * @param x left edge of the frame.
     * @param y top edge of the frame.
     * @param w frame width.
     * @param h frame height.
     * @param seconds animation time.
     */
    public static void draw(final Graphics2D g0, final int boss,
            final boolean enhanced, final int x, final int y, final int w,
            final int h, final double seconds) {
        checkBoss(boss);
        if (enhanced && boss >= ENHANCEMENT.length)
            throw new IllegalArgumentException(
                    "Only boss 0 and boss 1 have an enhanced form.");
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                RenderingHints.VALUE_STROKE_PURE);
        g.setClip(x, y, w, h);
        g.setColor(BACK);
        g.fillRect(x, y, w, h);

        double scale = w / SRC_W;
        g.translate(x, y);
        g.scale(scale, scale);

        // The head tilts on its base and shakes a little while it roars.
        double roar = roar(boss, seconds);
        double power = enhanced ? ENHANCED_POWER : 1;
        double shake = boss == 0 ? 2.5 * roar * power * Math.sin(seconds * 31)
                : 0;
        g.translate(shake + 1.6 * Math.sin(seconds * 0.6 + 0.4),
                1.2 * Math.sin(seconds * 0.8 + 1.0));
        g.rotate(tilt(boss, seconds) * power, SRC_W / 2, SRC_H - 10);
        // A boss that lunges comes closer to the viewer.
        double closer = 1 + LUNGE_SCALE * lunge(boss, seconds);
        g.translate(SRC_W / 2, SRC_H - 10);
        g.scale(closer, closer);
        g.translate(-SRC_W / 2, -(SRC_H - 10));

        double drop = jawOpening(boss, seconds) * MAX_DROP[boss];
        double eyes = eyeFlash(boss, seconds);
        if (enhanced) {
            ENHANCEMENT[boss].paintAura(g, w, seconds);
            eyes = Math.max(eyes, 0.4 + 0.1 * Math.sin(seconds * 3.1));
        }
        paintLines(g, boss, enhanced, drop, w);
        if (enhanced) {
            ENHANCEMENT[boss].paintHot(g, seconds);
        }
        paintFlashes(g, boss, roar, eyes);

        // Frame, scan lines and flicker stay in screen space.
        g.setTransform(new AffineTransform());
        g.setClip(x, y, w, h);
        PortraitStyle.paintOverlay(g, x, y, w, h, seconds);
        g.dispose();
    }

    /**
     * How far down a point of the lines is moved when the jaw is dropped: all
     * the way inside the jaw, none above it, and a smooth stretch in between;
     * the pull also fades out over the feather at the sides of the jaw.
     */
    private static double jawShift(final int[] zone, final double x,
            final double y, final double drop) {
        double side = ease(x, zone[0] - FEATHER, zone[0])
                * (1 - ease(x, zone[1], zone[1] + FEATHER));
        double follow = ease(y, zone[2], zone[3]);
        double release = zone[4] < 0 ? 0 : ease(y, zone[4], zone[5]);
        return drop * side * follow * (1 - release);
    }

    /** The jaw is drawn in steps of this many source pixels, each rendered once. */
    private static final double JAW_STEP = 0.75;

    private static int jawLevel(final double drop) {
        return drop < JAW_STEP / 2 ? 0 : (int) Math.round(drop / JAW_STEP);
    }

    /** How much stronger the enhanced boss shakes and tilts its head. */
    private static final double ENHANCED_POWER = 1.5;
    /** How much bigger a boss grows at the peak of its lunge. */
    private static final double LUNGE_SCALE = 0.07;

    /** What each boss gains when it comes back enhanced at stage 7. */
    private static final BossEnhancement[] ENHANCEMENT = {
        new BossEnhancement(BossEnhancementData.INK_0,
                BossEnhancementData.HOT_0, LINES[0]),
        new BossEnhancement(BossEnhancementData.INK_1,
                BossEnhancementData.HOT_1, LINES[1])};

    /**
     * Rendered lines of each boss, for each width and opening of the jaw: the
     * first row is the four bosses, the second the enhanced ARGUS and NOX.
     */
    private static final LayerCache[][] LAYERS = {
        caches(false, LINES.length), caches(true, ENHANCEMENT.length)};

    private static LayerCache[] caches(final boolean enhanced,
            final int bosses) {
        LayerCache[] caches = new LayerCache[bosses];
        for (int boss = 0; boss < bosses; boss++) {
            final int which = boss;
            caches[boss] = new LayerCache((level, width) -> renderLines(which,
                    enhanced, level * JAW_STEP, width), jawLevel(MAX_DROP[boss]));
        }
        return caches;
    }

    /** Draws the lines of the boss from the picture made for this width and jaw. */
    private static void paintLines(final Graphics2D g, final int boss,
            final boolean enhanced, final double drop, final int width) {
        g.drawImage(LAYERS[enhanced ? 1 : 0][boss].get(jawLevel(drop), width),
                0, 0, (int) SRC_W, (int) SRC_H, null);
    }

    /**
     * Renders the lines of the boss: a soft glow, then the ink itself, and a
     * thin edge so even the finest lines stay visible when drawn small. With
     * the jaw dropped, the points of the lines around it are moved down.
     */
    private static BufferedImage renderLines(final int boss,
            final boolean enhanced, final double drop, final int width) {
        BufferedImage picture = new BufferedImage(width, width,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = picture.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                RenderingHints.VALUE_STROKE_PURE);
        double scale = width / SRC_W;
        g.scale(scale, scale);
        float px = (float) (1.0 / scale);
        int[] zone = JAW_ZONES[boss];
        Path2D path = drop < JAW_STEP / 2 ? LINES[boss].still()
                : LINES[boss].build((x, y) -> jawShift(zone, x, y, drop));
        g.setStroke(new BasicStroke(6.5f * px, BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_BEVEL));
        g.setColor(new Color(90, 255, 110, 22));
        g.draw(path);
        g.setStroke(new BasicStroke(3.2f * px, BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_BEVEL));
        g.setColor(new Color(90, 255, 110, 46));
        g.draw(path);
        g.setColor(BRIGHT);
        g.fill(path);
        g.setStroke(new BasicStroke(1.1f * px, BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_BEVEL));
        g.draw(path);
        if (enhanced) {
            ENHANCEMENT[boss].paintInk(g, px,
                    (x, y) -> jawShift(zone, x, y, drop));
        }
        g.dispose();
        return picture;
    }

    /** Glow inside the mouth and in the eyes while the boss roars or flashes. */
    private static void paintFlashes(final Graphics2D g, final int boss,
            final double roar, final double eyes) {
        if (roar > 0.02) {
            Ellipse2D mouth = MOUTH_GLOW[boss];
            float radius = (float) Math.max(mouth.getWidth(), mouth.getHeight()) / 2;
            g.setPaint(new RadialGradientPaint(
                    (float) mouth.getCenterX(), (float) mouth.getCenterY(),
                    radius, new float[] {0f, 1f},
                    new Color[] {withAlpha(GLOW, 0.50 * roar),
                        withAlpha(GLOW, 0)}));
            g.fill(new Ellipse2D.Double(mouth.getCenterX() - radius * 1.25,
                    mouth.getCenterY() - radius, radius * 2.5, radius * 2));
        }
        if (eyes > 0.02) {
            for (Shape eye : EYES[boss]) {
                g.setColor(withAlpha(GLOW, 0.55 * eyes));
                g.fill(eye);
                g.setColor(withAlpha(GLOW, 0.20 * eyes));
                g.setStroke(new BasicStroke(5f));
                g.draw(eye);
            }
        }
    }

    private static Color withAlpha(final Color c, final double alpha) {
        int a = (int) Math.max(0, Math.min(255, Math.round(alpha * 255)));
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }
}
