package com.journalatlas.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.journalatlas.core.AtlasMapOverlay.MemoryPin;
import com.journalatlas.core.AtlasMapOverlay.OverlayData;
import com.journalatlas.core.AtlasMapOverlay.PinKind;
import com.journalatlas.core.AtlasMapOverlay.PoiKind;
import com.journalatlas.core.AtlasMapOverlay.WorldPoi;
import com.journalatlas.core.AtlasMapRenderer.SurfaceGrid;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.List;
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

		OverlayData overlay = new OverlayData(
				List.of(
						new MemoryPin(24, 24, 100L, PinKind.MEMORY, "Start"),
						new MemoryPin(88, 72, 200L, PinKind.FAVORITE, "Base")),
				List.of(
						new WorldPoi(40, 64, PoiKind.NETHER_PORTAL, 0xA855F7, "Portal"),
						new WorldPoi(90, 40, PoiKind.BANNER, 0xDC2626, "Outpost")));
		BufferedImage withOverlay = AtlasMapRenderer.renderImage(
				new SurfaceGrid(baseRgb, heights, loaded, water), 180.0f, overlay);
		int diffPixels = 0;
		for (int y = 0; y < AtlasMapRenderer.IMAGE_SIZE; y++) {
			for (int x = 0; x < AtlasMapRenderer.IMAGE_SIZE; x++) {
				if (img.getRGB(x, y) != withOverlay.getRGB(x, y)) {
					diffPixels++;
				}
			}
		}
		assertTrue(diffPixels > 40, "Expected memory pins, dashed trail, and POIs to draw distinct pixels");

		for (AtlasMapStyle style : AtlasMapStyle.values()) {
			BufferedImage styled = AtlasMapRenderer.renderImage(
					new SurfaceGrid(baseRgb, heights, loaded, water),
					90.0f,
					overlay,
					new AtlasMapOptions(128, style, true, true, true, true, true, "Test", "Sub"));
			assertEquals(AtlasMapRenderer.IMAGE_SIZE, styled.getWidth());
			assertEquals(AtlasMapRenderer.IMAGE_SIZE, styled.getHeight());
		}
	}
}
