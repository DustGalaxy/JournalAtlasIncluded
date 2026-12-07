package com.journalatlas.core;

import java.util.Locale;

/**
 * Pure-Java coordinate, compass bearing, dimension formatting, and query matching helpers for Atlas.
 */
public final class AtlasCoords {
	public record DimensionStamp(String text, int accentColor) {
	}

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

	public static String formatPortalEquivalent(String dimId, int x, int z) {
		if (dimId == null || dimId.isBlank()) {
			return "";
		}
		String norm = dimId.trim().toLowerCase(Locale.ROOT);
		if ("minecraft:overworld".equals(norm)) {
			return "Nether: " + Math.floorDiv(x, 8) + ", " + Math.floorDiv(z, 8);
		}
		if ("minecraft:the_nether".equals(norm)) {
			return "Overworld: " + (x * 8) + ", " + (z * 8);
		}
		return "";
	}

	public static String formatRelativeDistance(int fromX, int fromZ, int toX, int toZ) {
		long dx = (long) toX - fromX;
		long dz = (long) toZ - fromZ;
		double dist = Math.hypot(dx, dz);
		if (dist < 8.0) {
			return "Here";
		}
		double angleDeg = Math.toDegrees(Math.atan2(dz, dx));
		// East (+X) is 0 deg, South (+Z) is 90 deg, West (-X) is 180 deg, North (-Z) is -90 deg
		String[] dirs = {"E", "SE", "S", "SW", "W", "NW", "N", "NE"};
		int idx = (int) Math.round(((angleDeg % 360.0) + 360.0) % 360.0 / 45.0) % 8;
		return Math.round(dist) + "m " + dirs[idx];
	}

	public static DimensionStamp formatDimensionStamp(String dimId, Integer yCoord) {
		String norm = dimId == null ? "minecraft:overworld" : dimId.trim().toLowerCase(Locale.ROOT);
		String ySuffix = yCoord != null ? " \u2022 Y=" + yCoord : "";
		if ("minecraft:overworld".equals(norm) || norm.isEmpty()) {
			return new DimensionStamp("[ \u2726 OVERWORLD" + ySuffix + " ]", 0xFF22C55E);
		}
		if ("minecraft:the_nether".equals(norm)) {
			return new DimensionStamp("[ \u2756 THE NETHER" + ySuffix + " ]", 0xFFEF4444);
		}
		if ("minecraft:the_end".equals(norm)) {
			return new DimensionStamp("[ \u2727 THE END" + ySuffix + " ]", 0xFFA855F7);
		}
		String label = formatDimensionName(dimId).toUpperCase(Locale.ROOT);
		return new DimensionStamp("[ \u25c8 " + label + ySuffix + " ]", 0xFF38BDF8);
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
