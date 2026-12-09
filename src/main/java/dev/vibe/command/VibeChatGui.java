package dev.vibe.command;

import dev.vibe.Vibe;
import dev.vibe.chat.ChatTranslator;
import dev.vibe.identity.ClientIdentity;
import dev.vibe.ui.menu.MenuGlass;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C14PacketTabComplete;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Keeps Minecraft's chat controls while adding Vibe commands and translation. */
public final class VibeChatGui extends GuiChat {
    private String[] localResponse;
    private final ChatTranslationControls translationControls = new ChatTranslationControls();
    private CompletableFuture<String> translation;
    private String translationStatus = "";
    private boolean translationPressed;

    @Override
    public void initGui() {
        super.initGui();
        translationControls.init(fontRendererObj, width, height);
        translationPressed = false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        translationControls.tick();
    }

    @Override
    public void handleKeyboardInput() throws IOException {
        char character = Keyboard.getEventCharacter();
        // LWJGL emits committed IME text without a corresponding key press.
        // Vanilla only dispatches key-down events, so consume these characters here.
        if (!Keyboard.getEventKeyState() && Keyboard.getEventKey() == Keyboard.KEY_NONE
                && ChatAllowedCharacters.isAllowedCharacter(character)) {
            keyTyped(character, Keyboard.KEY_NONE);
            return;
        }
        super.handleKeyboardInput();
    }

    @Override
    protected void keyTyped(char character, int key) throws IOException {
        String draft = inputField.getText();
        ClientIdentity identity = identity();
        if (identity != null) {
            String target = identity.getOutgoingChatLanguage();
            if (translationControls.keyTyped(identity, character, key)) {
                if (!target.equals(identity.getOutgoingChatLanguage())) invalidateTranslation();
                return;
            }
        }
        if ((key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER)
                && identity != null && identity.isOutgoingChatTranslated() && translatable(draft)) {
            if (translation == null && mc.thePlayer != null) translateAndSend(draft, identity);
            return;
        }
        super.keyTyped(character, key);
        if (!draft.equals(inputField.getText())) invalidateTranslation();
    }

    private void translateAndSend(String draft, ClientIdentity identity) {
        String original = draft.trim();
        String target = identity.getOutgoingChatLanguage();
        EntityPlayerSP player = mc.thePlayer;
        Object world = mc.theWorld;
        NetHandlerPlayClient connection = mc.getNetHandler();
        CompletableFuture<String> request = ChatTranslator.translate(original, target);
        translation = request;
        translationStatus = "Translating…";
        request.whenComplete((result, error) -> mc.addScheduledTask(() -> {
            if (translation != request) return;
            translation = null;
            translationStatus = "";
            if (mc.currentScreen != this || player != mc.thePlayer || world != mc.theWorld
                    || connection != mc.getNetHandler() || !draft.equals(inputField.getText())
                    || !identity.isOutgoingChatTranslated() || !target.equals(identity.getOutgoingChatLanguage())) return;
            if (error != null) {
                translationStatus = ChatTranslator.failureMessage(error);
                return;
            }
            String message = outgoingText(result);
            if (!translatable(message)) {
                translationStatus = "The service did not return a valid chat message.";
                return;
            }
            if (message.length() > inputField.getMaxStringLength()) {
                translationStatus = "Translation is too long. Shorten your message and retry.";
                return;
            }
            mc.ingameGUI.getChatGUI().addToSentMessages(original);
            super.sendChatMessage(message, false);
            mc.displayGuiScreen(null);
        }));
    }

    static boolean translatable(String draft) {
        String text = draft.trim();
        return !text.isEmpty() && !text.startsWith("/") && !text.startsWith(".");
    }

    static String outgoingText(String translation) {
        return ChatAllowedCharacters.filterAllowedCharacters(EnumChatFormatting.getTextWithoutFormattingCodes(
                translation.replaceAll("[\\s\\p{Cntrl}]+", " "))).trim();
    }

    private void invalidateTranslation() {
        CompletableFuture<String> request = translation;
        translation = null;
        translationStatus = "";
        if (request != null) request.cancel(false);
    }

    @Override
    public void onGuiClosed() {
        invalidateTranslation();
        super.onGuiClosed();
    }

    private static ClientIdentity identity() {
        Vibe vibe = Vibe.getInstance();
        return vibe == null ? null : vibe.getIdentity();
    }

    @Override
    public void sendChatMessage(String message, boolean addToChat) {
        if (Vibe.getInstance().getCommandManager().execute(message)) {
            if (addToChat) mc.ingameGUI.getChatGUI().addToSentMessages(message);
            return;
        }
        super.sendChatMessage(message, addToChat);
    }

    @Override
    public void autocompletePlayerNames() {
        super.autocompletePlayerNames();
        // The request sets vanilla's waiting flag after dispatch. Deliver only
        // after its method returns, including the recursive vanilla selection.
        if (localResponse != null) {
            String[] response = localResponse;
            localResponse = null;
            onAutocompleteResponse(response);
        }
    }

    public static void sendAutocomplete(Object handler, Object packet, Object screen) {
        if (screen instanceof VibeChatGui && packet instanceof C14PacketTabComplete) {
            String text = ((C14PacketTabComplete) packet).getMessage();
            if (text.startsWith(".")) {
                ((VibeChatGui) screen).localResponse = Vibe.getInstance().getCommandManager()
                        .getSuggestions(text).toArray(new String[0]);
                return;
            }
        }
        ((NetHandlerPlayClient) handler).addToSendQueue((Packet<?>) packet);
    }

    /** Local candidates are complete command lines; vanilla names remain last-word replacements. */
    public static int completionStart(Object field, int words, int position, boolean skipSpaces, Object screen) {
        GuiTextField text = (GuiTextField) field;
        return screen instanceof VibeChatGui && text.getText().startsWith(".") ? 0
                : text.func_146197_a(words, position, skipSpaces);
    }

    public static String completionPrefix(String text, int start, Object screen) {
        return screen instanceof VibeChatGui && text.startsWith(".")
                ? text.substring(start, ((VibeChatGui) screen).inputField.getCursorPosition()) : text.substring(start);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if(dev.vibe.hud.HudChat.active()&&inputField!=null){
            dev.vibe.hud.HudChat.drawInput(inputField,width,height);
            Object hovered=dev.vibe.hud.HudChat.component(org.lwjgl.input.Mouse.getX(),org.lwjgl.input.Mouse.getY());
            if(hovered instanceof net.minecraft.util.IChatComponent)handleComponentHover((net.minecraft.util.IChatComponent)hovered,mouseX,mouseY);
        }else super.drawScreen(mouseX, mouseY, partialTicks);
        ClientIdentity identity = identity();
        if (identity == null || !translationControls.hovered(mouseX, mouseY)) {
            java.util.List<String> actionHelp = dev.vibe.hud.ChatActions.draw(mouseX, mouseY);
            if (!actionHelp.isEmpty()) drawHoveringText(actionHelp, mouseX, mouseY);
        }
        if (inputField != null && inputField.getText().startsWith(".")) {
            String suggestion = Vibe.getInstance().getCommandManager().firstSuggestion(inputField.getText());
            if (suggestion != null && !suggestion.equalsIgnoreCase(inputField.getText())) {
        fontRendererObj.drawStringWithShadow(dev.vibe.language.LanguageManager.format("Tab  %s", suggestion), inputField.xPosition, height - 41, 0xFF8FA5C4);
            }
        }
        if (identity != null) {
            MenuGlass.beginLavalamp(this, width, height);
            List<String> help;
            try {
                help = translationControls.draw(identity, mouseX, mouseY);
                translationControls.drawStatus(translationStatus, translation != null);
            } finally {
                MenuGlass.endOverlay();
            }
            if (!help.isEmpty()) drawHoveringText(help, mouseX, mouseY);
        }
    }
    @Override protected void mouseClicked(int mouseX,int mouseY,int button) throws IOException {
        if (clickTranslationControl(mouseX, mouseY, button)) return;
        if(dev.vibe.hud.ChatActions.click(mouseX,mouseY,button))return;
        super.mouseClicked(mouseX,mouseY,button);
    }

    private boolean clickTranslationControl(int mouseX, int mouseY, int button) {
        ClientIdentity identity = identity();
        if (identity == null) return false;
        boolean enabled = identity.isOutgoingChatTranslated();
        String language = identity.getOutgoingChatLanguage();
        if (!translationControls.click(identity, mouseX, mouseY, button)) return false;
        if (enabled != identity.isOutgoingChatTranslated() || !language.equals(identity.getOutgoingChatLanguage())) {
            invalidateTranslation();
        }
        return true;
    }

    @Override
    public void handleMouseInput() throws IOException {
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int button = Mouse.getEventButton();
        if (button == 0) {
            if (Mouse.getEventButtonState() && clickTranslationControl(mouseX, mouseY, button)) {
                translationPressed = true;
                return;
            }
            if (!Mouse.getEventButtonState() && translationPressed) {
                translationPressed = false;
                return;
            }
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && identity() != null
                && translationControls.scroll(mouseX, mouseY, wheel)) return;
        super.handleMouseInput();
    }
}
