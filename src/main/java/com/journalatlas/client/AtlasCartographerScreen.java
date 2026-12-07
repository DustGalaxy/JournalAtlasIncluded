package com.journalatlas.client;

import com.journalatlas.client.AtlasSurfaceScanner.ScannedWorld;
import com.journalatlas.core.AtlasCoords;
import com.journalatlas.core.AtlasDiffRenderer;
import com.journalatlas.core.AtlasDiffRenderer.DiffMode;
import com.journalatlas.core.AtlasExpeditionRenderer;
import com.journalatlas.core.AtlasExpeditionRenderer.ExpeditionStop;
import com.journalatlas.core.AtlasMapOptions;
import com.journalatlas.core.AtlasMapOverlay;
import com.journalatlas.core.AtlasMapOverlay.MemoryPin;
import com.journalatlas.core.AtlasMapOverlay.OverlayData;
import com.journalatlas.core.AtlasMapRenderer;
import com.journalatlas.core.AtlasMapStyle;
import com.melttape.client.compat.McCompat;
import com.melttape.client.compat.McCompat.GuiDraw;
import com.melttape.client.compat.McCompat.TexId;
import com.melttape.client.ui.slate.SlateTheme;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.storage.StoryCollection;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//? } else if >=1.21.9 {
/*import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;*/
//? } else {
/*import net.minecraft.client.gui.GuiGraphics;*/
//? }
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Interactive "Cartographer's Table" modal screen matching Journal Included's SlateTheme,
 * offering live HD map preview, scale/style/layer controls, Story Expedition maps,
 * Before/After comparison, and clickable memory pins to jump to entries.
 */
public final class AtlasCartographerScreen extends Screen {
	private static final Logger LOGGER = LoggerFactory.getLogger("journal_atlas_included");
	private static final TexId PREVIEW_TEX_ID =
			McCompat.texId("journal_atlas_included", "cartographer_preview");

	public enum TableMode {
		AREA_MAP,
		EXPEDITION,
		BEFORE_AFTER
	}

	private record ClickTarget(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
		}
	}

	private final Screen parent;
	private final AlbumSessionController controller;
	private final int pageIndex;
	private final double pageX;
	private final double pageY;

	private TableMode mode;
	private int radiusBlocks = 64;
	private AtlasMapStyle style = AtlasMapStyle.PARCHMENT;
	private DiffMode diffMode = DiffMode.SPLIT_BEFORE_AFTER;
	private boolean showMemoryPins = true;
	private boolean showTrail = true;
	private boolean showWorldPois = true;
	private boolean showChunkGrid = true;
	private boolean showPlayer = true;

	private ScannedWorld currentScan;
	private List<MemoryPin> activePins = List.of();
	private List<ExpeditionStop> expeditionStops = List.of();
	private Optional<CanvasWidget> targetDiffWidget = Optional.empty();
	private BufferedImage targetBeforeImage;
	private byte[] currentPreviewPng;

	private DynamicTexture previewTexture;
	private EditBox titleBox;
	private final List<ClickTarget> clickTargets = new ArrayList<>();

	private int modalX;
	private int modalY;
	private int modalW;
	private int modalH;

	public AtlasCartographerScreen(
			Screen parent,
			AlbumSessionController controller,
			int pageIndex,
			double pageX,
			double pageY,
			boolean openDiffIfAvailable) {
		super(Component.translatable("journal_atlas.screen.title"));
		this.parent = parent;
		this.controller = controller;
		this.pageIndex = pageIndex;
		this.pageX = pageX;
		this.pageY = pageY;
		this.targetDiffWidget = AtlasSurfaceScanner.findTargetAtlasMapWidget(controller, pageIndex);
		this.mode = (openDiffIfAvailable && this.targetDiffWidget.isPresent())
				? TableMode.BEFORE_AFTER
				: TableMode.AREA_MAP;
	}

	@Override
	protected void init() {
		this.modalW = Math.min(this.width - 20, 620);
		this.modalH = Math.min(this.height - 20, 368);
		this.modalX = (this.width - this.modalW) / 2;
		this.modalY = (this.height - this.modalH) / 2;

		int leftX = this.modalX + 12;
		int leftW = Math.max(210, this.modalW - 268);
		String defaultTitle = buildDefaultTitle();
		this.titleBox = new EditBox(
				this.font,
				leftX + 5,
				this.modalY + this.modalH - 59,
				leftW - 10,
				12,
				Component.translatable("journal_atlas.field.title"));
		this.titleBox.setBordered(false);
		this.titleBox.setTextColor(SlateTheme.TEXT_PRIMARY);
		this.titleBox.setMaxLength(48);
		this.titleBox.setValue(defaultTitle);
		this.titleBox.setResponder(v -> rebuildPreviewTexture());
		addRenderableWidget(this.titleBox);

		loadBeforeWidgetIfPresent();
		rescanWorld();
		rebuildPreviewTexture();
	}

	private String buildDefaultTitle() {
		if (this.mode == TableMode.EXPEDITION) {
			Optional<StoryCollection> story = this.controller.activeStory();
			if (story.isPresent() && !story.get().title.isBlank()) {
				return story.get().title;
			}
			return Component.translatable("journal_atlas.mode.expedition").getString();
		}
		if (this.mode == TableMode.BEFORE_AFTER && this.targetDiffWidget.isPresent()) {
			String cap = this.targetDiffWidget.get().properties.getOrDefault("caption", "");
			if (!cap.isBlank()) {
				return cap;
			}
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.level != null && mc.player != null) {
			String dim = AtlasCoords.formatDimensionName(McCompat.dimensionId(mc));
			return dim + " (" + mc.player.getBlockX() + ", " + mc.player.getBlockZ() + ")";
		}
		return "Atlas Map";
	}

	private void loadBeforeWidgetIfPresent() {
		this.targetBeforeImage = null;
		if (this.targetDiffWidget.isEmpty()) {
			return;
		}
		String hash = this.targetDiffWidget.get().properties.get("embeddedHash");
		if (hash == null || hash.isBlank()) {
			return;
		}
		try {
			Path p = this.controller.library().embeddedPool().pathForHash(hash);
			if (Files.isRegularFile(p)) {
				this.targetBeforeImage = ImageIO.read(p.toFile());
			}
		} catch (Exception ex) {
			LOGGER.warn("Failed to load target Atlas map for Before/After comparison", ex);
		}
	}

	private void rescanWorld() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || mc.player == null) {
			this.currentScan = null;
			return;
		}
		if (this.mode == TableMode.BEFORE_AFTER && this.targetDiffWidget.isPresent()) {
			Map<String, String> props = this.targetDiffWidget.get().properties;
			int cx = parseIntOr(props.get("atlas:x"), mc.player.getBlockX());
			int cy = parseIntOr(props.get("atlas:y"), mc.player.getBlockY());
			int cz = parseIntOr(props.get("atlas:z"), mc.player.getBlockZ());
			int rad = parseIntOr(props.get("atlas:radius"), 64);
			this.radiusBlocks = (rad == 128 || rad == 256) ? rad : 64;
			this.currentScan = AtlasSurfaceScanner.scanAround(
					mc.level, cx, cy, cz, mc.player.getYRot(), this.radiusBlocks);
		} else {
			this.currentScan = AtlasSurfaceScanner.scanAroundPlayer(mc, this.radiusBlocks);
		}
	}

	private void rebuildPreviewTexture() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		try {
			String title = this.titleBox != null ? this.titleBox.getValue().trim() : "";
			if (this.mode == TableMode.EXPEDITION) {
				Optional<StoryCollection> story = this.controller.activeStory();
				Set<String> ids = story.map(s -> (Set<String>) new LinkedHashSet<>(s.entryIds)).orElse(Set.of());
				String curDim = McCompat.dimensionId(mc);
				this.expeditionStops = AtlasExpeditionRenderer.collectStops(this.controller.allEntries(), ids, curDim);
				String dimLabel = curDim.isEmpty() ? "" : AtlasCoords.formatDimensionName(curDim);
				this.currentPreviewPng = AtlasExpeditionRenderer.renderPng(
						this.expeditionStops, this.style, title, dimLabel);
				this.activePins = List.of();
			} else if (this.mode == TableMode.BEFORE_AFTER && this.currentScan != null && this.targetBeforeImage != null) {
				this.activePins = AtlasMapOverlay.collectMemoryPins(
						this.controller.allEntries(),
						this.currentScan.dimId(),
						this.currentScan.centerX(),
						this.currentScan.centerZ(),
						AtlasMapRenderer.GRID_SIZE,
						this.currentScan.blocksPerCell());
				OverlayData overlay = new OverlayData(this.activePins, this.currentScan.worldPois());
				AtlasMapOptions opts = new AtlasMapOptions(
						this.radiusBlocks, this.style, this.showMemoryPins, this.showTrail,
						this.showWorldPois, this.showChunkGrid, false, title,
						"Radius " + this.radiusBlocks + "m");
				BufferedImage afterImg = AtlasMapRenderer.renderImage(
						this.currentScan.grid(), this.currentScan.playerYaw(), overlay, opts);
				this.currentPreviewPng = AtlasDiffRenderer.renderDiffPng(
						this.targetBeforeImage, afterImg, this.diffMode, "BEFORE", "NOW");
			} else if (this.currentScan != null) {
				this.activePins = AtlasMapOverlay.collectMemoryPins(
						this.controller.allEntries(),
						this.currentScan.dimId(),
						this.currentScan.centerX(),
						this.currentScan.centerZ(),
						AtlasMapRenderer.GRID_SIZE,
						this.currentScan.blocksPerCell());
				OverlayData overlay = new OverlayData(this.activePins, this.currentScan.worldPois());
				String sub = AtlasCoords.formatDimensionName(this.currentScan.dimId())
						+ " - " + this.currentScan.radiusBlocks() + "m";
				AtlasMapOptions opts = new AtlasMapOptions(
						this.radiusBlocks, this.style, this.showMemoryPins, this.showTrail,
						this.showWorldPois, this.showChunkGrid, this.showPlayer, title, sub);
				this.currentPreviewPng = AtlasMapRenderer.renderPng(
						this.currentScan.grid(), this.currentScan.playerYaw(), overlay, opts);
			} else {
				return;
			}

			NativeImage nativeImg = NativeImage.read(new ByteArrayInputStream(this.currentPreviewPng));
			releasePreviewTexture();
			this.previewTexture = McCompat.createDynamicTexture("journal_atlas_preview", nativeImg);
			McCompat.registerTexture(mc.getTextureManager(), PREVIEW_TEX_ID, this.previewTexture);
		} catch (IOException ex) {
			LOGGER.error("Failed to build Atlas Cartographer preview", ex);
		}
	}

	//? if >=26.1 {
	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		renderModal(new GuiDraw(graphics), mouseX, mouseY);
		super.extractRenderState(graphics, mouseX, mouseY, delta);
	}
	//? } else {
	/*@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		renderModal(new GuiDraw(graphics), mouseX, mouseY);
		super.render(graphics, mouseX, mouseY, delta);
	}*/
	//? }

	private void renderModal(GuiDraw draw, int mouseX, int mouseY) {
		this.clickTargets.clear();
		draw.fill(0, 0, this.width, this.height, 0x99080B12);

		// Modal frame
		draw.fill(this.modalX, this.modalY, this.modalX + this.modalW, this.modalY + this.modalH, SlateTheme.PANEL_BG);
		draw.outline(this.modalX, this.modalY, this.modalW, this.modalH, SlateTheme.BORDER_SUBTLE);

		// Header
		int headerH = 26;
		draw.fill(this.modalX, this.modalY, this.modalX + this.modalW, this.modalY + headerH, SlateTheme.HEADER_BG);
		draw.fill(this.modalX, this.modalY + headerH - 1, this.modalX + this.modalW, this.modalY + headerH, SlateTheme.BORDER_SUBTLE);
		SlateTheme.drawText(
				draw,
				this.font,
				Component.translatable("journal_atlas.screen.title"),
				this.modalX + 12,
				this.modalY + 9,
				SlateTheme.TEXT_PRIMARY);

		int closeX = this.modalX + this.modalW - 22;
		int closeY = this.modalY + 5;
		drawChip(draw, closeX, closeY, 16, 16, "X", false, true, mouseX, mouseY, this::onClose);

		int leftX = this.modalX + 12;
		int leftW = Math.max(210, this.modalW - 268);
		int y = this.modalY + headerH + 10;

		// Mode tabs
		int tabGap = 4;
		int tabW = (leftW - tabGap * 2) / 3;
		drawChip(draw, leftX, y, tabW, 18,
				Component.translatable("journal_atlas.mode.area").getString(),
				this.mode == TableMode.AREA_MAP, true, mouseX, mouseY,
				() -> switchMode(TableMode.AREA_MAP));
		drawChip(draw, leftX + tabW + tabGap, y, tabW, 18,
				Component.translatable("journal_atlas.mode.expedition").getString(),
				this.mode == TableMode.EXPEDITION, true, mouseX, mouseY,
				() -> switchMode(TableMode.EXPEDITION));
		drawChip(draw, leftX + (tabW + tabGap) * 2, y, tabW, 18,
				Component.translatable("journal_atlas.mode.diff").getString(),
				this.mode == TableMode.BEFORE_AFTER, this.targetBeforeImage != null, mouseX, mouseY,
				() -> switchMode(TableMode.BEFORE_AFTER));
		y += 26;

		if (this.mode == TableMode.AREA_MAP) {
			SlateTheme.drawText(draw, this.font, Component.translatable("journal_atlas.label.scale"), leftX, y, SlateTheme.TEXT_MUTED);
			y += 11;
			int sw = (leftW - 8) / 3;
			int[] scales = {64, 128, 256};
			for (int i = 0; i < scales.length; i++) {
				int r = scales[i];
				drawChip(draw, leftX + i * (sw + 4), y, sw, 17, r + "m",
						this.radiusBlocks == r, true, mouseX, mouseY, () -> {
							this.radiusBlocks = r;
							rescanWorld();
							rebuildPreviewTexture();
						});
			}
			y += 24;

			y = drawStyleRow(draw, leftX, y, leftW, mouseX, mouseY);

			SlateTheme.drawText(draw, this.font, Component.translatable("journal_atlas.label.layers"), leftX, y, SlateTheme.TEXT_MUTED);
			y += 11;
			int tw = (leftW - 4) / 2;
			drawChip(draw, leftX, y, tw, 16,
					toggleLabel("journal_atlas.layer.pins", this.showMemoryPins),
					this.showMemoryPins, true, mouseX, mouseY, () -> {
						this.showMemoryPins = !this.showMemoryPins;
						rebuildPreviewTexture();
					});
			drawChip(draw, leftX + tw + 4, y, tw, 16,
					toggleLabel("journal_atlas.layer.trail", this.showTrail),
					this.showTrail, true, mouseX, mouseY, () -> {
						this.showTrail = !this.showTrail;
						rebuildPreviewTexture();
					});
			y += 19;
			drawChip(draw, leftX, y, tw, 16,
					toggleLabel("journal_atlas.layer.pois", this.showWorldPois),
					this.showWorldPois, true, mouseX, mouseY, () -> {
						this.showWorldPois = !this.showWorldPois;
						rebuildPreviewTexture();
					});
			drawChip(draw, leftX + tw + 4, y, tw, 16,
					toggleLabel("journal_atlas.layer.grid", this.showChunkGrid),
					this.showChunkGrid, true, mouseX, mouseY, () -> {
						this.showChunkGrid = !this.showChunkGrid;
						rebuildPreviewTexture();
					});
			y += 19;
			drawChip(draw, leftX, y, leftW, 16,
					toggleLabel("journal_atlas.layer.player", this.showPlayer),
					this.showPlayer, true, mouseX, mouseY, () -> {
						this.showPlayer = !this.showPlayer;
						rebuildPreviewTexture();
					});
		} else if (this.mode == TableMode.EXPEDITION) {
			y = drawStyleRow(draw, leftX, y, leftW, mouseX, mouseY);
			long dist = Math.round(AtlasExpeditionRenderer.totalDistanceBlocks(this.expeditionStops));
			String info = Component.translatable(
					"journal_atlas.expedition.summary",
					this.expeditionStops.size(),
					dist).getString();
			SlateTheme.drawText(draw, this.font, info, leftX, y + 6, SlateTheme.TEXT_SECONDARY);
		} else {
			SlateTheme.drawText(draw, this.font, Component.translatable("journal_atlas.label.diff_mode"), leftX, y, SlateTheme.TEXT_MUTED);
			y += 11;
			int dw = (leftW - 4) / 2;
			drawChip(draw, leftX, y, dw, 18,
					Component.translatable("journal_atlas.diff.split").getString(),
					this.diffMode == DiffMode.SPLIT_BEFORE_AFTER, true, mouseX, mouseY, () -> {
						this.diffMode = DiffMode.SPLIT_BEFORE_AFTER;
						rebuildPreviewTexture();
					});
			drawChip(draw, leftX + dw + 4, y, dw, 18,
					Component.translatable("journal_atlas.diff.highlight").getString(),
					this.diffMode == DiffMode.HIGHLIGHT_CHANGES, true, mouseX, mouseY, () -> {
						this.diffMode = DiffMode.HIGHLIGHT_CHANGES;
						rebuildPreviewTexture();
					});
			y += 28;
			if (this.currentScan != null) {
				String info = this.currentScan.centerX() + ", " + this.currentScan.centerZ()
						+ " (" + this.currentScan.radiusBlocks() + "m)";
				SlateTheme.drawText(draw, this.font, info, leftX, y, SlateTheme.TEXT_SECONDARY);
			}
		}

		// Title label & themed input box
		SlateTheme.drawText(
				draw,
				this.font,
				Component.translatable("journal_atlas.field.title"),
				leftX,
				this.modalY + this.modalH - 76,
				SlateTheme.TEXT_MUTED);
		int boxY = this.modalY + this.modalH - 64;
		int boxBorder = (this.titleBox != null && this.titleBox.isFocused())
				? SlateTheme.ACCENT_CYAN
				: SlateTheme.BORDER_SUBTLE;
		draw.fill(leftX, boxY, leftX + leftW, boxY + 18, SlateTheme.INPUT_BG);
		draw.outline(leftX, boxY, leftW, 18, boxBorder);

		// Bottom action buttons
		int btnY = this.modalY + this.modalH - 34;
		int cancelW = 74;
		int pasteW = leftW - cancelW - 6;
		drawChip(draw, leftX, btnY, pasteW, 22,
				Component.translatable("journal_atlas.action.paste").getString(),
				true, this.currentPreviewPng != null, mouseX, mouseY, this::pasteAndClose);
		drawChip(draw, leftX + pasteW + 6, btnY, cancelW, 22,
				Component.translatable("journal_atlas.action.cancel").getString(),
				false, true, mouseX, mouseY, this::onClose);

		// Right column: live HD preview + clickable pins
		int prevSize = 220;
		int prevX = this.modalX + this.modalW - prevSize - 14;
		int prevY = this.modalY + headerH + 10;
		draw.fill(prevX - 2, prevY - 2, prevX + prevSize + 2, prevY + prevSize + 2, SlateTheme.SURFACE_BG);
		draw.outline(prevX - 2, prevY - 2, prevSize + 4, prevSize + 4, SlateTheme.BORDER_SUBTLE);
		if (this.previewTexture != null) {
			draw.blit(PREVIEW_TEX_ID, prevX, prevY, prevSize, prevSize);
		}

		// Clickable pins list below preview
		int listY = prevY + prevSize + 8;
		SlateTheme.drawText(
				draw,
				this.font,
				Component.translatable("journal_atlas.pins.header"),
				prevX,
				listY,
				SlateTheme.TEXT_MUTED);
		listY += 11;
		renderClickablePins(draw, prevX, listY, prevSize, mouseX, mouseY);
	}

	private int drawStyleRow(GuiDraw draw, int leftX, int y, int leftW, int mouseX, int mouseY) {
		SlateTheme.drawText(draw, this.font, Component.translatable("journal_atlas.label.style"), leftX, y, SlateTheme.TEXT_MUTED);
		y += 11;
		AtlasMapStyle[] styles = AtlasMapStyle.values();
		int stW = (leftW - 8) / 3;
		for (int i = 0; i < styles.length; i++) {
			AtlasMapStyle st = styles[i];
			drawChip(draw, leftX + i * (stW + 4), y, stW, 17,
					Component.translatable(st.translationKey()).getString(),
					this.style == st, true, mouseX, mouseY, () -> {
						this.style = st;
						rebuildPreviewTexture();
					});
		}
		return y + 24;
	}

	private void renderClickablePins(
			GuiDraw draw,
			int x,
			int startY,
			int width,
			int mouseX,
			int mouseY) {
		int shown = 0;
		int rowH = 16;
		if (this.mode == TableMode.EXPEDITION) {
			for (int i = 0; i < this.expeditionStops.size() && shown < 4; i++) {
				ExpeditionStop stop = this.expeditionStops.get(i);
				String label = (i + 1) + ". " + (stop.label().isBlank() ? stop.x() + "," + stop.z() : stop.label());
				drawPinRow(draw, x, startY + shown * (rowH + 2), width, rowH, label, stop.entryId(), mouseX, mouseY);
				shown++;
			}
		} else {
			for (int i = 0; i < this.activePins.size() && shown < 4; i++) {
				MemoryPin pin = this.activePins.get(i);
				String label = (i + 1) + ". " + (pin.label().isBlank() ? pin.kind().name() : pin.label());
				drawPinRow(draw, x, startY + shown * (rowH + 2), width, rowH, label, pin.entryId(), mouseX, mouseY);
				shown++;
			}
		}
		if (shown == 0) {
			SlateTheme.drawText(
					draw,
					this.font,
					Component.translatable("journal_atlas.pins.empty"),
					x,
					startY + 2,
					SlateTheme.TEXT_DISABLED);
		}
	}

	private void drawPinRow(
			GuiDraw draw,
			int x,
			int y,
			int w,
			int h,
			String text,
			String entryId,
			int mouseX,
			int mouseY) {
		boolean canJump = entryId != null && !entryId.isBlank();
		String clipped = SlateTheme.ellipsize(this.font, text, w - 10);
		drawChip(draw, x, y, w, h, clipped, false, canJump, mouseX, mouseY, () -> {
			if (canJump) {
				this.controller.selectEntry(entryId);
				onClose();
			}
		});
	}

	private void drawChip(
			GuiDraw draw,
			int x,
			int y,
			int w,
			int h,
			String label,
			boolean active,
			boolean enabled,
			int mouseX,
			int mouseY,
			Runnable action) {
		boolean hovered = enabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
		int bg = !enabled ? SlateTheme.PANEL_BG
				: (active ? (hovered ? SlateTheme.ACCENT_FILL_HOVER : SlateTheme.ACCENT_FILL)
						: (hovered ? SlateTheme.SURFACE_HOVER : SlateTheme.SURFACE_BG));
		int border = !enabled ? SlateTheme.BORDER_SUBTLE
				: (active || hovered ? SlateTheme.ACCENT_CYAN : SlateTheme.BORDER_SUBTLE);
		int fg = !enabled ? SlateTheme.TEXT_DISABLED : SlateTheme.TEXT_PRIMARY;

		draw.fill(x, y, x + w, y + h, bg);
		draw.outline(x, y, w, h, border);
		String clipped = SlateTheme.ellipsize(this.font, label, Math.max(8, w - 6));
		SlateTheme.drawCenteredText(draw, this.font, clipped, x + w / 2, y + (h - 8) / 2, fg);
		if (enabled && action != null) {
			this.clickTargets.add(new ClickTarget(x, y, w, h, action));
		}
	}

	private String toggleLabel(String key, boolean on) {
		return Component.translatable(key).getString() + ": " + (on ? "ON" : "OFF");
	}

	private void switchMode(TableMode next) {
		this.mode = next;
		rescanWorld();
		if (this.titleBox != null) {
			this.titleBox.setValue(buildDefaultTitle());
		}
		rebuildPreviewTexture();
	}

	private void pasteAndClose() {
		if (this.currentPreviewPng == null) {
			return;
		}
		String caption = this.titleBox != null ? this.titleBox.getValue().trim() : "";
		Map<String, String> props;
		if (this.mode == TableMode.EXPEDITION) {
			props = Map.of(
					"atlas:map", "true",
					"atlas:style", this.style.id(),
					"atlas:pins", Integer.toString(this.expeditionStops.size()));
		} else if (this.currentScan != null) {
			props = AtlasSurfaceScanner.buildMapProps(
					this.currentScan,
					new AtlasMapOptions(this.radiusBlocks, this.style, this.showMemoryPins,
							this.showTrail, this.showWorldPois, this.showChunkGrid, this.showPlayer, caption, ""),
					this.activePins.size(),
					this.currentScan.worldPois().size());
		} else {
			props = Map.of("atlas:map", "true");
		}
		AtlasSurfaceScanner.placeMapImage(
				this.controller, this.pageIndex, this.pageX, this.pageY, this.currentPreviewPng, caption, props);
		onClose();
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (handleMouseClicked(event.x(), event.y(), event.button())) {
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_ESCAPE) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}
	//? } else {
	/*@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (handleMouseClicked(mx, my, button)) {
			return true;
		}
		return super.mouseClicked(mx, my, button);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == InputConstants.KEY_ESCAPE) {
			onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}*/
	//? }

	private boolean handleMouseClicked(double mx, double my, int button) {
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			for (ClickTarget target : this.clickTargets) {
				if (target.contains(mx, my)) {
					target.action().run();
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public void onClose() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			McCompat.setScreen(mc, this.parent);
		}
	}

	@Override
	public void removed() {
		releasePreviewTexture();
		super.removed();
	}

	private void releasePreviewTexture() {
		if (this.previewTexture != null) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.getTextureManager() != null) {
				McCompat.releaseTexture(mc.getTextureManager(), PREVIEW_TEX_ID);
			}
			this.previewTexture.close();
			this.previewTexture = null;
		}
	}

	private static int parseIntOr(String raw, int fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return Integer.parseInt(raw.trim());
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}
}
