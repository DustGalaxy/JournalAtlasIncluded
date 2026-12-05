package com.journalatlas.core;

import java.util.Locale;

/**
 * Pure-Java coordinate, compass bearing, dimension formatting, and query matching helpers for Atlas.
 */
public final class AtlasCoords {
	private static final String[] CARDINALS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

	private AtlasCoords() {
	}

	public static String cardinalFromYaw(float yawDeg) {
		float normalized = ((yawDeg % 360.0f) + 360.0f) % 360.0f;
		int index = Math.round(normalized / 45.0f) % 8;
		return CARDINALS[index];
	}

	public static String formatBlockPos(int x, int y, int z) {
		return x + ", " + y + ", " + z;
	}

	public static String formatDimensionName(String rawDim) {
		if (rawDim == null || rawDim.isBlank()) {
			return "Overworld";
		}
		int colon = rawDim.indexOf(':');
		String path = colon >= 0 ? rawDim.substring(colon + 1) : rawDim;
		String clean = path.replace("the_", "").replace('_', ' ').trim();
		if (clean.isEmpty()) {
			return rawDim;
		}
		StringBuilder sb = new StringBuilder();
		for (String part : clean.split("\\s+")) {
			if (!sb.isEmpty()) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				sb.append(part.substring(1));
			}
		}
		return sb.toString();
	}

	public static boolean matchesTimelineQuery(
			String dimension,
			String xStr,
			String zStr,
			String facing,
			String queryToken) {
		if (queryToken == null || queryToken.isBlank()) {
			return false;
		}
		String q = queryToken.trim().toLowerCase(Locale.ROOT);
		if (q.startsWith("@")) {
			q = q.substring(1).trim();
		}
		if (q.isEmpty()) {
			return false;
		}
		if (dimension != null && dimension.toLowerCase(Locale.ROOT).contains(q)) {
			return true;
		}
		String prettyDim = formatDimensionName(dimension).toLowerCase(Locale.ROOT);
		if (prettyDim.contains(q)) {
			return true;
		}
		if (facing != null && facing.toLowerCase(Locale.ROOT).equals(q)) {
			return true;
		}
		if (xStr != null && zStr != null && !xStr.isBlank() && !zStr.isBlank()) {
			String coords = (xStr + "," + zStr).toLowerCase(Locale.ROOT);
			if (coords.contains(q) || xStr.equals(q) || zStr.equals(q)) {
				return true;
			}
		}
		return false;
	}
}
