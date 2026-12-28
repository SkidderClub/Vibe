package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.ParticleTarget;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.ui.render.GuiParticleField;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.lwjgl.sdl.SDLMouse;

/** GUI render adapter for Legacy's particle field. */
public final class GuiParticleOverlay {
    private static final GuiParticleField CLICK_GUI = new GuiParticleField();
    private static final GuiParticleField TOOLS = new GuiParticleField();
    private static final GuiParticleField VANILLA = new GuiParticleField();

    private GuiParticleOverlay() { }

    public static boolean behindControls(Screen screen) {
        return screen instanceof ClickGui || screen instanceof InventoryEditorScreen || screen instanceof FriendScreen
                || screen instanceof NesScreen || screen instanceof KeybindScreen || screen instanceof BoardGameScreen || screen instanceof EspEditorScreen
                || screen instanceof ToolScreen.Profiles || screen instanceof ParticleTarget && !(screen instanceof dev.vibe.fabric.arcade.ArcadeScreen);
    }

    public static void extract(Screen screen, GuiGraphicsExtractor graphics, boolean behindControls) {
        var settings = VibeFabric.MODULES.guiParticles;
        var field = screen instanceof ClickGui ? CLICK_GUI : behindControls ? TOOLS : VANILLA;
        if (!settings.module.active() || !selected(screen, settings.targets)) {
            field.reset();
            return;
        }
        int buttons = SDLMouse.SDL_GetMouseState(null, null);
        var modes = settings.modes.choices().stream().filter(settings.modes::selected).toList();
        field.draw(graphics.guiWidth(), graphics.guiHeight(), settings.count.number(), (float)settings.speed.decimal(),
                (float)settings.force.decimal(), settings.primary.argb(), settings.secondary.argb(), modes,
                graphics.mouseX(), graphics.mouseY(), (buttons & SDLMouse.SDL_BUTTON_LMASK) != 0,
                (buttons & SDLMouse.SDL_BUTTON_RMASK) != 0, System.currentTimeMillis(), new GuiParticleField.Sink() {
                    @Override public void dot(int x, int y, int color) { graphics.fill(x, y, x + 1, y + 1, color); }
                    @Override public void shape(String mode, float x, float y, float radius, float turn, float age, int color) {
                        LegacyMenuPaint.particle(graphics, mode, x, y, radius, turn, age, color);
                    }
                });
    }

    static boolean selected(Screen screen, Option targets) {
        return switch (screen) {
            case ClickGui ignored -> targets.selected("ClickGUI");
            case InventoryEditorScreen ignored -> targets.selected("Inventory Editor");
            case FriendScreen ignored -> targets.selected("Friend Editor");
            case KeybindScreen ignored -> targets.selected("Keybind Editor");
            case NesScreen ignored -> targets.selected("NES Emulator");
            case BoardGameScreen ignored -> targets.selected("Meme Games");
            case ParticleTarget target -> target.particleTarget() != null && targets.selected(target.particleTarget());
            case ToolScreen.Profiles ignored -> targets.selected("Config Editor");
            case EspEditorScreen ignored -> targets.selected("ESP Editor");
            case InventoryScreen ignored -> targets.selected("Inventory");
            case CreativeModeInventoryScreen ignored -> targets.selected("Inventory");
            case ContainerScreen ignored -> targets.selected("Chest");
            case PauseScreen ignored -> targets.selected("Escape");
            case AnvilScreen ignored -> targets.selected("Anvil");
            case DispenserScreen ignored -> targets.selected("Dropper") || targets.selected("Thrower");
            case AbstractContainerScreen<?> ignored -> targets.selected("Other");
            default -> false;
        };
    }
}
