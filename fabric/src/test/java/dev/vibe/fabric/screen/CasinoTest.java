package dev.vibe.fabric.screen;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static org.junit.Assert.*;

import dev.vibe.game.slots.BookOfVibeSlots;
import dev.vibe.game.slots.SlotConfig;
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
