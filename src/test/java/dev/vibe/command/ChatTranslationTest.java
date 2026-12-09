package dev.vibe.command;

import dev.vibe.identity.ClientIdentity;
import dev.vibe.path.PathTestFixture;
import java.util.Arrays;
import net.minecraft.client.gui.FontRenderer;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.lwjgl.input.Keyboard;
import static org.junit.Assert.*;

public class ChatTranslationTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void outgoingPreferencesStartOffAndPersistLanguageAndToggle() throws Exception {
        ClientIdentity identity = new ClientIdentity(temporary.getRoot());
        assertFalse(identity.isOutgoingChatTranslated());
        assertEquals("Chinese", identity.getOutgoingChatLanguage());
        ChatTranslationControls controls = new ChatTranslationControls();
        FontRenderer font = PathTestFixture.allocate(FontRenderer.class);
        int[] widths = new int[256];
        Arrays.fill(widths, 6);
        PathTestFixture.set(FontRenderer.class, font, "charWidth", widths);
        controls.init(font, 480, 300);
        assertFalse(controls.click(identity, 290, 14, 0));
        assertTrue(controls.click(identity, 290, 258, 0));
        assertTrue(identity.isOutgoingChatTranslated());
        assertTrue(controls.click(identity, 440, 258, 0));
        assertTrue(controls.hovered(440, 220));
        for (char character : "Dutch".toCharArray()) assertTrue(controls.keyTyped(identity, character, Keyboard.KEY_NONE));
        assertTrue(controls.keyTyped(identity, '\r', Keyboard.KEY_RETURN));
        assertEquals("Dutch", identity.getOutgoingChatLanguage());

        ClientIdentity saved = new ClientIdentity(temporary.getRoot());
        assertTrue(saved.isOutgoingChatTranslated());
        assertEquals("Dutch", saved.getOutgoingChatLanguage());
    }

    @Test
    public void outgoingTranslationKeepsCommandsOnTheOriginalPathAndRejectsTranslatedCommands() {
        assertTrue(VibeChatGui.translatable("  gg!  "));
        assertFalse(VibeChatGui.translatable("   "));
        assertFalse(VibeChatGui.translatable("  /play again"));
        assertFalse(VibeChatGui.translatable(".help"));
        assertEquals("hello world", VibeChatGui.outgoingText(" \u00a7ahello\r\nworld "));
        assertFalse(VibeChatGui.translatable(VibeChatGui.outgoingText("\r\n\u00a7a/op example")));
    }
}
