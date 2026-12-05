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
}
