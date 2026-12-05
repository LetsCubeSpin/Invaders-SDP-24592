package vfx;

import java.awt.Color;
import java.util.Objects;

/** Parses row-based pixel-art definitions into the game's pixel grids. */
final class PixelArt {

	private PixelArt() {
	}

	/**
	 * Parses a color-mapped sprite. Characters not present in the legend are
	 * transparent.
	 */
	static Color[][] colors(final String legend, final Color[] colors,
			final String... rows) {
		Objects.requireNonNull(legend, "legend");
		Objects.requireNonNull(colors, "colors");
		if (legend.length() != colors.length)
			throw new IllegalArgumentException(
					"Pixel-art legend and color counts must match.");
		int width = rowWidth(rows);
		Color[][] pixels = new Color[width][rows.length];
		for (int y = 0; y < rows.length; y++)
			for (int x = 0; x < width; x++) {
				int colorIndex = legend.indexOf(rows[y].charAt(x));
				if (colorIndex >= 0)
					pixels[x][y] = Objects.requireNonNull(colors[colorIndex],
							"pixel color");
			}
		return pixels;
	}

	/** Parses a one-color sprite mask; all other characters are transparent. */
	static boolean[][] mask(final char litPixel, final String... rows) {
		int width = rowWidth(rows);
		boolean[][] pixels = new boolean[width][rows.length];
		for (int y = 0; y < rows.length; y++)
			for (int x = 0; x < width; x++)
				pixels[x][y] = rows[y].charAt(x) == litPixel;
		return pixels;
	}

	private static int rowWidth(final String[] rows) {
		Objects.requireNonNull(rows, "rows");
		if (rows.length == 0 || rows[0] == null || rows[0].isEmpty())
			throw new IllegalArgumentException(
					"Pixel-art sprites must have non-empty rows.");
		int width = rows[0].length();
		for (String row : rows)
			if (row == null || row.length() != width)
				throw new IllegalArgumentException(
						"Pixel-art rows must all have the same width.");
		return width;
	}
}
