package dev.vibe.module.impl.visual;

import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.MultiSelectSetting;
import dev.vibe.setting.NumberSetting;
import java.util.Collections;
import org.lwjgl.input.Keyboard;

/** Highlights dropped item entities, with an inventory-aware smart filter. */
public final class ItemEspModule extends Module {
    private final MultiSelectSetting modes = addSetting(new MultiSelectSetting("Modes",
            EspModule.ShaderEffect.modes("3D"), Collections.singletonList("3D")));
    private final EspModule.ShaderOptions shaders = new EspModule.ShaderOptions(modes, this::addSetting);
    private final Esp2DSettings.Gradient gradient = new Esp2DSettings.Gradient("Global Gradient",
            shaders::usesGradient, this::addSetting);
    private final ColorSetting color = addSetting(new ColorSetting("Color", 0xFF2DE2C2, this::is3D));
    private final BooleanSetting outline = addSetting(new BooleanSetting("Outline", true, this::is3D));
    private final ColorSetting outlineColor = addSetting(new ColorSetting("Outline Color", 0xFFFFFFFF,
            () -> is3D() && outline.isEnabled()));
    private final NumberSetting lineWidth = addSetting(new NumberSetting("Line Width", 1.5D, 1.0D, 5.0D, 0.5D, this::is3D));
    private final BooleanSetting smart = addSetting(new BooleanSetting("Smart", false));

    public ItemEspModule() {
        super("ItemESP", "Highlight dropped items", Category.VISUAL, Keyboard.KEY_NONE);
    }
    public MultiSelectSetting getModes() { return modes; }
    public boolean is3D() { return modes.isSelected("3D"); }
    public EspModule.ShaderOptions getShaders() { return shaders; }
    public Esp2DSettings.Gradient getGradient() { return gradient; }
    public ColorSetting getColor() { return color; }
    public BooleanSetting getOutline() { return outline; }
    public ColorSetting getOutlineColor() { return outlineColor; }
    public NumberSetting getLineWidth() { return lineWidth; }
    public BooleanSetting getSmart() { return smart; }
}
