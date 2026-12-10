package dev.vibe.fabric.module;

import java.util.List;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;

/** Native Fabric settings for the world and camera renderers. */
public final class VisualModules {
    public final Option fov = Option.number("FOV", 105, 30, 130, 1);
    public final Module fovChanger = visual("FOV Changer", "Set the world field of view.", fov);
    public final Option ratio = Option.choice("Ratio", "4:3", "4:3", "16:9", "16:10", "21:9", "Custom");
    public final Option customRatio = Option.number("Ratio × 100", 133, 50, 350, 1).when(() -> ratio.value().equals("Custom"));
    public final Module aspectRatio = visual("Aspect Ratio", "Change world proportions independently of the HUD.", ratio, customRatio);

    public final Option crosshairMode = Option.choice("Shape", "Cross", "Cross", "Dot", "Circle", "Chevron");
    public final Option crosshairColor = color("White");
    public final Option crosshairLength = Option.number("Length", 5, 2, 20, 1);
    public final Option crosshairGap = Option.number("Gap", 4, 0, 15, 1);
    public final Option crosshairThickness = Option.number("Thickness", 1, 1, 4, 1);
    public final Option crosshairOutline = Option.toggle("Outline", true);
    public final Option crosshairDynamic = Option.toggle("Movement gap", true);
    public final Option crosshairBreak = Option.toggle("Break circle", true);
    public final Module crosshair = visual("CustomCrosshair", "Draw a configurable crosshair and mining indicator.",
            crosshairMode, crosshairColor, crosshairLength, crosshairGap, crosshairThickness, crosshairOutline, crosshairDynamic, crosshairBreak);

    public final Paint blockOverlay = new Paint("BlockOverlay", "Highlight the shape of the block under the crosshair.", "Cyan", false);
    public final Paint bedEsp = new Paint("BedESP", "Highlight nearby beds in loaded chunks.", "Rose", true);
    public final Paint blockEsp = new Paint("BlockESP", "Highlight blocks selected in the block editor.", "Cyan", true);
    public final Option blockList = Option.text("Selected blocks", "minecraft:diamond_ore,minecraft:deepslate_diamond_ore").when(() -> false);
    public final Option blockStyles = Option.text("Block styles", "").when(() -> false);
    public final Option blockRange = Option.number("Range", 24, 8, 48, 4);
    public final Option blockNatural = Option.toggle("Use block colors", true);
    public final Module blocks = extra(blockEsp, blockList, blockStyles, blockRange, blockNatural);

    public final Paint collision = new Paint("Collision Preview", "Outline nearby block collision shapes.", "Cyan", false);
    public final Option collisionRange = Option.number("Range", 10, 4, 20, 2);
    public final Option collisionMinimal = Option.toggle("Minimal edges", true);
    public final Option collisionFade = Option.toggle("Fade at distance", true);
    public final Module collisions = extra(collision, collisionRange, collisionMinimal, collisionFade);
    public final Paint change = new Paint("BlockChangeESP", "Highlight block updates received while nearby.", "Amber", true);
    public final Option changeLife = Option.number("Lifetime ms", 1400, 250, 4000, 50);
    public final Module blockChange = extra(change, changeLife);

    public final Paint tnt = new Paint("TNT ESP", "Show the predicted detonation position, fuse and blast radius.", "Rose", false);
    public final Option tntRadius = Option.number("Radius", 4, 1, 12, 1);
    public final Option tntPredict = Option.toggle("Predict detonation", true);
    public final Module tntEsp = extra(tnt, tntRadius, tntPredict);
    public final Paint targeting = new Paint("TargetESP", "Mark the player you recently attacked.", "Rose", false);
    public final Option targetStyle = Option.choice("Marker", "Ring", "Ring", "Box", "Diablo");
    public final Module targetEsp = extra(targeting, targetStyle);
    public final Paint trajectory = new Paint("Trajectories", "Preview a held projectile and show nearby projectiles' recent paths.", "Mint", false);
    public final Option trajectoryHeld = Option.toggle("Held projectile", true);
    public final Option trajectoryTrails = Option.toggle("Projectile trails", true);
    public final Option trajectorySteps = Option.number("Prediction ticks", 60, 10, 100, 5);
    public final Module trajectories = extra(trajectory, trajectoryHeld, trajectoryTrails, trajectorySteps);
    public final Paint prediction = new Paint("Movement Predictor", "Preview your movement using current inputs and terrain collisions.", "Violet", false);
    public final Option predictTicks = Option.number("Ticks", 20, 5, 50, 1);
    public final Module movementPredictor = extra(prediction, predictTicks);
    public final Paint route = new Paint("Path", "Visualize a walkable path to the nearest player through loaded terrain.", "Mint", false);
    public final Option pathRange = Option.number("Range", 40, 8, 64, 4);
    public final Option pathPartial = Option.toggle("Show partial path", true);
    public final Module path = extra(route, pathRange, pathPartial);

    public final Option arrowMode = Option.choice("Show", "Players and projectiles", "Players and projectiles", "Players", "Projectiles");
    public final Option arrowColor = color("Cyan");
    public final Option arrowRange = Option.number("Range", 55, 16, 96, 3);
    public final Module arrows = visual("OOF Arrows", "Show off-screen directions to players and projectiles.", arrowMode, arrowColor, arrowRange);
    public final Option breakColor = color("Mint");
    public final Module breakProgress = visual("Break Progress", "Show the mining percentage at the block being broken.", breakColor);
    public final Option debrisCount = Option.number("Count", 14, 4, 32, 2);
    public final Module blockDebris = visual("Block Debris", "Show material fragments when a nearby solid block breaks.", debrisCount);

    public final Option hitColor = Option.choice("Color", "White", "White", "Cyan", "Mint", "Amber", "Rose", "Violet");
    public final Option hitDuration = Option.number("Duration ms", 240, 60, 1500, 10);
    public final Option hitSize = Option.number("Size", 6, 2, 24, 1);
    public final Option hitCrosshair = Option.toggle("2D crosshair", true);
    public final Option hitWorld = Option.toggle("3D world", false);
    public final Option hitTorus = Option.toggle("Torus", false);
    public final Option hitHologram = Option.toggle("Hologram", false);
    public final Option hitComic = Option.toggle("Comic", false);
    public final Option hitParticles = Option.toggle("Particles", false);
    public final Option hitSound = Option.toggle("Sounds", false);
    public final Option hitSoundStyle = Option.choice("Sound", "Soft Tap", "Soft Tap", "Chime", "Pulse").when(hitSound::on);
    public final Option hitVolume = Option.number("Volume", 45, 0, 100, 5).when(hitSound::on);
    public final Module hitmarker = visual("Hitmarker", "Show feedback when an observed hit lands.", hitColor, hitDuration, hitSize,
            hitCrosshair, hitWorld, hitTorus, hitHologram, hitComic, hitParticles, hitSound, hitSoundStyle, hitVolume);
    public final Option damageColor = color("Rose");
    public final Option damageLife = Option.number("Lifetime ms", 950, 250, 2500, 50);
    public final Option damageRise = Option.number("Rise", 10, 2, 30, 1);
    public final Option damageFade = Option.toggle("Fade", true);
    public final Option damageGlow = Option.toggle("Glow", true);
    public final Module damageEsp = visual("DamageESP", "Display observed health loss as floating numbers.", damageColor, damageLife, damageRise, damageFade, damageGlow);
    public final Option killMode = Option.choice("Mode", "Shockwave", "Shattered Glass", "Dissolving Silhouette", "Shockwave", "Holy", "Helicopter");
    public final Option killColor = color("Cyan");
    public final Option killLife = Option.number("Duration ms", 3200, 800, 9000, 100);
    public final Option killOwn = Option.toggle("Only your kills", true);
    public final Module killEffects = visual("KillEffects", "Play a world effect after an observed death.", killMode, killColor, killLife, killOwn);
    public final Option beverageChat = Option.toggle("Chat message", true);
    public final Option beverageNotification = Option.toggle("Notification", true);
    public final Option beverageApples = Option.toggle("Gapple", true);
    public final Module beverage = visual("Beverage Notification", "Report nearby potion drinking and golden apple use.",
            beverageChat, beverageNotification, beverageApples);
    public final Module fakePlayer = visual("Fake Player", "Spawn a local player dummy to preview rendering and HUD elements.");

    public final Option f5Duration = Option.number("Duration ms", 280, 100, 800, 10);
    public final Option f5Ease = Option.choice("Easing", "Smoothstep", "Smoothstep", "Sine", "Cubic", "Linear");
    public final Option f5Direction = Option.choice("Direction", "Top", "Top", "Left", "Right");
    public final Module smoothF5 = visual("SmoothF5", "Ease the world camera between first and third person.", f5Duration, f5Ease, f5Direction);
    public final Option freeLookHold = Option.toggle("Hold", true);
    public final Module freeLook = visual("FreeLook", "Look around without changing player yaw and pitch. Bind FreeLook in Controls.", freeLookHold);
    public final Option freecamSpeed = Option.number("Speed", 9, 2, 30, 1);
    public final Option freecamCollision = Option.toggle("Camera collision", false);
    public final Option droneModel = Option.toggle("Third-person drone", true);
    public final Option droneTrail = Option.toggle("Drone trail", false);
    public final Option droneColor = color("Cyan").when(droneTrail::on);
    public final Option cameraRoute = Option.text("Camera path", "").when(() -> false);
    public final Option cameraSegment = Option.number("Seconds per pose", 3, 1, 15, 1);
    public final Module freecam = visual("Freecam", "Fly a detached camera or play a saved camera route.",
            freecamSpeed, freecamCollision, droneModel, droneTrail, droneColor, cameraRoute, cameraSegment);

    public final Option saturationStrength = Option.number("Saturation", 125, 0, 240, 5);
    public final Option contrast = Option.number("Contrast", 100, 50, 180, 5);
    public final Option exposure = Option.number("Exposure", 100, 50, 180, 5);
    public final Module saturation = visual("Saturation", "Adjust world color, contrast, and exposure.", saturationStrength, contrast, exposure);
    public final Option blurStrength = Option.number("Strength", 58, 0, 85, 1);
    public final Module motionBlur = visual("MotionBlur", "Blend consecutive world frames before rendering the HUD.", blurStrength);
    public final Option itemSpin = Option.number("Air rotation", 10, 0, 30, 1);
    public final Module itemPhysics = visual("Item Physics", "Rest dropped items flat on the ground and tumble them through the air.", itemSpin);
    public final Option ambiTime = Option.toggle("Time", false);
    public final Option time = Option.number("Time ticks", 6000, 0, 23900, 100).when(ambiTime::on);
    public final Option ambiWeather = Option.toggle("Weather", false);
    public final Option weather = Option.choice("Weather mode", "Clear", "Clear", "Rain", "Snow").when(ambiWeather::on);
    public final Option fog = Option.toggle("Fog", false);
    public final Option fogPalette = Option.choice("Fog color mode", "Love", "Love", "Static", "Fade").when(fog::on);
    public final Option fogColor = Option.choice("Fog color", "Cyan", "Cyan", "Mint", "Amber", "Rose", "Violet", "White").when(fog::on);
    public final Option fogEndColor = Option.choice("Fog fade color", "Violet", "Cyan", "Mint", "Amber", "Rose", "Violet", "White").when(() -> fog.on() && fogPalette.value().equals("Fade"));
    public final Option fogTint = Option.number("Fog tint", 55, 0, 100, 5).when(fog::on);
    public final Option fogRange = Option.number("Fog distance", 45, 8, 160, 1).when(fog::on);
    public final Option customSun = Option.toggle("Custom sun", false);
    public final Option sunColor = Option.choice("Sun color", "Amber", "Cyan", "Mint", "Amber", "Rose", "Violet", "White").when(customSun::on);
    public final Option sunSize = Option.number("Sun size", 115, 40, 250, 5).when(customSun::on);
    public final Option customMoon = Option.toggle("Custom moon", false);
    public final Option moonColor = Option.choice("Moon color", "Cyan", "Cyan", "Mint", "Amber", "Rose", "Violet", "White").when(customMoon::on);
    public final Option moonSize = Option.number("Moon size", 130, 40, 250, 5).when(customMoon::on);
    public final Option fireflies = Option.toggle("Fireflies", false);
    public final Option fireflyCount = Option.number("Firefly count", 16, 4, 36, 2).when(fireflies::on);
    public final Option shootingStars = Option.toggle("Shooting stars", false);
    public final Option aurora = Option.toggle("Polar lights", false);
    public final Option shine = Option.toggle("Shine", false);
    public final Option skyColor = Option.choice("Sky effect color", "Mint", "Cyan", "Mint", "Amber", "Rose", "Violet", "White")
            .when(() -> fireflies.on() || aurora.on() || shine.on());
    public final Module ambience = visual("Ambience", "Change local time, sky objects, precipitation, and fog.", ambiTime, time,
            ambiWeather, weather, fog, fogPalette, fogColor, fogEndColor, fogTint, fogRange, customSun, sunColor, sunSize, customMoon, moonColor, moonSize,
            fireflies, fireflyCount, shootingStars, aurora, shine, skyColor);

    public final Option glintColor = color("Violet");
    public final Option glintOpacity = Option.number("Opacity", 80, 0, 100, 5);
    public final Option glintSpeed = Option.number("Speed", 100, 0, 300, 10);
    public final Module glint = visual("Enchantment Glint", "Recolor and retime the native enchantment glint.", glintColor, glintOpacity, glintSpeed);
    public final Option itemGlowColor = Option.choice("Color", "Violet", "Cyan", "Gold", "Red", "Violet", "White", "Rainbow");
    public final Option itemGlowStrength = Option.number("Strength", 70, 10, 100, 10);
    public final Option itemGlowRange = Option.number("Range", 40, 8, 80, 4);
    public final Option itemGlowPulse = Option.toggle("Pulse", true);
    public final Option itemGlowHeld = Option.toggle("Held items", true);
    public final Option itemGlowDropped = Option.toggle("Dropped items", false);
    public final Option itemGlowRadius = Option.number("Radius", 14, 3, 32, 1).when(itemGlowHeld::on);
    public final Option itemGlowInside = Option.choice("Effect", "Outer", "Outer", "Inner", "Both").when(itemGlowHeld::on);
    public final Module itemGlow = visual("ItemGlow", "Draw a soft glow around held or dropped items.", itemGlowColor,
            itemGlowStrength, itemGlowPulse, itemGlowHeld, itemGlowDropped, itemGlowRadius, itemGlowInside, itemGlowRange);
    public final Option chunkMode = Option.choice("Mode", "Rise", "Rise", "Fade");
    public final Option chunkDuration = Option.number("Duration ms", 380, 100, 1200, 20);
    public final Option chunkHeight = Option.number("Rise height", 12, 3, 32, 1).when(() -> chunkMode.value().equals("Rise"));
    public final Module chunkAnimation = visual("ChunkAnimation", "Animate newly drawn terrain sections with the native chunk buffer.", chunkMode, chunkDuration, chunkHeight);
    public final Option animationStyle = Option.choice("Blocking style", "1.7", "Vanilla", "1.7", "Reverse", "Reverse Spin",
            "Spin", "Orbit", "Swank", "Slide", "Sigma", "Exhibition", "Diablo", "ExihiDiablo");
    public final Option handOffsetX = Option.number("X offset", 0, -50, 50, 2);
    public final Option handOffsetY = Option.number("Y offset", 0, -50, 50, 2);
    public final Option handOffsetZ = Option.number("Z offset", 0, -50, 50, 2);
    public final Module animations = visual("Animations", "Change first-person sword poses when holding the use key.",
            animationStyle, handOffsetX, handOffsetY, handOffsetZ);

    public final Option cosmeticHat = Option.toggle("China Hat", true);
    public final Option cosmeticHatPitch = Option.toggle("Follow head pitch", true).when(cosmeticHat::on);
    public final Option cosmeticTrail = Option.toggle("Trail", false);
    public final Option cosmeticJump = Option.toggle("Jump circle", false);
    public final Option cosmeticFoot = Option.toggle("Footprints", false);
    public final Option cosmeticDust = Option.toggle("Landing dust", false);
    public final Option cosmeticTargetRing = Option.toggle("Target circle", false);
    public final Option cosmeticRainbow = Option.toggle("Rainbow", false);
    public final Option cosmeticColor = color("Rose");
    public final Module cosmetics = visual("CustomCosmetics", "Draw local cosmetic effects and bouncy landing fragments.", cosmeticHat,
            cosmeticHatPitch, cosmeticTrail, cosmeticJump, cosmeticFoot, cosmeticDust, cosmeticTargetRing, cosmeticRainbow, cosmeticColor);
    public final Option cuteColor = Option.choice("Color", "Love", "Love", "Cyan", "Mint", "Amber", "Rose", "Violet", "White");
    public final Option cuteHearts = Option.toggle("Heart trail", true);
    public final Option cuteBed = Option.toggle("Bed burst", true);
    public final Module cute = visual("Cute Visuals", "Leave rising hearts and react to nearby bed destruction.", cuteColor, cuteHearts, cuteBed);

    public final Option customSwords = Option.toggle("Swords", true);
    public final Option customAvatar = Option.toggle("Player model", true);
    public final Option swordFile = Option.text("Sword file", "").when(() -> false);
    public final Option avatarFile = Option.text("Player file", "").when(() -> false);
    public final Option swordScale = Option.number("Sword scale", 100, 25, 250, 5).when(customSwords::on);
    public final Option modelInventory = Option.toggle("Inventory and dropped items", false).when(customSwords::on);
    public final Option modelOtherPlayers = Option.toggle("Other players", false).when(customAvatar::on);
    public final Module customModels = visual("CustomModelRenderer", "Load local OBJ, GLB and glTF meshes from Vibe tools.",
            customSwords, customAvatar, swordFile, avatarFile, swordScale, modelInventory, modelOtherPlayers);

    final List<Module> all = List.of(fovChanger, aspectRatio, crosshair, blockOverlay.module, bedEsp.module, blocks, collisions, blockChange,
            tntEsp, targetEsp, trajectories, movementPredictor, path, arrows, breakProgress, blockDebris,
            hitmarker, damageEsp, killEffects, beverage, fakePlayer, smoothF5, freeLook, freecam, saturation, motionBlur, itemPhysics, ambience, glint, itemGlow, chunkAnimation, animations, cosmetics, cute, customModels);

    public static final class Paint {
        public final Option color, style, throughWalls, width, opacity, colorMode;
        public final Module module;

        Paint(String name, String description, String base, boolean xray) {
            color = VisualModules.color(base);
            style = Option.choice("Style", "Outline", "Outline", "Fill", "Both");
            throughWalls = Option.toggle("Through walls", xray);
            width = Option.number("Line width", 2, 1, 6, 1);
            opacity = Option.number("Fill opacity", 23, 0, 100, 1);
            colorMode = Option.choice("Color mode", "Static", "Static", "Fade", "Rainbow");
            module = visual(name, description, color, colorMode, style, throughWalls, width, opacity);
        }

        public int color(double phase) {
            int main = tint(color.value());
            double time = System.nanoTime() % 6_000_000_000L / 6e9;
            return switch (colorMode.value()) {
                case "Rainbow" -> java.awt.Color.HSBtoRGB((float)((time + phase) % 1), .65f, 1f);
                case "Fade" -> mix(main, 0xffb49aff, .5 + .5 * Math.sin((time + phase) * Math.PI * 2));
                default -> main;
            };
        }
    }

    public static Option color(String initial) {
        return Option.color("Color", initial, "Cyan", "Mint", "Amber", "Rose", "Violet", "White");
    }

    public static int tint(String name) {
        if (name.length() == 7 && name.charAt(0) == '#') {
            try { return 0xff000000 | Integer.parseInt(name.substring(1), 16); }
            catch (NumberFormatException ignored) { }
        }
        return switch (name) {
            case "Mint" -> 0xff74eec7;
            case "Amber" -> 0xffffce72;
            case "Rose" -> 0xffff7295;
            case "Violet" -> 0xffbd9bff;
            case "White" -> 0xfff3f5ff;
            default -> 0xff59deef;
        };
    }

    private static int mix(int a, int b, double p) {
        int r = (int)Math.round((a >> 16 & 255) * (1 - p) + (b >> 16 & 255) * p);
        int g = (int)Math.round((a >> 8 & 255) * (1 - p) + (b >> 8 & 255) * p);
        int blue = (int)Math.round((a & 255) * (1 - p) + (b & 255) * p);
        return 0xff000000 | r << 16 | g << 8 | blue;
    }

    public float aspect() {
        return switch (ratio.value()) {
            case "16:9" -> 16 / 9f;
            case "16:10" -> 1.6f;
            case "21:9" -> 21 / 9f;
            case "Custom" -> customRatio.number() / 100f;
            default -> 4 / 3f;
        };
    }

    static Module visual(String name, String description, Option... options) {
        return new Module(name, "Visual", description, Option.toggle("Enabled", false), List.of(options));
    }

    private static Module extra(Paint paint, Option... options) {
        var settings = new java.util.ArrayList<>(paint.module.options());
        settings.addAll(List.of(options));
        return new Module(paint.module.name(), paint.module.category(), paint.module.description(), paint.module.enabled(), List.copyOf(settings));
    }
}
