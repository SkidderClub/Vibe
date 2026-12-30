package dev.vibe.gambling;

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
            if (screen.holdsMouse()) throw new AssertionError("The age check needs a free pointer");
            ((EditBox)screen.getFocused()).setValue("21");
            screen.keyPressed(new KeyEvent(KEY_RETURN,KEYCODE_RETURN,0,false));
            c.gui.toastManager().clear();
        });
        context.waitTicks(8);
        // Fabric's client game test InputConstantsMixin cancels native cursor grabbing.
        // Assert the requested state here and exercise aiming via the same look method.
        context.waitFor(c -> screen.holdsMouse(),100);
        context.takeScreenshot("casino-small");
        context.runOnClient(c -> {
            if (!screen.holdsMouse()) throw new AssertionError("The casino did not request mouse capture on entry");
            screen.keyPressed(new KeyEvent(KEY_TAB,0,0,false));
        });
        context.waitTicks(4);
        context.runOnClient(c -> {
            if (screen.holdsMouse() || relative(c)) throw new AssertionError("A table did not free the mouse");
        });
        context.takeScreenshot("casino-small-reels");
        context.runOnClient(c -> screen.onClose());
        context.runOnClient(c -> c.getWindow().setWindowed(1360,900));
        context.waitFor(c -> c.getWindow().getWidth() >= 1300,100);
        context.waitTicks(7);
        context.takeScreenshot("casino-floor");
        context.runOnClient(c -> visit(screen,.32,.49));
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
            click(screen,.13,.25);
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
            visit(screen,.14,.48);
            click(screen,.84,.62);
            if (!"Book of Vibe".equals(SlotEconomy.load(save).getPendingRound().getGame()))
                throw new AssertionError("Cabinet interaction failed");
        });
        context.waitTicks(50);
        context.runOnClient(c -> {
            click(screen,.13,.31);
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
            click(screen,.13,.49);
            click(screen,.84,.63);
        });
        context.waitTicks(14);
        context.takeScreenshot("casino-wheel");
        context.waitTicks(48);
        context.runOnClient(c -> {
            if (SlotEconomy.load(save).getHistory().size()!=4) throw new AssertionError("Missing game history");
            screen.onClose();
            aim(screen,.81,.53,1);
        });
        context.waitTicks(4);
        context.takeScreenshot("casino-prompt");
        context.runOnClient(c -> {
            aim(screen,.81,.53,-1);
            screen.keyPressed(new KeyEvent(KEY_SPACE,0,0,false));
        });
        context.waitTicks(6);
        context.takeScreenshot("casino-jump");
        context.runOnClient(c -> {
            screen.keyReleased(new KeyEvent(KEY_SPACE,0,0,false));
            screen.keyPressed(new KeyEvent(KEY_W,0,0,false));
        });
        context.waitTicks(19);
        context.runOnClient(c -> screen.keyReleased(new KeyEvent(KEY_W,0,0,false)));
        context.waitTicks(4);
        context.takeScreenshot("casino-walk");
        context.runOnClient(c -> {
            screen.keyPressed(new KeyEvent(KEY_TAB,0,0,false));
            click(screen,.13,.37);
            click(screen,.84,.58);
            checkGame(save,"Blackjack");
        });
        context.waitTicks(12);
        context.takeScreenshot("casino-blackjack");
        context.runOnClient(c -> {
            click(screen,.54,.58);
            screen.onClose();
            screen.keyPressed(new KeyEvent(KEY_TAB,0,0,false));
            click(screen,.13,.43);
            click(screen,.87,.152);
            click(screen,.84,.52);
            checkGame(save,"Vibe Cases");
        });
        context.waitTicks(10);
        context.takeScreenshot("casino-case");
        context.waitTicks(33);
        context.runOnClient(c -> {
            click(screen,.13,.25);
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
        hotel(context,save);
        knifeCase(context,save.resolveSibling("knives.dat"));
    }

    private static void hotel(ClientGameTestContext context,Path save) {
        var screen=context.computeOnClient(c -> {
            var slots=new SlotsScreen(c.gui.screen(),save);
            c.gui.setScreen(slots);
            slots.keyPressed(new KeyEvent(KEY_M,0,0,false));
            return slots;
        });
        context.waitTicks(4);
        context.runOnClient(c -> {
            if (screen.holdsMouse() || relative(c)) throw new AssertionError("The hotel directory needs a free pointer");
        });
        context.takeScreenshot("lotus-directory");
        for (var area:CasinoFloor.Destination.values()) {
            context.runOnClient(c -> {
                if (area.ordinal()>0) screen.keyPressed(new KeyEvent(KEY_M,0,0,false));
                screen.keyPressed(new KeyEvent(KEY_1+area.ordinal(),0,0,false));
            });
            context.waitTicks(5);
            context.takeScreenshot("lotus-"+area.name().toLowerCase(java.util.Locale.ROOT));
        }
        context.runOnClient(c -> screen.keyPressed(new KeyEvent(KEY_TAB,0,0,false)));
        for (var game:CasinoFloor.Game.values()) {
            if (game.atrium()==null) continue;
            context.runOnClient(c -> {
                click(screen,.13,(93+28*game.ordinal())/482.0);
                click(screen,.84,.68);
                checkGame(save,game.title);
            });
            context.waitTicks(game==CasinoFloor.Game.BACCARAT?43:16);
            context.takeScreenshot("lotus-"+game.name().toLowerCase(java.util.Locale.ROOT));
            context.waitTicks(game.atrium().duration/50+2);
            context.runOnClient(c -> {
                if (SlotEconomy.load(save).getPendingRound()!=null) throw new AssertionError(game.title+" failed to settle");
            });
        }
        context.runOnClient(c -> {
            var wallet=SlotEconomy.load(save);
            if (wallet.getHistory().size()!=11 ||
                    wallet.getBalance()!=1000+wallet.getHistory().stream().mapToLong(SlotEconomy.Transaction::getNet).sum())
                throw new AssertionError("Unexpected resort wallet balance");
            screen.onClose();
            screen.onClose();
        });
    }

    /** Wins a skin for one weapon, uses it there only, and gets one back after an interrupted opening. */
    private static void knifeCase(ClientGameTestContext context, Path save) {
        var settings=WeaponSettings.INSTANCE;
        var screen=context.computeOnClient(c -> {
            if (!SlotEconomy.load(save).confirmAdultAge(30)) throw new AssertionError("Could not prepare the wallet");
            var slots=new SlotsScreen(null,save);
            c.gui.setScreen(slots);
            for (var weapon : Weapon.all()) if (settings.skinSetting(weapon).getModes().size()!=1) throw new AssertionError("Skins were offered before they were won");
            slots.keyPressed(new KeyEvent(KEY_TAB,0,0,false));
            click(slots,.13,.43);
            return slots;
        });
        context.waitTicks(30);
        context.takeScreenshot("casino-knife-case");
        context.runOnClient(c -> {
            click(screen,.62,.416);
            checkGame(save,"Weapon Case");
            if (SlotEconomy.load(save).getBalance()!=985) throw new AssertionError("The Weapon Case did not cost 15 tokens");
        });
        for (int i=0;i<5;i++) {
            context.waitTicks(i==0 ? 8 : 22);
            context.takeScreenshot("casino-knife-spin-"+i);
        }
        context.waitTicks(50);
        context.takeScreenshot("casino-knife-won");
        context.runOnClient(c -> {
            var wallet=SlotEconomy.load(save);
            if (wallet.getSkins().size()!=1) throw new AssertionError("The skin was not unlocked");
            String[] id=wallet.getSkins().iterator().next().split(":");
            var weapon=Weapon.of(id[0]);
            var skin=KnifeSkin.valueOf(id[1]);
            for (var other : Weapon.all()) if (settings.skinSetting(other).getModes().size()!=(other==weapon ? 2 : 1))
                throw new AssertionError("A win counted for another weapon");
            click(screen,.52,.77);
            if (!settings.skinSetting(weapon).is(skin.label()) || !(weapon instanceof KnifeType ? settings.knife : settings.gun).is(weapon.label()))
                throw new AssertionError("The won skin was not put on its weapon");
            int i=dev.vibe.game.slots.WeaponCase.WEAPONS.skins().indexOf(skin);
            clickCell(screen,i==0 ? 1 : 0);
            if (!settings.skinSetting(weapon).is(skin.label())) throw new AssertionError("A locked skin was usable");
            clickCell(screen,i);
            if (!settings.skinSetting(weapon).is("Vanilla")) throw new AssertionError("The skin did not come off");
            clickCell(screen,i);
        });
        context.waitTicks(4);
        context.takeScreenshot("casino-knife-equipped");
        context.runOnClient(c -> {
            var wallet=SlotEconomy.load(save);
            if (wallet.beginRound("Gun Case",100,"Gun Case: Prismatic Rifle Nebula",0,"RIFLE:NEBULA",System.currentTimeMillis())==null)
                throw new AssertionError("Could not save an interrupted case");
            c.gui.setScreen(new SlotsScreen(null,save));
        });
        context.waitTicks(145);
        context.takeScreenshot("casino-gun-case");
        context.runOnClient(c -> {
            if (!SlotEconomy.load(save).getSkins().contains("RIFLE:NEBULA") || !settings.skinSetting(GunType.RIFLE).getModes().contains("Nebula"))
                throw new AssertionError("An interrupted Gun Case lost its skin");
            for (var weapon : Weapon.all()) settings.skinSetting(weapon).setValue("Vanilla");
            // The I key opens the inventory over the floor and closes it again.
            var slots=new SlotsScreen(null,save);
            c.gui.setScreen(slots);
            slots.keyPressed(new KeyEvent(KEY_I,0,0,false));
            if (!(c.gui.screen() instanceof InventoryScreen inventory)) throw new AssertionError("The inventory did not open");
        });
        context.waitTicks(30);
        context.takeScreenshot("casino-inventory");
        context.runOnClient(c -> {
            var inventory=(InventoryScreen)c.gui.screen();
            inventory.keyPressed(new KeyEvent(KEY_I,0,0,false));
            if (!(c.gui.screen() instanceof SlotsScreen slots)) throw new AssertionError("The inventory did not return to Slots");
            slots.keyPressed(new KeyEvent(KEY_TAB,0,0,false));
            click(slots,.13,.43);
            slots.showCase(dev.vibe.game.slots.WeaponCase.GLOVES);
        });
        context.waitTicks(20);
        context.takeScreenshot("casino-glove-case");
        context.runOnClient(c -> ((SlotsScreen)c.gui.screen()).showCase(dev.vibe.game.slots.WeaponCase.VALORANT));
        context.waitTicks(20);
        context.takeScreenshot("casino-valorant-case");
        context.runOnClient(c -> {
            c.gui.setScreen(null);
        });
    }

    private static void clickCell(SlotsScreen screen, int i) { click(screen,.369+i%6*.1018,.578+i/6*.0935); }

    private static void checkGame(Path save,String expected) {
        var round=SlotEconomy.load(save).getPendingRound();
        if (round==null || !round.getGame().equals(expected)) throw new AssertionError("Expected "+expected);
    }

    private static boolean relative(net.minecraft.client.Minecraft c) {
        return org.lwjgl.sdl.SDLMouse.SDL_GetWindowRelativeMouseMode(c.getWindow().handle());
    }

    /** Turns until the given point is under the crosshair, clicks, and turns back. */
    private static void visit(SlotsScreen screen, double x, double y) {
        aim(screen,x,y,1);
        click(screen,.5,.5);
        aim(screen,x,y,-1);
    }

    private static void aim(SlotsScreen screen, double x, double y, int way) {
        double aspect = (double)screen.width/screen.height, half = Math.max(.55,1.05/aspect);
        double yaw = Math.atan((x-.5)*2*half*aspect), pitch = Math.atan((y-.5)*2*half);
        double s = net.minecraft.client.Minecraft.getInstance().options.sensitivity().get()*.6+.2;
        double pixel = Math.toRadians(s*s*s*8*.15);
        screen.look(way*yaw/pixel,way*pitch/pixel);
    }

    private static void click(SlotsScreen screen, double x, double y) {
        var event = new MouseButtonEvent(screen.width*x,screen.height*y,new MouseButtonInfo(1,0));
        screen.mouseClicked(event,false);
        screen.mouseReleased(event);
    }
}
