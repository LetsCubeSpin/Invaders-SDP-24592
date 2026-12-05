package vfx;

import java.awt.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PixelArtTest {
	@Test
	void parsesColorRowsIntoTransparentColumnMajorPixels() {
		Color[][] pixels = PixelArt.colors("AB",
				new Color[] { Color.RED, Color.BLUE },
				"A.", ".B");

		assertEquals(Color.RED, pixels[0][0]);
		assertNull(pixels[0][1]);
		assertNull(pixels[1][0]);
		assertEquals(Color.BLUE, pixels[1][1]);
	}

	@Test
	void parsesSingleColorMasks() {
		boolean[][] pixels = PixelArt.mask('#', "#.", ".#");

		assertTrue(pixels[0][0]);
		assertFalse(pixels[0][1]);
		assertFalse(pixels[1][0]);
		assertTrue(pixels[1][1]);
	}

	@Test
	void rejectsMalformedSpritesAndMismatchedColorLegends() {
		assertThrows(IllegalArgumentException.class,
				() -> PixelArt.mask('#', "##", "#"));
		assertThrows(IllegalArgumentException.class,
				() -> PixelArt.mask('#'));
		assertThrows(IllegalArgumentException.class,
				() -> PixelArt.colors("AB", new Color[] { Color.RED }, "AB"));
	}
}
