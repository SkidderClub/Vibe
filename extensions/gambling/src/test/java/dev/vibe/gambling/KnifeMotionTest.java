package dev.vibe.gambling;

import dev.vibe.fabric.module.Modules;
import org.junit.Test;
import static org.junit.Assert.*;

public class KnifeMotionTest {
    /** Stands in for CustomModelRenderer. */
    private static final class Module implements dev.vibe.fabric.extension.WeaponCollection.Host {
        boolean selected, active;
        @Override public boolean selected() { return selected; }
        @Override public boolean active() { return active; }
        @Override public void show() { selected = active = true; }
    }

    @Test public void settingsFollowTheModuleThatShowsThem() {
        var settings = settings();
        var module = new Module();
        assertFalse(settings.connected());
        assertSame(settings.options, settings.connect(module));
        assertTrue(settings.options.stream().noneMatch(Modules.Option::visible));
        module.selected = true;
        assertTrue(settings.knife.isVisible());
        assertTrue(settings.butterflyInspect.isVisible());
        assertTrue(settings.inspect.visible());
        assertTrue(settings.inventory.visible());
        assertTrue(settings.skinSetting(KnifeType.BUTTERFLY).isVisible());
        assertFalse(settings.skinSetting(KnifeType.KARAMBIT).isVisible());
        assertEquals("Vanilla", settings.gun.getValue());
        assertEquals("None", settings.gloves.getValue());
        settings.gun.setValue("Rifle");
        assertTrue(settings.skinSetting(GunType.RIFLE).isVisible());
        assertFalse(settings.skinSetting(GunType.SNIPER).isVisible());
        settings.knife.setValue("Karambit");
        assertFalse(settings.butterflyInspect.isVisible());
        settings.knife.setValue("Vanilla");
        settings.gun.setValue("Vanilla");
        assertFalse(settings.inspect.visible());
    }

    @Test public void lockedWeaponsAndGlovesAppearWithTheirFirstFinish() {
        var settings = settings();
        var module = new Module();
        settings.connect(module);
        assertFalse(settings.gun.getModes().contains("Vandal"));
        assertEquals(java.util.List.of("None"), settings.gloves.getModes());
        settings.offerSkins(java.util.List.of("VANDAL:REAVER", "SPORT:NEBULA"));
        assertTrue(settings.gun.getModes().contains("Vandal"));
        assertFalse(settings.gun.getModes().contains("Phantom"));
        assertEquals(java.util.List.of("None", "Sport Gloves"), settings.gloves.getModes());
        assertEquals(java.util.List.of("Vanilla", "Reaver"), settings.skinSetting(GunType.VANDAL).getModes());
        var item = new dev.vibe.game.slots.WeaponCase.Item(GloveType.SPORT, KnifeSkin.NEBULA);
        assertNull(settings.equipped(Weapon.Kind.GLOVES));
        settings.equip(item);
        assertTrue(module.active);
        assertTrue(settings.equipped(item));
        assertEquals(item, settings.equipped(Weapon.Kind.GLOVES));
        settings.remove(Weapon.Kind.GLOVES);
        assertEquals("None", settings.gloves.getValue());
    }

    @Test public void inspectIsAnActionWithItsOwnKey() {
        var option = settings().options.stream().filter(Modules.Option::action).findFirst().orElseThrow();
        assertEquals("Inspect Key", option.label());
        assertEquals(com.mojang.blaze3d.platform.InputConstants.KEY_V, option.initialKey().getValue());
    }

    private static WeaponSettings settings() {
        return new WeaponSettings();
    }

    @Test public void everyGunHasAModelAndSmoothClipsThatEndInItsGrip() {
        assertEquals(java.util.List.of("Vanilla", "Heavy Pistol", "SMG", "Rifle", "Bullpup Rifle", "Shotgun", "Sniper Rifle"), settings().gun.getModes());
        for (var type : GunType.values()) {
            assertEquals(type, GunType.of(type.label()));
            assertTrue(type.name(), type.model().body().size() > 200);
            var set = GunMotion.of(type);
            for (var clip : new KnifeMotion.Clip[]{set.draw(), set.fire(), set.inspect()}) {
                assertArrayEquals(type.name(), set.ready(), clip.at(clip.length()), .001f);
                if (clip != set.draw()) assertArrayEquals(type.name(), set.ready(), clip.at(0), .001f);
                float[] last = clip.at(0);
                for (float time = .1f; time <= clip.length(); time += .1f) {
                    float[] pose = clip.at(time);
                    for (int i = KnifeMotion.TURN; i <= KnifeMotion.ROLL; i++) assertTrue(type + " turn at " + time, Math.abs(pose[i] - last[i]) < 5);
                    for (int i = 0; i < 3; i++) assertTrue(type + " position at " + time, Math.abs(pose[i] - last[i]) < .03f);
                    assertTrue(pose[GunMotion.SLIDE] >= 0 && pose[GunMotion.SLIDE] <= 1);
                    assertTrue(pose[GunMotion.DROP] >= 0 && pose[GunMotion.DROP] <= 1);
                    last = pose;
                }
            }
            // The muzzle stays below the crosshair at rest and while aiming.
            for (float aim : new float[]{0, 1}) {
                var pose = new com.mojang.blaze3d.vertex.PoseStack();
                GunView.hold(pose, 1, GunView.aimed(type, set.ready(), aim), type);
                var muzzle = pose.last().pose().transformPosition(type.muzzle[0], type.muzzle[1] + 2, 0, new org.joml.Vector3f());
                assertTrue(type + " points forward", muzzle.z < -.6f);
                assertTrue(type + " covers the crosshair", muzzle.y < 0 && muzzle.x > 0);
            }
            boolean left = false, right = false;
            for (float time = 0; time < set.inspect().length(); time += .5f) {
                float turn = set.inspect().at(time)[KnifeMotion.TURN];
                left |= turn > -35;
                right |= turn < -145;
            }
            assertTrue(type.name(), left && right);
        }
    }

    @Test public void everyWeaponHasAPicture() {
        for (var weapon : Weapon.all()) {
            int[] plain = WeaponImage.of(weapon, KnifeSkin.VANILLA, 84, 42), painted = WeaponImage.of(weapon, KnifeSkin.KOI, 84, 42);
            assertTrue(weapon.label(), java.util.Arrays.stream(plain).filter(pixel -> pixel >>> 24 > 128).count() > 250);
            assertFalse(weapon.label(), java.util.Arrays.equals(plain, painted));
            for (int y = 0; y < 42; y++) assertEquals(weapon.label() + " is cut off", 0, plain[y * 84] >>> 24 | plain[y * 84 + 83] >>> 24);
        }
    }

    @Test public void everyKnifeHasAModelAndSmoothClipsThatEndInItsGrip() {
        assertEquals(java.util.List.of("Vanilla", "Butterfly", "Karambit", "M9 Bayonet", "Flip Knife", "Huntsman", "Talon", "Skeleton"), settings().knife.getModes());
        for (var type : KnifeType.values()) {
            assertEquals(type, KnifeType.of(type.label()));
            assertTrue(type.name(), type.model().body().size() > 200);
            var set = KnifeMotion.of(type);
            check(type, set, set.draw(), false);
            check(type, set, set.slash(), true);
            check(type, set, set.backhand(), false);
            assertTrue(set.inspects().length > 0);
            for (var clip : set.inspects()) check(type, set, clip, true);
        }
    }

    private static void check(KnifeType type, KnifeMotion.Set set, KnifeMotion.Clip clip, boolean fromReady) {
        if (fromReady) assertGrip(type, set.ready(), clip.at(0));
        assertGrip(type, set.ready(), clip.at(clip.length()));
        float[] last = clip.at(0);
        for (float time = .1f; time <= clip.length(); time += .1f) {
            float[] pose = clip.at(time);
            // No jumps, not even in the fastest spin.
            assertTrue(type + " tilt at " + time, Math.abs(pose[KnifeMotion.TILT] - last[KnifeMotion.TILT]) < 14);
            assertTrue(type + " position at " + time, Math.abs(pose[KnifeMotion.X] - last[KnifeMotion.X]) < .05f);
            // The blade folds one way only, and the second handle only ever folds away from the blade.
            float blade = pose[KnifeMotion.BLADE], bite = pose[KnifeMotion.BITE];
            assertTrue(type + " blade at " + time, blade <= .001f && blade >= -180.001f);
            if (type == KnifeType.BUTTERFLY)
                assertTrue(type + " handle at " + time + ": " + (bite - blade), bite - blade <= .001f && bite - blade >= -180.001f);
            last = pose;
        }
    }

    private static void assertGrip(KnifeType type, float[] ready, float[] pose) {
        float[] near = KnifeMotion.near(pose, ready);
        for (int i = 0; i < KnifeMotion.CHANNELS; i++) assertEquals(type + " channel " + i, ready[i], near[i], .001f);
    }

    @Test public void inspectsShowBothSidesAndTheFlourishOpensAndCloses() {
        for (var type : KnifeType.values()) for (var clip : KnifeMotion.of(type).inspects()) {
            boolean back = false;
            for (float time = 0; time < clip.length(); time += .5f)
                back |= Math.cos(Math.toRadians(clip.at(time)[KnifeMotion.ROLL])) < -.9;
            assertTrue(type.name(), back);
        }
        var flourish = KnifeMotion.of(KnifeType.BUTTERFLY).inspects()[1];
        int closed = 0;
        for (float time : flourish.times) if (flourish.at(time)[KnifeMotion.BLADE] < -165) closed++;
        assertTrue(closed >= 4);
    }

    @Test public void everySkinPaintsItsOwnOpaquePattern() {
        var settings = settings();
        var karambit = settings.skinSetting(KnifeType.KARAMBIT);
        assertEquals("Vanilla", karambit.getValue());
        assertEquals(java.util.List.of("Vanilla"), karambit.getModes());
        settings.offerSkins(java.util.Arrays.stream(KnifeSkin.values()).map(KnifeType.KARAMBIT::id).toList());
        assertEquals(KnifeSkin.values().length, karambit.getModes().size());
        for (var weapon : Weapon.all()) if (weapon != KnifeType.KARAMBIT) assertEquals(1, settings.skinSetting(weapon).getModes().size());
        var seen = new java.util.HashSet<Integer>();
        for (var skin : KnifeSkin.values()) {
            assertEquals(skin, KnifeSkin.of(karambit.getModes().get(skin.ordinal())));
            if (skin == KnifeSkin.VANILLA) continue;
            int[] pixels = skin.paint();
            assertEquals(KnifeSkin.WIDTH * KnifeSkin.HEIGHT, pixels.length);
            assertTrue(java.util.Arrays.stream(pixels).allMatch(pixel -> pixel >>> 24 == 255));
            assertTrue(skin + " repeats another skin", seen.add(java.util.Arrays.hashCode(pixels)));
            assertTrue(skin + " is a single color", java.util.Arrays.stream(pixels).distinct().limit(5).count() >= 3);
        }
    }

    @Test public void takingOverAPoseNeverUnwindsSpins() {
        float[] target = KnifeMotion.of(KnifeType.KARAMBIT).ready();
        float[] spun = target.clone();
        spun[KnifeMotion.TILT] -= 1080 + 30;
        assertEquals(target[KnifeMotion.TILT] - 30, KnifeMotion.near(spun, target)[KnifeMotion.TILT], .001f);
    }
}
