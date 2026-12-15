package dev.vibe.fabric.screen;

import dev.vibe.ui.menu.MenuTheme;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

public final class MenuShaderSmoke {
    private MenuShaderSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var failed = new ArrayList<String>();
        for (String name : LegacyShaderCatalog.names()) {
            if (!context.computeOnClient(client -> {
                var theme = new MenuTheme();
                theme.shader = name;
                var target = MenuBackdrops.thumbnail(theme);
                if (target == null) return false;
                target.destroyBuffers();
                return true;
            })) failed.add(name);
        }
        if (!failed.isEmpty()) throw new AssertionError("Menu shaders failed: " + failed);
    }
}
