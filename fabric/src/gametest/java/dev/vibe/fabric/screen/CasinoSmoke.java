package dev.vibe.fabric.screen;

import static com.mojang.blaze3d.platform.InputConstants.*;

import dev.vibe.game.slots.SlotEconomy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class CasinoSmoke {
    private CasinoSmoke() { }

    public static void verify(ClientGameTestContext context) {
        Path save;
        try { save = Files.createTempDirectory(Path.of("."),"vibe-casino").resolve("test.dat"); }
        catch (IOException e) { throw new AssertionError(e); }
        var screen = context.computeOnClient(c -> {
            var slots = new SlotsScreen(c.gui.screen(),save);
            c.gui.setScreen(slots);
            return slots;
        });
        context.waitTicks(4);
        context.takeScreenshot("casino-entry");
        context.runOnClient(c -> {
            ((EditBox)screen.getFocused()).setValue("21");
            screen.keyPressed(new KeyEvent(KEY_RETURN,KEYCODE_RETURN,0,false));
            c.gui.toastManager().clear();
        });
        context.waitTicks(8);
        context.takeScreenshot("casino-small");
        context.runOnClient(c -> screen.keyPressed(new KeyEvent(KEY_TAB,0,0,false)));
        context.waitTicks(4);
        context.takeScreenshot("casino-small-reels");
        context.runOnClient(c -> screen.onClose());
        context.runOnClient(c -> c.getWindow().setWindowed(1360,900));
        context.waitFor(c -> c.getWindow().getWidth() >= 1300,100);
        context.waitTicks(7);
        context.takeScreenshot("casino-floor");
        context.runOnClient(c -> click(screen,.32,.49));
        context.waitTicks(4);
        context.takeScreenshot("casino-dealer");
        context.runOnClient(c -> screen.keyPressed(new KeyEvent(KEY_RETURN,KEYCODE_RETURN,0,false)));
        context.waitTicks(5);
        context.takeScreenshot("casino-slots");
        context.runOnClient(c -> click(screen,.87,.15));
        context.waitTicks(4);
        context.takeScreenshot("casino-paytable");
        context.runOnClient(c -> screen.onClose());
        context.runOnClient(c -> {
            click(screen,.85,.62);
            click(screen,.85,.62);
            click(screen,.13,.30);
            var pending=SlotEconomy.load(save).getPendingRound();
            if (pending==null || !pending.getGame().equals("Book of Vibe")) throw new AssertionError("Dealer interaction failed");
        });
        context.waitTicks(8);
        context.takeScreenshot("casino-spin");
        context.waitTicks(54);
        context.takeScreenshot("casino-result");
        context.runOnClient(c -> {
            var wallet = SlotEconomy.load(save);
            if (wallet.getPendingRound()!=null || wallet.getHistory().size()!=1
                    || wallet.getBalance()!=1000+wallet.getHistory().getFirst().getNet())
                throw new AssertionError("Spin did not settle");
            screen.onClose();
            click(screen,.14,.48);
            click(screen,.84,.62);
            if (!"Book of Vibe".equals(SlotEconomy.load(save).getPendingRound().getGame()))
                throw new AssertionError("Cabinet interaction failed");
        });
        context.waitTicks(50);
        context.runOnClient(c -> {
            click(screen,.13,.38);
            click(screen,.84,.58);
            click(screen,.5,.58);
        });
        context.waitTicks(10);
        context.takeScreenshot("casino-poker");
        context.runOnClient(c -> {
            screen.onClose();
            screen.onClose();
            for (int i=0;i<4;i++) click(screen,.5,.58);
            if (SlotEconomy.load(save).getPendingRound()!=null) throw new AssertionError("Poker settlement failed");
            click(screen,.13,.64);
            click(screen,.84,.63);
        });
        context.waitTicks(14);
        context.takeScreenshot("casino-wheel");
        context.waitTicks(48);
        context.runOnClient(c -> {
            if (SlotEconomy.load(save).getHistory().size()!=4) throw new AssertionError("Missing game history");
            screen.onClose();
            screen.keyPressed(new KeyEvent(KEY_W,0,0,false));
        });
        context.waitTicks(19);
        context.runOnClient(c -> screen.keyReleased(new KeyEvent(KEY_W,0,0,false)));
        context.waitTicks(4);
        context.takeScreenshot("casino-walk");
        context.runOnClient(c -> {
            screen.keyPressed(new KeyEvent(KEY_TAB,0,0,false));
            click(screen,.13,.47);
            click(screen,.84,.58);
            checkGame(save,"Blackjack");
        });
        context.waitTicks(12);
        context.takeScreenshot("casino-blackjack");
        context.runOnClient(c -> {
            click(screen,.54,.58);
            screen.onClose();
            screen.keyPressed(new KeyEvent(KEY_TAB,0,0,false));
            click(screen,.13,.55);
            click(screen,.84,.52);
            checkGame(save,"Vibe Cases");
        });
        context.waitTicks(10);
        context.takeScreenshot("casino-case");
        context.waitTicks(33);
        context.runOnClient(c -> {
            click(screen,.13,.29);
            click(screen,.8,.38);
            checkGame(save,"Mines");
            click(screen,.34,.26);
        });
        context.waitTicks(6);
        context.takeScreenshot("casino-mines");
        context.runOnClient(c -> {
            var wallet=SlotEconomy.load(save);
            if (wallet.getPendingRound()!=null) click(screen,.8,.30);
            wallet=SlotEconomy.load(save);
            if (wallet.getPendingRound()!=null || wallet.getHistory().size()!=7
                    || wallet.getBalance()!=1000+wallet.getHistory().stream().mapToLong(SlotEconomy.Transaction::getNet).sum())
                throw new AssertionError("Unexpected final balance");
            screen.onClose();
            screen.onClose();
            // Simulate interruption after the roulette outcome was saved and before it was shown.
            long balance=wallet.getBalance();
            if (wallet.beginRound("European Roulette",10,"European roulette landed 7",20,System.currentTimeMillis())==null)
                throw new AssertionError("Could not save interrupted spin");
            var resumed=new SlotsScreen(c.gui.screen(),save);
            c.gui.setScreen(resumed);
            var restored=SlotEconomy.load(save);
            if (restored.getBalance()!=balance+10 || restored.getPendingRound()!=null)
                throw new AssertionError("Interrupted spin did not pay out exactly once");
            resumed.onClose();
            resumed.onClose();
        });
    }

    private static void checkGame(Path save,String expected) {
        var round=SlotEconomy.load(save).getPendingRound();
        if (round==null || !round.getGame().equals(expected)) throw new AssertionError("Expected "+expected);
    }

    private static void click(SlotsScreen screen, double x, double y) {
        var event = new MouseButtonEvent(screen.width*x,screen.height*y,new MouseButtonInfo(1,0));
        screen.mouseClicked(event,false);
        screen.mouseReleased(event);
    }
}
