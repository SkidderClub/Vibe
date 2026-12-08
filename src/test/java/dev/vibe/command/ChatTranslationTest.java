package dev.vibe.command;

import dev.vibe.identity.ClientIdentity;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ChatTranslationTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void outgoingPreferencesStartOffAndPersistLanguageAndToggle() throws Exception {
        ClientIdentity identity = new ClientIdentity(temporary.getRoot());
        assertFalse(identity.isOutgoingChatTranslated());
        assertEquals("Chinese", identity.getOutgoingChatLanguage());
        ChatTranslationControls controls = new ChatTranslationControls();
        assertTrue(controls.click(identity, 480, 300, 290, 12, 0));
        assertTrue(identity.isOutgoingChatTranslated());
        assertTrue(controls.click(identity, 480, 300, 440, 12, 0));
        assertTrue(controls.scroll(480, 300, 440, 50, -120));
        assertTrue(controls.click(identity, 480, 300, 440, 32, 0));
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
