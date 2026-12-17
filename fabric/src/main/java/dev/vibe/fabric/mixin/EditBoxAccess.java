package dev.vibe.fabric.mixin;

import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EditBox.class)
public interface EditBoxAccess {
    @Accessor("highlightPos")
    int vibe$highlight();
    @Accessor("displayPos")
    void vibe$displayStart(int index);
}
