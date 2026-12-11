package dev.vibe.ui.render;

import dev.vibe.Vibe;
import dev.vibe.module.impl.client.ParticlesModule;
import dev.vibe.ui.GuiRenderState;
import dev.vibe.ui.RenderUtils;
import dev.vibe.ui.game.Gta7Gui;
import dev.vibe.ui.game.MemeGameGui;
import dev.vibe.ui.game.NesEmulatorGui;
import dev.vibe.ui.game.SlotsGui;
import dev.vibe.ui.screen.ConfigEditorGui;
import dev.vibe.extension.ParticleTargetScreen;
import dev.vibe.ui.screen.EspEditorGui;
import dev.vibe.ui.screen.FriendEditorGui;
import dev.vibe.ui.screen.InventoryEditorGui;
import dev.vibe.ui.screen.KeybindEditorGui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Mouse;

/** Lightweight force-field particles for Vibe GUI overlays. */
public final class ParticlesRenderer {

    private final Minecraft minecraft = Minecraft.getMinecraft();
    private final GuiParticleField field = new GuiParticleField();

    public void draw(GuiScreen screen) {
        ParticlesModule module = Vibe.getInstance().getModuleManager().getModule(ParticlesModule.class);
        if (module == null || !module.isEnabled() || screen == null || !shouldRender(module, screen)) {
            field.reset();
            return;
        }
        ScaledResolution resolution = new ScaledResolution(minecraft);
        int width = resolution.getScaledWidth(), height = resolution.getScaledHeight();
        float mouseX = Mouse.getX() * width / (float)minecraft.displayWidth;
        float mouseY = height - Mouse.getY() * height / (float)minecraft.displayHeight - 1;
        List<String> modes = new ArrayList<>();
        for (String mode : module.getModes().getOptions()) if (module.getModes().isSelected(mode)) modes.add(mode);
        GuiRenderState.prepare(false);
        try {
            field.draw(width, height, module.getCount().getInt(), module.getSpeed().getFloat(), module.getInteraction().getFloat(),
                    module.getPrimary().getArgb(), module.getSecondary().getArgb(), modes, mouseX, mouseY,
                    Mouse.isButtonDown(0), Mouse.isButtonDown(1), System.currentTimeMillis(), Gui::drawRect);
        } finally { GuiRenderState.prepare(false); }
    }

    private boolean shouldRender(ParticlesModule module, GuiScreen screen) {
        if (screen instanceof dev.vibe.ui.clickgui.VibeClickGui) return module.getGuiTargets().isSelected("ClickGUI");
        if (screen instanceof net.minecraft.client.gui.inventory.GuiInventory
                || screen instanceof net.minecraft.client.gui.inventory.GuiContainerCreative) return module.getGuiTargets().isSelected("Inventory");
        if (screen instanceof InventoryEditorGui) return module.getGuiTargets().isSelected("Inventory Editor");
        if (screen instanceof FriendEditorGui) return module.getGuiTargets().isSelected("Friend Editor");
        if (screen instanceof ConfigEditorGui) return module.getGuiTargets().isSelected("Config Editor");
        if (screen instanceof KeybindEditorGui) return module.getGuiTargets().isSelected("Keybind Editor");
        if (screen instanceof EspEditorGui) return module.getGuiTargets().isSelected("ESP Editor");
        if (screen instanceof ParticleTargetScreen) return module.getGuiTargets().isSelected(((ParticleTargetScreen) screen).particleTarget());
        if (screen instanceof NesEmulatorGui) return module.getGuiTargets().isSelected("NES Emulator");
        if (screen instanceof Gta7Gui) return module.getGuiTargets().isSelected("GTA7");
        if (screen instanceof MemeGameGui) return module.getGuiTargets().isSelected("Meme Games");
        if (screen instanceof SlotsGui) return module.getGuiTargets().isSelected("Meme Games");
        if (screen instanceof net.minecraft.client.gui.inventory.GuiChest) return module.getGuiTargets().isSelected("Chest");
        if (screen instanceof net.minecraft.client.gui.GuiIngameMenu) return module.getGuiTargets().isSelected("Escape");
        String simple = screen.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
        if (simple.contains("repair") || simple.contains("anvil")) return module.getGuiTargets().isSelected("Anvil");
        if (screen instanceof net.minecraft.client.gui.inventory.GuiDispenser) {
            return module.getGuiTargets().isSelected("Dropper") || module.getGuiTargets().isSelected("Thrower");
        }
        return screen instanceof net.minecraft.client.gui.inventory.GuiContainer && module.getGuiTargets().isSelected("Other");
    }

}
