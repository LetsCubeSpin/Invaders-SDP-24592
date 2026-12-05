package engine;

import java.awt.Color;
import java.awt.Graphics;

import vfx.Icon;

/** Draws pixel-art grids without owning screen layout or game state. */
final class PixelArtRenderer {
	static final int GAME_PIXEL_SCALE = 2;

	private PixelArtRenderer() {
	}

	static void drawMask(final Graphics graphics, final boolean[][] pixels,
			final int x, final int y, final int scale) {
		for (int column = 0; column < pixels.length; column++)
			for (int row = 0; row < pixels[column].length; row++)
				if (pixels[column][row])
					graphics.drawRect(x + column * scale, y + row * scale,
							scale - 1, scale - 1);
	}

	static void drawColoredSprite(final Graphics graphics,
			final Color[][] pixels, final int x, final int y,
			final int scale) {
		for (int column = 0; column < pixels.length; column++)
			for (int row = 0; row < pixels[column].length; row++) {
				Color color = pixels[column][row];
				if (color != null) {
					graphics.setColor(color);
					graphics.drawRect(x + column * scale, y + row * scale,
							scale - 1, scale - 1);
				}
			}
	}

	static void drawColorGrid(final Graphics graphics, final Color[][] pixels,
			final int x, final int y, final int scale) {
		Color previous = graphics.getColor();
		for (int column = 0; column < pixels.length; column++)
			for (int row = 0; row < pixels[column].length; row++) {
				Color color = pixels[column][row];
				if (color != null) {
					graphics.setColor(color);
					graphics.fillRect(x + column * scale, y + row * scale,
							scale, scale);
				}
			}
		graphics.setColor(previous);
	}

	static void drawIcon(final Graphics graphics, final Icon icon, final int x,
			final int y, final int scale, final Color override,
			final boolean dimmed) {
		Color previous = graphics.getColor();
		for (int column = 0; column < icon.getWidth(); column++)
			for (int row = 0; row < icon.getHeight(); row++) {
				Color color = icon.getColor(column, row);
				if (color == null)
					continue;
				if (override != null)
					color = override;
				if (dimmed)
					color = new Color(color.getRed() / 2,
							color.getGreen() / 2, color.getBlue() / 2);
				graphics.setColor(color);
				graphics.fillRect(x + column * scale, y + row * scale,
						scale, scale);
			}
		graphics.setColor(previous);
	}
}
