package com.journalatlas.client;

import com.journalatlas.core.AtlasCoords;
import com.journalatlas.core.AtlasMapRenderer;
import com.journalatlas.core.AtlasMapRenderer.SurfaceGrid;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.storage.EmbeddedAssetPool;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Samples the loaded Minecraft world around the local player from a top-down perspective,
 * renders a parchment-framed cartographic map PNG, stores it in the shared embedded asset pool,
 * and places it onto the active journal page.
 */
public final class AtlasSurfaceScanner {
	private static final Logger LOGGER = LoggerFactory.getLogger("journal_atlas_included");

	private AtlasSurfaceScanner() {
	}

	public static boolean captureAndPlaceTopDownMap(
			AlbumSessionController controller,
			int pageIndex,
			double pageX,
			double pageY) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || mc.player == null || controller == null) {
			return false;
		}

		ClientLevel level = mc.level;
		int px = mc.player.getBlockX();
		int py = mc.player.getBlockY();
		int pz = mc.player.getBlockZ();
		float yaw = mc.player.getYRot();
		String dimId = level.dimension().identifier().toString();
		boolean hasCeiling = level.dimensionType().hasCeiling();

		SurfaceGrid grid = sampleGrid(level, px, py, pz, hasCeiling);
		try {
			byte[] pngBytes = AtlasMapRenderer.renderPng(grid, yaw);
			String hash = controller.library().embeddedPool().storeImageBytes(
					pngBytes, EmbeddedAssetPool.MAX_FRAME_BADGE_DIM);
			String facing = AtlasCoords.cardinalFromYaw(yaw);
			String caption = AtlasCoords.formatDimensionName(dimId) + " (" + px + ", " + pz + ")";

			Map<String, String> props = new LinkedHashMap<>();
			props.put("embeddedHash", hash);
			props.put("caption", caption);
			props.put("atlas:map", "true");
			props.put("atlas:x", Integer.toString(px));
			props.put("atlas:y", Integer.toString(py));
			props.put("atlas:z", Integer.toString(pz));
			props.put("atlas:dim", dimId);
			props.put("atlas:facing", facing);
			props.put("atlas:radius", "64");

			controller.addWidget(pageIndex, new CanvasWidget(
					controller.nextWidgetId("atlas_map"),
					"photo",
					pageX,
					pageY,
					0.44,
					0.44,
					0.0f,
					3,
					"corners",
					props));
			return true;
		} catch (IOException ex) {
			LOGGER.error("Failed to render/store Atlas top-down map", ex);
			return false;
		}
	}

	private static SurfaceGrid sampleGrid(ClientLevel level, int centerX, int playerY, int centerZ, boolean hasCeiling) {
		int n = AtlasMapRenderer.GRID_SIZE;
		int half = n / 2;
		int[] baseRgb = new int[n * n];
		int[] heights = new int[n * n];
		boolean[] loaded = new boolean[n * n];
		boolean[] water = new boolean[n * n];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int minY = level.getMinY();

		for (int gz = 0; gz < n; gz++) {
			int wz = centerZ - half + gz;
			for (int gx = 0; gx < n; gx++) {
				int wx = centerX - half + gx;
				int idx = gz * n + gx;
				if (!level.hasChunk(wx >> 4, wz >> 4)) {
					loaded[idx] = false;
					continue;
				}
				int topY;
				if (hasCeiling) {
					topY = findCeilingDimensionSurface(level, pos, wx, wz, Math.min(level.getMaxY() - 2, playerY + 12), minY);
				} else {
					topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
				}
				if (topY < minY) {
					loaded[idx] = false;
					continue;
				}
				pos.set(wx, topY, wz);
				BlockState state = level.getBlockState(pos);
				MapColor mapColor = state.getMapColor(level, pos);
				if (mapColor == MapColor.NONE) {
					loaded[idx] = false;
					continue;
				}
				loaded[idx] = true;
				heights[idx] = topY;
				baseRgb[idx] = mapColor.col;
				water[idx] = !state.getFluidState().isEmpty();
			}
		}
		return new SurfaceGrid(baseRgb, heights, loaded, water);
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
