package dev.vibe.fabric.render;

import dev.vibe.fabric.module.AnimationSettings;
import dev.vibe.fabric.module.Modules;
import org.junit.Test;
import static org.junit.Assert.*;

public class KnifeMotionTest {
    @Test public void onlySwordsOfferTheKnifeAndVanillaStaysDefault() {
        var settings = new AnimationSettings();
        settings.itemStyles.forEach((type, mode) -> {
            assertEquals(type, "Vanilla", mode.getValue());
            assertEquals(type, type.equals("Swords"), mode.getModes().contains("CounterStrike"));
        });
        assertFalse(settings.knife.isVisible());
        settings.itemStyles.get("Swords").setValue("CounterStrike");
        assertTrue(settings.knife.isVisible());
        assertTrue(settings.butterflyInspect.isVisible());
        settings.knife.setValue("Karambit");
        assertFalse(settings.butterflyInspect.isVisible());
        assertFalse(settings.blockingStyle.getModes().contains("CounterStrike"));
    }

    @Test public void inspectIsABindableToggleThatStaysOutOfTheModuleList() {
        var modules = new Modules();
        var inspect = modules.visuals.knifeInspect;
        assertTrue(modules.all.contains(inspect));
        assertNotNull(inspect.enabled());
        assertFalse(inspect.active());
        assertFalse(modules.arrayVisible(inspect));
    }

    @Test public void everyKnifeHasAModelAndSmoothClipsThatEndInItsGrip() {
        assertEquals(KnifeType.values().length, new AnimationSettings().knife.getModes().size());
        for (var type : KnifeType.values()) {
            assertEquals(type, KnifeType.of(new AnimationSettings().knife.getModes().get(type.ordinal())));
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
        var settings = new AnimationSettings();
        assertEquals("Vanilla", settings.knifeSkin.getValue());
        assertEquals(java.util.List.of("Vanilla"), settings.knifeSkin.getModes());
        settings.offerSkins(java.util.Arrays.stream(KnifeSkin.values()).map(Enum::name).toList());
        assertEquals(KnifeSkin.values().length, settings.knifeSkin.getModes().size());
        var seen = new java.util.HashSet<Integer>();
        for (var skin : KnifeSkin.values()) {
            assertEquals(skin, KnifeSkin.of(settings.knifeSkin.getModes().get(skin.ordinal())));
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
