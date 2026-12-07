package com.journalatlas.core;

import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java data model and collectors for Atlas map overlays:
 * memory pins from Journal Included, chronological adventure trails, and world POIs.
 */
public final class AtlasMapOverlay {
	public enum PinKind {
		MEMORY,
		FAVORITE,
		DEATH,
		ACHIEVEMENT,
		CLUTCH
	}

	public enum PoiKind {
		BANNER,
		NETHER_PORTAL
	}

	public record MemoryPin(String entryId, int gridX, int gridZ, long createdEpochMs, PinKind kind, String label) {
		public MemoryPin(int gridX, int gridZ, long createdEpochMs, PinKind kind, String label) {
			this("", gridX, gridZ, createdEpochMs, kind, label);
		}
	}

	public record WorldPoi(int gridX, int gridZ, PoiKind kind, int colorRgb, String label) {
	}

	public record OverlayData(List<MemoryPin> memoryPins, List<WorldPoi> worldPois) {
		public static final OverlayData EMPTY = new OverlayData(List.of(), List.of());

		public OverlayData {
			memoryPins = memoryPins == null ? List.of() : List.copyOf(memoryPins);
			worldPois = worldPois == null ? List.of() : List.copyOf(worldPois);
		}
	}

	private AtlasMapOverlay() {
	}

	/**
	 * Filters Journal Included entries matching {@code currentDim} within the
	 * {@code gridSize × gridSize} square centered on ({@code centerX}, {@code centerZ}),
	 * classifies their pin kind, and returns them sorted chronologically ascending.
	 */
	public static List<MemoryPin> collectMemoryPins(
			List<ScrapbookEntryMetadata> entries,
			String currentDim,
			int centerX,
			int centerZ,
			int gridSize) {
		return collectMemoryPins(entries, currentDim, centerX, centerZ, gridSize, 1);
	}

	public static List<MemoryPin> collectMemoryPins(
			List<ScrapbookEntryMetadata> entries,
			String currentDim,
			int centerX,
			int centerZ,
			int gridSize,
			int blocksPerCell) {
		if (entries == null || entries.isEmpty() || gridSize <= 0) {
			return List.of();
		}
		int step = Math.max(1, blocksPerCell);
		String normCurrentDim = normalizeDim(currentDim);
		int halfBlocks = (gridSize * step) / 2;
		int minX = centerX - halfBlocks;
		int minZ = centerZ - halfBlocks;
		List<MemoryPin> pins = new ArrayList<>();

		for (ScrapbookEntryMetadata entry : entries) {
			if (entry == null) {
				continue;
			}
			String entryDim = entry.extraFields != null
					? entry.extraFields.getOrDefault("atlas:dim", "")
					: "";
			if (entryDim == null || entryDim.isBlank()) {
				entryDim = entry.dimension;
			}
			if (!normCurrentDim.equals(normalizeDim(entryDim))) {
				continue;
			}
			Integer wx = parseIntOrNull(entry.extraFields != null ? entry.extraFields.get("atlas:x") : null);
			Integer wz = parseIntOrNull(entry.extraFields != null ? entry.extraFields.get("atlas:z") : null);
			if (wx == null || wz == null) {
				continue;
			}
			int gx = Math.floorDiv(wx - minX, step);
			int gz = Math.floorDiv(wz - minZ, step);
			if (gx < 0 || gx >= gridSize || gz < 0 || gz >= gridSize) {
				continue;
			}
			PinKind kind = classifyPin(entry);
			String label = entry.title != null && !entry.title.isBlank()
					? entry.title.trim()
					: (entry.caption != null ? entry.caption.trim() : "");
			String id = entry.id != null ? entry.id.trim() : "";
			pins.add(new MemoryPin(id, gx, gz, entry.createdEpochMs, kind, label));
		}

		pins.sort(Comparator.comparingLong(MemoryPin::createdEpochMs));
		return List.copyOf(pins);
	}

	/**
	 * Collapses nearby {@link PoiKind#NETHER_PORTAL} blocks within {@code minBlockDistance}
	 * into a single portal marker while preserving distinct {@link PoiKind#BANNER} markers.
	 */
	public static List<WorldPoi> deduplicatePois(List<WorldPoi> raw, int minBlockDistance) {
		if (raw == null || raw.isEmpty()) {
			return List.of();
		}
		int maxDistSq = Math.max(0, minBlockDistance) * Math.max(0, minBlockDistance);
		List<WorldPoi> out = new ArrayList<>();
		for (WorldPoi poi : raw) {
			if (poi == null) {
				continue;
			}
			if (poi.kind() == PoiKind.BANNER) {
				out.add(poi);
				continue;
			}
			boolean duplicate = false;
			for (WorldPoi existing : out) {
				if (existing.kind() == PoiKind.NETHER_PORTAL) {
					int dx = existing.gridX() - poi.gridX();
					int dz = existing.gridZ() - poi.gridZ();
					if (dx * dx + dz * dz <= maxDistSq) {
						duplicate = true;
						break;
					}
				}
			}
			if (!duplicate) {
				out.add(poi);
			}
		}
		return List.copyOf(out);
	}

	public static PinKind classifyPin(ScrapbookEntryMetadata entry) {
		if (entry == null) {
			return PinKind.MEMORY;
		}
		if (entry.favorite) {
			return PinKind.FAVORITE;
		}
		if (entry.tags != null) {
			for (String tag : entry.tags) {
				if (tag == null) {
					continue;
				}
				String t = tag.trim().toLowerCase(Locale.ROOT);
				if ("death".equals(t)) {
					return PinKind.DEATH;
				}
				if ("advancement".equals(t) || "boss".equals(t) || "raid".equals(t)) {
					return PinKind.ACHIEVEMENT;
				}
				if ("clutch".equals(t)) {
					return PinKind.CLUTCH;
				}
			}
		}
		return PinKind.MEMORY;
	}

	private static String normalizeDim(String dim) {
		if (dim == null || dim.isBlank()) {
			return "minecraft:overworld";
		}
		return dim.trim().toLowerCase(Locale.ROOT);
	}

	private static Integer parseIntOrNull(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return Integer.parseInt(raw.trim());
		} catch (NumberFormatException ex) {
			return null;
		}
	}
}
