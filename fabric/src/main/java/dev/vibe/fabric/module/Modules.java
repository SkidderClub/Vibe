package dev.vibe.fabric.module;

import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.RangeSetting;
import dev.vibe.setting.MultiSelectSetting;

/** The first set of Vibe modules registered for the Fabric client. */
public final class Modules {
    public static final List<String> CATEGORIES = List.of("Combat", "Visual", "Movement", "World", "SMP", "Crystal PVP", "Meme", "Client");

    public final Option menuBackground = Option.choice("Background", "Prestige", "Prestige", "Blue Fog", "Galaxy",
            "Purple Water", "Retrowave", "Liquid Lava", "Bubbles", "Panorama");
    public final Option menuStyle = Option.choice("Style", "Lavalamp", "Lavalamp", "Minimalistic", "Skeet", "Windows XP", "Windows 8", "Wii");
    public final Option menuColor = Option.choice("Accent", "Automatic", "Automatic", "Ozean", "Lavender", "Mint", "Rose", "Amber", "Graphite");
    public final Option menuColorMode = Option.choice("Color", "Solid", "Solid", "Fade", "Rainbow");
    public final Option menuAppearance = Option.choice("Appearance", "Dark", "Dark", "Light");
    public final List<Option> menu = List.of(menuBackground, menuStyle, menuColor, menuColorMode, menuAppearance);

    /** More themes come from the ClickGUI extension. */
    public final Option theme = Option.choice("Theme", "Skeet", "Skeet", "Augustus", "Augustus Latest",
            "Novoline", "Breeze", "Lavalamp", "Adjust", "N an o", "Phantom", "Windows XP", "Windows 8", "Wii")
            .keep("Futuristic", "NeverLose", "Xanax", "PacketV3", "SuizideX", "Wurst", "Diablo", "Fan", "Codex");
    public final Option phantomPanel = Option.color("Phantom Primary Color", "#020203").when(() -> theme.value().equals("Phantom"));
    public final Option phantomAccent = Option.color("Phantom Secondary Color", "#5522B7").when(phantomPanel::visible);
    public final Option phantomText = Option.color("Phantom Font Color", "#FFFFFF").when(phantomPanel::visible);
    public final Option phantomSpeed = Option.decimal("Animation Speed", 1, .1, 3, .1).when(phantomPanel::visible);
    public final Option phantomGlow = Option.decimal("Glow Speed", 1.5, 0, 3, .1).when(phantomPanel::visible);
    public final Option phantomBend = Option.toggle("Bend Effect", true).when(phantomPanel::visible);
    public final Option phantomSearch = Option.toggle("Direct Search", true)
            .when(() -> phantomPanel.visible() || theme.value().equals("Windows 8") || theme.value().equals("Wii"));
    public final Option metroBackground = Option.color("Start Screen Color", "#1D1D1D").when(() -> theme.value().equals("Windows 8"));
    public final Option metroLive = Option.toggle("Live Tiles", true).when(metroBackground::visible);
    public final Option nanoAccent = Option.choice("N an o Accent", "Cyan", "Cyan", "Violet", "Custom")
            .when(() -> theme.value().equals("N an o"));
    public final Option moduleSorting = Option.choice("Module Sorting", "Normal", "Normal", "Alphabetic");
    public final Option breezePalette = Option.choice("Breeze Theme", "Default", "Default", "Fancy", "Silence",
            "Flarial", "Leaf", "Pink", "Quantum", "Hello Kitty").when(() -> theme.value().equals("Breeze"));
    public final Option breezeBookmarks = Option.text("Breeze Bookmarks", "").when(() -> false);
    public final Option primaryColor = Option.color("Primary Color", "#2DE2C2").when(this::customClickGuiAccent);
    public final Option secondaryColor = Option.color("Secondary Color", "#A855F7").when(this::customClickGuiAccent);
    public final Option augustusRounded = Option.toggle("Rounded Corners", true).when(() -> theme.value().equals("Augustus"));
    public final Option augustusAlpha = Option.number("Background Alpha", 200, 0, 255, 1).when(augustusRounded::visible);
    public final Option novolineColor = Option.color("Novoline Color", "#8A76FA").when(() -> theme.value().equals("Novoline"));
    public final Option novolineGlow = Option.toggle("Novoline Glow", false).when(novolineColor::visible);
    public final Option hiddenArray = Option.text("Hidden Array List Modules", "").when(() -> false);
    public final Option interfaceLanguage = Option.choice("Language", "English",
            dev.vibe.language.LanguageManager.languages().toArray(String[]::new));
    public final Module language = new Module("Language", "Client", "Choose Vibe's interface language", null,
            List.of(interfaceLanguage));
    public final Module clickGui = new Module("ClickGUI", "Client", "Open the Vibe module manager", null,
            new java.util.concurrent.CopyOnWriteArrayList<>(List.of(theme, moduleSorting, breezePalette, nanoAccent, phantomPanel, phantomAccent, phantomText,
                    phantomSpeed, phantomGlow, phantomBend, phantomSearch, metroBackground, metroLive, primaryColor, secondaryColor, augustusRounded, augustusAlpha,
                    novolineColor, novolineGlow, hiddenArray, breezeBookmarks)));

    private boolean customClickGuiAccent() {
        return switch (theme.value()) {
            case "Skeet", "Futuristic", "NeverLose", "Augustus", "Xanax", "Adjust" -> true;
            case "N an o" -> nanoAccent.value().equals("Custom");
            default -> false;
        };
    }

    private String hiddenNames = "";
    private java.util.Set<String> hiddenKeys = java.util.Set.of();

    public boolean arrayVisible(Module module) {
        String names = hiddenArray.value();
        if (module.alwaysEnabled()) return false;
        if (names.isEmpty()) return true;
        if (!names.equals(hiddenNames)) {
            hiddenKeys = java.util.Set.copyOf(List.of(names.split(",")));
            hiddenNames = names;
        }
        return !hiddenKeys.contains(module.key());
    }

    public void toggleArrayVisibility(Module module) {
        var hidden = new java.util.LinkedHashSet<>(List.of(hiddenArray.value().split(",")));
        hidden.remove("");
        if (!hidden.remove(module.key())) hidden.add(module.key());
        hiddenArray.set(String.join(",", hidden));
    }
    private static final List<String> MOVEMENT_CORRECTIONS = List.of("Off", "Prevent Backwards Sprinting", "Strict", "Silent");
    public final Option correction = new Option("Correct Movement", "Off",
            value -> "Direct".equalsIgnoreCase(value) ? "Strict" : MOVEMENT_CORRECTIONS.contains(value) ? value : "Off",
            MOVEMENT_CORRECTIONS, 0);
    public final Option rotateModel = Option.toggle("Adjust Third Person Model", true);
    public final Option rotationRaycast = Option.toggle("Raycast", false);
    public final Option smoothReturn = Option.toggle("Smooth Back Rotate", true);
    public final Option returnSpeed = Option.range("Rotate Back Speed", 8, 14, 0, 180, .25).when(smoothReturn::on);
    public final Module moveFix = new Module("MoveFix", "Movement", "Corrects movement for fake server rotations",
            null, List.of(correction, rotateModel, rotationRaycast, smoothReturn, returnSpeed), true);
    public final Esp players = new Esp("ESP", "Highlights nearby players.");
    public final Esp chests = new Esp("ChestESP", "Highlights nearby chests, ender chests and placed shulker boxes.");
    public final Esp items = new Esp("ItemESP", "Highlights nearby dropped items.");
    public final Module noBob = toggle("NoBob", "Visual", "Suppress walking camera bobbing", false);
    public final Module noHurtCam = toggle("NoHurtCam", "Visual", "Remove the camera tilt when taking damage", false);
    public final Module noFov = toggle("No FOV", "Visual", "Keep the configured field of view while moving or using items", false);
    public final Module fullbright = toggle("FullBright", "Visual", "Maximise local brightness", false);
    public final Module sprint = toggle("Sprint", "Movement", "Sprint while moving forward", false);
    public final Module noJumpDelay = toggle("NoJumpDelay", "Movement", "Removes the vanilla jump delay", false);
    public final Module noRotateSet = toggle("NoRotateSet", "Movement", "Keep your camera direction when the server moves you", false);
    public final Option keepSprintReset = Option.toggle("Remove reset sprint", true);
    public final Option keepSprintSpeed = Option.toggle("Remove slow down", true);
    public final Option keepSprintGround = Option.toggle("Only on ground", false);
    public final Module keepSprint = toggle("KeepSprint", "Combat", "Keep sprint and horizontal speed when a native hit lands",
            false, keepSprintReset, keepSprintSpeed, keepSprintGround);
    public final Option ladderMode = Option.choice("Mode", "Motion", "Motion", "Pulse");
    public final Option ladderUp = Option.decimal("Up Speed", .35, .2, 1, .05);
    public final Option ladderDown = Option.decimal("Down Speed", .35, .15, 1, .05);
    public final Option ladderInterval = Option.number("Pulse Interval", 2, 1, 5, 1).when(() -> ladderMode.value().equals("Pulse"));
    public final Module fastLadder = toggle("Fast Ladder", "Movement",
            "Motion: smooth ladder speed; Pulse: spaced collision-tested ladder steps", false,
            ladderMode, ladderUp, ladderDown, ladderInterval);
    public final Option toggleSoundStyle = Option.choice("Style", "Soft", "Soft", "Pop", "Chime");
    public final Option toggleSoundVolume = Option.number("Volume", 35, 0, 100, 1);
    public final Module toggleSound = toggle("ToggleSound", "Client", "Play a soft sound when enabling or disabling modules",
            false, toggleSoundStyle, toggleSoundVolume);
    public final VisualModules visuals = new VisualModules();
    public final StatsCheckerModule statsChecker = new StatsCheckerModule();
    public final WorldModules world = new WorldModules();
    public final MovementModules movement = new MovementModules();
    public final CombatModules combat = new CombatModules();
    public final TargetsModule targets = new TargetsModule();
    public final FriendsModule friends = new FriendsModule();
    public final ClientModules client = new ClientModules();
    public final GuiMove guiMove = new GuiMove();
    public final NoSlow noSlow = new NoSlow();
    public final Waifu waifu = new Waifu();
    public final InventoryEditor inventoryEditor = new InventoryEditor(() -> combat.autoTotem.module.active());
    public final FastBreak fastBreak = new FastBreak();
    public final AutoFish autoFish = new AutoFish();
    public final MemeAnimations meme = new MemeAnimations();
    public final PocketPetsModule pets = new PocketPetsModule();
    public final PhoneModule phone = new PhoneModule();
    public final GirlfriendModule girlfriend = new GirlfriendModule();
    public final Module bigbrain = toggle("Bigbrain", "Meme", "Give players and mobs big heads and tiny bodies", false);
    public final IqZellen iqZellen = new IqZellen();
    public final BoardGames boardGames = new BoardGames();
    public final NesEmulatorModule nes = new NesEmulatorModule();
    public final HypixelModule hypixel = new HypixelModule();
    public final RewoundPitModule rewoundPit = new RewoundPitModule();
    public final GuiParticles guiParticles = new GuiParticles();
    public final DiscordModule discord = new DiscordModule();
    public final Killsay killsay = new Killsay();
    public final NameProtect nameProtect = new NameProtect();
    public final MidClickFriends midClickFriends = new MidClickFriends();
    public final DebugInfo debugInfo = new DebugInfo();
    public final Module espEditor = new Module("ESP Editor", "Visual", "Edit Player ESP, ChestESP and ItemESP.", null, List.of());
    public final Module hudEditor = new Module("HUD Editor", "Client", "Move watermark and module list", null, List.of());
    public final Module keybindEditor = new Module("Keybind Editor", "Client", "Assign module keys using the current keyboard layout", null, List.of());
    public final Module friendEditor = new Module("Friend Editor", "Client", "Edit friends and view live equipment", null, List.of());
    public final BaseFinderModule baseFinder = new BaseFinderModule();
    public final BuilderModule builder = new BuilderModule();
    public final BambooPlanter bambooPlanter = new BambooPlanter();
    public final AutoFarmModule autoFarm = new AutoFarmModule();
    public final AutoBreederModule autoBreeder = new AutoBreederModule();
    public final AnimalHarvesterModule animalHarvester = new AnimalHarvesterModule();
    public final AreaMinerModule areaMiner = new AreaMinerModule();
    public final AutoSellerModule autoSeller = new AutoSellerModule();
    // Keep the relative order of ported modules from Legacy's ModuleManager.
    public final List<Module> all = new java.util.concurrent.CopyOnWriteArrayList<>(List.of(
            combat.projectiles.projectileDodge, combat.critAndReset.criticals, world.autoToolAndWater.autoWater, movement.targetStrafe.module,
            visuals.aspectRatio, combat.projectiles.pearlCatcher, visuals.beverage, visuals.movementPredictor, visuals.collisions, visuals.glint,
            visuals.blockDebris, movement.step.module, world.noEscMenu, world.timer, movement.antiVoid.module,
            movement.reverseStep, movement.parkour, fastLadder, autoFish.module, world.interactAura.module,
            meme.bobblehead, bigbrain, iqZellen.module, pets.module, hypixel.module, rewoundPit.module, phone.module, girlfriend.module,
            players.module, statsChecker.module, espEditor, visuals.targetEsp, visuals.arrows,
            visuals.path, items.module, visuals.tntEsp, visuals.hitmarker, visuals.killEffects, visuals.motionBlur,
            chests.module, visuals.bedEsp.module, visuals.blockChange, visuals.blocks, visuals.transparentLava, visuals.lowFire, visuals.blockOverlay.module,
            visuals.cute, visuals.trajectories, fullbright, visuals.saturation, visuals.breakProgress,
            visuals.fovChanger, noFov, noHurtCam, noBob, visuals.fakePlayer, visuals.smoothF5, visuals.fastSneak, visuals.freeLook,
            visuals.itemGlow, visuals.itemPhysics, visuals.totems.module, visuals.particleModifier.module, visuals.damageEsp, visuals.crosshair, visuals.shulkerPreview, visuals.cosmetics,
            visuals.chunkAnimation, client.music, visuals.animations, visuals.ambience,
            targets.module, keepSprint, client.disabler,
            movement.jesus.module, movement.phase.module, combat.aimAssist.module, combat.projectiles.antiFireball,
            combat.projectiles.bowAimbot, combat.projectiles.projectileAura, combat.backtrack.module,
            combat.network.tickBase, combat.network.timerRange, combat.critAndReset.wtap, combat.critAndReset.sprintReset,
            combat.reachAndVelocity.reach, combat.reachAndVelocity.velocity, combat.leftClicker.module, combat.shieldBreaker.module,
            sprint, movement.autoWalk.module, movement.jumpLeague.module, movement.elytraSwap.module, movement.teleport.module,
            guiMove.module, movement.antiAfk.module, noSlow.module, moveFix,
            combat.killAura.module, combat.autoTotem.module, combat.pearlBind.module,
            combat.crystalAura.module, combat.anchorAura.module, combat.surround.module, combat.surroundBreaker.module, combat.holeEsp.module,
            baseFinder.module, builder.module, bambooPlanter.module, autoFarm.module, autoBreeder.module, animalHarvester.module, areaMiner.module, autoSeller.module,
            movement.speed.module, movement.fly.module, visuals.freecam, movement.longJump.module, movement.noFall.module,
            client.blur, waifu.module, meme.dab, meme.wheel, nes.module, boardGames.chess, boardGames.ticTacToe, boardGames.fourWins,
            client.statistics, client.flagDetector, guiParticles.module, client.debug, debugInfo.module, language, discord.module,
            client.qol, client.clientBrand.module, client.shopSaver, client.joinClaim,
            movement.antiAim.module, noRotateSet, client.rawMouseInput, noJumpDelay, movement.eagle.module, world.fastPlace,
            world.scaffoldAndBlockIn.scaffold, world.scaffoldAndBlockIn.blockIn, world.bed.bedDefender,
            world.inventory.inventoryManager, combat.buffAndPicken.autoBuff, world.autoRespawn,
            world.inventory.crafter, world.inventory.chestStealer, world.autoToolAndWater.autoTool, world.autoTrap.module,
            combat.buffAndPicken.pickenSwitch, world.bed.bedAura, fastBreak.module, world.noteBot.module,
            friends.module, midClickFriends.module, client.hud, toggleSound,
            hudEditor, nameProtect.module, inventoryEditor.module, friendEditor, client.configEditor, client.chatter,
            killsay.module, keybindEditor, clickGui));

    /** Settings of older versions, converted by the extensions that own them now. */
    public final List<Migration> migrations = new java.util.concurrent.CopyOnWriteArrayList<>();
    public record Migration(Module module, UnaryOperator<com.google.gson.JsonObject> change, List<String> oldLabels) { }

    public void registerDynamic(Module module) { registerDynamic(module, null); }

    /** Lists the module right after the one with this key, or last when that one is missing. */
    public void registerDynamic(Module module, String afterKey) {
        if (module == null || all.contains(module)) return;
        int at = all.size();
        for (int i = 0; i < all.size(); i++) if (all.get(i).key().equals(afterKey)) at = i + 1;
        all.add(at, module);
    }

    public void unregisterDynamic(Module module) {
        if (module != null) all.remove(module);
    }

    /** True while a module mines a block that vanilla must not cancel. */
    public boolean ownsMining(net.minecraft.client.Minecraft client) {
        return world.bed.ownsMining(client) || builder.ownsMining(client) || autoFarm.ownsMining(client)
                || areaMiner.ownsMining(client) || combat.surroundBreaker.ownsMining(client);
    }

    public Module killsayModule() { return killsay.module; }

    public void visitSettings(Consumer<SettingRef> visitor) {
        for (Option option : menu) visitor.accept(new SettingRef("menu." + key(option.label()), option));
        for (Module module : all) {
            if (module.enabled() != null) visitor.accept(new SettingRef(module.key() + ".enabled", module.enabled()));
            for (Option option : module.options()) {
                if (!option.persistent()) continue;
                visitor.accept(new SettingRef(module.key() + "." + key(option.label()), option));
            }
        }
    }

    public static Module toggle(String name, String category, String description, boolean enabled, Option... options) {
        return new Module(name, category, description, Option.toggle("Enabled", enabled), List.of(options));
    }

    public static String key(String label) {
        return label.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    public record SettingRef(String key, Option option) {
        public void read(Properties data) { option.set(data.getProperty(key, option.value())); }
        public void write(Properties data) { data.setProperty(key, option.stored()); }
    }

    public record Module(String name, String category, String description, Option enabled, List<Option> options,
                         boolean alwaysEnabled) {
        public Module(String name, String category, String description, Option enabled, List<Option> options) {
            this(name, category, description, enabled, options, false);
        }
        public String key() { return Modules.key(name); }
        /** The stored identifier deliberately keeps its original spelling. */
        public String legacyName() { return name; }
        @Override public String name() { return ModuleNames.display(name); }
        public List<String> aliases() { return ModuleNames.aliases(name); }
        public boolean matchesIdentity(String text) {
            String id = ModuleNames.compact(text);
            return ModuleNames.compact(name).equals(id) || ModuleNames.compact(name()).equals(id)
                    || aliases().stream().anyMatch(alias -> ModuleNames.compact(alias).equals(id));
        }
        public boolean active() { return alwaysEnabled || enabled != null && enabled.on(); }
    }

    public static final class Esp {
        public static final List<String> BOX_MODES = List.of("2D", "3D");
        public static final List<String> SHADER_MODES = EspEffects.ShaderEffect.MENU_ORDER.stream().map(effect -> effect.label).toList();
        public final Option modes;
        public final ChestAppearance chest;
        public final ItemAppearance item;
        public final EspProfile profiles;
        public final EspEffects effects;
        public final Module module;

        private Esp(String name, String description) {
            boolean players = name.equals("ESP");
            var boxes = players ? List.of("2D", "3D", "Skeletal", "Chams", "Image") : name.equals("ItemESP") ? List.of("3D") : BOX_MODES;
            modes = Option.multi(players ? "ESP Modes" : "Modes",
                    java.util.stream.Stream.concat(boxes.stream(), SHADER_MODES.stream()).toList(), List.of("3D"));
            profiles = players ? new EspProfile(modes) : null;
            chest = name.equals("ChestESP") ? new ChestAppearance(modes) : null;
            item = name.equals("ItemESP") ? new ItemAppearance(modes) : null;
            effects = new EspEffects(modes.multiple, profiles, item != null);
            if (profiles != null) profiles.effects = effects;
            if (chest != null) chest.effects = effects;
            var options = new java.util.ArrayList<>(List.of(modes));
            if (chest != null) options.addAll(chest.options);
            else if (item != null) options.addAll(item.options);
            options.addAll(effects.options);
            if (profiles != null) options.addAll(profiles.options());
            module = toggle(name, "Visual", description, false, options.toArray(Option[]::new));
        }

        public boolean hasShader() { return mask() != 0; }

        public dev.vibe.module.impl.visual.Esp2DSettings.Gradient shaderGradient(String kind) {
            if (profiles != null) return profiles.layout(kind).global;
            return chest != null ? chest.gradient : effects.itemGradient;
        }

        public int mask() {
            int mask = 0;
            for (var effect : EspEffects.ShaderEffect.MENU_ORDER) if (modes.selected(effect.label)) mask |= effect.mask;
            return mask;
        }
    }

    public static final class Option {
        private final String label, initial;
        private final UnaryOperator<String> normalize;
        private volatile List<String> choices;
        private java.util.Set<String> kept = java.util.Set.of();
        private String missing;
        private final double step;
        private double minimum, maximum;
        private boolean color;
        private dev.vibe.setting.ColorSetting legacyColor;
        private dev.vibe.setting.ModeSetting legacyMode;
        private RangeSetting range;
        private MultiSelectSetting multiple;
        private boolean editableText;
        private int maxLength = 180;
        private volatile String value;
        private java.util.function.Consumer<String> afterChange;
        private java.util.function.BooleanSupplier visible = () -> true;
        private Runnable action;
        private int initialKey;
        private dev.vibe.fabric.screen.SettingWidget widget;
        private Option parent;
        private String hint = "";

        private Option(String label, String value, UnaryOperator<String> normalize, List<String> choices, double step) {
            this.label = label;
            this.value = initial = value;
            this.normalize = normalize;
            this.choices = choices;
            this.step = step;
        }

        /** Values of extensions. A saved one stays in the config while its extension is missing. */
        public Option keep(String... values) {
            kept = java.util.Set.of(values);
            return this;
        }

        public void addChoice(String choice, String after) {
            if (choices().contains(choice)) throw new IllegalArgumentException("Choice already registered: " + choice);
            var changed = new java.util.ArrayList<>(choices());
            changed.add(changed.indexOf(after) + 1, choice);
            choices(changed);
        }

        public void removeChoice(String choice) {
            var changed = new java.util.ArrayList<>(choices());
            if (!changed.remove(choice)) return;
            boolean used = value().equals(choice);
            choices(changed);
            if (!used) return;
            set(initial);
            if (kept.contains(choice)) missing = choice;
        }

        private void choices(List<String> changed) {
            if (legacyMode != null) legacyMode.replaceModes(changed);
            else choices = List.copyOf(changed);
        }

        /** What belongs into a config: the chosen value, also when its extension is missing. */
        public String stored() { return missing == null || !value().equals(initial) ? value() : missing; }

        /** Back to the value this option started with. */
        public void reset() { set(initial); }

        public static Option choice(String label, String initial, String... values) {
            var option = new Option[1];
            return option[0] = new Option(label, initial, value -> option[0].choices.contains(value) ? value : initial, List.of(values), 0);
        }

        public static Option text(String label, String initial) {
            return text(label, initial, 8192);
        }

        public static Option text(String label, String initial, int limit) {
            return new Option(label, initial, value -> value.length() > limit ? initial : value, List.of(), 0);
        }

        public static Option edit(String label, String initial, int maxLength) {
            var option = new Option(label, initial, value -> value.length() > maxLength ? value.substring(0, maxLength) : value,
                    List.of(), 0);
            option.editableText = true;
            option.maxLength = maxLength;
            return option;
        }

        /** Something a key does. The setting has no value of its own, menus show and change its key. */
        public static Option action(String label, int initialKey, Runnable action) {
            var option = new Option(label, "", value -> "", List.of(), 0);
            option.action = action;
            option.initialKey = initialKey;
            return option;
        }
        /** A heading or graph that a menu draws between the settings. It has no value of its own. */
        public static Option widget(String label, dev.vibe.fabric.screen.SettingWidget widget) {
            var option = new Option(label, "", value -> "", List.of(), 0);
            option.widget = widget;
            return option;
        }
        public dev.vibe.fabric.screen.SettingWidget widget() { return widget; }
        /** Whether a config keeps a value for this. */
        public boolean persistent() { return action == null && widget == null; }

        /** Moves the setting below a heading, which also decides when it applies. */
        public Option in(Option heading) { parent = heading; return this; }
        public Option parent() { return parent; }

        /** One sentence that menus show when the mouse rests on the setting. */
        public Option hint(String text) { hint = text; return this; }
        public String hint() { return hint; }

        public boolean action() { return action != null; }
        public void run() { action.run(); }
        public com.mojang.blaze3d.platform.InputConstants.Key initialKey() {
            return com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(initialKey);
        }

        /** Present the original setting object through the Fabric controls. */
        public static Option legacy(dev.vibe.setting.Setting<?> setting) {
            String label = setting.getRawName();
            Option option = switch (setting) {
                case NumberSetting s -> new Option(label, scalar(s.getDouble()), value -> {
                    s.setValue(parse(value, s.getDouble()));
                    return scalar(s.getDouble());
                }, List.of(), s.getIncrement());
                case dev.vibe.setting.ModeSetting s -> new Option(label, s.getValue(), value -> {
                    if (s.getModes().contains(value)) s.setValue(value);
                    return s.getValue();
                }, s.getModes(), 0);
                case dev.vibe.setting.BooleanSetting s -> new Option(label, s.isEnabled() ? "On" : "Off", value -> {
                    if ("On".equals(value) || "Off".equals(value)) s.setEnabled("On".equals(value));
                    return s.isEnabled() ? "On" : "Off";
                }, List.of("Off", "On"), 0);
                case dev.vibe.setting.ColorSetting s -> new Option(label, s.getHex(), value -> {
                    s.setHex(value);
                    return s.getHex();
                }, List.of(), 0);
                case dev.vibe.setting.StringSetting s -> new Option(label, s.getValue(), value -> {
                    s.setValue(value);
                    return s.getValue();
                }, List.of(), 0);
                case dev.vibe.setting.JsonSetting s -> new Option(label, s.getValue().toString(), value -> {
                    try {
                        var json = com.google.gson.JsonParser.parseString(value);
                        if (json.isJsonObject()) s.setValue(json.getAsJsonObject());
                    } catch (com.google.gson.JsonParseException invalid) {
                        // Keep the last valid layout.
                    }
                    return s.getValue().toString();
                }, List.of(), 0);
                case RangeSetting s -> range(label, s);
                case MultiSelectSetting s -> fromMultiSelect(s);
                default -> throw new IllegalArgumentException("Unsupported setting " + label);
            };
            if (setting instanceof NumberSetting s) {
                option.minimum = s.getMinimum();
                option.maximum = s.getMaximum();
            }
            if (setting instanceof dev.vibe.setting.ColorSetting s) {
                option.color = true;
                option.legacyColor = s;
            }
            if (setting instanceof dev.vibe.setting.ModeSetting s) option.legacyMode = s;
            if (setting instanceof dev.vibe.setting.StringSetting s) {
                option.editableText = true;
                option.maxLength = s.getMaxLength();
            }
            option.legacySetting = setting;
            return option.when(setting::isVisible);
        }

        public int argb() { return legacyColor == null ? VisualModules.tint(value) : legacyColor.getArgb(); }
        public boolean hasOpacity() { return legacyColor != null; }

        public void setArgb(int argb) {
            if (legacyColor == null) set(String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF));
            else set(String.format(Locale.ROOT, "#%08X", (argb << 8) | (argb >>> 24)));
        }

        public static Option decimal(String label, double initial, double min, double max, double step) {
            var setting = new NumberSetting(label, initial, min, max, step);
            var option = new Option(label, scalar(setting.getDouble()), value -> {
                double parsed = parse(value, initial);
                setting.setValue(parsed);
                return scalar(setting.getDouble());
            }, List.of(), step);
            option.minimum = setting.getMinimum();
            option.maximum = setting.getMaximum();
            return option;
        }

        public static Option range(String label, double start, double end, double min, double max, double step) {
            return range(label, new RangeSetting(label, start, end, min, max, step));
        }

        private static Option range(String label, RangeSetting setting) {
            double start = setting.getMin(), end = setting.getMax(), step = setting.getIncrement();
            String initial = encodeRange(setting);
            var option = new Option(label, initial, value -> {
                String[] parts = value.split(";", -1);
                if (parts.length != 2) return encodeRange(setting);
                setting.setRange(parse(parts[0], start), parse(parts[1], end));
                return encodeRange(setting);
            }, List.of(), step);
            option.range = setting;
            option.minimum = setting.getMinimum();
            option.maximum = setting.getMaximum();
            return option;
        }

        public static Option multi(String label, List<String> options, List<String> selected) {
            return fromMultiSelect(new MultiSelectSetting(label, options, selected));
        }

        private static Option fromMultiSelect(MultiSelectSetting setting) {
            var options = setting.getOptions();
            var option = new Option(setting.getRawName(), String.join(",", setting.getValue()), value -> {
                var requested = java.util.Set.copyOf(List.of(value.split(",")));
                var ordered = new java.util.LinkedHashSet<String>();
                for (String choice : setting.getOptions()) if (requested.contains(choice)) ordered.add(choice);
                setting.setValue(ordered);
                return String.join(",", ordered);
            }, List.copyOf(options), 0);
            option.multiple = setting;
            return option;
        }

        public static Option color(String label, String initial, String... presets) {
            var choices = List.of(presets);
            var option = new Option(label, initial, value -> choices.contains(value) || value.matches("#[0-9A-Fa-f]{6}")
                    ? value : initial, choices, 0);
            option.color = true;
            return option;
        }

        public static Option toggle(String label, boolean initial) {
            return choice(label, initial ? "On" : "Off", "Off", "On");
        }

        public static Option number(String label, int initial, int min, int max, int step) {
            var option = new Option(label, Integer.toString(initial), value -> {
                try { return Integer.toString(Math.clamp(Integer.parseInt(value), min, max)); }
                catch (NumberFormatException ignored) { return Integer.toString(initial); }
            }, List.of(), step);
            option.minimum = min;
            option.maximum = max;
            return option;
        }

        public String label() { return label; }
        // Editors and game menus also mutate the original setting directly.
        // Saving or reopening a control must observe those changes immediately.
        private dev.vibe.setting.Setting<?> legacySetting;
        public String value() {
            return switch (legacySetting) {
                case dev.vibe.setting.JsonSetting s -> s.getValue().toString();
                case RangeSetting s -> encodeRange(s);
                case NumberSetting s -> scalar(s.getDouble());
                case dev.vibe.setting.BooleanSetting s -> s.isEnabled() ? "On" : "Off";
                case dev.vibe.setting.ModeSetting s -> s.getValue();
                case dev.vibe.setting.StringSetting s -> s.getValue();
                case dev.vibe.setting.ColorSetting s -> s.getHex();
                case MultiSelectSetting s -> String.join(",", s.getValue());
                case null, default -> value;
            };
        }
        /** Changes with the stored value. Cheap enough to compare every setting while playing. */
        public int stamp() {
            int current = switch (legacySetting) {
                case dev.vibe.setting.JsonSetting s -> s.getValue().hashCode();
                case RangeSetting s -> Double.hashCode(s.getMin()) * 31 + Double.hashCode(s.getMax());
                case NumberSetting s -> Double.hashCode(s.getDouble());
                case dev.vibe.setting.BooleanSetting s -> Boolean.hashCode(s.isEnabled());
                case MultiSelectSetting s -> List.copyOf(s.getValue()).hashCode();
                case null, default -> value().hashCode();
            };
            return missing == null ? current : current * 31 + missing.hashCode();
        }
        public List<String> choices() { return legacyMode != null ? legacyMode.getModes() : multiple != null ? multiple.getOptions() : choices; }
        public boolean visible() { return (parent == null || parent.visible()) && visible.getAsBoolean(); }
        /** Visible and not folded away below a closed heading. Only menus care about that. */
        public boolean shown() {
            for (Option heading = parent; heading != null; heading = heading.parent)
                if (heading.widget instanceof dev.vibe.fabric.screen.SettingHeading fold && !fold.open()) return false;
            return visible();
        }
        public Option when(java.util.function.BooleanSupplier condition) { visible = condition; return this; }
        public boolean on() { return "On".equals(value()); }
        public int number() { return (int)Math.round(decimal()); }
        public double decimal() { return legacySetting instanceof NumberSetting n ? n.getDouble() : Double.parseDouble(value); }
        public boolean numeric() { return step != 0; }
        public boolean json() { return legacySetting instanceof dev.vibe.setting.JsonSetting; }
        public boolean text() { return step == 0 && choices().isEmpty() && !color && !editableText && action == null && widget == null; }
        public boolean editableText() { return editableText; }
        public int maxLength() { return maxLength; }
        public boolean color() { return color; }
        public boolean ranged() { return range != null; }
        public boolean multi() { return multiple != null; }
        public double minimum() { return minimum; }
        public double maximum() { return maximum; }
        public double lower() { return ranged() ? range.getMin() : decimal(); }
        public double upper() { return ranged() ? range.getMax() : decimal(); }
        public boolean selected(String choice) { return multiple != null ? multiple.isSelected(choice) : value().equals(choice); }

        public String display() {
            if (action != null) return SettingKeys.label(this, null);
            if (ranged()) return scalar(lower()) + " – " + scalar(upper());
            if (multi()) return multiple.getValue().size() + " selected";
            return value();
        }

        public void toggle(String choice) {
            if (multiple == null) { set(choice); return; }
            if (!multiple.hasOption(choice)) return;
            multiple.toggle(choice);
            set(String.join(",", multiple.getValue()));
        }

        public java.util.function.DoubleConsumer beginSlide(double ratio) {
            if (!ranged()) return this::slide;
            RangeSetting.Drag drag = range.beginDrag(minimum + Math.clamp(ratio, 0, 1) * (maximum - minimum));
            return next -> {
                drag.move(minimum + Math.clamp(next, 0, 1) * (maximum - minimum));
                set(encodeRange(range));
            };
        }

        public void slide(double ratio) {
            if (!numeric() || ranged()) return;
            double value = Math.clamp(ratio, 0, 1) * (maximum - minimum);
            set(scalar(minimum + Math.round(value / step) * step));
        }
        public void onChange(java.util.function.Consumer<String> listener) { afterChange = listener; }

        public void set(String value) {
            missing = kept.contains(value) && !choices().contains(value) ? value : null;
            String previous = legacySetting == null || multiple != null ? this.value : value();
            String next = normalize.apply(missing == null ? value : initial);
            if (next.equals(previous)) return;
            this.value = next;
            if (afterChange != null) afterChange.accept(next);
        }

        public void adjust(int direction) {
            if (ranged()) set(scalar(lower() + step * direction) + ";" + scalar(upper() + step * direction));
            else if (numeric()) set(scalar(decimal() + step * direction));
            else if (multi()) return;
            else {
                var options = choices();
                if (!options.isEmpty()) set(options.get(Math.floorMod(options.indexOf(value()) + direction, options.size())));
            }
        }

        private static double parse(String value, double fallback) {
            try {
                double number = Double.parseDouble(value);
                return Double.isFinite(number) ? number : fallback;
            } catch (NumberFormatException ignored) { return fallback; }
        }

        private static String encodeRange(RangeSetting setting) { return scalar(setting.getMin()) + ";" + scalar(setting.getMax()); }

        private static String scalar(double value) {
            return java.math.BigDecimal.valueOf(Math.round(value * 1_000_000d), 6).stripTrailingZeros().toPlainString();
        }
    }
}
