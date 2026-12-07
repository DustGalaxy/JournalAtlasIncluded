package com.journalatlas.core;

import com.journalatlas.core.AtlasMapOverlay.MemoryPin;
import com.journalatlas.core.AtlasMapOverlay.OverlayData;
import com.journalatlas.core.AtlasMapOverlay.PinKind;
import com.journalatlas.core.AtlasMapOverlay.PoiKind;
import com.journalatlas.core.AtlasMapOverlay.WorldPoi;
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
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Pure-Java HD (512x512) cartographic top-down map renderer supporting 3 visual styles
 * (Parchment, Color Atlas, Blueprint), water bathymetry, relief shading, compass rose,
 * scale bar, title cartouche, memory pins, adventure trail, and world POIs.
 */
public final class AtlasMapRenderer {
	public static final int GRID_SIZE = 128;
	public static final int IMAGE_SIZE = 512;
	public static final int BORDER = 40;
	public static final int MAP_SIZE = IMAGE_SIZE - BORDER * 2; // 432

	private static final int PARCHMENT_A = 0xFFE6D6B0;
	private static final int PARCHMENT_B = 0xFFD9C598;
	private static final int FRAME_DARK = 0xFF3E2918;
	private static final int FRAME_BRASS = 0xFFD4A34A;
	private static final int FRAME_INNER = 0xFF7D5A38;

	public record SurfaceGrid(int[] baseRgb, int[] heights, boolean[] loaded, boolean[] water, int[] waterDepth) {
		public SurfaceGrid {
			int expected = GRID_SIZE * GRID_SIZE;
			if (baseRgb == null || baseRgb.length != expected
					|| heights == null || heights.length != expected
					|| loaded == null || loaded.length != expected
					|| water == null || water.length != expected) {
				throw new IllegalArgumentException("All grid arrays must have length " + expected);
			}
			if (waterDepth == null || waterDepth.length != expected) {
				waterDepth = new int[expected];
				for (int i = 0; i < expected; i++) {
					waterDepth[i] = water[i] ? 3 : 0;
				}
			}
		}

		public SurfaceGrid(int[] baseRgb, int[] heights, boolean[] loaded, boolean[] water) {
			this(baseRgb, heights, loaded, water, null);
		}
	}

	private AtlasMapRenderer() {
	}

	public static byte[] renderPng(SurfaceGrid grid, float playerYawDeg) throws IOException {
		return renderPng(grid, playerYawDeg, OverlayData.EMPTY, AtlasMapOptions.defaults("", ""));
	}

	public static byte[] renderPng(SurfaceGrid grid, float playerYawDeg, OverlayData overlay) throws IOException {
		return renderPng(grid, playerYawDeg, overlay, AtlasMapOptions.defaults("", ""));
	}

	public static byte[] renderPng(
			SurfaceGrid grid,
			float playerYawDeg,
			OverlayData overlay,
			AtlasMapOptions options) throws IOException {
		BufferedImage img = renderImage(grid, playerYawDeg, overlay, options);
		ByteArrayOutputStream out = new ByteArrayOutputStream(32768);
		ImageIO.write(img, "PNG", out);
		return out.toByteArray();
	}

	public static BufferedImage renderImage(SurfaceGrid grid, float playerYawDeg) {
		return renderImage(grid, playerYawDeg, OverlayData.EMPTY, AtlasMapOptions.defaults("", ""));
	}

	public static BufferedImage renderImage(SurfaceGrid grid, float playerYawDeg, OverlayData overlay) {
		return renderImage(grid, playerYawDeg, overlay, AtlasMapOptions.defaults("", ""));
	}

	public static BufferedImage renderImage(
			SurfaceGrid grid,
			float playerYawDeg,
			OverlayData overlay,
			AtlasMapOptions options) {
		OverlayData safeOverlay = overlay == null ? OverlayData.EMPTY : overlay;
		AtlasMapOptions opts = options == null ? AtlasMapOptions.defaults("", "") : options;
		AtlasMapStyle style = opts.style();

		BufferedImage img = new BufferedImage(IMAGE_SIZE, IMAGE_SIZE, BufferedImage.TYPE_INT_ARGB);

		// 1. Precompute 128x128 styled terrain colors
		int[] cellRgb = new int[GRID_SIZE * GRID_SIZE];
		for (int gz = 0; gz < GRID_SIZE; gz++) {
			for (int gx = 0; gx < GRID_SIZE; gx++) {
				int idx = gz * GRID_SIZE + gx;
				cellRgb[idx] = computeStyledCellColor(grid, gx, gz, idx, style, opts.showChunkGrid());
			}
		}

		// 2. Render frame + scaled HD terrain + subtle grain & vignette
		for (int y = 0; y < IMAGE_SIZE; y++) {
			for (int x = 0; x < IMAGE_SIZE; x++) {
				if (x >= BORDER && x < IMAGE_SIZE - BORDER && y >= BORDER && y < IMAGE_SIZE - BORDER) {
					int mx = x - BORDER;
					int my = y - BORDER;
					int gx = Math.min(GRID_SIZE - 1, (mx * GRID_SIZE) / MAP_SIZE);
					int gz = Math.min(GRID_SIZE - 1, (my * GRID_SIZE) / MAP_SIZE);
					int col = cellRgb[gz * GRID_SIZE + gx];
					if (opts.showChunkGrid()) {
						int nextGx = Math.min(GRID_SIZE - 1, ((mx + 1) * GRID_SIZE) / MAP_SIZE);
						int nextGz = Math.min(GRID_SIZE - 1, ((my + 1) * GRID_SIZE) / MAP_SIZE);
						boolean chunkEdge = ((gx % 16 == 0) && mx == (gx * MAP_SIZE) / GRID_SIZE)
								|| ((gz % 16 == 0) && my == (gz * MAP_SIZE) / GRID_SIZE)
								|| (nextGx != gx && (nextGx % 16 == 0))
								|| (nextGz != gz && (nextGz % 16 == 0));
						if (chunkEdge) {
							col = blendRgb(col, style == AtlasMapStyle.BLUEPRINT ? 0xFF38BDF8 : 0xFF3F2B1A,
									style == AtlasMapStyle.BLUEPRINT ? 0.30 : 0.14);
						}
					}
					if (style == AtlasMapStyle.PARCHMENT) {
						double edgeDist = Math.min(Math.min(mx, MAP_SIZE - 1 - mx), Math.min(my, MAP_SIZE - 1 - my)) / 28.0;
						if (edgeDist < 1.0) {
							col = blendRgb(col, 0xFF6B4C2E, (1.0 - edgeDist) * 0.22);
						}
					}
					img.setRGB(x, y, col);
				} else {
					img.setRGB(x, y, computeBorderPixel(x, y, style));
				}
			}
		}

		Graphics2D g = img.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);

			drawFrameOrnaments(g, style);

			g.setClip(BORDER, BORDER, MAP_SIZE, MAP_SIZE);

			// 3. Adventure trail
			List<MemoryPin> pins = safeOverlay.memoryPins();
			if (opts.showTrail() && opts.showMemoryPins() && pins.size() >= 2) {
				drawDashedTrailHd(g, pins);
			}

			// 4. World POIs (named banners & Nether portals)
			if (opts.showWorldPois()) {
				for (WorldPoi poi : safeOverlay.worldPois()) {
					drawWorldPoiHd(g, cellToMapX(poi.gridX()), cellToMapY(poi.gridZ()), poi);
				}
			}

			// 5. Memory pins + index badges
			if (opts.showMemoryPins()) {
				for (int i = 0; i < pins.size(); i++) {
					MemoryPin pin = pins.get(i);
					int px = cellToMapX(pin.gridX());
					int py = cellToMapY(pin.gridZ());
					drawMemoryPinHd(g, px, py, pin.kind());
					if (opts.showTrail() && pins.size() >= 2 && i < 9) {
						drawIndexBadge(g, px + 7, py - 9, Integer.toString(i + 1));
					}
				}
			}

			// 6. Centered player pin + facing arrow
			if (opts.showPlayer()) {
				drawPlayerArrowHd(g, IMAGE_SIZE / 2, IMAGE_SIZE / 2, playerYawDeg);
			}

			// 7. Compass rose & scale bar inside map viewport
			drawCompassRose(g, IMAGE_SIZE - BORDER - 34, BORDER + 38, style);
			drawScaleBar(g, BORDER + 14, IMAGE_SIZE - BORDER - 16, opts.radiusBlocks(), style);

			g.setClip(null);

			// 8. Title cartouche & subtitle in borders
			drawTitleCartouche(g, opts.title(), opts.subtitle(), style);
		} finally {
			g.dispose();
		}
		return img;
	}

	public static int cellToMapX(int gx) {
		return BORDER + (int) Math.round(((gx + 0.5) * MAP_SIZE) / GRID_SIZE);
	}

	public static int cellToMapY(int gz) {
		return BORDER + (int) Math.round(((gz + 0.5) * MAP_SIZE) / GRID_SIZE);
	}

	private static int computeStyledCellColor(
			SurfaceGrid grid,
			int gx,
			int gz,
			int idx,
			AtlasMapStyle style,
			boolean showChunkGrid) {
		if (!grid.loaded()[idx]) {
			if (style == AtlasMapStyle.BLUEPRINT) {
				return ((gx + gz) & 3) == 0 ? 0xFF13264A : 0xFF0F1D3A;
			}
			return ((gx + gz) & 3) == 0 ? PARCHMENT_B : PARCHMENT_A;
		}

		int rgb = grid.baseRgb()[idx] & 0x00FFFFFF;
		if (rgb == 0) {
			rgb = 0x6B8E4E;
		}
		int height = grid.heights()[idx];
		boolean isWater = grid.water()[idx];
		int depth = grid.waterDepth()[idx];

		// North-west directional relief shading
		double shade = 1.0;
		if (gz > 0 && grid.loaded()[(gz - 1) * GRID_SIZE + gx]) {
			int diffN = height - grid.heights()[(gz - 1) * GRID_SIZE + gx];
			int diffW = gx > 0 && grid.loaded()[gz * GRID_SIZE + (gx - 1)]
					? height - grid.heights()[gz * GRID_SIZE + (gx - 1)]
					: 0;
			int relief = diffN * 2 + diffW;
			if (relief > 0) {
				shade = Math.min(1.20, 1.0 + relief * 0.045);
			} else if (relief < 0) {
				shade = Math.max(0.76, 1.0 + relief * 0.045);
			}
		}

		if (isWater) {
			int baseWater = switch (style) {
				case PARCHMENT -> depth <= 2 ? 0x9CB9B6 : (depth <= 6 ? 0x6F939C : 0x4E6E7C);
				case COLOR_ATLAS -> depth <= 2 ? 0x38BDF8 : (depth <= 6 ? 0x2563EB : 0x1E3A8A);
				case BLUEPRINT -> depth <= 2 ? 0x1D4ED8 : 0x172554;
			};
			rgb = blendRgb(0xFF000000 | rgb, 0xFF000000 | baseWater, 0.72) & 0x00FFFFFF;
			if (depth <= 1 && hasLandNeighbor(grid, gx, gz)) {
				rgb = blendRgb(0xFF000000 | rgb, style == AtlasMapStyle.BLUEPRINT ? 0xFF7DD3FC : 0xFFE0F2FE, 0.35) & 0x00FFFFFF;
			}
			shade *= ((gx + gz) & 1) == 0 ? 0.97 : 1.03;
		} else {
			if (style == AtlasMapStyle.PARCHMENT) {
				// Warm sepia tint + topographic contour line every 10 blocks
				rgb = blendRgb(0xFF000000 | rgb, 0xFFD6BC8B, 0.34) & 0x00FFFFFF;
				if (Math.floorMod(height, 10) == 0 && hasLowerNeighbor(grid, gx, gz, height)) {
					shade *= 0.78;
				}
			} else if (style == AtlasMapStyle.BLUEPRINT) {
				int lum = (int) (0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF));
				int r = clampByte((int) (18 + lum * 0.22));
				int g = clampByte((int) (44 + lum * 0.55));
				int b = clampByte((int) (96 + lum * 0.62));
				rgb = (r << 16) | (g << 8) | b;
				if (Math.floorMod(height, 8) == 0 && hasLowerNeighbor(grid, gx, gz, height)) {
					rgb = 0x38BDF8;
				}
			}
		}

		int r = clampByte((int) Math.round(((rgb >> 16) & 0xFF) * shade));
		int g = clampByte((int) Math.round(((rgb >> 8) & 0xFF) * shade));
		int b = clampByte((int) Math.round((rgb & 0xFF) * shade));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	private static boolean hasLandNeighbor(SurfaceGrid grid, int gx, int gz) {
		int[] dx = {-1, 1, 0, 0};
		int[] dz = {0, 0, -1, 1};
		for (int i = 0; i < 4; i++) {
			int nx = gx + dx[i];
			int nz = gz + dz[i];
			if (nx >= 0 && nx < GRID_SIZE && nz >= 0 && nz < GRID_SIZE) {
				int nIdx = nz * GRID_SIZE + nx;
				if (grid.loaded()[nIdx] && !grid.water()[nIdx]) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean hasLowerNeighbor(SurfaceGrid grid, int gx, int gz, int height) {
		int[] dx = {-1, 1, 0, 0};
		int[] dz = {0, 0, -1, 1};
		for (int i = 0; i < 4; i++) {
			int nx = gx + dx[i];
			int nz = gz + dz[i];
			if (nx >= 0 && nx < GRID_SIZE && nz >= 0 && nz < GRID_SIZE) {
				int nIdx = nz * GRID_SIZE + nx;
				if (grid.loaded()[nIdx] && grid.heights()[nIdx] < height) {
					return true;
				}
			}
		}
		return false;
	}

	private static int computeBorderPixel(int x, int y, AtlasMapStyle style) {
		if (style == AtlasMapStyle.BLUEPRINT) {
			if (x <= 1 || y <= 1 || x >= IMAGE_SIZE - 2 || y >= IMAGE_SIZE - 2) {
				return 0xFF071126;
			}
			if (x == 4 || y == 4 || x == IMAGE_SIZE - 5 || y == IMAGE_SIZE - 5) {
				return 0xFF38BDF8;
			}
			if (x == BORDER - 1 || y == BORDER - 1 || x == IMAGE_SIZE - BORDER || y == IMAGE_SIZE - BORDER) {
				return 0xFF7DD3FC;
			}
			return ((x % 16 == 0) || (y % 16 == 0)) ? 0xFF152A52 : 0xFF0E1D3B;
		}
		if (style == AtlasMapStyle.COLOR_ATLAS) {
			if (x <= 1 || y <= 1 || x >= IMAGE_SIZE - 2 || y >= IMAGE_SIZE - 2) {
				return 0xFF2B1B12;
			}
			if (x == 4 || y == 4 || x == IMAGE_SIZE - 5 || y == IMAGE_SIZE - 5) {
				return 0xFFEAB308;
			}
			if (x == BORDER - 1 || y == BORDER - 1 || x == IMAGE_SIZE - BORDER || y == IMAGE_SIZE - BORDER) {
				return 0xFF785230;
			}
			return ((x + y) & 1) == 0 ? 0xFF472E1B : 0xFF3E2716;
		}
		// PARCHMENT
		if (x <= 1 || y <= 1 || x >= IMAGE_SIZE - 2 || y >= IMAGE_SIZE - 2) {
			return FRAME_DARK;
		}
		if (x == 4 || y == 4 || x == IMAGE_SIZE - 5 || y == IMAGE_SIZE - 5) {
			return FRAME_BRASS;
		}
		if (x == BORDER - 1 || y == BORDER - 1 || x == IMAGE_SIZE - BORDER || y == IMAGE_SIZE - BORDER) {
			return FRAME_INNER;
		}
		return ((x + y) & 1) == 0 ? 0xFFF0E3C4 : 0xFFE5D5AE;
	}

	private static void drawFrameOrnaments(Graphics2D g, AtlasMapStyle style) {
		Color cornerCol = switch (style) {
			case PARCHMENT -> new Color(0xFFD4A34A);
			case COLOR_ATLAS -> new Color(0xFFEAB308);
			case BLUEPRINT -> new Color(0xFF38BDF8);
		};
		g.setColor(cornerCol);
		int[] cx = {12, IMAGE_SIZE - 24, 12, IMAGE_SIZE - 24};
		int[] cy = {12, 12, IMAGE_SIZE - 24, IMAGE_SIZE - 24};
		for (int i = 0; i < 4; i++) {
			g.fillRect(cx[i], cy[i], 12, 12);
			g.setColor(new Color(0xFF1E1B18));
			g.drawRect(cx[i], cy[i], 12, 12);
			g.setColor(cornerCol);
		}
	}

	private static void drawDashedTrailHd(Graphics2D g, List<MemoryPin> pins) {
		g.setStroke(new BasicStroke(
				2.6f,
				BasicStroke.CAP_ROUND,
				BasicStroke.JOIN_ROUND,
				1.0f,
				new float[]{7.0f, 5.0f},
				0.0f));
		for (int i = 0; i < pins.size() - 1; i++) {
			MemoryPin a = pins.get(i);
			MemoryPin b = pins.get(i + 1);
			int x1 = cellToMapX(a.gridX());
			int y1 = cellToMapY(a.gridZ());
			int x2 = cellToMapX(b.gridX());
			int y2 = cellToMapY(b.gridZ());
			g.setColor(new Color(0x993B1712, true));
			g.drawLine(x1 + 1, y1 + 1, x2 + 1, y2 + 1);
			g.setColor(new Color(0xFFD93829));
			g.drawLine(x1, y1, x2, y2);
		}
		g.setStroke(new BasicStroke(1.0f));
	}

	private static void drawWorldPoiHd(Graphics2D g, int cx, int cy, WorldPoi poi) {
		if (poi.kind() == PoiKind.NETHER_PORTAL) {
			g.setColor(new Color(0xFF1E132B));
			g.fillRoundRect(cx - 5, cy - 7, 10, 14, 3, 3);
			g.setColor(new Color(0xFFA855F7));
			g.fillRect(cx - 3, cy - 5, 6, 10);
			g.setColor(new Color(0xFFE9D5FF));
			g.fillRect(cx - 1, cy - 3, 2, 6);
			return;
		}
		int bannerRgb = 0xFF000000 | (poi.colorRgb() & 0x00FFFFFF);
		if ((poi.colorRgb() & 0x00FFFFFF) == 0) {
			bannerRgb = 0xFFDC2626;
		}
		g.setColor(new Color(0xFF2B1B12));
		g.fillRect(cx - 2, cy - 8, 3, 13);
		GeneralPath flag = new GeneralPath();
		flag.moveTo(cx, cy - 8);
		flag.lineTo(cx + 9, cy - 5);
		flag.lineTo(cx, cy - 2);
		flag.closePath();
		g.setColor(new Color(bannerRgb));
		g.fill(flag);
		g.setColor(new Color(0xFF1E1B18));
		g.draw(flag);

		if (poi.label() != null && !poi.label().isBlank()) {
			drawTinyLabelPill(g, cx, cy + 12, poi.label(), new Color(0xD91E1B18, true), Color.WHITE);
		}
	}

	private static void drawMemoryPinHd(Graphics2D g, int cx, int cy, PinKind kind) {
		Color fill = switch (kind) {
			case FAVORITE -> new Color(0xFFFACC15);
			case DEATH -> new Color(0xFFEF4444);
			case ACHIEVEMENT -> new Color(0xFFF59E0B);
			case CLUTCH -> new Color(0xFFFB923C);
			case MEMORY -> new Color(0xFF38BDF8);
		};
		if (kind == PinKind.DEATH) {
			g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(new Color(0xFF1E1B18));
			g.drawLine(cx - 5, cy - 5, cx + 5, cy + 5);
			g.drawLine(cx - 5, cy + 5, cx + 5, cy - 5);
			g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(fill);
			g.drawLine(cx - 4, cy - 4, cx + 4, cy + 4);
			g.drawLine(cx - 4, cy + 4, cx + 4, cy - 4);
			g.setStroke(new BasicStroke(1.0f));
			return;
		}
		if (kind == PinKind.FAVORITE) {
			GeneralPath diamond = new GeneralPath();
			diamond.moveTo(cx, cy - 7);
			diamond.lineTo(cx + 6, cy);
			diamond.lineTo(cx, cy + 7);
			diamond.lineTo(cx - 6, cy);
			diamond.closePath();
			g.setColor(fill);
			g.fill(diamond);
			g.setColor(new Color(0xFF1E1B18));
			g.draw(diamond);
			g.setColor(Color.WHITE);
			g.fillRect(cx - 1, cy - 1, 2, 2);
			return;
		}
		g.setColor(new Color(0x66000000, true));
		g.fillOval(cx - 5, cy - 4, 11, 11);
		g.setColor(fill);
		g.fillOval(cx - 5, cy - 5, 10, 10);
		g.setColor(new Color(0xFF1E1B18));
		g.drawOval(cx - 5, cy - 5, 10, 10);
		g.setColor(Color.WHITE);
		g.fillOval(cx - 2, cy - 2, 3, 3);
	}

	private static void drawIndexBadge(Graphics2D g, int x, int y, String text) {
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
		FontMetrics fm = g.getFontMetrics();
		int tw = fm.stringWidth(text);
		g.setColor(new Color(0xE61E1B18, true));
		g.fillRoundRect(x - 4, y - 16, tw + 8, 20, 5, 5);
		g.setColor(new Color(0xFFFFFBEB));
		g.drawString(text, x, y);
	}

	private static void drawPlayerArrowHd(Graphics2D g, int cx, int cy, float playerYawDeg) {
		double rad = Math.toRadians(playerYawDeg);
		double dx = -Math.sin(rad);
		double dz = Math.cos(rad);
		double px = -dz;
		double pz = dx;

		GeneralPath arrow = new GeneralPath();
		arrow.moveTo(cx + dx * 10, cy + dz * 10);
		arrow.lineTo(cx + px * 5 - dx * 5, cy + pz * 5 - dz * 5);
		arrow.lineTo(cx - dx * 2, cy - dz * 2);
		arrow.lineTo(cx - px * 5 - dx * 5, cy - pz * 5 - dz * 5);
		arrow.closePath();

		g.setColor(new Color(0xFFFEF08A));
		g.fill(arrow);
		g.setColor(new Color(0xFF1E1B18));
		g.setStroke(new BasicStroke(1.4f));
		g.draw(arrow);
		g.setStroke(new BasicStroke(1.0f));
		g.setColor(new Color(0xFFEF4444));
		g.fillOval(cx - 3, cy - 3, 6, 6);
	}

	public static void drawCompassRose(Graphics2D g, int cx, int cy, AtlasMapStyle style) {
		Color bg = style == AtlasMapStyle.BLUEPRINT ? new Color(0xCC0F1D3A, true) : new Color(0xCC2B1B12, true);
		Color ring = style == AtlasMapStyle.BLUEPRINT ? new Color(0xFF38BDF8) : new Color(0xFFD4A34A);
		g.setColor(bg);
		g.fillOval(cx - 18, cy - 18, 36, 36);
		g.setColor(ring);
		g.drawOval(cx - 18, cy - 18, 36, 36);

		// North spike
		GeneralPath north = new GeneralPath();
		north.moveTo(cx, cy - 15);
		north.lineTo(cx + 3, cy);
		north.lineTo(cx - 3, cy);
		north.closePath();
		g.setColor(new Color(0xFFEF4444));
		g.fill(north);

		// South spike
		GeneralPath south = new GeneralPath();
		south.moveTo(cx, cy + 15);
		south.lineTo(cx + 3, cy);
		south.lineTo(cx - 3, cy);
		south.closePath();
		g.setColor(new Color(0xFFE2E8F0));
		g.fill(south);

		// East/West spikes
		g.setColor(ring);
		g.drawLine(cx - 12, cy, cx + 12, cy);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
		FontMetrics nfm = g.getFontMetrics();
		int nw = nfm.stringWidth("N");
		g.setColor(new Color(0xFF1E1B18));
		g.drawString("N", cx - nw / 2 + 1, cy - 19);
		g.setColor(new Color(0xFFFFFBEB));
		g.drawString("N", cx - nw / 2, cy - 20);
	}

	public static void drawScaleBar(Graphics2D g, int x, int y, int radiusBlocks, AtlasMapStyle style) {
		int totalSpan = radiusBlocks * 2;
		int barPx = 112;
		Color bg = style == AtlasMapStyle.BLUEPRINT ? new Color(0xE00F1D3A, true) : new Color(0xE01E1B18, true);
		Color fg = style == AtlasMapStyle.BLUEPRINT ? new Color(0xFF7DD3FC) : new Color(0xFFFEF3C7);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
		FontMetrics fm = g.getFontMetrics();
		int shownMeters = Math.max(16, (totalSpan * barPx) / MAP_SIZE);
		String endLabel = shownMeters + "m";
		int pillW = Math.max(barPx + 12, barPx - 6 + fm.stringWidth(endLabel) + 12);
		g.setColor(bg);
		g.fillRoundRect(x - 6, y - 24, pillW, 34, 7, 7);
		g.setColor(fg);
		g.fillRect(x, y, barPx / 2, 6);
		g.setColor(new Color(0xFF94A3B8));
		g.fillRect(x + barPx / 2, y, barPx / 2, 6);
		g.setColor(fg);
		g.drawString("0", x - 1, y - 5);
		g.drawString(endLabel, x + barPx - 8, y - 5);
	}

	public static void drawTitleCartouche(Graphics2D g, String title, String subtitle, AtlasMapStyle style) {
		Color textCol = style == AtlasMapStyle.PARCHMENT ? new Color(FRAME_DARK) : new Color(0xFFFEF3C7);
		if (style == AtlasMapStyle.BLUEPRINT) {
			textCol = new Color(0xFFBAE6FD);
		}
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
		FontMetrics fm = g.getFontMetrics();
		String top = (title != null && !title.isBlank()) ? title : "JOURNAL ATLAS";
		if (top.length() > 26) {
			top = top.substring(0, 23) + "...";
		}
		int tw = fm.stringWidth(top);
		g.setColor(textCol);
		g.drawString(top, (IMAGE_SIZE - tw) / 2, 28);

		if (subtitle != null && !subtitle.isBlank()) {
			g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
			FontMetrics sfm = g.getFontMetrics();
			String bot = subtitle.length() > 32 ? subtitle.substring(0, 29) + "..." : subtitle;
			int sw = sfm.stringWidth(bot);
			g.drawString(bot, (IMAGE_SIZE - sw) / 2, IMAGE_SIZE - 13);
		}
	}

	private static void drawTinyLabelPill(Graphics2D g, int cx, int cy, String text, Color bg, Color fg) {
		String trimmed = text.length() > 16 ? text.substring(0, 14) + ".." : text;
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
		FontMetrics fm = g.getFontMetrics();
		int tw = fm.stringWidth(trimmed);
		int x = cx - tw / 2;
		g.setColor(bg);
		g.fillRoundRect(x - 5, cy - 16, tw + 10, 20, 6, 6);
		g.setColor(fg);
		g.drawString(trimmed, x, cy);
	}

	private static int blendRgb(int argbA, int argbB, double t) {
		double clamped = Math.max(0.0, Math.min(1.0, t));
		double inv = 1.0 - clamped;
		int r = clampByte((int) Math.round(((argbA >> 16) & 0xFF) * inv + ((argbB >> 16) & 0xFF) * clamped));
		int g = clampByte((int) Math.round(((argbA >> 8) & 0xFF) * inv + ((argbB >> 8) & 0xFF) * clamped));
		int b = clampByte((int) Math.round((argbA & 0xFF) * inv + (argbB & 0xFF) * clamped));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	private static int clampByte(int v) {
		return Math.max(0, Math.min(255, v));
	}
}
