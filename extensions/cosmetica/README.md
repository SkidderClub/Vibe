# Cosmetica for Fabric 26.4

Fabric builds Cosmetica into the Vibe client JAR. Open Cosmetics Editor from the Client category to create and edit presets.

Open **Cosmetics Editor** in Client to search 1,318 accessories and 419 capes. Click a catalog item to equip it, then click it in the Equipped panel to edit its position, mirroring and equipment visibility. Toggle **Cosmetics** in Visual to render saved outfits. Friend Editor assignments and presets use `config/vibe/friends.json` and `config/vibe/cosmetics.json`. CustomCosmetics remains a separate core module.

Run `gradlew testCosmetica` to validate the catalog and preset behavior.

To refresh the offline catalog, run `pwsh -File tools/dump-cosmetica-assets.ps1 -RefreshCatalog` from the repository root with Python and Pillow available. The importer merges the public results into the existing snapshot.
