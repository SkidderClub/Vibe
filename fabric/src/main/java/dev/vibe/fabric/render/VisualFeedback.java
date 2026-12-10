package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class VisualFeedback {
    private static final VisualModules OPTIONS = VibeFabric.MODULES.visuals;
    private static final UUID DUMMY = UUID.fromString("6a7ef32a-86bf-4aba-8ca0-c05d8806132d");
    private static final int DUMMY_ID = -731864;
    private final Map<Integer, Observation> samples = new LinkedHashMap<>();
    private final Map<Integer, Long> attacks = new HashMap<>();
    private final Map<UUID, String> drinks = new HashMap<>();
    private final ArrayDeque<Hit> hits = new ArrayDeque<>();
    private final ArrayDeque<Damage> numbers = new ArrayDeque<>();
    private final ArrayDeque<Death> deaths = new ArrayDeque<>();
    private ClientLevel world;
    private RemotePlayer dummy;
    private long crosshair;
    private int drinkTicks;

    public void attack(LivingEntity target) {
        if (world == null || target.level() != world || !OPTIONS.hitmarker.active() && !OPTIONS.killEffects.active()) return;
        attacks.put(target.getId(), now());
        samples.putIfAbsent(target.getId(), new Observation(target.getHealth(), target.hurtTime, target.isAlive()));
    }

    public void tick(Minecraft client) {
        if (world != client.level) {
            samples.clear();
            attacks.clear();
            hits.clear();
            numbers.clear();
            deaths.clear();
            drinks.clear();
            dummy = null;
            crosshair = 0;
            world = client.level;
        }
        if (world == null || client.player == null) return;
        updateDummy(client);
        if (OPTIONS.beverage.active() && ++drinkTicks % 2 == 0) observeDrinks(client);
        else if (!OPTIONS.beverage.active()) drinks.clear();
        long time = now();
        if (!OPTIONS.hitmarker.active()) { hits.clear(); crosshair = 0; }
        if (!OPTIONS.damageEsp.active()) numbers.clear();
        if (!OPTIONS.killEffects.active()) deaths.clear();
        hits.removeIf(hit -> time - hit.time > Math.max(850, OPTIONS.hitDuration.number()));
        numbers.removeIf(hit -> time - hit.time > OPTIONS.damageLife.number());
        deaths.removeIf(hit -> time - hit.time > OPTIONS.killLife.number());
        attacks.values().removeIf(hit -> time - hit > 8000);
        if (!OPTIONS.hitmarker.active() && !OPTIONS.killEffects.active() && !OPTIONS.damageEsp.active()) {
            samples.clear();
            attacks.clear();
            return;
        }
        var seen = new java.util.HashSet<Integer>();
        for (Entity entity : world.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living == client.player || living.distanceToSqr(client.player) > 48 * 48) continue;
            if (seen.size() >= 128) break;
            int id = living.getId();
            seen.add(id);
            float health = living.getHealth();
            boolean alive = !living.isDeadOrDying();
            Observation old = samples.put(id, new Observation(health, living.hurtTime, alive));
            if (old == null) continue;
            double damage = old.health - health;
            long strike = attacks.getOrDefault(id, 0L);
            boolean credited = strike != 0 && time - strike < 8000;
            if (damage > .05 && OPTIONS.damageEsp.active()) {
                numbers.addLast(new Damage(living.position().add(0, living.getBbHeight() + .18, 0), damage, time));
                while (numbers.size() > 40) numbers.removeFirst();
            }
            if (credited && time - strike < 900 && (damage > .05 || living.hurtTime > old.hurt) && OPTIONS.hitmarker.active()) {
                if (hits.isEmpty() || hits.getLast().id != id || time - hits.getLast().time > 170) hit(living, time);
            }
            if (old.alive && !alive && OPTIONS.killEffects.active() && (!OPTIONS.killOwn.on() || credited)) {
                deaths.addLast(new Death(living.position(), living.getBbWidth(), living.getBbHeight(), living.getYRot(), id, time));
                while (deaths.size() > 6) deaths.removeFirst();
            }
        }
        samples.keySet().retainAll(seen);
    }

    private void hit(LivingEntity living, long time) {
        crosshair = time;
        hits.addLast(new Hit(living.getId(), living.position(), living.getBbWidth(), living.getBbHeight(), living.getYRot(), time));
        while (hits.size() > 12) hits.removeFirst();
        if (OPTIONS.hitSound.on()) {
            var sound = switch (OPTIONS.hitSoundStyle.value()) {
                case "Chime" -> SoundEvents.NOTE_BLOCK_CHIME;
                case "Pulse" -> SoundEvents.NOTE_BLOCK_BASS;
                default -> SoundEvents.NOTE_BLOCK_HAT;
            };
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1f, OPTIONS.hitVolume.number() / 100f));
        }
    }

    private void updateDummy(Minecraft client) {
        if (!OPTIONS.fakePlayer.active()) {
            if (dummy != null) world.removeEntity(DUMMY_ID, Entity.RemovalReason.DISCARDED);
            dummy = null;
            return;
        }
        if (dummy != null) return;
        if (world.getEntity(DUMMY_ID) != null) return;
        var profile = new com.mojang.authlib.GameProfile(DUMMY, "VibeDummy");
        dummy = new RemotePlayer(world, profile);
        dummy.setId(DUMMY_ID);
        dummy.setPos(client.player.position().add(client.player.getLookAngle().multiply(2, 0, 2)));
        dummy.setYRot(client.player.getYRot() + 180);
        dummy.setYHeadRot(dummy.getYRot());
        dummy.setYBodyRot(dummy.getYRot());
        world.addEntity(dummy);
    }

    private void observeDrinks(Minecraft client) {
        var seen = new java.util.HashSet<UUID>();
        for (var player : world.players()) {
            if (player == client.player || !player.isUsingItem() || player.distanceToSqr(client.player) > 32 * 32) continue;
            var stack = player.getUseItem();
            boolean drink = stack.getUseAnimation() == ItemUseAnimation.DRINK;
            boolean apple = OPTIONS.beverageApples.on() && (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE));
            if (!drink && !apple) continue;
            seen.add(player.getUUID());
            String item = stack.getHoverName().getString();
            if (item.equals(drinks.put(player.getUUID(), item))) continue;
            String name = player.getName().getString();
            String message = name + (apple ? " is eating " : " is drinking ") + item;
            if (OPTIONS.beverageChat.on()) client.gui.hud.getChat().addClientSystemMessage(Component.literal("Vibe").withColor(0x71dce9)
                    .append(Component.literal("  ›  ").withColor(0x7190a4)).append(Component.literal(message).withColor(0xf0f6ff)));
            if (OPTIONS.beverageNotification.on()) VibeFabric.HUD.notice("beverage:" + player.getUUID(), name, item);
        }
        drinks.keySet().retainAll(seen);
    }

    public void hud(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (client.gui.screen() != null || client.player == null || !OPTIONS.hitmarker.active() || !OPTIONS.hitCrosshair.on() || crosshair == 0) return;
        float age = (now() - crosshair) / (float)OPTIONS.hitDuration.number();
        if (age >= 1f) return;
        int color = VisualWorld.alpha(VisualModules.tint(OPTIONS.hitColor.value()), 1 - age * age);
        float extent = OPTIONS.hitSize.number(), centerX = graphics.guiWidth() / 2f, centerY = graphics.guiHeight() / 2f;
        for (int i = 0; i < 4; i++) {
            graphics.pose().pushMatrix().translate(centerX, centerY).rotate((float)(Math.PI * (.25 + i * .5)));
            graphics.fill(4, -1, 4 + Math.round(extent), 1, color);
            graphics.pose().popMatrix();
        }
    }

    public void submit(LevelSubmitContext context) {
        if (world == null || hits.isEmpty() && numbers.isEmpty() && deaths.isEmpty()) return;
        long time = now();
        try (var collector = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            for (Hit hit : hits) renderHit(hit, time);
            for (Damage damage : numbers) {
                float t = (time - damage.time) / (float)OPTIONS.damageLife.number();
                if (t >= 1f) continue;
                double rise = (1 - (1 - t) * (1 - t)) * OPTIONS.damageRise.number() / 10f;
                int color = VisualWorld.alpha(VisualModules.tint(OPTIONS.damageColor.value()), OPTIONS.damageFade.on() ? 1 - t : 1);
                var value = String.format(java.util.Locale.ROOT, "%.1f", damage.damage);
                var at = damage.origin.add(0, rise, 0);
                if (OPTIONS.damageGlow.on()) Gizmos.billboardText(value, at.add(.012, -.012, 0), TextGizmo.Style.forColorAndCentered(VisualWorld.alpha(color, .3f)));
                Gizmos.billboardText(value, at, TextGizmo.Style.forColorAndCentered(color));
            }
            for (Death death : deaths) renderDeath(death, time);
        }
    }

    private static void renderHit(Hit hit, long time) {
        double seconds = (time - hit.time) / 1000.0;
        float progress = Math.clamp((float)(seconds / .85), 0f, 1f);
        int color = VisualWorld.alpha(VisualModules.tint(OPTIONS.hitColor.value()), 1 - progress);
        if (OPTIONS.hitWorld.on()) {
            Vec3 at = hit.origin.add(0, hit.height * .64, 0);
            double size = .13 + .15 * progress;
            for (int x : new int[]{-1, 1}) for (int y : new int[]{-1, 1})
                Gizmos.line(at.add(x * .05, y * .05, 0), at.add(x * size, y * size, 0), color, 2f);
        }
        if (OPTIONS.hitTorus.on()) {
            float radius = hit.width + progress * 1.4f;
            for (int i = 0; i < 3; i++)
                Gizmos.circle(hit.origin.add(0, hit.height * .5 + i * .035, 0), radius + i * .04f, GizmoStyle.stroke(color, 2));
        }
        if (OPTIONS.hitHologram.on()) silhouette(hit.origin, hit.height, hit.yaw, color);
        if (OPTIONS.hitComic.on()) {
            String[] words = {"POW!", "BAM!", "WHAM!", "BONK!"};
            Gizmos.billboardText(words[Math.floorMod(hit.id, words.length)], hit.origin.add(.22 * progress, hit.height + progress, 0),
                    TextGizmo.Style.forColorAndCentered(VisualWorld.alpha(0xffffcc55, 1 - progress)));
        }
        if (OPTIONS.hitParticles.on()) shards(hit.origin.add(0, hit.height * .55, 0), hit.id, seconds, 14, color, false);
    }

    private static void renderDeath(Death death, long time) {
        float t = (time - death.time) / (float)OPTIONS.killLife.number();
        if (t >= 1) return;
        int color = VisualWorld.alpha(VisualModules.tint(OPTIONS.killColor.value()), 1 - t);
        Vec3 at = death.origin;
        switch (OPTIONS.killMode.value()) {
            case "Shattered Glass" -> shards(at.add(0, death.height * .65, 0), death.id, (time - death.time) / 1000.0, 32, color, true);
            case "Dissolving Silhouette" -> {
                if (t < .45f) silhouette(at.add(0, .35 * t, 0), death.height, death.yaw, color);
                for (int i = 0; i < 28; i++) {
                    double a = t * 7 + i * 2.4 + death.id;
                    Gizmos.point(at.add(Math.sin(a) * (.28 + t * .6), i / 28.0 * death.height + 2.2 * t, Math.cos(a) * (.28 + t * .6)), color, 3f);
                }
            }
            case "Holy" -> {
                Vec3 lift = at.add(0, t * 4, 0);
                silhouette(lift, death.height, death.yaw, color);
                Gizmos.circle(lift.add(0, death.height + .14, 0), .3f, GizmoStyle.stroke(color, 2));
                Gizmos.line(at, lift.add(0, death.height + .75, 0), VisualWorld.alpha(color, .45f), 3f);
                for (int side : new int[]{-1, 1})
                    Gizmos.line(lift.add(0, death.height * .72, 0), lift.add(side * .75, death.height + .16, 0), color, 2f);
            }
            case "Helicopter" -> {
                Vec3 lift = at.add(t * 1.4, t * 7, 0), craft = lift.add(0, 2.7 + death.height, 0);
                silhouette(lift, death.height, death.yaw, color);
                Gizmos.line(lift.add(0, death.height, 0), craft, color, 2);
                Gizmos.cuboid(new AABB(craft.add(-.45, -.25, -.6), craft.add(.45, .26, .6)),
                        GizmoStyle.strokeAndFill(color, 2, VisualWorld.alpha(color, .26f)));
                Gizmos.line(craft, craft.add(0, .08, 1.4), color, 3f);
                double rotor = time * .021;
                for (int i = 0; i < 2; i++) {
                    Vec3 offset = new Vec3(Math.sin(rotor + i * Math.PI / 2), 0, Math.cos(rotor + i * Math.PI / 2));
                    Gizmos.line(craft.add(0, .31, 0).subtract(offset), craft.add(0, .31, 0).add(offset), color, 3);
                }
            }
            default -> {
                for (int i = 0; i < 3; i++) {
                    float scale = Math.max(.02f, t * 5 - i * .36f);
                    Gizmos.circle(at.add(0, .08 + .18 * i, 0), scale, GizmoStyle.stroke(color, 3f - .5f * i));
                }
            }
        }
    }

    private static void silhouette(Vec3 origin, float height, float yaw, int color) {
        double a = Math.toRadians(yaw);
        Vec3 side = new Vec3(Math.cos(a), 0, Math.sin(a));
        Vec3 shoulders = origin.add(0, height * .77, 0), hip = origin.add(0, height * .44, 0);
        Vec3 head = origin.add(0, height * .9, 0);
        Gizmos.cuboid(new AABB(head.add(-.11, -.11, -.11), head.add(.11, .13, .11)), GizmoStyle.stroke(color, 2));
        Gizmos.line(shoulders, hip, color, 2);
        for (int i : new int[]{-1, 1}) {
            Vec3 start = shoulders.add(side.scale(.25 * i));
            Gizmos.line(shoulders, start, color, 2);
            Gizmos.line(start, start.add(side.scale(.08 * i)).add(0, -height * .38, 0), color, 2);
            Gizmos.line(hip, origin.add(side.scale(.12 * i)), color, 2);
        }
    }

    private static void shards(Vec3 at, int seed, double seconds, int n, int color, boolean glass) {
        for (int i = 0; i < n; i++) {
            double theta = seed + i * 2.39996, speed = .65 + Math.floorMod(seed * 37 + i * 17, 100) / 45.0;
            double t = Math.min(1.7, seconds), y = t * (1.8 + (i % 7) * .32) - t * t * 2.9;
            Vec3 p = at.add(Math.sin(theta) * speed * t, y, Math.cos(theta) * speed * t);
            if (glass) Gizmos.line(p, p.add(.07 * Math.cos(theta), .095, .07 * Math.sin(theta)), color, 2f);
            else Gizmos.point(p, color, 4f);
        }
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }
    private record Observation(float health, int hurt, boolean alive) { }
    private record Hit(int id, Vec3 origin, float width, float height, float yaw, long time) { }
    private record Damage(Vec3 origin, double damage, long time) { }
    private record Death(Vec3 origin, float width, float height, float yaw, int id, long time) { }
}
