package com.journalatlas.core;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * Pure-Java cartographic top-down map renderer producing a parchment-framed PNG
 * with Minecraft height-delta relief shading, subtle chunk grid lines, north indicator,
 * and centered player marker.
 */
public final class AtlasMapRenderer {
	public static final int GRID_SIZE = 128;
	public static final int IMAGE_SIZE = 160;
	private static final int BORDER = (IMAGE_SIZE - GRID_SIZE) / 2;

	private static final int PARCHMENT_A = 0xFFE6D6B0;
	private static final int PARCHMENT_B = 0xFFD9C598;
	private static final int FRAME_DARK = 0xFF4A3321;
	private static final int FRAME_BRASS = 0xFFD4A34A;
	private static final int FRAME_INNER = 0xFF7D5A38;

	public record SurfaceGrid(int[] baseRgb, int[] heights, boolean[] loaded, boolean[] water) {
		public SurfaceGrid {
			int expected = GRID_SIZE * GRID_SIZE;
			if (baseRgb == null || baseRgb.length != expected
					|| heights == null || heights.length != expected
					|| loaded == null || loaded.length != expected
					|| water == null || water.length != expected) {
				throw new IllegalArgumentException("All grid arrays must have length " + expected);
			}
		}
	}

	private AtlasMapRenderer() {
	}

	public static byte[] renderPng(SurfaceGrid grid, float playerYawDeg) throws IOException {
		BufferedImage img = renderImage(grid, playerYawDeg);
		ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
		ImageIO.write(img, "PNG", out);
		return out.toByteArray();
	}

	public static BufferedImage renderImage(SurfaceGrid grid, float playerYawDeg) {
		BufferedImage img = new BufferedImage(IMAGE_SIZE, IMAGE_SIZE, BufferedImage.TYPE_INT_ARGB);

		// 1. Parchment background + leather/brass border
		for (int y = 0; y < IMAGE_SIZE; y++) {
			for (int x = 0; x < IMAGE_SIZE; x++) {
				int col;
				if (x == 0 || y == 0 || x == IMAGE_SIZE - 1 || y == IMAGE_SIZE - 1) {
					col = FRAME_DARK;
				} else if (x == 2 || y == 2 || x == IMAGE_SIZE - 3 || y == IMAGE_SIZE - 3) {
					col = FRAME_BRASS;
				} else if (x < BORDER || y < BORDER || x >= IMAGE_SIZE - BORDER || y >= IMAGE_SIZE - BORDER) {
					col = ((x + y) & 1) == 0 ? 0xFFF0E3C4 : 0xFFE5D5AE;
				} else {
					col = PARCHMENT_A;
				}
				img.setRGB(x, y, col);
			}
		}
		drawOutline(img, BORDER - 1, BORDER - 1, GRID_SIZE + 2, GRID_SIZE + 2, FRAME_INNER);

		// 2. Top-down terrain with relief shading
		for (int gz = 0; gz < GRID_SIZE; gz++) {
			for (int gx = 0; gx < GRID_SIZE; gx++) {
				int idx = gz * GRID_SIZE + gx;
				int px = BORDER + gx;
				int py = BORDER + gz;
				if (!grid.loaded()[idx]) {
					boolean gridLine = (gx % 16 == 0) || (gz % 16 == 0);
					img.setRGB(px, py, gridLine ? PARCHMENT_B : PARCHMENT_A);
					continue;
				}
				int rgb = grid.baseRgb()[idx] & 0x00FFFFFF;
				if (rgb == 0) {
					rgb = 0x6B8E4E;
				}

				// North-south height delta shading (classic Minecraft map feel)
				double shade = 1.0;
				if (gz > 0 && grid.loaded()[(gz - 1) * GRID_SIZE + gx]) {
					int diff = grid.heights()[idx] - grid.heights()[(gz - 1) * GRID_SIZE + gx];
					if (diff > 0) {
						shade = 1.16;
					} else if (diff < 0) {
						shade = 0.84;
					}
				}
				if (grid.water()[idx]) {
					shade *= ((gx + gz) & 1) == 0 ? 0.96 : 1.04;
				} else if ((gx % 16 == 0) || (gz % 16 == 0)) {
					shade *= 0.94;
				}

				int r = clampByte((int) Math.round(((rgb >> 16) & 0xFF) * shade));
				int g = clampByte((int) Math.round(((rgb >> 8) & 0xFF) * shade));
				int b = clampByte((int) Math.round((rgb & 0xFF) * shade));
				img.setRGB(px, py, 0xFF000000 | (r << 16) | (g << 8) | b);
			}
		}

		// 3. Tiny 'N' north marker in top margin
		drawNorthGlyph(img, IMAGE_SIZE / 2 - 2, 5, FRAME_DARK);

		// 4. Centered player pin + facing arrow
		int cx = IMAGE_SIZE / 2;
		int cy = IMAGE_SIZE / 2;
		double rad = Math.toRadians(playerYawDeg);
		double dirX = -Math.sin(rad);
		double dirZ = Math.cos(rad);
		for (int step = 1; step <= 6; step++) {
			int ax = cx + (int) Math.round(dirX * step);
			int ay = cy + (int) Math.round(dirZ * step);
			if (ax >= BORDER && ax < IMAGE_SIZE - BORDER && ay >= BORDER && ay < IMAGE_SIZE - BORDER) {
				img.setRGB(ax, ay, 0xFFFEF08A);
			}
		}
		for (int dy = -2; dy <= 2; dy++) {
			for (int dx = -2; dx <= 2; dx++) {
				int dist = Math.abs(dx) + Math.abs(dy);
				if (dist <= 2) {
					int col = dist == 2 ? 0xFF1E1B18 : (dist == 0 ? 0xFFFEE2E2 : 0xFFEF4444);
					img.setRGB(cx + dx, cy + dy, col);
				}
			}
		}
		return img;
	}

	private static void drawOutline(BufferedImage img, int x, int y, int w, int h, int argb) {
		for (int i = 0; i < w; i++) {
			img.setRGB(x + i, y, argb);
			img.setRGB(x + i, y + h - 1, argb);
		}
		for (int j = 0; j < h; j++) {
			img.setRGB(x, y + j, argb);
			img.setRGB(x + w - 1, y + j, argb);
		}
	}

	private static void drawNorthGlyph(BufferedImage img, int x, int y, int argb) {
		for (int row = 0; row < 5; row++) {
			img.setRGB(x, y + row, argb);
			img.setRGB(x + 4, y + row, argb);
			img.setRGB(x + row, y + row, argb);
		}
	}

	private static int clampByte(int v) {
		return Math.max(0, Math.min(255, v));
	}
}
