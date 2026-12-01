// 7스테이지에 강화되어 다시 나오는 ARGUS와 NOX 초상화에 뿔과 갑옷, 빛나는 균열, 윤곽을 따라 일렁이는 불꽃 가시와 후광을 더해 그리는 클래스
package story;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * What a boss of stage 3 gains when it comes back enhanced at stage 7, on top
 * of its {@link BossPortrait}: horns, spikes and armor drawn with the same
 * bright ink ({@link BossEnhancementData}), cracks that glow and pulse, flame
 * spikes that flicker all around its outline, and a halo around it. The ink
 * moves with the jaw like the lines of the boss do, so it is drawn into the
 * same pictures; the rest is drawn again each frame.
 */
final class BossEnhancement {

    /** Pale, almost white green of the glowing cracks. */
    private static final Color HOT = new Color(225, 255, 235);
    private static final Color GREEN = new Color(90, 255, 110);

    /** Longest stretch of a line kept as one piece, so the jaw can bend it. */
    private static final double MAX_SEGMENT = 4;
    /** Flame spikes around the outline, and how long and wide they are. */
    private static final int SPIKES = 30;
    private static final double SPIKE_LENGTH = 9;
    private static final double SPIKE_FLICKER = 22;
    private static final double SPIKE_WIDTH = 5;

    private final double[][] ink;
    private final double[][] hot;
    /** Where a flame spike stands, and which way it points: x, y, nx, ny. */
    private final double[][] spikes;
    private final Path2D outline;
    /** The halo, drawn once for each width. */
    private final LayerCache halos;

    /**
     * @param ink
     *            Lines of horns, spikes and armor.
     * @param hot
     *            Lines of cracks that glow.
     * @param lines
     *            The traced lines of the boss, whose outer edge the flame
     *            spikes follow.
     */
    BossEnhancement(final double[][] ink, final double[][] hot,
            final TracedLines lines) {
        this.ink = ink;
        this.hot = hot;
        this.outline = lines.still();
        this.spikes = spikesAround(this.outline);
        this.halos = new LayerCache((level, width) -> renderHalo(width), 0);
    }

    /** @return the lines as one open path, each point moved down by the shift. */
    private static Path2D lines(final double[][] lines,
            final TracedLines.Shift shift) {
        Path2D.Double path = new Path2D.Double();
        for (double[] line : lines) {
            double x = line[0];
            double y = line[1];
            path.moveTo(x, y + shift.of(x, y));
            for (int i = 2; i + 1 < line.length; i += 2) {
                double nx = line[i];
                double ny = line[i + 1];
                int pieces = Math.max(1,
                        (int) Math.ceil(Math.hypot(nx - x, ny - y) / MAX_SEGMENT));
                for (int k = 1; k <= pieces; k++) {
                    double px = x + (nx - x) * k / pieces;
                    double py = y + (ny - y) * k / pieces;
                    path.lineTo(px, py + shift.of(px, py));
                }
                x = nx;
                y = ny;
            }
        }
        return path;
    }

    /**
     * Draws the horns, spikes and armor in bright ink with a soft glow.
     *
     * @param g
     *            Graphics scaled to the source space.
     * @param px
     *            Size of a screen pixel in the source space.
     * @param shift
     *            How far down a point moves while the jaw is dropped.
     */
    void paintInk(final Graphics2D g, final float px,
            final TracedLines.Shift shift) {
        Path2D path = lines(this.ink, shift);
        g.setStroke(new BasicStroke(6.5f * px, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g.setColor(new Color(90, 255, 110, 22));
        g.draw(path);
        g.setStroke(new BasicStroke(3.2f * px, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g.setColor(new Color(90, 255, 110, 46));
        g.draw(path);
        g.setStroke(new BasicStroke(Math.max(1.5f, 1.5f * px),
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(PortraitStyle.BRIGHT);
        g.draw(path);
    }

    /**
     * Draws the cracks, glowing and pulsing.
     *
     * @param g
     *            Graphics scaled to the source space.
     * @param seconds
     *            Animation time.
     */
    void paintHot(final Graphics2D g, final double seconds) {
        double pulse = 0.55 + 0.45 * Math.sin(seconds * 4.2);
        Path2D path = lines(this.hot, (x, y) -> 0);
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g.setColor(withAlpha(GREEN, 0.28 * pulse));
        g.draw(path);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g.setColor(withAlpha(HOT, 0.35 + 0.65 * pulse));
        g.draw(path);
    }

    /**
     * Draws what stands behind the boss: the pulsing halo and the flame
     * spikes around its outline.
     *
     * @param g
     *            Graphics scaled to the source space.
     * @param width
     *            Width in pixels the source space is drawn in.
     * @param seconds
     *            Animation time.
     */
    void paintAura(final Graphics2D g, final int width, final double seconds) {
        double pulse = 0.55 + 0.45 * Math.sin(seconds * 3.0);
        java.awt.Composite saved = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive((float) pulse));
        g.drawImage(this.halos.get(0, width), 0, 0, (int) BossPortrait.SRC_W,
                (int) BossPortrait.SRC_H, null);
        g.setComposite(saved);
        for (int i = 0; i < this.spikes.length; i++) {
            double[] s = this.spikes[i];
            double flicker = 0.5 + 0.5 * Math.sin(seconds * 5.3 + i * 2.17);
            double length = SPIKE_LENGTH + SPIKE_FLICKER * flicker;
            double tx = -s[3];
            double ty = s[2];
            Path2D.Double flame = new Path2D.Double();
            flame.moveTo(s[0] - tx * SPIKE_WIDTH, s[1] - ty * SPIKE_WIDTH);
            flame.lineTo(s[0] + s[2] * length, s[1] + s[3] * length);
            flame.lineTo(s[0] + tx * SPIKE_WIDTH, s[1] + ty * SPIKE_WIDTH);
            g.setColor(withAlpha(GREEN, 0.16 + 0.16 * flicker));
            g.fill(flame);
            g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
            g.setColor(withAlpha(GREEN, 0.5 + 0.45 * flicker));
            g.draw(flame);
        }
    }

    /** A wide, faint glow around the lines of the boss. */
    private BufferedImage renderHalo(final int width) {
        BufferedImage picture = new BufferedImage(width, width,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = picture.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        double scale = width / BossPortrait.SRC_W;
        g.scale(scale, scale);
        g.setStroke(new BasicStroke(18f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g.setColor(new Color(90, 255, 110, 12));
        g.draw(this.outline);
        g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g.setColor(new Color(90, 255, 110, 22));
        g.draw(this.outline);
        g.dispose();
        return picture;
    }

    /**
     * Finds the outer edge of the lines, the loop around the most area, and
     * picks evenly spaced points on it, each with the direction that points
     * away from the boss.
     */
    private static double[][] spikesAround(final Path2D lines) {
        List<double[]> best = null;
        double bestArea = 0;
        List<double[]> loop = new ArrayList<double[]>();
        double[] c = new double[6];
        for (PathIterator it = lines.getPathIterator(null, 0.5); !it.isDone();
                it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_MOVETO) {
                loop = new ArrayList<double[]>();
                loop.add(new double[] {c[0], c[1]});
            } else if (type == PathIterator.SEG_LINETO) {
                loop.add(new double[] {c[0], c[1]});
            } else if (type == PathIterator.SEG_CLOSE
                    && Math.abs(area(loop)) > Math.abs(bestArea)) {
                best = loop;
                bestArea = area(loop);
            }
        }
        double[][] result = new double[SPIKES][];
        double perimeter = 0;
        for (int i = 0; i < best.size(); i++) {
            perimeter += distance(best, i, (i + 1) % best.size());
        }
        double orientation = Math.signum(bestArea);
        double walked = 0;
        int next = 0;
        for (int i = 0; i < best.size() && next < SPIKES; i++) {
            double target = (next + 0.5) * perimeter / SPIKES;
            double step = distance(best, i, (i + 1) % best.size());
            if (walked + step >= target) {
                double[] a = best.get(Math.floorMod(i - 3, best.size()));
                double[] b = best.get((i + 3) % best.size());
                double tx = b[0] - a[0];
                double ty = b[1] - a[1];
                double norm = Math.hypot(tx, ty);
                if (norm > 0) {
                    double[] p = best.get(i);
                    result[next++] = new double[] {p[0], p[1],
                        orientation * ty / norm, -orientation * tx / norm};
                }
            }
            walked += step;
        }
        double[][] found = new double[next][];
        System.arraycopy(result, 0, found, 0, next);
        return found;
    }

    private static double distance(final List<double[]> loop, final int i,
            final int j) {
        return Math.hypot(loop.get(i)[0] - loop.get(j)[0],
                loop.get(i)[1] - loop.get(j)[1]);
    }

    /** Signed area of a loop, positive or negative by the way it runs. */
    private static double area(final List<double[]> loop) {
        double sum = 0;
        for (int i = 0; i < loop.size(); i++) {
            double[] a = loop.get(i);
            double[] b = loop.get((i + 1) % loop.size());
            sum += a[0] * b[1] - b[0] * a[1];
        }
        return sum / 2;
    }

    private static Color withAlpha(final Color c, final double alpha) {
        int a = (int) Math.max(0, Math.min(255, Math.round(alpha * 255)));
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }
}
