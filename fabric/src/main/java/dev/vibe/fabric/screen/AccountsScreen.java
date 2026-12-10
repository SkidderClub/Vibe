package dev.vibe.fabric.screen;

import dev.vibe.account.Account;
import dev.vibe.account.RandomUsername;
import dev.vibe.account.MicrosoftLogin;
import dev.vibe.account.FabricAccounts;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class AccountsScreen extends Screen {
    private final Screen parent;
    private final List<Glass.Control> rows = new ArrayList<>();
    private final Glass.Theme theme = MenuBackdrops.theme();
    private static final ExecutorService SIGN_IN = Executors.newVirtualThreadPerTaskExecutor();
    private Future<?> loginTask;
    private int loginGeneration;
    private MicrosoftLogin.DeviceCode deviceCode;
    private Glass.Control microsoft, openDevicePage, copyCode;
    private FabricAccounts profiles;
    private Account selected;
    private EditBox name;
    private int x, y, w, h, first;
    private String status = "Choose a profile for the next launch.";

    public AccountsScreen(Screen parent) {
        super(Component.literal("Alt Manager"));
        this.parent = parent;
        try {
            profiles = new FabricAccounts(FabricAccounts.directory());
            selected = profiles.accounts().stream().filter(profiles::selected).findFirst().orElse(null);
        } catch (IOException error) {
            status = "Could not read the account vault.";
        }
    }

    @Override protected void init() {
        w = Math.min(370, width - 18);
        h = Math.min(295, height - 18);
        x = (width - w) / 2;
        y = (height - h) / 2;
        button(x + w - 64, y + 9, 53, "Back", false, this::onClose);
        if (profiles == null) return;
        int pad = x + 12;
        String typed = name == null ? "" : name.getValue();
        name = new EditBox(font, pad + 7, y + 55, w - 163, 10, Component.literal("Offline username"));
        name.setBordered(false);
        name.setHint(Glass.label("Offline username"));
        name.setMaxLength(16);
        name.setValue(typed);
        addRenderableWidget(name);
        button(x + w - 132, y + 50, 55, "Add", true, () -> add(name.getValue()));
        button(x + w - 72, y + 50, 60, "Random", false, () -> add(RandomUsername.generate()));
        microsoft = button(pad, y + 75, w - 24, "Add Microsoft account", false, this::toggleMicrosoftSignIn);
        openDevicePage = button(pad, y + 127, 110, "Open Microsoft", true, () -> {
            if (deviceCode != null) ConfirmLinkScreen.confirmLinkNow(this, deviceCode.verificationUri);
        });
        copyCode = button(pad + 116, y + 127, 73, "Copy code", false, () -> {
            if (deviceCode != null) minecraft.keyboardHandler.setClipboard(deviceCode.userCode);
        });
        int footer = y + h - 38;
        button(pad, footer, 98, "Use next launch", true, () -> choose(selected));
        button(pad + 103, footer, 91, "Use launcher", false, () -> choose(null));
        button(x + w - 68, footer, 56, "Remove", false, this::confirmRemove);
        refreshRows();
    }

    private void toggleMicrosoftSignIn() {
        if (loginTask != null) {
            cancelMicrosoftSignIn();
            status = "Microsoft sign-in canceled.";
            return;
        }
        int generation = ++loginGeneration;
        status = "Requesting a Microsoft sign-in code…";
        loginTask = SIGN_IN.submit(() -> {
            try {
                MicrosoftLogin auth = new MicrosoftLogin();
                MicrosoftLogin.DeviceCode code = auth.begin();
                minecraft.execute(() -> {
                    if (generation == loginGeneration) {
                        deviceCode = code;
                        status = "Enter the code on Microsoft's sign-in page.";
                        refreshRows();
                    }
                });
                Account account = auth.await(code, ignored -> { }).account;
                minecraft.execute(() -> finishMicrosoftSignIn(generation, account));
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException error) {
                minecraft.execute(() -> finishMicrosoftSignIn(generation, null));
            }
        });
        refreshRows();
    }

    private void finishMicrosoftSignIn(int generation, Account account) {
        if (generation != loginGeneration) return;
        loginTask = null;
        deviceCode = null;
        if (account == null) status = "Microsoft sign-in failed. Try again or use the launcher.";
        else {
            try {
                selected = profiles.save(account);
                first = Math.max(0, profiles.accounts().size() - visibleRows());
                status = "Saved " + account.getName() + ".";
            } catch (IOException error) {
                status = "Could not save the account vault.";
            }
        }
        refreshRows();
    }

    private void cancelMicrosoftSignIn() {
        loginGeneration++;
        if (loginTask != null) loginTask.cancel(true);
        loginTask = null;
        deviceCode = null;
        refreshRows();
    }

    private void add(String username) {
        try {
            selected = profiles.addOffline(username);
            name.setValue("");
            first = Math.max(0, profiles.accounts().size() - visibleRows());
            status = "Saved " + selected.getName() + ".";
            refreshRows();
        } catch (IllegalArgumentException error) {
            status = "Use 3–16 letters, numbers, or underscores.";
        } catch (IOException error) {
            status = "Could not save the account vault.";
        }
    }

    private void choose(Account account) {
        try {
            profiles.select(account);
            status = account == null ? "The launcher account will be used." : "Restart Minecraft to use " + account.getName() + ".";
            refreshRows();
        } catch (IOException | IllegalArgumentException error) {
            status = "Could not change the startup account.";
        }
    }

    private void confirmRemove() {
        Account account = selected;
        if (account == null) return;
        minecraft.gui.setScreen(new ConfirmScreen(accepted -> {
            if (accepted) {
                try {
                    profiles.remove(account);
                    selected = null;
                    status = "Removed " + account.getName() + ".";
                } catch (IOException error) {
                    status = "Could not remove the account.";
                }
            }
            minecraft.gui.setScreen(this);
        }, Component.literal("Remove " + account.getName() + "?"), Component.literal("This removes the saved Vibe profile.")));
    }

    private void refreshRows() {
        for (Glass.Control row : rows) removeWidget(row);
        rows.clear();
        microsoft.setMessage(Component.literal(loginTask == null ? "Add Microsoft account" : "Cancel Microsoft sign-in"));
        openDevicePage.shown(deviceCode != null);
        copyCode.shown(deviceCode != null);
        openDevicePage.active = copyCode.active = deviceCode != null;
        if (loginTask != null) return;
        List<Account> accounts = profiles.accounts();
        int count = visibleRows();
        first = Math.clamp(first, 0, Math.max(0, accounts.size() - count));
        for (int i = first; i < Math.min(accounts.size(), first + count); i++) {
            Account account = accounts.get(i);
            String suffix = profiles.selected(account) ? "  ·  Next launch" : account.isOnline() ? "  ·  Microsoft" : "";
            rows.add(button(x + 12, y + 105 + (i - first) * 21, w - 24, account.getName() + suffix,
                    account == selected, () -> { selected = account; refreshRows(); }));
        }
    }

    private int visibleRows() { return Math.max(1, (h - 149) / 21); }

    private Glass.Control button(int x, int y, int width, String label, boolean primary, Runnable action) {
        return addRenderableWidget(new Glass.Control(theme, x, y, width, 19, label, primary, action));
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (profiles != null && mouseY >= y + 104 && mouseY <= y + h - 42
                && mouseX >= x + 12 && mouseX <= x + w - 12) {
            first -= (int)Math.signum(vertical);
            refreshRows();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, theme, x, y, w, h);
        if (name != null) Glass.field(graphics, theme, x + 12, y + 50, w - 149, 19, name.isFocused());
        Glass.text(graphics, font, "Alt Manager", x + 12, y + 15, Glass.TEXT);
        Glass.text(graphics, font, "Active · " + minecraft.getUser().getName(), x + 12, y + 33, Glass.MUTED);
        if (deviceCode != null) Glass.text(graphics, font, "Code  " + deviceCode.userCode, x + 12, y + 110, Glass.TEXT);
        else if (profiles != null && loginTask == null && profiles.accounts().isEmpty()) {
            Glass.text(graphics, font, "No saved profiles", x + 12, y + 110, Glass.MUTED);
        }
        graphics.text(font, Glass.fit(font, status, w - 24), x + 12, y + h - 14, Glass.TEXT, false);
        super.extractRenderState(graphics);
    }

    @Override public void onClose() {
        if (loginTask != null) cancelMicrosoftSignIn();
        minecraft.gui.setScreen(parent);
    }
}
