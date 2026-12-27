package dev.vibe.fabric.screen;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static org.junit.Assert.*;

import dev.vibe.game.slots.BookOfVibeSlots;
import dev.vibe.fabric.module.AnimationSettings;
import dev.vibe.fabric.render.GunType;
import dev.vibe.fabric.render.KnifeSkin;
import dev.vibe.fabric.render.KnifeType;
import dev.vibe.game.slots.WeaponCase;
import dev.vibe.game.slots.SlotConfig;
import dev.vibe.game.slots.SlotEconomy;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.EnumSet;
import org.junit.Test;

public class CasinoTest {
    @Test public void fullReelsPayTheBestTierAndScatterIsSeparate() {
        for (var symbol : BookOfVibeSlots.Symbol.values()) {
            if (symbol == BookOfVibeSlots.Symbol.RIFT) continue;
            assertTrue(symbol.payout(4)>0);
            assertEquals(symbol.payout(4),symbol.payout(5));
        }
        var machine=new BookOfVibeSlots();
        var sun=machine.spin(10,new SecureRandom() {
            @Override public int nextInt(int bound) { return 0; }
        });
        assertEquals(5,sun.getWinningLines());
        assertEquals(100,sun.getPayout());
        var rifts=machine.spin(10,new SecureRandom() {
            @Override public int nextInt(int bound) { return bound-1; }
        });
        assertEquals(0,rifts.getWinningLines());
        assertEquals(100,rifts.getPayout());
        assertTrue(rifts.resultLabel().contains("Rift scatter"));
        assertTrue(BookOfVibeSlots.expectedReturn()<SlotConfig.MAX_PLAYER_RETURN);
    }

    @Test public void reelsStopInOrderAndLandExactlyOnTheSavedWindow() {
        for (int reel=0;reel<5;reel++) {
            assertEquals(CasinoMotion.distance(reel),CasinoMotion.remaining(reel,0),0);
            int end=CasinoMotion.stop(reel);
            if (reel>0) assertTrue(end>CasinoMotion.stop(reel-1));
            for (int ms=1;ms<=end;ms++) {
                double position=CasinoMotion.remaining(reel,ms);
                assertTrue(Math.abs(position-CasinoMotion.remaining(reel,ms-1))<.04);
                assertTrue(position>=-.1 && position<=CasinoMotion.distance(reel));
            }
            assertEquals(0,CasinoMotion.remaining(reel,end),0);
            assertEquals(0,CasinoMotion.remaining(reel,Long.MAX_VALUE),0);
        }
    }

    @Test public void weaponCasesUnlockOneWeaponAtATime() throws Exception {
        var skins=WeaponCase.skins();
        assertEquals(KnifeSkin.values().length-1,skins.size());
        assertEquals(skins.size(),EnumSet.copyOf(skins).size());
        assertTrue(WeaponCase.expectedReturn()<SlotConfig.MAX_PLAYER_RETURN);
        assertEquals(13*skins.size(),new java.util.HashSet<>(WeaponCase.everything()).size());
        var save=Files.createTempDirectory("vibe-knives").resolve("wallet.dat");
        var wallet=SlotEconomy.load(save);
        assertTrue(wallet.confirmAdultAge(30));
        var first=new SecureRandom() { @Override public int nextInt(int bound) { return 0; } };
        var won=WeaponCase.KNIVES.open(wallet.getSkins(),first);
        assertEquals(KnifeSkin.RUST,won.item().skin());
        assertEquals(KnifeType.BUTTERFLY,won.item().weapon());
        assertEquals(0,won.payout());
        var round=wallet.beginRound("Knife Case",WeaponCase.PRICE,won.label(),won.payout(),won.prize(),1);
        assertTrue(wallet.getSkins().isEmpty());
        // A crash between paying and the reveal must still hand over the skin.
        wallet=SlotEconomy.load(save);
        assertEquals("BUTTERFLY:RUST",wallet.getPendingRound().getPrize());
        assertNotNull(wallet.completeRound(round.getId(),2));
        wallet=SlotEconomy.load(save);
        assertEquals(java.util.Set.of("BUTTERFLY:RUST"),wallet.getSkins());
        assertEquals(900,wallet.getBalance());
        var again=WeaponCase.KNIVES.open(wallet.getSkins(),first);
        assertNull(again.prize());
        assertTrue(again.payout()>0 && again.payout()<WeaponCase.PRICE);
        var gun=WeaponCase.GUNS.open(wallet.getSkins(),first);
        assertEquals("HEAVY_PISTOL:RUST",gun.prize());
        var settings=new AnimationSettings();
        settings.offerSkins(wallet.getSkins());
        assertEquals(java.util.List.of("Vanilla","Rust"),settings.skinSetting(KnifeType.BUTTERFLY).getModes());
        assertEquals(java.util.List.of("Vanilla"),settings.skinSetting(KnifeType.KARAMBIT).getModes());
        assertEquals(java.util.List.of("Vanilla"),settings.skinSetting(GunType.HEAVY_PISTOL).getModes());
    }

    @Test public void skinsWonForAllKnivesStayOnAllKnives() throws Exception {
        var save=Files.createTempDirectory("vibe-old-knives").resolve("wallet.dat");
        var wallet=SlotEconomy.load(save);
        assertTrue(wallet.confirmAdultAge(30));
        var round=wallet.beginRound("Knife Case",100,"Knife Case: Common Rust",0,"RUST",1);
        wallet=SlotEconomy.load(save);
        assertNotNull(wallet.completeRound(round.getId(),2));
        assertEquals(KnifeType.values().length,wallet.getSkins().size());
        assertTrue(wallet.getSkins().contains("TALON:RUST"));
        assertEquals(wallet.getSkins(),SlotEconomy.load(save).getSkins());
        assertEquals(KnifeType.values().length,dev.vibe.fabric.render.Weapon.expand("MAGMA").size());
        assertEquals(java.util.List.of("RIFLE:MAGMA"),dev.vibe.fabric.render.Weapon.expand("RIFLE:MAGMA"));
    }

    @Test public void caseStripOnlyMovesForwardAndStopsInsideTheWinner() {
        for (double rest : new double[]{-.44,0,.44}) {
            double last=CasinoMotion.strip(0,rest);
            for (int ms=1;ms<=CasinoMotion.STRIP_MS;ms++) {
                double at=CasinoMotion.strip(ms,rest);
                assertTrue(at>=last);
                last=at;
            }
            assertEquals(CasinoMotion.STRIP_STOP,Math.round(last));
            assertEquals(last,CasinoMotion.strip(Long.MAX_VALUE,rest),0);
        }
    }

    @Test public void rouletteBallAlwaysFinishesInCommittedPocket() {
        for (int number=0;number<=36;number++) {
            double finalPosition=CasinoMotion.ball(number,CasinoMotion.ROULETTE_MS);
            assertEquals(number,CasinoMotion.pocket((int)finalPosition));
            assertEquals(finalPosition,CasinoMotion.ball(number,5000),0);
        }
    }

    @Test public void allSixGamesHaveStationsAndEntrancePicksMatchTheCamera() {
        var games=EnumSet.noneOf(CasinoFloor.Game.class);
        for (var s : CasinoFloor.STATIONS) assertTrue(games.add(s.game()));
        assertEquals(EnumSet.allOf(CasinoFloor.Game.class),games);
        var floor=new CasinoFloor();
        assertNull(floor.pick(680,450,1360,900));
        var cabinet=floor.pick(180,437,1360,900);
        assertEquals(CasinoFloor.Game.BOOK_OF_VIBE,cabinet.station().game());
        assertFalse(cabinet.dealer());
        assertTrue(floor.pick(435,441,1360,900).dealer());
        assertEquals(CasinoFloor.Game.BLACKJACK,floor.pick(1100,480,1360,900).station().game());
        floor.turn((float)Math.PI,0);
        assertNull(floor.pick(435,441,1360,900));
    }

    @Test public void walkingRespectsWallsFurnitureAndKeyRelease() {
        var floor=new CasinoFloor();
        floor.press(KEY_W);
        for (int i=0;i<200;i++) floor.advance(.05f);
        float z=floor.camera(1.6f).z();
        assertTrue(z>=-9.35 && z<-9);
        floor.stop();
        floor.advance(.05f);
        assertEquals(z,floor.camera(1.6f).z(),0);
        floor=new CasinoFloor();
        floor.press(KEY_A);
        for (int i=0;i<17;i++) floor.advance(.05f);
        floor.release(KEY_A);
        floor.press(KEY_W);
        for (int i=0;i<100;i++) floor.advance(.05f);
        assertTrue(floor.camera(1.6f).z()>4);
        assertTrue(floor.camera(1.6f).z()<6);
    }
}
