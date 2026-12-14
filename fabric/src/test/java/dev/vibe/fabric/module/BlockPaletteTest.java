package dev.vibe.fabric.module;

import net.minecraft.resources.Identifier;
import org.junit.Test;
import static org.junit.Assert.*;

public class BlockPaletteTest {
    @Test public void independentlyTogglesAndRestoresLayers() {
        var palette = new BlockPalette();
        var diamond = Identifier.withDefaultNamespace("diamond_ore");
        var old = "minecraft:diamond_ore,Cyan,White,25,100,2";
        var rule = palette.rules(old).get(diamond);
        assertFalse(rule.tracer().enabled());
        var changed = rule.with(0, rule.outline().toggle()).with(1, rule.fill().colored(0x44776655))
                .with(2, rule.tracer().colored(0xffbb33aa).toggle());
        var encoded = palette.update(old, diamond, changed);
        var restored = new BlockPalette().rules(encoded).get(diamond);
        assertEquals(changed, restored);
        assertFalse(restored.outline().enabled());
        assertEquals(0x44776655, restored.fill().argb(0));
        assertEquals(0xffbb33aa, restored.tracer().argb(0));
        assertTrue(restored.tracer().enabled());
        assertTrue(palette.update(encoded, diamond, null).isEmpty());
        assertNotEquals(BlockPalette.natural(diamond, 0x888888),
                BlockPalette.natural(Identifier.withDefaultNamespace("gold_ore"), 0x888888));
    }
}
