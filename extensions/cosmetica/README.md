# Cosmetica for Fabric 26.4

The repository's `run.bat` builds and loads this extension automatically. To install it separately, build with `gradlew cosmeticaExtensionJar` from the repository root and copy the Cosmetica JAR from `fabric/build/libs` into `vibe/extensions-jar`.

Open **Cosmetics Editor** in Client to search 1,318 accessories and 419 capes. Click an item to equip it, then click it again to edit its position, mirroring and equipment visibility. Toggle **Cosmetics** in Visual to render saved outfits. Friend Editor assignments and presets use `config/vibe/friends.json` and `config/vibe/cosmetics.json`. CustomCosmetics remains a separate core module.

Run `gradlew testCosmetica` to validate the catalog and preset behavior.

To refresh the offline catalog, run `pwsh -File tools/dump-cosmetica-assets.ps1 -RefreshCatalog` from the repository root with Python and Pillow available. The importer merges the public results into the existing snapshot.
