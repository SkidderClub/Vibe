package dev.vibe.game.slots;

import static org.junit.Assert.*;
import java.security.SecureRandom;
import org.junit.Test;

public class LotusTablesTest {
    @Test public void dicePaysExactlyOnceForEachPossibleRoll() {
        int[] payouts=new int[3];
        for (int a=1;a<=6;a++) for (int b=1;b<=6;b++) {
            int paid=0;
            for (int option=0;option<3;option++) {
                var result=LotusTables.dice(option,10,a,b);
                if (result.payout()>0) paid++;
                payouts[option]+=result.payout();
            }
            assertEquals(1,paid);
        }
        assertArrayEquals(new int[]{300,300,300},payouts);
    }

    @Test public void bankerThirdCardRulesCoverStandsAndDraws() {
        for (int third=-1;third<10;third++) {
            for (int score=0;score<=7;score++) {
                boolean draw=LotusTables.drawBanker(score,third);
                if (third==-1) assertEquals(score<=5,draw);
                else assertEquals(switch (third) {
                    case 0,1,9 -> score<=3;
                    case 2,3 -> score<=4;
                    case 4,5 -> score<=5;
                    case 6,7 -> score<=6;
                    case 8 -> score<=2;
                    default -> throw new AssertionError();
                },draw);
            }
        }
    }

    @Test public void baccaratReturnsMatchCardsAndChoice() {
        SecureRandom random=new SecureRandom();
        for (int i=0;i<80;i++) {
            var result=LotusTables.play(LotusTables.Table.BACCARAT,i%3,100,random);
            assertEquals(points(result.player()),result.first());
            assertEquals(points(result.banker()),result.second());
            int expected=result.first()==result.second()?2:result.first()>result.second()?0:1;
            assertEquals(expected,result.winner());
            assertEquals(new long[][]{{200,0,100},{0,195,100},{0,0,900}}[i%3][expected],result.payout());
        }
    }

    private int points(java.util.List<PlayingCard> hand) {
        assertTrue(hand.size()==2 || hand.size()==3);
        return hand.stream().mapToInt(card -> card.getRank()==14?1:Math.min(10,card.getRank())).sum()%10;
    }

    @Test public void koiWinnerAndPayoutMatchTheCommittedLane() {
        for (int lane=0;lane<4;lane++) {
            int fixed=lane;
            SecureRandom random=new SecureRandom() {
                @Override public int nextInt(int bound) { return fixed; }
            };
            for (int choice=0;choice<4;choice++) {
                var result=LotusTables.play(LotusTables.Table.RACE,choice,25,random);
                assertEquals(lane,result.winner());
                assertEquals(lane==choice ? 95L : 0L,result.payout());
            }
        }
    }
}
