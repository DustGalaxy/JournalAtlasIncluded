package com.journalatlas.core;

/**
 * Visual cartographic styles for Atlas maps.
 */
public enum AtlasMapStyle {
	PARCHMENT("parchment", "journal_atlas.style.parchment"),
	COLOR_ATLAS("color_atlas", "journal_atlas.style.color_atlas"),
	BLUEPRINT("blueprint", "journal_atlas.style.blueprint");

	private final String id;
	private final String translationKey;

	AtlasMapStyle(String id, String translationKey) {
		this.id = id;
		this.translationKey = translationKey;
	}

	public String id() {
		return this.id;
	}

	public String translationKey() {
		return this.translationKey;
	}

	public static AtlasMapStyle fromId(String id) {
		if (id != null) {
			String norm = id.trim();
			for (AtlasMapStyle style : values()) {
				if (style.id.equalsIgnoreCase(norm)) {
					return style;
				}
			}
		}
		return PARCHMENT;
	}
}
