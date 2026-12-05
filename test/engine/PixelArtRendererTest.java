package engine;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;
import vfx.Icon;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PixelArtRendererTest {
	@Test
	void drawsMaskPixelsAtTheRequestedScale() {
		BufferedImage image = new BufferedImage(6, 6,
				BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setColor(Color.GREEN);
			PixelArtRenderer.drawMask(graphics,
					new boolean[][] { { true }, { false } }, 1, 1, 2);
		} finally {
			graphics.dispose();
		}

		assertEquals(Color.GREEN.getRGB(), image.getRGB(1, 1));
		assertEquals(Color.GREEN.getRGB(), image.getRGB(2, 2));
		assertEquals(0, image.getRGB(3, 1));
	}

	@Test
	void drawsColorGridAndRestoresGraphicsColor() {
		BufferedImage image = new BufferedImage(4, 4,
				BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setColor(Color.GREEN);
			PixelArtRenderer.drawColorGrid(graphics,
					new Color[][] { { Color.RED } }, 1, 1, 2);

			assertEquals(Color.GREEN, graphics.getColor());
		} finally {
			graphics.dispose();
		}

		assertEquals(Color.RED.getRGB(), image.getRGB(1, 1));
		assertEquals(Color.RED.getRGB(), image.getRGB(2, 2));
		assertEquals(0, image.getRGB(0, 0));
	}

	@Test
	void drawsIconsWithTheirExistingColorAndScale() {
		BufferedImage image = new BufferedImage(6, 6,
				BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			PixelArtRenderer.drawIcon(graphics, Icon.LIFE, 0, 0, 2,
					Color.MAGENTA, false);
		} finally {
			graphics.dispose();
		}

		assertEquals(Color.MAGENTA.getRGB(), image.getRGB(2, 0));
		assertEquals(0, image.getRGB(0, 0));
	}
}
