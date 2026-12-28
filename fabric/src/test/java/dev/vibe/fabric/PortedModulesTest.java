package dev.vibe.fabric;

import dev.vibe.fabric.module.CombatSupport;
import dev.vibe.fabric.module.BedDefenseLayout;
import dev.vibe.fabric.module.BedDefenseLayout.Material;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.rotation.MoveFix;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class PortedModulesTest {
    @Test public void bedDefensePresetsAndEditorRoundTrip() {
        var bed = new Modules().world.bed;
        assertEquals(10, BedDefenseLayout.PRESETS.size());
        for (String preset : BedDefenseLayout.PRESETS) {
            var cells = bed.readLayout(preset);
            assertFalse(preset, cells.isEmpty());
            assertEquals(preset, cells, BedDefenseLayout.decode(BedDefenseLayout.encode(cells)));
        }
        var layout = new java.util.LinkedHashMap<BlockPos, Material>();
        BedDefenseLayout.edit(layout, new BlockPos(1, 0, 0), Material.GLASS, true, true);
        assertEquals(4, layout.size());
        bed.applyLayout("Custom", layout);
        assertEquals(layout, bed.readLayout(bed.activePreset()));
        assertTrue(bed.savePreset("Glass", layout));
        assertEquals(layout, bed.readSavedPreset("Glass"));
        assertTrue(bed.readLayout("Butterfly").containsValue(Material.ENDSTONE));
        assertTrue(bed.readLayout("Butterfly").containsValue(Material.GLASS));
    }

    @Test public void customBedLayoutsSurviveNamedProfile() throws Exception {
        var store = new ClientSettings(temporary.getRoot().toPath(), new dev.vibe.fabric.screen.HudLayout());
        var modules = new Modules();
        var bed = modules.world.bed;
        var cells = bed.readLayout("Butterfly");
        bed.applyLayout("Custom", cells);
        bed.savePreset("Second", bed.readLayout("ThirtyVirus"));
        store.saveProfile(modules, "Defense");
        var restored = new Modules();
        assertTrue(store.loadProfile(restored, "Defense"));
        var result = restored.world.bed;
        assertEquals("Custom", result.activePreset());
        assertEquals(cells, result.readLayout("Custom"));
        assertEquals(bed.readLayout("ThirtyVirus"), result.readSavedPreset("Second"));
    }

    @Test public void shieldAndCooldownSettings() {
        var modules = new Modules();
        var clicker = modules.combat.leftClicker;
        clicker.breakBlocks.set("On");
        clicker.breakBlocksWhitelist.set("On");
        assertTrue(clicker.blockBreakItems.visible());
        clicker.mode.set("Cooldown");
        assertFalse(clicker.breakBlocks.visible());
        assertFalse(clicker.breakBlocksDelay.visible());
        assertFalse(clicker.breakBlocksWhitelist.visible());
        assertFalse(clicker.blockBreakItems.visible());
        assertTrue(clicker.triggerMode.visible());
        assertFalse(modules.targets.shield.on());
        var breaker = modules.combat.shieldBreaker.module;
        assertFalse(breaker.active());
        assertEquals(5, breaker.options().stream().filter(Modules.Option::ranged).count());
        assertEquals("Basic", modules.combat.shieldBreaker.switching.mode.getValue());
    }

    @Test public void legacyMemeSettingsAndItemSignatures() {
        var modules = new Modules();
        assertEquals(47, dev.vibe.fabric.module.MurderWeapons.defaults().size());
        assertEquals("lapis_lazuli", dev.vibe.fabric.module.MurderWeapons.normalize("minecraft:dye@4"));
        assertTrue(modules.hypixel.getModes().isSelected("Murder Mystery"));
        assertFalse(modules.hypixel.getModes().isSelected("PitBot"));
        assertTrue(modules.rewoundPit.onlyInPit.isEnabled());
        var stats = dev.vibe.fabric.pit.PitStatus.parse(java.util.List.of("Level: 115","Gold: 3,455","Prestige: IV"), true);
        assertTrue(stats.active);
        assertEquals(4,stats.prestige);
        assertEquals(3455,stats.gold,.01);
        assertFalse(dev.vibe.fabric.pit.PitStatus.parse(java.util.List.of("Level: 115","Gold: 3,455"), false).active);
    }

    @Test public void armorSwitchIsIndependentOfShaderChannels() {
        assertEquals(0xff95e800, dev.vibe.fabric.render.ShaderEsp.armorMask(0xff95e700));
        assertEquals(0xff85e700, dev.vibe.fabric.render.ShaderEsp.armorMask(0xff85e700));
        assertEquals(0xffff0000, dev.vibe.fabric.render.ShaderEsp.armorMask(0xffff0000));
    }
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void allRegisteredModulesHaveUniqueKeysAndExpectedCategoryParity() {
        var modules = new Modules();
        Set<String> keys = new HashSet<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Module module : modules.all) {
            assertTrue("Duplicate module key: " + module.key(), keys.add(module.key()));
            assertTrue("Unknown category: " + module.category(), Modules.CATEGORIES.contains(module.category()));
            counts.merge(module.category(), 1, Integer::sum);
        }
        assertEquals(Integer.valueOf(23), counts.get("Combat"));
        assertEquals(Integer.valueOf(44), counts.get("Visual"));
        assertEquals(Integer.valueOf(24), counts.get("Movement"));
        assertEquals(Integer.valueOf(18), counts.get("World"));
        assertEquals(Integer.valueOf(14), counts.get("Meme"));
        assertEquals(Integer.valueOf(28), counts.get("Client"));
        assertEquals(Integer.valueOf(9), counts.get("SMP"));
        assertEquals(Integer.valueOf(6), counts.get("Crystal PVP"));
        assertEquals(166, modules.all.size());
        assertEquals("Crystal PVP", modules.combat.autoTotem.module.category());
        assertEquals("Crystal PVP", modules.combat.crystalAura.module.category());
        assertEquals("SMP", modules.visuals.blocks.category());
        assertEquals("SMP", modules.baseFinder.module.category());
        assertEquals("SMP", modules.bambooPlanter.module.category());
        assertEquals("SMP", modules.autoFarm.module.category());
        assertEquals("Crystal PVP", modules.combat.anchorAura.module.category());
        assertEquals("Crystal PVP", modules.combat.surround.module.category());
        assertEquals("Crystal PVP", modules.combat.surroundBreaker.module.category());
        assertEquals("Crystal PVP", modules.combat.holeEsp.module.category());
        assertEquals("SMP", modules.autoBreeder.module.category());
        assertEquals("SMP", modules.animalHarvester.module.category());
        assertEquals("Visual", modules.visuals.totems.module.category());
        assertEquals("SMP", modules.areaMiner.module.category());
        assertEquals("SMP", modules.autoSeller.module.category());
        assertEquals("Movement", modules.movement.elytraSwap.module.category());
        assertTrue(keys.contains(modules.combat.autoTotem.module.key()));
        assertTrue(modules.combat.autoTotem.switching.silent());
        assertTrue(keys.contains(modules.combat.crystalAura.module.key()));
        assertTrue(keys.contains(modules.visuals.fastSneak.key()));
        assertTrue(modules.visuals.fastSneak.options().isEmpty());
    }

    @Test public void ambienceEffectsRetainIndependentLegacyControls() {
        var store = new ClientSettings(temporary.getRoot().toPath(), new dev.vibe.fabric.screen.HudLayout());
        var modules = new Modules();
        var sky = modules.visuals.atmosphere;
        assertTrue(sky.effects.multi());
        assertEquals(java.util.List.of("Time", "Weather", "Fog", "Fireflies", "Custom Moon", "Custom Sun",
                "Shooting Stars", "Polar Lights", "Shine"), sky.effects.choices());
        assertFalse(sky.fog.strength.isVisible());
        assertFalse(sky.moon.softness.isVisible());
        sky.effects.toggle("Fog");
        sky.effects.toggle("Custom Moon");
        assertTrue(sky.fog.strength.isVisible());
        assertTrue(sky.moon.softness.isVisible());
        assertFalse(sky.sun.softness.isVisible());
        sky.options().stream().filter(o -> o.label().equals("Blur Method")).findFirst().orElseThrow().set("Gaussian");
        sky.options().stream().filter(o -> o.label().equals("Moon Glow")).findFirst().orElseThrow().set("1.45");
        store.save(modules);
        var restored = new Modules();
        store.load(restored);
        var restoredSky = restored.visuals.atmosphere;
        assertTrue(restoredSky.has("Time") && restoredSky.has("Fog") && restoredSky.has("Custom Moon"));
        assertTrue(restoredSky.fog.method.is("Gaussian"));
        assertEquals(1.45, restoredSky.moon.glow.getDouble(), .0001);
    }

    @Test public void portedModulesPersistThroughClientSettings() {
        var directory = temporary.getRoot().toPath();
        var store = new ClientSettings(directory, new dev.vibe.fabric.screen.HudLayout());
        var modules = new Modules();
        modules.movement.speed.module.enabled().set("On");
        modules.movement.speed.mode.set("Rewound");
        modules.combat.killAura.module.enabled().set("On");
        modules.combat.killAura.targetMode.set("Distance");
        modules.world.scaffoldAndBlockIn.scaffold.enabled().set("On");
        modules.client.flagDetector.enabled().set("On");
        modules.client.flagTicks.set("45");
        modules.client.disablerMode.set("Rewound," + dev.vibe.fabric.module.Disabler.CUBECRAFT + "," + dev.vibe.fabric.module.Disabler.CUBECRAFT_GUI);
        modules.movement.fly.mode.set("Creative");
        modules.movement.fly.creativeSpeed.set("0.23");
        modules.targets.antiBot.set("No Movement,Smaller Player Size,Invalid Health");
        store.save(modules);

        var restored = new Modules();
        store.load(restored);
        assertTrue(restored.movement.speed.module.active());
        assertEquals("Rewound", restored.movement.speed.mode.value());
        assertTrue(restored.combat.killAura.module.active());
        assertEquals("Distance", restored.combat.killAura.targetMode.value());
        assertTrue(restored.world.scaffoldAndBlockIn.scaffold.active());
        assertTrue(restored.client.flagDetector.active());
        assertEquals(45, restored.client.flagTicks.number());
        assertTrue(restored.client.disablerMode.multi());
        assertEquals(modules.client.disablerMode.value(), restored.client.disablerMode.value());
        assertEquals("Creative", restored.movement.fly.mode.value());
        assertEquals(.23, restored.movement.fly.creativeSpeed.decimal(), 0);
        assertEquals(modules.targets.antiBot.value(), restored.targets.antiBot.value());
    }

    @Test public void killAuraTurnsOffTheAuraOfAnExtension() {
        var modules = new Modules();
        modules.combat.killAura.module.enabled().set("On");
        assertTrue(modules.combat.killAura.module.active());
        var other = new dev.vibe.fabric.extension.AuraProvider() {
            boolean on;
            @Override public boolean active() { return on; }
            @Override public net.minecraft.world.entity.LivingEntity target() { return null; }
            @Override public void disable() { on = false; }
        };
        modules.combat.auras.add(other);
        modules.combat.oneAura();
        other.on = true;
        modules.combat.oneAura();
        assertFalse(modules.combat.killAura.module.active());
        assertTrue(modules.combat.auraActive());
        modules.combat.killAura.module.enabled().set("On");
        modules.combat.oneAura();
        assertFalse(other.on);
        assertTrue(modules.combat.killAura.module.active());
    }

    @Test public void targetsAreaHandlesBoundsAndInversion() {
        var modules = new Modules();
        var targets = modules.targets;
        targets.targetArea.set("On");
        targets.setCorner(1, new BlockPos(10, 60, -5));
        targets.setCorner(2, new BlockPos(0, 70, 5));
        assertTrue(targets.inTargetArea(5.0, 65.0, 0.0));
        assertFalse(targets.inTargetArea(15.0, 65.0, 0.0));
        targets.invertArea.set("On");
        assertFalse(targets.inTargetArea(5.0, 65.0, 0.0));
        assertTrue(targets.inTargetArea(15.0, 65.0, 0.0));
    }

    @Test public void noFallGroundSpoofModesFollowLegacyContract() {
        var modules = new Modules();
        var noFall = modules.movement.noFall;
        noFall.module.enabled().set("On");
        noFall.mode.set("No Ground");
        assertFalse(noFall.spoofGround(true));
        noFall.mode.set("Always On Ground");
        assertTrue(noFall.spoofGround(false));
        noFall.module.enabled().set("Off");
        assertTrue(noFall.spoofGround(true));
        assertTrue(noFall.packetOnGround(null, true));
    }

    @Test public void moveFixForcedMovementTracksOwnershipAndClears() {
        MoveFix.clearForcedMovement("targetstrafe");
        assertFalse(MoveFix.hasForcedMovement());
        MoveFix.setForcedMovement("targetstrafe", 1.0f, 0.5f, true);
        assertTrue(MoveFix.hasForcedMovement());
        assertTrue(MoveFix.ownsForcedMovement("targetstrafe"));
        assertFalse(MoveFix.ownsForcedMovement("other"));
        assertTrue(MoveFix.forcedJump());
        assertEquals(0.5f, MoveFix.forcedVector().x, 0.0001f);
        assertEquals(1.0f, MoveFix.forcedVector().y, 0.0001f);
        MoveFix.clearForcedMovement("targetstrafe");
        assertFalse(MoveFix.hasForcedMovement());
    }

    @Test public void combatSupportComputesBoxDistanceAndRotations() {
        AABB box = new AABB(2, 0, 2, 3, 2, 3);
        assertEquals(0.0, CombatSupport.distanceToBoxFrom(new Vec3(2.5, 1.0, 2.5), box), 1e-6);
        assertEquals(2.0, CombatSupport.distanceToBoxFrom(new Vec3(0, 1.0, 2.5), box), 1e-6);
        float[] rot = CombatSupport.rotationsTo(new Vec3(0, 0, 0), new Vec3(0, 0, 5));
        assertEquals(0.0f, rot[0], 0.01f);
        assertEquals(0.0f, rot[1], 0.01f);
    }
}
