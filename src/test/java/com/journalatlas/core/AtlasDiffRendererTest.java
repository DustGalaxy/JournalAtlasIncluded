package com.journalatlas.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.journalatlas.core.AtlasDiffRenderer.DiffMode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

final class AtlasDiffRendererTest {
	@Test
	void rendersSplitAndHighlightDiffIncludingLegacy160pxUpscale() {
		// Legacy 160x160 before image
		BufferedImage before = new BufferedImage(160, 160, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g1 = before.createGraphics();
		g1.setColor(new Color(0xFF4D7C0F));
		g1.fillRect(0, 0, 160, 160);
		g1.dispose();

		// HD 512x512 after image with a newly built structure on the right
		BufferedImage after = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g2 = after.createGraphics();
		g2.setColor(new Color(0xFF4D7C0F));
		g2.fillRect(0, 0, 512, 512);
		g2.setColor(new Color(0xFF94A3B8));
		g2.fillRect(300, 180, 90, 90);
		g2.dispose();

		BufferedImage split = AtlasDiffRenderer.renderDiff(before, after, DiffMode.SPLIT_BEFORE_AFTER, "BEFORE", "NOW");
		assertEquals(512, split.getWidth());
		assertEquals(512, split.getHeight());
		// Left side shows before green; right side shows new grey building
		assertEquals(0xFF4D7C0F, split.getRGB(100, 220));
		assertEquals(0xFF94A3B8, split.getRGB(340, 220));

		BufferedImage hi = AtlasDiffRenderer.renderDiff(before, after, DiffMode.HIGHLIGHT_CHANGES, "BEFORE", "NOW");
		assertEquals(512, hi.getWidth());
		// Changed region is tinted toward amber highlight instead of raw grey
		assertNotEquals(0xFF94A3B8, hi.getRGB(340, 220));
		assertTrue(((hi.getRGB(340, 220) >> 16) & 0xFF) > ((0xFF94A3B8 >> 16) & 0xFF));
	}
}
