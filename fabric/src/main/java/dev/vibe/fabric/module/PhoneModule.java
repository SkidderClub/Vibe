package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.phone.FlappyGame;
import dev.vibe.phone.TetrisGame;
import dev.vibe.phone.PhonePhotoLibrary;
import dev.vibe.phone.PhoneConversation;
import dev.vibe.phone.PhoneContact;
import dev.vibe.phone.PhoneCallAudio;
import dev.vibe.phone.PhoneCallPlayer;
import dev.vibe.setting.*;
import java.awt.Desktop;
import java.net.URI;
import java.nio.file.Paths;
import java.util.List;
import java.util.EnumMap;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLScancode;


/** VibeOS controller. App state is independent of rendering and game movement. */
public final class PhoneModule {
    private static final int[] NUMPAD_KEYS = {
            InputConstants.KEY_NUMPAD0, InputConstants.KEY_NUMPAD1, InputConstants.KEY_NUMPAD2,
            InputConstants.KEY_NUMPAD3, InputConstants.KEY_NUMPAD4, InputConstants.KEY_NUMPAD5,
            InputConstants.KEY_NUMPAD6, InputConstants.KEY_NUMPAD7, InputConstants.KEY_NUMPAD8, InputConstants.KEY_NUMPAD9
    };
    private final java.util.Map<Setting<?>, Modules.Option> options = new java.util.LinkedHashMap<>();
    private <T extends Setting<?>> T addSetting(T setting) {
        options.put(setting, Modules.Option.legacy(setting));
        return setting;
    }
    public final Modules.Module module;
    private boolean running;
    public boolean isEnabled() { return module.active(); }
    public void tick(Minecraft client) {
        if (running != isEnabled()) {
            running = isEnabled();
            if (running) onEnable(); else onDisable();
        }
        if (running) tickCommunications();
    }
    public void close() {
        if (running) onDisable();
        if (library != null) library.close();
    }
    private static String keyName(int key) {
        for (int digit = 0; digit < NUMPAD_KEYS.length; digit++) if (key == NUMPAD_KEYS[digit]) return "NUMPAD" + digit;
        if (key == SDLScancode.SDL_SCANCODE_KP_PERIOD) return "DECIMAL";
        return InputConstants.Type.KEYBOARD.getOrCreate(key).getName().replace("key.keyboard.","").toUpperCase(java.util.Locale.ROOT);
    }
    private static int lookup(String text) {
        if (text.matches("NUMPAD[0-9]")) return NUMPAD_KEYS[text.charAt(6) - '0'];
        if (text.equals("DECIMAL")) return SDLScancode.SDL_SCANCODE_KP_PERIOD;
        try { return InputConstants.getKey("key.keyboard."+text.toLowerCase(java.util.Locale.ROOT)).getValue(); }
        catch (RuntimeException invalid) { return -1; }
    }

    public enum App { HOME, SETTINGS, CAMERA, FLAPPY, PHOTOS, INTERNET, CONTACTS, TELEPHONE, MESSAGES, TETRIS, MINESWEEPER, SUDOKU }
    public enum Action { HOME, UP, DOWN, LEFT, RIGHT, SELECT, BACK, DELETE }
    public static final String INTERNET_URL = "https://www.youtube.com/@heisthacksjp";
    private static final String[] APP_NAMES = {"Settings", "Camera", "Flappy Bird", "Photos", "Internet", "Contacts", "Telephone", "Messages", "Tetris", "Minesweeper", "Sudoku"};
    private static final App[] HOME_APPS = {App.SETTINGS, App.CAMERA, App.FLAPPY, App.PHOTOS, App.INTERNET, App.CONTACTS, App.TELEPHONE, App.MESSAGES, App.TETRIS, App.MINESWEEPER, App.SUDOKU};
    private static final int[] COLORS = {0xFFB5B1A8, 0xFF292B33, 0xFFEAE8E3, 0xFF5E95CC, 0xFFE6ACB6, 0xFF9778E5, 0xFF56C6B0};
    private static final String[] COLOR_NAMES = {"Titanium", "Midnight", "Starlight", "Ocean", "Rose", "Violet", "Mint"};
    private static final int[] BACKGROUNDS = {0xFF281446, 0xFF062D4E, 0xFF631E50, 0xFF102D30, 0xFF151722, 0xFF4330A1, 0xFF84254D, 0xFF0D6160};
    public final ColorSetting phoneColor = addSetting(new ColorSetting("Phone Color", COLORS[0]));
    public final ColorSetting backgroundTop = addSetting(new ColorSetting("Background Top", 0xFF281446));
    public final ColorSetting backgroundBottom = addSetting(new ColorSetting("Background Bottom", 0xFF4330A1));
    public final ModeSetting wallpaper = addSetting(new ModeSetting("Wallpaper", "Vibe", "Vibe", "Aurora", "Sunset", "Minimal"));
    public final NumberSetting size = addSetting(new NumberSetting("Phone Size", 1, .65, 1.35, .05));
    public final NumberSetting brightness = addSetting(new NumberSetting("Brightness", 100, 30, 100, 5));
    public final BooleanSetting hints = addSetting(new BooleanSetting("Control Hints", false));
    public final BooleanSetting hideSometimes = addSetting(new BooleanSetting("Hide sometimes", true));
    public final BooleanSetting hideThumb = addSetting(new BooleanSetting("Hide Thumb", false));
    public final BooleanSetting sounds = addSetting(new BooleanSetting("Camera Sound", true));
    public final BooleanSetting messageSounds = addSetting(new BooleanSetting("Message Sound", true));
    public final NumberSetting callVolume = addSetting(new NumberSetting("Call Volume", 70, 0, 100, 5));
    public final NumberSetting bestScore = addSetting(new NumberSetting("Flappy Best", 0, 0, 1000000, 1));
    public final NumberSetting tetrisBest = addSetting(new NumberSetting("Tetris Best", 0, 0, 100000000, 1));
    public final BooleanSetting sudokuHints=addSetting(new BooleanSetting("Sudoku Hints",true));
    private final StringSetting sudokuProgress=addSetting(new StringSetting("Sudoku Progress","",12000,()->false));
    private final NumberSetting[] mineBests={addSetting(new NumberSetting("Minesweeper Easy Best",0,0,86400,1,()->false)),addSetting(new NumberSetting("Minesweeper Normal Best",0,0,86400,1,()->false)),addSetting(new NumberSetting("Minesweeper Hard Best",0,0,86400,1,()->false))};
    private final dev.vibe.phone.MinesweeperGame mines=new dev.vibe.phone.MinesweeperGame();
    private final dev.vibe.phone.SudokuGame sudoku=new dev.vibe.phone.SudokuGame();private String loadedSudoku;
    private final StringSetting[] keys = new StringSetting[Action.values().length];
    private App app = App.HOME;
    private int homeSelection, settingSelection, photoSelection;
    private boolean photoOpen, confirmDelete, shutterRequested;
    private boolean waitingForSave;
    private int binding = -1, lastPhotoRevision = -1;
    private long openedAt, appAt, notificationUntil, flashAt;
    private String notification = "";
    private String reportedError = "";
    private PhonePhotoLibrary library;
    private PhoneConversation conversation;
    private final EnumMap<PhoneContact, PhoneConversation> conversations = new EnumMap<PhoneContact, PhoneConversation>(PhoneContact.class);
    private static final PhoneContact[] CONTACTS = PhoneContact.values();
    private int contactSelection;
    private PhoneContact callContact;
    private PhoneConversation callConversation;
    private boolean messageOpen, calling;
    private int contactAction, messageScroll;
    private long callStartedAt;
    private boolean callEnded;
    private PhoneCallPlayer callAudio = new PhoneCallAudio();
    private long interactionAt;
    private Action lastAction;
    private final FlappyGame flappy = new FlappyGame();
    private final TetrisGame tetris = new TetrisGame();
    private boolean tetrisBestDirty;

    public PhoneModule() {
        String[] defaults = {"NUMPAD0", "NUMPAD8", "NUMPAD2", "NUMPAD4", "NUMPAD6", "NUMPAD5", "DECIMAL", "NUMPAD7"};
        String[] labels = {"Home", "Up", "Down", "Left", "Right", "Select", "Back", "Delete"};
        for (int i = 0; i < keys.length; i++) keys[i] = addSetting(new StringSetting(labels[i] + " Key", defaults[i], 24, null));
        module = Modules.toggle("Phone","Meme","Hold a phone running VibeOS",false,options.values().toArray(Modules.Option[]::new));
    }
    private void onEnable() {
        openedAt = System.currentTimeMillis(); appAt = openedAt;
        app = App.HOME; homeSelection = 0; binding = -1; shutterRequested = confirmDelete = false;
        messageOpen = calling = callEnded = false; contactAction = messageScroll = 0;
        interactionAt = 0; lastAction = null;
        for (PhoneContact contact : CONTACTS) conversation(contact).resetSession();
        callContact = null; callConversation = null;
    }
    private void onDisable() {
        saveSudoku();
        tetris.stopAutoplay(); saveTetrisBest();
        shutterRequested = false; binding = -1; confirmDelete = false; stopCommunications();
    }
    public boolean handleKey(int key, boolean repeat) {
        if (!isEnabled()) return false;
        if (binding >= 0) {
            if (!repeat) rebind(key);
            return true;
        }
        for (Action action : Action.values()) if (key == keyCode(action)) {
            if (!repeat || action == Action.UP || action == Action.DOWN || action == Action.LEFT || action == Action.RIGHT)
                act(action);
            return true;
        }
        return false;
    }
    public void act(Action action) {
        interactionAt = System.currentTimeMillis(); lastAction = action;
        if (action == Action.HOME) { open(App.HOME); return; }
        if (confirmDelete) {
            if (action == Action.SELECT) {
                PhonePhotoLibrary.Photo photo = selectedPhoto();
                if (photo != null) { photos().delete(photo); toast("Photo deleted"); }
                confirmDelete = false; photoOpen = false;
            } else if (action == Action.BACK || action == Action.DELETE) confirmDelete = false;
            return;
        }
        if(action==Action.BACK&&app==App.SUDOKU&&!sudoku().menu){sudoku().back();saveSudoku();return;}
        if(action==Action.BACK&&app==App.MINESWEEPER&&!mines.menu){mines.menu=true;return;}
        if (action == Action.BACK) {
            if (app == App.MESSAGES && messageOpen) { messageOpen = false; messageScroll = 0; }
            else if (app == App.PHOTOS && photoOpen) photoOpen = false; else open(App.HOME);
            return;
        }
        switch (app) {
            case MINESWEEPER:
                if(action==Action.LEFT)mines.move(-1,0);if(action==Action.RIGHT)mines.move(1,0);if(action==Action.UP)mines.move(0,-1);if(action==Action.DOWN)mines.move(0,1);if(action==Action.SELECT)mines.select();if(action==Action.DELETE)mines.flag();trackMineBest();break;
            case SUDOKU:
                dev.vibe.phone.SudokuGame puzzle=sudoku();puzzle.hintsEnabled=sudokuHints.isEnabled();if(action==Action.LEFT)puzzle.move(-1,0);if(action==Action.RIGHT)puzzle.move(1,0);if(action==Action.UP)puzzle.move(0,-1);if(action==Action.DOWN)puzzle.move(0,1);if(action==Action.SELECT)puzzle.select();if(action==Action.DELETE)puzzle.eraseOrPencil();saveSudoku();break;
            case HOME:
                if (action == Action.LEFT) homeSelection = Math.max(0, homeSelection - 1);
                if (action == Action.RIGHT) homeSelection = Math.min(HOME_APPS.length - 1, homeSelection + 1);
                if (action == Action.UP) homeSelection = Math.max(0, homeSelection - 3);
                if (action == Action.DOWN) homeSelection = Math.min(HOME_APPS.length - 1, homeSelection + 3);
                if (action == Action.SELECT) {
                    App next = HOME_APPS[homeSelection];
                    open(next);
                    if (next == App.INTERNET) openInternet();
                }
                break;
            case SETTINGS:
                if (action == Action.UP) settingSelection = Math.max(0, settingSelection - 1);
                if (action == Action.DOWN) settingSelection = Math.min(settingsCount() - 1, settingSelection + 1);
                if (action == Action.LEFT || action == Action.RIGHT || action == Action.SELECT) {
                    if (settingSelection >= 8 && settingSelection < 16) {
                        if (action == Action.SELECT) binding = settingSelection - 8;
                    } else changeSetting(action == Action.LEFT ? -1 : 1);
                }
                break;
            case CAMERA:
                if (action == Action.SELECT) {
                    if (!photos().isSaving()) shutterRequested = true; else toast("Saving your photo...");
                }
                break;
            case FLAPPY:
                if (action == Action.SELECT || action == Action.UP) flappy.flap();
                break;
            case TETRIS:
                if (action == Action.SELECT) tetris.toggleAutoplay();
                if (action == Action.LEFT) tetris.move(-1);
                if (action == Action.RIGHT) tetris.move(1);
                if (action == Action.UP) tetris.rotate();
                if (action == Action.DOWN) tetris.softDrop();
                if (action == Action.DELETE) tetris.hardDrop();
                trackTetrisBest();
                break;
            case PHOTOS:
                int count = photos().photos().size();
                if (action == Action.DELETE && count > 0) confirmDelete = true;
                if (!photoOpen) {
                    int delta = action == Action.LEFT ? -1 : action == Action.RIGHT ? 1 : action == Action.UP ? -2 : action == Action.DOWN ? 2 : 0;
                    photoSelection = Math.max(0, Math.min(Math.max(0, count - 1), photoSelection + delta));
                    if (action == Action.SELECT && count > 0) photoOpen = true;
                } else {
                    if (action == Action.LEFT) photoSelection = Math.max(0, photoSelection - 1);
                    if (action == Action.RIGHT) photoSelection = Math.min(Math.max(0, count - 1), photoSelection + 1);
                }
                break;
            case INTERNET:
                if (action == Action.SELECT) openInternet();
                break;
            case CONTACTS:
                if (action == Action.UP) selectContact(contactSelection - 1);
                if (action == Action.DOWN) selectContact(contactSelection + 1);
                if (action == Action.LEFT) contactAction = 0;
                if (action == Action.RIGHT) contactAction = 1;
                if (action == Action.SELECT) { if (contactAction == 0) call(); else openChat(); }
                break;
            case TELEPHONE:
                if (!calling) {
                    if (action == Action.UP || action == Action.LEFT) selectContact(contactSelection - 1);
                    if (action == Action.DOWN || action == Action.RIGHT) selectContact(contactSelection + 1);
                }
                if (action == Action.SELECT && !calling) call();
                break;
            case MESSAGES:
                if (!messageOpen) {
                    if (action == Action.UP || action == Action.LEFT) selectContact(contactSelection - 1);
                    if (action == Action.DOWN || action == Action.RIGHT) selectContact(contactSelection + 1);
                    if (action == Action.SELECT) openChat();
                    break;
                }
                if (action == Action.UP) messageScroll = Math.min(Math.max(0, conversation().messages().size() - 1), messageScroll + 1);
                if (action == Action.DOWN) messageScroll = Math.max(0, messageScroll - 1);
                if (action == Action.SELECT) {
                    if (conversation().isBlocked()) { toast("You are blocked. Re-enable Phone to reset."); break; }
                    conversation().send(); messageScroll = 0;
                    if (conversation().isBlocked()) {
                        if (calling && callContact == selectedContact()) {
                            callAudio.close(); calling = false; callEnded = true; callConversation = null;
                        }
                        toast(selectedContact().name + " blocked you");
                    }
                    if (!conversation().error().isEmpty()) toast(conversation().error());
                }
                break;
            default: break;
        }
    }
    public void open(App next) {
        if(app==App.SUDOKU)saveSudoku();if(next==App.SUDOKU)sudoku().menu=true;if(next==App.MINESWEEPER)mines.menu=true;
        if (app == App.TETRIS && next != App.TETRIS) saveTetrisBest();
        app = next; appAt = System.currentTimeMillis(); binding = -1; confirmDelete = false; messageOpen = false;
        if (next == App.PHOTOS) { photos().refresh(); photoOpen = false; }
        if (next == App.CONTACTS) contactAction = 0;
        if (next == App.MESSAGES) messageScroll = 0;
        shutterRequested = false;
    }
    public void openChat() {
        open(App.MESSAGES); messageOpen = true; conversation().markRead();
    }
    public void advance(double seconds) {
        if(app==App.MINESWEEPER){mines.advance(seconds);trackMineBest();}if(app==App.SUDOKU)sudoku().advance(seconds);
        if (library != null && !library.error().isEmpty() && !library.error().equals(reportedError)) {
            reportedError = library.error(); toast(library.error());
        }
        if (waitingForSave && library != null && !library.isSaving()) {
            waitingForSave = false;
            toast(library.error().isEmpty() ? "Saved to Photos" : "Photo could not be saved");
        }
        if (app == App.FLAPPY) {
            flappy.advance(seconds);
            if (flappy.getScore() > bestScore.getInt()) { bestScore.setValue((double) flappy.getScore()); persist(); }
        }
        if (app == App.TETRIS) {
            TetrisGame.Phase previous = tetris.phase(); tetris.advance(seconds);
            trackTetrisBest();
            if (previous != TetrisGame.Phase.OVER && tetris.phase() == TetrisGame.Phase.OVER) saveTetrisBest();
        }
        if (library != null && library.revision() != lastPhotoRevision) {
            lastPhotoRevision = library.revision();
            photoSelection = Math.min(photoSelection, Math.max(0, library.photos().size() - 1));
        }
    }
    /** Communications keep running in other apps, menus and hidden-phone contexts. */
    public void tickCommunications() {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled()) return;
        if (mc == null || mc.level == null || mc.player == null) { stopCommunications(); return; }
        boolean reading = app == App.MESSAGES && messageOpen && messageScroll == 0 && mc.gui.screen() == null
                && allowsContext(false, !mc.options.getCameraType().isFirstPerson(), mc.gui.hud.isHidden());
        updateCommunications(reading);
    }
    public void updateCommunications(boolean reading) {
        if (!isEnabled()) return;
        reading = reading && app == App.MESSAGES && messageOpen;
        if (calling) {
            callAudio.setVolume(playbackVolume());
            if (callAudio.isFinished()) {
                String error = callAudio.error();
                calling = false; callEnded = true; callAudio.close();
                if (callConversation != null) callConversation.afterCall();
                callConversation = null;
                toast(error.isEmpty() ? "Call with " + callContact.name + " ended" : error);
            }
        }
        if (conversation != null) conversations.put(selectedContact(), conversation);
        for (PhoneConversation chat : conversations.values()) {
            PhoneConversation.Message reply = chat.advance();
            boolean selected = chat.contact() == selectedContact();
            if (reply != null) {
                if (selected && app == App.MESSAGES && messageOpen && messageScroll > 0)
                    messageScroll = Math.min(chat.messages().size() - 1, messageScroll + 1);
                if (!reading || !selected) toast(chat.contact().name + ": " + reply.text);
                VibeFabric.HUD.notice("phone.message." + chat.contact().id, chat.contact().name, reply.text);
                Minecraft mc = Minecraft.getInstance();
                if (messageSounds.isEnabled() && mc != null && mc.getSoundManager() != null) {
                    try { mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("vibe","toggle.chime.on"))),1.2f,.5f)); }
                    catch (RuntimeException ignored) { /* Messaging still works without an audio device. */ }
                }
            }
            if (reading && selected) chat.markRead();
        }
    }
    public void stopCommunications() {
        callAudio.close(); calling = false;
        if (conversation != null) conversation.cancelPending();
        for (PhoneConversation chat : conversations.values()) chat.cancelPending();
        callConversation = null;
    }
    private float playbackVolume() {
        Minecraft mc = Minecraft.getInstance();
        float master = mc == null || mc.options == null ? 1 : mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
        return callVolume.getFloat() / 100 * master;
    }
    private void rebind(int key) {
        if (key == InputConstants.KEY_ESCAPE) { binding = -1; toast("Key binding cancelled"); return; }
        String name = keyName(key);
        if (key <= 0 || key >= SDLScancode.SDL_SCANCODE_COUNT) { toast("Choose a keyboard key"); return; }
        for (int i = 0; i < keys.length; i++) if (i != binding && keyCode(Action.values()[i]) == key) {
            toast("Already used for " + Action.values()[i].name().toLowerCase(java.util.Locale.ROOT)); return;
        }
        if (key == VibeFabric.moduleKey(module).getValue()) { toast("Choose a key other than Phone's toggle"); return; }
        keys[binding].setValue(name); binding = -1; persist(); toast("Control updated");
    }
    private void changeSetting(int direction) {
        switch (settingSelection) {
            case 0: phoneColor.setValue(cycle(phoneColor.getArgb(), COLORS, direction)); break;
            case 1: wallpaper.cycle(direction < 0); break;
            case 2: backgroundTop.setValue(cycle(backgroundTop.getArgb(), BACKGROUNDS, direction)); break;
            case 3: backgroundBottom.setValue(cycle(backgroundBottom.getArgb(), BACKGROUNDS, direction)); break;
            case 4: brightness.setValue(brightness.getDouble() + 5 * direction); break;
            case 5: size.setValue(size.getDouble() + .05 * direction); break;
            case 6: hints.toggle(); break;
            case 7: sounds.toggle(); break;
            case 16:
                hideSometimes.toggle(); break;
            case 17:
                hideThumb.toggle(); break;
            case 18: messageSounds.toggle(); break;
            case 19: callVolume.setValue(callVolume.getDouble() + direction * 5); break;
            case 20:
                for (StringSetting key : keys) key.resetToDefault();
                toast("Default controls restored"); break;
            default: break;
        }
        persist();
    }
    private static int cycle(int value, int[] values, int direction) {
        int index = 0;
        for (int i = 0; i < values.length; i++) if (value == values[i]) index = i;
        return values[(index + direction + values.length) % values.length];
    }
    public int settingsCount() { return 21; }
    public String settingLabel(int index) {
        String[] labels = {"Phone finish", "Wallpaper", "Background top", "Background bottom", "Brightness", "Phone size", "Show controls", "Shutter sound",
                "Home", "Up", "Down", "Left", "Right", "Select", "Back", "Delete photo", "Hide sometimes", "Hide Thumb", "Message sound", "Call volume", "Reset controls"};
        return labels[index];
    }
    public String settingValue(int index) {
        switch (index) {
            case 0:
                for (int i = 0; i < COLORS.length; i++) if (COLORS[i] == phoneColor.getArgb()) return COLOR_NAMES[i];
                return "Custom";
            case 1: return wallpaper.getValue();
            case 2: return String.format("#%06X", backgroundTop.getArgb() & 0xFFFFFF);
            case 3: return String.format("#%06X", backgroundBottom.getArgb() & 0xFFFFFF);
            case 4: return brightness.getInt() + "%";
            case 5: return Math.round(size.getDouble() * 100) + "%";
            case 6: return hints.isEnabled() ? "On" : "Off";
            case 7: return sounds.isEnabled() ? "On" : "Off";
            case 16: return hideSometimes.isEnabled() ? "On" : "Off";
            case 17: return hideThumb.isEnabled() ? "On" : "Off";
            case 18: return messageSounds.isEnabled() ? "On" : "Off";
            case 19: return callVolume.getInt() + "%";
            case 20: return "Restore";
            default: return index >= 8 && index < 16 ? displayKey(Action.values()[index - 8]) : "";
        }
    }
    public int keyCode(Action action) {
        return lookup(keys[action.ordinal()].getValue().trim().toUpperCase(java.util.Locale.ROOT));
    }
    public String keyName(Action action) { return keys[action.ordinal()].getValue(); }
    public String shortKey(Action action) {
        String name = keyName(action).toUpperCase(java.util.Locale.ROOT);
        if (name.startsWith("NUMPAD")) return name.substring(6);
        return "DECIMAL".equals(name) ? "." : displayKey(action);
    }
    private String displayKey(Action action) {
        String name = keyName(action).toLowerCase(java.util.Locale.ROOT);
        if (name.startsWith("numpad")) return "Numpad " + name.substring(6);
        if (name.equals("decimal")) return "Numpad .";
        return name.isEmpty() ? "None" : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
    public StringSetting keySetting(Action action) { return keys[action.ordinal()]; }
    /** Menus, third person and F1 keep their existing behavior unless explicitly opted out. */
    public boolean allowsContext(boolean screenOpen, boolean thirdPerson, boolean hudHidden) {
        return !hideSometimes.isEnabled() || !(screenOpen || thirdPerson || hudHidden);
    }
    public long interactionAt() { return interactionAt; }
    public Action lastAction() { return lastAction; }
    public PhonePhotoLibrary photos() {
        if (library == null) {
            Minecraft mc = Minecraft.getInstance();
            java.io.File directory = mc == null ? null : mc.gameDirectory;
            library = new PhonePhotoLibrary((directory == null ? Paths.get("run/client") : directory.toPath()).resolve("vibe/phone/photos"));
            library.installStarterPhotos();
            library.refresh();
        }
        return library;
    }
    public PhonePhotoLibrary.Photo selectedPhoto() {
        List<PhonePhotoLibrary.Photo> photos = photos().photos();
        return photos.isEmpty() ? null : photos.get(Math.min(photoSelection, photos.size() - 1));
    }
    public PhoneConversation conversation() {
        if (conversation == null) {
            conversation = conversations.get(selectedContact());
            if (conversation == null) conversation = createConversation(selectedContact());
        }
        conversations.put(selectedContact(), conversation);
        return conversation;
    }
    public PhoneConversation conversation(PhoneContact contact) {
        if (contact == selectedContact()) return conversation();
        PhoneConversation chat = conversations.get(contact);
        if (chat == null) { chat = createConversation(contact); conversations.put(contact, chat); }
        return chat;
    }
    private PhoneConversation createConversation(PhoneContact contact) {
        Minecraft mc = Minecraft.getInstance();
        java.io.File directory = mc == null ? null : mc.gameDirectory;
        java.nio.file.Path root = (directory == null ? Paths.get("run/client") : directory.toPath()).resolve("vibe/phone");
        return new PhoneConversation(root.resolve(contact == PhoneContact.ESOUND ? "messages.json" : "conversations/" + contact.id + ".json"), contact);
    }
    private void selectContact(int index) {
        int next = Math.max(0, Math.min(CONTACTS.length - 1, index));
        if (next == contactSelection) return;
        if (conversation != null) conversations.put(selectedContact(), conversation);
        contactSelection = next; conversation = conversations.get(selectedContact());
        messageScroll = 0;
        if (!calling) callEnded = false;
    }
    private void call() {
        if (conversation().isBlocked()) { toast("You are blocked. Re-enable Phone to reset."); return; }
        open(App.TELEPHONE);
        if (!calling) {
            calling = true; callEnded = false; callStartedAt = System.currentTimeMillis();
            callContact = selectedContact(); callConversation = conversation();
            callAudio.start(playbackVolume());
        }
    }
    private void openInternet() {
        toast("Opening YouTube in your browser");
        Thread browser = new Thread(() -> {
            try {
                if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
                    throw new IllegalStateException("No browser available");
                Desktop.getDesktop().browse(URI.create(INTERNET_URL));
            } catch (Exception failure) {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null) mc.execute(() -> toast("Could not open your browser"));
            }
        }, "VibeOS Internet");
        browser.setDaemon(true); browser.start();
    }
    public void toast(String message) { notification = message; notificationUntil = System.currentTimeMillis() + 2800; }
    public void captured() {
        shutterRequested = false; waitingForSave = true; flashAt = System.currentTimeMillis(); toast("Saving photo...");
        Minecraft mc = Minecraft.getInstance();
        if (sounds.isEnabled() && mc != null && mc.player != null) mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK,1.65f,.35f));
    }
    public void captureFailed(String message) { shutterRequested = false; toast(message); }
    private void persist() {
        options.forEach((setting, option) -> {
            String value = setting instanceof ColorSetting c ? c.getHex() : setting instanceof BooleanSetting b
                    ? b.isEnabled() ? "On" : "Off" : String.valueOf(setting.getValue());
            if (!value.equals(option.value())) option.set(value);
        });
        VibeFabric.saveSettings();
    }
    public App app() { return app; }
    public int homeSelection() { return homeSelection; }
    public int settingSelection() { return settingSelection; }
    public int photoSelection() { return photoSelection; }
    public boolean isPhotoOpen() { return photoOpen; }
    public boolean isConfirmDelete() { return confirmDelete; }
    public int binding() { return binding; }
    public void cancelBinding() { binding = -1; toast("Key binding cancelled"); }
    public boolean wantsCapture() { return shutterRequested; }
    public long openedAt() { return openedAt; }
    public long appAt() { return appAt; }
    public long flashAt() { return flashAt; }
    public FlappyGame game() { return flappy; }
    public TetrisGame tetris() { return tetris; }
    public dev.vibe.phone.MinesweeperGame mines(){return mines;}
    public int mineBest(int difficulty){return mineBests[difficulty].getInt();}
    public dev.vibe.phone.SudokuGame sudoku(){String saved=sudokuProgress.getValue();if(!java.util.Objects.equals(saved,loadedSudoku)){sudoku.restore(saved);loadedSudoku=saved;}return sudoku;}
    private void saveSudoku(){if(sudoku.hasGame()){String saved=sudoku.save();options.get(sudokuProgress).set(saved);loadedSudoku=saved;}}
    private void trackMineBest(){if(mines.won){int seconds=Math.max(1,(int)Math.ceil(mines.seconds));NumberSetting best=mineBests[mines.difficulty.ordinal()];if(best.getInt()==0||seconds<best.getInt()){best.setValue((double)seconds);persist();}}}
    private void trackTetrisBest() { if(tetris.score()>tetrisBest.getInt()){tetrisBest.setValue((double)tetris.score());tetrisBestDirty=true;} }
    private void saveTetrisBest() { if (tetrisBestDirty) { persist(); tetrisBestDirty = false; } }
    public String notification() { return System.currentTimeMillis() < notificationUntil ? notification : ""; }
    public static String appName(int index) { return APP_NAMES[index]; }
    public static int appCount() { return APP_NAMES.length; }
    public boolean isMessageOpen() { return messageOpen; }
    public int contactAction() { return contactAction; }
    public boolean isCalling() { return calling; }
    public boolean hasCallEnded() { return callEnded; }
    public int unreadMessages() {
        if (conversation != null) conversations.put(selectedContact(), conversation);
        int count = 0; for (PhoneConversation chat : conversations.values()) count += chat.unreadCount();
        return count;
    }
    public PhoneContact selectedContact() { return CONTACTS[contactSelection]; }
    public PhoneContact callContact() { return calling && callContact != null ? callContact : selectedContact(); }
    public int contactSelection() { return contactSelection; }
    public long callStartedAt() { return callStartedAt; }
    public int messageScroll() { return messageScroll; }
}
