package dev.vibe.fabric.module;

import java.util.List;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.gizmos.GizmoStyle;

/** Native Fabric settings for the world and camera renderers. */
public final class VisualModules {
    public final Option lavaAlpha = Option.number("Alpha", 100, 0, 255, 1);
    public final Module transparentLava = visual("Transparent Lava", "Adjust lava surface opacity.", lavaAlpha);
    public final Option fov = Option.number("FOV", 105, 30, 130, 1);
    public final Module fovChanger = visual("FOV Changer", "Set a custom client field of view", fov);
    public final Option ratio = Option.choice("Ratio", "4:3", "4:3", "16:9", "16:10", "21:9", "Custom");
    public final Option customRatio = Option.decimal("Custom Ratio", 1.33, .5, 3.5, .01).when(() -> ratio.value().equals("Custom"));
    public final Option aspectHand = Option.toggle("Affect Hand", false);
    public final Module aspectRatio = visual("Aspect Ratio", "Change world proportions independently of the HUD and first-person hand",
            ratio, customRatio, aspectHand);

    public final Module shulkerPreview = visual("Shulker Preview", "Show all 27 slots when hovering over a shulker box.");
    public final CrosshairSettings hair = new CrosshairSettings();
    public final Option crosshairCooldown = Option.legacy(hair.cooldown);
    public final Module crosshair = hair.module("CustomCrosshair", "Custom first-person crosshair");
    public final BlockOverlaySettings blockOverlay = new BlockOverlaySettings();
    public final BedEspSettings bedEsp = new BedEspSettings();
    public final Paint blockEsp = new Paint("BlockESP", "Highlight blocks selected in the block editor.", "Cyan", true, "SMP");
    public final Option blockList = Option.text("Selected blocks", "minecraft:diamond_ore,minecraft:deepslate_diamond_ore", 262144).when(() -> false);
    public final Option blockStyles = Option.text("Block styles", "", 1048576).when(() -> false);
    public final Option blockRange = Option.number("Range", 24, 8, 48, 4);
    public final Option blockNatural = Option.toggle("Use block colors", true);
    public final Option blockExposed = Option.toggle("Exposed Only", false);
    public final Module blocks = extra(blockEsp, blockList, blockStyles, blockRange, blockNatural, blockExposed);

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
    public final TargetEspSettings target = new TargetEspSettings();
    public final Module targetEsp = target.module("TargetESP", "Highlight the active combat target.");
    public final TrajectoriesSettings trajectory = new TrajectoriesSettings();
    public final Module trajectories = trajectory.module("Trajectories", "Predict bow and throwable projectile paths");
    public final Paint prediction = new Paint("Movement Predictor", "Preview your movement using current inputs and terrain collisions.", "Violet", false);
    public final Option predictTicks = Option.number("Ticks", 20, 5, 50, 1);
    public final Module movementPredictor = extra(prediction, predictTicks);
    public final PathSettings navigation = new PathSettings();
    public final Module path = navigation.module("Path", "Render walkable routes to nearby targets");

    public final OofArrowsSettings indicators = new OofArrowsSettings();
    public final Module arrows = indicators.module("OOF Arrows", "Directional target indicators with view and visibility filters");
    public final BreakProgressSettings breaking = new BreakProgressSettings();
    public final Module breakProgress = breaking.module("BreakProgress", "Show manual and BedAura mining progress");
    public final DebrisSettings debris = new DebrisSettings();
    public final Module blockDebris = debris.module("Block Debris", "Bounce material fragments from broken blocks");

    public final HitmarkerSettings hit = new HitmarkerSettings();
    public final Module hitmarker = hit.module("Hitmarker", "Crosshair, world, torus, hologram and particle hit confirmations.");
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

    public final Option f5Speed = Option.decimal("Speed", 4, 1, 12, .25);
    public final Option f5Ease = Option.choice("Easing", "Sine", "Linear", "Sine", "Cubic", "Quintic");
    public final Option f5Direction = Option.choice("Direction", "Top", "Top", "Left", "Right");
    public final Module smoothF5 = visual("SmoothF5", "Smooth perspective transitions around the player", f5Speed, f5Ease, f5Direction);
    public final Module fastSneak = visual("Fast Sneak", "Snap the camera to its crouching or standing height");
    public final Option freeLookHold = Option.toggle("Hold", true);
    public final Module freeLook = visual("FreeLook", "Look around independently of player aim; Hold uses this module's keybind", freeLookHold);
    public final FreecamSettings flight = new FreecamSettings();
    public final Module freecam = flight.module("Freecam", "Fly an FPV drone or play a camera rig");

    public final Option saturationStrength = Option.decimal("Saturation", 1, -1, 5, .05);
    public final Module saturation = visual("Saturation", "Adjust world colour saturation", saturationStrength);
    public final Option blurStrength = Option.decimal("Strength", .65, 0, .95, .01);
    public final Option blurTurningOnly = Option.toggle("Only While Turning", false);
    public final Option blurTurnThreshold = Option.decimal("Turn Threshold", .3, 0, 5, .1).when(blurTurningOnly::on);
    public final Module motionBlur = visual("MotionBlur", "Temporal world blur with a sharp HUD",
            blurStrength, blurTurningOnly, blurTurnThreshold);
    public final Option itemSpin = Option.decimal("Rotation Speed", 1, 0, 3, .05);
    public final Option itemSettle = Option.number("Settling Speed", 12, 2, 30, 1);
    public final Option itemAirSpin = Option.toggle("Spin In Air", true);
    public final Module itemPhysics = visual("Item Physics", "Dropped items tumble in the air and settle flat on the ground",
            itemSpin, itemSettle, itemAirSpin);
    public final SmallTotems totems = new SmallTotems();
    public final Ambience atmosphere = new Ambience();
    public final Module ambience = visual("Ambience", "Local time, weather, fog and atmospheric world effects",
            atmosphere.options().toArray(Option[]::new));

    public final Option glintColor = color("Violet");
    public final Option glintOpacity = Option.number("Opacity", 80, 0, 100, 5);
    public final Option glintSpeed = Option.number("Speed", 100, 0, 300, 10);
    public final Module glint = visual("Enchantment Glint", "Recolor and retime the native enchantment glint.", glintColor, glintOpacity, glintSpeed);
    public final ItemGlowSettings glow = new ItemGlowSettings();
    public final Module itemGlow = glow.module;
    public final Option chunkMode = Option.choice("Animation", "Rise", "Rise", "Drop", "Slide", "Grow");
    public final Option chunkDuration = Option.number("Duration (ms)", 600, 150, 2000, 25);
    public final Option chunkDistance = Option.number("Distance", 16, 2, 48, 1).when(() -> !chunkMode.value().equals("Grow"));
    public final Module chunkAnimation = visual("ChunkAnimation", "Smooth animations for newly loaded chunks",
            chunkMode, chunkDuration, chunkDistance);
    public final AnimationSettings animation = new AnimationSettings();
    public final Module animations = animation.module("Animations", "Customize first-person item use");
    /** On while the inspect animation plays, so its key starts and stops it. */
    public final Module knifeInspect = visual("Knife Inspect", "Inspect the knife when Swords Animation in Animations is CounterStrike. Bind a key to start and stop it.");

    public final CosmeticSettings effects = new CosmeticSettings();
    public final Module cosmetics = effects.module("CustomCosmetics", "China hat, player trail and detailed jump circles");
    public final CuteSettings particles = new CuteSettings();
    public final Module cute = particles.module("Cute Visuals", "Bed-break bursts and heart or dot trails");

    public final ModelSettings models = new ModelSettings();
    public final Module customModels = models.module("CustomModelRenderer", "Replace swords and player models");

    public static final class Paint {
        public final Option color, style, throughWalls, width, opacity, colorMode;
        public final Module module;

        Paint(String name, String description, String base, boolean xray) {
            this(name, description, base, xray, "Visual");
        }

        Paint(String name, String description, String base, boolean xray, String category) {
            color = VisualModules.color(base);
            style = Option.choice("Style", "Outline", "Outline", "Fill", "Both");
            throughWalls = Option.toggle("Through walls", xray);
            width = Option.number("Line width", 2, 1, 6, 1);
            opacity = Option.number("Fill opacity", 23, 0, 100, 1);
            colorMode = Option.choice("Color mode", "Static", "Static", "Fade", "Rainbow");
            module = Modules.toggle(name, category, description, false, color, colorMode, style, throughWalls, width, opacity);
        }

        public GizmoStyle gizmo(int color) {
            int fill = Math.round((color >>> 24) * opacity.number() / 100f) << 24 | color & 0xffffff;
            return switch (style.value()) {
                case "Fill" -> GizmoStyle.fill(fill);
                case "Both" -> GizmoStyle.strokeAndFill(color, width.number(), fill);
                default -> GizmoStyle.stroke(color, width.number());
            };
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
            case "Custom" -> (float)customRatio.decimal();
            default -> 4 / 3f;
        };
    }

    static Module visual(String name, String description, Option... options) {
        return new Module(name, "Visual", description, Option.toggle("Enabled", false), List.of(options));
    }

    private static Module extra(Paint paint, Option... options) {
        var settings = new java.util.ArrayList<>(paint.module.options());
        settings.addAll(List.of(options));
        return new Module(paint.module.legacyName(), paint.module.category(), paint.module.description(), paint.module.enabled(), List.copyOf(settings));
    }
}
