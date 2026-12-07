package com.journalatlas;

import com.journalatlas.client.AtlasCartographerScreen;
import com.journalatlas.client.AtlasSurfaceScanner;
import com.journalatlas.core.AtlasCoords;
import com.journalatlas.core.AtlasCoords.DimensionStamp;
import com.melttape.api.CardBackSectionProvider;
import com.melttape.api.MeltTapeAddon;
import com.melttape.api.MeltTapeAddonRegistrar;
import com.melttape.api.StickerPackDescriptor;
import com.melttape.api.StickerPackDescriptor.StickerEntry;
import com.melttape.client.compat.McCompat;
import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.CanvasWidget;
import com.melttape.core.storage.ScrapbookEntryMetadata;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * Official Atlas addon for Journal Included:
 * records coordinates &amp; compass direction, filters memories by dimension/location,
 * enriches card backs with cartographic metadata, and captures top-down aerial maps.
 */
public final class JournalAtlasAddon implements MeltTapeAddon {
	@Override
	public String addonId() {
		return "journal_atlas_included";
	}

	@Override
	public String displayName() {
		return "Journal Included: Atlas";
	}

	@Override
	public void onRegister(MeltTapeAddonRegistrar registrar) {
		registrar.registerCaptureMetadataContributor(new com.melttape.api.CaptureMetadataContributor() {
			@Override
			public String contributorId() {
				return "atlas_coords";
			}

			@Override
			public void populateExtraFields(Map<String, String> extraFields) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null || mc.player == null || mc.level == null) {
					return;
				}
				extraFields.put("atlas:x", Integer.toString(mc.player.getBlockX()));
				extraFields.put("atlas:y", Integer.toString(mc.player.getBlockY()));
				extraFields.put("atlas:z", Integer.toString(mc.player.getBlockZ()));
				extraFields.put("atlas:facing", AtlasCoords.cardinalFromYaw(mc.player.getYRot()));
				extraFields.put("atlas:dim", McCompat.dimensionId(mc));
			}
		});

		registrar.registerCardBackSectionProvider(new CardBackSectionProvider() {
			@Override
			public String sectionId() {
				return "atlas_cartography";
			}

			@Override
			public String titleTranslationKey() {
				return "journal_atlas.section.title";
			}

			@Override
			public int order() {
				return 50;
			}

			@Override
			public List<SectionRow> buildRows(ScrapbookEntryMetadata entry, CanvasWidget widget) {
				List<SectionRow> rows = new ArrayList<>();
				String x = propOrExtra(widget, entry, "atlas:x");
				String y = propOrExtra(widget, entry, "atlas:y");
				String z = propOrExtra(widget, entry, "atlas:z");
				String facing = propOrExtra(widget, entry, "atlas:facing");
				String radius = widget != null && widget.properties != null
						? widget.properties.getOrDefault("atlas:radius", "")
						: "";
				String pins = widget != null && widget.properties != null
						? widget.properties.getOrDefault("atlas:pins", "")
						: "";
				String pois = widget != null && widget.properties != null
						? widget.properties.getOrDefault("atlas:pois", "")
						: "";
				String dim = propOrExtra(widget, entry, "atlas:dim");
				if (dim.isEmpty() && entry != null) {
					dim = entry.dimension != null ? entry.dimension : "";
				}
				Integer yi = parseIntOrNull(y);
				if (!dim.isEmpty() || yi != null) {
					DimensionStamp stamp = AtlasCoords.formatDimensionStamp(dim, yi);
					rows.add(new SectionRow("Stamp", stamp.text(), stamp.accentColor()));
				}
				if (!x.isEmpty() && !y.isEmpty() && !z.isEmpty()) {
					rows.add(new SectionRow("XYZ", x + ", " + y + ", " + z, 0xFFF59E0B));
				}
				if (!facing.isEmpty()) {
					rows.add(new SectionRow("Dir", facing));
				}
				if (!radius.isEmpty()) {
					rows.add(new SectionRow("Area", radius + "m"));
				}
				if (!pins.isEmpty()) {
					rows.add(new SectionRow("Memories", pins, 0xFF38BDF8));
				}
				if (!pois.isEmpty()) {
					rows.add(new SectionRow("POIs", pois, 0xFFA855F7));
				}
				Integer xi = parseIntOrNull(x);
				Integer zi = parseIntOrNull(z);
				if (xi != null && zi != null) {
					String portal = AtlasCoords.formatPortalEquivalent(dim, xi, zi);
					if (!portal.isEmpty()) {
						rows.add(new SectionRow("Portal", portal));
					}
					Minecraft mc = Minecraft.getInstance();
					if (mc != null && mc.player != null && mc.level != null) {
						String curDim = McCompat.dimensionId(mc);
						if (dim.isEmpty() || curDim.equalsIgnoreCase(dim)) {
							String dist = AtlasCoords.formatRelativeDistance(
									mc.player.getBlockX(), mc.player.getBlockZ(), xi, zi);
							rows.add(new SectionRow("Dist", dist, 0xFF34D399));
						}
					}
				}
				return rows;
			}
		});

		registrar.registerTimelineFilter(new com.melttape.api.TimelineFilterContributor() {
			@Override
			public String filterId() {
				return "atlas_location";
			}

			@Override
			public boolean matches(ScrapbookEntryMetadata entry, String queryToken) {
				if (entry == null) {
					return false;
				}
				String x = entry.extraFields != null ? entry.extraFields.getOrDefault("atlas:x", "") : "";
				String z = entry.extraFields != null ? entry.extraFields.getOrDefault("atlas:z", "") : "";
				String facing = entry.extraFields != null ? entry.extraFields.getOrDefault("atlas:facing", "") : "";
				return AtlasCoords.matchesTimelineQuery(entry.dimension, x, z, facing, queryToken);
			}
		});

		registrar.registerPageContextAction(new com.melttape.api.PageContextActionContributor() {
			@Override
			public String actionId() {
				return "atlas_cartographer_table";
			}

			@Override
			public String labelTranslationKey() {
				return "journal_atlas.menu.cartographer_table";
			}

			@Override
			public int accentColor() {
				return 0xFFF59E0B;
			}

			@Override
			public boolean isAvailable(AlbumSessionController controller, int pageIndex) {
				Minecraft mc = Minecraft.getInstance();
				return controller != null && mc != null && mc.level != null && mc.player != null;
			}

			@Override
			public void execute(AlbumSessionController controller, int pageIndex, double pageX, double pageY) {
				Minecraft mc = Minecraft.getInstance();
				if (mc != null) {
					McCompat.setScreen(mc, new AtlasCartographerScreen(
							McCompat.currentScreen(mc), controller, pageIndex, pageX, pageY, false));
				}
			}
		});

		registrar.registerPageContextAction(new com.melttape.api.PageContextActionContributor() {
			@Override
			public String actionId() {
				return "atlas_inspect_map_pins";
			}

			@Override
			public String labelTranslationKey() {
				return "journal_atlas.menu.inspect_map_pins";
			}

			@Override
			public int accentColor() {
				return 0xFF38BDF8;
			}

			@Override
			public boolean isAvailable(AlbumSessionController controller, int pageIndex) {
				Minecraft mc = Minecraft.getInstance();
				return controller != null
						&& mc != null
						&& mc.level != null
						&& mc.player != null
						&& AtlasSurfaceScanner.findTargetAtlasMapWidget(controller, pageIndex).isPresent();
			}

			@Override
			public void execute(AlbumSessionController controller, int pageIndex, double pageX, double pageY) {
				Minecraft mc = Minecraft.getInstance();
				if (mc != null) {
					McCompat.setScreen(mc, new AtlasCartographerScreen(
							McCompat.currentScreen(mc), controller, pageIndex, pageX, pageY, true));
				}
			}
		});

		registrar.registerStickerPack(new StickerPackDescriptor(
				"atlas_cartographer",
				"Atlas Cartographer",
				"DustGalaxy",
				List.of(
						stickerEntry("compass", "Compass"),
						stickerEntry("mark_x", "Mark X"),
						stickerEntry("flag", "Waypoint Flag"),
						stickerEntry("tower", "Watchtower"),
						stickerEntry("portal", "Nether Portal"),
						stickerEntry("skull", "Danger Skull"),
						stickerEntry("chest", "Treasure Chest"),
						stickerEntry("anchor", "Harbor Anchor"))));
	}

	private static StickerEntry stickerEntry(String id, String displayName) {
		return new StickerEntry(
				id,
				displayName,
				"journal_atlas_included:textures/stickers/" + id + ".png",
				null);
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

	private static String propOrExtra(CanvasWidget widget, ScrapbookEntryMetadata entry, String key) {
		if (widget != null && widget.properties != null) {
			String val = widget.properties.getOrDefault(key, "").trim();
			if (!val.isEmpty()) {
				return val;
			}
		}
		if (entry != null && entry.extraFields != null) {
			return entry.extraFields.getOrDefault(key, "").trim();
		}
		return "";
	}
}
