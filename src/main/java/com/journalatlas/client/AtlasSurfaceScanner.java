package com.journalatlas.client;

import com.journalatlas.core.AtlasCoords;
import com.journalatlas.core.AtlasMapOptions;
import com.journalatlas.core.AtlasMapOverlay;
import com.journalatlas.core.AtlasMapOverlay.MemoryPin;
import com.journalatlas.core.AtlasMapOverlay.OverlayData;
import com.journalatlas.core.AtlasMapOverlay.PoiKind;
import com.journalatlas.core.AtlasMapOverlay.WorldPoi;
import com.journalatlas.core.AtlasMapRenderer;
import com.journalatlas.core.AtlasMapRenderer.SurfaceGrid;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.scrapbook.ScrapbookPage;
import com.melttape.core.storage.EmbeddedAssetPool;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Samples the loaded Minecraft world around the local player (or target center) at 64m / 128m / 256m
 * radius with water bathymetry, named banners, and Nether portals, and places rendered maps onto pages.
 */
public final class AtlasSurfaceScanner {
	private static final Logger LOGGER = LoggerFactory.getLogger("journal_atlas_included");

	public record ScannedWorld(
			SurfaceGrid grid,
			int centerX,
			int centerY,
			int centerZ,
			float playerYaw,
			String dimId,
			int radiusBlocks,
			List<WorldPoi> worldPois) {

		public int blocksPerCell() {
			return Math.max(1, (this.radiusBlocks * 2) / AtlasMapRenderer.GRID_SIZE);
		}
	}

	private AtlasSurfaceScanner() {
	}

	public static ScannedWorld scanAroundPlayer(Minecraft mc, int radiusBlocks) {
		if (mc == null || mc.level == null || mc.player == null) {
			return null;
		}
		return scanAround(
				mc.level,
				mc.player.getBlockX(),
				mc.player.getBlockY(),
				mc.player.getBlockZ(),
				mc.player.getYRot(),
				radiusBlocks);
	}

	public static ScannedWorld scanAround(
			ClientLevel level,
			int centerX,
			int centerY,
			int centerZ,
			float playerYaw,
			int radiusBlocks) {
		int clampedRadius = (radiusBlocks == 128 || radiusBlocks == 256) ? radiusBlocks : 64;
		int blocksPerCell = Math.max(1, (clampedRadius * 2) / AtlasMapRenderer.GRID_SIZE);
		boolean hasCeiling = level.dimensionType().hasCeiling();
		//? if >=1.21.11 {
		String dimId = level.dimension().identifier().toString();
		//? } else {
		/*String dimId = level.dimension().location().toString();*/
		//? }

		List<WorldPoi> rawPois = new ArrayList<>();
		SurfaceGrid grid = sampleGrid(level, centerX, centerY, centerZ, hasCeiling, blocksPerCell, rawPois);
		collectNamedBanners(level, centerX, centerZ, AtlasMapRenderer.GRID_SIZE, blocksPerCell, rawPois);
		List<WorldPoi> worldPois = AtlasMapOverlay.deduplicatePois(rawPois, Math.max(3, 6 / blocksPerCell));
		return new ScannedWorld(grid, centerX, centerY, centerZ, playerYaw, dimId, clampedRadius, worldPois);
	}

	public static boolean captureAndPlaceTopDownMap(
			AlbumSessionController controller,
			int pageIndex,
			double pageX,
			double pageY) {
		Minecraft mc = Minecraft.getInstance();
		ScannedWorld scan = scanAroundPlayer(mc, 64);
		if (scan == null || controller == null) {
			return false;
		}
		List<MemoryPin> memoryPins = AtlasMapOverlay.collectMemoryPins(
				controller.allEntries(),
				scan.dimId(),
				scan.centerX(),
				scan.centerZ(),
				AtlasMapRenderer.GRID_SIZE,
				scan.blocksPerCell());
		OverlayData overlay = new OverlayData(memoryPins, scan.worldPois());
		String caption = AtlasCoords.formatDimensionName(scan.dimId())
				+ " (" + scan.centerX() + ", " + scan.centerZ() + ")";
		AtlasMapOptions opts = AtlasMapOptions.defaults(caption, "Radius " + scan.radiusBlocks() + "m");

		try {
			byte[] pngBytes = AtlasMapRenderer.renderPng(scan.grid(), scan.playerYaw(), overlay, opts);
			Map<String, String> props = buildMapProps(scan, opts, memoryPins.size(), scan.worldPois().size());
			return placeMapImage(controller, pageIndex, pageX, pageY, pngBytes, caption, props);
		} catch (IOException ex) {
			LOGGER.error("Failed to render/store Atlas top-down map", ex);
			return false;
		}
	}

	public static Map<String, String> buildMapProps(
			ScannedWorld scan,
			AtlasMapOptions opts,
			int pinCount,
			int poiCount) {
		Map<String, String> props = new LinkedHashMap<>();
		props.put("atlas:map", "true");
		props.put("atlas:x", Integer.toString(scan.centerX()));
		props.put("atlas:y", Integer.toString(scan.centerY()));
		props.put("atlas:z", Integer.toString(scan.centerZ()));
		props.put("atlas:dim", scan.dimId());
		props.put("atlas:facing", AtlasCoords.cardinalFromYaw(scan.playerYaw()));
		props.put("atlas:radius", Integer.toString(opts.radiusBlocks()));
		props.put("atlas:style", opts.style().id());
		if (pinCount > 0) {
			props.put("atlas:pins", Integer.toString(pinCount));
		}
		if (poiCount > 0) {
			props.put("atlas:pois", Integer.toString(poiCount));
		}
		return props;
	}

	public static boolean placeMapImage(
			AlbumSessionController controller,
			int pageIndex,
			double pageX,
			double pageY,
			byte[] pngBytes,
			String caption,
			Map<String, String> extraProps) {
		if (controller == null || pngBytes == null || pngBytes.length == 0) {
			return false;
		}
		try {
			String hash = controller.library().embeddedPool().storeImageBytes(
					pngBytes, EmbeddedAssetPool.MAX_FRAME_BADGE_DIM);
			Map<String, String> props = new LinkedHashMap<>();
			if (extraProps != null) {
				props.putAll(extraProps);
			}
			props.put("embeddedHash", hash);
			props.put("caption", caption != null ? caption : "");

			controller.addWidget(pageIndex, new CanvasWidget(
					controller.nextWidgetId("atlas_map"),
					"photo",
					pageX,
					pageY,
					0.46,
					0.46,
					0.0f,
					3,
					"corners",
					props));
			return true;
		} catch (IOException ex) {
			LOGGER.error("Failed to store Atlas map image", ex);
			return false;
		}
	}

	public static Optional<CanvasWidget> findTargetAtlasMapWidget(
			AlbumSessionController controller,
			int pageIndex) {
		if (controller == null || controller.activeBook() == null) {
			return Optional.empty();
		}
		String selectedId = controller.selectedWidgetId();
		if (selectedId != null && !selectedId.isBlank()) {
			Optional<CanvasWidget> selected = controller.findWidget(pageIndex, selectedId);
			if (selected.isPresent() && isAtlasMapWidget(selected.get())) {
				return selected;
			}
		}
		List<ScrapbookPage> pages = controller.activeBook().pages;
		if (pageIndex < 0 || pageIndex >= pages.size()) {
			return Optional.empty();
		}
		List<CanvasWidget> widgets = pages.get(pageIndex).widgets;
		for (int i = widgets.size() - 1; i >= 0; i--) {
			CanvasWidget w = widgets.get(i);
			if (isAtlasMapWidget(w)) {
				return Optional.of(w);
			}
		}
		return Optional.empty();
	}

	private static boolean isAtlasMapWidget(CanvasWidget widget) {
		return widget != null
				&& widget.properties != null
				&& "true".equals(widget.properties.get("atlas:map"))
				&& EmbeddedAssetPool.isValidHash(widget.properties.get("embeddedHash"));
	}

	private static SurfaceGrid sampleGrid(
			ClientLevel level,
			int centerX,
			int playerY,
			int centerZ,
			boolean hasCeiling,
			int blocksPerCell,
			List<WorldPoi> rawPois) {
		int n = AtlasMapRenderer.GRID_SIZE;
		int halfBlocks = (n * blocksPerCell) / 2;
		int[] baseRgb = new int[n * n];
		int[] heights = new int[n * n];
		boolean[] loaded = new boolean[n * n];
		boolean[] water = new boolean[n * n];
		int[] waterDepth = new int[n * n];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		//? if >=1.21.2 {
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		//? } else {
		/*int minY = level.getMinBuildHeight();
		int maxY = level.getMaxBuildHeight();*/
		//? }

		for (int gz = 0; gz < n; gz++) {
			int wz = centerZ - halfBlocks + gz * blocksPerCell;
			for (int gx = 0; gx < n; gx++) {
				int wx = centerX - halfBlocks + gx * blocksPerCell;
				int idx = gz * n + gx;
				if (!level.hasChunk(wx >> 4, wz >> 4)) {
					loaded[idx] = false;
					continue;
				}
				int topY;
				if (hasCeiling) {
					topY = findCeilingDimensionSurface(level, pos, wx, wz, Math.min(maxY - 2, playerY + 12), minY);
				} else {
					topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
				}
				if (topY < minY) {
					loaded[idx] = false;
					continue;
				}
				pos.set(wx, topY, wz);
				BlockState state = level.getBlockState(pos);
				if (state.is(Blocks.NETHER_PORTAL)) {
					rawPois.add(new WorldPoi(gx, gz, PoiKind.NETHER_PORTAL, 0xA855F7, "Portal"));
				} else if (!hasCeiling && topY + 1 < maxY) {
					pos.set(wx, topY + 1, wz);
					if (level.getBlockState(pos).is(Blocks.NETHER_PORTAL)) {
						rawPois.add(new WorldPoi(gx, gz, PoiKind.NETHER_PORTAL, 0xA855F7, "Portal"));
					}
					pos.set(wx, topY, wz);
				}
				MapColor mapColor = state.getMapColor(level, pos);
				if (mapColor == MapColor.NONE) {
					loaded[idx] = false;
					continue;
				}
				loaded[idx] = true;
				heights[idx] = topY;
				baseRgb[idx] = mapColor.col;
				boolean isFluid = !state.getFluidState().isEmpty();
				water[idx] = isFluid;
				if (isFluid) {
					int depth = 1;
					for (int d = 1; d <= 14 && (topY - d) >= minY; d++) {
						pos.set(wx, topY - d, wz);
						if (level.getBlockState(pos).getFluidState().isEmpty()) {
							break;
						}
						depth++;
					}
					waterDepth[idx] = depth;
				}
			}
		}
		return new SurfaceGrid(baseRgb, heights, loaded, water, waterDepth);
	}

	private static void collectNamedBanners(
			ClientLevel level,
			int centerX,
			int centerZ,
			int gridSize,
			int blocksPerCell,
			List<WorldPoi> rawPois) {
		int halfBlocks = (gridSize * blocksPerCell) / 2;
		int minX = centerX - halfBlocks;
		int maxX = minX + gridSize * blocksPerCell - 1;
		int minZ = centerZ - halfBlocks;
		int maxZ = minZ + gridSize * blocksPerCell - 1;

		int minCx = minX >> 4;
		int maxCx = maxX >> 4;
		int minCz = minZ >> 4;
		int maxCz = maxZ >> 4;

		for (int cz = minCz; cz <= maxCz; cz++) {
			for (int cx = minCx; cx <= maxCx; cx++) {
				if (!level.hasChunk(cx, cz)) {
					continue;
				}
				LevelChunk chunk = level.getChunk(cx, cz);
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if (be instanceof BannerBlockEntity banner && banner.getCustomName() != null) {
						BlockPos bpos = banner.getBlockPos();
						int gx = Math.floorDiv(bpos.getX() - minX, blocksPerCell);
						int gz = Math.floorDiv(bpos.getZ() - minZ, blocksPerCell);
						if (gx >= 0 && gx < gridSize && gz >= 0 && gz < gridSize) {
							int color = banner.getBaseColor().getMapColor().col;
							rawPois.add(new WorldPoi(gx, gz, PoiKind.BANNER, color, banner.getCustomName().getString()));
						}
					}
				}
			}
		}
	}

	private static int findCeilingDimensionSurface(
			ClientLevel level, BlockPos.MutableBlockPos pos, int wx, int wz, int startY, int minY) {
		boolean sawAir = false;
		for (int y = startY; y >= minY; y--) {
			pos.set(wx, y, wz);
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) {
				sawAir = true;
			} else if (sawAir && state.getMapColor(level, pos) != MapColor.NONE) {
				return y;
			}
		}
		return minY - 1;
	}
}
