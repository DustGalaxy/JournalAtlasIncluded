package com.journalatlas.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class AtlasCoordsTest {
	@Test
	void computesCardinalDirectionsFromYaw() {
		assertEquals("S", AtlasCoords.cardinalFromYaw(0.0f));
		assertEquals("W", AtlasCoords.cardinalFromYaw(90.0f));
		assertEquals("N", AtlasCoords.cardinalFromYaw(180.0f));
		assertEquals("N", AtlasCoords.cardinalFromYaw(-180.0f));
		assertEquals("E", AtlasCoords.cardinalFromYaw(270.0f));
		assertEquals("NE", AtlasCoords.cardinalFromYaw(-135.0f));
	}

	@Test
	void formatsDimensionsAndMatchesTimelineQueries() {
		assertEquals("Nether", AtlasCoords.formatDimensionName("minecraft:the_nether"));
		assertEquals("End", AtlasCoords.formatDimensionName("minecraft:the_end"));
		assertEquals("Overworld", AtlasCoords.formatDimensionName("minecraft:overworld"));

		assertTrue(AtlasCoords.matchesTimelineQuery("minecraft:the_nether", "-120", "450", "NW", "@nether"));
		assertTrue(AtlasCoords.matchesTimelineQuery("minecraft:the_nether", "-120", "450", "NW", "-120"));
		assertTrue(AtlasCoords.matchesTimelineQuery("minecraft:the_nether", "-120", "450", "NW", "nw"));
		assertFalse(AtlasCoords.matchesTimelineQuery("minecraft:overworld", "10", "20", "S", "@end"));
	}

	@Test
	void convertsPortalCoordinatesAndRelativeDistance() {
		assertEquals("Nether: 10, -20", AtlasCoords.formatPortalEquivalent("minecraft:overworld", 80, -160));
		assertEquals("Overworld: 80, -160", AtlasCoords.formatPortalEquivalent("minecraft:the_nether", 10, -20));
		assertEquals("", AtlasCoords.formatPortalEquivalent("minecraft:the_end", 10, 10));

		assertEquals("Here", AtlasCoords.formatRelativeDistance(100, 100, 103, 104));
		assertEquals("100m E", AtlasCoords.formatRelativeDistance(0, 0, 100, 0));
		assertEquals("141m NE", AtlasCoords.formatRelativeDistance(0, 100, 100, 0));
	}

	@Test
	void formatsDimensionPostalStamps() {
		assertTrue(AtlasCoords.formatDimensionStamp("minecraft:overworld", 64).text().contains("OVERWORLD"));
		assertTrue(AtlasCoords.formatDimensionStamp("minecraft:overworld", 64).text().contains("Y=64"));
		assertTrue(AtlasCoords.formatDimensionStamp("minecraft:the_nether", null).text().contains("THE NETHER"));
		assertEquals(0xFFA855F7, AtlasCoords.formatDimensionStamp("minecraft:the_end", 42).accentColor());
	}
}
