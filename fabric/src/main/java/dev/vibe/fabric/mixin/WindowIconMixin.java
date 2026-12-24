package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.platform.Window;
import java.io.InputStream;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The ghost in the title bar, the taskbar and the window switcher. */
@Mixin(Window.class)
abstract class WindowIconMixin {
    @ModifyVariable(method = "setIcon(Ljava/util/List;)V", at = @At("HEAD"), argsOnly = true)
    private List<IoSupplier<InputStream>> vibe$ghostIcon(List<IoSupplier<InputStream>> original) {
        List<String> names = IntStream.of(256, 48, 32, 16).mapToObj(size -> "/assets/vibe/branding/icon-" + size + ".png").toList();
        if (names.stream().anyMatch(name -> WindowIconMixin.class.getResource(name) == null)) return original;
        return names.stream().<IoSupplier<InputStream>>map(name -> () -> WindowIconMixin.class.getResourceAsStream(name)).toList();
    }
}
