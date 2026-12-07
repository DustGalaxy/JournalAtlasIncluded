package com.journalatlas.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.journalatlas.core.AtlasMapOverlay.MemoryPin;
import com.journalatlas.core.AtlasMapOverlay.PinKind;
import com.journalatlas.core.AtlasMapOverlay.PoiKind;
import com.journalatlas.core.AtlasMapOverlay.WorldPoi;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.util.List;
import org.junit.jupiter.api.Test;

final class AtlasMapOverlayTest {
	@Test
	void collectsFiltersClassifiesAndSortsMemoryPins() {
		ScrapbookEntryMetadata fav = entry("fav", 200L, "minecraft:overworld", 110, 190, true, List.of());
		ScrapbookEntryMetadata death = entry("death", 100L, "minecraft:overworld", 95, 205, false, List.of("auto", "death"));
		ScrapbookEntryMetadata ach = entry("ach", 300L, "minecraft:overworld", 100, 200, false, List.of("advancement"));
		ScrapbookEntryMetadata clutch = entry("clutch", 250L, "minecraft:overworld", 102, 198, false, List.of("clutch"));
		ScrapbookEntryMetadata wrongDim = entry("nether", 50L, "minecraft:the_nether", 100, 200, false, List.of());
		ScrapbookEntryMetadata outOfBounds = entry("far", 60L, "minecraft:overworld", 500, 500, false, List.of());

		List<MemoryPin> pins = AtlasMapOverlay.collectMemoryPins(
				List.of(fav, death, ach, clutch, wrongDim, outOfBounds),
				"minecraft:overworld",
				100,
				200,
				128);

		assertEquals(4, pins.size());
		assertEquals(PinKind.DEATH, pins.get(0).kind());
		assertEquals(PinKind.FAVORITE, pins.get(1).kind());
		assertEquals(PinKind.CLUTCH, pins.get(2).kind());
		assertEquals(PinKind.ACHIEVEMENT, pins.get(3).kind());
		assertEquals(100L, pins.get(0).createdEpochMs());
		assertEquals(300L, pins.get(3).createdEpochMs());

		// Variable blocksPerCell = 4 (256m radius) captures distant memory at (500, 500)
		List<MemoryPin> widePins = AtlasMapOverlay.collectMemoryPins(
				List.of(outOfBounds), "minecraft:overworld", 300, 300, 128, 4);
		assertEquals(1, widePins.size());
	}

	@Test
	void deduplicatesNearbyPortalsWhileKeepingNamedBanners() {
		List<WorldPoi> raw = List.of(
				new WorldPoi(20, 20, PoiKind.NETHER_PORTAL, 0xA855F7, "Portal"),
				new WorldPoi(21, 20, PoiKind.NETHER_PORTAL, 0xA855F7, "Portal"),
				new WorldPoi(22, 20, PoiKind.NETHER_PORTAL, 0xA855F7, "Portal"),
				new WorldPoi(80, 80, PoiKind.NETHER_PORTAL, 0xA855F7, "Portal"),
				new WorldPoi(21, 22, PoiKind.BANNER, 0xDC2626, "Home"),
				new WorldPoi(22, 22, PoiKind.BANNER, 0x2563EB, "Storage"));

		List<WorldPoi> deduped = AtlasMapOverlay.deduplicatePois(raw, 6);
		assertEquals(4, deduped.size());
		assertEquals(PoiKind.NETHER_PORTAL, deduped.get(0).kind());
		assertEquals(PoiKind.NETHER_PORTAL, deduped.get(1).kind());
		assertEquals(PoiKind.BANNER, deduped.get(2).kind());
		assertEquals(PoiKind.BANNER, deduped.get(3).kind());
	}

	private static ScrapbookEntryMetadata entry(
			String title,
			long epochMs,
			String dim,
			int x,
			int z,
			boolean favorite,
			List<String> tags) {
		ScrapbookEntryMetadata e = new ScrapbookEntryMetadata();
		e.title = title;
		e.createdEpochMs = epochMs;
		e.dimension = dim;
		e.favorite = favorite;
		e.tags.addAll(tags);
		e.extraFields.put("atlas:dim", dim);
		e.extraFields.put("atlas:x", Integer.toString(x));
		e.extraFields.put("atlas:z", Integer.toString(z));
		return e;
	}
}
