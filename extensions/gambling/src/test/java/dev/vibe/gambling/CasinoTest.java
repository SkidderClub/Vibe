package dev.vibe.gambling;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static org.junit.Assert.*;

import dev.vibe.game.slots.BookOfVibeSlots;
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
        var painted=EnumSet.noneOf(KnifeSkin.class);
        int prizes=0;
        for (var box : WeaponCase.values()) {
            assertEquals(box.skins().size(),EnumSet.copyOf(box.skins()).size());
            painted.addAll(box.skins());
            prizes+=box.weapons.size()*box.skins().size();
            for (var weapon : box.weapons) assertEquals(box,WeaponCase.of(weapon));
        }
        assertEquals(EnumSet.complementOf(EnumSet.of(KnifeSkin.VANILLA)),painted);
        assertEquals(13,WeaponCase.WEAPONS.weapons.size());
        assertTrue(WeaponCase.everything().stream().allMatch(id -> id.length()<=48));
        assertTrue(WeaponCase.expectedReturn()<SlotConfig.MAX_PLAYER_RETURN);
        assertEquals(prizes,new java.util.HashSet<>(WeaponCase.everything()).size());
        var save=Files.createTempDirectory("vibe-knives").resolve("wallet.dat");
        var wallet=SlotEconomy.load(save);
        assertTrue(wallet.confirmAdultAge(30));
        var first=new SecureRandom() { @Override public int nextInt(int bound) { return 0; } };
        var won=WeaponCase.open(wallet.getSkins(),first);
        assertEquals(KnifeSkin.RUST,won.item().skin());
        assertEquals(KnifeType.BUTTERFLY,won.item().weapon());
        assertEquals(0,won.payout());
        var round=wallet.beginRound(WeaponCase.TITLE,WeaponCase.PRICE,won.label(),won.payout(),won.prize(),1);
        assertTrue(wallet.getSkins().isEmpty());
        // A crash between paying and the reveal must still hand over the skin.
        wallet=SlotEconomy.load(save);
        assertEquals("BUTTERFLY:RUST",wallet.getPendingRound().getPrize());
        assertNotNull(wallet.completeRound(round.getId(),2));
        wallet=SlotEconomy.load(save);
        assertEquals(java.util.Set.of("BUTTERFLY:RUST"),wallet.getSkins());
        assertEquals(985,wallet.getBalance());
        var again=WeaponCase.open(wallet.getSkins(),first);
        assertNull(again.prize());
        assertTrue(again.payout()>0 && again.payout()<WeaponCase.PRICE);
        for (var old : java.util.List.of("Vibe Cases","Knife Case","Gun Case","Weapon Case","Glove Case","Valorant Case","Vibe Case")) assertTrue(old,WeaponCase.holds(old));
        assertFalse(WeaponCase.holds("Mines"));
        var settings=new WeaponSettings();
        settings.offerSkins(wallet.getSkins());
        assertEquals(java.util.List.of("Vanilla","Rust"),settings.skinSetting(KnifeType.BUTTERFLY).getModes());
        assertEquals(java.util.List.of("Vanilla"),settings.skinSetting(KnifeType.KARAMBIT).getModes());
        assertEquals(java.util.List.of("Vanilla"),settings.skinSetting(GunType.HEAVY_PISTOL).getModes());
    }

    @Test public void oneCaseMixesTheCollections() {
        var random=new java.util.Random(7);
        var drawn=new java.util.EnumMap<WeaponCase,Integer>(WeaponCase.class);
        int rounds=200_000;
        for (int i=0;i<rounds;i++) {
            var item=WeaponCase.draw(random);
            var from=WeaponCase.of(item.weapon());
            assertTrue(from.skins().contains(item.skin()));
            drawn.merge(from,1,Integer::sum);
        }
        assertEquals(.45,drawn.get(WeaponCase.WEAPONS)/(double)rounds,.005);
        assertEquals(.45,drawn.get(WeaponCase.VALORANT)/(double)rounds,.005);
        assertEquals(.10,drawn.get(WeaponCase.GLOVES)/(double)rounds,.005);
    }

    @Test public void skinsWonForAllKnivesStayOnAllKnives() throws Exception {
        var save=Files.createTempDirectory("vibe-old-knives").resolve("wallet.dat");
        var wallet=SlotEconomy.load(save);
        assertTrue(wallet.confirmAdultAge(30));
        var round=wallet.beginRound("Knife Case",100,"Knife Case: Common Rust",0,"RUST",1);
        wallet=SlotEconomy.load(save);
        assertNotNull(wallet.completeRound(round.getId(),2));
        assertEquals(7,wallet.getSkins().size());
        assertTrue(wallet.getSkins().contains("TALON:RUST"));
        assertEquals(wallet.getSkins(),SlotEconomy.load(save).getSkins());
        assertEquals(7,Weapon.expand("MAGMA").size());
        assertEquals(java.util.List.of("RIFLE:MAGMA"),Weapon.expand("RIFLE:MAGMA"));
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

    @Test public void allGamesHaveStationsAndEntrancePicksMatchTheCamera() {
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
        assertTrue(z>=-29.2 && z<-29);
        assertTrue(floor.atLift());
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

    @Test public void jumpingLandsAgainAndRepeatsWhileHeld() {
        var floor=new CasinoFloor();
        float ground=floor.camera(1.6f).y(), top=ground;
        floor.press(KEY_SPACE);
        floor.advance(.02f);
        floor.release(KEY_SPACE);
        for (int i=0;i<50;i++) {
            floor.advance(.02f);
            top=Math.max(top,floor.camera(1.6f).y());
        }
        assertEquals(1.25,top-ground,.1);
        assertEquals(ground,floor.camera(1.6f).y(),.001);
        floor.press(KEY_SPACE);
        int landed=0;
        for (int i=0;i<150;i++) {
            floor.advance(.02f);
            if (floor.camera(1.6f).y()-ground<.17) landed++;
        }
        assertTrue(landed>2);
    }

    @Test public void promptsNeedALookAtTheThing() {
        var floor=new CasinoFloor();
        floor.returnToLobby();
        assertFalse(floor.atLift());
        walk(floor,KEY_S,14);
        floor.turn((float)Math.PI,0);
        assertTrue(floor.atLift());
        floor.turn((float)Math.PI/2,0);
        assertFalse(floor.atLift());
    }

    @Test public void parkBridgeCanBeCrossedAndTheLiftHasTwoStops() {
        var floor=new CasinoFloor();
        floor.press(KEY_S);
        for (int i=0;i<100;i++) floor.advance(.05f);
        assertEquals(CasinoFloor.Destination.PARK,floor.area());
        assertTrue(floor.camera(1.6f).y()>2.7);
        for (int i=0;i<100;i++) floor.advance(.05f);
        assertEquals(CasinoFloor.Destination.PLAZA,floor.area());
        assertEquals(1,floor.collected());
        floor.travel(CasinoFloor.Destination.SUITE);
        assertTrue(floor.camera(1.6f).y()>CasinoFloor.SKY_FLOOR);
        assertNull(floor.pick(350,200,700,400));
        floor.press(KEY_W);
        for (int i=0;i<60;i++) floor.advance(.05f);
        assertTrue(floor.atLift());
        floor.returnToLobby();
        assertEquals(CasinoFloor.Destination.ATRIUM,floor.area());
        assertFalse(floor.atLift());
    }

    @Test public void atriumHasSelectableTablesAndGardenHasNoPhantomTables() {
        var floor=new CasinoFloor();
        floor.travel(CasinoFloor.Destination.ATRIUM);
        for (int side : new int[]{-1,1}) {
            floor.travel(CasinoFloor.Destination.ATRIUM);
            floor.turn(side*.78f,.15f);
            var pick=floor.pick(400,250,800,500);
            assertNotNull(pick);
            assertEquals(side==-1 ? CasinoFloor.Game.BACCARAT : CasinoFloor.Game.DICE,pick.station().game());
        }
        floor.travel(CasinoFloor.Destination.PARK);
        floor.turn((float)Math.PI,0);
        assertNull(floor.pick(165,260,800,500));
    }

    @Test public void allLotusesReachableWithoutWagersAndTravelPreservesProgress() {
        var floor=new CasinoFloor();
        for (int side:new int[]{KEY_A,KEY_D}) {
            floor.travel(CasinoFloor.Destination.CASINO);
            walk(floor,KEY_S,46);
            walk(floor,side,68);
            walk(floor,side,15);
            walk(floor,KEY_S,68);
        }
        assertEquals(4,floor.collected());
        floor.travel(CasinoFloor.Destination.PLAZA);
        walk(floor,KEY_S,15);
        floor.travel(CasinoFloor.Destination.SUITE);
        assertEquals(CasinoFloor.BLOSSOMS.size(),floor.collected());
    }

    private static void walk(CasinoFloor floor,int key,int frames) {
        floor.press(key);
        for (int i=0;i<frames;i++) floor.advance(.05f);
        floor.release(key);
    }
}
