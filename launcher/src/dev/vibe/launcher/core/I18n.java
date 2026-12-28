package dev.vibe.launcher.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * English/German interface text. Like Vibe's LanguageManager, the English text
 * is the key, so untranslated strings simply stay English. Placeholders are
 * {@code {0}}, {@code {1}} and so on.
 */
public final class I18n {
    private static final Map<String, String> GERMAN = new HashMap<String, String>();
    private static volatile boolean german;

    private I18n() { }

    /**
     * @param setting "auto", "en" or "de"
     * @param clientLanguage the language chosen in Vibe itself, e.g. "German"
     */
    public static void init(String setting, String clientLanguage) {
        if ("de".equals(setting)) german = true;
        else if ("en".equals(setting)) german = false;
        else if (clientLanguage != null && !clientLanguage.isEmpty() && !"auto".equals(clientLanguage)) german = "German".equalsIgnoreCase(clientLanguage);
        else german = "de".equals(Locale.getDefault().getLanguage());
    }

    public static boolean german() { return german; }

    public static String t(String english, Object... arguments) {
        String text = english;
        if (german) {
            String translated = GERMAN.get(english);
            if (translated != null) text = translated;
        }
        for (int index = 0; index < arguments.length; index++) text = text.replace("{" + index + "}", String.valueOf(arguments[index]));
        return text;
    }

    /** "3 minutes ago" style age of a timestamp. */
    public static String ago(long time) {
        if (time <= 0) return "";
        long seconds = Math.max(0, (System.currentTimeMillis() - time) / 1000);
        if (seconds < 60) return t("just now");
        long minutes = seconds / 60;
        if (minutes < 60) return minutes == 1 ? t("1 minute ago") : t("{0} minutes ago", minutes);
        long hours = minutes / 60;
        if (hours < 24) return hours == 1 ? t("1 hour ago") : t("{0} hours ago", hours);
        long days = hours / 24;
        if (days < 30) return days == 1 ? t("yesterday") : t("{0} days ago", days);
        long months = days / 30;
        if (months < 12) return months == 1 ? t("1 month ago") : t("{0} months ago", months);
        long years = days / 365;
        return years <= 1 ? t("1 year ago") : t("{0} years ago", years);
    }

    /** Localises a changelog date such as "27 December 2026"; other text stays as it is. */
    public static String date(String text) {
        String[] parts = text.split(" ");
        if (!german || parts.length != 3) return text;
        String month = GERMAN.get(parts[1]);
        return month == null ? text : parts[0] + ". " + month + " " + parts[2];
    }

    private static void de(String english, String german) { GERMAN.put(english, german); }

    static {
        // Extensions
        de("Extensions", "Erweiterungen");
        de("Add JAR", "JAR hinzufügen");
        de("Extensions added", "Erweiterungen hinzugefügt");
        de("Choose what Vibe includes. Changes take effect on the next launch.", "Wähle deine Vibe-Erweiterungen. Änderungen gelten ab dem nächsten Start.");
        de("Install custom extensions from a JAR file.", "Installiere eigene Erweiterungen aus einer JAR-Datei.");
        de("Browse for a JAR", "JAR-Datei auswählen");
        de("Release to install the extension", "Loslassen, um die Erweiterung zu installieren");
        de("Drop extension JARs anywhere in this window", "Erweiterungs-JARs in dieses Fenster ziehen");
        de("Vibe extensions (*.jar)", "Vibe-Erweiterungen (*.jar)");
        de("Cosmetica accessories and editor. CustomCosmetics is included in Vibe.", "Cosmetica-Accessoires und Editor. CustomCosmetics ist in Vibe enthalten.");
        de("Runs the Grim anticheat on your own packets and shows its flags in chat.", "Lässt das Anticheat Grim deine eigenen Pakete prüfen und zeigt seine Meldungen im Chat.");
        de("The Test module for extension developers.", "Das Test-Modul für Erweiterungsentwickler.");
        de("Ready on next launch", "Bereit ab dem nächsten Start");
        de("Available with Vibe", "Mit Vibe verfügbar");
        de("Not installed", "Nicht installiert");
        de("Enabled", "Aktiviert");
        de("Disabled", "Deaktiviert");
        de("Requires Vibe {0}", "Benötigt Vibe {0}");
        de("Could not change the extension", "Erweiterung konnte nicht geändert werden");
        de("Could not remove the extension", "Erweiterung konnte nicht entfernt werden");
        de("Drop to add mods or extensions", "Loslassen, um Mods oder Erweiterungen hinzuzufügen");
        de("JAR files are copied into Vibe's mods or extensions folder", "JAR-Dateien werden in Vibes Mods- oder Erweiterungsordner kopiert");
        de("{0}: Vibe extensions must be .jar files", "{0}: Vibe-Erweiterungen müssen JAR-Dateien sein");
        de("{0} could not be downloaded.", "{0} konnte nicht heruntergeladen werden.");
        de("{0} was damaged during the download and was discarded.", "{0} wurde beim Download beschädigt und verworfen.");
        de("{0} has no checksum and was not installed.", "{0} hat keine Prüfsumme und wurde nicht installiert.");
        de("{0} could not be prepared", "{0} konnte nicht vorbereitet werden");
        de("{0} is not available", "{0} ist nicht verfügbar");
        de("Vibe {0} was published without {1}. Pick a newer version on the Versions page.", "Vibe {0} wurde ohne {1} veröffentlicht. Wähle auf der Versionen-Seite eine neuere Version.");
        de("The casino with its slots, and the CounterStrike hand animations with knives, guns and skins.", "Das Casino mit seinen Slots und die CounterStrike-Handanimationen mit Messern, Waffen und Skins.");
        de("GTA7 and GTA8: Los Vibes.", "GTA7 und GTA8: Los Vibes.");
        de("Battlefront 3 with its heroes, vehicles and maps.", "Battlefront 3 mit Helden, Fahrzeugen und Karten.");
        de("Cosmetica accessories and the Cosmetic Editor. CustomCosmetics is included in Vibe.", "Cosmetica-Accessoires und der Cosmetic Editor. CustomCosmetics ist in Vibe enthalten.");
        de("Your own player and item models. Put them into config/vibe/models.", "Eigene Spieler- und Gegenstandsmodelle. Lege sie in config/vibe/models.");
        de("The ClickGUI themes Futuristic, NeverLose, Xanax, PacketV3, SuizideX, Wurst, Diablo, Fan and Codex.", "Die ClickGUI-Themes Futuristic, NeverLose, Xanax, PacketV3, SuizideX, Wurst, Diablo, Fan und Codex.");
        de("The older AIAura and AIAuraV2 modules for testing.", "Die älteren Module AIAura und AIAuraV2 zum Testen.");
        de("Included mods", "Enthaltene Mods");
        de("Select all", "Alle auswählen");
        de("Unselect all", "Alle abwählen");
        de("Your mods", "Deine Mods");
        de("Choose which mods Vibe starts with and add your own Fabric 26.4 mods. Changes take effect on the next launch.", "Wähle, mit welchen Mods Vibe startet, und füge eigene Fabric-26.4-Mods hinzu. Änderungen gelten ab dem nächsten Start.");
        de("Fabric mods (*.jar)", "Fabric-Mods (*.jar)");
        de("Drop .jar files onto the launcher or use Add mods.", "Zieh .jar-Dateien auf den Launcher oder nutze „Mods hinzufügen“.");
        de("Fabric mods for Minecraft 26.4 as .jar files", "Fabric-Mods für Minecraft 26.4 als .jar-Dateien");
        de("Faster rendering and more video settings.", "Schnellere Darstellung und mehr Grafikeinstellungen.");
        de("Shader packs.", "Shaderpacks.");
        de("More switches for particles, fog and animations.", "Mehr Schalter für Partikel, Nebel und Animationen.");
        de("A clearer video settings screen for Sodium.", "Eine übersichtlichere Grafikseite für Sodium.");
        de("Faster game logic.", "Schnellere Spiellogik.");
        de("Lower memory use.", "Weniger Speicherverbrauch.");
        de("Faster text, menus and entities.", "Schnellere Texte, Menüs und Objekte.");
        de("Lighter network handling.", "Sparsamere Netzwerkverarbeitung.");
        de("Joins servers of other Minecraft versions.", "Verbindet mit Servern anderer Minecraft-Versionen.");
        de("Voice chat on servers that support it.", "Sprachchat auf Servern, die ihn unterstützen.");
        de("Saves the world of a server as a single-player world. Start it from the Esc menu.", "Speichert die Welt eines Servers als Einzelspielerwelt. Start im Esc-Menü.");
        de("Downloading World Downloader", "World Downloader wird heruntergeladen");
        de("Minecraft 26.4 + Fabric", "Minecraft 26.4 + Fabric");
        de("The launcher keeps its own Eclipse Temurin runtime, verified by checksum. Minecraft 26.4 runs on Java 25.", "Der Launcher nutzt eine eigene, per Prüfsumme verifizierte Eclipse-Temurin-Runtime. Minecraft 26.4 läuft mit Java 25.");
        de("Minecraft, Fabric and its libraries are downloaded again. Versions, worlds, settings and mods are kept.", "Minecraft, Fabric und die Bibliotheken werden erneut heruntergeladen. Versionen, Welten, Einstellungen und Mods bleiben erhalten.");
        de("Fabric could not be downloaded", "Fabric konnte nicht heruntergeladen werden");
        de("Fabric's download server did not answer. Try again in a few minutes or use Settings → Troubleshooting → Repair game files.", "Der Downloadserver von Fabric hat nicht geantwortet. Versuche es in ein paar Minuten erneut oder nutze Einstellungen → Fehlerbehebung → Spieldateien reparieren.");
        de("Not a Fabric mod", "Kein Fabric-Mod");
        de("Vibe 26.4 loads Fabric mods for Minecraft 26.4. Look for that version.", "Vibe 26.4 lädt Fabric-Mods für Minecraft 26.4. Suche nach dieser Version.");
        // Time
        de("just now", "gerade eben");
        de("1 minute ago", "vor 1 Minute");
        de("{0} minutes ago", "vor {0} Minuten");
        de("1 hour ago", "vor 1 Stunde");
        de("{0} hours ago", "vor {0} Stunden");
        de("yesterday", "gestern");
        de("{0} days ago", "vor {0} Tagen");
        de("1 month ago", "vor 1 Monat");
        de("{0} months ago", "vor {0} Monaten");
        de("1 year ago", "vor 1 Jahr");
        de("{0} years ago", "vor {0} Jahren");

        // Installation
        de("Vibe could not be downloaded. Check your internet connection and try again.",
                "Vibe konnte nicht heruntergeladen werden. Prüfe deine Internetverbindung und versuche es erneut.");
        de("Checking what changed", "Prüfe Änderungen");
        de("Downloading Vibe update", "Lade Vibe-Update herunter");
        de("Downloading Vibe", "Lade Vibe herunter");
        de("Unpacking Vibe", "Entpacke Vibe");
        de("Installing Vibe", "Installiere Vibe");
        de("The Vibe folder is in use. Close programs that have files open in it and try again.",
                "Der Vibe-Ordner wird gerade verwendet. Schließe Programme, die Dateien darin geöffnet haben, und versuche es erneut.");
        de("Looking up {0}", "Suche {0}");
        de("Downloading {0}", "Lade {0} herunter");
        de("Verifying {0}", "Prüfe {0}");
        de("Unpacking {0}", "Entpacke {0}");
        de("Downloading launcher {0}", "Lade Launcher {0} herunter");
        de("The launcher update failed its checksum test and was discarded.",
                "Das Launcher-Update hat die Prüfsummenkontrolle nicht bestanden und wurde verworfen.");
        de("Automatic updates only work when the launcher runs from VibeLauncher.jar.",
                "Automatische Updates funktionieren nur, wenn der Launcher aus VibeLauncher.jar gestartet wird.");
        de("Restart the launcher manually to apply this change.", "Starte den Launcher neu, um die Änderung zu übernehmen.");

        // Mods
        de("{0}: not a .jar mod file", "{0}: keine .jar-Mod-Datei");
        de("{0}: file is too large", "{0}: Datei ist zu groß");
        de("{0}: not a valid mod archive", "{0}: kein gültiges Mod-Archiv");
        de("{0}: OptiFine is already included with Vibe", "{0}: OptiFine ist in Vibe bereits enthalten");
        de("{0}: Vibe is loaded automatically", "{0}: Vibe wird automatisch geladen");
        de("{0}: Fabric mods do not work with Forge 1.8.9", "{0}: Fabric-Mods funktionieren nicht mit Forge 1.8.9");
        de("{0}: made for a newer Minecraft version", "{0}: für eine neuere Minecraft-Version gemacht");
        de("{0}: already installed", "{0}: bereits installiert");
        de("{0} already exists in that folder.", "{0} existiert bereits in diesem Ordner.");

        // Interface
        de("Vibe Launcher is already open.", "Der Vibe Launcher ist bereits geöffnet.");
        de("Vibe is running", "Vibe läuft");
        de("Checking for updates", "Suche nach Updates");
        de("Mod added", "Mod hinzugefügt");
        de("{0} mods added", "{0} Mods hinzugefügt");
        de("Some files were not added", "Einige Dateien wurden nicht hinzugefügt");
        de("Could not add mods", "Mods konnten nicht hinzugefügt werden");
        de("Could not change the mod", "Der Mod konnte nicht geändert werden");
        de("Could not remove the mod", "Der Mod konnte nicht entfernt werden");
        de("Preparing {0}", "Bereite {0} vor");
        de("{0} failed", "{0} fehlgeschlagen");
        de("Show console", "Konsole öffnen");
        de("Vibe updated", "Vibe aktualisiert");
        de("Building Vibe", "Vibe wird gebaut");
        de("Gradle is preparing the build", "Gradle bereitet den Build vor");
        de("Preparing Minecraft & Forge", "Minecraft & Forge werden vorbereitet");
        de("The first build downloads Minecraft and Forge once", "Der erste Build lädt Minecraft und Forge einmalig herunter");
        de("Compiling Vibe", "Vibe wird kompiliert");
        de("Packaging Vibe", "Vibe wird gepackt");
        de("Preparing OptiFine", "OptiFine wird vorbereitet");
        de("Starting Minecraft", "Minecraft startet");
        de("Forge is loading mods", "Forge lädt die Mods");
        de("The build failed. The console shows what went wrong.", "Der Build ist fehlgeschlagen. Die Konsole zeigt, was schiefging.");
        de("Minecraft closed unexpectedly (exit code {0}).", "Minecraft wurde unerwartet beendet (Exit-Code {0}).");
        de("Minecraft crashed", "Minecraft ist abgestürzt");
        de("Open crash report", "Absturzbericht öffnen");
        de("Stopping Vibe", "Vibe wird beendet");
        de("Updating Vibe", "Vibe wird aktualisiert");
        de("Reinstalling Vibe", "Vibe wird neu installiert");
        de("Reinstalling Java", "Java wird neu installiert");
        de("Java reinstalled", "Java neu installiert");
        de("Java 8 and Java 21 are ready.", "Java 8 und Java 21 sind bereit.");
        de("Java could not be installed", "Java konnte nicht installiert werden");
        de("Build cache cleared", "Build-Cache geleert");
        de("Vibe is compiled from scratch on the next launch.", "Beim nächsten Start wird Vibe komplett neu kompiliert.");
        de("Could not clear the build cache", "Der Build-Cache konnte nicht geleert werden");
        de("Import finished", "Import abgeschlossen");
        de("Everything was already there.", "Es war bereits alles vorhanden.");
        de("{0} items copied from .minecraft.", "{0} Einträge aus .minecraft kopiert.");
        de("Nothing imported", "Nichts importiert");
        de("You have the newest launcher.", "Du hast den neuesten Launcher.");
        de("Version {0} is available.", "Version {0} ist verfügbar.");
        de("Launcher update available", "Launcher-Update verfügbar");
        de("Checking for launcher updates", "Launcher-Updates werden gesucht");
        de("Update launcher automatically", "Launcher automatisch aktualisieren");
        de("Install new launcher releases on startup and restart the launcher.", "Neue Launcher-Versionen beim Start installieren und den Launcher neu starten.");
        de("Version {0} is downloading. The launcher will restart when ready.", "Version {0} wird heruntergeladen. Danach startet der Launcher neu.");
        de("Download JAR", "JAR herunterladen");
        de("Launcher updated", "Launcher aktualisiert");
        de("Vibe Launcher {0} is installed.", "Vibe Launcher {0} ist installiert.");
        de("The launcher JAR could not be replaced. You can download the new JAR from GitHub.", "Die Launcher-JAR konnte nicht ersetzt werden. Du kannst die neue JAR von GitHub herunterladen.");
        de("The downloaded JAR does not match launcher version {0}.", "Die heruntergeladene JAR entspricht nicht der Launcher-Version {0}.");
        de("Version {0} is ready to install.", "Version {0} kann installiert werden.");
        de("Update", "Aktualisieren");
        de("Update check failed: {0}", "Update-Prüfung fehlgeschlagen: {0}");
        de("Updating the launcher", "Launcher wird aktualisiert");
        de("Launcher update failed", "Launcher-Update fehlgeschlagen");
        de("Could not open {0}", "{0} konnte nicht geöffnet werden");
        de("Could not open the browser", "Der Browser konnte nicht geöffnet werden");
        de("Add account", "Account hinzufügen");
        de("Starts Vibe straight into its Alt Manager for Microsoft or offline sign-in.",
                "Startet Vibe direkt im Alt Manager für Microsoft- oder Offline-Anmeldung.");
        de("Reload", "Neu laden");
        de("Accounts", "Accounts");
        de("Choose the account Vibe signs in with. New accounts are added in Vibe's own Alt Manager.",
                "Wähle den Account, mit dem Vibe sich anmeldet. Neue Accounts fügst du im Alt Manager von Vibe hinzu.");
        de("Sign-in tokens stay in Vibe's encrypted vault. The launcher only reads names and passes your choice to Vibe; it never sees or stores passwords or tokens.",
                "Anmelde-Tokens bleiben im verschlüsselten Tresor von Vibe. Der Launcher liest nur die Namen und gibt deine Auswahl an Vibe weiter; Passwörter oder Tokens sieht oder speichert er nie.");
        de("Automatic", "Automatisch");
        de("Vibe signs in as {0} (Auto Login)", "Vibe meldet sich als {0} an (Auto Login)");
        de("Vibe uses its Auto Login account, or the last session", "Vibe nutzt seinen Auto-Login-Account oder die letzte Sitzung");
        de("The account vault could not be read", "Der Account-Tresor konnte nicht gelesen werden");
        de("No saved accounts yet", "Noch keine gespeicherten Accounts");
        de("Press Add account: Vibe opens its Alt Manager, where you can sign in with Microsoft or create an offline profile. Back here, pick the account to play with.",
                "Klicke auf „Account hinzufügen“: Vibe öffnet den Alt Manager, wo du dich mit Microsoft anmeldest oder ein Offline-Profil anlegst. Danach wählst du hier den Account zum Spielen.");
        de("Microsoft account", "Microsoft-Account");
        de("Offline account", "Offline-Account");
        de("Auto Login", "Auto Login");
        de("Selected", "Ausgewählt");
        de("Use this account", "Diesen Account nutzen");
        de("Appearance", "Aussehen");
        de("The six colour presets of Vibe's main menu. Your choice is shared, so the game and the launcher always match.",
                "Die sechs Farbschemata aus dem Hauptmenü von Vibe. Deine Wahl gilt für beide, damit Spiel und Launcher immer zusammenpassen.");
        de("Launcher", "Launcher");
        de("Animations", "Animationen");
        de("Rotate the player and animate transitions. Motion always pauses while Minecraft is running.",
                "Spieler drehen und Übergänge animieren. Während Minecraft läuft, pausiert jede Bewegung.");
        de("ESP preview", "ESP-Vorschau");
        de("Frame the home page player with Vibe's default 2D ESP.", "Zeigt den Spieler auf der Startseite mit dem Standard-2D-ESP von Vibe.");
        de("Restart the launcher?", "Launcher neu starten?");
        de("The new language is used after a restart.", "Die neue Sprache wird nach einem Neustart verwendet.");
        de("Restart now", "Jetzt neu starten");
        de("Language", "Sprache");
        de("Automatic follows the language chosen in Vibe, then your system.", "„Automatisch“ folgt der Sprache in Vibe, sonst der deines Systems.");
        de("Copy everything", "Alles kopieren");
        de("Game log", "Spiel-Log");
        de("Launcher log", "Launcher-Log");
        de("Clear", "Leeren");
        de("Console", "Konsole");
        de("Build output, Minecraft's log and launcher messages. Errors are highlighted.",
                "Build-Ausgabe, Minecraft-Log und Launcher-Meldungen. Fehler sind hervorgehoben.");
        de("Cancel", "Abbrechen");
        de("WELCOME BACK", "WILLKOMMEN ZURÜCK");
        de("Show Vibe's default 2D ESP around the preview. Drag the player to rotate it.",
                "Zeigt das Standard-2D-ESP von Vibe um die Vorschau. Zieh am Spieler, um ihn zu drehen.");
        de("What's new", "Neuigkeiten");
        de("Changelog", "Changelog");
        de("Full changelog", "Ganzes Changelog");
        de("New", "Neu");
        de("Improved", "Verbessert");
        de("Fixed", "Behoben");
        de("January", "Januar"); de("February", "Februar"); de("March", "März"); de("April", "April");
        de("May", "Mai"); de("June", "Juni"); de("July", "Juli"); de("August", "August");
        de("September", "September"); de("October", "Oktober"); de("November", "November"); de("December", "Dezember");
        de("Commits", "Commits");
        de("No changelog found in this Vibe version.", "In dieser Vibe-Version gibt es kein Changelog.");
        de("The changelog appears once Vibe has been downloaded.", "Das Changelog erscheint, sobald Vibe heruntergeladen ist.");
        de("Loading commits from GitHub\u2026", "Lade Commits von GitHub\u2026");
        de("GitHub is not reachable right now: {0}", "GitHub ist gerade nicht erreichbar: {0}");
        de("Open on GitHub", "Auf GitHub öffnen");
        de("installed", "installiert");
        de("Close the launcher?", "Launcher schließen?");
        de("Vibe is still being downloaded or updated. The download stops and continues next time.",
                "Vibe wird noch heruntergeladen oder aktualisiert. Der Download stoppt und geht beim nächsten Mal weiter.");
        de("Close", "Schließen");
        de("Add mods", "Mods hinzufügen");
        de("Open folder", "Ordner öffnen");
        de("Mods", "Mods");
        de("Add your own Forge 1.8.9 mods. They are loaded together with Vibe; OptiFine is already included.",
                "Füge eigene Forge-1.8.9-Mods hinzu. Sie werden zusammen mit Vibe geladen; OptiFine ist schon dabei.");
        de("Forge mods (*.jar, *.zip)", "Forge-Mods (*.jar, *.zip)");
        de("{0} of {1} enabled", "{0} von {1} aktiv");
        de("No custom mods yet", "Noch keine eigenen Mods");
        de("Drop .jar files onto the launcher or use Add mods. Vibe and OptiFine do not need to be added.",
                "Zieh .jar-Dateien auf den Launcher oder nutze „Mods hinzufügen“. Vibe und OptiFine musst du nicht hinzufügen.");
        de("Release to add the mods", "Loslassen, um die Mods hinzuzufügen");
        de("Drop mods here or click to browse", "Mods hierher ziehen oder klicken zum Auswählen");
        de("Forge 1.8.9 .jar files. Duplicates, OptiFine and Fabric mods are skipped",
                "Forge-1.8.9-.jar-Dateien. Duplikate, OptiFine und Fabric-Mods werden übersprungen");
        de("for Minecraft {0}", "für Minecraft {0}");
        de("This mod says it was made for another Minecraft version and may not load.",
                "Dieser Mod ist laut eigener Angabe für eine andere Minecraft-Version und lädt eventuell nicht.");
        de("Disable", "Deaktivieren");
        de("Enable", "Aktivieren");
        de("Remove", "Entfernen");
        de("Remove {0}?", "{0} entfernen?");
        de("The file is moved to the recycle bin where supported, otherwise deleted.",
                "Die Datei wird in den Papierkorb verschoben, wenn möglich, sonst gelöscht.");
        de("Vibe auto-login", "Vibe Auto-Login");
        de("No account selected", "Kein Account ausgewählt");
        de("Stop", "Beenden");
        de("Stop Vibe?", "Vibe beenden?");
        de("Minecraft will be closed immediately. Unsaved progress in singleplayer may be lost.",
                "Minecraft wird sofort geschlossen. Ungespeicherter Fortschritt im Einzelspieler kann verloren gehen.");
        de("Vibe logs in as {0}", "Vibe meldet sich als {0} an");
        de("Use Vibe's auto-login", "Auto-Login von Vibe verwenden");
        de("Manage accounts", "Accounts verwalten");
        de("Add Microsoft or offline accounts", "Microsoft- oder Offline-Accounts hinzufügen");
        de("Vibe is not installed yet", "Vibe ist noch nicht installiert");
        de("Press Play to download and set up everything automatically.",
                "Klicke auf Spielen, um alles automatisch herunterzuladen und einzurichten.");
        de("Ready to play", "Bereit zum Spielen");
        de("{0} is running", "{0} läuft");
        de("Have fun! Close Minecraft or press Stop to end the session.",
                "Viel Spaß! Schließe Minecraft oder klicke auf Beenden, um die Sitzung zu beenden.");
        de("Vibe starts right after this step", "Vibe startet direkt nach diesem Schritt");
        de("update installs on launch", "Update wird beim Start installiert");
        de("update available", "Update verfügbar");
        de("RUNNING", "LÄUFT");
        de("STOPPING", "BEENDE");
        de("STARTING", "STARTET");
        de("Preparing", "Vorbereitung");
        de("PLAY", "SPIELEN");
        de("INSTALL & PLAY", "INSTALLIEREN & SPIELEN");
        de("Settings", "Einstellungen");
        de("How Vibe starts, how it stays up to date and where its files live.",
                "Wie Vibe startet, wie es aktuell bleibt und wo seine Dateien liegen.");
        de("Game", "Spiel");
        de("Memory", "Arbeitsspeicher");
        de("Maximum RAM for Minecraft. 3\u20134 GB suit Vibe with shaders and cosmetics; more rarely helps.",
                "Maximaler RAM für Minecraft. 3\u20134 GB passen für Vibe mit Shadern und Cosmetics; mehr hilft selten.");
        de("Keep open", "Offen lassen");
        de("Minimize", "Minimieren");
        de("When Minecraft starts", "Wenn Minecraft startet");
        de("Closing the launcher never closes the game.", "Das Schließen des Launchers beendet nie das Spiel.");
        de("Updates", "Updates");
        de("Update Vibe automatically", "Vibe automatisch aktualisieren");
        de("Before each launch, download the newest Vibe from GitHub. Only changed files are downloaded.",
                "Lädt vor jedem Start das neueste Vibe von GitHub. Nur geänderte Dateien werden heruntergeladen.");
        de("Update now", "Jetzt aktualisieren");
        de("Check now", "Jetzt prüfen");
        de("Vibe", "Vibe");
        de("Install update", "Update installieren");
        de("Launcher {0}", "Launcher {0}");
        de("Java", "Java");
        de("The launcher keeps its own Eclipse Temurin runtimes, verified by checksum: Java 8 runs Minecraft 1.8.9, Java 21 builds Vibe.",
                "Der Launcher nutzt eigene, per Prüfsumme verifizierte Eclipse-Temurin-Runtimes: Java 8 startet Minecraft 1.8.9, Java 21 baut Vibe.");
        de("Reinstall", "Neu installieren");
        de("Reinstall Java?", "Java neu installieren?");
        de("Both runtimes are deleted and downloaded again (about 250 MB).", "Beide Runtimes werden gelöscht und neu heruntergeladen (etwa 250 MB).");
        de("Folders", "Ordner");
        de("Game folder", "Spielordner");
        de("Resource packs", "Ressourcenpakete");
        de("Screenshots", "Screenshots");
        de("Crash reports", "Absturzberichte");
        de("Launcher data", "Launcher-Daten");
        de("Import from Minecraft", "Aus Minecraft importieren");
        de("Copy options.txt and resource packs from your normal .minecraft folder. Nothing in Vibe's profile is overwritten.",
                "Kopiert options.txt und Ressourcenpakete aus deinem normalen .minecraft-Ordner. Im Vibe-Profil wird nichts überschrieben.");
        de("Import", "Importieren");
        de("Troubleshooting", "Fehlerbehebung");
        de("Clear build cache", "Build-Cache leeren");
        de("Fixes builds that fail after an update. The next launch compiles Vibe from scratch.",
                "Hilft, wenn der Build nach einem Update fehlschlägt. Der nächste Start kompiliert Vibe komplett neu.");
        de("Reinstall Vibe", "Vibe neu installieren");
        de("Downloads the complete Vibe source again. Worlds, settings, accounts and mods are kept.",
                "Lädt den kompletten Vibe-Quellcode neu. Welten, Einstellungen, Accounts und Mods bleiben erhalten.");
        de("Reinstall Vibe?", "Vibe neu installieren?");
        de("The source is downloaded again. Your game profile stays untouched.",
                "Der Quellcode wird neu heruntergeladen. Dein Spielprofil bleibt unverändert.");
        de("Open", "Öffnen");
        de("Not installed yet. It is downloaded on the first launch.", "Noch nicht installiert. Wird beim ersten Start heruntergeladen.");
        de("Installed: {0}", "Installiert: {0}");
        de("Checking GitHub\u2026", "Prüfe GitHub\u2026");
        de("GitHub not reachable: {0}", "GitHub nicht erreichbar: {0}");
        de("A newer version is available: {0}", "Eine neuere Version ist verfügbar: {0}");
        de("Up to date.", "Aktuell.");
        de("installed on first launch", "wird beim ersten Start installiert");
        de("Home", "Start");
        de("The last Vibe update did not finish. Connect to the internet so it can be repaired.",
                "Das letzte Vibe-Update wurde nicht abgeschlossen. Verbinde dich mit dem Internet, damit es repariert werden kann.");
        de("Please wait", "Bitte warten");
        de("Restart once the current download has finished.", "Starte neu, sobald der aktuelle Download fertig ist.");
        de("Downloading Minecraft assets", "Lade Minecraft-Assets herunter");
        de("Only needed once", "Nur beim ersten Mal nötig");
        de("Game mode", "Spielmodus");
        de("Mods queued", "Mods vorgemerkt");
        de("They are added as soon as the current step has finished.", "Sie werden hinzugefügt, sobald der aktuelle Schritt abgeschlossen ist.");
        de("Forge 1.8.9 + OptiFine", "Forge 1.8.9 + OptiFine");
        de("Opens the GTA7 city", "Öffnet die GTA7-Stadt");
        de("Opens the Los Vibes city", "Öffnet die Stadt Los Vibes");
        de("Opens Vibe's account manager", "Öffnet den Account-Manager von Vibe");

        // Versions page
        de("Versions", "Versionen");
        de("Download a Vibe release, switch versions and read what changed. Saves, settings and mods are shared.",
                "Lade ein Vibe-Release herunter, wechsle Versionen und lies die Änderungen. Welten, Einstellungen und Mods werden gemeinsam genutzt.");
        de("Update to latest", "Auf neueste aktualisieren");
        de("Installed", "Installiert");
        de("Available on GitHub", "Auf GitHub verfügbar");
        de("Refresh", "Aktualisieren");
        de("Refreshing…", "Aktualisiere…");
        de("None yet", "Noch keine");
        de("{0} downloaded", "{0} heruntergeladen");
        de("No Vibe version yet", "Noch keine Vibe-Version");
        de("Download a release below. Press Play afterwards and the launcher prepares Minecraft once.",
                "Lade unten ein Release herunter. Klicke danach auf Spielen; der Launcher richtet Minecraft einmalig ein.");
        de("ACTIVE", "AKTIV");
        de("pre-release", "Vorabversion");
        de("Notes", "Änderungen");
        de("Use", "Verwenden");
        de("Download", "Herunterladen");
        de("Remove Vibe {0}?", "Vibe {0} entfernen?");
        de("The downloaded JAR is deleted. Saves, settings, accounts and mods stay.",
                "Die heruntergeladene JAR wird gelöscht. Welten, Einstellungen, Accounts und Mods bleiben.");
        de("Nothing loaded", "Nichts geladen");
        de("{0} releases", "{0} Releases");
        de("Loading releases…", "Lade Releases…");
        de("No releases found", "Keine Releases gefunden");
        de("Use Refresh to read the release list from GitHub again.",
                "Nutze „Aktualisieren“, um die Release-Liste erneut von GitHub zu laden.");
        de("No release notes were published for this version.", "Für diese Version wurden keine Änderungen veröffentlicht.");
        de("published {0}", "veröffentlicht {0}");
        de("installed {0}", "installiert {0}");
        de("Download one on the Versions page, then press Play.", "Lade auf der Versionen-Seite eine herunter und klicke dann auf Spielen.");
        de("No release notes found for this Vibe version.", "Für diese Vibe-Version wurden keine Änderungen gefunden.");
        de("The release notes appear once a Vibe version has been downloaded.",
                "Die Änderungen erscheinen, sobald eine Vibe-Version heruntergeladen ist.");

        // Version management
        de("Preparing Vibe", "Bereite Vibe vor");
        de("Vibe {0} is ready", "Vibe {0} ist bereit");
        de("Vibe {0} is ready.", "Vibe {0} ist bereit.");
        de("It starts with the next Play.", "Sie startet beim nächsten Klick auf Spielen.");
        de("Vibe {0} could not be installed", "Vibe {0} konnte nicht installiert werden");
        de("Switching to Vibe {0}", "Wechsle zu Vibe {0}");
        de("Vibe {0} is not installed.", "Vibe {0} ist nicht installiert.");
        de("Could not switch the Vibe version", "Die Vibe-Version konnte nicht gewechselt werden");
        de("Removing Vibe {0}", "Entferne Vibe {0}");
        de("Vibe {0} could not be removed", "Vibe {0} konnte nicht entfernt werden");
        de("Vibe could not be updated", "Vibe konnte nicht aktualisiert werden");
        de("Vibe could not be reinstalled", "Vibe konnte nicht neu installiert werden");
        de("Reinstalling Vibe {0}", "Installiere Vibe {0} neu");
        de("Repairing game files", "Repariere Spieldateien");
        de("Game files repaired", "Spieldateien repariert");
        de("Minecraft, Forge and OptiFine were downloaded again.", "Minecraft, Forge und OptiFine wurden erneut heruntergeladen.");
        de("The game files could not be repaired", "Die Spieldateien konnten nicht repariert werden");
        de("Minecraft is running", "Minecraft läuft");
        de("Close Minecraft to switch versions.", "Schließe Minecraft, um die Version zu wechseln.");
        de("No Vibe version could be found. Check your internet connection and refresh the version list.",
                "Es wurde keine Vibe-Version gefunden. Prüfe deine Internetverbindung und aktualisiere die Versionsliste.");
        de("No Vibe version is installed and GitHub is not reachable: {0}", "Keine Vibe-Version installiert und GitHub nicht erreichbar: {0}");
        de("No Vibe version is installed. Pick one on the Versions page.", "Es ist keine Vibe-Version installiert. Wähle auf der Versionen-Seite eine aus.");
        de("The Vibe version file is missing. Reinstall it on the Versions page.",
                "Die Vibe-Versionsdatei fehlt. Installiere sie auf der Versionen-Seite neu.");
        de("Java 8 is ready.", "Java 8 ist bereit.");
        de("Minecraft closed before the window appeared (exit code {0}).",
                "Minecraft wurde beendet, bevor das Fenster erschien (Exit-Code {0}).");

        // Settings: versions and repair
        de("Before each launch, download the newest Vibe release from GitHub and switch to it.",
                "Lädt vor jedem Start das neueste Vibe-Release von GitHub und wechselt darauf.");
        de("The launcher keeps its own Eclipse Temurin runtime, verified by checksum. Minecraft 1.8.9 runs on Java 8.",
                "Der Launcher nutzt eine eigene, per Prüfsumme verifizierte Eclipse-Temurin-Runtime. Minecraft 1.8.9 läuft mit Java 8.");
        de("Java is deleted and downloaded again (about 200 MB).", "Java wird gelöscht und neu heruntergeladen (etwa 200 MB).");
        de("Vibe versions", "Vibe-Versionen");
        de("Repair game files", "Spieldateien reparieren");
        de("Minecraft, Forge and OptiFine are downloaded and unpacked again. Versions, worlds, settings and mods are kept.",
                "Minecraft, Forge und OptiFine werden erneut heruntergeladen und entpackt. Versionen, Welten, Einstellungen und Mods bleiben erhalten.");
        de("Repair game files?", "Spieldateien reparieren?");
        de("Minecraft's files are downloaded again (about 500 MB). Your game profile stays untouched.",
                "Minecrafts Dateien werden erneut heruntergeladen (etwa 500 MB). Dein Spielprofil bleibt unverändert.");
        de("Repair", "Reparieren");
        de("Downloads the active Vibe version again. Worlds, settings, accounts and mods are kept.",
                "Lädt die aktive Vibe-Version erneut herunter. Welten, Einstellungen, Accounts und Mods bleiben erhalten.");
        de("The installed Vibe version is downloaded again. Your game profile stays untouched.",
                "Die installierte Vibe-Version wird erneut heruntergeladen. Dein Spielprofil bleibt unverändert.");
        de("No Vibe version is downloaded yet. Choose one on the Versions page.",
                "Es ist noch keine Vibe-Version heruntergeladen. Wähle auf der Versionen-Seite eine aus.");
        de("Active: Vibe {0}", "Aktiv: Vibe {0}");

        // Error codes: title and fix of every ErrorCode (see docs/LAUNCHER_ERRORS.md)
        de("No internet connection", "Keine Internetverbindung");
        de("Check your Wi-Fi or network cable and try again.", "Prüfe dein WLAN oder Netzwerkkabel und versuche es erneut.");
        de("Connection blocked", "Verbindung blockiert");
        de("A firewall, proxy, VPN or network filter blocks the connection. Allow Java through the firewall or try another network.",
                "Eine Firewall, ein Proxy, VPN oder Netzwerkfilter blockiert die Verbindung. Erlaube Java in der Firewall oder nutze ein anderes Netzwerk.");
        de("Connection timed out", "Zeitüberschreitung der Verbindung");
        de("The connection is too slow or unstable. Try again, ideally on a faster or wired connection.",
                "Die Verbindung ist zu langsam oder instabil. Versuche es erneut, am besten mit einer schnelleren Verbindung oder per Kabel.");
        de("Secure connection failed", "Sichere Verbindung fehlgeschlagen");
        de("Check that your PC's date and time are correct and turn off HTTPS scanning in your antivirus, then try again.",
                "Prüfe, ob Datum und Uhrzeit deines PCs stimmen, und schalte den HTTPS-Scan deines Virenscanners aus. Versuche es dann erneut.");
        de("GitHub request limit reached", "GitHub-Anfragelimit erreicht");
        de("GitHub allows about 60 requests per hour per network. Wait until the time in the message and try again.",
                "GitHub erlaubt etwa 60 Anfragen pro Stunde und Netzwerk. Warte bis zur genannten Uhrzeit und versuche es erneut.");
        de("Server error", "Serverfehler");
        de("The server has a problem right now. Try again in a few minutes.", "Der Server hat gerade ein Problem. Versuche es in ein paar Minuten erneut.");
        de("Download interrupted", "Download abgebrochen");
        de("The connection dropped during a download. Try again on a stable connection.",
                "Die Verbindung ist während eines Downloads abgerissen. Versuche es mit einer stabilen Verbindung erneut.");
        de("Unexpected answer from the server", "Unerwartete Antwort vom Server");
        de("A Wi-Fi login page, proxy or filter answered instead of the server. Sign in to the network in your browser or use another network.",
                "Statt des Servers hat eine WLAN-Anmeldeseite, ein Proxy oder ein Filter geantwortet. Melde dich im Browser beim Netzwerk an oder nutze ein anderes Netzwerk.");
        de("File not found on the server", "Datei auf dem Server nicht gefunden");
        de("The download no longer exists. Update the launcher; if that does not help, report the error.",
                "Der Download existiert nicht mehr. Aktualisiere den Launcher; hilft das nicht, melde den Fehler.");
        de("No permission to write files", "Keine Schreibrechte");
        de("Your antivirus, a sync tool such as OneDrive or missing rights block the launcher's folder. Allow it and try again.",
                "Dein Virenscanner, ein Sync-Programm wie OneDrive oder fehlende Rechte blockieren den Launcher-Ordner. Gib ihn frei und versuche es erneut.");
        de("Files are in use", "Dateien werden verwendet");
        de("Close Minecraft and programs that have Vibe's files open, then try again. A restart helps if nothing else does.",
                "Schließe Minecraft und Programme, die Dateien von Vibe geöffnet haben, und versuche es erneut. Hilft nichts davon, starte den PC neu.");
        de("Not enough disk space", "Nicht genug Speicherplatz");
        de("Free up disk space and try again. The first start needs about 1.5 GB.", "Gib Speicherplatz frei und versuche es erneut. Der erste Start braucht etwa 1,5 GB.");
        de("File system error", "Dateisystemfehler");
        de("A file could not be read or written. Try again; if it repeats, check the drive for errors.",
                "Eine Datei konnte nicht gelesen oder geschrieben werden. Versuche es erneut; passiert es wieder, prüfe das Laufwerk auf Fehler.");
        de("No Minecraft folder found", "Kein Minecraft-Ordner gefunden");
        de("Start the normal Minecraft launcher once, or copy options.txt into Vibe's game folder by hand.",
                "Starte einmal den normalen Minecraft-Launcher oder kopiere options.txt von Hand in den Spielordner von Vibe.");
        de("Launcher data folder unusable", "Launcher-Datenordner nicht nutzbar");
        de("The launcher cannot write to its data folder. Check its permissions or choose another folder (see help).",
                "Der Launcher kann nicht in seinen Datenordner schreiben. Prüfe die Berechtigungen oder wähle einen anderen Ordner (siehe Hilfe).");
        de("No Java for this system", "Kein Java für dieses System");
        de("Adoptium offers no Java for this system. Vibe needs 64-bit Windows, macOS or Linux.",
                "Adoptium bietet kein Java für dieses System an. Vibe braucht 64-Bit-Windows, macOS oder Linux.");
        de("Java download damaged", "Java-Download beschädigt");
        de("The Java download was damaged on the way. Try again; an antivirus or proxy may be altering downloads.",
                "Der Java-Download wurde unterwegs beschädigt. Versuche es erneut; eventuell verändert ein Virenscanner oder Proxy Downloads.");
        de("Java installation unusable", "Java-Installation unbrauchbar");
        de("Settings → Java → Reinstall downloads Java again.", "Einstellungen → Java → Neu installieren lädt Java neu herunter.");
        de("Java could not be started", "Java konnte nicht gestartet werden");
        de("An antivirus may have blocked Java. Allow the launcher's runtime folder, then use Settings → Java → Reinstall.",
                "Vermutlich hat ein Virenscanner Java blockiert. Gib den Runtime-Ordner des Launchers frei und nutze dann Einstellungen → Java → Neu installieren.");
        de("Wrong Java version", "Falsche Java-Version");
        de("Minecraft 1.8.9 only runs on Java 8. Settings → Java → Reinstall sets Java 8 up again.",
                "Minecraft 1.8.9 läuft nur mit Java 8. Einstellungen → Java → Neu installieren richtet Java 8 neu ein.");
        de("Vibe could not be downloaded", "Vibe konnte nicht heruntergeladen werden");
        de("Check your connection to GitHub and try again.", "Prüfe deine Verbindung zu GitHub und versuche es erneut.");
        de("Last update did not finish", "Letztes Update nicht abgeschlossen");
        de("Connect to the internet and press Play: the launcher repairs the update.",
                "Verbinde dich mit dem Internet und klicke auf Spielen: Der Launcher repariert das Update.");
        de("Vibe download is invalid", "Vibe-Download ungültig");
        de("Try again. If it keeps failing, use Settings → Troubleshooting → Reinstall Vibe.",
                "Versuche es erneut. Schlägt es weiter fehl, nutze Einstellungen → Fehlerbehebung → Vibe neu installieren.");
        de("Game profile could not be moved", "Spielprofil konnte nicht übernommen werden");
        de("Close Minecraft and programs that use the game folder, then try again. Your worlds are kept.",
                "Schließe Minecraft und Programme, die den Spielordner nutzen, und versuche es erneut. Deine Welten bleiben erhalten.");
        de("Vibe files are missing", "Vibe-Dateien fehlen");
        de("Settings → Troubleshooting → Reinstall Vibe downloads the release again; your profile is kept.",
                "Einstellungen → Fehlerbehebung → Vibe neu installieren lädt die Version neu herunter; dein Profil bleibt erhalten.");
        de("Vibe version download damaged", "Vibe-Version beschädigt");
        de("The JAR did not match its checksum and was discarded. Try again or pick another version on the Versions page.",
                "Die JAR passte nicht zur Prüfsumme und wurde verworfen. Versuche es erneut oder wähle auf der Versionen-Seite eine andere Version.");
        de("Vibe version has no JAR", "Vibe-Version hat keine JAR");
        de("This GitHub release has no downloadable JAR. Pick another version on the Versions page or report it.",
                "Dieses GitHub-Release enthält keine herunterladbare JAR. Wähle auf der Versionen-Seite eine andere Version oder melde das Problem.");
        de("Build failed", "Build fehlgeschlagen");
        de("The console shows why. Settings → Troubleshooting → Clear build cache often helps.",
                "Die Konsole zeigt den Grund. Oft hilft Einstellungen → Fehlerbehebung → Build-Cache leeren.");
        de("Download during the build failed", "Download beim Build fehlgeschlagen");
        de("Gradle could not download Minecraft, Forge or a library. Check your connection and try again in a few minutes.",
                "Gradle konnte Minecraft, Forge oder eine Bibliothek nicht herunterladen. Prüfe deine Verbindung und versuche es in ein paar Minuten erneut.");
        de("Vibe does not compile", "Vibe lässt sich nicht kompilieren");
        de("Clear the build cache and reinstall Vibe. If it remains, this Vibe version is broken: wait for a fix or report it.",
                "Leere den Build-Cache und installiere Vibe neu. Bleibt der Fehler, ist diese Vibe-Version kaputt: Warte auf einen Fix oder melde ihn.");
        de("Gradle could not be set up", "Gradle konnte nicht eingerichtet werden");
        de("Gradle's own download failed or is damaged. Check your connection and try again (see help).",
                "Der Download von Gradle selbst ist fehlgeschlagen oder beschädigt. Prüfe deine Verbindung und versuche es erneut (siehe Hilfe).");
        de("OptiFine could not be downloaded", "OptiFine konnte nicht heruntergeladen werden");
        de("optifine.net did not deliver the file. Try again later or save the OptiFine JAR in the launcher's minecraft/optifine folder by hand (see help).",
                "optifine.net hat die Datei nicht geliefert. Versuche es später erneut oder speichere die OptiFine-JAR von Hand im minecraft/optifine-Ordner des Launchers (siehe Hilfe).");
        de("Not enough memory for the build", "Zu wenig Arbeitsspeicher für den Build");
        de("Close other programs and try again. The build needs about 3 GB of free RAM.",
                "Schließe andere Programme und versuche es erneut. Der Build braucht etwa 3 GB freien Arbeitsspeicher.");
        de("Gradle cache damaged", "Gradle-Cache beschädigt");
        de("Clear the build cache. If that does not help, delete Gradle's cache folder (see help).",
                "Leere den Build-Cache. Hilft das nicht, lösche den Cache-Ordner von Gradle (siehe Hilfe).");
        de("Build files are locked", "Build-Dateien sind gesperrt");
        de("Another Gradle build is running, for example in an IDE. Close it or restart the PC, then try again.",
                "Ein anderer Gradle-Build läuft, zum Beispiel in einer IDE. Beende ihn oder starte den PC neu und versuche es erneut.");
        de("Minecraft files are missing", "Minecraft-Dateien fehlen");
        de("Minecraft 1.8.9 was not prepared. Delete the Unimined cache (see help) and start again with internet.",
                "Minecraft 1.8.9 wurde nicht vorbereitet. Lösche den Unimined-Cache (siehe Hilfe) und starte erneut mit Internet.");
        de("Settings → Troubleshooting → Repair game files downloads Minecraft again; your profile is kept.",
                "Einstellungen → Fehlerbehebung → Spieldateien reparieren lädt Minecraft neu herunter; dein Profil bleibt erhalten.");
        de("The crash report or the console shows the cause. Disable your own mods to test whether one of them is responsible.",
                "Der Absturzbericht oder die Konsole zeigt die Ursache. Deaktiviere deine eigenen Mods, um zu testen, ob einer davon schuld ist.");
        de("Minecraft could not reserve its memory", "Minecraft konnte seinen Arbeitsspeicher nicht reservieren");
        de("Lower Settings → Memory and close other programs, then try again.",
                "Verringere Einstellungen → Arbeitsspeicher, schließe andere Programme und versuche es erneut.");
        de("Minecraft ran out of memory", "Minecraft hat keinen Arbeitsspeicher mehr");
        de("Raise Settings → Memory to 3–4 GB and use fewer or smaller resource packs and mods.",
                "Erhöhe Einstellungen → Arbeitsspeicher auf 3–4 GB und nutze weniger oder kleinere Ressourcenpakete und Mods.");
        de("Graphics driver problem", "Problem mit dem Grafiktreiber");
        de("Update your graphics driver. On laptops, let Java use the dedicated graphics card.",
                "Aktualisiere deinen Grafiktreiber. Auf Laptops lass Java die dedizierte Grafikkarte nutzen.");
        de("A mod prevents the start", "Ein Mod verhindert den Start");
        de("Disable your own mods on the Mods page and start again, then enable them one by one to find the culprit.",
                "Deaktiviere deine eigenen Mods auf der Mods-Seite und starte erneut; aktiviere sie dann einzeln, um den Schuldigen zu finden.");
        de("Game libraries could not be loaded", "Spielbibliotheken konnten nicht geladen werden");
        de("Clear the build cache so the LWJGL libraries are unpacked again, and allow them in your antivirus.",
                "Leere den Build-Cache, damit die LWJGL-Bibliotheken neu entpackt werden, und erlaube sie in deinem Virenscanner.");
        de("Settings → Troubleshooting → Repair game files unpacks the LWJGL libraries again, and allow them in your antivirus.",
                "Einstellungen → Fehlerbehebung → Spieldateien reparieren entpackt die LWJGL-Bibliotheken neu; erlaube sie in deinem Virenscanner.");
        de("Minecraft could not be downloaded", "Minecraft konnte nicht heruntergeladen werden");
        de("Check your connection to Mojang and try again. Settings → Troubleshooting → Repair game files restarts the download.",
                "Prüfe deine Verbindung zu Mojang und versuche es erneut. Einstellungen → Fehlerbehebung → Spieldateien reparieren startet den Download neu.");
        de("Minecraft assets could not be downloaded", "Minecraft-Ressourcen konnten nicht heruntergeladen werden");
        de("The game files download failed. Check your connection and use Settings → Troubleshooting → Repair game files.",
                "Der Download der Spieldateien ist fehlgeschlagen. Prüfe deine Verbindung und nutze Einstellungen → Fehlerbehebung → Spieldateien reparieren.");
        de("Forge could not be downloaded", "Forge konnte nicht heruntergeladen werden");
        de("Forge's download server did not answer. Try again in a few minutes or use Settings → Troubleshooting → Repair game files.",
                "Der Downloadserver von Forge hat nicht geantwortet. Versuche es in ein paar Minuten erneut oder nutze Einstellungen → Fehlerbehebung → Spieldateien reparieren.");
        de("Minecraft runtime incomplete", "Minecraft-Runtime unvollständig");
        de("Some game files are missing or damaged. Use Settings → Troubleshooting → Repair game files.",
                "Einige Spieldateien fehlen oder sind beschädigt. Nutze Einstellungen → Fehlerbehebung → Spieldateien reparieren.");
        de("Java crashed", "Java ist abgestürzt");
        de("Usually the graphics driver or an overlay (Discord, RivaTuner, …). Update the driver and turn overlays off.",
                "Meist liegt es am Grafiktreiber oder an einem Overlay (Discord, RivaTuner, …). Aktualisiere den Treiber und schalte Overlays aus.");
        de("Rosetta 2 is missing", "Rosetta 2 fehlt");
        de("Minecraft 1.8.9 needs Rosetta 2 on Apple Silicon: run softwareupdate --install-rosetta in Terminal.",
                "Minecraft 1.8.9 braucht auf Apple Silicon Rosetta 2: Führe im Terminal softwareupdate --install-rosetta aus.");
        de("Launcher is already open", "Launcher ist bereits geöffnet");
        de("Switch to the open window. If none is visible, end the Java process in the task manager and start again.",
                "Wechsle zum geöffneten Fenster. Ist keines zu sehen, beende den Java-Prozess im Task-Manager und starte erneut.");
        de("No desktop available", "Kein Desktop verfügbar");
        de("Start the launcher in a desktop session, not over SSH or in a headless environment.",
                "Starte den Launcher in einer Desktop-Sitzung, nicht über SSH oder in einer Umgebung ohne Bildschirm.");
        de("Try again later or download VibeLauncher.jar from the GitHub releases by hand.",
                "Versuche es später erneut oder lade VibeLauncher.jar von Hand aus den GitHub-Releases herunter.");
        de("Launcher update damaged", "Launcher-Update beschädigt");
        de("The download did not match its checksum and was discarded. Try again later.",
                "Der Download passte nicht zur Prüfsumme und wurde verworfen. Versuche es später erneut.");
        de("Launcher does not run from VibeLauncher.jar", "Launcher läuft nicht aus VibeLauncher.jar");
        de("Start the launcher with java -jar VibeLauncher.jar to use updates and restarts.",
                "Starte den Launcher mit java -jar VibeLauncher.jar, um Updates und Neustarts zu nutzen.");
        de("Account vault unreadable", "Account-Tresor nicht lesbar");
        de("Restore accounts.vault together with its matching accounts.key, or rename accounts.vault to start with an empty vault (see help).",
                "Stelle accounts.vault zusammen mit dem passenden accounts.key wieder her oder benenne accounts.vault um, um mit einem leeren Tresor neu zu beginnen (siehe Hilfe).");
        de("Account key missing", "Account-Schlüssel fehlt");
        de("Restore accounts.key from a backup. Without it the saved accounts are lost: rename accounts.vault and sign in again.",
                "Stelle accounts.key aus einem Backup wieder her. Ohne ihn sind die gespeicherten Accounts verloren: Benenne accounts.vault um und melde dich neu an.");
        de("Could not open", "Konnte nicht geöffnet werden");
        de("Open the file, folder or link by hand; the message names it.", "Öffne die Datei, den Ordner oder Link von Hand; die Meldung nennt ihn.");
        de("Launcher could not start", "Launcher konnte nicht starten");
        de("Start it again. If it keeps failing, report it with the launcher log.", "Starte ihn erneut. Schlägt es weiter fehl, melde es mit dem Launcher-Log.");
        de("Not a mod file", "Keine Mod-Datei");
        de("Only mods as .jar or .zip files can be added.", "Nur Mods als .jar- oder .zip-Datei können hinzugefügt werden.");
        de("Mod file too large", "Mod-Datei zu groß");
        de("Files over 512 MB are refused. Check that it really is a mod.", "Dateien über 512 MB werden abgelehnt. Prüfe, ob es wirklich ein Mod ist.");
        de("Damaged mod file", "Beschädigte Mod-Datei");
        de("The file is not a valid archive. Download the mod again.", "Die Datei ist kein gültiges Archiv. Lade den Mod erneut herunter.");
        de("OptiFine is already included", "OptiFine ist bereits enthalten");
        de("Vibe always starts with OptiFine; no extra copy is needed.", "Vibe startet immer mit OptiFine; eine weitere Kopie ist nicht nötig.");
        de("Vibe is loaded automatically", "Vibe wird automatisch geladen");
        de("Vibe itself must not be added as a mod.", "Vibe selbst darf nicht als Mod hinzugefügt werden.");
        de("Fabric mod", "Fabric-Mod");
        de("Fabric mods do not work with Forge 1.8.9. Look for a Forge 1.8.9 version.",
                "Fabric-Mods funktionieren nicht mit Forge 1.8.9. Suche nach einer Version für Forge 1.8.9.");
        de("Mod for a newer Minecraft", "Mod für ein neueres Minecraft");
        de("This mod is for Forge 1.13 or newer. Look for a 1.8.9 version.", "Dieser Mod ist für Forge 1.13 oder neuer. Suche nach einer Version für 1.8.9.");
        de("Mod already installed", "Mod bereits installiert");
        de("A file with this name is already in the mods folder.", "Eine Datei mit diesem Namen liegt bereits im Mods-Ordner.");
        de("File name already taken", "Dateiname bereits vergeben");
        de("Enabled and disabled copies of this mod exist. Remove one of them in the mods folder.",
                "Es gibt eine aktive und eine deaktivierte Kopie dieses Mods. Entferne eine davon im Mods-Ordner.");
        de("Mod for another Minecraft version", "Mod für eine andere Minecraft-Version");
        de("The mod says it was made for another Minecraft version and may not load.",
                "Der Mod ist laut eigener Angabe für eine andere Minecraft-Version und lädt eventuell nicht.");
        de("Unexpected error", "Unerwarteter Fehler");
        de("Try again. If it repeats, report it on Discord with the launcher log.", "Versuche es erneut. Passiert es wieder, melde es auf Discord mit dem Launcher-Log.");

        // Error messages
        de("(until {0})", "(bis {0})");
        de("GitHub's request limit is reached{0}.", "Das Anfragelimit von GitHub ist erreicht{0}.");
        de("{0} answered HTTP {1}.", "{0} antwortete mit HTTP {1}.");
        de("{0} could not be found.", "{0} wurde nicht gefunden.");
        de("The server did not answer in time.", "Der Server hat nicht rechtzeitig geantwortet.");
        de("GitHub did not return any Vibe commits.", "GitHub hat keine Vibe-Commits geliefert.");
        de("The downloaded Vibe archive is damaged.", "Das heruntergeladene Vibe-Archiv ist beschädigt.");
        de("The downloaded Vibe archive does not contain a Gradle project.", "Das heruntergeladene Vibe-Archiv enthält kein Gradle-Projekt.");
        de("The game profile could not be carried over to the new Vibe version.", "Das Spielprofil konnte nicht in die neue Vibe-Version übernommen werden.");
        de("Adoptium has no {0} build for {1}.", "Adoptium hat keinen {0}-Build für {1}.");
        de("Adoptium returned an incomplete {0} download.", "Adoptium hat einen unvollständigen {0}-Download geliefert.");
        de("The {0} download is damaged (checksum mismatch).", "Der {0}-Download ist beschädigt (Prüfsumme stimmt nicht).");
        de("The {0} archive could not be unpacked.", "Das {0}-Archiv konnte nicht entpackt werden.");
        de("The {0} download does not contain a usable Java installation.", "Der {0}-Download enthält keine nutzbare Java-Installation.");
        de("{0} cannot be replaced. Move the launcher to a folder you can write to, such as your desktop.",
                "{0} kann nicht ersetzt werden. Verschiebe den Launcher in einen Ordner mit Schreibrechten, etwa auf den Desktop.");
        de("The update helper could not be started.", "Das Update-Hilfsprogramm konnte nicht gestartet werden.");
        de("No Minecraft folder was found at {0}.", "Unter {0} wurde kein Minecraft-Ordner gefunden.");
        de("The Vibe source has no Gradle wrapper ({0}).", "Dem Vibe-Quellcode fehlt der Gradle-Wrapper ({0}).");
        de("Java 21 is missing at {0}.", "Java 21 fehlt unter {0}.");
        de("Java 21 could not be started: {0}", "Java 21 konnte nicht gestartet werden: {0}");
        de("Help: {0}", "Hilfe: {0}");
        de("The last Vibe update did not finish and GitHub is not reachable.",
                "Das letzte Vibe-Update wurde nicht abgeschlossen und GitHub ist nicht erreichbar.");
        de("Vibe could not be downloaded from GitHub.", "Vibe konnte nicht von GitHub heruntergeladen werden.");
        de("Only {0} free for {1}, about {2} are needed.", "Für {1} sind nur {0} frei, benötigt werden etwa {2}.");
        de("Click to open the guide for {0}.", "Klicke, um die Anleitung zu {0} zu öffnen.");
        de("How to fix", "So behebst du es");
        de("Error codes", "Fehlercodes");
        de("Every error shows a code such as VL-101. The guide explains each code and how to fix it.",
                "Jeder Fehler zeigt einen Code wie VL-101. Die Anleitung erklärt jeden Code und wie du ihn behebst.");
        de("Open guide", "Anleitung öffnen");
        de("The launcher cannot write to {0}.", "Der Launcher kann nicht in {0} schreiben.");
        de("Launcher log: {0}", "Launcher-Log: {0}");
    }
}
