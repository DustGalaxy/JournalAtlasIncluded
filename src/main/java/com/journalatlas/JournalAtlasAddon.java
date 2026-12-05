package com.journalatlas;

import com.journalatlas.client.AtlasSurfaceScanner;
import com.journalatlas.core.AtlasCoords;
import com.melttape.api.CardBackSectionProvider;
import com.melttape.api.MeltTapeAddon;
import com.melttape.api.MeltTapeAddonRegistrar;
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
				extraFields.put("atlas:dim", mc.level.dimension().identifier().toString());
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
				if (!x.isEmpty() && !y.isEmpty() && !z.isEmpty()) {
					rows.add(new SectionRow("XYZ", x + ", " + y + ", " + z, 0xFFF59E0B));
				}
				if (!facing.isEmpty()) {
					rows.add(new SectionRow("Dir", facing));
				}
				if (!radius.isEmpty()) {
					rows.add(new SectionRow("Area", radius + "m"));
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
				return "atlas_topdown_map";
			}

			@Override
			public String labelTranslationKey() {
				return "journal_atlas.menu.add_topdown_map";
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
				AtlasSurfaceScanner.captureAndPlaceTopDownMap(controller, pageIndex, pageX, pageY);
			}
		});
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
