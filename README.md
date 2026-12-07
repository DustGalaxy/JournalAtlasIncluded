<p align="center">
  <img src="docs/banner.png" alt="Journal Included: Atlas" width="680" />
</p>

# Journal Included: Atlas

An official **100% client-side** cartography addon for **[Journal Included](https://github.com/DustGalaxy/JournalIncluded)** supporting Minecraft **`1.21.1`**, **`1.21.11`**, and **`26.3`**.

Automatically records your coordinates, dimension, and compass direction on every captured memory, enriches card backs with portal math & live distance, and lets you capture HD `512×512` top-down aerial maps, Story Expedition routes, and Before/After comparisons directly onto your scrapbook pages.

---

## Key Features

- **Automatic Geotagging & Timeline Location Search**:
  - Records `XYZ` coordinates, dimension, and cardinal compass facing (`N`, `NE`, `E`, etc.) on every photo and clip captured in **Journal Included**.
  - Filter the timeline rail by dimension (`overworld`, `nether`, `end`), coordinates, or compass direction.
- **Smart Card-Back Cartography**:
  - Flipped photo/clip cards and pasted maps display a **Dimension Postal Stamp**, `XYZ`, compass facing, scanned radius, memory/POI counts, **Nether ↔ Overworld portal coordinate conversion** (`×8` / `÷8`), and **live relative distance** from your current position.
- **Interactive Cartographer's Table (`Right-Click Page → Open Cartographer's Table...`)**:
  - **Area Map (`64m` / `128m` / `256m`)**: Live `512×512` top-down surface preview in **3 cartographic styles** (`Parchment`, `Color Atlas`, `Blueprint`) with water bathymetry, terrain relief shading, 8-point compass rose, scale bar, title cartouche, chunk grid, memory pins, chronological dashed adventure trail, named banners, and Nether portals.
  - **Expedition Map**: Generates a `512×512` chronological route map connecting all geotagged memories in the active Story with total travel distance.
  - **Before / After Comparison (`Compare / Inspect Map...`)**: Re-scans an existing pasted map's exact coordinates and renders either a **Split View** or **Highlight Δ%** change overlay (also supports upscaling legacy `160×160` maps).
  - **Clickable Memory Pins**: Click any listed memory below the map preview to jump straight to that entry in your journal.
- **Cartographer Sticker Pack**:
  - Includes 8 custom pixel-art cartography stickers (`Compass`, `Mark X`, `Waypoint Flag`, `Watchtower`, `Nether Portal`, `Danger Skull`, `Treasure Chest`, `Harbor Anchor`) registered in the Journal Included sticker picker.

---

## Requirements

- **Minecraft**: `1.21.1`, `1.21.11`, or `26.3`
- **Fabric Loader**: `>= 0.18.0`
- **Fabric API**: matching target Minecraft version
- **Journal Included**: `>= 1.1.0`
- **Java**: `21+` (`1.21.1` / `1.21.11`), `25+` (`26.3`)

---

## Building & Testing (Stonecutter Multi-Version)

```powershell
.\gradlew.bat chiseledTest chiseledBuild --no-daemon
```

Release JARs are written to:
- `versions/1.21.1/build/libs/journal_atlas_included-1.0.0+1.21.1.jar`
- `versions/1.21.11/build/libs/journal_atlas_included-1.0.0+1.21.11.jar`
- `versions/26.3/build/libs/journal_atlas_included-1.0.0+26.3.jar`

---

## Localization & License

- Full **English (`en_us`)** and **Russian (`ru_ru`)** translations included.
- Licensed under [MIT](LICENSE).
