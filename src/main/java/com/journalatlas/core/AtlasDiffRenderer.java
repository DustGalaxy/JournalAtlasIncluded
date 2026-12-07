package com.journalatlas.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * Pure-Java 512x512 Before/After map comparison renderer supporting side-by-side split view
 * and highlighted block-change overlay.
 */
public final class AtlasDiffRenderer {
	public enum DiffMode {
		SPLIT_BEFORE_AFTER,
		HIGHLIGHT_CHANGES
	}

	private AtlasDiffRenderer() {
	}

	public static byte[] renderDiffPng(
			BufferedImage beforeImg,
			BufferedImage afterImg,
			DiffMode mode,
			String beforeLabel,
			String afterLabel) throws IOException {
		BufferedImage img = renderDiff(beforeImg, afterImg, mode, beforeLabel, afterLabel);
		ByteArrayOutputStream out = new ByteArrayOutputStream(32768);
		ImageIO.write(img, "PNG", out);
		return out.toByteArray();
	}

	public static BufferedImage renderDiff(
			BufferedImage beforeImg,
			BufferedImage afterImg,
			DiffMode mode,
			String beforeLabel,
			String afterLabel) {
		int size = AtlasMapRenderer.IMAGE_SIZE;
		int border = AtlasMapRenderer.BORDER;
		BufferedImage beforeScaled = scaleToCanvas(beforeImg, size);
		BufferedImage afterScaled = scaleToCanvas(afterImg, size);
		BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);

		DiffMode safeMode = mode == null ? DiffMode.SPLIT_BEFORE_AFTER : mode;
		int changedPixels = 0;
		int totalMapPixels = 0;

		if (safeMode == DiffMode.SPLIT_BEFORE_AFTER) {
			int mid = size / 2;
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					out.setRGB(x, y, x < mid ? beforeScaled.getRGB(x, y) : afterScaled.getRGB(x, y));
				}
			}
		} else {
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					int a = afterScaled.getRGB(x, y);
					boolean inMap = x >= border && x < size - border && y >= border && y < size - border;
					if (inMap) {
						totalMapPixels++;
						int b = beforeScaled.getRGB(x, y);
						if (colorDistance(a, b) > 36) {
							changedPixels++;
							out.setRGB(x, y, blendHighlight(a, 0xFFF59E0B, 0.58));
							continue;
						}
					}
					out.setRGB(x, y, a);
				}
			}
		}

		Graphics2D g = out.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
			g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));

			if (safeMode == DiffMode.SPLIT_BEFORE_AFTER) {
				int mid = size / 2;
				g.setColor(new Color(0xFF1E1B18));
				g.setStroke(new BasicStroke(3.0f));
				g.drawLine(mid, border, mid, size - border);
				g.setColor(new Color(0xFFF59E0B));
				g.setStroke(new BasicStroke(1.5f));
				g.drawLine(mid, border, mid, size - border);

				String bText = beforeLabel != null && !beforeLabel.isBlank() ? beforeLabel : "BEFORE";
				String aText = afterLabel != null && !afterLabel.isBlank() ? afterLabel : "AFTER";
				drawCornerBadge(g, border + 8, border + 8, bText);
				int aWidth = g.getFontMetrics().stringWidth(aText) + 14;
				drawCornerBadge(g, size - border - aWidth - 8, border + 8, aText);
			} else {
				int pct = totalMapPixels > 0 ? (int) Math.round((changedPixels * 100.0) / totalMapPixels) : 0;
				drawCornerBadge(g, border + 8, border + 8, "\u0394 " + pct + "%");
			}
		} finally {
			g.dispose();
		}
		return out;
	}

	private static BufferedImage scaleToCanvas(BufferedImage src, int size) {
		BufferedImage dst = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		if (src == null) {
			return dst;
		}
		if (src.getWidth() == size && src.getHeight() == size) {
			Graphics2D g = dst.createGraphics();
			g.drawImage(src, 0, 0, null);
			g.dispose();
			return dst;
		}
		Graphics2D g = dst.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.drawImage(src, 0, 0, size, size, null);
		g.dispose();
		return dst;
	}

	private static void drawCornerBadge(Graphics2D g, int x, int y, String text) {
		FontMetrics fm = g.getFontMetrics();
		int tw = fm.stringWidth(text);
		g.setColor(new Color(0xE61E1B18, true));
		g.fillRoundRect(x, y, tw + 14, 28, 7, 7);
		g.setColor(new Color(0xFFF59E0B));
		g.drawRoundRect(x, y, tw + 14, 28, 7, 7);
		g.setColor(Color.WHITE);
		g.drawString(text, x + 7, y + 21);
	}

	private static int colorDistance(int argbA, int argbB) {
		int dr = Math.abs(((argbA >> 16) & 0xFF) - ((argbB >> 16) & 0xFF));
		int dg = Math.abs(((argbA >> 8) & 0xFF) - ((argbB >> 8) & 0xFF));
		int db = Math.abs((argbA & 0xFF) - (argbB & 0xFF));
		return dr + dg + db;
	}

	private static int blendHighlight(int baseArgb, int hiArgb, double t) {
		double inv = 1.0 - t;
		int r = Math.min(255, (int) Math.round(((baseArgb >> 16) & 0xFF) * inv + ((hiArgb >> 16) & 0xFF) * t));
		int g = Math.min(255, (int) Math.round(((baseArgb >> 8) & 0xFF) * inv + ((hiArgb >> 8) & 0xFF) * t));
		int b = Math.min(255, (int) Math.round((baseArgb & 0xFF) * inv + (hiArgb & 0xFF) * t));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}
}
