package dev.vibe.fabric;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.screen.HudEditor;
import dev.vibe.fabric.module.InventoryEditor.Type;
import dev.vibe.fabric.module.EspEffects.ShaderEffect;
import dev.vibe.inventory.InventorySlots;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import dev.vibe.fabric.screen.VibeMultiplayer;
import net.minecraft.client.input.KeyEvent;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.AccountsScreen;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.VibeHome;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

final class FabricSmokeTest {
    void runTest(ClientGameTestContext context) {
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        if (!loader.isModLoaded("sodium") || !loader.isModLoaded("iris") || !loader.isModLoaded("voicechat"))
            throw new AssertionError("The Fabric runtime must load Sodium, Iris and Simple Voice Chat");
        if (!loader.isModLoaded("viafabricplus")) throw new AssertionError("ViaFabricPlus must load at launch");
        context.waitForScreen(dev.vibe.fabric.screen.GamertagSetup.class);
        click(context, "Continue");
        context.waitForScreen(dev.vibe.fabric.screen.GamertagSetup.class);
        context.runOnClient(client -> client.gui.screen().children().stream()
                .filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow().setValue("VibePreview"));
        context.waitTicks(6);
        context.takeScreenshot("vibe-gamertag-setup");
        click(context, "Continue");
        context.waitForScreen(VibeHome.class);
        context.waitTicks(6);
        context.takeScreenshot("vibe-home");
        if (Boolean.getBoolean("vibe.clientBrandSmoke")) {
            dev.vibe.fabric.module.ClientBrandSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.foregroundEffectsSmoke")) {
            dev.vibe.fabric.screen.ForegroundEffectsSmoke.verify(context);
            if (!Boolean.getBoolean("vibe.onlineConfigChatSmoke")) return;
        }
        if (Boolean.getBoolean("vibe.onlineConfigChatSmoke")) {
            dev.vibe.fabric.command.OnlineConfigChatSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.legacyVisualsSmoke")) {
            dev.vibe.fabric.screen.LegacyVisualsSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.mouseScrollSmoke")) {
            dev.vibe.fabric.screen.MouseScrollSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.themedScreensSmoke")) {
            dev.vibe.fabric.screen.ThemedScreensSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.browserSmoke")) {
            dev.vibe.extension.browser.BrowserSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.playerToolsSmoke")) {
            dev.vibe.fabric.module.PlayerToolsSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.menuFeaturesSmoke")) {
            dev.vibe.fabric.screen.MenuFeaturesSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.metroSmoke")) {
            dev.vibe.fabric.screen.MetroSmoke.verify(context, "Windows 8");
            return;
        }
        if (Boolean.getBoolean("vibe.wiiSmoke")) {
            dev.vibe.fabric.screen.MetroSmoke.verify(context, "Wii");
            return;
        }
        if (Boolean.getBoolean("vibe.voiceChatSmoke")) {
            dev.vibe.fabric.screen.VoiceChatSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.phantomSmoke")) {
            dev.vibe.fabric.screen.PhantomSmoke.verify(context);
            return;
        }
        if (System.getProperty("vibe.auraRotationsSmoke") != null) {
            dev.vibe.fabric.module.AuraRotationsSmoke.verify(context, System.getProperty("vibe.auraRotationsSmoke").equals("menus"));
            return;
        }
        if (Boolean.getBoolean("vibe.clickThemesSmoke")) {
            dev.vibe.fabric.screen.ClickThemesSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.nanoThemeSmoke")) {
            dev.vibe.fabric.screen.NanoThemeSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.nanoEspSmoke")) {
            nanoEsp(context);
            if (Boolean.getBoolean("vibe.tokenLoginSmoke")) {
                context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
                dev.vibe.fabric.screen.AccountLoginSmoke.verify(context);
            }
            return;
        }
        if (Boolean.getBoolean("vibe.statsCheckerSmoke")) {
            dev.vibe.fabric.module.StatsCheckerSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.startupAndScreensSmoke")) {
            dev.vibe.fabric.screen.StartupAndScreensSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.targetManagerSmoke")) {
            dev.vibe.fabric.screen.TargetManagerSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.flightTargetsSmoke")) {
            dev.vibe.fabric.module.FlightTargetsSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.serverUiSmoke")) {
            dev.vibe.fabric.screen.ServerUiSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.worldDownloadSmoke")) {
            try { dev.vibe.fabric.screen.WorldDownloadSmoke.verify(context); }
            catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
            return;
        }
        if (Boolean.getBoolean("vibe.practiceWorldSmoke")) {
            dev.vibe.fabric.screen.PracticeWorldSmoke.verify(context);
            return;
        }
        if (System.getProperty("vibe.legacyFixesSmoke") != null) {
            dev.vibe.fabric.screen.LegacyFixesSmoke.verify(context, System.getProperty("vibe.legacyFixesSmoke"));
            return;
        }
        if (System.getProperty("vibe.legacyServerJar") != null) {
            dev.vibe.fabric.screen.LegacyCompatibilitySmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.flagMenusSmoke")) {
            dev.vibe.fabric.screen.ServerUiSmoke.verify(context);
            dev.vibe.fabric.screen.AccountLoginSmoke.verifyDoubleClick(context);
            dev.vibe.fabric.module.FlagDetectorSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.tokenLoginSmoke")) {
            dev.vibe.fabric.screen.AccountLoginSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.accountPackSmoke")) {
            dev.vibe.fabric.screen.AccountPackSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.battlefrontSmoke")) {
            dev.vibe.fabric.screen.BattlefrontSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.casinoSmoke")) {
            dev.vibe.gambling.CasinoSmoke.verify(context);
            return;
        }
        if (System.getProperty("vibe.girlfriendModel") != null) {
            dev.vibe.fabric.module.GirlfriendSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.knifeSmoke")) {
            dev.vibe.gambling.KnifeSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.settingKeySmoke")) {
            dev.vibe.fabric.screen.SettingKeySmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.xpThemeSmoke")) {
            dev.vibe.fabric.screen.XpThemeSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.codexThemeSmoke")) {
            codexTheme(context);
            return;
        }
        if (Boolean.getBoolean("vibe.jumpLeagueSmoke")) {
            dev.vibe.fabric.module.JumpLeagueSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.freecamSmoke")) {
            dev.vibe.fabric.module.FreecamSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.borderSmoke")) {
            dev.vibe.fabric.module.BorderSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.lowFireSmoke")) {
            dev.vibe.fabric.module.LowFireSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.cameraHudSmoke")) {
            cameraHud(context);
            return;
        }
        if (Boolean.getBoolean("vibe.visualInventorySmoke")) {
            dev.vibe.fabric.module.VisualInventorySmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.inventoryPlanSmoke")) {
            inventoryPlanAndTrap(context);
            return;
        }
        if (Boolean.getBoolean("vibe.inventoryHighlightSmoke")) {
            inventoryHighlight(context);
            return;
        }
        if (Boolean.getBoolean("vibe.interactionUiSmoke")) {
            dev.vibe.fabric.screen.InteractionUiSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.hudEditorSmoke")) {
            dev.vibe.fabric.screen.ControlsSmoke.verifyHudEditor(context);
            return;
        }
        if (Boolean.getBoolean("vibe.controlsSmoke")) {
            dev.vibe.fabric.screen.ControlsSmoke.verify(context);
            dev.vibe.fabric.module.MultiplayerCooldownSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.crystalCombatSmoke")) {
            dev.vibe.fabric.module.CrystalCombatSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.smpModulesSmoke")) {
            dev.vibe.fabric.module.SmpModulesSmoke.verify(context);
            return;
        }
        if (System.getProperty("vibe.smpAnimalsSmoke") != null) {
            dev.vibe.fabric.module.SmpAnimalsSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.autoSellerSmoke")) {
            dev.vibe.fabric.module.AutoSellerSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.advancementsSmoke")) {
            dev.vibe.fabric.screen.AdvancementsSmoke.verify(context);
            return;
        }
        if (System.getProperty("vibe.petsAndSkySmoke") != null) {
            dev.vibe.fabric.screen.PetsAndSkySmoke.verify(context, System.getProperty("vibe.petsAndSkySmoke"));
            return;
        }
        if (Boolean.getBoolean("vibe.baseFinderSmoke")) {
            dev.vibe.fabric.render.BaseFinderSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.builderSmoke")) {
            dev.vibe.fabric.module.BuilderSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.multiplayerCooldownSmoke")) {
            dev.vibe.fabric.module.MultiplayerCooldownSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.defenseAndMiningSmoke")) {
            bedDefenseEditor(context);
            cosmeticsEditor(context);
            miningAndTriggerChecks(context);
            return;
        }
        if (Boolean.getBoolean("vibe.containerEspCooldownSmoke")) {
            containerEspCooldown(context);
            return;
        }
        if (Boolean.getBoolean("vibe.menuShaderSmoke")) {
            dev.vibe.fabric.screen.MenuShaderSmoke.verify(context);
            if (!Boolean.getBoolean("vibe.hudProfilesSmoke")) return;
        }
        if (Boolean.getBoolean("vibe.hudProfilesSmoke")) {
            hudProfilesAndInteract(context);
            dev.vibe.fabric.screen.HudPresetSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.cosmeticsSmoke")) {
            cosmeticsEditor(context);
            screenshotFrameHold(context);
            return;
        }
        if (Boolean.getBoolean("vibe.inventorySmoke")) {
            inventoryAndIndicators(context);
            return;
        }
        if (System.getProperty("vibe.grimServerDirectory") != null) {
            if (Boolean.getBoolean("vibe.grimModuleSmoke")) dev.vibe.fabric.rotation.GrimModuleSmoke.verify(context);
            else dev.vibe.fabric.rotation.GrimMoveFixSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.localGrimSmoke")) {
            dev.vibe.fabric.module.LocalGrimSmoke.verify(context);
            return;
        }
        if (Boolean.getBoolean("vibe.movefixSmoke")) {
            testMoveFix(context);
            return;
        }
        testChamsDepth(context);
        context.waitForScreen(VibeHome.class);
        context.runOnClient(client -> VibeFabric.LOGGER.info("Title-screen sample: {} FPS", client.getFps()));
        context.runOnClient(client -> client.gui.setScreen(new dev.vibe.fabric.screen.AprilColorQuiz(client.gui.screen())));
        context.waitTicks(6);
        context.takeScreenshot("vibe-april-quiz");
        for (int i = 0; i < 10; i++) context.runOnClient(client ->
                client.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_1, 0, 0, false)));
        context.waitForScreen(VibeHome.class);
        click(context, "Alt Manager");
        context.waitForScreen(AccountsScreen.class);
        var launcherUser = context.computeOnClient(client -> client.getUser());
        click(context, "Random offline");
        click(context, "Use account");
        context.waitFor(client -> !client.getUser().getProfileId().equals(launcherUser.getProfileId()), 120);
        context.waitTicks(6);
        context.takeScreenshot("vibe-accounts");
        context.runOnClient(client -> ((dev.vibe.account.LiveAccountSession)client).vibe$useSession(
                new dev.vibe.account.LiveAccountSession.Prepared(launcherUser, com.mojang.authlib.minecraft.UserApiService.OFFLINE,
                        com.mojang.authlib.minecraft.UserApiService.OFFLINE_PROPERTIES,
                        new com.mojang.authlib.services.ProfileResult(new GameProfile(launcherUser.getProfileId(), launcherUser.getName())), null)));
        click(context, "Back");
        context.waitForScreen(VibeHome.class);
        click(context, "Language");
        click(context, "Esc");
        context.waitForScreen(VibeHome.class);
        click(context, "Licenses");
        click(context, "Back");
        click(context, "Changelog");
        context.waitTicks(4);
        click(context, "Close");
        click(context, "Themes");
        click(context, "New theme");
        setInput(context, "Smoke glass");
        click(context, "On");
        context.waitTicks(8);
        context.takeScreenshot("vibe-custom-theme-animation-a");
        context.waitTicks(24);
        context.takeScreenshot("vibe-custom-theme-animation-b");
        click(context, "Fade");
        click(context, "Save theme");
        click(context, "Custom");
        click(context, "Smoke glass");
        context.runOnClient(client -> {
            if (!"Smoke glass".equals(dev.vibe.ui.menu.FabricMenuThemes.active().name)
                    || !"Fade".equals(dev.vibe.ui.menu.FabricMenuThemes.active().colorMode))
                throw new AssertionError("The custom theme did not save its colour mode");
        });
        click(context, "Presets");
        context.runOnClient(client -> {
            try {
                var file = java.nio.file.Files.createDirectories(loader.getGameDir().resolve("test-data")).resolve("theme-test.frag");
                java.nio.file.Files.writeString(file, "void main() { gl_FragColor = vec4(0.1, 0.8, 0.3, 1.0); }");
                client.gui.screen().onFilesDrop(java.util.List.of(file));
            } catch (java.io.IOException error) { throw new AssertionError(error); }
        });
        context.waitFor(client -> dev.vibe.ui.menu.FabricMenuThemes.hasSample("theme-test.frag"), 120);
        click(context, "Theme-test");
        context.runOnClient(client -> {
            var theme = dev.vibe.ui.menu.FabricMenuThemes.active();
            if (!"theme-test.frag".equals(theme.shader) || (theme.first >>> 8 & 255) <= (theme.first >>> 16 & 255))
                throw new AssertionError("The imported shader or its sampled accent did not apply");
        });
        setInput(context, "Prestige");
        click(context, "Prestige");
        context.waitTicks(6);
        context.takeScreenshot("vibe-themes");
        click(context, "Back");
        context.runOnClient(client -> {
            client.options.skipMultiplayerWarning = true;
            var servers = new net.minecraft.client.multiplayer.ServerList(client);
            servers.load();
            servers.add(new net.minecraft.client.multiplayer.ServerData("Vibe Local Preview", "127.0.0.1:9",
                    net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
            for (int i = 0; i < 6; i++) servers.add(new net.minecraft.client.multiplayer.ServerData("Test server " + i,
                    "127.0.0.1:" + (10 + i), net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
            servers.save();
        });
        click(context, "Multiplayer");
        context.waitForScreen(VibeMultiplayer.class);
        context.waitTicks(1);
        context.takeScreenshot("vibe-menu-transition");
        context.waitTicks(5);
        context.takeScreenshot("vibe-multiplayer");
        dev.vibe.fabric.screen.InteractionUiSmoke.verifyProtocol(context);
        context.runOnClient(client -> {
            var registry = new dev.vibe.fabric.module.Modules();
            var folder = client.gameDirectory.toPath().resolve("protocol-profile-check");
            var profiles = new ClientSettings(folder, new dev.vibe.fabric.screen.HudLayout());
            profiles.startProtocolProfiles();
            try {
                if (!dev.vibe.fabric.screen.ViaFabricProtocols.restore("1.8.x", false))
                    throw new AssertionError("Could not select the 1.8 protocol");
                profiles.saveProfile(registry, "legacy-test");
                if (!dev.vibe.fabric.screen.ViaFabricProtocols.restore("Auto detect", false)
                        || !profiles.loadProfile(registry, "legacy-test")
                        || !dev.vibe.fabric.screen.ViaFabricProtocols.selectedName().equals("1.8.x")) {
                    throw new AssertionError("Local profiles must restore the selected protocol");
                }
            } catch (java.io.IOException error) {
                throw new AssertionError(error);
            } finally {
                dev.vibe.fabric.screen.ViaFabricProtocols.restore("Auto detect", false);
            }
        });
        context.waitForScreen(VibeMultiplayer.class);
        context.runOnClient(client -> {
            var screen = (VibeMultiplayer)client.gui.screen();
            var list = screen.children().stream().filter(net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.class::isInstance)
                    .map(net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.class::cast).findFirst().orElseThrow();
            var search = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                    .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
            search.setValue("A server that does not exist");
            if (!list.children().isEmpty()) throw new AssertionError("Search did not filter the server list");
            search.setValue("local preview");
            if (list.children().size() != 1) throw new AssertionError("Search did not restore the matching server");
            search.setValue("");
            var rows = list.children();
            long bridgeRows = rows.stream().filter(entry -> entry instanceof net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.OnlineServerEntry online
                    && dev.vibe.fabric.miniblox.FabricMiniblox.isMiniblox(online.getServerData(), null)).count();
            if (rows.size() != 8 || bridgeRows != 1)
                throw new AssertionError("Expected the seven saved servers and exactly one Miniblox entry, got " + rows.size());
            if (rows.getFirst().getY() < list.getY() || rows.getFirst().getX() < list.getX())
                throw new AssertionError("Saved server rows are not positioned inside the list");
            for (int i = 1; i < rows.size(); i++)
                if (rows.get(i).getY() - rows.get(i - 1).getY() != screen.rowStep())
                    throw new AssertionError("Server row spacing at " + i);
            var first = rows.get(0);
            var second = rows.get(1);
            double x = first.getX() + 16, y = first.getY() + 10;
            var left = new MouseButtonInfo(1, 0);
            screen.mouseClicked(new MouseButtonEvent(x, y, left), false);
            screen.mouseDragged(new MouseButtonEvent(x, y + screen.rowStep(), left), 0, screen.rowStep());
            if (list.children().getFirst() != second) throw new AssertionError("Dragging did not preview the new server order");
            screen.mouseReleased(new MouseButtonEvent(x, y + screen.rowStep(), left));
            if (((net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.OnlineServerEntry)second)
                    .getServerData() != screen.getServers().get(0)) throw new AssertionError("The server drop did not save its order");
        });
        context.runOnClient(client -> client.gui.screen().onClose());
        context.waitForScreen(VibeHome.class);
        context.runOnClient(client -> client.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_RSHIFT, 0, 0, false)));
        context.waitForScreen(ClickGui.class);
        if (!VibeFabric.MODULES.theme.value().equals("Lavalamp")) {
            click(context, VibeFabric.MODULES.theme.value());
            click(context, "Lavalamp");
        }
        context.waitTicks(7);
        context.takeScreenshot("vibe-clickgui-lavalamp");
        context.runOnClient(client -> {
            var screen = (ClickGui)client.gui.screen();
            var left = new MouseButtonInfo(1, 0);
            int guiHeight = client.getWindow().getGuiScaledHeight();
            int guiWidth = client.getWindow().getGuiScaledWidth();
            int frameW = Math.min(guiWidth - 16, 720), frameH = Math.min(guiHeight - 35, 440);
            int edgeX = (guiWidth - frameW) / 2 + frameW;
            int edgeY = (guiHeight - frameH - 24) / 2 + frameH;
            var grab = new MouseButtonEvent(edgeX - 16, edgeY - 16, left);
            var drag = new MouseButtonEvent(grab.x() - 15, grab.y() - 15, left);
            int original = clickGuiCloseX(screen);
            if (!screen.mouseClicked(grab, false) || !screen.mouseDragged(drag, -15, -15)
                    || clickGuiCloseX(screen) != original - Math.min(15, frameW - 310)) {
                throw new AssertionError("Lavalamp's visible resize grip did not resize the window");
            }
            screen.mouseReleased(drag);
            screen.mouseClicked(drag, false);
            screen.mouseDragged(grab, 15, 15);
            screen.mouseReleased(grab);
        });
        context.runOnClient(client -> {
            var particles = VibeFabric.MODULES.guiParticles;
            particles.modes.set("Stars");
            particles.module.enabled().set("On");
        });
        context.takeScreenshot("vibe-clickgui-particles");
        context.runOnClient(client -> VibeFabric.MODULES.guiParticles.module.enabled().set("Off"));
        context.runOnClient(client -> {
            var waifu = VibeFabric.MODULES.waifu;
            waifu.module.options().stream().filter(option -> option.label().equals("Waifu"))
                    .findFirst().orElseThrow().set("Yoshi.webp");
            if (waifu.selectedFile() == null || !java.nio.file.Files.isRegularFile(waifu.selectedFile()))
                throw new AssertionError("The Legacy Waifu preset is missing");
            waifu.module.enabled().set("On");
        });
        context.waitTicks(16);
        context.takeScreenshot("vibe-clickgui-waifu");
        context.runOnClient(client -> VibeFabric.MODULES.waifu.module.enabled().set("Off"));
        context.runOnClient(client -> {
            var screen = (ClickGui)client.gui.screen();
            var search = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                    .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
            screen.setFocused(search);
            if (!screen.blocksMovementInput()) throw new AssertionError("GUI Move would consume the ClickGUI search keys");
            screen.setFocused(null);
            search.setValue("ChestESP");
            var row = screen.children().stream().filter(AbstractButton.class::isInstance)
                    .map(AbstractButton.class::cast).filter(button -> button.getMessage().getString().equals("Chest ESP")).findFirst().orElseThrow();
            if (!screen.mouseClicked(new MouseButtonEvent(row.getX() + 8, row.getY() + 5, new MouseButtonInfo(3, 0)), false))
                throw new AssertionError("Lavalamp right-click did not select module settings");
            if (VibeFabric.MODULES.chests.module.active() || screen.children().stream().noneMatch(
                    child -> child instanceof AbstractButton button && button.getMessage().getString().equals("Disabled")))
                throw new AssertionError("Selecting Lavalamp settings unexpectedly toggled the module");
            search.setValue("");
        });
        for (String choice : VibeFabric.MODULES.theme.choices()) {
            String current = VibeFabric.MODULES.theme.value();
            if (choice.equals(current)) continue;
            click(context, java.util.List.of("Codex", "Windows XP", "Windows 8", "Wii").contains(current) ? "Themes" : current);
            click(context, choice);
            if (!choice.equals(VibeFabric.MODULES.theme.value())) throw new AssertionError("ClickGUI theme: " + choice);
            context.waitTicks(7);
            context.runOnClient(client -> {
                var screen = (ClickGui)client.gui.screen();
                var buttons = screen.children().stream().filter(AbstractButton.class::isInstance)
                        .map(AbstractButton.class::cast).toList();
                if (choice.equals("Skeet") || choice.equals("Futuristic")) {
                    var combat = buttons.stream().filter(button -> button.getMessage().getString().equals("Combat")).findFirst().orElseThrow();
                    var world = buttons.stream().filter(button -> button.getMessage().getString().equals("World")).findFirst().orElseThrow();
                    if (choice.equals("Skeet") && (combat.getX() != world.getX() || combat.getY() >= world.getY()))
                        throw new AssertionError("Skeet categories should be stacked in the icon rail");
                    if (choice.equals("Futuristic") && client.getWindow().getGuiScaledWidth() < 1000 && combat.getY() >= world.getY())
                        throw new AssertionError("Futuristic panels should wrap on narrower viewports");
                    if (choice.equals("Futuristic") && buttons.stream().noneMatch(
                            button -> button.getMessage().getString().equals("Projectile Dodge")))
                        throw new AssertionError("Futuristic should show a module row even in a short viewport");
                } else if (choice.equals("NeverLose") && buttons.stream().noneMatch(
                        button -> button.getMessage().getString().equals("Enabled")))
                    throw new AssertionError("NeverLose needs a separate enable control in the module card");
            });
            context.takeScreenshot("vibe-clickgui-" + choice.toLowerCase(java.util.Locale.ROOT));
        }
        // The tiles of the last theme take clicks through their own view, so the rest uses plain buttons.
        click(context, "Themes");
        click(context, "Skeet");
        context.takeScreenshot("vibe-clickgui");
        click(context, "Tools");
        click(context, "ESP Editor");
        context.takeScreenshot("vibe-esp-editor-player");
        click(context, "ChestESP");
        click(context, "2D");
        context.waitTicks(2);
        context.takeScreenshot("vibe-esp-editor");
        click(context, "2D");
        click(context, "ItemESP");
        click(context, "Pearl");
        context.takeScreenshot("vibe-esp-editor-items");
        click(context, "Back");
        click(context, "Block ESP Editor");
        context.waitTicks(2);
        context.takeScreenshot("vibe-block-editor");
        click(context, "Back");
        click(context, "Keybind Editor");
        context.runOnClient(client -> {
            if (!(client.gui.screen() instanceof dev.vibe.fabric.screen.KeybindScreen))
                throw new AssertionError("Keybind Editor did not open");
        });
        var z = com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD
                .getOrCreate(com.mojang.blaze3d.platform.InputConstants.KEY_Z);
        click(context, z.getDisplayName().getString());
        click(context, "Aspect Ratio");
        if (!z.equals(VibeFabric.moduleKey(VibeFabric.MODULES.visuals.aspectRatio)))
            throw new AssertionError("Keybind Editor did not assign Z");
        click(context, "Unbind all");
        if (!com.mojang.blaze3d.platform.InputConstants.UNKNOWN.equals(VibeFabric.moduleKey(VibeFabric.MODULES.visuals.aspectRatio)))
            throw new AssertionError("Keybind Editor did not clear Z");
        context.takeScreenshot("vibe-keybind-editor");
        context.runOnClient(client -> client.gui.screen().onClose());
        click(context, "Inventory Editor");
        context.runOnClient(client -> {
            if (!(client.gui.screen() instanceof dev.vibe.fabric.screen.InventoryEditorScreen screen))
                throw new AssertionError("Inventory Editor did not open");
            var window = client.getWindow();
            int width = window.getGuiScaledWidth(), height = window.getGuiScaledHeight();
            float scale = Math.min(1, Math.min((width - 16) / 510f, (height - 28) / 344f));
            float x = (width - 510 * scale) / 2, y = (height - 344 * scale) / 2;
            var down = new net.minecraft.client.input.MouseButtonInfo(1, 0);
            screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x + 22 * scale, y + 71 * scale, down), false);
            screen.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x + 177 * scale, y + 142 * scale, down));
            if (VibeFabric.MODULES.inventoryEditor.layout().get(0) != dev.vibe.fabric.module.InventoryEditor.Type.SWORD)
                throw new AssertionError("Inventory Editor did not assign the hotbar slot");
            var right = new net.minecraft.client.input.MouseButtonInfo(3, 0);
            screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x + 177 * scale, y + 142 * scale, right), false);
            if (VibeFabric.MODULES.inventoryEditor.layout().get(0) != null)
                throw new AssertionError("Inventory Editor did not clear the hotbar slot");
            var chest = new net.minecraft.client.input.MouseButtonEvent(x + 402 * scale, y + 69 * scale, down);
            for (Type expected : new Type[] {Type.CHESTPLATE, Type.ELYTRA, null}) {
                screen.mouseClicked(chest, false);
                if (VibeFabric.MODULES.inventoryEditor.layout().get(37) != expected)
                    throw new AssertionError("Unexpected chest rule, expected " + expected);
            }
            screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x + 22 * scale, y + 71 * scale, down), false);
            screen.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x + 179 * scale, y + 192 * scale, down));
            var assigned = VibeFabric.MODULES.inventoryEditor.layout();
            if (assigned.get(InventorySlots.OFFHAND) != Type.SWORD || assigned.isDropType(Type.SWORD))
                throw new AssertionError("Offhand rule collided with drop bin");
            screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x + 179 * scale, y + 192 * scale, right), false);
        });
        context.takeScreenshot("vibe-inventory-editor");
        context.runOnClient(client -> client.gui.screen().onClose());
        boardGames(context);
        click(context, "Config Profiles");
        context.runOnClient(client -> {
            var input = client.gui.screen().children().stream()
                    .filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                    .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
            input.setValue("Smoke profile");
        });
        click(context, "New");
        click(context, "Load");
        click(context, "Back");
        click(context, "Friend Editor");
        context.runOnClient(client -> {
            var inputs = client.gui.screen().children().stream()
                    .filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                    .map(net.minecraft.client.gui.components.EditBox.class::cast).toList();
            inputs.get(0).setValue("VibePreview");
            inputs.get(1).setValue("PreviewFriend");
        });
        click(context, "Add");
        if (!"PreviewFriend".equals(VibeFabric.FRIENDS.find("vibepreview").alias()))
            throw new AssertionError("Friend alias was not added to the roster");
        context.waitTicks(6);
        context.takeScreenshot("vibe-friend-editor");
        click(context, "Remove");
        if (VibeFabric.FRIENDS.find("VibePreview") != null) throw new AssertionError("Friend was not removed");
        context.runOnClient(client -> client.gui.screen().onClose());
        click(context, "Back");
        click(context, "HUD Editor");
        context.waitForScreen(HudEditor.class);
        click(context, "Zoom out");
        // The editor previews music without starting a local media bridge or a radio stream.
        context.runOnClient(client -> VibeFabric.MODULES.client.music.options().stream()
                .filter(o -> o.label().equals("System Media")).findFirst().orElseThrow().set("Off"));
        chooseHudElement(context, "Music");
        click(context, "Off");
        if (!VibeFabric.MODULES.client.music.active()) throw new AssertionError("Music HUD did not enable the module");
        context.waitTicks(4);
        context.takeScreenshot("vibe-music-editor");
        chooseHudTheme(context, "hud.music", "Skeet");
        context.waitTicks(3);
        context.takeScreenshot("vibe-music-lava");
        click(context, "General");
        clickInHudPanel(context, "Glass Tint");
        context.waitTicks(2);
        context.takeScreenshot("vibe-hud-glass-tint");
        chooseHudElement(context, "Music");
        click(context, "On");
        if (VibeFabric.MODULES.client.musicSettings.hud.isEnabled()) throw new AssertionError("Media HUD still enabled");
        context.runOnClient(client -> VibeFabric.MODULES.client.music.enabled().set("Off"));
        for (String widget : java.util.List.of("Custom Chat", "Custom Hotbar", "Custom Health", "Custom Tab",
                "Target HUD", "Scoreboard", "Notifications", "Custom GUIs")) {
            chooseHudElement(context, widget);
            if (!widget.equals("Scoreboard") && !widget.equals("Notifications")) click(context, "Off");
        }
        for (String widget : java.util.List.of("Effects", "Keystrokes", "Block Counter")) {
            chooseHudElement(context, widget);
            click(context, "Off");
        }
        chooseHudElement(context, "Target HUD");
        chooseHudTheme(context, "hud.target_hud", "Diablo");
        chooseHudTheme(context, "hud.target_hud", "Novoline");
        chooseHudElement(context, "Radar");
        click(context, "Off");
        chooseHudElement(context, "Kill Feed");
        click(context, "Off");
        chooseHudElement(context, "Custom Hotbar");
        clickInHudPanel(context, "General Size");
        context.waitTicks(7);
        context.takeScreenshot("vibe-hud-editor");
        click(context, "Close");
        context.runOnClient(client -> client.gui.screen().onClose());

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(client -> client.player != null && client.level != null && client.gui.screen() == null, 300);
            context.runOnClient(client -> {
                var hud = VibeFabric.HUD;
                var layout = hud.toJson(null);
                var health = layout.getAsJsonObject("hud.custom_health");
                health.getAsJsonObject("options").addProperty("Health Color Grading", "On");
                health.getAsJsonObject("options").addProperty("Health Temperature", ".4");
                var containers = layout.getAsJsonObject("hud.custom_guis").getAsJsonObject("options");
                containers.addProperty("Custom GUIs Center Inventory with Effects", "Off");
                hud.fromJson(layout);
            });
            session.getServer().runCommand("effect give @p minecraft:strength 60 1");
            context.runOnClient(client -> client.gui.setScreen(new dev.vibe.fabric.screen.EspEditorScreen(null)));
            click(context, "Armor");
            click(context, "2D");
            click(context, "Effects");
            context.waitTicks(4);
            context.takeScreenshot("vibe-esp-labels");
            context.runOnClient(client -> {
                var screen = client.gui.screen();
                float scale = Math.min(1, Math.min((screen.width - 4f) / 920, (screen.height - 4f) / 560));
                int left = Math.round((screen.width - 920 * scale) / 2), top = Math.round((screen.height - 560 * scale) / 2);
                var mouse = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
                var start = new MouseButtonEvent(left + 198 * scale, top + 240 * scale, mouse);
                var end = new MouseButtonEvent(left + 302 * scale, top + 364 * scale, mouse);
                screen.mouseClicked(start, false);
                screen.mouseDragged(end, end.x() - start.x(), end.y() - start.y());
                screen.mouseReleased(end);
                var layout = VibeFabric.MODULES.players.profiles.layout("Players");
                if (!layout.name.position.getValue().startsWith("Right")) throw new AssertionError("ESP name drag did not snap to the right");
            });
            context.waitTicks(2);
            context.takeScreenshot("vibe-esp-labels-moved");
            click(context, "2D");
            click(context, "Image");
            context.waitTicks(2);
            context.takeScreenshot("vibe-esp-image");
            click(context, "Image");
            click(context, "Glow");
            context.takeScreenshot("vibe-world-esp-editor-player");
            click(context, "Glow");
            click(context, "Friends");
            context.takeScreenshot("vibe-world-esp-editor-friends");
            click(context, "Targets");
            context.takeScreenshot("vibe-world-esp-editor-targets");
            click(context, "Players");
            click(context, "ChestESP");
            click(context, "Trapped");
            click(context, "2D");
            context.waitTicks(2);
            context.takeScreenshot("vibe-trapped-esp");
            context.runOnClient(client -> {
                VibeFabric.MODULES.chests.chest.global.set("On");
                client.gui.setScreen(new dev.vibe.fabric.screen.EspEditorScreen(null));
            });
            click(context, "ChestESP");
            context.waitTicks(2);
            context.takeScreenshot("vibe-esp-gradient");
            context.runOnClient(client -> VibeFabric.MODULES.chests.chest.global.set("Off"));
            click(context, "2D");
            click(context, "Normal");
            click(context, "Waves");
            context.takeScreenshot("vibe-world-esp-editor-chest");
            click(context, "Waves");
            click(context, "ItemESP");
            click(context, "Glass");
            context.takeScreenshot("vibe-world-esp-editor-item");
            click(context, "Glass");
            click(context, "Back");
            context.runOnClient(client -> client.gui.setScreen(HudEditor.create(null)));
            context.takeScreenshot("vibe-hud-editor-world");
            click(context, "Close");
            context.runOnClient(client -> {
                var nameProtect = VibeFabric.MODULES.nameProtect;
                var nameOption = nameProtect.module.options().stream().filter(option -> option.label().equals("Protected Name"))
                        .findFirst().orElseThrow();
                String previous = nameOption.value();
                nameOption.set("VibeAlias");
                String username = client.getUser().getName();
                var click = new net.minecraft.network.chat.ClickEvent.SuggestCommand("/help");
                var line = net.minecraft.network.chat.Component.literal(username + " click here")
                        .withStyle(style -> style.withClickEvent(click));
                try {
                    if (!nameProtect.protect(client, line).getString().equals("VibeAlias click here"))
                        throw new AssertionError("NameProtect did not replace the account display name");
                    boolean clickable = nameProtect.protect(client, line).visit((style, text) ->
                            text.contains("click here") ? java.util.Optional.of(click.equals(style.getClickEvent()))
                                    : java.util.Optional.empty(), false, net.minecraft.network.chat.Style.EMPTY).orElse(false);
                    if (!clickable || !line.getString().equals(username + " click here"))
                        throw new AssertionError("NameProtect modified the original chat or its click action");
                    client.gui.hud.getChat().addClientSystemMessage(line);
                } finally {
                    nameOption.set(previous);
                }
            });
            double oldX = context.computeOnClient(client -> {
                client.player.setYRot(20);
                client.player.setXRot(10);
                VibeFabric.MODULES.noRotateSet.enabled().set("On");
                return client.player.getX();
            });
            session.getServer().runCommand("execute at @p run tp @p ~1 ~ ~ 150 45");
            context.waitFor(client -> Math.abs(client.player.getX() - oldX - 1) < .001, 120);
            context.runOnClient(client -> {
                if (Math.abs(client.player.getYRot() - 20) > .001 || Math.abs(client.player.getXRot() - 10) > .001)
                    throw new AssertionError("NoRotateSet failed to preserve the view after a server teleport");
                VibeFabric.MODULES.noRotateSet.enabled().set("Off");
            });
            session.getServer().runCommand("execute at @p run fill ~-4 ~-1 ~-4 ~4 ~-1 ~8 minecraft:stone");
            session.getServer().runCommand("execute at @p run setblock ~1 ~ ~4 minecraft:chest");
            session.getServer().runCommand("execute at @p run summon minecraft:pig ~2 ~ ~4 {NoAI:1b}");
            session.getServer().runCommand("item replace entity @p hotbar.8 with minecraft:fishing_rod");
            context.waitFor(client -> client.player.getInventory().getItem(8).is(net.minecraft.world.item.Items.FISHING_ROD), 160);
            int previousSlot = context.computeOnClient(client -> {
                var fishing = VibeFabric.MODULES.autoFish.module;
                fishing.options().stream().filter(option -> option.label().equals("Item Switching"))
                        .findFirst().orElseThrow().set("Silent");
                fishing.options().stream().filter(option -> option.label().equals("Delay (ms)"))
                        .findFirst().orElseThrow().set("0");
                fishing.enabled().set("On");
                return client.player.getInventory().getSelectedSlot();
            });
            context.waitFor(client -> client.player.fishing != null, 220);
            context.runOnClient(client -> {
                if (client.player.getInventory().getSelectedSlot() != previousSlot)
                    throw new AssertionError("Silent AutoFish changed the visible hotbar selection");
                VibeFabric.MODULES.autoFish.module.enabled().set("Off");
            });
            session.getServer().runCommand("give @p minecraft:diamond_sword[minecraft:enchantments={sharpness:1}]");
            session.getServer().runCommand("scoreboard objectives add vibe_port dummy \"Vibe scoreboard\"");
            session.getServer().runCommand("scoreboard players set Preview vibe_port 42");
            session.getServer().runCommand("scoreboard objectives setdisplay sidebar vibe_port");
            context.waitFor(client -> client.level.getScoreboard().getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR) != null, 120);
            context.waitFor(client -> client.player.getInventory().getItem(0).hasFoil(), 120);
            context.waitFor(client -> client.level.getBlockEntity(client.player.blockPosition().offset(1, 0, 4))
                    instanceof ChestBlockEntity, 160);
            context.runOnClient(client -> {
                VibeFabric.MODULES.players.module.enabled().set("On");
                VibeFabric.MODULES.chests.module.enabled().set("On");
                VibeFabric.MODULES.fullbright.enabled().set("On");
                VibeFabric.MODULES.noBob.enabled().set("On");
                VibeFabric.MODULES.noHurtCam.enabled().set("On");
                var dummy = new RemotePlayer(client.level, new GameProfile(
                        UUID.fromString("00000000-0000-4000-8000-000000000264"), "VibePreview"));
                dummy.setId(264000);
                dummy.setPos(client.player.position().add(-1.3, 0, 3.8));
                client.level.addEntity(dummy);
                verifyMoveFix(client);
            });
            context.waitTicks(20);
            context.takeScreenshot("vibe-world-esp");
            context.runOnClient(client -> VibeFabric.MODULES.debugInfo.module.enabled().set("On"));
            context.waitFor(client -> VibeFabric.MODULES.debugInfo.entries().stream()
                    .anyMatch(entry -> entry.label.equals("PING") && entry.value.equals("Local")), 120);
            context.takeScreenshot("vibe-debug-info");
            context.runOnClient(client -> VibeFabric.MODULES.debugInfo.module.enabled().set("Off"));
            context.runOnClient(client -> {
                var style = new java.util.Properties();
                style.setProperty("hud.array_list.Array Font", "Novoline Client");
                style.setProperty("hud.array_list.Array Outline Shape", "Steps");
                style.setProperty("hud.watermark.Watermark Details", "Version,FPS,TPS,Time");
                style.setProperty("hud.watermark.Watermark Client Name Color Mode", "Rainbow");
                VibeFabric.HUD.load(style);
            });
            context.takeScreenshot("vibe-legacy-watermark-and-array");
            context.runOnClient(client -> {
                var style = new java.util.Properties();
                style.setProperty("hud.array_list.Array Font", "Minecraft");
                style.setProperty("hud.watermark.Watermark Details", "Version,FPS");
                style.setProperty("hud.watermark.Watermark Client Name Color Mode", "Static");
                VibeFabric.HUD.load(style);
            });
            context.runOnClient(client -> {
                VibeFabric.MODULES.bigbrain.enabled().set("On");
                VibeFabric.MODULES.meme.bobblehead.enabled().set("On");
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-bigbrain");
            context.runOnClient(client -> {
                VibeFabric.MODULES.bigbrain.enabled().set("Off");
                VibeFabric.MODULES.meme.bobblehead.enabled().set("Off");
            });
            context.runOnClient(client -> {
                var target = client.level.getEntity(264000);
                if (target == null) throw new AssertionError("Missing target fixture");
                client.gameMode.attack(client.player, target);
                VibeFabric.MODULES.noBob.enabled().set("Off");
                VibeFabric.MODULES.noHurtCam.enabled().set("Off");
            });
            context.waitTicks(6);
            context.takeScreenshot("vibe-target-score-notifications");
            session.getServer().runCommand("tellraw @p {\"translate\":\"death.attack.player\",\"with\":[\"Player0\",\"VibePreview\"]}");
            context.waitTicks(12);
            context.takeScreenshot("vibe-radar-kill-feed");
            var beforeMap = context.computeOnClient(client -> VibeFabric.HUD.toJson());
            context.runOnClient(client -> {
                var testLayout = beforeMap.deepCopy();
                var radar = testLayout.getAsJsonObject("hud.radar").getAsJsonObject("options");
                for (String id : java.util.List.of("keystrokes", "effects", "custom_chat", "custom_health", "scoreboard", "target_hud"))
                    testLayout.getAsJsonObject("hud." + id).addProperty("shown", false);
                testLayout.getAsJsonObject("hud.custom_hotbar").addProperty("theme", "Lavalamp");
                radar.addProperty("Radar View", "Map");
                radar.addProperty("Radar Map Corner Radius", 100);
                var candle = testLayout.getAsJsonObject("hud.candle");
                candle.addProperty("shown", true);
                candle.addProperty("theme", "LiquidGlass");
                VibeFabric.HUD.fromJson(testLayout);
            });
            context.waitTicks(40);
            context.takeScreenshot("vibe-radar-map-candle");
            context.runOnClient(client -> VibeFabric.HUD.fromJson(beforeMap));
            session.getServer().runCommand("effect give @p minecraft:speed 120 0 true");
            context.runOnClient(client -> client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player)));
            context.waitForScreen(net.minecraft.client.gui.screens.inventory.InventoryScreen.class);
            context.waitTicks(5);
            context.takeScreenshot("vibe-themed-inventory");
            context.runOnClient(client -> client.gui.screen().onClose());
            for (String theme : java.util.List.of("Adjust", "Diablo", "Tenacity", "Rise", "Zeroday", "ThunderHack", "NurikZapen",
                    "NurikZapen Mini", "CelkaPasta", "LiquidBounce", "Novoline", "LiquidGlass", "Lavalamp")) {
                context.runOnClient(client -> {
                    var config = new java.util.Properties();
                    config.setProperty("hud.target_hud.theme", theme);
                    VibeFabric.HUD.load(config);
                    var target = client.level.getEntity(264000);
                    if (target instanceof RemotePlayer player) VibeFabric.HUD.recordAttack(client, player);
                });
                context.waitTicks(2);
                if (theme.equals("LiquidBounce") || theme.equals("Zeroday"))
                    context.takeScreenshot("vibe-target-" + theme.toLowerCase(java.util.Locale.ROOT));
            }
            context.runOnClient(client -> {
                client.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("Vibe custom chat preview")
                        .withStyle(style -> style.withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand("/help"))));
                client.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-custom-chat");
            context.runOnClient(client -> {
                var screen = client.gui.screen();
                client.setLastInputType(InputType.MOUSE);
                int y = client.getWindow().getGuiScaledHeight() - 53;
                screen.mouseClicked(new MouseButtonEvent(20, y, new MouseButtonInfo(1, 0)), false);
                var input = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                        .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
                if (!"/help".equals(input.getValue())) throw new AssertionError("Styled chat did not preserve the native click event");
                screen.onClose();
                client.options.keyPlayerList.setDown(true);
            });
            context.waitTicks(7);
            context.takeScreenshot("vibe-custom-tab");
            context.runOnClient(client -> client.options.keyPlayerList.setDown(false));
            context.runOnClient(client -> {
                VibeFabric.MODULES.players.modes.set("3D,ShaderGlow,ShaderFire");
                VibeFabric.MODULES.chests.modes.set("3D,ShaderGlass,ShaderWaves");
                VibeFabric.MODULES.items.module.enabled().set("On");
                VibeFabric.MODULES.items.modes.set("3D,ShaderGlow");
                var item = new net.minecraft.world.entity.item.ItemEntity(client.level,
                        client.player.getX(), client.player.getY() + .5, client.player.getZ() + 2.8,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT), 0, 0, 0);
                item.setId(264001);
                client.level.addEntity(item);
            });
            context.waitTicks(20);
            context.takeScreenshot("vibe-world-shader-esp");
            context.runOnClient(client -> {
                var registry = VibeFabric.MODULES;
                registry.players.modes.set("Skeletal,Chams,ShaderGlass");
                registry.pets.module.enabled().set("On");
                registry.girlfriend.module.enabled().set("On");
                registry.phone.module.enabled().set("On");
            });
            context.waitTicks(22);
            context.takeScreenshot("vibe-phone-home");
            for (var app : dev.vibe.fabric.module.PhoneModule.App.values()) {
                context.runOnClient(client -> VibeFabric.MODULES.phone.open(app));
                context.waitTicks(3);
                if (app == dev.vibe.fabric.module.PhoneModule.App.CAMERA) context.takeScreenshot("vibe-phone-camera");
            }
            context.runOnClient(client -> {
                VibeFabric.MODULES.phone.module.enabled().set("Off");
                VibeFabric.MODULES.meme.openWheel(client);
            });
            context.waitTicks(6);
            context.takeScreenshot("vibe-emotes");
            context.runOnClient(client -> client.gui.setScreen(new dev.vibe.fabric.screen.NesScreen(null,VibeFabric.MODULES.nes)));
            context.waitTicks(3);
            context.takeScreenshot("vibe-nes");
            context.runOnClient(client -> client.gui.setScreen(new dev.vibe.gambling.SlotsScreen(null)));
            context.waitTicks(3);
            context.takeScreenshot("vibe-slots");
            context.runOnClient(client -> client.gui.setScreen(new dev.vibe.fabric.screen.HypixelWeaponsScreen(VibeFabric.MODULES.hypixel,null)));
            context.waitTicks(4);
            context.takeScreenshot("vibe-murder-weapons");
            for (var game : java.util.List.of("gta7", "gta8", "battlefront_3")) {
                context.runOnClient(client -> VibeFabric.openModuleScreen(dev.vibe.fabric.screen.BattlefrontSmoke.module(game), null));
                context.waitTicks(game.equals("gta8") ? 55 : 5);
                context.takeScreenshot("vibe-" + game);
                context.runOnClient(client -> {
                    if (!(client.gui.screen() instanceof dev.vibe.fabric.arcade.ArcadeScreen screen) || !screen.ready())
                        throw new AssertionError(game + " failed to render");
                });
                if (game.equals("battlefront_3")) {
                    context.runOnClient(client -> {
                        var screen = (dev.vibe.fabric.arcade.ArcadeScreen)client.gui.screen();
                        float scale = Math.min(screen.width / 960f, screen.height / 540f);
                        float x = screen.width * .5f + 322 * scale;
                        float y = screen.height * .5f + 196 * scale;
                        screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)), false);
                        if (!((dev.vibe.game.battlefront.Battlefront3Gui)screen.game()).deployed()) throw new AssertionError("Battlefront did not deploy");
                    });
                    context.waitTicks(4);
                    context.takeScreenshot("vibe-battlefront-battle");
                }
            }
            context.runOnClient(client -> {
                client.gui.setScreen(null);
                VibeFabric.MODULES.pets.module.enabled().set("Off");
                VibeFabric.MODULES.girlfriend.module.enabled().set("Off");
                VibeFabric.MODULES.meme.wheel.enabled().set("Off");
                VibeFabric.MODULES.players.modes.set("3D,ShaderGlow,ShaderFire");
            });
            var modelFolder = models().manager.folder(dev.vibe.model.ModelKind.SWORDS).toPath();
            var avatarFolder = models().manager.folder(dev.vibe.model.ModelKind.PLAYERS).toPath();
            try {
                java.nio.file.Files.createDirectories(modelFolder);
                java.nio.file.Files.createDirectories(avatarFolder);
                java.nio.file.Files.writeString(modelFolder.resolve("Preview.obj"), """
                        v 0 0 0
                        v .3 0 0
                        v 0 2 0
                        v 0 .4 .1
                        f 1 2 4
                        f 1 4 3
                        f 4 2 3
                        f 1 3 2
                        """);
                java.nio.file.Files.copy(modelFolder.resolve("Preview.obj"), avatarFolder.resolve("Preview.obj"));
            } catch (java.io.IOException error) { throw new AssertionError(error); }
            context.runOnClient(client -> {
                var visual = VibeFabric.MODULES.visuals;
                var custom = models().settings;
                custom.module.enabled().set("On");
                custom.refresh();
                custom.swordModel.setValue("Preview");
                custom.playerModel.setValue("Preview");
                if (!custom.playerTargets.isSelected("Others")) custom.playerTargets.toggle("Others");
                VibeFabric.MODULES.players.module.enabled().set("Off");
                visual.itemGlow.enabled().set("On");
                visual.cosmetics.enabled().set("On");
                if (!visual.atmosphere.has("Fireflies")) visual.atmosphere.effects.toggle("Fireflies");
                visual.crosshair.enabled().set("On");
                visual.collision.module.enabled().set("On");
                visual.movementPredictor.enabled().set("On");
                visual.tntEsp.enabled().set("On");
                visual.fakePlayer.enabled().set("On");
                visual.saturation.enabled().set("On");
                visual.saturationStrength.set("1.45");
                visual.motionBlur.enabled().set("On");
                visual.aspectRatio.enabled().set("On");
                visual.aspectHand.set("On");
                visual.fovChanger.enabled().set("On");
                visual.itemPhysics.enabled().set("On");
                visual.glint.enabled().set("On");
                visual.chunkAnimation.enabled().set("On");
                visual.animations.enabled().set("On");
                visual.ambience.enabled().set("On");
                if (!visual.atmosphere.has("Custom Sun")) visual.atmosphere.effects.toggle("Custom Sun");
                if (!visual.atmosphere.has("Fog")) visual.atmosphere.effects.toggle("Fog");
                client.options.keyUse.setDown(true);
            });
            session.getServer().runCommand("execute at @p run summon minecraft:tnt ~ ~ ~5 {fuse:140}");
            context.waitTicks(25);
            context.waitFor(client -> models().manager.status(dev.vibe.model.ModelKind.SWORDS, "Preview").equals("loaded")
                    && models().manager.status(dev.vibe.model.ModelKind.PLAYERS, "Preview").equals("loaded"), 100);
            context.takeScreenshot("vibe-world-visuals");
            context.runOnClient(client -> {
                var sky = VibeFabric.MODULES.visuals.atmosphere;
                sky.options().stream().filter(option -> option.label().equals("Blur Method")).findFirst().orElseThrow().set("Gaussian");
                sky.options().stream().filter(option -> option.label().equals("Color Mode")).findFirst().orElseThrow().set("Love");
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-fog-gaussian");
            context.runOnClient(client -> {
                var sky = VibeFabric.MODULES.visuals.atmosphere;
                sky.effects.toggle("Fog");
                if (!sky.has("Custom Moon")) sky.effects.toggle("Custom Moon");
                if (!sky.has("Time")) sky.effects.toggle("Time");
                sky.timeMode.set("Noon");
                client.player.setXRot(-90);
            });
            context.waitTicks(6);
            context.takeScreenshot("vibe-custom-sun");
            context.runOnClient(client -> {
                var sky = VibeFabric.MODULES.visuals.atmosphere;
                sky.timeMode.set("Midnight");
                sky.options().stream().filter(option -> option.label().equals("Moon Phase")).findFirst().orElseThrow().set("Crescent");
            });
            context.waitTicks(6);
            context.takeScreenshot("vibe-custom-moon");
            context.runOnClient(client -> {
                var sky = VibeFabric.MODULES.visuals.atmosphere;
                sky.options().stream().filter(option -> option.label().equals("Moon Phase")).findFirst().orElseThrow().set("World");
                sky.options().stream().filter(option -> option.label().equals("Blur Method")).findFirst().orElseThrow().set("Kawase");
                sky.options().stream().filter(option -> option.label().equals("Color Mode")).findFirst().orElseThrow().set("Scene");
                sky.effects.toggle("Fog");
                sky.timeMode.set("Custom");
                client.player.setXRot(10);
            });
            context.runOnClient(client -> {
                var hud = new java.util.Properties();
                hud.setProperty("hud.clock.shown", "On");
                hud.setProperty("hud.clock.Clock Display", "Analog");
                hud.setProperty("hud.clock.Clock Seconds", "On");
                hud.setProperty("hud.clock.Clock Face", "#304051CC");
                hud.setProperty("hud.ghosts.shown", "On");
                hud.setProperty("hud.ghosts.theme", "Animated");
                hud.setProperty("hud.ghosts.Ghosts Flip Horizontally", "On");
                hud.setProperty("hud.ghosts.Ghosts Color Override", "On");
                hud.setProperty("hud.ghosts.Ghosts Color", "#FFAA66FF");
                VibeFabric.HUD.load(hud);
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-clock-and-ghosts");
            context.runOnClient(client -> {
                client.options.keyUse.setDown(false);
                VibeFabric.MODULES.visuals.freecam.enabled().set("On");
                client.options.keyUp.setDown(true);
            });
            context.waitTicks(7);
            context.runOnClient(client -> {
                if (client.gameRenderer.mainCamera().position().distanceToSqr(client.player.getEyePosition()) < 2)
                    throw new AssertionError("The detached camera did not move independently");
                client.options.keyUp.setDown(false);
                VibeFabric.MODULES.visuals.freecam.enabled().set("Off");
            });
            context.runOnClient(client -> {
                var outline = client.getShaderManager().getPostChain(dev.vibe.fabric.render.ShaderEsp.CHAIN,
                        java.util.Set.of(net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGET_ID,
                                net.minecraft.client.renderer.LevelTargetBundle.ENTITY_OUTLINE_TARGET_ID));
                if (outline == null) throw new AssertionError("Vibe Shader ESP post effect was unavailable");
                long window = client.getWindow().handle();
                var left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
                var right = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT, 0);
                client.mouseHandler.onButton(window, left, InputConstants.PRESS);
                client.mouseHandler.onButton(window, left, InputConstants.RELEASE);
                client.mouseHandler.onButton(window, right, InputConstants.PRESS);
                client.mouseHandler.onButton(window, right, InputConstants.RELEASE);
                if (dev.vibe.input.ClickStats.leftCps() != 1 || dev.vibe.input.ClickStats.rightCps() != 1) {
                    throw new AssertionError("Native click statistics did not count both mouse buttons");
                }
                client.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
            });
            click(context, "Vibe Tools");
            click(context, "Camera Rig");
            click(context, "Capture pose");
            if (dev.vibe.fabric.render.CameraRoute.saved().size() != 1) throw new AssertionError("Camera pose was not saved");
            click(context, "Back");
            click(context, "Back");
            context.runOnClient(client -> client.gui.screen().onClose());
            session.getServer().runCommand("kill @p");
            context.waitForScreen(net.minecraft.client.gui.screens.DeathScreen.class);
            click(context, "Explore");
            context.waitTicks(5);
            context.runOnClient(client -> {
                if (!(client.gui.screen() instanceof dev.vibe.fabric.screen.WorldTools.DeathReview) || !VibeFabric.CAMERA.flying())
                    throw new AssertionError("Death explorer did not detach the camera");
            });
            context.takeScreenshot("vibe-death-explorer");
            click(context, "Back to death screen");
            context.runOnClient(client -> {
                var world = VibeFabric.MODULES.world;
                world.respawnDelay.set("0;0");
                world.autoRespawn.enabled().set("On");
            });
            context.waitFor(client -> client.player != null && client.player.isAlive() && client.gui.screen() == null, 100);
            portedModules(context, session);
        }
    }

    private static void portedModules(ClientGameTestContext context,
            net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext session) {
        // Prepare a clean flat stone arena for live module tests
        session.getServer().runCommand("tp @p 30.5 -60 30.5 0 0");
        session.getServer().runCommand("fill 22 -61 22 40 -61 40 minecraft:stone");
        session.getServer().runCommand("fill 22 -60 22 40 -54 40 minecraft:air");
        session.getServer().runCommand("clear @p");
        context.waitTicks(10);

        // 1. Reach mixin verification
        context.runOnClient(client -> {
            double baseEntity = client.player.entityInteractionRange();
            double baseBlock = client.player.blockInteractionRange();
            var rv = VibeFabric.MODULES.combat.reachAndVelocity;
            rv.reachExtension.set("1.5;1.5");
            rv.blockReachExtension.set("2.0;2.0");
            rv.reach.enabled().set("On");
            rv.tick(client);
            if (Math.abs(client.player.entityInteractionRange() - (baseEntity + 1.5)) > 0.05)
                throw new AssertionError("Reach did not extend entityInteractionRange: " + client.player.entityInteractionRange());
            if (Math.abs(client.player.blockInteractionRange() - (baseBlock + 2.0)) > 0.05)
                throw new AssertionError("Reach did not extend blockInteractionRange: " + client.player.blockInteractionRange());
            rv.reach.enabled().set("Off");
        });

        // 2. Step mixin verification
        context.runOnClient(client -> {
            var step = VibeFabric.MODULES.movement.step;
            step.mode.set("Vanilla");
            step.height.set("1.5");
            step.module.enabled().set("On");
            if (Math.abs(client.player.maxUpStep() - 1.5f) > 0.01f)
                throw new AssertionError("Step Vanilla did not update maxUpStep: " + client.player.maxUpStep());
            step.module.enabled().set("Off");
        });

        // 3. Velocity mixin verification (Cancel + Normal 50%)
        context.runOnClient(client -> {
            var rv = VibeFabric.MODULES.combat.reachAndVelocity;
            client.player.setDeltaMovement(0, 0, 0);
            rv.velocityModes.set("Cancel");
            rv.velocity.enabled().set("On");
            client.getConnection().handleSetEntityMotion(
                    new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(
                            client.player.getId(), new net.minecraft.world.phys.Vec3(1.0, 0.8, 0.0)));
            if (client.player.getDeltaMovement().lengthSqr() > 1e-4)
                throw new AssertionError("Velocity Cancel did not block knockback: " + client.player.getDeltaMovement());
            rv.velocityModes.set("Normal");
            rv.horizontal.set("50");
            rv.vertical.set("50");
            client.getConnection().handleSetEntityMotion(
                    new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(
                            client.player.getId(), new net.minecraft.world.phys.Vec3(1.0, 0.8, 0.0)));
            var v = client.player.getDeltaMovement();
            if (Math.abs(v.x - 0.5) > 0.05 || Math.abs(v.y - 0.4) > 0.05)
                throw new AssertionError("Velocity Normal 50% did not scale knockback: " + v);
            client.player.setDeltaMovement(0, 0, 0);
            rv.velocity.enabled().set("Off");
        });

        // 4. Fly verification
        context.runOnClient(client -> {
            var fly = VibeFabric.MODULES.movement.fly;
            fly.mode.set("Basic");
            fly.module.enabled().set("On");
        });
        context.waitTicks(4);
        context.runOnClient(client -> {
            if (!client.player.getAbilities().flying)
                throw new AssertionError("Fly Basic did not enable player flying");
            VibeFabric.MODULES.movement.fly.module.enabled().set("Off");
        });
        context.waitTicks(3);
        context.runOnClient(client -> {
            if (client.player.getAbilities().flying)
                throw new AssertionError("Fly disable did not restore flying state");
        });

        // 5. NoFall + AntiAim verification
        context.runOnClient(client -> {
            var noFall = VibeFabric.MODULES.movement.noFall;
            noFall.mode.set("No Ground");
            noFall.module.enabled().set("On");
            if (noFall.packetOnGround(client.player, true))
                throw new AssertionError("NoFall No Ground did not spoof false");
            noFall.mode.set("Always On Ground");
            if (!noFall.packetOnGround(client.player, false))
                throw new AssertionError("NoFall Always On Ground did not spoof true");
            noFall.module.enabled().set("Off");

            client.player.setYRot(0f);
            client.player.setXRot(5f);
            var antiAim = VibeFabric.MODULES.movement.antiAim;
            antiAim.yaw.set("Backwards");
            antiAim.pitch.set("Down");
            antiAim.module.enabled().set("On");
        });
        context.waitTicks(3);
        context.runOnClient(client -> {
            var sent = MoveFix.angles(client.player);
            if (Math.abs(sent.pitch() - 90f) > 1f || Math.abs(client.player.getXRot() - 5f) > 0.1f)
                throw new AssertionError("AntiAim did not apply silent MoveFix pitch (sent=" + sent + ", local=" + client.player.getXRot() + ")");
            VibeFabric.MODULES.movement.antiAim.module.enabled().set("Off");
        });
        context.waitTicks(2);

        // 6. Teleport verification
        session.getServer().runCommand("setblock 30 -60 36 minecraft:stone");
        context.waitFor(client -> client.level.getBlockState(new net.minecraft.core.BlockPos(30, -60, 36))
                .is(net.minecraft.world.level.block.Blocks.STONE), 80);
        context.runOnClient(client -> {
            client.player.setYRot(0f);
            client.player.setXRot(12f);
            VibeFabric.MODULES.movement.teleport.cooldown.set("100");
            if (!VibeFabric.MODULES.movement.teleport.activate(client))
                throw new AssertionError("Teleport failed to teleport onto visible stone block");
            if (client.player.getZ() < 35.0)
                throw new AssertionError("Teleport did not move player onto destination block: " + client.player.position());
        });
        session.getServer().runCommand("setblock 30 -60 36 minecraft:air");
        session.getServer().runCommand("tp @p 30.5 -60 30.5 0 0");
        context.waitTicks(6);

        // 7. Killaura + Targets live combat verification
        session.getServer().runCommand("tp @p 30.5 -60 30.5 0 25");
        session.getServer().runCommand("summon minecraft:pig 30.5 -60 32.8 {NoAI:1b,CustomName:'\"VibeTarget\"'}");
        context.waitFor(client -> client.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                && hit.getEntity() instanceof net.minecraft.world.entity.animal.pig.Pig, 80);
        context.runOnClient(client -> {
            VibeFabric.MODULES.targets.animals.set("On");
            var ka = VibeFabric.MODULES.combat.killAura;
            ka.normalCps.set("15;15");
            ka.module.enabled().set("On");
        });
        context.waitFor(client -> {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.animal.pig.Pig pig && pig.getHealth() < pig.getMaxHealth()) return true;
            }
            return false;
        }, 80);
        context.runOnClient(client -> VibeFabric.MODULES.combat.killAura.module.enabled().set("Off"));
        context.waitTicks(3);

        // 8. AimAssist live camera-turn verification
        session.getServer().runCommand("tp @p 30.5 -60 30.5 40 0");
        context.waitTicks(4);
        float yawBeforeAim = context.computeOnClient(client -> {
            var aa = VibeFabric.MODULES.combat.aimAssist;
            aa.requireMouseDown.set("Off");
            aa.distance.set("6.0");
            aa.horizontalSpeed.set("10.0");
            aa.throughWalls.set("On");
            aa.module.enabled().set("On");
            return client.player.getYRot();
        });
        context.waitTicks(6);
        context.runOnClient(client -> {
            float yawAfter = client.player.getYRot();
            if (Math.abs(yawAfter - yawBeforeAim) < 2.0f)
                throw new AssertionError("AimAssist did not rotate toward target (before=" + yawBeforeAim + ", after=" + yawAfter + ")");
            VibeFabric.MODULES.combat.aimAssist.module.enabled().set("Off");
            VibeFabric.MODULES.targets.animals.set("Off");
        });
        session.getServer().runCommand("kill @e[type=minecraft:pig]");
        context.waitTicks(4);

        // 9. Block In live block placement verification
        session.getServer().runCommand("tp @p 30.5 -60 30.5 0 0");
        session.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:cobblestone 64");
        context.waitFor(client -> client.player.getInventory().getItem(0).is(net.minecraft.world.item.Items.COBBLESTONE), 80);
        context.runOnClient(client -> {
            var bi = VibeFabric.MODULES.world.scaffoldAndBlockIn;
            bi.biDelay.set("0");
            bi.biRotSpeed.set("180");
            bi.blockIn.enabled().set("On");
        });
        context.waitFor(client -> {
            var base = client.player.blockPosition();
            int placed = 0;
            for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                if (client.level.getBlockState(base.relative(dir)).is(net.minecraft.world.level.block.Blocks.COBBLESTONE)) placed++;
            }
            return placed > 0;
        }, 100);
        context.runOnClient(client -> VibeFabric.MODULES.world.scaffoldAndBlockIn.blockIn.enabled().set("Off"));
        session.getServer().runCommand("fill 28 -60 28 33 -55 33 minecraft:air");
        context.waitTicks(4);

        // 10. AutoTool live hotbar tool selection verification
        session.getServer().runCommand("setblock 30 -59 32 minecraft:stone");
        session.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:stick");
        session.getServer().runCommand("item replace entity @p hotbar.3 with minecraft:diamond_pickaxe");
        context.waitFor(client -> client.player.getInventory().getItem(3).is(net.minecraft.world.item.Items.DIAMOND_PICKAXE)
                && client.level.getBlockState(new net.minecraft.core.BlockPos(30, -59, 32)).is(net.minecraft.world.level.block.Blocks.STONE), 80);
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(0);
            client.player.setYRot(0f);
            client.player.setXRot(0f);
            var at = VibeFabric.MODULES.world.autoToolAndWater;
            at.startDelay.set("0;0");
            at.toolSwitching.mode.setValue("Basic");
            at.autoTool.enabled().set("On");
            client.options.keyAttack.setDown(true);
        });
        context.waitFor(client -> client.player.getInventory().getSelectedSlot() == 3, 80);
        context.runOnClient(client -> {
            client.options.keyAttack.setDown(false);
            VibeFabric.MODULES.world.autoToolAndWater.autoTool.enabled().set("Off");
        });
        session.getServer().runCommand("setblock 30 -59 32 minecraft:air");
        context.waitTicks(4);

        // 11. ChestStealer live container looting verification
        session.getServer().runCommand("setblock 30 -60 32 minecraft:chest");
        session.getServer().runCommand("item replace block 30 -60 32 container.0 with minecraft:diamond_sword");
        context.waitFor(client -> client.level.getBlockEntity(new net.minecraft.core.BlockPos(30, -60, 32)) instanceof ChestBlockEntity, 80);
        context.runOnClient(client -> {
            var inv = VibeFabric.MODULES.world.inventory;
            inv.csStartDelay.set("0;0");
            inv.csStealDelay.set("0;0");
            inv.csCloseDelay.set("0;0");
            inv.csAutoClose.set("On");
            inv.csTitleCheck.set("On");
            inv.chestStealer.enabled().set("On");
            var hit = new net.minecraft.world.phys.BlockHitResult(
                    new net.minecraft.world.phys.Vec3(30.5, -59.5, 32.0),
                    net.minecraft.core.Direction.NORTH,
                    new net.minecraft.core.BlockPos(30, -60, 32), false);
            client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        });
        context.waitFor(client -> {
            for (int i = 0; i < 36; i++) {
                if (client.player.getInventory().getItem(i).is(net.minecraft.world.item.Items.DIAMOND_SWORD)) return true;
            }
            return false;
        }, 120);
        context.runOnClient(client -> {
            VibeFabric.MODULES.world.inventory.chestStealer.enabled().set("Off");
            if (client.gui.screen() != null) client.gui.screen().onClose();
        });
        context.waitTicks(4);

        // 12. Flag Detector + Statistics & Config Editor screens verification
        context.runOnClient(client -> VibeFabric.MODULES.client.flagDetector.enabled().set("On"));
        context.waitTicks(22);
        session.getServer().runCommand("tp @p 30.8 -60 30.5");
        context.waitTicks(4);
        context.runOnClient(client -> {
            VibeFabric.MODULES.client.flagDetector.enabled().set("Off");
            client.gui.setScreen(dev.vibe.fabric.screen.ToolScreen.statisticsScreen(null));
        });
        context.waitTicks(2);
        context.runOnClient(client -> client.gui.setScreen(dev.vibe.fabric.screen.ToolScreen.profilesScreen(null)));
        context.waitTicks(2);
        context.runOnClient(client -> client.gui.setScreen(null));

        // 13. Live tick & render soak across all remaining newly ported modules (zero crashes/NPEs)
        var soak = java.util.List.of(
                VibeFabric.MODULES.movement.speed.module,
                VibeFabric.MODULES.movement.longJump.module,
                VibeFabric.MODULES.movement.antiVoid.module,
                VibeFabric.MODULES.movement.jesus.module,
                VibeFabric.MODULES.movement.phase.module,
                VibeFabric.MODULES.movement.autoWalk.module,
                VibeFabric.MODULES.movement.antiAfk.module,
                VibeFabric.MODULES.movement.targetStrafe.module,
                VibeFabric.MODULES.combat.critAndReset.criticals,
                VibeFabric.MODULES.combat.critAndReset.wtap,
                VibeFabric.MODULES.combat.critAndReset.sprintReset,
                VibeFabric.MODULES.combat.leftClicker.module,
                VibeFabric.MODULES.combat.projectiles.antiFireball,
                VibeFabric.MODULES.combat.projectiles.bowAimbot,
                VibeFabric.MODULES.combat.projectiles.projectileAura,
                VibeFabric.MODULES.combat.projectiles.projectileDodge,
                VibeFabric.MODULES.combat.projectiles.pearlCatcher,
                VibeFabric.MODULES.combat.buffAndPicken.autoBuff,
                VibeFabric.MODULES.combat.buffAndPicken.pickenSwitch,
                VibeFabric.MODULES.combat.backtrack.module,
                VibeFabric.MODULES.combat.network.tickBase,
                VibeFabric.MODULES.combat.network.timerRange,
                VibeFabric.MODULES.world.autoToolAndWater.autoWater,
                VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold,
                VibeFabric.MODULES.world.bed.bedAura,
                VibeFabric.MODULES.world.bed.bedDefender,
                VibeFabric.MODULES.world.inventory.inventoryManager,
                VibeFabric.MODULES.world.inventory.crafter,
                VibeFabric.MODULES.world.noteBot.module,
                VibeFabric.MODULES.client.music,
                VibeFabric.MODULES.client.disabler,
                VibeFabric.MODULES.client.blur,
                VibeFabric.MODULES.client.debug,
                VibeFabric.MODULES.client.qol,
                VibeFabric.MODULES.client.shopSaver,
                VibeFabric.MODULES.client.joinClaim,
                VibeFabric.MODULES.client.rawMouseInput,
                VibeFabric.MODULES.client.hud,
                VibeFabric.MODULES.client.chatter
        );
        context.runOnClient(client -> {
            for (var m : soak) m.enabled().set("On");
        });
        context.waitTicks(12);
        context.runOnClient(client -> {
            for (var m : soak) m.enabled().set("Off");
        });
        context.waitTicks(3);

        // 14. Chat commands, JSON config profiles, and seasonal Easter Eggs live in-world
        commandsConfigAndEaster(context);
    }

    private static void commandsConfigAndEaster(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var screen = new net.minecraft.client.gui.screens.ChatScreen("", false);
            client.gui.setScreen(screen);
            var input = screen.children().stream()
                    .filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                    .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
            boolean suggestions = client.options.autoSuggestions().get();
            client.options.autoSuggestions().set(true);
            try {
                input.setValue(".t a");
                var tab = new KeyEvent(InputConstants.KEY_TAB, 0, 0, false);
                screen.keyPressed(tab);
                String first = input.getValue();
                screen.keyPressed(tab);
                if (first.equals(".t a") || !input.getValue().startsWith(".t a") || first.equals(input.getValue())) {
                    throw new AssertionError("Native Tab did not cycle Vibe completions: " + first + " -> " + input.getValue());
                }
                input.setValue(".help");
                screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
                if (!client.gui.hud.getChat().getRecentChat().contains(".help")) {
                    throw new AssertionError("Local command missing from vanilla sent-chat history");
                }
            } finally {
                client.options.autoSuggestions().set(suggestions);
                client.gui.setScreen(null);
            }
        });
        // Local dot-commands (.toggle, .pos, .pos1, .pos2, .target, direct module setting, .config, tab suggestions)
        context.runOnClient(client -> {
            var cmds = VibeFabric.COMMANDS;
            if (cmds.suggestions(".co").isEmpty()) throw new AssertionError("Expected .config tab suggestions");
            if (cmds.suggestions(".e ").isEmpty()) throw new AssertionError("Expected .e tab suggestions");
            if (cmds.suggestions(".e").contains(".e")) throw new AssertionError("The Easter egg command was exposed");
            var oldSprintKey = VibeFabric.moduleKey(VibeFabric.MODULES.sprint);
            var legacyBinds = com.google.gson.JsonParser.parseString(
                    "{\"modules\":[{\"id\":\"sprint\",\"key\":44}]}").getAsJsonObject();
            try {
                if (!VibeFabric.loadOnlineProfile("smoke-binds", legacyBinds, true, false)
                        || !VibeFabric.moduleKey(VibeFabric.MODULES.sprint).getName().equals("key.keyboard.z")) {
                    throw new AssertionError("Loading Legacy keybinds did not update the live key mapping");
                }
            } finally {
                VibeFabric.setModuleKey(VibeFabric.MODULES.sprint, oldSprintKey);
            }
            boolean wasSprint = VibeFabric.MODULES.sprint.active();
            if (!cmds.execute(".t sprint")) throw new AssertionError(".t sprint not handled");
            if (VibeFabric.MODULES.sprint.active() == wasSprint) throw new AssertionError(".t sprint did not toggle Sprint");
            cmds.execute(".t sprint");

            cmds.execute(".pos 11 72 -22");
            if (VibeFabric.MODULES.movement.autoWalk.posX.number() != 11
                    || VibeFabric.MODULES.movement.autoWalk.posY.number() != 72
                    || VibeFabric.MODULES.movement.autoWalk.posZ.number() != -22) {
                throw new AssertionError(".pos did not set AutoWalk coordinates");
            }
            cmds.execute(".pos1 1 64 2");
            cmds.execute(".pos2 5 70 8");
            if (VibeFabric.MODULES.targets.pos1X.number() != 1 || VibeFabric.MODULES.targets.pos2Z.number() != 8) {
                throw new AssertionError(".pos1/.pos2 did not set Targets corners");
            }
            cmds.execute(".step Height 1.5");
            if (Math.abs(VibeFabric.MODULES.movement.step.height.decimal() - 1.5) > 1e-4) {
                throw new AssertionError("Direct setting command .step Height 1.5 failed");
            }
            cmds.execute(".target add SmokeTarget");
            if (!VibeFabric.TARGETS.isPriority("SmokeTarget")) throw new AssertionError(".target add failed");
            cmds.execute(".target remove SmokeTarget");
            if (VibeFabric.TARGETS.isPriority("SmokeTarget")) throw new AssertionError(".target remove failed");

            cmds.execute(".config save smoke-profile");
            cmds.execute(".config rename smoke-profile smoke-renamed");
            cmds.execute(".config load smoke-renamed");
            cmds.execute(".config delete smoke-renamed");
        });
        context.waitTicks(2);

        // Seasonal Easter Eggs (.e halloween, christmas, newyear, console, PirateToken, off)
        context.runOnClient(client -> VibeFabric.COMMANDS.execute(".e halloween"));
        context.waitTicks(3);
        context.runOnClient(client -> {
            var events = dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE;
            if (!events.halloween())
                throw new AssertionError(".e halloween did not activate Halloween");
            var originalCamera = client.options.getCameraType();
            try {
                client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                if (!events.shouldRenderPumpkin(client)) throw new AssertionError("Halloween mask missing in first person");
                client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                if (events.shouldRenderPumpkin(client)) throw new AssertionError("Halloween mask active in third person");
            } finally {
                client.options.setCameraType(originalCamera);
            }
            VibeFabric.COMMANDS.execute(".e christmas");
        });
        context.waitTicks(3);
        context.runOnClient(client -> {
            if (!dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.christmas())
                throw new AssertionError(".e christmas did not activate Christmas");
            if (!client.player.getSkin().body().texturePath().getPath().contains("santaclaus"))
                throw new AssertionError("Christmas did not apply santaclaus skin to local player");
            var weather = new net.minecraft.client.renderer.state.level.WeatherRenderState();
            var renderer = new net.minecraft.client.renderer.WeatherEffectRenderer();
            renderer.extractRenderState(client.level, 0, client.player.getEyePosition(), weather);
            if (weather.snowColumns.isEmpty() || !weather.rainColumns.isEmpty())
                throw new AssertionError("Christmas did not use native snow precipitation");
            VibeFabric.COMMANDS.execute(".e newyear");
        });
        context.waitTicks(4);
        context.runOnClient(client -> {
            VibeFabric.COMMANDS.execute(".e console");
        });
        context.waitTicks(3);
        context.runOnClient(client -> {
            VibeFabric.COMMANDS.execute(".e PirateToken");
        });
        context.waitTicks(5);
        context.runOnClient(client -> {
            VibeFabric.COMMANDS.execute(".e off");
            if (dev.vibe.fabric.easter.FabricEasterEggs.INSTANCE.pirateTokenActive())
                throw new AssertionError(".e off did not stop PirateToken");
        });
        context.waitTicks(2);
    }
    private static void boardGames(ClientGameTestContext context) {
        var games = VibeFabric.MODULES.boardGames;
        var modules = games.launchers();
        var moves = java.util.List.of("e4", "b2", "4");
        for (int i = 0; i < modules.size(); i++) {
            var module = modules.get(i);
            var game = games.forModule(module);
            String move = moves.get(i);
            context.runOnClient(client -> client.gui.setScreen(
                    new dev.vibe.fabric.screen.BoardGameScreen(client.gui.screen(), game)));
            if (i == 0) context.takeScreenshot("vibe-games-lobby");
            context.runOnClient(client -> {
                game.startRobot(true);
                if (!game.play(move)) throw new AssertionError("Legacy game rejected opening move " + move);
            });
            context.takeScreenshot("vibe-game-" + game.getType().getWireName());
            context.runOnClient(client -> {
                game.cancel();
                client.gui.screen().onClose();
            });
        }
    }

    private static void inventoryHighlight(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            var server = session.getServer();
            server.runCommand("clear @p");
            server.runCommand("item replace entity @p inventory.0 with minecraft:crossbow");
            server.runCommand("item replace entity @p inventory.1 with minecraft:sand");
            server.runCommand("item replace entity @p inventory.2 with minecraft:oak_planks");
            server.runCommand("item replace entity @p inventory.3 with minecraft:bow");
            server.runCommand("item replace entity @p inventory.4 with minecraft:crossbow");
            server.runCommand("item replace entity @p armor.feet with minecraft:diamond_boots");
            server.runCommand("item replace entity @p weapon.offhand with minecraft:shield");
            context.waitFor(c -> c.player.inventoryMenu.getSlot(13).getItem().is(Items.CROSSBOW)
                    && c.player.inventoryMenu.getSlot(45).getItem().is(Items.SHIELD), 100);
            context.runOnClient(c -> {
                var layout = new InventorySlots<>(Type::repeatable);
                layout.set(0, Type.BLOCK);
                layout.set(1, Type.SAND);
                layout.set(2, Type.CROSSBOW);
                layout.set(3, Type.BOW);
                layout.set(39, Type.BOOTS);
                layout.set(InventorySlots.OFFHAND, Type.SHIELD);
                VibeFabric.MODULES.inventoryEditor.save(layout);
                var inventory = VibeFabric.MODULES.world.inventory;
                inventory.imDropDuplicates.set("On");
                var plan = inventory.inventoryPlan(c.player);
                if (!plan.correct().equals(java.util.Set.of(8, 45)) || !plan.drops().equals(java.util.List.of(13))
                        || plan.moves().stream().noneMatch(move -> move.source() == 9 && move.destination() == 38)
                        || plan.moves().stream().noneMatch(move -> move.source() == 10 && move.destination() == 37)
                        || plan.moves().stream().noneMatch(move -> move.source() == 11 && move.destination() == 36)
                        || plan.moves().stream().noneMatch(move -> move.source() == 12 && move.destination() == 39))
                    throw new AssertionError("Crossbow and overlapping block assignments were incorrect: " + plan);
                var settings = new java.util.Properties();
                settings.setProperty("hud.custom_guis.shown", "On");
                settings.setProperty("hud.custom_guis.Custom GUIs Inventory Highlight", "On");
                settings.setProperty("hud.custom_guis.Custom GUIs Inventory Scale", "150");
                settings.setProperty("hud.notifications.shown", "Off");
                VibeFabric.HUD.load(settings);
                c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player));
                c.gui.toastManager().clear();
            });
            context.waitTicks(8);
            context.takeScreenshot("vibe-inventory-crossbow-plan");
            hoverInventorySlot(context, 9);
            context.runOnClient(FabricSmokeTest::pressInventoryMouse);
            context.waitFor(c -> c.player.inventoryMenu.getCarried().is(Items.CROSSBOW), 60);
            context.runOnClient(c -> {
                var plan = VibeFabric.MODULES.world.inventory.inventoryPlan(c.player, c.player.inventoryMenu.getCarried());
                if (!plan.correct().containsAll(java.util.Set.of(8, 45)) || !plan.drops().contains(13)
                        || plan.moves().stream().noneMatch(move -> move.source() == -1 && move.destination() == 38))
                    throw new AssertionError("Held crossbow lost its assignment or other slot highlights: " + plan);
            });
            hoverInventorySlot(context, 24);
            context.takeScreenshot("vibe-inventory-held-crossbow");
            hoverInventorySlot(context, 38);
            context.runOnClient(FabricSmokeTest::pressInventoryMouse);
            context.waitFor(c -> c.player.inventoryMenu.getCarried().isEmpty() && c.player.inventoryMenu.getSlot(38).getItem().is(Items.CROSSBOW), 60);
            hoverInventorySlot(context, 13);
            context.runOnClient(FabricSmokeTest::pressInventoryMouse);
            context.waitFor(c -> c.player.inventoryMenu.getCarried().is(Items.CROSSBOW), 60);
            context.runOnClient(c -> {
                var plan = VibeFabric.MODULES.world.inventory.inventoryPlan(c.player, c.player.inventoryMenu.getCarried());
                if (!plan.correct().contains(38) || !plan.drops().contains(-1))
                    throw new AssertionError("Held duplicate crossbow was not marked for dropping: " + plan);
            });
            hoverInventorySlot(context, 25);
            context.takeScreenshot("vibe-inventory-held-duplicate");
            hoverInventorySlot(context, 13);
            context.runOnClient(FabricSmokeTest::pressInventoryMouse);
            context.waitFor(c -> c.player.inventoryMenu.getCarried().isEmpty(), 60);
            context.runOnClient(c -> {
                var inventory = VibeFabric.MODULES.world.inventory;
                inventory.imStartDelay.set("0;0");
                inventory.imDelay.set("0;0");
                inventory.inventoryManager.enabled().set("On");
            });
            context.waitFor(c -> c.player.inventoryMenu.getSlot(36).getItem().is(Items.OAK_PLANKS)
                    && c.player.inventoryMenu.getSlot(37).getItem().is(Items.SAND)
                    && c.player.inventoryMenu.getSlot(38).getItem().is(Items.CROSSBOW)
                    && c.player.inventoryMenu.getSlot(39).getItem().is(Items.BOW)
                    && !c.player.inventoryMenu.getSlot(13).hasItem(), 120);
            context.runOnClient(c -> {
                VibeFabric.MODULES.world.inventory.inventoryManager.enabled().set("Off");
                c.gui.screen().onClose();
            });
            server.runCommand("item replace entity @p hotbar.0 with minecraft:sand");
            server.runCommand("item replace entity @p inventory.1 with minecraft:oak_planks");
            context.waitFor(c -> c.player.inventoryMenu.getSlot(36).getItem().is(Items.SAND)
                    && c.player.inventoryMenu.getSlot(10).getItem().is(Items.OAK_PLANKS), 100);
            context.runOnClient(c -> {
                var editor = VibeFabric.MODULES.inventoryEditor;
                var layout = editor.layout();
                layout.set(40, Type.SAND);
                editor.save(layout);
                var plan = VibeFabric.MODULES.world.inventory.inventoryPlan(c.player);
                if (plan.correct().contains(36) || !plan.drops().contains(37)
                        || plan.moves().stream().noneMatch(move -> move.source() == 10 && move.destination() == 36 && !move.reverse()))
                    throw new AssertionError("Generic block assignment ignored the sand drop-bin rule: " + plan);
            });
            inventoryWithoutOffhand(context, server);
            inventoryCursorRecovery(context, server);
        }
    }

    private static void inventoryCursorRecovery(ClientGameTestContext context,
                                                net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
        // Let the server finish closing the previous chest before replacing inventory slots.
        context.waitTicks(6);
        server.runCommand("tp @p 30.5 -60 24.5 0 0");
        context.waitFor(c -> c.player.getZ() == 24.5, 100);
        server.runCommand("clear @p");
        server.runCommand("item replace entity @p inventory.0 with minecraft:iron_ingot 3");
        server.runCommand("item replace entity @p inventory.1 with minecraft:gold_ingot");
        for (int i = 0; i < 9; i++) server.runCommand("item replace entity @p hotbar." + i + " with minecraft:cobblestone");
        context.waitFor(c -> c.player.inventoryMenu.getSlot(9).getItem().is(Items.IRON_INGOT)
                && c.player.inventoryMenu.getSlot(10).getItem().is(Items.GOLD_INGOT)
                && c.player.inventoryMenu.getSlot(44).getItem().is(Items.COBBLESTONE), 100);
        context.runOnClient(c -> {
            var layout = new InventorySlots<>(Type::repeatable);
            layout.set(0, Type.SWORD);
            for (int i = 1; i < 36; i++) if (i != 9 && i != 10) layout.set(i, Type.IGNORE);
            layout.set(11, Type.BARRIER);
            VibeFabric.MODULES.inventoryEditor.save(layout);
            c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player));
        });
        hoverInventorySlot(context, 9);
        context.runOnClient(FabricSmokeTest::pressInventoryMouse);
        context.waitFor(c -> c.player.inventoryMenu.getCarried().is(Items.IRON_INGOT), 60);
        server.runCommand("summon minecraft:item 30.5 -59.8 24.5 {Item:{id:\"minecraft:diamond_sword\",count:1}}");
        context.waitFor(c -> c.player.inventoryMenu.getSlot(9).getItem().is(Items.DIAMOND_SWORD), 100);
        context.runOnClient(c -> VibeFabric.MODULES.world.inventory.inventoryManager.enabled().set("On"));
        context.waitTicks(8);
        context.runOnClient(c -> {
            var menu = c.player.inventoryMenu;
            if (!menu.getCarried().is(Items.IRON_INGOT) || menu.getCarried().getCount() != 3 || menu.getSlot(11).hasItem())
                throw new AssertionError("Cursor recovery overwrote a slot or lost the held stack");
        });
        server.runCommand("item replace entity @p inventory.1 with minecraft:iron_ingot 4");
        context.waitFor(c -> c.player.inventoryMenu.getCarried().isEmpty()
                && c.player.inventoryMenu.getSlot(10).getItem().is(Items.IRON_INGOT)
                && c.player.inventoryMenu.getSlot(10).getItem().getCount() == 7
                && c.player.inventoryMenu.getSlot(36).getItem().is(Items.DIAMOND_SWORD), 120);
        context.runOnClient(c -> {
            VibeFabric.MODULES.world.inventory.inventoryManager.enabled().set("Off");
            c.gui.screen().onClose();
        });
    }

    private static void inventoryWithoutOffhand(ClientGameTestContext context,
                                                net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
        var chest = new net.minecraft.core.BlockPos(30, -60, 32);
        server.runCommand("tp @p 30.5 -60 30.5 0 0");
        server.runCommand("setblock 30 -60 32 minecraft:chest");
        server.runCommand("item replace block 30 -60 32 container.0 with minecraft:diamond");
        context.waitFor(c -> c.level.getBlockEntity(chest) instanceof ChestBlockEntity, 100);
        context.runOnClient(c -> {
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(chest),
                    net.minecraft.core.Direction.NORTH, chest, false);
            c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        });
        context.waitForScreen(net.minecraft.client.gui.screens.inventory.ContainerScreen.class);
        var offhand = context.computeOnClient(c -> c.player.inventoryMenu.slots.removeLast());
        try {
            // A 1.8 player inventory has no offhand slot, even while a chest is open.
            context.waitTicks(4);
            context.runOnClient(c -> {
                var inventory = VibeFabric.MODULES.world.inventory;
                var plan = inventory.inventoryPlan(c.player);
                if (!plan.correct().contains(8) || plan.moves().stream().noneMatch(move -> move.destination() == 36)
                        || plan.correct().contains(offhand.index)
                        || plan.moves().stream().anyMatch(move -> move.source() == offhand.index || move.destination() == offhand.index))
                    throw new AssertionError("Inventory plan without an offhand slot was incorrect: " + plan);
                inventory.csStartDelay.set("0;0");
                inventory.csStealDelay.set("0;0");
                inventory.csAutoClose.set("Off");
                inventory.csSmart.set("On");
                inventory.chestStealer.enabled().set("On");
            });
            context.waitFor(c -> c.player.getInventory().countItem(Items.DIAMOND) == 1, 100);
        } finally {
            context.runOnClient(c -> {
                c.player.inventoryMenu.slots.add(offhand);
                VibeFabric.MODULES.world.inventory.chestStealer.enabled().set("Off");
                c.gui.screen().onClose();
            });
        }
    }

    private static void hoverInventorySlot(ClientGameTestContext context, int index) {
        context.runOnClient(c -> {
            var widget = c.gui.screen().children().stream()
                    .filter(net.minecraft.client.gui.components.inventory.SlotGroup.class::isInstance)
                    .map(net.minecraft.client.gui.components.inventory.SlotGroup.class::cast)
                    .flatMap(group -> group.children().stream()).filter(w -> w.slot().index == index)
                    .findFirst().orElseThrow();
            c.setLastInputType(InputType.MOUSE);
            moveScaledInventory(c, widget.getX() + 9, widget.getY() + 9);
        });
        context.waitTicks(3);
    }

    private static void inventoryPlanAndTrap(ClientGameTestContext context) {
        context.runOnClient(c -> c.gui.setScreen(new AccountsScreen(c.gui.screen())));
        click(context, "Cookie folder");
        context.waitTicks(15);
        context.takeScreenshot("vibe-cookie-import");
        click(context, "Back");
        click(context, "Back");
        context.waitForScreen(VibeHome.class);
        context.runOnClient(c -> {
            VibeFabric.MODULES.theme.set("Lavalamp");
            c.gui.setScreen(new ClickGui(c.gui.screen()));
        });
        setInput(context, "AutoTrap");
        context.waitTicks(20);
        context.takeScreenshot("vibe-lavalamp-search");
        context.runOnClient(c -> c.gui.screen().onClose());
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            var server = session.getServer();
            server.runCommand("fill 28 -61 29 32 -61 34 minecraft:stone");
            server.runCommand("tp @p 30.5 -60 30.5 0 0");
            server.runCommand("item replace entity @p hotbar.0 with minecraft:cobweb 16");
            context.waitFor(c -> c.player.getX() == 30.5 && c.player.getMainHandItem().is(Items.COBWEB), 120);
            context.runOnClient(c -> {
                var dummy = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "TrapPreview"));
                dummy.setId(264015);
                dummy.setPos(30.5, -60, 32.5);
                c.level.addEntity(dummy);
                var trap = VibeFabric.MODULES.world.autoTrap;
                trap.noRotation.set("On");
                trap.piercing.set("On");
                trap.startDelay.set("0;0");
                trap.placeDelay.set("1000;1000");
                trap.module.enabled().set("On");
                c.mouseHandler.grabMouse();
            });
            context.waitTicks(4);
            var destination = new net.minecraft.core.BlockPos(30, -60, 32);
            context.runOnClient(c -> {
                if (!c.level.getBlockState(destination).isAir() || MoveFix.hasOtherRotationOwner("test"))
                    throw new AssertionError("AutoTrap acted while no supporting block face was under the crosshair");
                c.player.setXRot((float)Math.toDegrees(Math.atan2(c.player.getEyeY() + 60, 1.53)));
            });
            context.waitFor(c -> c.level.getBlockState(destination).is(net.minecraft.world.level.block.Blocks.COBWEB), 100);
            context.runOnClient(c -> {
                if (MoveFix.hasOtherRotationOwner("test") || c.player.getYRot() != 0
                        || Math.abs(c.player.getXRot() - Math.toDegrees(Math.atan2(c.player.getEyeY() + 60, 1.53))) > .01)
                    throw new AssertionError("No Rotation changed AutoTrap's look angles");
                VibeFabric.MODULES.world.autoTrap.module.enabled().set("Off");
            });

            server.runCommand("setblock 30 -60 32 minecraft:air");
            server.runCommand("setblock 30 -60 33 minecraft:stone");
            server.runCommand("tp @p 30.05 -60 30.5 0 24.13");
            var wall = new net.minecraft.core.BlockPos(30, -60, 33);
            context.waitFor(c -> c.level.getBlockState(destination).isAir()
                    && c.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                    && hit.getBlockPos().equals(wall) && hit.getDirection() == net.minecraft.core.Direction.NORTH, 120);
            context.runOnClient(c -> VibeFabric.MODULES.world.autoTrap.module.enabled().set("On"));
            context.waitFor(c -> c.level.getBlockState(destination).is(net.minecraft.world.level.block.Blocks.COBWEB), 100);
            context.runOnClient(c -> {
                if (MoveFix.hasOtherRotationOwner("test") || c.player.getYRot() != 0 || Math.abs(c.player.getXRot() - 24.13f) > .01)
                    throw new AssertionError("Wall placement changed AutoTrap's look angles");
                VibeFabric.MODULES.world.autoTrap.module.enabled().set("Off");
            });

            server.runCommand("setblock 30 -60 33 minecraft:air");
            context.runOnClient(c -> {
                c.level.setBlock(wall, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                c.level.setBlock(destination, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                var dummy = (RemotePlayer)c.level.getEntity(264015);
                dummy.setPos(30.5, -60, 32.6);
                dummy.setOnGround(true);
                dummy.xo = dummy.getX();
                dummy.zo = dummy.getZ() - .35;
                c.player.setXRot((float)Math.toDegrees(Math.atan2(c.player.getEyeY() + 60, 3)));
                var eyes = c.player.getEyePosition();
                var direction = net.minecraft.world.phys.Vec3.directionFromRotation(c.player.getXRot(), c.player.getYRot());
                c.hitResult = c.level.clip(new net.minecraft.world.level.ClipContext(eyes,
                        eyes.add(direction.scale(c.player.blockInteractionRange())), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, c.player));
                var trap = VibeFabric.MODULES.world.autoTrap;
                trap.tick(c);
                trap.module.enabled().set("On");
                trap.predictMovement.set("Off");
                trap.tick(c);
                if (!c.level.getBlockState(wall).isAir()) throw new AssertionError("Trap placed ahead with prediction disabled");
                trap.predictMovement.set("On");
                trap.tick(c);
                if (!c.level.getBlockState(wall).is(net.minecraft.world.level.block.Blocks.COBWEB))
                    throw new AssertionError("Trap did not place in the predicted next block");
                trap.module.enabled().set("Off");
                var visual = VibeFabric.MODULES.visuals;
                visual.hitmarker.enabled().set("On");
                visual.hit.modes.setValue(java.util.Set.of("Comic"));
                visual.hit.comicDuration.setValue(1500d);
                visual.hit.comicWalls.setValue(true);
                c.player.setXRot(0);
                VibeFabric.VISUAL_FEEDBACK.attack(dummy);
                dummy.hurtTime = 10;
                VibeFabric.VISUAL_FEEDBACK.tick(c);
            });
            context.waitTicks(5);
            context.takeScreenshot("vibe-comic-hitmarker");
            context.runOnClient(c -> VibeFabric.MODULES.visuals.hitmarker.enabled().set("Off"));

            server.runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
            server.runCommand("item replace entity @p inventory.0 with minecraft:diamond_helmet");
            server.runCommand("item replace entity @p inventory.1 with minecraft:bread");
            server.runCommand("item replace entity @p inventory.2 with minecraft:diamond");
            server.runCommand("item replace entity @p inventory.3 with minecraft:sand");
            server.runCommand("item replace entity @p inventory.4 with minecraft:sand");
            server.runCommand("item replace entity @p armor.feet with minecraft:diamond_boots");
            server.runCommand("item replace entity @p weapon.offhand with minecraft:shield");
            context.waitFor(c -> c.player.inventoryMenu.getSlot(13).getItem().is(Items.SAND)
                    && c.player.inventoryMenu.getSlot(45).getItem().is(Items.SHIELD), 100);
            context.runOnClient(c -> {
                var layout = new InventorySlots<>(Type::repeatable);
                layout.set(0, Type.SWORD);
                layout.set(11, Type.FOOD);
                layout.set(12, Type.IGNORE);
                layout.set(36, Type.HELMET);
                layout.set(39, Type.BOOTS);
                layout.set(InventorySlots.OFFHAND, Type.SHIELD);
                layout.set(40, Type.SAND);
                VibeFabric.MODULES.inventoryEditor.save(layout);

                var plan = VibeFabric.MODULES.world.inventory.inventoryPlan(c.player);
                if (!plan.correct().equals(java.util.Set.of(8, 36, 45)) || !plan.drops().equals(java.util.List.of(13))
                        || plan.moves().size() != 2 || plan.moves().get(0).source() != 9 || plan.moves().get(0).destination() != 5
                        || plan.moves().get(1).source() != 10 || plan.moves().get(1).destination() != 11)
                    throw new AssertionError("Unexpected inventory highlight plan: " + plan);
                var settings = new java.util.Properties();
                settings.setProperty("hud.custom_guis.shown", "On");
                settings.setProperty("hud.custom_guis.Custom GUIs Inventory Highlight", "On");
                settings.setProperty("hud.custom_guis.Custom GUIs Inventory Scale", "125");
                settings.setProperty("hud.notifications.shown", "Off");
                VibeFabric.HUD.load(settings);
                c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player));
            });
            context.waitTicks(12);
            context.runOnClient(c -> c.gui.toastManager().clear());
            context.takeScreenshot("vibe-inventory-highlight-plan");
            context.runOnClient(c -> {
                var inventory = VibeFabric.MODULES.world.inventory;
                inventory.imStartDelay.set("0;0");
                inventory.imDelay.set("0;0");
                inventory.inventoryManager.enabled().set("On");
            });
            context.waitFor(c -> {
                var menu = c.player.inventoryMenu;
                return menu.getSlot(5).getItem().is(Items.DIAMOND_HELMET)
                        && menu.getSlot(10).getItem().is(Items.DIAMOND) && menu.getSlot(11).getItem().is(Items.BREAD)
                        && menu.getSlot(12).getItem().is(Items.SAND) && !menu.getSlot(13).hasItem()
                        && menu.getCarried().isEmpty();
            }, 120);
            context.runOnClient(c -> {
                VibeFabric.MODULES.world.inventory.inventoryManager.enabled().set("Off");
                c.gui.screen().onClose();
            });
            server.runCommand("item replace entity @p inventory.5 with minecraft:wooden_sword");
            server.runCommand("item replace entity @p inventory.6 with minecraft:leather_helmet");
            server.runCommand("item replace entity @p inventory.7 with minecraft:totem_of_undying");
            server.runCommand("item replace entity @p inventory.8 with minecraft:cobweb");
            context.waitFor(c -> c.player.inventoryMenu.getSlot(17).getItem().is(Items.COBWEB), 100);
            context.runOnClient(c -> {
                var editor = VibeFabric.MODULES.inventoryEditor;
                var inventory = VibeFabric.MODULES.world.inventory;
                var layout = editor.layout();
                layout.set(1, Type.COBWEB);
                editor.save(layout);
                editor.emergencyTotem.set("On");
                editor.totemHealth.set("8");
                inventory.imDropDuplicates.set("On");
                float health = c.player.getHealth();
                c.player.setHealth(6);
                var plan = inventory.inventoryPlan(c.player);
                if (!plan.drops().containsAll(java.util.List.of(14, 15))
                        || plan.moves().stream().noneMatch(move -> move.source() == 16 && move.destination() == 45)
                        || plan.moves().stream().noneMatch(move -> move.source() == 17 && move.destination() == 37))
                    throw new AssertionError("Emergency and duplicate inventory plan: " + plan);
                c.player.setHealth(health);
                openScaledInventory(c, 150);
                c.gui.toastManager().clear();
            });
            context.waitTicks(10);
            context.takeScreenshot("vibe-inventory-duplicate-and-block-scale");
            context.runOnClient(c -> c.gui.screen().onClose());
        }
    }

    private static void cameraHud(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            context.waitTicks(10);
            context.runOnClient(c -> {
                var player = c.player;
                var camera = c.gameRenderer.mainCamera();
                var visuals = VibeFabric.MODULES.visuals;
                visuals.fastSneak.enabled().set("Off");
                player.setPose(Pose.STANDING);
                camera.tick();
                camera.update(DeltaTracker.ONE);
                player.setPose(Pose.CROUCHING);
                camera.update(DeltaTracker.ONE);
                if (Math.abs(camera.position().y - player.getEyeY()) < .05)
                    throw new AssertionError("Vanilla crouch interpolation was lost with Fast Sneak disabled");
                visuals.fastSneak.enabled().set("On");
                camera.update(DeltaTracker.ONE);
                if (Math.abs(camera.position().y - player.getEyeY()) > 1e-5)
                    throw new AssertionError("Fast Sneak did not snap to crouching eye height");
                player.setPose(Pose.STANDING);
                camera.update(DeltaTracker.ONE);
                if (Math.abs(camera.position().y - player.getEyeY()) > 1e-5)
                    throw new AssertionError("Fast Sneak did not snap to standing eye height");

                visuals.crosshair.enabled().set("On");
                var hair = visuals.hair;
                hair.style.setValue("Cross Dot");
                hair.color.setValue(0xff00ff60);
                hair.rotate.setValue(true);
                hair.showReady.setValue(true);
                hair.cooldownStyle.setValue("Ring");
                hair.cooldownGlow.setValue(true);
                hair.cooldownGlowMatch.setValue(false);
                hair.cooldownGlowColor.setValue(0xffff40de);
            });
            int scale = context.computeOnClient(c -> c.getWindow().getGuiScale());
            context.waitTicks(70);
            assertReticleCenter(context.takeScreenshot("vibe-crosshair-glow-ring"), scale);
            context.runOnClient(c -> {
                var hair = VibeFabric.MODULES.visuals.hair;
                hair.cooldownStyle.setValue("Bar");
                hair.gap.setValue(0d);
                hair.thickness.setValue(2d);
                hair.outlineSize.setValue(2d);
                var window = c.getWindow();
                window.setWindowed(window.getWidth() | 1, window.getHeight() | 1);
            });
            context.waitFor(c -> c.getWindow().getWidth() % 2 == 1 && c.getWindow().getHeight() % 2 == 1, 100);
            context.waitTicks(4);
            scale = context.computeOnClient(c -> c.getWindow().getGuiScale());
            assertReticleCenter(context.takeScreenshot("vibe-crosshair-glow-bar"), scale);
        }
    }

    private static void assertReticleCenter(java.nio.file.Path screenshot, int guiScale) {
        try {
            var image = javax.imageio.ImageIO.read(screenshot.toFile());
            double cx = (image.getWidth() - 1) * .5, cy = (image.getHeight() - 1) * .5;
            int radius = 13 * guiScale;
            double sumX = 0, sumY = 0;
            int count = 0;
            for (int y = (int)Math.ceil(cy - radius); y <= cy + radius; y++) {
                for (int x = (int)Math.ceil(cx - radius); x <= cx + radius; x++) {
                    if (Math.hypot(x - cx, y - cy) > radius) continue;
                    int color = image.getRGB(x, y);
                    int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
                    if (g < 175 || g - r < 115 || g - b < 90) continue;
                    sumX += x;
                    sumY += y;
                    count++;
                }
            }
            if (count < 12 || Math.abs(sumX / count - cx) > .4 || Math.abs(sumY / count - cy) > .4) {
                throw new AssertionError("Rotated reticle center " + sumX / count + ", " + sumY / count
                        + " differs from the framebuffer center " + cx + ", " + cy);
            }
        } catch (java.io.IOException error) {
            throw new AssertionError("Could not read the reticle screenshot", error);
        }
    }

    private static void codexTheme(ClientGameTestContext context) {
        context.runOnClient(c -> c.gui.setScreen(new ClickGui(c.gui.screen())));
        click(context, VibeFabric.MODULES.theme.value());
        click(context, "Codex");
        context.takeScreenshot("vibex-sidebar");
        click(context, "SMP");
        setInput(context, "BlockESP");
        click(context, "Block ESP");
        resizeVibex(context);
        click(context, "Maximize");
        context.waitTicks(4);
        context.takeScreenshot("vibex-settings");
        vibexControls(context);
        var options = VibeFabric.MODULES.visuals;
        sendVibex(context, "set Range to 32");
        if (options.blockRange.number() != 32) throw new AssertionError("Vibex did not apply the range setting");
        context.takeScreenshot("vibex-typing");
        sendVibex(context, "set Range to 1000");
        if (options.blockRange.number() != 32) throw new AssertionError("Vibex accepted a range outside its bounds");
        sendVibex(context, "turn on Exposed Only");
        if (!options.blockExposed.on()) throw new AssertionError("Vibex did not apply the boolean setting");
        context.runOnClient(c -> vibexComposer(c.gui.screen()).setValue("enable"));
        click(context, "Send");
        if (!options.blocks.active()) throw new AssertionError("Vibex did not enable the module");
        context.waitTicks(40);
        context.takeScreenshot("vibex-conversation");
        click(context, "Open");
        context.runOnClient(c -> {
            if (!c.gui.screen().getTitle().getString().equals("Block ESP Editor")) throw new AssertionError("Vibex lost the module editor");
            c.gui.screen().onClose();
        });
        sendVibex(context, "disable");
        if (options.blocks.active()) throw new AssertionError("Vibex did not disable the module");
        click(context, "Restore");
        context.takeScreenshot("vibex-resized");
        click(context, "Themes");
        click(context, "Skeet");
        if (!VibeFabric.MODULES.theme.value().equals("Skeet")) throw new AssertionError("Vibex could not switch themes");
        context.runOnClient(c -> c.gui.screen().onClose());
        context.waitForScreen(VibeHome.class);
    }

    private static void vibexControls(ClientGameTestContext context) {
        context.runOnClient(c -> c.getWindow().setWindowed(1362, 906));
        context.waitFor(c -> c.getWindow().getWidth() >= 1300, 100);
        context.waitTicks(4);
        var options = VibeFabric.MODULES.visuals;
        // Maximized workspace, one description line, then a settings header and 20-unit rows.
        int right = context.computeOnClient(c -> {
            var input = vibexComposer(c.gui.screen());
            input.setValue("set Range to ");
            return input.getX() + input.getWidth();
        });
        int first = 101;
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var left = new MouseButtonInfo(1, 0);
            int switchX = c.getWindow().getGuiScaledWidth() - 24;
            screen.mouseClicked(new MouseButtonEvent(switchX, 33, left), false);
            if (!options.blocks.active()) throw new AssertionError("Module switch did not enable Block ESP");
            screen.mouseClicked(new MouseButtonEvent(switchX, 33, left), false);
            if (options.blocks.active()) throw new AssertionError("Module switch did not disable Block ESP");
            screen.mouseClicked(new MouseButtonEvent(right - 12, first + 40, left), false);
            if (!options.blockEsp.style.value().equals("Both")) throw new AssertionError("Segmented selector ignored Both");
            screen.mouseClicked(new MouseButtonEvent(right - 10, first + 60, left), false);
            if (options.blockEsp.throughWalls.on()) throw new AssertionError("Inline switch did not turn off");
            var start = new MouseButtonEvent(right - 150, first + 120, left);
            var end = new MouseButtonEvent(right - 35, first + 120, left);
            if (!screen.mouseClicked(start, false) || !screen.mouseDragged(end, 115, 0) || !screen.mouseReleased(end)
                    || options.blockRange.number() != 48) throw new AssertionError("Vibex slider did not reach its maximum");
            if (!vibexComposer(screen).getValue().equals("set Range to ")) throw new AssertionError("Direct edits erased a draft");
            vibexComposer(screen).setValue("");
        });
        click(context, "Clear search");
        context.waitTicks(3);
        context.takeScreenshot("vibex-controls");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var left = new MouseButtonInfo(1, 0);
            String before = options.blockEsp.color.value();
            screen.mouseClicked(new MouseButtonEvent(right - 10, first, left), false);
            var sample = new MouseButtonEvent(right - 94, first + 69, left);
            screen.mouseClicked(sample, false);
            screen.mouseReleased(sample);
            screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
            if (screen != c.gui.screen() || before.equals(options.blockEsp.color.value()))
                throw new AssertionError("Vibex swatch did not open a working color picker");
        });
        click(context, "Auto Farm");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            screen.keyPressed(new KeyEvent(InputConstants.KEY_F, InputConstants.KEYCODE_F, InputConstants.MOD_CONTROL, false));
            if (!(screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox filter)
                    || !filter.getMessage().getString().equals("Find setting"))
                throw new AssertionError("Ctrl+F did not focus the setting filter");
            filter.setValue("Break Delay");
            var left = new MouseButtonInfo(1, 0);
            var edge = new MouseButtonEvent(right - 56, first, left);
            screen.mouseClicked(edge, false);
            screen.mouseReleased(edge);
            var range = VibeFabric.MODULES.autoFarm.breakDelay;
            if (range.lower() != 50 || range.upper() != 2000) throw new AssertionError("Filtered range edit changed the wrong handle");
            screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
        });
        click(context, "Back");
        setInput(context, "Ambience");
        click(context, "Ambience");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var left = new MouseButtonInfo(1, 0);
            screen.mouseClicked(new MouseButtonEvent(right - 10, first, left), false);
            screen.mouseClicked(new MouseButtonEvent(right - 12, first + 36, left), false);
            screen.mouseClicked(new MouseButtonEvent(right - 12, first + 52, left), false);
            if (!options.atmosphere.effects.selected("Weather") || !options.atmosphere.effects.selected("Fog"))
                throw new AssertionError("Multi-select did not keep both choices");
        });
        context.waitTicks(3);
        context.takeScreenshot("vibex-multi");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
            if (c.gui.screen() != screen) throw new AssertionError("Escape closed the workspace with a menu open");
            screen.mouseClicked(new MouseButtonEvent(right - 12, first + 20, new MouseButtonInfo(1, 0)), false);
            screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false));
            screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, InputConstants.KEYCODE_RETURN, 0, false));
            if (!options.atmosphere.timeMode.value().equals("Dawn")) throw new AssertionError("Mode picker ignored keyboard selection");
        });
        click(context, "Back");
        click(context, "Hide sidebar");
        click(context, "Show sidebar");
    }

    private static void resizeVibex(ClientGameTestContext context) {
        context.runOnClient(c -> {
            var screen = (ClickGui)c.gui.screen();
            var composer = vibexComposer(screen);
            composer.setValue("set Range to ");
            int width = composer.getWidth(), y = composer.getY();
            int screenW = c.getWindow().getGuiScaledWidth(), screenH = c.getWindow().getGuiScaledHeight();
            int cornerX = (screenW - Math.min(690, screenW - 24)) / 2 + Math.min(690, screenW - 24) - 4;
            int cornerY = (screenH - Math.min(470, screenH - 20)) / 2 + Math.min(470, screenH - 20) - 4;
            var left = new MouseButtonInfo(1, 0);
            var start = new MouseButtonEvent(cornerX, cornerY, left);
            var end = new MouseButtonEvent(cornerX - 36, cornerY - 24, left);
            if (!screen.mouseClicked(start, false) || !screen.mouseDragged(end, -36, -24) || !screen.mouseReleased(end))
                throw new AssertionError("Vibex did not handle the resize gesture");
            if (composer.getWidth() >= width || composer.getY() >= y || !composer.getValue().equals("set Range to "))
                throw new AssertionError("Vibex did not reflow the composer and preserve its draft during resize");
            composer.setValue("");
        });
    }

    private static void sendVibex(ClientGameTestContext context, String prompt) {
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var composer = vibexComposer(screen);
            screen.setFocused(composer);
            composer.setValue(prompt);
            if (!screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, InputConstants.KEYCODE_RETURN, 0, false)))
                throw new AssertionError("Vibex did not consume Enter from the composer");
        });
    }

    private static net.minecraft.client.gui.components.EditBox vibexComposer(net.minecraft.client.gui.screens.Screen screen) {
        return screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                .map(net.minecraft.client.gui.components.EditBox.class::cast)
                .filter(box -> box.getMessage().getString().equals("Message Vibex")).findFirst().orElseThrow();
    }

    private static void chooseHudElement(ClientGameTestContext context, String label) {
        click(context, "Elements");
        clickInHudPanel(context, label);
    }

    private static void clickInHudPanel(ClientGameTestContext context, String label) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            var tab = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                    .filter(button -> button.getMessage().getString().equals("Elements")).findFirst().orElseThrow();
            for (int direction : new int[]{1, -1}) for (int i = 0; i < 60; i++) {
                if (direction < 0 && screen.children().stream().anyMatch(widget -> widget instanceof AbstractButton button
                        && button.getMessage().getString().equals(label)
                        && button.isMouseOver(button.getX() + button.getWidth() * .5, button.getY() + button.getHeight() * .5))) return;
                screen.mouseScrolled(tab.getX() + 2, tab.getY() + 2, 0, direction);
            }
        });
        click(context, label);
    }

    private static int clickGuiCloseX(ClickGui screen) {
        return screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(button -> button.getMessage().getString().equals("×")).findFirst().orElseThrow().getX();
    }

    private static void chooseHudTheme(ClientGameTestContext context, String element, String label) {
        context.runOnClient(client -> VibeFabric.HUD.elements.stream().filter(e -> e.key().equals(element)).findFirst().orElseThrow()
                .generalStyle().set("Off"));
        clickInHudPanel(context, "Theme");
        clickInHudPanel(context, label);
    }

    private static void testMoveFix(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitTicks(10);
            context.runOnClient(FabricSmokeTest::verifyMoveFix);
            dev.vibe.fabric.rotation.MoveFixInputSmoke.verify(context, session);
            dev.vibe.fabric.module.ScaffoldSmoke.verify(context, session);
            dev.vibe.fabric.screen.ChestProgressSmoke.verify(context, session);
        }
    }

    private static void verifyMoveFix(net.minecraft.client.Minecraft client) {
        float priorYaw = client.player.getYRot(), priorPitch = client.player.getXRot();
        client.player.setYRot(0);
        client.player.setXRot(10);
        if (!MoveFix.request(client.player, "vibe-test", 1, 90, 12)) throw new AssertionError("Rotation request was refused");
        if (MoveFix.angles(client.player).yaw() != 90 || client.player.getYRot() != 0)
            throw new AssertionError("Rotation request changed the local camera");
        var player = client.player;
        var previousKeys = player.input.keyPresses;
        var velocity = player.getDeltaMovement();
        boolean sprint = player.isSprinting();
        String correction = VibeFabric.MODULES.correction.value();
        try {
            var forwardJump = new net.minecraft.world.entity.player.Input(true, false, false,
                    false, true, false, true);
            for (String mode : java.util.List.of("Silent", "Strict")) {
                boolean silent = "Silent".equals(mode);
                VibeFabric.MODULES.correction.set(mode);
                player.input.keyPresses = forwardJump;
                MoveFix.applyMovement(player, net.minecraft.world.entity.player.Input.EMPTY);
                var keys = player.input.keyPresses;
                if (!keys.jump() || keys.left() != silent || keys.forward() == silent)
                    throw new AssertionError(mode + " did not resolve forward and jump in the rotated frame");
                if (MoveFix.forwardImpulse(player, true) == silent)
                    throw new AssertionError(mode + " used the uncorrected input for sprinting");
                player.applyInput();
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                player.moveRelative(1, new net.minecraft.world.phys.Vec3(player.xxa, 0, player.zza));
                var motion = player.getDeltaMovement();
                if (silent ? motion.z < .9 || Math.abs(motion.x) > .001
                        : motion.x > -.9 || Math.abs(motion.z) > .001)
                    throw new AssertionError(mode + " moved in the wrong direction: " + motion);
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                player.setSprinting(true);
                player.jumpFromGround();
                if (player.getDeltaMovement().x > -.19 || Math.abs(player.getDeltaMovement().z) > .001
                        || player.getDeltaMovement().y <= 0)
                    throw new AssertionError(mode + " sprint jump used the camera yaw");
            }
            VibeFabric.MODULES.correction.set("Silent");
            MoveFix.setForcedMovement("vibe-test", 1, 0, true);
            MoveFix.applyMovement(player, player.input.keyPresses);
            var vector = MoveFix.movement(player, net.minecraft.world.phys.Vec2.ZERO);
            var keys = player.input.keyPresses;
            if (!keys.forward() || !keys.jump() || Math.abs(vector.x + 1) > .001 || Math.abs(vector.y) > .001)
                throw new AssertionError("Forced input did not use the requested yaw exactly once");
            player.input.keyPresses = new net.minecraft.world.entity.player.Input(false, false, false,
                    false, true, false, false);
            MoveFix.setForcedMovement("vibe-test", 1, 0, false);
            MoveFix.applyMovement(player, player.input.keyPresses);
            if (!player.input.keyPresses.jump() || !VibeFabric.MODULES.moveFix.active())
                throw new AssertionError("MoveFix must stay active and preserve manual jump input");
        } finally {
            MoveFix.clearForcedMovement("vibe-test");
            MoveFix.discardOwnedState("vibe-test");
            player.setYRot(priorYaw);
            player.setXRot(priorPitch);
            player.input.keyPresses = previousKeys;
            player.setSprinting(sprint);
            player.setDeltaMovement(velocity);
            VibeFabric.MODULES.correction.set(correction);
        }
    }

    private static void testChamsDepth(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitTicks(10);
            session.getServer().runCommand("tp @p 30.5 -60 30.5 0 0");
            context.waitTicks(12);
            context.runOnClient(client -> {
                var esp = VibeFabric.MODULES.players;
                esp.module.enabled().set("On");
                esp.modes.set("Chams");
                esp.effects.chams("Players",false).getColor().setHex("#00FF40FF");
                esp.effects.chams("Players",true).getColor().setHex("#FF2054FF");
                var dummy = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "DepthSample"));
                dummy.setId(264000);
                dummy.setPos(30.5, -60, 35.5);
                client.level.addEntity(dummy);
            });
            context.waitTicks(10);
            session.getServer().runCommand("setblock 30 -60 33 minecraft:stone");
            var obstruction = new net.minecraft.core.BlockPos(30, -60, 33);
            context.waitFor(c -> c.level.getBlockState(obstruction).is(net.minecraft.world.level.block.Blocks.STONE), 120);
            session.getConnection().waitForChunksRender();
            verifyChamsDepth(context.takeScreenshot("vibe-chams-depth"));
            context.runOnClient(client -> {
                var esp = VibeFabric.MODULES.players;
                esp.effects.chams("Players",false).getColor().setHex("#2DE2C2BF");
                esp.effects.chams("Players",true).getColor().setHex("#FF5B6EBF");
                esp.modes.set("3D");
                esp.module.enabled().set("Off");
            });
            session.getServer().runCommand("gamemode survival @p");
            session.getServer().runCommand("item replace entity @p armor.chest with minecraft:iron_chestplate");
            session.getServer().runCommand("item replace entity @p inventory.0 with minecraft:elytra");
            session.getServer().runCommand("item replace entity @p inventory.1 with minecraft:shield");
            context.waitFor(c -> c.player.getInventory().getItem(10).is(Items.SHIELD), 160);
            var editor = VibeFabric.MODULES.inventoryEditor;
            var oldLayout = context.computeOnClient(c -> editor.layout());
            var manager = VibeFabric.MODULES.world.inventory;
            context.runOnClient(c -> {
                var layout = editor.layout();
                layout.set(InventorySlots.OFFHAND, Type.SHIELD);
                layout.set(37, Type.ELYTRA);
                editor.save(layout);
                manager.imMode.set("Vanilla");
                manager.inventoryManager.enabled().set("On");
            });
            context.waitFor(c -> c.player.getOffhandItem().is(Items.SHIELD)
                    && c.player.inventoryMenu.getSlot(6).getItem().is(Items.ELYTRA), 160);
            context.waitTicks(8);
            context.runOnClient(c -> {
                if (!c.player.inventoryMenu.getCarried().isEmpty() || !c.player.getInventory().getItem(9).is(Items.IRON_CHESTPLATE))
                    throw new AssertionError("Chest swap did not return the previous armor");
                manager.inventoryManager.enabled().set("Off");
                manager.imMode.set("OpenInv");
                editor.save(oldLayout);
                var box = new ItemStack(Items.SHULKER_BOX);
                var slots = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
                slots.set(0, new ItemStack(Items.DIAMOND, 12));
                slots.set(26, new ItemStack(Items.GOLD_INGOT, 32));
                box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                        net.minecraft.world.item.component.ItemContainerContents.fromItems(slots));
                VibeFabric.MODULES.visuals.shulkerPreview.enabled().set("On");
                if (!(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(
                        box.getTooltipImage().orElseThrow()) instanceof dev.vibe.fabric.render.ShulkerPreview))
                    throw new AssertionError("Shulker tooltip not installed");
                c.gui.setScreen(new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.empty()) {
                    @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g) {
                        g.setTooltipForNextFrame(font, box, width / 4, height / 2);
                    }
                });
            });
            context.waitTicks(3);
            context.takeScreenshot("vibe-shulker-preview");
            context.runOnClient(c -> {
                c.gui.setScreen(null);
                VibeFabric.MODULES.visuals.shulkerPreview.enabled().set("Off");
            });
        }
    }

    private static void verifyChamsDepth(java.nio.file.Path screenshot) {
        try {
            var image = javax.imageio.ImageIO.read(screenshot.toFile());
            int exposed = 0, hidden = 0;
            // The one-block wall covers the legs but leaves the upper body visible.
            int split = image.getHeight() * 60 / 100;
            for (int y = image.getHeight() * 45 / 100; y < image.getHeight() * 74 / 100; y++) {
                for (int x = image.getWidth() * 46 / 100; x < image.getWidth() * 54 / 100; x++) {
                    int color = image.getRGB(x,y);
                    int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
                    if (y < split && green > 215 && red < 55 && blue > 32 && blue < 115) exposed++;
                    if (y >= split && red > 215 && green < 90 && blue > 45 && blue < 135) hidden++;
                }
            }
            if (exposed < 40 || hidden < 40)
                throw new AssertionError("Chams must show both depth colors. Exposed pixels " + exposed + ", hidden pixels " + hidden);
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
    }

    private static dev.vibe.extension.custommodels.FabricModels models() {
        return (dev.vibe.extension.custommodels.FabricModels)VibeFabric.EXTENSIONS.getService(dev.vibe.fabric.extension.CustomModelRenderer.class);
    }

    private static void cosmeticsEditor(ClientGameTestContext context) {
        var presets = VibeFabric.EXTENSIONS.getService(dev.vibe.cosmetic.CosmeticPresetManager.class);
        if (presets == null) throw new AssertionError("The cosmetics did not load");
        context.runOnClient(c -> VibeFabric.MODULES.all.stream().filter(m -> m.name().equals("Cosmetics Editor"))
                .findFirst().orElseThrow().enabled().set("On"));
        context.waitForScreen(dev.vibe.extension.cosmetica.CosmeticsEditorScreen.class);
        context.waitTicks(4);
        context.takeScreenshot("vibe-legacy-cosmetics-browser");
        cosmeticClick(context, 900, 490, 250, 150);
        if (presets.getPresets().size() != 2) throw new AssertionError("Create preset card did not save a new preset");
        if (!presets.getSelected().getSkinName().isBlank()) throw new AssertionError("New outfit replaced the player skin");
        context.waitTicks(5);
        context.takeScreenshot("vibe-legacy-cosmetics-editor");
        cosmeticClick(context, 1010, 575, 550, 120);
        if (presets.getSelected().getAccessories().isEmpty()) throw new AssertionError("Catalog item did not equip");
        cosmeticClick(context, 1010, 575, 300, 65);
        context.waitTicks(5);
        context.takeScreenshot("vibe-legacy-cosmetics-accessory");
        boolean enabled = presets.getSelected().getAccessories().getFirst().isEnabled();
        cosmeticClick(context, 680, 430, 50, 350);
        if (presets.getSelected().getAccessories().getFirst().isEnabled() == enabled)
            throw new AssertionError("Accessory settings did not save Enabled");
        cosmeticClick(context, 680, 430, 410, 395);
        cosmeticClick(context, 1010, 575, 150, 540);
        context.waitForScreen(dev.vibe.extension.cosmetica.CosmeticsEditorScreen.class);
        context.runOnClient(c -> c.gui.screen().onClose());
    }

    private static void bedDefenseEditor(ClientGameTestContext context) {
        var defender = VibeFabric.MODULES.world.bed;
        context.runOnClient(c -> c.gui.setScreen(new dev.vibe.fabric.screen.DefenseScreen(c.gui.screen(), defender)));
        context.waitTicks(5);
        context.takeScreenshot("vibe-legacy-bed-defense");
        click(context, "Load preset");
        context.waitTicks(3);
        context.takeScreenshot("vibe-legacy-defense-presets");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            int panelWidth = Math.min(640, screen.width - 18), panelHeight = Math.min(480, screen.height - 18);
            double x = (screen.width - panelWidth) / 2.0 + 25;
            double y = (screen.height - panelHeight) / 2.0 + 93 + 3 + 17 + 6;
            screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)), false);
        });
        click(context, "Apply");
        if (!"Double Wool".equals(defender.activePreset())) throw new AssertionError("Legacy preset popup did not select Double Wool");

        context.runOnClient(c -> {
            defender.applyLayout(dev.vibe.fabric.module.BedDefenseLayout.CUSTOM, java.util.Map.of());
            c.gui.setScreen(new dev.vibe.fabric.screen.DefenseScreen(c.gui.screen(), defender));
        });
        click(context, "Mirror sides");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            int w = Math.min(640, screen.width - 18), h = Math.min(480, screen.height - 18);
            int innerWidth = w - 20, previewHeight = h - 126;
            int previewY = (screen.height - h) / 2 + 93;
            var view = new dev.vibe.fabric.render.BedDefensePreview.View(screen.width * .5,
                    previewY + (previewHeight - 14) * .56, Math.min(innerWidth / 11.5, (previewHeight - 16) / 8.5), -.57, .68);
            var tile = view.project(new net.minecraft.world.phys.Vec3(-1.5, 0, 2.5));
            screen.mouseClicked(new MouseButtonEvent(tile.x, tile.y, new MouseButtonInfo(3, 0)), false);
        });
        click(context, "Save preset");
        setInput(context, "Mirrored layout");
        click(context, "Save");
        var left = new net.minecraft.core.BlockPos(-2, 0, 2);
        var right = new net.minecraft.core.BlockPos(2, 0, 2);
        var saved = defender.readSavedPreset("Mirrored layout");
        if (!saved.containsKey(left) || !saved.containsKey(right) || saved.size() != 2)
            throw new AssertionError("Orbit-view placement did not save mirrored blocks " + saved);
        click(context, "Cancel");
        if (!defender.readLayout(defender.activePreset()).isEmpty() || defender.mirrorX.on())
            throw new AssertionError("Cancel applied the edited layout or mirror state");
    }

    private static void miningAndTriggerChecks(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            context.runOnClient(c -> {
                var cosmetics = VibeFabric.MODULES.all.stream().filter(m -> m.name().equals("Cosmetics")).findFirst().orElseThrow();
                var original = c.player.getSkin();
                cosmetics.enabled().set("On");
                if (!original.equals(c.player.getSkin())) throw new AssertionError("A blank outfit skin replaced the player's skin");
                cosmetics.enabled().set("Off");
            });
            session.getServer().runCommand("tp @p 30.5 -60 30.5 0 16");
            session.getServer().runCommand("setblock 30 -60 33 minecraft:red_bed[facing=south,part=foot]");
            session.getServer().runCommand("setblock 30 -60 34 minecraft:red_bed[facing=south,part=head]");
            context.runOnClient(c -> {
                var defender = VibeFabric.MODULES.world.bed;
                defender.applyLayout("Wool", java.util.Map.of());
                defender.bdOnlyOwnBed.set("Off");
                defender.bedDefender.enabled().set("On");
            });
            context.waitFor(c -> !VibeFabric.MODULES.world.bed.defensePreview(c.level).isEmpty(), 120);
            context.takeScreenshot("vibe-bed-defense-world");
            var defensePositions = context.computeOnClient(c -> java.util.Set.copyOf(VibeFabric.MODULES.world.bed.defensePreview(c.level).keySet()));
            session.getServer().runCommand("give @p minecraft:white_wool 16");
            context.waitFor(c -> defensePositions.stream().anyMatch(pos -> c.level.getBlockState(pos).is(net.minecraft.tags.BlockTags.WOOL)), 120);
            context.runOnClient(c -> VibeFabric.MODULES.world.bed.bedDefender.enabled().set("Off"));
            session.getServer().runCommand("tp @p 30.5 -60 30.5 0 0");
            var pos = new net.minecraft.core.BlockPos(30, -59, 32);
            context.runOnClient(c -> {
                var options = VibeFabric.MODULES.visuals;
                options.crosshair.enabled().set("On");
                options.breakProgress.enabled().set("On");
            });
            for (int attempt = 0; attempt < 2; attempt++) {
                session.getServer().runCommand("setblock 30 -59 32 minecraft:stone");
                context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                        && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getBlockPos().equals(pos), 100);
                context.runOnClient(c -> c.options.keyAttack.setDown(true));
                context.waitFor(c -> {
                    float progress = dev.vibe.fabric.render.MiningVisuals.crosshair(c);
                    return progress > .20f && progress < .8f;
                }, 100);
                context.takeScreenshot("vibe-break-attempt-" + (attempt + 1));
                context.waitFor(c -> c.level.getBlockState(pos).isAir(), 250);
                context.runOnClient(c -> c.options.keyAttack.setDown(false));
                context.waitTicks(7);
            }

            session.getServer().runCommand("tp @p 40.5 -60 30.5 0 8");
            session.getServer().runCommand("summon minecraft:husk 40.7 -60 32.5 {NoAI:1b,Silent:1b}");
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity().getType() == net.minecraft.world.entity.EntityTypes.HUSK, 100);
            context.runOnClient(c -> {
                var settings = VibeFabric.MODULES.combat;
                settings.killAura.maxAngle.set("0");
                settings.killAura.module.enabled().set("On");
                VibeFabric.MODULES.targets.mobs.set("On");
                var clicker = settings.leftClicker;
                clicker.mode.set("Cooldown");
                clicker.cooldownMode.set("Advanced");
                clicker.reachMedian.set("3");
                clicker.reachVariance.set("0.01");
                clicker.cooldownMedian.set("0.89");
                clicker.cooldownVariance.set("0.016");
                clicker.delayMedian.set("6");
                clicker.delayVariance.set("100");
                clicker.critical.set("Smart");
                clicker.cooldownFirstHit.set("Off");
                clicker.notBlocking.set("On");
                clicker.triggerMode.set("On");
                clicker.requireHold.set("Off");
                clicker.limitItems.set("Off");
                clicker.smartFail.set("On");
                clicker.module.enabled().set("On");
            });
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity mob && mob.hurtTime > 0
                    && VibeFabric.MODULES.combat.killAura.target() == null, 120);
        }
    }

    private static void cosmeticClick(ClientGameTestContext context, int width, int height, int x, int y) {
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            float scale = Math.min(1, Math.min((screen.width - 16f) / width, (screen.height - 20f) / height));
            double mx = (screen.width - width * scale) / 2 + x * scale;
            double my = (screen.height - height * scale) / 2 + y * scale;
            if (!screen.mouseClicked(new MouseButtonEvent(mx, my, new MouseButtonInfo(1, 0)), false))
                throw new AssertionError("Cosmetics click was not handled at " + x + ", " + y);
        });
    }

    private static void screenshotFrameHold(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            int before = context.computeOnClient(c -> {
                var timing = VibeFabric.MODULES.combat.network;
                var target = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "FramePreview"));
                target.setId(264000);
                target.setPos(c.player.position().add(0, 0, 3.8));
                c.level.addEntity(target);
                timing.tbMode.set("Screenshot");
                timing.tbMaxSkips.set("2");
                timing.tbRegen.set("2");
                timing.tbCooldown.set("40");
                timing.tbOnlyKillaura.set("Off");
                timing.tickBase.enabled().set("On");
                timing.tick(c);
                if (!timing.holdingScreenshotFrame(c)) throw new AssertionError("Screenshot mode did not hold the frame");
                if (VibeFabric.MODULES.world.effectiveTimerSpeed() != 1)
                    throw new AssertionError("Screenshot mode changed the client tick rate");
                return c.player.tickCount;
            });
            context.waitTicks(4);
            context.runOnClient(c -> {
                var timing = VibeFabric.MODULES.combat.network;
                if (c.player.tickCount <= before || timing.holdingScreenshotFrame(c))
                    throw new AssertionError("Screenshot mode did not resume normal presentation");
                timing.tickBase.enabled().set("Off");
            });
        }
    }

    private static void chatAndGlow(ClientGameTestContext context) {
        context.runOnClient(c -> {
            var chat = c.gui.hud.getChat();
            chat.clearMessages(false);
            c.options.chatScale().set(1.0);
            c.options.chatWidth().set(.5);
            c.options.chatLineSpacing().set(0.0);
            var config = new java.util.Properties();
            config.setProperty("hud.custom_chat.shown", "Off");
            VibeFabric.HUD.load(config);
            String name = c.getUser().getName();
            var msg = net.minecraft.network.chat.Component.literal(name.substring(0, 1) + "§a" + name.substring(1) + " move freely");
            var protect = VibeFabric.MODULES.nameProtect;
            protect.module.enabled().set("On");
            if (!protect.protect(c, msg, true).getString().equals(protect.ownAlias() + " move freely"))
                throw new AssertionError("NameProtect did not replace a username containing a formatting code");
            chat.addClientSystemMessage(msg);
            c.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
        });
        context.waitTicks(4);
        context.runOnClient(c -> {
            var window = c.getWindow();
            c.setLastInputType(InputType.MOUSE);
            int y = window.getGuiScaledHeight() - 45;
            int x = net.minecraft.client.gui.components.ChatComponent.getWidth(.5) + 13;
            c.mouseHandler.onMove(window.handle(), x * window.getGuiScale(), y * window.getGuiScale(), 0, 0);
        });
        context.waitTicks(3);
        context.takeScreenshot("vibe-chat-actions");
        context.runOnClient(c -> {
            int y = c.getWindow().getGuiScaledHeight() - 45;
            int x = net.minecraft.client.gui.components.ChatComponent.getWidth(.5) + 13;
            var screen = c.gui.screen();
            String saved = c.keyboardHandler.getClipboard();
            try {
                screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)), false);
                String expected = VibeFabric.MODULES.nameProtect.ownAlias() + " move freely";
                if (!expected.equals(c.keyboardHandler.getClipboard())) throw new AssertionError("Copy did not use the protected chat text");
            } finally { c.keyboardHandler.setClipboard(saved); }
            screen.mouseClicked(new MouseButtonEvent(x + 10, y, new MouseButtonInfo(1, 0)), false);
            c.gui.hud.getChat().rescaleChat();
        });
        context.waitTicks(2);
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var window = c.getWindow();
            int h = window.getGuiScaledHeight(), w = window.getGuiScaledWidth();
            int x = net.minecraft.client.gui.components.ChatComponent.getWidth(.5) + 13;
            if (screen.mouseClicked(new MouseButtonEvent(x, h - 45, new MouseButtonInfo(1, 0)), false))
                throw new AssertionError("Removed chat message returned after a refresh");
            screen.mouseClicked(new MouseButtonEvent(w - 12, h - 26, new MouseButtonInfo(1, 0)), false);
            for (int letter : "German".codePoints().toArray())
                screen.charTyped(new net.minecraft.client.input.CharacterEvent(letter));
            screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
            if (!VibeFabric.IDENTITY.getOutgoingChatLanguage().equals("German"))
                throw new AssertionError("Language search did not select German");
            screen.onClose();

            c.player.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(Items.DIAMOND_SWORD));
            c.player.getInventory().setSelectedSlot(0);
            var glow = VibeFabric.MODULES.visuals.glow;
            glow.module.enabled().set("On");
            glow.innerGlow.set("0.3");
            glow.innerMode.set("Scan");
            glow.fade.set("Off");
            VibeFabric.MODULES.phone.module.enabled().set("On");
            VibeFabric.MODULES.phone.hideSometimes.setValue(false);
        });
        context.waitTicks(90);
        context.takeScreenshot("vibe-item-glow");
        context.runOnClient(c -> {
            VibeFabric.MODULES.visuals.glow.module.enabled().set("Off");
            VibeFabric.MODULES.phone.module.enabled().set("Off");
        });
    }

    private static void inventoryAndIndicators(ClientGameTestContext context) {
        context.runOnClient(c -> {
            var parent = c.gui.screen();
            VibeFabric.MODULES.theme.set("PacketV3");
            VibeFabric.MODULES.moduleSorting.set("Alphabetic");
            var gui = new ClickGui(parent);
            c.gui.setScreen(gui);
            java.util.function.Function<String, AbstractButton> button = name -> gui.children().stream()
                    .filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                    .filter(b -> name.equals(b.getMessage().getString())).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing PacketV3 control " + name));
            var aim = button.apply("AimAssist");
            gui.mouseClicked(new MouseButtonEvent(aim.getX() + 6, aim.getY() + 5, new MouseButtonInfo(3, 0)), false);
            var modes = button.apply("1 selected");
            gui.mouseClicked(new MouseButtonEvent(modes.getX() + 5, modes.getY() + 5, new MouseButtonInfo(1, 0)), false);
            button.apply("Aim"); // First visible choice in the expanded multi-select.
            gui.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
            if (c.gui.screen() != parent) throw new AssertionError("Escape did not close PacketV3 with modes open");
        });
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            session.getServer().runCommand("tp @p 30.5 -60 30.5 0 0");
            session.getServer().runCommand("setblock 30 -60 32 minecraft:chest");
            for (int i : new int[]{0, 7, 11, 22, 24})
                session.getServer().runCommand("item replace block 30 -60 32 container." + i + " with minecraft:diamond");
            session.getServer().runCommand("item replace entity @p inventory.0 with minecraft:iron_pickaxe");
            session.getServer().runCommand("item replace entity @p armor.head with minecraft:iron_helmet");
            session.getServer().runCommand("item replace block 30 -60 32 container.1 with minecraft:iron_pickaxe");
            session.getServer().runCommand("item replace block 30 -60 32 container.2 with minecraft:iron_helmet");
            session.getServer().runCommand("item replace block 30 -60 32 container.3 with minecraft:diamond_pickaxe");
            session.getServer().runCommand("item replace block 30 -60 32 container.4 with minecraft:diamond_pickaxe");
            context.waitFor(c -> c.level.getBlockEntity(new net.minecraft.core.BlockPos(30, -60, 32)) instanceof ChestBlockEntity, 120);
            chatAndGlow(context);
            context.runOnClient(c -> {
                var targets = VibeFabric.MODULES.targets;
                targets.simulateHealth.set("On");
                var dummy = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "Preview"));
                dummy.setId(264000);
                dummy.setPos(c.player.position().add(2, 0, 3));
                c.level.addEntity(dummy);
                dummy.setHealth(6);
                targets.simulation.attack(c.player, dummy);
                if (targets.health(dummy) != 20) throw new AssertionError("A swing must not inflict damage");
                targets.simulation.damage(dummy, c.player.damageSources().playerAttack(c.player));
                if (targets.health(dummy) >= 20 || dummy.getHealth() != 6) throw new AssertionError("Health estimate");
                var visual = VibeFabric.MODULES.visuals;
                visual.crosshair.enabled().set("On");
                visual.hair.showReady.setValue(true);
                visual.hair.cooldownStyle.setValue("Ring");
            });
            context.waitTicks(10);
            context.takeScreenshot("vibe-cooldown-ring");
            context.runOnClient(c -> {
                var dummy = (RemotePlayer)c.level.getEntity(264000);
                dummy.setPos(c.player.position().add(.65, 0, 2.5));
                dummy.xo = dummy.getX();
                dummy.zo = dummy.getZ();
                dummy.setYRot(180);
                dummy.yRotO = 180;
                dummy.setYHeadRot(180);
                dummy.yHeadRotO = 180;
                dummy.yBodyRot = dummy.yBodyRotO = 180;
                var esp = VibeFabric.MODULES.players;
                esp.modes.set("Skeletal");
                esp.effects.skeletal("Players").getDepthBackplate().setEnabled(true);
                esp.module.enabled().set("On");
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-connected-skeleton");
            context.runOnClient(c -> {
                VibeFabric.MODULES.players.module.enabled().set("Off");
                var inv = VibeFabric.MODULES.world.inventory;
                inv.csMode.set("Advanced");
                inv.csRandomPath.set("30");
                inv.csMisses.set("100");
                inv.csStartDelay.set("800;800");
                inv.csSmart.set("On");
                inv.csAutoClose.set("Off");
                inv.chestStealer.enabled().set("On");
                var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(30.5, -59.5, 32.0),
                        net.minecraft.core.Direction.NORTH, new net.minecraft.core.BlockPos(30, -60, 32), false);
                c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            });
            context.waitForScreen(net.minecraft.client.gui.screens.inventory.ContainerScreen.class);
            context.waitTicks(4);
            context.runOnClient(c -> {
                var path = VibeFabric.MODULES.world.inventory.path(c.player.containerMenu, System.nanoTime() / 1_000_000L);
                if (path == null || path.slots().getFirst().hasItem())
                    throw new AssertionError("Advanced ChestStealer did not route to an empty slot before looting");
            });
            context.takeScreenshot("vibe-chest-route");
            context.waitFor(c -> c.player.getInventory().countItem(Items.DIAMOND) == 5
                    && c.player.getInventory().countItem(Items.DIAMOND_PICKAXE) == 1, 240);
            context.waitTicks(8);
            context.runOnClient(c -> {
                var menu = c.player.containerMenu;
                if (!menu.getSlot(1).getItem().is(Items.IRON_PICKAXE) || !menu.getSlot(2).getItem().is(Items.IRON_HELMET)
                        || !menu.getSlot(4).getItem().is(Items.DIAMOND_PICKAXE))
                    throw new AssertionError("Smart looting removed duplicate gear");
                VibeFabric.MODULES.world.inventory.chestStealer.enabled().set("Off");
                if (c.gui.screen() != null) c.gui.screen().onClose();
            });
            inventoryTools(context);
        }
    }

    private static void hudProfilesAndInteract(ClientGameTestContext context) {
        context.runOnClient(c -> c.getWindow().setWindowed(1280, 720));
        context.waitFor(c -> c.getWindow().getWidth() >= 1200, 100);
        context.runOnClient(c -> {
            var layout = new java.util.Properties();
            layout.setProperty("hud.custom_chat.shown", "On");
            layout.setProperty("hud.custom_chat.scale", "115");
            VibeFabric.HUD.load(layout);
            c.gui.setScreen(HudEditor.create(c.gui.screen()));
        });
        click(context, "HUD Presets");
        setInput(context, "Mining");
        click(context, "Save current HUD");
        context.runOnClient(c -> {
            var changes = new java.util.Properties();
            changes.setProperty("hud.custom_chat.shown", "Off");
            changes.setProperty("hud.custom_chat.scale", "80");
            VibeFabric.HUD.load(changes);
        });
        click(context, "Mining");
        click(context, "Apply");
        context.runOnClient(c -> {
            if (!VibeFabric.HUD.chat.enabled() || Math.abs(VibeFabric.HUD.chat.scale() - 1.15f) > .001f)
                throw new AssertionError("HUD profile did not restore the saved layout");
        });
        long settleAfter = System.nanoTime() + 400_000_000L;
        context.waitFor(c -> System.nanoTime() >= settleAfter, 120);
        context.takeScreenshot("vibe-hud-profiles");
        click(context, "Survival");
        context.runOnClient(c -> {
            var radar = VibeFabric.HUD.toJson().getAsJsonObject("hud.radar");
            if (!radar.get("shown").getAsBoolean()
                    || !"Map".equals(radar.getAsJsonObject("options").get("Radar View").getAsString())
                    || VibeFabric.HUD.chat.enabled()) throw new AssertionError("The preset is not previewed");
            c.gui.screen().onClose();
            if (!VibeFabric.HUD.chat.enabled()) throw new AssertionError("Closing kept a preset that was not applied");
            c.gui.screen().onClose();
        });
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            espRenderState(context);
            context.runOnClient(c -> {
                var profile = dev.vibe.fabric.screen.HudPresets.SURVIVAL.profile();
                VibeFabric.HUD.fromJson(profile.getAsJsonObject("hud"));
            });
            context.waitTicks(10);
            context.takeScreenshot("vibe-hud-survival");
            context.runOnClient(c -> {
                var layout = new java.util.Properties();
                layout.setProperty("hud.custom_chat.shown", "On");
                VibeFabric.HUD.load(layout);
                c.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("Custom Chat system message"));
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-custom-chat-no-marker");
            session.getServer().runCommand("tp @p 30.5 -60 30.5 0 8");
            session.getServer().runCommand("summon minecraft:husk 30.5 -60 32.5 {NoAI:1b,Silent:1b}");
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity().getType() == net.minecraft.world.entity.EntityTypes.HUSK, 100);
            context.runOnClient(c -> {
                var clicker = VibeFabric.MODULES.combat.leftClicker;
                clicker.mode.set("Cooldown");
                clicker.cooldownMode.set("Advanced");
                clicker.reachMedian.set("2.98");
                clicker.reachVariance.set("0.01");
                clicker.cooldownMedian.set("0.89");
                clicker.cooldownVariance.set("0.016");
                clicker.delayMedian.set("6");
                clicker.critical.set("Smart");
                clicker.triggerMode.set("On");
                clicker.requireHold.set("Off");
                clicker.smartFail.set("On");
                VibeFabric.MODULES.targets.mobs.set("On");
                clicker.module.enabled().set("On");
            });
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity mob && mob.hurtTime > 0, 100);
            context.runOnClient(c -> VibeFabric.MODULES.combat.leftClicker.module.enabled().set("Off"));

            session.getServer().runCommand("tp @p 40.5 -60 30.5 0 8");
            session.getServer().runCommand("summon minecraft:husk 40.5 -60 32.5 {NoAI:1b,Silent:1b}");
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity().getType() == net.minecraft.world.entity.EntityTypes.HUSK, 100);
            context.runOnClient(c -> {
                var aura = VibeFabric.MODULES.combat.killAura;
                aura.clickingMode.set("Cooldown");
                aura.module.enabled().set("On");
                c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player));
            });
            context.waitTicks(6);
            context.runOnClient(c -> {
                if (VibeFabric.MODULES.combat.killAura.target() != null
                        || MoveFix.angles(c.player).yaw() != c.player.getYRot())
                    throw new AssertionError("Killaura remained active in the inventory");
                c.gui.screen().onClose();
            });
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity mob && mob.hurtTime > 0, 100);
            context.runOnClient(c -> VibeFabric.MODULES.combat.killAura.module.enabled().set("Off"));

            session.getServer().runCommand("tp @p 35.5 -60 30.5 0 31");
            session.getServer().runCommand("summon minecraft:oak_boat 35.5 -60 32.5");
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity() instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat, 100);
            context.runOnClient(c -> {
                var aura = VibeFabric.MODULES.world.interactAura;
                aura.targets.set("Vehicles");
                aura.module.enabled().set("On");
            });
            context.waitFor(c -> c.player.getVehicle() instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat, 100);
            context.runOnClient(c -> VibeFabric.MODULES.world.interactAura.module.enabled().set("Off"));
        }
    }

    private static void espRenderState(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var esp = VibeFabric.MODULES.players;
            esp.module.enabled().set("On");
            esp.modes.set("2D");
            var name = esp.profiles.layout("Players").name.enabled;
            var player = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "EspTest"));
            player.setPos(client.player.position().add(0, 0, 3));
            player.setId(-732);
            client.level.addEntity(player);
            var namedMob = net.minecraft.world.entity.EntityTypes.HUSK.create(client.level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            namedMob.setId(-733);
            namedMob.setPos(player.position());
            namedMob.setCustomName(net.minecraft.network.chat.Component.literal("Keep this label"));
            namedMob.setCustomNameVisible(true);
            var dispatcher = client.getEntityRenderDispatcher();
            dispatcher.prepare(client.gameRenderer.mainCamera(), null);
            name.setEnabled(false);
            if (dispatcher.extractEntity(player, 1).nameTag == null) throw new AssertionError("Vanilla player tag was hidden");
            name.setEnabled(true);
            if (dispatcher.extractEntity(player, 1).nameTag != null) throw new AssertionError("Vanilla player tag duplicated ESP");
            if (dispatcher.extractEntity(namedMob, 1).nameTag == null) throw new AssertionError("ESP hid a named mob");
            client.level.removeEntity(player.getId(), net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            client.player.hurtDuration = 30;
            client.player.hurtTime = 20;
        });
        context.waitFor(c -> {
            var camera = c.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
            return camera.entityRenderState.hurtTime > 0
                    && !dev.vibe.fabric.render.WorldProjection.projection(camera).equals(camera.projectionMatrix, 1e-5f);
        }, 40);
        context.runOnClient(c -> VibeFabric.MODULES.players.module.enabled().set("Off"));
    }

    private static void containerEspCooldown(ClientGameTestContext context) {
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.level != null && c.gui.screen() == null, 300);
            var server = session.getServer();
            server.runCommand("tp @p 30.5 -60 30.5 0 8");
            server.runCommand("setblock 30 -60 33 minecraft:purple_shulker_box");
            server.runCommand("fill 35 -60 31 37 -58 33 minecraft:stone");
            server.runCommand("setblock 36 -59 32 minecraft:diamond_ore");
            server.runCommand("setblock 33 -59 32 minecraft:diamond_ore");
            var shulker = new net.minecraft.core.BlockPos(30, -60, 33);
            context.waitFor(c -> dev.vibe.fabric.module.ChestAppearance.type(c.level.getBlockState(shulker))
                    == dev.vibe.fabric.module.ChestAppearance.SHULKER, 120);
            dev.vibe.fabric.render.ExposureSmoke.verify(context);
            context.runOnClient(c -> {
                var esp = VibeFabric.MODULES.chests;
                esp.module.enabled().set("On");
                esp.modes.set("2D,3D");
            });
            context.waitTicks(16);
            context.takeScreenshot("vibe-shulker-chest-esp");
            context.runOnClient(c -> c.gui.setScreen(new dev.vibe.fabric.screen.EspEditorScreen(null)));
            click(context, "ChestESP");
            click(context, "Shulker");
            context.waitTicks(3);
            context.takeScreenshot("vibe-shulker-esp-editor");

            var hudProbe = net.minecraft.resources.Identifier.fromNamespaceAndPath("vibe", "inventory_scale_smoke");
            var observed = new java.util.concurrent.atomic.AtomicBoolean();
            context.runOnClient(c -> {
                net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(hudProbe, g -> {
                    if (!(c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen screen)
                            || dev.vibe.fabric.screen.ContainerScale.current(screen) <= 1) return;
                    if (g.guiWidth() != c.getWindow().getGuiScaledWidth() || g.guiHeight() != c.getWindow().getGuiScaledHeight()
                            || g.pose().m00() != 1 || g.pose().m11() != 1)
                        throw new AssertionError("The container scale reached the HUD render pass");
                    observed.set(true);
                });
                openScaledInventory(c, 100);
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-inventory-hud-100");
            context.runOnClient(c -> openScaledInventory(c, 125));
            context.waitFor(c -> observed.get(), 80);
            context.takeScreenshot("vibe-inventory-hud-125");
            context.runOnClient(c -> {
                var screen = c.gui.screen();
                if (screen.width >= c.getWindow().getGuiScaledWidth()) throw new AssertionError("Inventory did not scale");
                net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.removeElement(hudProbe);
                screen.onClose();
                VibeFabric.MODULES.chests.module.enabled().set("Off");
                VibeFabric.MODULES.targets.mobs.set("On");
            });

            server.runCommand("tp @p 40.5 -60 30.5 0 8");
            server.runCommand("summon minecraft:husk 40.5 -60 32.5 {NoAI:1b,Silent:1b}");
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult, 100);
            context.runOnClient(c -> {
                var left = VibeFabric.MODULES.combat.leftClicker;
                left.mode.set("Cooldown");
                left.cooldown.set("1.2;1.2");
                left.requireHold.set("Off");
                left.triggerMode.set("On");
                left.module.enabled().set("On");
            });
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity mob && mob.hurtTime > 0, 100);
            context.runOnClient(c -> {
                var left = VibeFabric.MODULES.combat.leftClicker;
                left.cooldownMode.set("Advanced");
                left.reachMedian.set("3");
                left.cooldownMedian.set("0.89");
                left.cooldownVariance.set("0.016");
                left.critical.set("Smart");
                left.smartFail.set("On");
            });
            context.waitTicks(14);
            context.waitFor(c -> c.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity mob && mob.hurtTime > 0, 100);
            context.runOnClient(c -> VibeFabric.MODULES.combat.leftClicker.module.enabled().set("Off"));

            server.runCommand("tp @p 50.5 -60 30.5 0 0");
            server.runCommand("summon minecraft:husk 51.9 -60 32.3 {NoAI:1b,Silent:1b}");
            context.waitFor(c -> c.player.getX() > 49 && !(c.hitResult instanceof net.minecraft.world.phys.EntityHitResult), 100);
            context.runOnClient(c -> {
                var aura = VibeFabric.MODULES.combat.killAura;
                aura.clickingMode.set("Cooldown");
                aura.module.enabled().set("On");
            });
            context.waitFor(c -> Math.abs(c.player.getYRot()) > 10
                    && VibeFabric.MODULES.combat.killAura.target() instanceof net.minecraft.world.entity.monster.zombie.Husk mob
                    && mob.hurtTime > 0, 120);
        }
    }

    private static void openScaledInventory(net.minecraft.client.Minecraft client, int scale) {
        var settings = new java.util.Properties();
        settings.setProperty("hud.custom_guis.shown", "On");
        settings.setProperty("hud.custom_guis.Custom GUIs Inventory Scale", Integer.toString(scale));
        VibeFabric.HUD.load(settings);
        client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player));
    }

    private static void inventoryTools(ClientGameTestContext context) {
        context.waitTicks(90);
        context.runOnClient(c -> {
            var store = new java.util.Properties();
            store.setProperty("hud.custom_guis.shown", "On");
            store.setProperty("hud.custom_guis.Custom GUIs Inventory Scale", "125");
            store.setProperty("hud.custom_hotbar.shown", "On");
            store.setProperty("hud.custom_hotbar.theme", "Lavalamp");
            VibeFabric.HUD.load(store);
            var pearl = new ItemStack(Items.ENDER_PEARL, 4);
            c.player.getInventory().setItem(2, pearl);
            c.player.getCooldowns().addCooldown(pearl, 160);
        });
        context.waitTicks(4);
        context.takeScreenshot("vibe-hotbar-item-delay");
        context.runOnClient(c -> c.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)));
        context.waitTicks(3);
        context.takeScreenshot("vibe-pause-centered");
        context.runOnClient(c -> {
            var buttons = c.gui.screen().children().stream()
                    .filter(net.minecraft.client.gui.components.Button.class::isInstance)
                    .map(net.minecraft.client.gui.components.Button.class::cast).toList();
            int top = buttons.stream().mapToInt(net.minecraft.client.gui.components.Button::getY).min().orElseThrow();
            int bottom = buttons.stream().mapToInt(net.minecraft.client.gui.components.Button::getBottom).max().orElseThrow();
            if (Math.abs((top + bottom - 18) / 2 - c.gui.screen().height / 2) > 4)
                throw new AssertionError("Pause menu buttons are off center");
            c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player));
        });
        context.waitTicks(4);
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var calc = screen.children().stream().filter(dev.vibe.fabric.screen.CalcPanel.class::isInstance)
                    .map(dev.vibe.fabric.screen.CalcPanel.class::cast).findFirst().orElseThrow();
            if (calc.getHeight() < 166) clickScaledInventory(c, calc.getX() + 8, calc.getY() + 7);
        });
        context.waitTicks(2);
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var calc = screen.children().stream().filter(dev.vibe.fabric.screen.CalcPanel.class::isInstance)
                    .map(dev.vibe.fabric.screen.CalcPanel.class::cast).findFirst().orElseThrow();
            if (!calc.isVisible() || calc.getHeight() != 166 || !"Calc (Short for Calculator)".equals(calc.getMessage().getString()))
                throw new AssertionError("Calc did not match the themed inventory");
            if (dev.vibe.fabric.screen.ContainerScale.current(screen) != 1.25f)
                throw new AssertionError("Inventory scale was " + dev.vibe.fabric.screen.ContainerScale.current(screen));
            clickScaledInventory(c, calc.getX() + 16, calc.getY() + 44);
            for (int glyph : "6*7".codePoints().toArray())
                if (!screen.charTyped(new net.minecraft.client.input.CharacterEvent(glyph)))
                    throw new AssertionError("Inventory did not send typed input to Calc");
            if (!screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)))
                throw new AssertionError("Calc did not consume Enter");
        });
        context.waitTicks(6);
        context.takeScreenshot("vibe-inventory-calc");
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            var calc = screen.children().stream().filter(dev.vibe.fabric.screen.CalcPanel.class::isInstance)
                    .map(dev.vibe.fabric.screen.CalcPanel.class::cast).findFirst().orElseThrow();
            var slot = c.player.inventoryMenu.slots.stream().filter(s -> s.getItem().is(Items.DIAMOND)).findFirst().orElseThrow();
            double x = calc.getRight() + 7 + slot.x + 8;
            double y = calc.getY() + slot.y + 8;
            moveScaledInventory(c, x, y);
        });
        context.waitTicks(2);
        context.takeScreenshot("vibe-scaled-slot-tooltip");
        context.runOnClient(c -> {
            pressInventoryMouse(c);
            if (!c.player.inventoryMenu.getCarried().is(Items.DIAMOND))
                throw new AssertionError("Scaled slot position did not pick up its item");
            c.gui.screen().onClose();
            var visual = VibeFabric.MODULES.visuals;
            visual.ambience.enabled().set("On");
            visual.atmosphere.effects.set("Time,Fireflies");
            visual.atmosphere.timeMode.set("Midnight");
            var fireflies = visual.atmosphere.fireflies;
            fireflies.radius.setValue(8d);
            fireflies.size.setValue(.09);
            fireflies.glow.setValue(1.2);
        });
        context.waitTicks(36);
        context.takeScreenshot("vibe-legacy-fireflies");
    }

    private static void clickScaledInventory(net.minecraft.client.Minecraft client, double x, double y) {
        moveScaledInventory(client, x, y);
        pressInventoryMouse(client);
    }

    private static void moveScaledInventory(net.minecraft.client.Minecraft client, double x, double y) {
        var window = client.getWindow();
        float zoom = dev.vibe.fabric.screen.ContainerScale.current(client.gui.screen());
        client.mouseHandler.onMove(window.handle(), x * zoom * window.getScreenWidth() / window.getGuiScaledWidth(),
                y * zoom * window.getScreenHeight() / window.getGuiScaledHeight(), 0, 0);
    }

    private static void pressInventoryMouse(net.minecraft.client.Minecraft client) {
        var window = client.getWindow();
        var button = new MouseButtonInfo(1, 0);
        client.mouseHandler.onButton(window.handle(), button, InputConstants.PRESS);
        client.mouseHandler.onButton(window.handle(), button, InputConstants.RELEASE);
    }

    private static void nanoEsp(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        var groups = java.util.List.of(modules.players, modules.chests, modules.items);
        context.runOnClient(c -> {
            groups.forEach(esp -> esp.modes.set("3D"));
            c.gui.setScreen(new dev.vibe.fabric.screen.EspEditorScreen(c.gui.screen()));
        });
        for (String tab : java.util.List.of("Player ESP", "ChestESP", "ItemESP")) {
            click(context, tab);
            click(context, "3D");
            click(context, "N an o");
            click(context, "ESP off");
            context.waitTicks(5);
            var preview = context.takeScreenshot("nano-editor-" + tab.replace(" ", ""));
            assertNanoRim(preview, -.70, -.15, 0xffa9d8);
        }
        context.runOnClient(c -> c.gui.screen().onClose());
        context.waitForScreen(VibeHome.class);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            var server = session.getServer();
            server.runCommand("tp @a 31.5 -58 30.5 0 7");
            server.runCommand("fill 20 -59 26 42 -59 42 minecraft:polished_deepslate");
            server.runCommand("fill 20 -58 39 42 -51 39 minecraft:deepslate_bricks");
            server.runCommand("setblock 33 -58 35 minecraft:chest");
            server.runCommand("setblock 28 -58 35 minecraft:purple_shulker_box");
            context.waitFor(c -> c.player != null && c.player.blockPosition().getX() == 31
                    && c.level.getBlockEntity(new net.minecraft.core.BlockPos(33, -58, 35)) instanceof ChestBlockEntity, 120);
            context.runOnClient(c -> {
                var dummy = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), "Preview"));
                dummy.setId(264000);
                dummy.setPos(31.5, -58, 35.5);
                dummy.setYRot(180);
                dummy.setYHeadRot(180);
                dummy.yBodyRot = 180;
                c.level.addEntity(dummy);
                var item = new net.minecraft.world.entity.item.ItemEntity(c.level, 30, -57.25, 35,
                        new ItemStack(Items.DIAMOND), 0, 0, 0);
                item.setId(264001);
                item.setNoGravity(true);
                c.level.addEntity(item);
            });
            context.waitTicks(20);
            var world = context.takeScreenshot("nano-world");
            // From left to right, the chest, player, diamond and shulker box.
            assertNanoRim(world, -.43, -.15, 0xffa9d8);
            assertNanoRim(world, -.10, .10, 0xffa9d8);
            assertNanoRim(world, .17, .29, 0xffa9d8);
            assertNanoRim(world, .31, .60, 0xffa9d8);
            verifyCosmeticOutline(context);
            context.runOnClient(c -> {
                for (var esp : groups) {
                    if (!esp.module.active() || esp.mask() != ShaderEffect.NANO.mask) throw new AssertionError(esp.module.name());
                    esp.effects.shaders("Players").get(ShaderEffect.NANO).colorMode.setValue("Global Gradient");
                    var gradient = esp.shaderGradient("Players");
                    gradient.positions.get(0).setValue(.37);
                    gradient.positions.get(2).setValue(.63);
                    gradient.colors.get(0).setValue(0xffff299e);
                    gradient.colors.get(1).setValue(0xff7846fa);
                    gradient.colors.get(2).setValue(0xff2efcfd);
                }
            });
            context.waitTicks(5);
            var gradient = context.takeScreenshot("nano-gradient");
            assertNanoRim(gradient, -.10, .10, 0xffa9d8);
            assertNanoRim(gradient, -.10, .10, 0xabfefe);
            context.runOnClient(c -> {
                c.gui.setScreen(new dev.vibe.fabric.screen.EspEditorScreen(null));
            });
            context.waitTicks(5);
            context.takeScreenshot("nano-editor-gradient");
            context.runOnClient(c -> {
                c.gui.screen().onClose();
                var nano = modules.players.effects.shaders("Players").get(ShaderEffect.NANO);
                nano.colorMode.setValue("Static");
                nano.separateWallColor.setEnabled(true);
                nano.behindWallsColor.setValue(0xff00e0ff);
            });
            server.runCommand("setblock 31 -58 34 minecraft:stone_bricks");
            context.waitTicks(14);
            var wall = context.takeScreenshot("nano-wall");
            assertNanoRim(wall, -.10, .10, 0xffa9d8);
            assertNanoRim(wall, -.10, .10, 0x99f3ff);
            server.runCommand("setblock 31 -58 34 minecraft:air");
            nanoEffects(context);
        }
    }

    private static void nanoEffects(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        var visual = modules.visuals;
        var effects = visual.effects;
        context.runOnClient(c -> {
            var settings = new java.util.Properties();
            settings.setProperty("hud.notifications.shown", "Off");
            VibeFabric.HUD.load(settings);
            modules.items.module.enabled().set("Off");
            modules.chests.module.enabled().set("Off");
            modules.players.effects.shaders("Players").get(ShaderEffect.NANO).color.setValue(0xff76adff);
            visual.hitmarker.enabled().set("On");
            visual.hit.modes.setValue(java.util.Set.of("Torus"));
            visual.hit.torusLifetime.setValue(3500d);
            visual.hit.torusDepth.setEnabled(true);
            var dummy = (RemotePlayer)c.level.getEntity(264000);
            c.hitResult = new net.minecraft.world.phys.EntityHitResult(dummy, dummy.getBoundingBox().getCenter());
            VibeFabric.VISUAL_FEEDBACK.attack(dummy);
            dummy.hurtTime = 10;
            VibeFabric.VISUAL_FEEDBACK.tick(c);
        });
        context.waitTicks(4);
        context.takeScreenshot("shizoid-torus");
        context.runOnClient(c -> visual.hit.torusMode.setValue("N an o"));
        context.waitTicks(7);
        context.takeScreenshot("nano-torus-depth");
        context.runOnClient(c -> visual.hit.torusDepth.setEnabled(false));
        context.waitTicks(4);
        var ring = context.takeScreenshot("nano-torus");
        context.runOnClient(c -> {
            visual.hitmarker.enabled().set("Off");
            modules.players.module.enabled().set("Off");
            c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            c.player.setXRot(28);
            effects.effects.setValue(java.util.Set.of("China Hat", "Trail"));
            effects.trailLength.setValue(6d);
            effects.followHeadPitch.setEnabled(false);
            visual.cosmetics.enabled().set("On");
            c.options.keyRight.setDown(true);
        });
        context.waitTicks(13);
        context.runOnClient(c -> c.options.keyRight.setDown(false));
        context.waitTicks(5);
        var plain = context.takeScreenshot("plain-hat-trail");
        context.runOnClient(c -> {
            effects.trailGlow.setEnabled(true);
            effects.hatGlow.setEnabled(true);
        });
        context.waitTicks(5);
        var cosmetics = context.takeScreenshot("nano-hat-trail");
        context.runOnClient(c -> {
            c.player.setXRot(85);
            effects.hatSegments.setValue(256d);
            effects.hatRadius.setValue(1.5d);
            effects.opacity.setValue(1d);
        });
        context.waitTicks(5);
        var top = context.takeScreenshot("nano-hat-top");
        context.runOnClient(c -> {
            effects.followHeadPitch.setEnabled(true);
            effects.hatRadius.resetToDefault();
            effects.opacity.resetToDefault();
            c.player.setXRot(10);
            effects.trailMode.setValue("Dots");
            effects.trailWidth.setValue(4d);
        });
        context.waitTicks(5);
        context.takeScreenshot("nano-hat-pitch");
        context.runOnClient(c -> {
            visual.cosmetics.enabled().set("Off");
            c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        });
        assertNanoRim(ring, -.50, .50, 0x8cf8fb);
        try {
            var glowing = javax.imageio.ImageIO.read(cosmetics.toFile());
            var original = javax.imageio.ImageIO.read(plain.toFile());
            for (var frame : java.util.List.of(javax.imageio.ImageIO.read(ring.toFile()), glowing)) {
                if ((frame.getRGB(frame.getWidth() / 8, frame.getHeight() / 2) & 0xffffff) == 0)
                    throw new AssertionError("Nano glow replaced the scene");
            }
            // Same stationary camera. Check the halo outside the brim and behind the moving player.
            int height = glowing.getHeight(), center = glowing.getWidth() / 2;
            int brim = 0, trail = 0;
            for (int y = height / 3; y < 4 * height / 5; y++) {
                for (int x = Math.max(0, center - height / 2); x < center; x++) {
                    if ((glowing.getRGB(x, y) & 255) - (original.getRGB(x, y) & 255) < 20) continue;
                    if (y < height * .54 && x > center - height * .18) brim++;
                    if (y > height * .63 && x < center - height * .10) trail++;
                }
            }
            if (brim < 30 || trail < 30) throw new AssertionError("Missing hat or trail glow: " + brim + ", " + trail);
            // From overhead the opaque pink/purple cone must cover every pixel around the apex.
            var hat = javax.imageio.ImageIO.read(top.toFile());
            for (int y = height * 2 / 5; y < height * 3 / 5; y++) {
                for (int x = center - height / 10; x < center + height / 10; x++) {
                    if ((hat.getRGB(x, y) & 255) < 140) throw new AssertionError("Hole in hat at " + x + ", " + y);
                }
            }
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    private static void verifyCosmeticOutline(ClientGameTestContext context) {
        var modules = VibeFabric.MODULES;
        context.runOnClient(c -> {
            modules.items.module.enabled().set("Off");
            modules.chests.module.enabled().set("Off");
            var settings = new java.util.Properties();
            settings.setProperty("hud.notifications.shown", "Off");
            VibeFabric.HUD.load(settings);
            var presets = VibeFabric.EXTENSIONS.getService(dev.vibe.cosmetic.CosmeticPresetManager.class);
            try {
                VibeFabric.FRIENDS.add("Preview", "");
                VibeFabric.FRIENDS.setCosmeticPreset("Preview", presets.getSelected().getId());
            } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
            modules.players.profiles.options().stream().filter(o -> o.label().equals("Friends/Teams Override Colors"))
                    .findFirst().orElseThrow().set("Off");
            modules.all.stream().filter(m -> m.name().equals("Cosmetics")).findFirst().orElseThrow().enabled().set("On");
        });
        context.waitTicks(6);
        var before = context.takeScreenshot("nano-cosmetica-before");
        context.runOnClient(c -> {
            var presets = VibeFabric.EXTENSIONS.getService(dev.vibe.cosmetic.CosmeticPresetManager.class);
            var catalog = VibeFabric.EXTENSIONS.getService(dev.vibe.cosmetic.CosmeticaCatalogService.class);
            var outfit = presets.getSelected();
            for (String accessory : java.util.List.of("Icarus Wings", "Top Hat")) {
                outfit.equip(catalog.items().stream().filter(item -> item.getName().equals(accessory)).findFirst().orElseThrow());
            }
        });
        context.waitTicks(12);
        var after = context.takeScreenshot("nano-cosmetica-outline");
        if (cosmeticRimPixels(after) <= cosmeticRimPixels(before) + 20)
            throw new AssertionError("Cosmetics did not add pixels to the Nano silhouette");
        context.runOnClient(c -> {
            VibeFabric.MODULES.all.stream().filter(m -> m.name().equals("Cosmetics")).findFirst().orElseThrow().enabled().set("Off");
            try { VibeFabric.FRIENDS.remove(VibeFabric.FRIENDS.find("Preview")); }
            catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
            modules.items.module.enabled().set("On");
            modules.chests.module.enabled().set("On");
        });
    }

    private static int cosmeticRimPixels(java.nio.file.Path shot) {
        try {
            var image = javax.imageio.ImageIO.read(shot.toFile());
            int height = image.getHeight(), center = image.getWidth() / 2, count = 0;
            for (int y = height / 5; y < height * 3 / 4; y++) {
                for (int x = Math.max(0, center - height / 4); x < Math.min(image.getWidth(), center + height / 4); x++) {
                    int pixel = image.getRGB(x, y);
                    if ((pixel >> 16 & 255) > 237 && Math.abs((pixel >> 8 & 255) - 169) < 18
                            && Math.abs((pixel & 255) - 216) < 18) count++;
                }
            }
            return count;
        } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
    }

    private static void assertNanoRim(java.nio.file.Path shot, double from, double to, int rgb) {
        try {
            var image = javax.imageio.ImageIO.read(shot.toFile());
            int height = image.getHeight(), center = image.getWidth() / 2;
            int left = Math.max(0, center + (int)(from * height));
            int right = Math.min(image.getWidth(), center + (int)(to * height));
            int matches = 0;
            for (int y = height / 3; y < 3 * height / 4; y++) for (int x = left; x < right; x++) {
                int pixel = image.getRGB(x,y);
                if (Math.abs((pixel >> 16 & 255) - (rgb >> 16 & 255)) < 18
                        && Math.abs((pixel >> 8 & 255) - (rgb >> 8 & 255)) < 18
                        && Math.abs((pixel & 255) - (rgb & 255)) < 18 && ++matches >= 12) return;
            }
            throw new AssertionError("Missing rim " + Integer.toHexString(rgb) + " between " + left + " and " + right + " in " + shot);
        } catch (java.io.IOException error) {
            throw new AssertionError("Could not read " + shot, error);
        }
    }

    private static void click(ClientGameTestContext context, String label) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            for (var listener : screen.children()) {
                if (listener instanceof AbstractButton button && button.getMessage().getString().equals(label)) {
                    double x = button.getX() + button.getWidth() * .5;
                    double y = button.getY() + button.getHeight() * .5;
                    client.setLastInputType(InputType.MOUSE);
                    if (!button.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)), false)) {
                        throw new AssertionError("Click refused: " + label);
                    }
                    return;
                }
            }
            throw new AssertionError("Missing control: " + label);
        });
    }

    private static void setInput(ClientGameTestContext context, String value) {
        context.runOnClient(client -> client.gui.screen().children().stream()
                .filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow().setValue(value));
    }
}
