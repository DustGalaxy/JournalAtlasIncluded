package com.journalatlas.core;

/**
 * Immutable rendering configuration for an Atlas map.
 */
public record AtlasMapOptions(
		int radiusBlocks,
		AtlasMapStyle style,
		boolean showMemoryPins,
		boolean showTrail,
		boolean showWorldPois,
		boolean showChunkGrid,
		boolean showPlayer,
		String title,
		String subtitle) {

	public AtlasMapOptions {
		if (radiusBlocks != 64 && radiusBlocks != 128 && radiusBlocks != 256) {
			radiusBlocks = 64;
		}
		if (style == null) {
			style = AtlasMapStyle.PARCHMENT;
		}
		title = title == null ? "" : title.trim();
		subtitle = subtitle == null ? "" : subtitle.trim();
	}

	public static AtlasMapOptions defaults(String title, String subtitle) {
		return new AtlasMapOptions(64, AtlasMapStyle.PARCHMENT, true, true, true, true, true, title, subtitle);
	}
}
