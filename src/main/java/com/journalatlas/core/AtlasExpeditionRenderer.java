package com.journalatlas.core;

import com.journalatlas.core.AtlasMapOverlay.PinKind;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Pure-Java 512x512 Expedition Map renderer summarizing all memories in a Story (or dimension)
 * along a chronological route with coordinate grid, compass rose, scale bar, and stop labels.
 */
public final class AtlasExpeditionRenderer {
	public record ExpeditionStop(String entryId, int x, int z, long createdEpochMs, PinKind kind, String label) {
	}

	private AtlasExpeditionRenderer() {
	}

	public static List<ExpeditionStop> collectStops(
			List<ScrapbookEntryMetadata> entries,
			Set<String> storyEntryIds,
			String dimensionFilter) {
		if (entries == null || entries.isEmpty()) {
			return List.of();
		}
		String normDimFilter = dimensionFilter == null ? "" : dimensionFilter.trim().toLowerCase(Locale.ROOT);
		boolean filterStory = storyEntryIds != null && !storyEntryIds.isEmpty();
		List<ExpeditionStop> stops = new ArrayList<>();

		for (ScrapbookEntryMetadata entry : entries) {
			if (entry == null) {
				continue;
			}
			String id = entry.id != null ? entry.id.trim() : "";
			if (filterStory && !storyEntryIds.contains(id)) {
				continue;
			}
			String dim = entry.extraFields != null ? entry.extraFields.getOrDefault("atlas:dim", "") : "";
			if (dim == null || dim.isBlank()) {
				dim = entry.dimension;
			}
			if (!normDimFilter.isEmpty() && (dim == null || !normDimFilter.equals(dim.trim().toLowerCase(Locale.ROOT)))) {
				continue;
			}
			Integer wx = parseIntOrNull(entry.extraFields != null ? entry.extraFields.get("atlas:x") : null);
			Integer wz = parseIntOrNull(entry.extraFields != null ? entry.extraFields.get("atlas:z") : null);
			if (wx == null || wz == null) {
				continue;
			}
			String label = entry.title != null && !entry.title.isBlank()
					? entry.title.trim()
					: (entry.caption != null ? entry.caption.trim() : "");
			stops.add(new ExpeditionStop(id, wx, wz, entry.createdEpochMs, AtlasMapOverlay.classifyPin(entry), label));
		}

		stops.sort(Comparator.comparingLong(ExpeditionStop::createdEpochMs));
		return List.copyOf(stops);
	}

	public static double totalDistanceBlocks(List<ExpeditionStop> stops) {
		if (stops == null || stops.size() < 2) {
			return 0.0;
		}
		double total = 0.0;
		for (int i = 0; i < stops.size() - 1; i++) {
			ExpeditionStop a = stops.get(i);
			ExpeditionStop b = stops.get(i + 1);
			total += Math.hypot(b.x() - a.x(), b.z() - a.z());
		}
		return total;
	}

	public static byte[] renderPng(
			List<ExpeditionStop> stops,
			AtlasMapStyle style,
			String title,
			String dimensionLabel) throws IOException {
		BufferedImage img = renderImage(stops, style, title, dimensionLabel);
		ByteArrayOutputStream out = new ByteArrayOutputStream(24576);
		ImageIO.write(img, "PNG", out);
		return out.toByteArray();
	}

	public static BufferedImage renderImage(
			List<ExpeditionStop> stops,
			AtlasMapStyle style,
			String title,
			String dimensionLabel) {
		AtlasMapStyle safeStyle = style == null ? AtlasMapStyle.PARCHMENT : style;
		List<ExpeditionStop> safeStops = stops == null ? List.of() : stops;

		int size = AtlasMapRenderer.IMAGE_SIZE;
		int border = AtlasMapRenderer.BORDER;
		int mapSize = AtlasMapRenderer.MAP_SIZE;

		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);

			// Border & map background
			Color borderBg = switch (safeStyle) {
				case PARCHMENT -> new Color(0xFFEAD9B4);
				case COLOR_ATLAS -> new Color(0xFF432C1A);
				case BLUEPRINT -> new Color(0xFF0E1D3B);
			};
			Color mapBg = switch (safeStyle) {
				case PARCHMENT -> new Color(0xFFF3E7C8);
				case COLOR_ATLAS -> new Color(0xFF1B3A4B);
				case BLUEPRINT -> new Color(0xFF0B162E);
			};
			Color gridCol = switch (safeStyle) {
				case PARCHMENT -> new Color(0x337D5A38, true);
				case COLOR_ATLAS -> new Color(0x3393C5FD, true);
				case BLUEPRINT -> new Color(0x4438BDF8, true);
			};

			g.setColor(borderBg);
			g.fillRect(0, 0, size, size);
			g.setColor(new Color(0xFF3E2918));
			g.drawRect(0, 0, size - 1, size - 1);
			g.setColor(mapBg);
			g.fillRect(border, border, mapSize, mapSize);
			g.setColor(new Color(0xFF7D5A38));
			g.drawRect(border - 1, border - 1, mapSize + 1, mapSize + 1);

			// Grid lines
			g.setColor(gridCol);
			int steps = 8;
			for (int i = 1; i < steps; i++) {
				int pos = border + (i * mapSize) / steps;
				g.drawLine(pos, border, pos, border + mapSize);
				g.drawLine(border, pos, border + mapSize, pos);
			}

			if (safeStops.isEmpty()) {
				g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
				g.setColor(safeStyle == AtlasMapStyle.PARCHMENT ? new Color(0xFF5C4028) : new Color(0xFFBAE6FD));
				String msg = "No geotagged memories in this Story yet";
				FontMetrics fm = g.getFontMetrics();
				g.drawString(msg, (size - fm.stringWidth(msg)) / 2, size / 2);
				AtlasMapRenderer.drawCompassRose(g, size - border - 34, border + 38, safeStyle);
				AtlasMapRenderer.drawTitleCartouche(g, title, dimensionLabel, safeStyle);
				return img;
			}

			int minX = safeStops.stream().mapToInt(ExpeditionStop::x).min().orElse(0);
			int maxX = safeStops.stream().mapToInt(ExpeditionStop::x).max().orElse(0);
			int minZ = safeStops.stream().mapToInt(ExpeditionStop::z).min().orElse(0);
			int maxZ = safeStops.stream().mapToInt(ExpeditionStop::z).max().orElse(0);

			int span = Math.max(64, Math.max(maxX - minX, maxZ - minZ));
			int paddedSpan = (int) Math.ceil(span * 1.28);
			double centerX = (minX + maxX) / 2.0;
			double centerZ = (minZ + maxZ) / 2.0;
			double worldMinX = centerX - paddedSpan / 2.0;
			double worldMinZ = centerZ - paddedSpan / 2.0;

			// Route polyline
			g.setClip(border, border, mapSize, mapSize);
			if (safeStops.size() >= 2) {
				g.setStroke(new BasicStroke(
						2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1.0f, new float[]{8.0f, 5.0f}, 0.0f));
				for (int i = 0; i < safeStops.size() - 1; i++) {
					ExpeditionStop a = safeStops.get(i);
					ExpeditionStop b = safeStops.get(i + 1);
					int px1 = border + (int) Math.round(((a.x() - worldMinX) / paddedSpan) * mapSize);
					int py1 = border + (int) Math.round(((a.z() - worldMinZ) / paddedSpan) * mapSize);
					int px2 = border + (int) Math.round(((b.x() - worldMinX) / paddedSpan) * mapSize);
					int py2 = border + (int) Math.round(((b.z() - worldMinZ) / paddedSpan) * mapSize);
					g.setColor(new Color(0x88000000, true));
					g.drawLine(px1 + 1, py1 + 1, px2 + 1, py2 + 1);
					g.setColor(new Color(0xFFE11D48));
					g.drawLine(px1, py1, px2, py2);
				}
				g.setStroke(new BasicStroke(1.0f));
			}

			// Stop markers
			for (int i = 0; i < safeStops.size(); i++) {
				ExpeditionStop stop = safeStops.get(i);
				int px = border + (int) Math.round(((stop.x() - worldMinX) / paddedSpan) * mapSize);
				int py = border + (int) Math.round(((stop.z() - worldMinZ) / paddedSpan) * mapSize);
				Color fill = switch (stop.kind()) {
					case FAVORITE -> new Color(0xFFFACC15);
					case DEATH -> new Color(0xFFEF4444);
					case ACHIEVEMENT -> new Color(0xFFF59E0B);
					case CLUTCH -> new Color(0xFFFB923C);
					case MEMORY -> new Color(0xFF38BDF8);
				};
				if (i == 0) {
					GeneralPath startFlag = new GeneralPath();
					startFlag.moveTo(px, py - 8);
					startFlag.lineTo(px + 9, py - 5);
					startFlag.lineTo(px, py - 2);
					startFlag.closePath();
					g.setColor(new Color(0xFF22C55E));
					g.fill(startFlag);
				}
				g.setColor(fill);
				g.fillOval(px - 5, py - 5, 10, 10);
				g.setColor(new Color(0xFF1E1B18));
				g.drawOval(px - 5, py - 5, 10, 10);

				if (i < 12) {
					g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
					String tag = (i + 1) + (stop.label().isBlank() ? "" : " " + truncate(stop.label(), 12));
					int tw = g.getFontMetrics().stringWidth(tag);
					g.setColor(new Color(0xE61E1B18, true));
					g.fillRoundRect(px + 6, py - 16, tw + 10, 20, 6, 6);
					g.setColor(Color.WHITE);
					g.drawString(tag, px + 11, py - 1);
				}
			}

			AtlasMapRenderer.drawCompassRose(g, size - border - 34, border + 38, safeStyle);
			AtlasMapRenderer.drawScaleBar(g, border + 14, size - border - 16, Math.max(64, paddedSpan / 2), safeStyle);
			g.setClip(null);

			long dist = Math.round(totalDistanceBlocks(safeStops));
			String summary = safeStops.size() + " stops - " + dist + "m"
					+ (dimensionLabel != null && !dimensionLabel.isBlank() ? " - " + dimensionLabel : "");
			AtlasMapRenderer.drawTitleCartouche(g, title, summary, safeStyle);
		} finally {
			g.dispose();
		}
		return img;
	}

	private static String truncate(String s, int max) {
		return s.length() <= max ? s : s.substring(0, max - 2) + "..";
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
