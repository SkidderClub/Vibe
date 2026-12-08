package dev.vibe.event;

import dev.vibe.Vibe;
import dev.vibe.easter.HolidayCalendar;
import dev.vibe.launcher.LauncherBridge;
import dev.vibe.ui.menu.AprilColorQuizGui;
import dev.vibe.ui.menu.GamertagSetupGui;
import dev.vibe.ui.account.AccountManagerGui;
import dev.vibe.ui.menu.MainMenuShaderManager;
import dev.vibe.ui.menu.ShaderMenuGui;
import dev.vibe.ui.menu.MainMenuPresentation;
import dev.vibe.ui.menu.MenuThemesGui;
import dev.vibe.ui.menu.VibeMenuButton;
import dev.vibe.ui.menu.LicensesGui;
import dev.vibe.ui.menu.LanguagePickerGui;
import static dev.vibe.ui.menu.MainMenuPresentation.CHANGELOG_BUTTON_ID;
import static dev.vibe.ui.menu.MainMenuPresentation.DISCORD_BUTTON_ID;
import static dev.vibe.ui.menu.MainMenuPresentation.SHADER_BUTTON_ID;
import static dev.vibe.ui.menu.MainMenuPresentation.THEMES_BUTTON_ID;
import static dev.vibe.ui.menu.MainMenuPresentation.LICENSES_BUTTON_ID;
import java.awt.Desktop;
import java.lang.reflect.Field;
import java.net.URI;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL20;

/** Adds Vibe branding and controls without replacing GuiMainMenu or other mods' buttons. */
public final class MainMenuEvents {
    private final MainMenuShaderManager shaders = new MainMenuShaderManager();
    private Field buttonListField;
    private MainMenuPresentation presentation;
    private boolean firstTitle = true;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onGlassMenuOpen(GuiOpenEvent event) {
        dev.vibe.ui.menu.MenuTransitions.open(Minecraft.getMinecraft().currentScreen, event.gui);
    }

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui != null && event.gui.getClass() == GuiSelectWorld.class) {
            GuiScreen parent = new GuiMainMenu();
            for (Field field : GuiSelectWorld.class.getDeclaredFields()) if (field.getType() == GuiScreen.class) {
                try { field.setAccessible(true); Object value = field.get(event.gui); if (value instanceof GuiScreen) parent = (GuiScreen) value; }
                catch (ReflectiveOperationException ignored) { }
            }
            event.gui = new dev.vibe.ui.menu.WorldBrowserGui(parent, shaders);
            return;
        }
        if (event.gui != null && event.gui.getClass() == net.minecraft.client.gui.GuiMultiplayer.class) {
            GuiScreen parent = new GuiMainMenu();
            for (Field field : net.minecraft.client.gui.GuiMultiplayer.class.getDeclaredFields()) {
                if (field.getType() != GuiScreen.class) continue;
                try { field.setAccessible(true); Object value = field.get(event.gui); if (value instanceof GuiScreen) parent = (GuiScreen) value; }
                catch (ReflectiveOperationException ignored) { }
            }
            event.gui = new dev.vibe.ui.server.ServerBrowserGui(parent, shaders, Vibe.getInstance().getServerBrowser());
            return;
        }
        if (!(event.gui instanceof GuiMainMenu)) return;
        Minecraft mc = Minecraft.getMinecraft();
        // Apply and persist the fresh-profile default before displayGuiScreen
        // computes ScaledResolution. Existing options, including Auto, are kept.
        if (!new java.io.File(mc.mcDataDir, "options.txt").isFile()) {
            mc.gameSettings.guiScale = 2; // Normal
            mc.gameSettings.saveOptions();
        }
        if (startupQuiz(LocalDate.now())) {
            event.gui = new AprilColorQuizGui(event.gui, shaders);
            return;
        }
        if (!Vibe.getInstance().getIdentity().isConfigured()) {
            event.gui = new GamertagSetupGui(shaders, Vibe.getInstance().getIdentity());
        } else if (LauncherBridge.consumeAccountsRequest(mc.mcDataDir)) {
            // Use Vibe's own protected Microsoft/offline account flow, not a
            // second launcher implementation that would have to handle tokens.
            event.gui = new AccountManagerGui(event.gui, shaders, Vibe.getInstance().getAccountManager());
        } else if (LauncherBridge.consumeGta7Request(mc.mcDataDir)) {
            LauncherBridge.clearGta7Request(mc.mcDataDir);
            event.gui = new dev.vibe.ui.game.Gta7Gui(Vibe.getInstance().getModuleManager()
                    .getModule(dev.vibe.module.impl.meme.Gta7Module.class));
        } else if (LauncherBridge.consumeGta8Request(mc.mcDataDir)) {
            event.gui = new dev.vibe.ui.game.Gta8Gui(Vibe.getInstance().getModuleManager()
                    .getModule(dev.vibe.module.impl.meme.Gta8Module.class));
        }
    }

    boolean startupQuiz(LocalDate date) {
        if (!firstTitle) return false;
        firstTitle = false;
        return HolidayCalendar.isAprilFools(date);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onMenuInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.gui instanceof GuiIngameMenu || event.gui instanceof net.minecraft.client.gui.GuiScreenAddServer
                || event.gui instanceof net.minecraft.client.gui.GuiScreenServerList
                || event.gui instanceof net.minecraft.client.multiplayer.GuiConnecting
                || event.gui instanceof net.minecraft.client.gui.GuiDisconnected) {
            for (int i = 0; i < event.buttonList.size(); i++) {
                GuiButton original = event.buttonList.get(i);
                if (original.getClass() == GuiButton.class) {
                    GuiButton replacement = new VibeMenuButton(original,"",false,event.gui instanceof GuiIngameMenu?original.id==1:original.id==4);
                    // The resource-pack selector keeps a direct reference to its button.
                    // Retain that reference so native label/enabled updates reach the styled control.
                    for (Class<?> type = event.gui.getClass(); type != null && type != GuiScreen.class; type = type.getSuperclass()) {
                        for (Field field : type.getDeclaredFields()) if (field.getType() == GuiButton.class) {
                            try { field.setAccessible(true); if (field.get(event.gui) == original) field.set(event.gui, replacement); }
                            catch (ReflectiveOperationException ignored) { }
                        }
                    }
                    event.buttonList.set(i, replacement);
                }
            }
        }
        if (event.gui instanceof GuiIngameMenu) {
            boolean exists = false;
            for (GuiButton button : event.buttonList) if (button.id == LICENSES_BUTTON_ID) exists = true;
            if (!exists) event.buttonList.add(new VibeMenuButton(new GuiButton(LICENSES_BUTTON_ID,
                    6, event.gui.height - 26, 156, 20, "Licenses & credits")));
        }
        if (!(event.gui instanceof GuiMainMenu)) return;
        presentation = new MainMenuPresentation(event.gui.width, event.gui.height);
        presentation.prepare(event.buttonList);
    }

    @SubscribeEvent
    public void onMenuDraw(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if(event.gui instanceof GuiIngameMenu){
            event.setCanceled(true);Minecraft mc=Minecraft.getMinecraft();
            List<GuiButton> buttons=getButtons(event.gui);int[] panel=pausePanelBounds(event.gui,buttons);
            Gui.drawRect(0,0,event.gui.width,event.gui.height,0x60070D17);
            dev.vibe.ui.menu.MenuGlass.begin(event.gui,null,event.gui.width,event.gui.height);
            try{
                dev.vibe.ui.menu.AccountScreenStyle.window(panel[0],panel[1],panel[2],panel[3]);
                dev.vibe.ui.menu.AccountScreenStyle.title("Game menu",panel[0]+14,panel[1]+8);
                for(GuiButton button:buttons)button.drawButton(mc,event.mouseX,event.mouseY);
            }finally{dev.vibe.ui.menu.MenuGlass.end();}return;
        }
        if (!(event.gui instanceof GuiMainMenu)) return;
        Vibe.getInstance().updateWindowTitle();
        List<GuiButton> buttons = getButtons(event.gui);
        ScaledResolution resolution = new ScaledResolution(Minecraft.getMinecraft());
        // Own every frame, including the first frame after init/resize/return.
        // A shader failure still paints a usable Vibe menu over an opaque base.
        event.setCanceled(true);
        try {
            shaders.draw(resolution.getScaledWidth(), resolution.getScaledHeight());
        } catch (RuntimeException ignored) {
            Minecraft mc = Minecraft.getMinecraft();
            GL20.glUseProgram(0);
            mc.getFramebuffer().bindFramebuffer(true);
            mc.entityRenderer.setupOverlayRendering();
            Gui.drawRect(0, 0, resolution.getScaledWidth(), resolution.getScaledHeight(), 0xFF111218);
        }
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        dev.vibe.ui.menu.MenuGlass.begin(event.gui, shaders, resolution.getScaledWidth(), resolution.getScaledHeight());
        try {
        if (presentation == null) presentation = new MainMenuPresentation(resolution.getScaledWidth(), resolution.getScaledHeight());
        presentation.draw(resolution.getScaledWidth(), resolution.getScaledHeight(), event.mouseX, event.mouseY);
        String loaded = Vibe.getInstance().getLoadedCountsText();
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(loaded,
                resolution.getScaledWidth() - Minecraft.getMinecraft().fontRendererObj.getStringWidth(loaded) - 9, 6,
                0xFFFFFFFF);
        // Re-draw the live shared button list after the shader. Forge and other
        // mods can still add regular GuiButton instances through InitGuiEvent.
        for (GuiButton button : buttons) {
            button.drawButton(Minecraft.getMinecraft(), event.mouseX, event.mouseY);
        }
        presentation.drawOverlay(resolution.getScaledWidth(), resolution.getScaledHeight(), event.mouseX, event.mouseY);
        } finally { dev.vibe.ui.menu.MenuGlass.end(); }
        event.setCanceled(true);
    }

    /** Fit the central actions; reconnect and license controls keep their own positions outside this card. */
    private static int[] pausePanelBounds(GuiScreen screen,List<GuiButton> buttons){
        int center=screen.width/2,left=center-100,right=center+100,first=Integer.MAX_VALUE,last=0;
        for(GuiButton button:buttons)if(button.visible&&button.width>0&&button.height>0
                &&button.xPosition>=center-110&&button.xPosition+button.width<=center+110){
            left=Math.min(left,button.xPosition);right=Math.max(right,button.xPosition+button.width);
            first=Math.min(first,button.yPosition);last=Math.max(last,button.yPosition+button.height);
        }
        if(first==Integer.MAX_VALUE){first=screen.height/4+8;last=first;}
        int top=Math.max(8,first-32),bottom=Math.min(screen.height-8,last+12);
        return new int[]{left-12,top,right-left+24,Math.max(40,bottom-top)};
    }

    @SubscribeEvent
    public void onServerFormBackground(GuiScreenEvent.BackgroundDrawnEvent event) {
        if(Minecraft.getMinecraft().theWorld!=null||!(event.gui instanceof net.minecraft.client.gui.GuiScreenAddServer
                ||event.gui instanceof net.minecraft.client.gui.GuiScreenServerList
                ||event.gui instanceof net.minecraft.client.multiplayer.GuiConnecting
                ||event.gui instanceof net.minecraft.client.gui.GuiDisconnected))return;
        // Own the complete backdrop after vanilla's gradient, before form controls.
        dev.vibe.ui.GuiRenderState.prepare(false);
        Gui.drawRect(0,0,event.gui.width,event.gui.height,0xFF111218);
        try {shaders.draw(event.gui.width,event.gui.height);}
        catch(RuntimeException ignored) {
            GL20.glUseProgram(0);Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(true);
            Minecraft.getMinecraft().entityRenderer.setupOverlayRendering();
            Gui.drawRect(0,0,event.gui.width,event.gui.height,0xFF111218);
        }
        dev.vibe.ui.menu.MenuGlass.begin(event.gui,shaders,event.gui.width,event.gui.height);
        int w=Math.min(480,event.gui.width-24),h=Math.min(260,event.gui.height-24);
        dev.vibe.ui.menu.AccountScreenStyle.window((event.gui.width-w)/2,(event.gui.height-h)/2,w,h);
        glassForm=event.gui;
    }

    private GuiScreen glassForm;
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void finishServerForm(GuiScreenEvent.DrawScreenEvent.Post event){
        if(glassForm==event.gui){dev.vibe.ui.menu.MenuGlass.end();glassForm=null;}
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onMenuMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!(event.gui instanceof GuiMainMenu) || presentation == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        int x = Mouse.getEventX() * event.gui.width / mc.displayWidth;
        int y = event.gui.height - Mouse.getEventY() * event.gui.height / mc.displayHeight - 1;
        if (Mouse.getEventButton() == 0 && Mouse.getEventButtonState() && presentation.isLanguageHit(x, y, event.gui.height)) {
            mc.displayGuiScreen(new LanguagePickerGui(event.gui, shaders));
            event.setCanceled(true);
            return;
        }
        if (Mouse.getEventButton() == 0 && Mouse.getEventButtonState() && presentation.isAccountHit(x, y)) {
            mc.displayGuiScreen(new AccountManagerGui(event.gui, shaders, Vibe.getInstance().getAccountManager()));
            event.setCanceled(true);
            return;
        }
        if (presentation.mouseInput(x, y, Mouse.getEventDWheel(), Mouse.getEventButton(), Mouse.getEventButtonState())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onMenuKey(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        // Menus consume key events before Forge's in-world KeyInputEvent.
        dev.vibe.module.impl.client.ClickGuiModule click = Vibe.getInstance().getModuleManager()
                .getModule(dev.vibe.module.impl.client.ClickGuiModule.class);
        if (Minecraft.getMinecraft().theWorld == null && Keyboard.getEventKeyState()
                && !Keyboard.isRepeatEvent() && click != null && click.getKey() != Keyboard.KEY_NONE
                && Keyboard.getEventKey() == click.getKey()
                && (event.gui instanceof GuiMainMenu || event.gui instanceof net.minecraft.client.gui.GuiMultiplayer
                    || event.gui instanceof dev.vibe.ui.server.ServerBrowserGui
                    || event.gui instanceof net.minecraft.client.gui.GuiDisconnected || event.gui instanceof GuiSelectWorld)) {
            Vibe.getInstance().openClickGui();
            event.setCanceled(true);
            return;
        }
        if (event.gui instanceof GuiMainMenu && presentation != null && Keyboard.getEventKeyState()
                && presentation.keyInput(Keyboard.getEventKey())) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onMenuButton(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if ((event.gui instanceof GuiMainMenu || event.gui instanceof GuiIngameMenu) && event.button != null
                && event.button.id == LICENSES_BUTTON_ID) {
            Minecraft.getMinecraft().displayGuiScreen(new LicensesGui(event.gui, shaders));
            event.setCanceled(true);
            return;
        }
        if (!(event.gui instanceof GuiMainMenu) || event.button == null) return;
        if (event.button.id == SHADER_BUTTON_ID) {
            Minecraft.getMinecraft().displayGuiScreen(new ShaderMenuGui(event.gui, shaders));
            event.setCanceled(true);
        } else if (event.button.id == CHANGELOG_BUTTON_ID) {
            if (presentation != null) presentation.toggleChangelog();
            event.setCanceled(true);
        } else if (event.button.id == THEMES_BUTTON_ID) {
            Minecraft.getMinecraft().displayGuiScreen(new MenuThemesGui(event.gui, shaders));
            event.setCanceled(true);
        } else if (event.button.id == DISCORD_BUTTON_ID) {
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(new URI("https://discord.gg/ehv2UKbSvW"));
                }
            } catch (Exception ignored) {
            }
            event.setCanceled(true);
        }
    }

    @SuppressWarnings("unchecked")
    private List<GuiButton> getButtons(GuiScreen screen) {
        try {
            if (buttonListField == null) {
                for (String name : new String[] {"buttonList", "field_146292_n"}) {
                    try {
                        buttonListField = GuiScreen.class.getDeclaredField(name);
                        buttonListField.setAccessible(true);
                        break;
                    } catch (NoSuchFieldException ignored) {
                    }
                }
            }
            if (buttonListField != null) {
                Object value = buttonListField.get(screen);
                if (value instanceof List) return (List<GuiButton>) value;
            }
        } catch (Exception ignored) {
        }
        return Collections.emptyList();
    }
}
