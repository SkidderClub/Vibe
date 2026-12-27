package dev.vibe.fabric.screen;

import dev.vibe.account.Account;
import dev.vibe.account.RandomUsername;
import dev.vibe.account.MicrosoftLogin;
import dev.vibe.account.MinecraftToken;
import dev.vibe.account.MicrosoftRefreshToken;
import dev.vibe.account.LiveAccountSession;
import dev.vibe.fabric.VibeFabric;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.world.item.component.ResolvableProfile;
import com.mojang.authlib.GameProfile;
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
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

public final class AccountsScreen extends Screen {
    private final Screen parent;
    private final List<Glass.Control> rows = new ArrayList<>();
    private final Glass.Theme theme = MenuBackdrops.screenTheme();
    private static final ExecutorService SIGN_IN = Executors.newVirtualThreadPerTaskExecutor();
    private Future<?> loginTask;
    private int loginGeneration;
    private MicrosoftLogin.DeviceCode deviceCode;

    private FabricAccounts profiles;
    private Account selected;
    private Account lastClickedAccount;
    private long lastAccountClick;
    private EditBox name;
    private MinecraftToken accessToken;
    private MicrosoftRefreshToken refreshToken;
    private Glass.Control tokenSubmit;
    private SkycronGenScreen skycron;
    private enum Page {
        ACCOUNTS("Accounts"), MORE("More"), COOKIES("Cookie folder"), TOKEN("Token login"), COOKIE_LOGIN("Cookie login");

        final String title;
        Page(String title) { this.title = title; }
    }
    private Page page = Page.ACCOUNTS;
    private String query = "";
    private int x, y, w, h, first, left, inner, body, searchY, listY, listWidth, rowHeight, statusY, rail;
    private boolean wide;
    /** Set when this page opens inside the main menu's panel instead of a window of its own. */
    private final VibeHome home;
    private long opened;
    private String status = "Choose a profile to play.";

    public AccountsScreen(Screen parent) {
        super(Component.literal("Alt Manager"));
        this.parent = parent;
        home = parent instanceof VibeHome menu && VibeHome.hostsAccounts() ? menu : null;
        try {
            profiles = new FabricAccounts(FabricAccounts.directory());
            selected = profiles.accounts().stream().filter(profiles::selected).findFirst().orElse(null);
        } catch (IOException error) {
            status = "Could not read the account vault.";
        }
    }

    @Override protected void init() {
        rows.clear();
        lastClickedAccount = null;
        name = null;
        tokenSubmit = null;

        w = Math.min(640, width - 24);
        h = Math.min(420, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        if (home != null) {
            var area = VibeHome.area(width, height);
            x = area.x();
            y = area.y();
            w = area.width();
            h = area.height();
        }
        left = x + 14;
        inner = w - 28;
        wide = w >= 500 && h >= 380;
        body = y + (wide ? 64 : h >= 280 ? 54 : 44);
        statusY = y + h - 37;
        rail = left + inner - 190;
        listWidth = wide ? inner - 208 : inner;
        searchY = wide ? body : body + 48;
        listY = searchY + 28;
        rowHeight = wide ? 42 : 29;
        button(x + w - 62, y + 15, 48, 24, "Back", false, this::onClose);
        if (profiles == null) return;
        int footer = statusY - 34;
        if (loginTask != null) {
            button(x + w - 123, y + 15, 55, 24, "Cancel", false, this::cancelMicrosoftSignIn);
            if (deviceCode != null) {
                int half = (inner - 8) / 2;
                button(left, footer, half, 24, "Open browser", true,
                        () -> ConfirmLinkScreen.confirmLinkNow(this, deviceCode.verificationUri));
                button(left + half + 8, footer, half, 24, "Copy code", false,
                        () -> minecraft.keyboardHandler.setClipboard(deviceCode.userCode));
            }
            return;
        }
        if (page == Page.MORE) {
            name = textField(left, body + 30, inner - 75, "Offline username", 16);
            button(left + inner - 67, body + 30, 67, 24, "Add", true, () -> add(name.getValue()));
            button(left, body + 63, inner, 24, "Launcher account", false, () -> choose(null));
            return;
        }
        if (page == Page.TOKEN) {
            int half = (inner - 8) / 2;
            tokenSubmit = button(left, footer, half, 24, "Add and use", true, this::submitToken);
            tokenSubmit.active = canSubmitToken();
            button(left + half + 8, footer, inner - half - 8, 24, "Paste", false, this::pasteToken);
            return;
        }
        if (page == Page.COOKIES) {
            var importer = FabricAccounts.cookieImporter();
            int third = (inner - 16) / 3;
            button(left, footer, third, 24, "Open folder", true, this::openCookieFolder);
            button(left + third + 8, footer, third, 24, importer.isPaused() ? "Resume" : "Pause", false, () -> {
                importer.setPaused(!importer.isPaused());
                rebuildWidgets();
            });
            button(left + 2 * (third + 8), footer, inner - 2 * (third + 8), 24, "Copy path", false,
                    () -> minecraft.keyboardHandler.setClipboard(importer.getDirectory().toString()));
            return;
        }
        if (page == Page.COOKIE_LOGIN) {
            button(left, footer, inner, 24, "Bulk import", false, () -> show(Page.COOKIES));
            return;
        }
        button(x + w - 123, y + 15, 55, 24, "More", false, () -> show(Page.MORE));
        name = textField(left, searchY, listWidth, "Search accounts…", 32);
        name.setValue(query);
        name.setResponder(value -> { query = value; first = 0; refreshRows(); });
        if (wide) {
            int height = Math.clamp((statusY - 10 - body - 136) / 6, 20, 28);
            int top = body + 4, step = height + 4;
            button(rail, top, 190, height, "Cookie login", true, () -> show(Page.COOKIE_LOGIN));
            button(rail, top + step, 190, height, "Microsoft login", false, this::toggleMicrosoftSignIn);
            button(rail, top + 2 * step, 190, height, "Token login", false, () -> show(Page.TOKEN));
            button(rail, top + 3 * step, 190, height, "Random offline", false, () -> add(RandomUsername.generate()));
            button(rail, top + 4 * step, 190, height, "Cookie folder", false, () -> show(Page.COOKIES))
                    .detail("Automatic bulk import", 0);
            button(rail, top + 5 * step, 190, height, "Skycron Gen", false, this::openSkycron);
            button(rail, footer - 34, 190, 26, "Auto login", false, this::toggleAutoLogin);
            button(rail, footer, 119, 26, "Use account", true, () -> choose(selected));
            button(rail + 127, footer, 63, 26, "Remove", false, this::confirmRemove);
        } else {
            int third = (inner - 16) / 3;
            button(left, body, third, 20, "Cookie login", true, () -> show(Page.COOKIE_LOGIN));
            button(left + third + 8, body, third, 20, "Microsoft login", false, this::toggleMicrosoftSignIn);
            button(left + 2 * (third + 8), body, inner - 2 * (third + 8), 20, "Token login", false, () -> show(Page.TOKEN));
            button(left, body + 24, third, 20, "Random offline", false, () -> add(RandomUsername.generate()));
            button(left + third + 8, body + 24, third, 20, "Cookie folder", false, () -> show(Page.COOKIES));
            button(left + 2 * (third + 8), body + 24, inner - 2 * (third + 8), 20, "Skycron Gen", false, this::openSkycron);
            button(left, footer, third, 24, "Use account", true, () -> choose(selected));
            button(left + third + 8, footer, third, 24, "Auto login", false, this::toggleAutoLogin);
            button(left + 2 * (third + 8), footer, inner - 2 * (third + 8), 24, "Remove", false, this::confirmRemove);
        }
        refreshRows();
    }

    private void openSkycron() {
        if (skycron == null) skycron = new SkycronGenScreen(this);
        minecraft.gui.setScreen(skycron);
    }

    void useGenerated(MicrosoftLogin.Result result) {
        beginImport("Opening the imported account…", () -> result);
    }

    private EditBox textField(int x, int y, int width, String hint, int limit) {
        EditBox input = new EditBox(font, x + 11, y + Glass.capTop(24), width - 22, 14, Component.literal(hint));
        input.setBordered(false);
        input.setMaxLength(limit);
        return addRenderableWidget(input);
    }

    private void show(Page next) {
        if (page != next && (next == Page.TOKEN || page == Page.TOKEN)) {
            accessToken = null;
            refreshToken = null;
            status = next == Page.TOKEN ? "Paste a Minecraft access token or Microsoft refresh token." : "Choose a profile to play.";
        }
        page = next;
        rebuildWidgets();
    }

    private void toggleAutoLogin() {
        if (selected == null) return;
        Account account = selected;
        try {
            boolean enable = !profiles.selected(account);
            profiles.select(enable ? account : null);
            updateSavedRows();
            status = enable ? "Auto login enabled for " + account.getName() + "." : "Auto login disabled.";
        } catch (IllegalArgumentException error) {
            updateSavedRows();
            status = "That account is no longer saved.";
        } catch (IOException error) { status = "Could not save the auto-login preference."; }
    }

    private void openCookieFolder() {
        Path folder = FabricAccounts.cookieDirectory();
        try {
            MenuFolders.open(folder);
            status = "Opened the local cookie folder.";
        } catch (IOException | RuntimeException error) {
            minecraft.keyboardHandler.setClipboard(folder.toAbsolutePath().toString());
            status = "Could not open the cookie folder. Its path was copied.";
        }
    }

    @Override public void onFilesDrop(List<Path> files) {
        if ((page != Page.COOKIES && page != Page.COOKIE_LOGIN) || loginTask != null || profiles == null) return;
        if (page == Page.COOKIES || files.size() > 1) {
            try {
                FabricAccounts.cookieImporter().enqueue(files);
                show(Page.COOKIES);
            } catch (IOException error) { status = "Could not queue all cookie exports."; }
            return;
        }
        if (files.size() != 1 || !Files.isRegularFile(files.getFirst())) {
            status = "Drop one Microsoft cookie file at a time.";
            return;
        }
        Path path = files.getFirst();
        beginImport("Signing in using the cookie file…",
                () -> new MicrosoftLogin().fromCookies(path, ignored -> { }));
    }

    @Override public void tick() {
        super.tick();
        if (tokenSubmit != null) tokenSubmit.active = canSubmitToken();
        if (profiles == null || loginTask != null) return;
        try {
            if (profiles.refresh()) updateSavedRows();
        } catch (IOException error) { status = "Could not refresh the account vault."; }
    }

    private void updateSavedRows() {
        if (selected != null) selected = profiles.accounts().stream().filter(selected::sameIdentity).findFirst().orElse(null);
        lastClickedAccount = null;
        refreshRows();
    }

    private void pasteToken() {
        readToken(minecraft.keyboardHandler.getClipboard());
    }

    void readToken(String clipboard) {
        accessToken = MinecraftToken.parse(clipboard);
        refreshToken = accessToken == null ? MicrosoftRefreshToken.parse(clipboard) : null;
        status = refreshToken != null ? "Refresh token ready. Choose Add and use."
                : accessToken == null ? "The clipboard does not contain a valid access or refresh token."
                : accessToken.isExpired(System.currentTimeMillis()) ? "This access token has expired. Paste a new one."
                : "Access token ready. Choose Add and use.";
        if (tokenSubmit != null) tokenSubmit.active = canSubmitToken();
    }

    private boolean canSubmitToken() {
        return profiles != null && loginTask == null && (refreshToken != null
                || accessToken != null && !accessToken.isExpired(System.currentTimeMillis()));
    }

    private void submitToken() {
        if (!canSubmitToken()) return;
        var access = accessToken;
        var refresh = refreshToken;
        accessToken = null;
        refreshToken = null;
        if (refresh != null) beginImport("Checking the Microsoft refresh token…",
                () -> new MicrosoftLogin().fromRefreshToken(refresh, ignored -> { }));
        else beginImport("Checking the Minecraft access token…",
                () -> new MicrosoftLogin().fromAccessToken(access, ignored -> { }));
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (page == Page.TOKEN && loginTask == null) {
            if (event.isPaste()) { pasteToken(); return true; }
            if (event.isConfirmation()) { submitToken(); return true; }
            if (event.key() == InputConstants.KEY_BACKSPACE || event.key() == InputConstants.KEY_DELETE) {
                accessToken = null;
                refreshToken = null;
                status = "Paste a Minecraft access token or Microsoft refresh token.";
                if (tokenSubmit != null) tokenSubmit.active = false;
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private void beginImport(String message, Callable<MicrosoftLogin.Result> operation) {
        if (loginTask != null) return;
        status = message;
        int generation = ++loginGeneration;
        loginTask = SIGN_IN.submit(() -> {
            try { finishAuthentication(generation, operation.call()); }
            catch (Exception error) {
                if (error instanceof InterruptedException) Thread.currentThread().interrupt();
                minecraft.execute(() -> finishSession(generation, null, null));
            }
        });
        rebuildWidgets();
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
                        rebuildWidgets();
                    }
                });
                finishAuthentication(generation, auth.await(code, ignored -> { }));
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException error) {
                minecraft.execute(() -> finishSession(generation, null, null));
            }
        });
        rebuildWidgets();
    }

    private void finishAuthentication(int generation, MicrosoftLogin.Result result) throws IOException {
        var session = LiveAccountSession.prepare(minecraft, FabricAccounts.user(result));
        minecraft.execute(() -> finishSession(generation, result.account, session));
    }

    private void finishSession(int generation, Account account, LiveAccountSession.Prepared session) {
        if (generation != loginGeneration) return;
        loginTask = null;
        deviceCode = null;
        if (session == null) status = "Could not verify the account. Try signing in again.";
        else {
            try {
                if (account != null) profiles.save(account);
                ((LiveAccountSession)minecraft).vibe$useSession(session);
                selected = profiles.accounts().stream()
                        .filter(profile -> profile.getUuid().equals(session.user().getProfileId())).findFirst().orElse(null);
                page = Page.ACCOUNTS;
                query = "";
                first = Math.max(0, profiles.accounts().size() - visibleRows());
                status = "Playing as " + session.user().getName() + ".";
            } catch (IOException | IllegalStateException error) {
                status = "Could not use this account.";
            }
        }
        if (minecraft.gui.screen() == this) rebuildWidgets();
    }

    private void cancelMicrosoftSignIn() {
        loginGeneration++;
        if (loginTask != null) loginTask.cancel(true);
        loginTask = null;
        deviceCode = null;
        status = "Sign-in canceled.";
        rebuildWidgets();
    }

    private void add(String username) {
        try {
            selected = profiles.addOffline(username);
            query = "";
            first = Math.max(0, profiles.accounts().size() - visibleRows());
            status = "Saved " + selected.getName() + ".";
            show(Page.ACCOUNTS);
        } catch (IllegalArgumentException error) {
            status = "Use 3–16 letters, numbers, or underscores.";
        } catch (IOException error) {
            status = "Could not save the account vault.";
        }
    }

    private void choose(Account account) {
        if (loginTask != null || (account == null && FabricAccounts.launcherUser() == null)) return;
        status = "Opening the selected account…";
        int generation = ++loginGeneration;
        loginTask = SIGN_IN.submit(() -> {
            try {
                var user = account == null ? FabricAccounts.launcherUser() : profiles.resolveUser(account);
                var session = LiveAccountSession.prepare(minecraft, user);
                minecraft.execute(() -> finishSession(generation, null, session));
            } catch (IOException | RuntimeException error) {
                minecraft.execute(() -> finishSession(generation, null, null));
            }
        });
        rebuildWidgets();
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
                    VibeFabric.LOGGER.warn("Could not remove the account and its server resource packs", error);
                    status = "Could not remove the account. Check the log for details.";
                }
            }
            minecraft.gui.setScreen(this);
        }, Component.literal("Remove " + account.getName() + "?"),
                Component.literal("This removes the saved profile and its cached server resource packs.")));
    }

    private void refreshRows() {
        for (Glass.Control row : rows) removeWidget(row);
        rows.clear();
        if (loginTask != null || page != Page.ACCOUNTS) return;
        List<Account> accounts = filtered();
        if (selected == null && !accounts.isEmpty()) selected = accounts.getFirst();
        int count = visibleRows();
        first = Math.clamp(first, 0, Math.max(0, accounts.size() - count));
        for (int i = first; i < Math.min(accounts.size(), first + count); i++) {
            Account account = accounts.get(i);
            rows.add(button(left, listY + (i - first) * rowHeight, listWidth - 6, rowHeight - 3, account.getName(),
                    account.sameIdentity(selected), () -> { selected = account; refreshRows(); }).title(""));
        }
    }

    private List<Account> filtered() {
        String term = query.strip().toLowerCase(java.util.Locale.ROOT);
        return profiles.accounts().stream().filter(account -> account.getName().toLowerCase(java.util.Locale.ROOT).contains(term)).toList();
    }

    private int visibleRows() { return Math.max(1, (statusY - (wide ? 10 : 36) - listY) / rowHeight); }

    private Glass.Control button(int x, int y, int width, int height, String label, boolean primary, Runnable action) {
        return addRenderableWidget(new Glass.Control(theme, x, y, width, height, label, primary, action));
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (profiles != null && loginTask == null && page == Page.ACCOUNTS && mouseY >= listY
                && mouseY < listY + visibleRows() * rowHeight && mouseX >= left && mouseX <= left + listWidth) {
            first -= (int)Math.signum(vertical);
            lastClickedAccount = null;
            refreshRows();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (profiles != null && loginTask == null && page == Page.ACCOUNTS && event.buttonInfo().isLeftMouse()) {
            var accounts = filtered();
            for (int i = 0; i < rows.size() && first + i < accounts.size(); i++) {
                if (!rows.get(i).isMouseOver(event.x(), event.y())) continue;
                var account = accounts.get(first + i);
                long now = System.nanoTime();
                if (account.sameIdentity(lastClickedAccount) && (doubleClick || now - lastAccountClick <= 500_000_000L)) {
                    selected = account;
                    lastClickedAccount = null;
                    choose(account);
                    return true;
                }
                lastClickedAccount = account;
                lastAccountClick = now;
                return super.mouseClicked(event, doubleClick);
            }
        }
        lastClickedAccount = null;
        return super.mouseClicked(event, doubleClick);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, theme, x, y, w, h);
        if (opened == 0) opened = System.nanoTime();
        float progress = (System.nanoTime() - opened) / 1e9f / VibeHome.FOLD;
        if (home != null && progress < 1) home.fold(graphics, this, progress);
        else drawContent(graphics);
    }

    void drawContent(GuiGraphicsExtractor graphics) {
        String title = loginTask != null ? deviceCode != null ? "Sign in" : "Please wait" : page.title;
        LegacyMenuFont.TITLE.draw(graphics, title, left, y + 14, Glass.TEXT);
        String subtitle = page == Page.COOKIES
                ? (FabricAccounts.cookieImporter().isPaused() ? "Paused after the current file" : "Automatic account import")
                : "Playing as " + minecraft.getUser().getName();
        LegacyMenuFont.SMALL.draw(graphics, subtitle, left, y + 33, Glass.MUTED);
        if (name != null) {
            int inputY = page == Page.ACCOUNTS ? searchY : body + 30;
            Glass.field(graphics, theme, left, inputY, page == Page.ACCOUNTS ? listWidth : inner - 75, 24, name.isFocused());
            if (name.getValue().isEmpty() && !name.isFocused()) LegacyMenuFont.BODY.aligned(graphics,
                    page == Page.ACCOUNTS ? "Search accounts…" : "Offline username", left + 11, inputY + 12, Glass.MUTED);
        }
        Glass.field(graphics, theme, left, statusY, inner, 27, false);
        graphics.fill(left + 9, statusY + 11, left + 13, statusY + 15, 0xff7dddc3);
        String message = page == Page.COOKIES ? FabricAccounts.cookieImporter().getStatus() : status;
        LegacyMenuFont.SMALL.aligned(graphics, LegacyMenuFont.SMALL.fit(message, inner - 28), left + 20, statusY + 13.5f, Glass.MUTED);
        super.extractRenderState(graphics);
        if (deviceCode != null) LegacyMenuFont.TITLE.centered(graphics, deviceCode.userCode, left, body + 21, inner, 36, Glass.TEXT);
        if (loginTask != null || profiles == null) return;
        if (page == Page.ACCOUNTS) drawAccounts(graphics);
        else if (page == Page.COOKIES) drawCookieFolder(graphics);
        else if (page == Page.COOKIE_LOGIN) LegacyMenuFont.BODY.centered(graphics,
                "Drop a Microsoft cookie file here to sign in", left, body + 16, inner, 34, Glass.TEXT);
        else if (page == Page.TOKEN) drawTokenPage(graphics);
    }

    private void drawTokenPage(GuiGraphicsExtractor graphics) {
        LegacyMenuFont.SMALL.centered(graphics, "Minecraft access token or Microsoft refresh token",
                left, body, inner, 16, Glass.MUTED);
        Glass.field(graphics, theme, left, body + 20, inner, 26, false);
        String preview = accessToken != null ? "Access token | " + accessToken.preview()
                : refreshToken != null ? "Microsoft refresh token | ready" : "Press Ctrl+V or Paste";
        LegacyMenuFont.SMALL.centered(graphics, LegacyMenuFont.SMALL.fit(preview, inner - 16), left, body + 20, inner, 26, Glass.TEXT);
        long now = System.currentTimeMillis();
        String detail = refreshToken != null ? "Renews the saved sign-in after the access token expires."
                : accessToken == null ? "" : accessToken.isExpired(now) ? "Expired"
                : accessToken.expiresAt() == 0 ? "Expiry unknown; Minecraft will verify the token."
                : "Expires in " + remainingTime(accessToken.expiresAt(), now);
        LegacyMenuFont.SMALL.centered(graphics, LegacyMenuFont.SMALL.fit(detail, inner - 8), left, body + 49, inner, 14, Glass.MUTED);
    }

    private void drawCookieFolder(GuiGraphicsExtractor graphics) {
        var folder = FabricAccounts.cookieImporter();
        String[] lines = {"This run: " + folder.getSummary(), "Drop Netscape .txt exports here or into the cookie folder.",
                "valid: verified and saved. invalid: rejected or expired.",
                "error: check failed; move the export back to retry.",
                "Each processed file has a .result note. Existing profiles are updated.",
                "The current session stays active. Import runs in the background."};
        int top = body;
        for (String line : lines) {
            for (String wrapped : LegacyMenuFont.SMALL.wrap(line, inner - 4)) {
                if (top + 9 > statusY - 38) return;
                LegacyMenuFont.SMALL.draw(graphics, wrapped, left + 2, top, Glass.TEXT);
                top += 11;
            }
        }
    }

    private void drawAccounts(GuiGraphicsExtractor graphics) {
        var accounts = filtered();
        long now = System.currentTimeMillis();
        if (accounts.isEmpty()) LegacyMenuFont.BODY.centered(graphics,
                query.isBlank() ? "Your accounts appear here" : "No matching accounts", left, listY, listWidth, rowHeight, Glass.TEXT);
        for (int i = first; i < Math.min(accounts.size(), first + visibleRows()); i++) {
            Account account = accounts.get(i);
            int top = listY + (i - first) * rowHeight, avatar = wide ? 26 : 20;
            drawHead(graphics, account, left + 8, top + (rowHeight - 3 - avatar) / 2, avatar);
            boolean active = minecraft.getGameProfile().id().equals(account.getUuid());
            String chip = active ? profiles.selected(account) ? "Active (auto login)" : "Active"
                    : profiles.selected(account) ? "Auto login" : "";
            int chipWidth = chip.isEmpty() ? 0 : (int)Math.ceil(LegacyMenuFont.SMALL.width(chip)) + 16;
            int textX = left + avatar + 17, maxWidth = listWidth - avatar - 34 - chipWidth;
            LegacyMenuFont.BODY.draw(graphics, LegacyMenuFont.BODY.fit(account.getName(), maxWidth),
                    textX, top + (wide ? 8 : 3), Glass.TEXT);
            LegacyMenuFont.SMALL.draw(graphics, kind(account, now, maxWidth), textX, top + (wide ? 23 : 15), Glass.MUTED);
            if (!chip.isEmpty()) {
                int chipX = left + listWidth - chipWidth - 14, chipY = top + (rowHeight - 19) / 2;
                Glass.field(graphics, theme, chipX, chipY, chipWidth, 16, false);
                LegacyMenuFont.SMALL.centered(graphics, chip, chipX, chipY, chipWidth, 16, active ? 0xff7dddc3 : Glass.activeAccent(theme));
            }
        }
        if (wide) {
            int top = statusY - 120;
            Glass.field(graphics, theme, rail, top, 190, 42, false);
            if (selected == null) LegacyMenuFont.SMALL.centered(graphics, "Select a saved account", rail, top, 190, 42, Glass.MUTED);
            else {
                drawHead(graphics, selected, rail + 7, top + 7, 28);
                LegacyMenuFont.BODY.draw(graphics, LegacyMenuFont.BODY.fit(selected.getName(), 140), rail + 43, top + 7, Glass.TEXT);
                LegacyMenuFont.SMALL.draw(graphics, kind(selected, now, 140), rail + 43, top + 24, Glass.MUTED);
            }
        }
    }

    private static String kind(Account account, long now, int width) {
        if (!account.isToken()) return account.isMicrosoft() ? "Microsoft" : "Offline profile";
        long expiry = account.getTokenExpiry();
        String detail = expiry == 0 ? "expiry unknown" : expiry <= now ? "expired" : remainingTime(expiry, now) + " left";
        String full = "Access token: " + detail;
        if (LegacyMenuFont.SMALL.width(full) <= width) return full;
        return LegacyMenuFont.SMALL.fit("Token: " + detail, width);
    }

    private static String remainingTime(long expiry, long now) {
        long seconds = Math.ceilDiv(expiry - now, 1000);
        if (seconds >= 86_400) return seconds / 86_400 + "d " + seconds / 3600 % 24 + "h";
        if (seconds >= 3600) return seconds / 3600 + "h " + seconds / 60 % 60 + "m";
        if (seconds >= 60) return seconds / 60 + "m " + seconds % 60 + "s";
        return seconds + "s";
    }

    private static void drawHead(GuiGraphicsExtractor graphics, Account account, int x, int y, int size) {
        var profile = ResolvableProfile.createResolved(new GameProfile(account.getUuid(), account.getName()));
        PlayerFaceExtractor.extractRenderState(graphics, profile, x, y, size);
    }

    @Override public void onClose() {
        if (loginTask != null) cancelMicrosoftSignIn();
        else if (page != Page.ACCOUNTS) show(Page.ACCOUNTS);
        else {
            if (home != null) home.folding(this);
            minecraft.gui.setScreen(parent);
        }
    }
}
