package dev.vibe.fabric.screen;

import dev.vibe.account.FabricAccounts;
import dev.vibe.account.MicrosoftLogin;
import dev.vibe.account.SkycronClient;
import dev.vibe.fabric.mixin.EditBoxAccess;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class SkycronGenScreen extends ToolScreen {
    private static final LegacyMenuFont TITLE = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 17);
    private static final LegacyMenuFont UI = LegacyMenuFont.asset("codex/Inter-SemiBold.ttf", 11);
    private static final LegacyMenuFont SMALL = LegacyMenuFont.asset("codex/Inter-Regular.ttf", 10);
    private final List<Glass.Control> serverButtons = new ArrayList<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(
            Thread.ofVirtual().name("Vibe Skycron").factory());
    private static SkycronClient sharedApi;
    private static SkycronGenScreen operationOwner;
    private final AccountsScreen accounts;
    private SkycronClient api;
    private EditBox key;
    private SkycronClient.Kind kind = SkycronClient.Kind.TOKEN;
    private int check;
    private boolean displayedBusy;
    private boolean pending, delivered;
    private String keyValue = "", status = "Enter your Minecraft Skycron API key.", info = "";
    private Glass.Control generate, connect;

    SkycronGenScreen(AccountsScreen parent) {
        super(parent, "Skycron Gen");
        accounts = parent;
        try {
            if (sharedApi == null) sharedApi = new SkycronClient(FabricAccounts.directory());
            api = sharedApi;
            keyValue = api.key();
            pending = api.pending();
            delivered = api.delivered();
            if (pending) status = "A saved generation is ready to resume.";
        } catch (IOException error) { status = "Could not read the encrypted Skycron settings."; }
    }

    @Override protected void build() {
        displayedBusy = busy();
        serverButtons.clear();
        int full = w - 24, half = (full - 6) / 2;
        if (pending && !busy()) button(x + w - 118, y + 9, 51, "Discard", false, this::discard);
        int checkWidth = 79;
        key = addRenderableWidget(new KeyInput(font, x + 19, y + 42, full - checkWidth - 20, 22));
        key.setMaxLength(512);
        key.setValue(keyValue);
        key.setResponder(value -> keyValue = value);
        key.active = api != null && !busy();
        connect = control(x + w - 12 - checkWidth, y + 42, checkWidth, 22, "Check key", false, this::checkKey);
        connect.active = api != null && !busy();
        boolean selectable = api != null && !busy() && !pending;
        for (var option : SkycronClient.Kind.values()) {
            var button = control(x + 12 + option.ordinal() * (half + 6), y + 83, half, 22,
                    option.label, option == kind, () -> {
                        if (kind != option) {
                            kind = option;
                            check = 0;
                            rebuildWidgets();
                        }
                    });
            button.active = selectable;
        }
        int tileWidth = (full - 3 * 5) / 4;
        for (int i = 0; i < kind.checks().size(); i++) {
            int index = i;
            var tile = control(x + 12 + i % 4 * (tileWidth + 5), y + 124 + i / 4 * 27, tileWidth, 23,
                    serverName(kind.checks().get(i)), check == i, () -> {
                        check = index;
                        rebuildWidgets();
                    });
            tile.title("");
            tile.active = selectable;
            serverButtons.add(tile);
        }
        generate = control(x + 12, y + h - 33, full, 23,
                delivered ? "Retry import" : pending ? "Resume and import" : "Generate and import",
                true, this::generate);
        generate.active = api != null && !busy();
    }

    @Override protected LegacyMenuFont titleFont() { return TITLE; }

    @Override Glass.Control button(int x, int y, int width, String text, boolean selected, Runnable press) {
        return super.button(x, y, width, text, selected, press).font(UI);
    }

    private Glass.Control control(int x, int y, int width, int height, String label, boolean selected, Runnable press) {
        return addRenderableWidget(new Glass.Control(MenuBackdrops.screenTheme(), x, y, width, height, label, selected, press)).font(UI);
    }

    private void checkKey() {
        if (busy() || api == null) return;
        String entered = keyValue;
        start("Checking Skycron subscription and quota…", () -> {
            api.key(entered);
            SkycronClient.Info result = api.info();
            minecraft.execute(() -> {
                info = (result.limit() == 0 ? result.used() + " generated today" : result.used() + " / " + result.limit() + " used today")
                        + (result.cooldownSeconds() > 0 ? " | Wait " + result.cooldownSeconds() + "s" : "");
                status = result.eligible() ? "Key verified. Choose a type and generate." : result.reason();
                finish();
            });
        });
    }

    private void generate() {
        if (busy() || api == null) return;
        String entered = keyValue, serverCheck = kind.checks().get(check);
        SkycronClient.Kind selected = kind;
        start("Starting Skycron generation…", () -> {
            api.key(entered);
            api.generate(selected, serverCheck, this::progress);
            progress("Verifying and importing the delivered account…");
            MicrosoftLogin.Result result;
            try { result = api.login(new MicrosoftLogin(), this::progress); }
            catch (IOException invalid) {
                throw new SkycronImportException("Sign-in failed. The delivery is saved. Retry import or use Microsoft login.");
            }
            new FabricAccounts(FabricAccounts.directory()).save(result.account);
            api.imported();
            minecraft.execute(() -> {
                status = "Imported " + result.account.getName() + ".";
                finish();
                if (minecraft.gui.screen() == this) {
                    minecraft.gui.setScreen(accounts);
                    accounts.useGenerated(result);
                }
            });
        });
    }

    private void discard() {
        if (busy()) return;
        minecraft.gui.setScreen(new ConfirmScreen(accepted -> {
            if (accepted && !busy()) {
                try {
                    api.discard();
                    pending = delivered = false;
                    status = "Saved generation discarded. Choose a type to start again.";
                } catch (IOException error) { status = "Could not discard the saved generation."; }
            }
            minecraft.gui.setScreen(this);
        }, Component.literal("Discard this Skycron generation?"),
                Component.literal("A delivered account cannot be retrieved again. An in-progress server job will keep running.")));
    }

    private interface Operation { void run() throws IOException; }

    private void start(String message, Operation operation) {
        operationOwner = this;
        status = message;
        rebuildWidgets();
        WORKER.submit(() -> {
            try { operation.run(); }
            catch (IOException | RuntimeException error) {
                String safeMessage = error instanceof SkycronClient.ApiException || error instanceof SkycronImportException
                        ? error.getMessage() : "Could not complete the import. The pending request remains saved.";
                minecraft.execute(() -> { status = safeMessage; finish(); });
            }
        });
    }

    private void progress(String message) { minecraft.execute(() -> status = message); }
    private void finish() {
        pending = api.pending();
        delivered = api.delivered();
        operationOwner = null;
        if (minecraft.gui.screen() == this) rebuildWidgets();
    }

    private static String serverName(String id) {
        return switch (id.replace("cookie_", "")) {
            case "none" -> "No check";
            case "mmc" -> "Minemen Club";
            case "cubecraft" -> "CubeCraft";
            case "gomme" -> "GommeHD";
            case "donutsmp" -> "DonutSMP";
            case "mcpvp" -> "MCPVP";
            default -> "Hypixel";
        };
    }

    private static boolean busy() { return operationOwner != null; }

    @Override public void tick() {
        super.tick();
        if (displayedBusy != busy() && api != null) {
            pending = api.pending();
            delivered = api.delivered();
            rebuildWidgets();
        }
    }

    @Override protected void decorate(GuiGraphicsExtractor graphics) {
        SMALL.draw(graphics, "Minecraft API key", x + 12, y + 29, Glass.MUTED);
        Glass.field(graphics, MenuBackdrops.screenTheme(), x + 12, y + 42, w - 24 - 85, 22, key.isFocused());
        SMALL.draw(graphics, "Account type", x + 12, y + 70, Glass.MUTED);
        if (!info.isEmpty()) {
            String quota = SMALL.fit(info, w - 115);
            SMALL.draw(graphics, quota, x + w - 12 - SMALL.width(quota), y + 70, Glass.TEXT);
        }
        SMALL.draw(graphics, "Server", x + 12, y + 111, Glass.MUTED);
        int top = y + 180;
        String message = operationOwner == null ? status : operationOwner.status;
        for (String line : SMALL.wrap(message, w - 28)) {
            if (top + 9 > y + h - 36) break;
            SMALL.draw(graphics, line, x + 12, top, Glass.TEXT);
            top += 12;
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        for (int i = 0; i < serverButtons.size(); i++) {
            var tile = serverButtons.get(i);
            String id = kind.checks().get(i).replace("cookie_", "");
            int iconX = tile.getX() + 4, iconY = tile.getY() + 4, size = 15;
            if (id.equals("none")) {
                Glass.round(graphics, iconX, iconY, size, size, 4, 0x70556d7e);
                graphics.fill(iconX + 4, iconY + 7, iconX + 11, iconY + 8, Glass.TEXT);
            } else {
                // Public Minecraft server favicons, obtained from api.mcsrvstat.us.
                Identifier texture = Identifier.fromNamespaceAndPath("vibe", "textures/gui/skycron/" + id + ".png");
                graphics.blit(GuiPipeline.TEXTURED, texture, iconX, iconY, 0, 0, size, size, 64, 64, 64, 64);
            }
            int textX = iconX + size + 4;
            int textWidth = tile.getRight() - textX - 3;
            UI.aligned(graphics, UI.fit(serverName(id), textWidth), textX, tile.getY() + tile.getHeight() / 2f,
                    tile.active ? Glass.TEXT : Glass.MUTED);
            if (i == check) graphics.fill(tile.getX() + 4, tile.getBottom() - 2,
                    tile.getRight() - 4, tile.getBottom() - 1, Glass.activeAccent(MenuBackdrops.screenTheme()));
        }
    }

    private static final class KeyInput extends EditBox {
        KeyInput(net.minecraft.client.gui.Font font, int x, int y, int width, int height) {
            super(font, x, y, width, height, Component.literal("Minecraft API key"));
            setBordered(false);
        }

        private int cell() { return Math.max(5, Math.round(UI.width("*")) + 1); }
        private int scrollPixels() {
            int caret = getCursorPosition() * cell();
            return Math.max(0, caret - getWidth() + cell());
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            int middle = getY() + getHeight() / 2;
            if (getValue().isEmpty()) {
                SMALL.aligned(graphics, "Paste API key", getX(), middle, Glass.MUTED);
            }
            int cell = cell(), offset = scrollPixels();
            int cursor = getCursorPosition(), anchor = ((EditBoxAccess)(Object)this).vibe$highlight();
            graphics.enableScissor(getX(), getY(), getRight(), getBottom());
            try {
                if (isFocused() && anchor != cursor) {
                    graphics.fill(getX() + Math.min(anchor, cursor) * cell - offset, middle - 7,
                            getX() + Math.max(anchor, cursor) * cell - offset, middle + 7, 0x806291ab);
                }
                for (int i = offset / cell; i < getValue().length() && i * cell - offset < getWidth(); i++) {
                    UI.aligned(graphics, "*", getX() + i * cell - offset, middle, Glass.TEXT);
                }
                if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
                    int caret = getX() + cursor * cell - offset;
                    graphics.fill(caret, middle - 6, caret + 1, middle + 6, Glass.TEXT);
                }
            } finally { graphics.disableScissor(); }
        }

        private int indexAt(double x) {
            return Math.clamp((int)Math.round((x - getX() + scrollPixels()) / cell()), 0, getValue().length());
        }

        @Override public void onClick(MouseButtonEvent event, boolean doubleClick) {
            moveCursorTo(indexAt(event.x()), event.hasShiftDown());
        }

        @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            moveCursorTo(indexAt(event.x()), true);
        }
    }

    private static final class SkycronImportException extends IOException {
        SkycronImportException(String message) { super(message); }
    }
}
