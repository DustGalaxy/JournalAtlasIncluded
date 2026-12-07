# Modrinth Upload Data — Journal Included: Atlas `v1.0.0`

## Project Settings
- **Name**: `Journal Included: Atlas`
- **Summary**: `Official cartography addon for Journal Included: geotags memories, adds Nether portal math & live distance on card backs, and captures HD 512×512 aerial & expedition maps.`
- **Environment**: `Client-side` (Client: Required, Server: Unsupported)
- **License**: `MIT`
- **Dependencies**:
  - `Journal Included` (`journal-included`) — **Required** (`>= 1.1.0`)
  - `Fabric API` (`fabric-api`) — **Required**
  *(Do NOT add `minecraft`, `fabricloader`, or `java` here — Modrinth reads them from `fabric.mod.json`.)*

---

## Version Upload Files (Compiled JARs only — never `-sources.jar`)
- **MC `26.3`**: `dist/26.3/journal_atlas_included-1.0.0+26.3.jar` (or `JournalAtlasIncluded/versions/26.3/build/libs/journal_atlas_included-1.0.0+26.3.jar`)
- **MC `1.21.11`**: `dist/1.21.11/journal_atlas_included-1.0.0+1.21.11.jar` (or `JournalAtlasIncluded/versions/1.21.11/build/libs/journal_atlas_included-1.0.0+1.21.11.jar`)
- **MC `1.21.1`**: `dist/1.21.1/journal_atlas_included-1.0.0+1.21.1.jar` (or `JournalAtlasIncluded/versions/1.21.1/build/libs/journal_atlas_included-1.0.0+1.21.1.jar`)

---

## Player-Facing Changelog (`v1.0.0`)

```markdown
Initial release of **Journal Included: Atlas** for Minecraft **1.21.1**, **1.21.11**, and **26.3** (requires **Journal Included 1.1.0+**).

### What's New
- **Automatic Geotagging & Search**: Every photo and clip now records your `XYZ` coordinates, dimension, and compass direction, and you can filter your timeline by dimension, coordinates, or facing.
- **Smart Card Backs**: Flip any photo, clip, or pasted map to see a Dimension Postal Stamp, Nether ↔ Overworld portal coordinate conversion, and live distance from where you are standing.
- **Cartographer's Table**: Right-click any journal page and open the Cartographer's Table to preview and paste HD `512×512` top-down maps (`64m`, `128m`, or `256m` radius) in three styles (**Parchment**, **Color Atlas**, and **Blueprint**), complete with water depth shading, memory pins, adventure trails, named banners, and Nether portals.
- **Expedition & Before/After Maps**: Generate a Story-wide chronological route map, or select any pasted map and choose *Compare / Inspect Map...* to render a **Split View** or **Highlight Δ%** comparison showing how your build changed over time.
- **Cartographer Sticker Pack**: Adds 8 pixel-art cartography stickers (Compass, Mark X, Waypoint Flag, Watchtower, Nether Portal, Danger Skull, Treasure Chest, and Harbor Anchor).
- **Full English & Russian Localization**.
```
