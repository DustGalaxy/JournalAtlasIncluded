package com.journalatlas.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.journalatlas.core.AtlasExpeditionRenderer.ExpeditionStop;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

final class AtlasExpeditionRendererTest {
	@Test
	void collectsStoryStopsComputesDistanceAndRendersHdChart() throws Exception {
		ScrapbookEntryMetadata e1 = entry("e1", 100L, "minecraft:overworld", 0, 0, "Camp");
		ScrapbookEntryMetadata e2 = entry("e2", 200L, "minecraft:overworld", 300, 400, "Peak");
		ScrapbookEntryMetadata eOther = entry("e3", 150L, "minecraft:overworld", 999, 999, "Other Story");

		List<ExpeditionStop> stops = AtlasExpeditionRenderer.collectStops(
				List.of(e2, eOther, e1), Set.of("e1", "e2"), "minecraft:overworld");
		assertEquals(2, stops.size());
		assertEquals("e1", stops.get(0).entryId());
		assertEquals("e2", stops.get(1).entryId());
		assertEquals(500.0, AtlasExpeditionRenderer.totalDistanceBlocks(stops), 0.01);

		byte[] png = AtlasExpeditionRenderer.renderPng(
				stops, AtlasMapStyle.COLOR_ATLAS, "Mountain Trek", "Overworld");
		BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
		assertNotNull(img);
		assertEquals(AtlasMapRenderer.IMAGE_SIZE, img.getWidth());
		assertEquals(AtlasMapRenderer.IMAGE_SIZE, img.getHeight());

		// Empty state renders cleanly without throwing
		BufferedImage empty = AtlasExpeditionRenderer.renderImage(
				List.of(), AtlasMapStyle.BLUEPRINT, "Empty", "Overworld");
		assertEquals(AtlasMapRenderer.IMAGE_SIZE, empty.getWidth());
		assertTrue(png.length > 500);
	}

	private static ScrapbookEntryMetadata entry(
			String id, long epoch, String dim, int x, int z, String title) {
		ScrapbookEntryMetadata e = new ScrapbookEntryMetadata();
		e.id = id;
		e.createdEpochMs = epoch;
		e.dimension = dim;
		e.title = title;
		e.extraFields.put("atlas:dim", dim);
		e.extraFields.put("atlas:x", Integer.toString(x));
		e.extraFields.put("atlas:z", Integer.toString(z));
		return e;
	}
}
