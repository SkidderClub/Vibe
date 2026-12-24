package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

public final class AccountLoginSmoke {
    private AccountLoginSmoke() {}

    public static void verifyDoubleClick(ClientGameTestContext context) {
        context.runOnClient(c -> {
            try {
                var profiles = new dev.vibe.account.FabricAccounts(dev.vibe.account.FabricAccounts.directory());
                profiles.addOffline("DoubleClickTest");
            } catch (java.io.IOException error) { throw new AssertionError(error); }
            c.gui.setScreen(new AccountsScreen(c.gui.screen()));
            var screen = (AccountsScreen)c.gui.screen();
            var row = button(screen, "DoubleClickTest");
            var event = new MouseButtonEvent(row.getX() + row.getWidth() / 2.0, row.getY() + row.getHeight() / 2.0,
                    new MouseButtonInfo(1, 0));
            c.setLastInputType(net.minecraft.client.InputType.MOUSE);
            screen.mouseClicked(event, false);
            screen.mouseReleased(event);
            if (c.getUser().getName().equals("DoubleClickTest")) throw new AssertionError("Single click signed in");
            screen.mouseClicked(event, true);
        });
        context.waitFor(c -> c.getUser().getName().equals("DoubleClickTest"), 100);
        context.waitTicks(4);
        context.takeScreenshot("vibe-alt-double-click");
        context.runOnClient(c -> c.gui.screen().onClose());
        context.waitForScreen(VibeHome.class);
    }

    public static void verify(ClientGameTestContext context) {
        context.runOnClient(c -> c.gui.setScreen(new AccountsScreen(c.gui.screen())));
        verifySkycron(context, "compact");
        context.runOnClient(c -> {
            c.getWindow().setWindowed(1760, 960);
            c.options.guiScale().set(2);
            c.resizeGui();
        });
        context.waitFor(c -> c.getWindow().getWidth() >= 1600, 100);
        settle();
        context.takeScreenshot("vibe-accounts-skycron-wide");
        verifySkycron(context, "wide");
        click(context, "Cookie folder");
        context.waitTicks(5);
        click(context, "Back");
        click(context, "Token login");
        context.waitTicks(15);
        context.takeScreenshot("vibe-token-login");
        context.runOnClient(c -> {
            var screen = (AccountsScreen)c.gui.screen();
            screen.readToken("invalid");
            if (button(screen, "Add and use").active) throw new AssertionError("Invalid token became usable");
            screen.readToken(jwt(1));
            if (button(screen, "Add and use").active) throw new AssertionError("Expired token became usable");
            screen.readToken(jwt(System.currentTimeMillis() / 1000 + 3600));
            if (!button(screen, "Add and use").active) throw new AssertionError("Access token not recognized");
            screen.keyPressed(new KeyEvent(InputConstants.KEY_BACKSPACE, InputConstants.KEYCODE_BACKSPACE, 0, false));
            if (button(screen, "Add and use").active) throw new AssertionError("Cleared token remained usable");
            screen.readToken("M.CSynthetic_Test_Refresh_00000");
            if (!button(screen, "Add and use").active) throw new AssertionError("Refresh token not recognized");
        });
        context.waitTicks(4);
        context.takeScreenshot("vibe-refresh-token-login");
        click(context, "Back");
        click(context, "Back");
        context.waitForScreen(VibeHome.class);
    }

    private static void verifySkycron(ClientGameTestContext context, String size) {
        click(context, "Skycron Gen");
        context.waitForScreen(SkycronGenScreen.class);
        context.runOnClient(c -> {
            var screen = (SkycronGenScreen)c.gui.screen();
            var widgets = screen.children().stream().filter(net.minecraft.client.gui.components.AbstractWidget.class::isInstance)
                    .map(net.minecraft.client.gui.components.AbstractWidget.class::cast).toList();
            for (var widget : widgets) {
                if (widget.getX() < 0 || widget.getY() < 0 || widget.getRight() > screen.width || widget.getBottom() > screen.height)
                    throw new AssertionError("Skycron control outside the window");
            }
            var input = widgets.stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                    .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
            input.setValue("sk_live_synthetic_preview_key");
            var button = widgets.stream().filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance)
                    .map(net.minecraft.client.gui.components.AbstractButton.class::cast)
                    .filter(b -> b.getMessage().getString().equals("Cookie")).findFirst().orElseThrow();
            button.mouseClicked(new MouseButtonEvent(button.getX() + 2, button.getY() + 2, new MouseButtonInfo(1, 0)), false);
            var hypixel = screen.children().stream().filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance)
                    .map(net.minecraft.client.gui.components.AbstractButton.class::cast)
                    .filter(b -> b.getMessage().getString().equals("Hypixel")).findFirst().orElseThrow();
            hypixel.mouseClicked(new MouseButtonEvent(hypixel.getX() + 2, hypixel.getY() + 2, new MouseButtonInfo(1, 0)), false);
        });
        context.waitTicks(4);
        settle();
        context.takeScreenshot("vibe-skycron-cookie-" + size);
        context.runOnClient(c -> c.gui.screen().onClose());
        context.waitForScreen(AccountsScreen.class);
    }

    private static void settle() {
        try { Thread.sleep(350); }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    private static String jwt(long expiry) {
        var encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString("{\"alg\":\"RS256\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + encoder.encodeToString(("{\"exp\":" + expiry + "}").getBytes(StandardCharsets.UTF_8)) + ".c3ludGhldGlj";
    }

    private static AbstractButton button(AccountsScreen screen, String label) {
        return screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(button -> button.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }

    private static void click(ClientGameTestContext context, String label) {
        context.runOnClient(c -> {
            var widget = button((AccountsScreen)c.gui.screen(), label);
            if (!widget.mouseClicked(new MouseButtonEvent(widget.getX() + widget.getWidth() / 2.0,
                    widget.getY() + widget.getHeight() / 2.0, new MouseButtonInfo(1, 0)), false))
                throw new AssertionError("Could not activate " + label);
        });
    }
}
