package dev.vibe.game.slots;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/** Single-wager atrium tables. Every result, including the cards for the reveal, is fixed before animation. */
public final class LotusTables {
    private LotusTables() { }

    public enum Table {
        BACCARAT(2650, "Deal", "Player 2x   /   Banker 1.95x   /   Tie 9x. Ties return side bets.",
                "Player", "Banker", "Tie"),
        DICE(1850, "Roll dice", "Under or over returns 2x. Exactly seven returns 5x.",
                "Under 7", "Exactly 7", "Over 7"),
        RACE(4200, "Start race", "Four equally likely racers. The winner returns 3.8x.",
                "Coral", "Jade", "Pearl", "Amber");

        public final int duration;
        public final String action, rules;
        public final List<String> options;

        Table(int duration, String action, String rules, String... options) {
            this.duration = duration;
            this.action = action;
            this.rules = rules;
            this.options = List.of(options);
        }
    }

    public record Result(Table table, int choice, int winner, long payout, String description,
                         int first, int second, List<PlayingCard> player, List<PlayingCard> banker) { }

    public static Result play(Table table, int choice, int bet, SecureRandom random) {
        if (choice<0 || choice>=table.options.size() || bet<=0) throw new IllegalArgumentException("Invalid bet");
        return switch (table) {
            case BACCARAT -> baccarat(choice,bet,new CardDeck(8,random));
            case DICE -> dice(choice,bet,random.nextInt(6)+1,random.nextInt(6)+1);
            case RACE -> {
                int winner=random.nextInt(4);
                yield new Result(table,choice,winner,winner==choice?bet*38L/10:0,
                        table.options.get(winner)+" wins the derby",0,0,List.of(),List.of());
            }
        };
    }

    static Result dice(int choice,int bet,int a,int b) {
        int winner=Integer.compare(a+b,7)+1;
        return new Result(Table.DICE,choice,winner,choice==winner ? bet*(winner==1?5L:2L) : 0,
                a+" + "+b+" = "+(a+b)+"   /   "+Table.DICE.options.get(winner),a,b,List.of(),List.of());
    }

    private static int points(PlayingCard card) {
        return card.getRank()==14 ? 1 : card.getRank()>=10 ? 0 : card.getRank();
    }

    private static int total(List<PlayingCard> hand) {
        int sum=0;
        for (PlayingCard card:hand) sum+=points(card);
        return sum%10;
    }

    // -1 means Player stood. Otherwise use the value of Player's third card.
    static boolean drawBanker(int bank, int third) {
        if (third<0) return bank<=5;
        return switch (bank) {
            case 0,1,2 -> true;
            case 3 -> third!=8;
            case 4 -> third>=2 && third<=7;
            case 5 -> third>=4 && third<=7;
            case 6 -> third==6 || third==7;
            default -> false;
        };
    }

    private static Result baccarat(int choice,int bet,CardDeck deck) {
        List<PlayingCard> player=new ArrayList<>(3), bank=new ArrayList<>(3);
        for (int i=0;i<2;i++) { player.add(deck.deal()); bank.add(deck.deal()); }
        if (Math.max(total(player),total(bank))<8) {
            int third=-1;
            if (total(player)<=5) {
                PlayingCard card=deck.deal();
                player.add(card);
                third=points(card);
            }
            if (drawBanker(total(bank),third)) bank.add(deck.deal());
        }
        int p=total(player), b=total(bank);
        int winner=p>b ? 0 : p<b ? 1 : 2;
        long payout=choice!=winner ? (winner==2 ? bet : 0) : switch (winner) {
            case 0 -> 2L*bet;
            case 1 -> 195L*bet/100;
            default -> 9L*bet;
        };
        return new Result(Table.BACCARAT,choice,winner,payout,
                "Player "+p+"   /   Banker "+b+"   /   "+Table.BACCARAT.options.get(winner),p,b,List.copyOf(player),List.copyOf(bank));
    }
}
