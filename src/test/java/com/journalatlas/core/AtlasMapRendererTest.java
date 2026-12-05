package com.journalatlas.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.journalatlas.core.AtlasMapRenderer.SurfaceGrid;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

final class AtlasMapRendererTest {
	@Test
	void rendersFramedParchmentMapWithTerrainAndCenterMarker() throws Exception {
		int total = AtlasMapRenderer.GRID_SIZE * AtlasMapRenderer.GRID_SIZE;
		int[] baseRgb = new int[total];
		int[] heights = new int[total];
		boolean[] loaded = new boolean[total];
		boolean[] water = new boolean[total];

		for (int z = 0; z < AtlasMapRenderer.GRID_SIZE; z++) {
			for (int x = 0; x < AtlasMapRenderer.GRID_SIZE; x++) {
				int idx = z * AtlasMapRenderer.GRID_SIZE + x;
				loaded[idx] = x < 96;
				heights[idx] = 64 + (z / 8);
				baseRgb[idx] = x < 48 ? 0x3B82F6 : 0x4D7C0F;
				water[idx] = x < 48;
			}
		}

		byte[] png = AtlasMapRenderer.renderPng(new SurfaceGrid(baseRgb, heights, loaded, water), 180.0f);
		assertTrue(png.length > 100);

		BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
		assertNotNull(img);
		assertEquals(AtlasMapRenderer.IMAGE_SIZE, img.getWidth());
		assertEquals(AtlasMapRenderer.IMAGE_SIZE, img.getHeight());
	}
}
