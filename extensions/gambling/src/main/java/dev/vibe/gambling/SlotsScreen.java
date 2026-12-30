package dev.vibe.gambling;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.fabric.screen.SkeetToolPaint;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.nio.file.Path;
import java.security.SecureRandom;
import dev.vibe.gambling.CasinoFloor.Game;
import dev.vibe.gambling.CasinoFloor.Destination;
import dev.vibe.game.slots.LotusTables;
import dev.vibe.gambling.CasinoFloor.Station;
import static com.mojang.blaze3d.platform.InputConstants.*;
import java.util.List;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.system.MemoryStack;
import dev.vibe.game.slots.BookOfVibeSlots;
import dev.vibe.game.slots.BookOfVibeSlots.Outcome;
import dev.vibe.game.slots.BookOfVibeSlots.Symbol;
import dev.vibe.game.slots.BlackjackTable;
import dev.vibe.game.slots.HoldemTable;
import dev.vibe.game.slots.MinesTable;
import dev.vibe.game.slots.PlayingCard;
import dev.vibe.game.slots.RouletteTable;
import dev.vibe.game.slots.SlotConfig;
import dev.vibe.game.slots.SlotEconomy;
import dev.vibe.game.slots.SlotEconomy.Transaction;
import dev.vibe.game.slots.VibeCaseTable;
import dev.vibe.game.slots.WeaponCase;
import dev.vibe.fabric.VibeFabric;


public final class SlotsScreen extends Screen {
    private final Screen parent;
    private GuiGraphicsExtractor g;
    private float scale;
    private EditBox ageField;

    private static final int PAPER = 0xfffcf4df, GOLD = 0xffffce7b, DIM = 0xffb7acbf, DARK = 0xff171321;
    private static final LegacyMenuFont UI = LegacyMenuFont.SERVER;
    private static final LegacyMenuFont TITLE = LegacyMenuFont.desktop("Georgia", java.awt.Font.BOLD, 16);
    private static final Game[] GAMES = Game.values();
    private final CasinoFloor floor = new CasinoFloor();
    private boolean directory;
    private static final Destination[] AREAS=Destination.values();
    private final LotusGames lotus=new LotusGames();
    private final Path save;
    private boolean atTable, captured, confirmLeave, paytable;
    private long sessionNet;
    private int sessionRounds;
    private Station dialogue;
    private long lastFrame;
    private float time;
    private int pointerX, pointerY, viewW, viewH;
    private String gateError = "";

    public SlotsScreen(Screen parent) {
        this(parent, SAVE);
    }

    private static final Path SAVE = Path.of("vibe","slots-economy.dat");

    /** Weapon skins in the saved wallet, without creating one. */
    public static java.util.Set<String> wonSkins() {
        return java.nio.file.Files.exists(SAVE) ? SlotEconomy.load(SAVE).getSkins() : java.util.Set.of();
    }

    SlotsScreen(Screen parent, Path save) {
        super(Component.literal("Slots"));
        this.parent = parent;
        this.save = save;
    }

    private void label(String title,float x,float y,int color) {
        UI.aligned(g, title, x, y+4, color);
    }
    /** Looks up a stored translation, which separates its parts with pipes, and shows it as a sentence. */
    private void rules(String key,int x,int y) {
        label(dev.vibe.language.LanguageManager.translate(key).replace(" | ",", "),x,y,DIM);
    }
    private void row(int x,int y,int r,int b,boolean selected,boolean hovered) {
        Glass.round(g,x,y,r-x,b-y,4,selected ? 0xff543047 : hovered ? 0xff393042 : 0xff292335);
        Glass.roundOutline(g,x,y,r-x,b-y,4,1,selected ? GOLD : hovered ? 0xffa28878 : 0xff47394b);
    }
    private void panel(int x,int y,int r,int b,String title) {
        Glass.round(g,x,y,r-x,b-y,6,0xff201b2b);
        Glass.roundOutline(g,x,y,r-x,b-y,6,1,0xff524052);
        UI.aligned(g,title,x+10,y+12,GOLD);
    }
    private void window(int x,int y,int r,int b,String title,String subtitle) {
        Glass.round(g,x+2,y+5,r-x,b-y,9,0x77000000);
        Glass.round(g,x,y,r-x,b-y,9,0xfc15111f);
        Glass.roundOutline(g,x,y,r-x,b-y,9,1,0xffcc9964);
        TITLE.aligned(g,title,x+14,y+18,GOLD);
        UI.aligned(g,subtitle,x+22+TITLE.width(title),y+18,DIM);
    }
    private void button(int x,int y,int r,int b,String title,boolean active) {
        boolean hovered = hit(x,y,r,b,pointerX,pointerY);
        row(x,y,r,b,active,hovered);
        String display = UI.fit(dev.vibe.language.LanguageManager.translate(title),Math.max(1,r-x-6));
        UI.centered(g,display,x,y,r-x,b-y,active ? GOLD : hovered ? PAPER : DIM);
    }

    private final BookOfVibeSlots machine = new BookOfVibeSlots();
    private final SecureRandom outcomeRandom = new SecureRandom();
    private SlotEconomy economy;

    private int left, top, panelWidth, panelHeight, selectedGame, selectedBet;
    private Outcome outcome;
    private long spinStartedAt;
    private String pendingRoundId;
    private MinesTable minesRound;
    private MinesTable lastMines;
    private int lastTile;
    private long tileAt;
    private String minesRoundId;
    private HoldemTable holdem;
    private String holdemRoundId;
    private BlackjackTable blackjack;
    private String blackjackRoundId;
    private VibeCaseTable.Result caseResult;
    private String caseRoundId;
    private long caseStartedAt;
    private RouletteChoice rouletteChoice = RouletteChoice.RED;
    private int rouletteNumber = 1;
    private String rouletteRoundId;
    private long rouletteStarted;
    private int rouletteResult;
    private int casePrice, nextStop;
    private long nextRetry;
    private boolean animating() { return pendingRoundId != null || caseRoundId != null || rouletteRoundId != null || lotus.pending!=null; }
    private String notice = "";

    private enum RouletteChoice {
        RED("Red"), BLACK("Black"), ODD("Odd"), EVEN("Even"), LOW("1-18"), HIGH("19-36"),
        DOZEN_ONE("1st 12"), DOZEN_TWO("2nd 12"), DOZEN_THREE("3rd 12"),
        COLUMN_ONE("Col 1"), COLUMN_TWO("Col 2"), COLUMN_THREE("Col 3"),
        STRAIGHT("Straight"), SPLIT("Split"), STREET("Street"), CORNER("Corner");
        final String label; RouletteChoice(String label) { this.label = label; }
    }



    @Override public void init() {
        layout();
        if (economy != null) { addAgeField(); return; }
        economy = SlotEconomy.load(save);
        weapons().offerSkins(economy.getSkins());
        SlotEconomy.PendingRound pending = economy.getPendingRound();
        if (pending != null) {
            atTable = true;
            for (int i=0; i<SlotConfig.BETS.length; i++) if (SlotConfig.BETS[i] == pending.getBet()) selectedBet = i;
            if ("Book of Vibe".equals(pending.getGame())) {
                pendingRoundId = pending.getId();
                spinStartedAt = System.currentTimeMillis();
                notice = "Restoring a previously locked Book of Vibe spin";
            } else if ("Vibe Cases".equals(pending.getGame())) {
                selectedGame = Game.CASES.ordinal(); box = null; caseRoundId = pending.getId(); caseStartedAt = System.currentTimeMillis();
                notice = "Restoring a previously locked Vibe Case";
            } else if (WeaponCase.of(pending.getGame()) != null) {
                selectedGame = Game.CASES.ordinal(); show(WeaponCase.of(pending.getGame()));
                caseRoundId = pending.getId(); caseStartedAt = System.currentTimeMillis();
                notice = "Restoring a previously locked " + pending.getGame();
            } else {
                // Hidden decks and mine layouts cannot be reconstructed. Their in-progress
                // payout is already zero. Preserve a result saved just before an interruption.
                for (Game game : GAMES) if (game.title.equals(pending.getGame())) selectedGame = game.ordinal();
                finishTableRound(pending.getId());
                if (economy.getPendingRound() == null) notice = "Recovered " + pending.getGame() + ". " + notice;
            }
        }
        addAgeField();
    }

    private void addAgeField() {
        if (economy.isAdultVerified()) return;
        String value = ageField == null ? "" : ageField.getValue();
        int gateLeft = left + (panelWidth - 360) / 2, gateTop = top + (panelHeight - 220) / 2;
        ageField = addRenderableWidget(new EditBox(font, gateLeft + 130, gateTop + 111 + Glass.capTop(23),
                74, font.lineHeight, Component.literal("Age")) {
            @Override public void insertText(String text) { super.insertText(text.replaceAll("[^0-9]", "")); }
        });
        ageField.setBordered(false);
        ageField.setMaxLength(3);
        ageField.setValue(value);
        setInitialFocus(ageField);
    }

    private void layout() {
        scale = Math.min(1f,Math.min(width/726f,height/482f));
        int width = (int)(this.width / scale), height = (int)(this.height / scale);
        viewW = width;
        viewH = height;
        panelWidth = Math.min(Math.max(690, width - 36), 930);
        panelHeight = Math.min(Math.max(440, height - 42), 570);
        left = (width - panelWidth) / 2;
        top = Math.max(20, (height - panelHeight) / 2);
    }

    @Override public void tick() {

        long now = System.currentTimeMillis();
        if (now < nextRetry) return;
        if (lotus.pending!=null && now-lotus.start>=lotus.result.table().duration && finishTableRound(lotus.pending))
            lotus.pending=null;
        if (pendingRoundId != null) {
            if (outcome != null && nextStop<5 && now-spinStartedAt>=CasinoMotion.stop(nextStop)) {
                clickSound(.88f+.10f*nextStop);
                nextStop++;
            }
            if (!spinning()) finishAnimatedRound();
        }
        if (caseRoundId != null && now-caseStartedAt>=(box != null ? CasinoMotion.STRIP_MS : CasinoMotion.CASE_MS)) finishCaseOpening();
        if (caseRoundId != null && box != null && weaponResult != null) {
            int tile = (int)Math.round(CasinoMotion.strip(now-caseStartedAt,stripRest));
            if (tile != stripTile) clickSound(1.35f+.3f*tile/CasinoMotion.STRIP_STOP);
            stripTile = tile;
        }
        if (rouletteRoundId != null && now-rouletteStarted>=CasinoMotion.ROULETTE_MS) {
            if (finishTableRound(rouletteRoundId)) rouletteRoundId = null;
        }
    }

    private void clickSound(float pitch) {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK,pitch,.24f));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        layout();
        g = graphics;
        capture(economy.isAdultVerified() && !atTable && !directory && dialogue == null && minecraft.gui.overlay() == null);
        if (captured) look();
        pointerX = (int)(g.mouseX()/scale);
        pointerY = (int)(g.mouseY()/scale);
        long now = System.nanoTime();
        float elapsed = Math.clamp((now-lastFrame)*1e-9f,0f,.08f);
        lastFrame = now;
        if (!atTable && economy.isAdultVerified()) time += elapsed;
        if (!atTable && !directory && dialogue == null && economy.isAdultVerified()) {
            int before=floor.collected();
            floor.advance(elapsed);
            if (before!=floor.collected()) clickSound(1.6f);
        }
        CasinoRenderer.draw(g, floor.camera((float)width/height), time, width, height);
        g.pose().pushMatrix().scale(scale);
        try {
            if (!economy.isAdultVerified()) {
                shade();
                drawAgeGate(pointerX, pointerY);
                super.extractRenderState(graphics);
            } else if (atTable) {
                shade();
                drawArcade(pointerX, pointerY);
                if (confirmLeave) popup();
                if (paytable) drawPaytable();
            } else {
                drawFloor();
                if (directory) drawDirectory();
                if (dialogue != null) popup();
            }
        } finally {
            g.pose().popMatrix();
            g = null;
        }
    }

    private void shade() {
        g.fill(0,0,viewW+1,viewH+1,0x99100918);
    }

    /** Holds the mouse while walking, and frees it for the age check, dealers and tables. */
    private void capture(boolean hold) {
        if (captured == hold) return;
        captured = hold;
        var window = minecraft.getWindow();
        double x = window.getScreenWidth()/2.0, y = window.getScreenHeight()/2.0;
        if (hold) {
            InputConstants.grabMouse(window,x,y);
            SDLMouse.SDL_GetRelativeMouseState(null,null); // Drop movement from before the grab.
        } else {
            InputConstants.releaseMouse(window,x,y);
            minecraft.mouseHandler.resyncMousePosition();
        }
    }

    private void look() {
        try (var stack = MemoryStack.stackPush()) {
            var dx = stack.mallocFloat(1);
            var dy = stack.mallocFloat(1);
            SDLMouse.SDL_GetRelativeMouseState(dx,dy);
            if (minecraft.isWindowActive()) look(dx.get(0),dy.get(0));
        }
    }

    /** Turns by a mouse movement in pixels, as fast as the player turns in a world. */
    void look(double dx,double dy) {
        var options = minecraft.options;
        double sensitivity = options.sensitivity().get()*.6+.2;
        double radians = Math.toRadians(sensitivity*sensitivity*sensitivity*8*.15);
        floor.turn((float)((options.invertMouseX().get() ? -dx : dx)*radians),
                (float)((options.invertMouseY().get() ? -dy : dy)*radians));
    }

    boolean holdsMouse() { return captured; }

    @Override public void removed() {
        capture(false);
        super.removed();
    }

    /** The table or dealer under the crosshair. */
    private CasinoFloor.Focus focus() { return floor.pick(viewW/2,viewH/2,viewW,viewH); }

    private void drawFloor() {
        g.fillGradient(0,0,viewW+1,72,0xcc090613,0x00090613);
        TITLE.aligned(g,"Lotus Hotel",18,22,GOLD);
        UI.aligned(g,floor.area().title,31+TITLE.width("Lotus Hotel"),22,PAPER);
        button(viewW-268,10,viewW-187,34,"Explore  [M]",false);
        String wallet = economy.getBalance()+" Vibe Tokens";
        UI.aligned(g,wallet,viewW-281-UI.width(wallet),22,GOLD);
        button(viewW-180,10,viewW-89,34,"Games  [Tab]",true);
        button(viewW-83,10,viewW-10,34,"Exit  [Esc]",false);
        button(viewW-83,40,viewW-10,64,"Items  [I]",false);
        int cx=viewW/2, cy=viewH/2;
        var target = focus();
        Glass.round(g,cx-2,cy-2,4,4,2,0xaaffffff);
        String hint = floor.atLift() ? "Lift to "+(floor.area()==Destination.SUITE?"reception":"Sky Suite")
                : floor.atReception() ? "Ask reception for directions"
                : target == null ? null : (target.dealer() ? "Talk to "+target.station().name()+" about " : "")+target.station().game().title;
        if (hint != null) {
            int text = (int)UI.width(hint), w = text+48, x = cx-w/2, y = cy+26;
            Glass.round(g,x,y,w,24,6,0xd918111e);
            Glass.round(g,x+5,y+4,16,16,4,GOLD);
            UI.centered(g,"E",x+5,y+4,16,16,DARK);
            UI.centered(g,hint,x+22,y,w-24,24,PAPER);
        }
        if (floor.area()==Destination.PARK || floor.area()==Destination.PLAZA) {
            String hunt=floor.collected()==CasinoFloor.BLOSSOMS.size()?"Lotus festival   /   All flowers found" :
                    "Find the floating lotuses   "+floor.collected()+" / "+CasinoFloor.BLOSSOMS.size();
            Glass.round(g,14,43,(int)UI.width(hunt)+22,21,5,0xc2180e24);
            UI.aligned(g,hunt,24,53,0xffffb3db);
        }
    }

    private void drawDirectory() {
        shade();
        int x=viewW/2-210,y=viewH/2-162;
        window(x,y,x+420,y+324,"Lotus Hotel","Choose a destination");
        button(x+351,y+9,x+409,y+30,"Close",false);
        for (Destination area:AREAS) {
            int t=y+43+area.ordinal()*48;
            boolean hover=hit(x+13,t,x+407,t+43,pointerX,pointerY);
            row(x+13,t,x+407,t+43,area==floor.area(),hover);
            UI.aligned(g,String.valueOf(area.ordinal()+1),x+27,t+21,GOLD);
            UI.aligned(g,area.title,x+53,t+13,PAPER);
            UI.aligned(g,area.description,x+53,t+29,DIM);
            UI.aligned(g,area==floor.area() ? "Here" : "Go",x+363,t+21,GOLD);
        }
        UI.centered(g,"Walk through the lobby to the lifts, or out the front to the park.",x,y+283,420,29,DIM);
    }

    private void travel(Destination area) {
        directory=false;
        floor.travel(area);
        clickSound(1.15f);
    }

    private void popup() {
        shade();
        int x=viewW/2-184, y=viewH/2-76;
        window(x,y,x+368,y+152,confirmLeave ? "Leave table?" : dialogue.name(),
                confirmLeave ? GAMES[selectedGame].title : dialogue.game().title+" dealer");
        String text = confirmLeave ? "This round is unfinished. Leaving forfeits your current wager of " +
                economy.getPendingRound().getBet() + " Vibe Tokens." : dialogue.game().rules;
        String line = "";
        int ty = y+48;
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line+" "+word;
            if (UI.width(next)>328) {
                UI.aligned(g,line,x+18,ty,PAPER);
                ty+=16;
                line=word;
            } else line=next;
        }
        UI.aligned(g,line,x+18,ty,PAPER);
        button(x+16,y+109,x+204,y+136,confirmLeave ? "Keep playing" : "Visit table",true);
        button(x+216,y+109,x+352,y+136,confirmLeave ? "Forfeit" : "Close",false);
    }

    private void interact(CasinoFloor.Focus target) {
        if (floor.atLift()) {
            if (floor.area()==Destination.SUITE) floor.returnToLobby();
            else travel(Destination.SUITE);
            return;
        }
        if (floor.atReception()) {
            floor.stop();
            directory=true;
            return;
        }
        if (target == null) return;
        floor.stop();
        if (target.dealer()) dialogue = target.station();
        else visit(target.station().game());
    }

    private void inventory() {
        floor.stop();
        minecraft.gui.setScreen(new InventoryScreen(this));
    }

    private void visit(Game game) {
        floor.stop();
        dialogue = null;
        selectedGame = game.ordinal();
        atTable = true;
        notice = "";
    }

    private void drawAgeGate(int mouseX, int mouseY) {
        int gateLeft = left + (panelWidth - 360) / 2, gateTop = top + (panelHeight - 220) / 2;
        window(gateLeft, gateTop, gateLeft + 360, gateTop + 220, "Slots", "virtual tokens only");
        panel(gateLeft + 14, gateTop + 34, gateLeft + 346, gateTop + 172, "Adults only");
        label(dev.vibe.language.LanguageManager.translate("Enter your age to access the virtual arcade."), gateLeft + 27, gateTop + 61, PAPER);
        label(dev.vibe.language.LanguageManager.translate("Vibe Tokens cannot be bought, sold or withdrawn."), gateLeft + 27, gateTop + 78, DIM);
        label(dev.vibe.language.LanguageManager.translate("Age"), gateLeft + 54, gateTop + 119, PAPER);
        row(gateLeft + 122, gateTop + 111, gateLeft + 212, gateTop + 134,true,false);
        label(gateError,gateLeft+24,gateTop+190,0xffff908d);
        button(gateLeft + 28, gateTop + 145, gateLeft + 204, gateTop + 168, "Continue", true);
        button(gateLeft + 214, gateTop + 145, gateLeft + 332, gateTop + 168, "Close", false);
    }

    private int menuEdge() { return left + Math.min(214,panelWidth-510); }

    private void drawArcade(int mouseX, int mouseY) {
        window(left, top, left + panelWidth, top + panelHeight, "Vibe Royal", "");
        button(left+panelWidth-126,top+8,left+panelWidth-12,top+31,"Floor  [Esc]",false);
        String balanceText = economy.getBalance() + " Vibe Tokens";
        label(balanceText, left + panelWidth - 142 - UI.width(balanceText), top + 15, GOLD);
        int menuLeft = left + 14, menuRight = menuEdge(), bodyTop = top + 39, bottom = top + panelHeight - 14;
        panel(menuLeft, bodyTop, menuRight, bottom, "Games");
        for (int index = 0; index < GAMES.length; index++) {
            Game game = GAMES[index]; int y = bodyTop + 22 + index * 28;
            boolean selected = selectedGame == index;
            row(menuLeft + 8, y, menuRight - 8, y + 24, selected, hit(menuLeft + 8, y, menuRight - 8, y + 24, mouseX, mouseY));
            label(dev.vibe.language.LanguageManager.translate(game.title), menuLeft + 16, y + 8, selected ? GOLD : PAPER);
            if (game.atrium()!=null) UI.aligned(g,"NEW",menuRight-43,y+12,0xffff95c4);
        }
        drawWallet(menuLeft + 8, bodyTop + 282, menuRight - 8, bottom - 8, mouseX, mouseY);
        int contentLeft = menuRight + 14, contentRight = left + panelWidth - 14;
        Game selected = GAMES[selectedGame];
        panel(contentLeft, bodyTop, contentRight, bottom, selected.title);
        if (selected == Game.BOOK_OF_VIBE) drawBookOfVibe(contentLeft + 13, bodyTop + 25, contentRight - 13, bottom - 10, mouseX, mouseY);
        else if (selected == Game.MINES) drawMines(contentLeft + 13, bodyTop + 25, contentRight - 13, bottom - 10, mouseX, mouseY);
        else if (selected == Game.POKER) drawHoldem(contentLeft + 18, bodyTop + 31, contentRight - 18, bottom - 12, mouseX, mouseY);
        else if (selected == Game.BLACKJACK) drawBlackjack(contentLeft + 18, bodyTop + 31, contentRight - 18, bottom - 12, mouseX, mouseY);
        else if (selected == Game.CASES) drawCases(contentLeft + 18, bodyTop + 31, contentRight - 18, bottom - 12, mouseX, mouseY);
        else if (selected==Game.ROULETTE) drawRoulette(contentLeft + 18, bodyTop + 31, contentRight - 18, bottom - 12, mouseX, mouseY);
        else lotus.draw(selected.atrium(),contentLeft+18,bodyTop+31,contentRight-18);
    }

    private void drawWallet(int x, int y, int right, int bottom, int mouseX, int mouseY) {
        panel(x, y, right, bottom, "Virtual wallet");
        String net=(sessionNet>0?"+":"")+sessionNet;
        UI.aligned(g,sessionRounds+(sessionRounds==1?" round":" rounds"),x+10,y+32,DIM);
        UI.aligned(g,net+" net",right-10-UI.width(net+" net"),y+32,sessionNet<0 ? 0xffff9298 : PAPER);
        boolean claimable = economy.canClaimAllowance(System.currentTimeMillis());
        button(x+8,y+47,right-8,y+69,claimable ? "Claim 100 tokens" : allowanceLabel(),claimable);
        List<Transaction> history = economy.getHistory();
        for (int i=0;i<history.size() && y+87+i*17<bottom;i++) {
            Transaction last=history.get(i);
            String delta=(last.getNet()>0 ? "+" : "")+last.getNet();
            UI.aligned(g,trim(last.getGame(),right-x-29-(int)UI.width(delta)),x+9,y+82+i*17,DIM);
            UI.aligned(g,delta,right-9-UI.width(delta),y+82+i*17,last.getNet()>=0 ? GOLD : 0xffff9298);
        }
    }

    private void recordRound(Transaction transaction) {
        sessionNet += transaction.getNet();
        sessionRounds++;
    }

    private static final Symbol[] SYMBOLS = Symbol.values();
    private static final Symbol[][] DISPLAY = {
            {Symbol.LUNA, Symbol.COMET, Symbol.LEAF, Symbol.SOL, Symbol.VIBE_BOOK},
            {Symbol.CROWN, Symbol.RIFT, Symbol.VIBE_BOOK, Symbol.WILD, Symbol.SOL},
            {Symbol.LEAF, Symbol.SOL, Symbol.LUNA, Symbol.COMET, Symbol.CROWN}
    };
    private static final int[][] LINES = BookOfVibeSlots.paylines();
    private static final String RETURN = String.format(java.util.Locale.ROOT, "Theoretical return %.1f%%",
            BookOfVibeSlots.expectedReturn()*100);
    private Outcome previous;
    private Transaction receipt;
    private long settledAt;
    private int rowSize() { return 52 + (panelHeight-440)/4; }
    private int slotBetTop() { return top+39+25+20+3*rowSize()+33; }

    private void drawBookOfVibe(int x, int y, int right, int bottom, int mouseX, int mouseY) {
        long now = System.currentTimeMillis();
        boolean playing = pendingRoundId != null;
        boolean restored = playing && outcome == null;
        label("5 paylines", x, y, DIM);
        button(right-86,y-22,right,y-4,"Paytable",false);
        UI.aligned(g,RETURN,right-UI.width(RETURN),y+4,DIM);
        int start = y+20, cell = rowSize(), h = 3*cell, pitch = (right-x)/5;
        int inset = (right-x-pitch*5)/2;
        Glass.round(g,x-3,start-4,right-x+6,h+8,7,0xff0d0b18);
        Glass.roundOutline(g,x-3,start-4,right-x+6,h+8,7,1,GOLD);
        if (restored || outcome==null && receipt!=null) {
            UI.centered(g,restored ? "Recovering saved payout..." : "Saved spin settled",x,start,right-x,h,GOLD);
        } else {
            for (int col=0;col<5;col++) {
                int l = x+inset+col*pitch;
                double travel = playing ? CasinoMotion.remaining(col,now-spinStartedAt) : 0;
                int whole=(int)Math.floor(travel);
                float slide=(float)(travel-whole);
                g.fillGradient(l+2,start,l+pitch-2,start+h,0xff382640,0xff22182f);
                g.enableScissor(l,start,l+pitch,start+h);
                for (int row=0;row<4;row++) {
                    int cy = start+Math.round((row+.5f-slide)*cell);
                    Symbol symbol = strip(col,row+whole);
                    boolean scatter = !playing && outcome!=null && symbol==Symbol.RIFT && outcome.getScatterCount()>=3;
                    int size = Math.min(cell-5,pitch-10);
                    if (scatter) {
                        Glass.roundOutline(g,l+4,cy-cell/2+1,pitch-8,cell-2,5,2,0xff65e9ff);
                        size += Math.round(2*(float)Math.sin(now*.006));
                    }
                    CasinoArt.icon(g,symbol,l+(pitch-size)/2,cy-size/2,size);
                    if (travel==0 && row<3 && hit(l,cy-cell/2,l+pitch,cy+cell/2,mouseX,mouseY)) {
                        Glass.round(g,l+4,cy+cell/2-16,pitch-8,15,3,0xf5151022);
                        UI.centered(g,symbol.getLabel(),l,cy+cell/2-16,pitch,15,PAPER);
                    }
                }
                g.disableScissor();
                g.fillGradient(l+1,start,l+pitch-1,start+14,0xa0090715,0);
                g.fillGradient(l+1,start+h-14,l+pitch-1,start+h,0,0xa0090715);
            }
            if (!playing && outcome != null) {
                for (int i=0;i<LINES.length;i++) if (outcome.isWinningPayline(i)) {
                    drawLine(i,x+inset+pitch/2,start+cell/2,pitch,cell,2f,0xcbffe396);
                }
            }
        }
        int betTop=slotBetTop();
        String result = playing ? "Spinning..." : receipt == null ? "Choose your bet" : receipt.getResult();
        UI.aligned(g,trim(result,right-x-82),x,betTop-16,PAPER);
        if (!playing && receipt!=null) {
            long net=receipt.getNet();
            String sum=(net>0 ? "+" : "")+net+" net";
            UI.aligned(g,sum,right-UI.width(sum),betTop-16,net>0?0xff61e7bb:net==0?PAPER:0xffff8c94);
            if (net>0) sparkles(right-28,betTop-16,now-settledAt);
        }
        drawBetButtons(x,betTop,mouseX,mouseY);
        int spinLeft = x+34+SlotConfig.BETS.length*53+10;
        boolean ready = !playing && economy.getBalance()>=SlotConfig.BETS[selectedBet];
        button(spinLeft,betTop,right,betTop+22,playing ? "Spinning..." : ready ? "Spin" : "Insufficient tokens",ready);
        UI.aligned(g,trim(notice,right-x),x,betTop+41,DIM);
        int guideY=betTop+67;
        for (int i=0;i<LINES.length;i++) {
            int l=x+i*pitch;
            boolean win = !playing && outcome!=null && outcome.isWinningPayline(i);
            row(l,guideY-12,l+pitch-5,guideY+16,win,false);
            drawLine(i,l+pitch/2-23,guideY-6,10,7,1.5f,win ? GOLD : DIM);
        }
        UI.aligned(g,trim("Match from the left. Wilds substitute. Three or more Rifts pay anywhere.",right-x),x,bottom-10,DIM);
    }

    private void drawPaytable() {
        shade();
        int x=viewW/2-210, y=viewH/2-174;
        window(x,y,x+420,y+348,"Paytable","Book of Vibe");
        button(x+350,y+9,x+409,y+29,"Close",false);
        label("Symbol",x+17,y+44,DIM);
        for (int n=2;n<=5;n++) UI.centered(g,n+" hits",x+143+(n-2)*66,y+38,66,20,DIM);
        for (int i=0;i<SYMBOLS.length;i++) {
            Symbol s=SYMBOLS[i];
            int top=y+61+i*29;
            if (i%2==0) Glass.round(g,x+10,top,400,29,3,0xff262034);
            CasinoArt.icon(g,s,x+19,top+2,25);
            UI.aligned(g,s.getLabel(),x+55,top+14,PAPER);
            for (int n=2;n<=5;n++) {
                int payout=s==Symbol.RIFT ? BookOfVibeSlots.scatterPayout(n) : s.payout(n);
                UI.centered(g,payout==0 ? "–" : payout+"x",x+143+(n-2)*66,top,66,29,payout==0?DIM:GOLD);
            }
        }
        UI.aligned(g,"Best match per line, starting on the left. Wilds substitute.",x+18,y+307,PAPER);
        UI.aligned(g,"Rifts pay anywhere. Five or more Rifts pay 10x.",x+18,y+325,DIM);
    }

    private void drawLine(int line,int x,int y,int dx,int dy,float width,int color) {
        for (int col=1;col<5;col++) {
            HudPrimitives.line(g,x+dx*(col-1),y+dy*LINES[line][col-1],x+dx*col,y+dy*LINES[line][col],width,color);
        }
    }

    private void sparkles(int x,int y,long elapsed) {
        if (elapsed < 0 || elapsed > 850) return;
        float t=elapsed/850f;
        for (int i=0;i<14;i++) {
            double a=2*Math.PI*i/14;
            float radius=10+t*(18+(i%3)*8);
            int px=x+(int)(radius*Math.cos(a)),py=y+(int)(radius*Math.sin(a)-12*t+17*t*t);
            g.fill(px-1,py-1,px+2,py+2,HudPrimitives.alpha(GOLD,1-t));
        }
    }

    private Symbol strip(int reel, int row) {
        if (row>=0 && row<3) return outcome==null ? DISPLAY[row][reel] : outcome.get(row,reel);
        int from = row-CasinoMotion.distance(reel);
        if (from>=0 && from<3) {
            return previous==null ? DISPLAY[from][reel] : previous.get(from,reel);
        }
        return SYMBOLS[Math.floorMod(row*3 + reel*5 + reel/2, SYMBOLS.length)];
    }

    private boolean spinning() {
        return pendingRoundId!=null && System.currentTimeMillis()-spinStartedAt<CasinoMotion.stop(4);
    }

    private void drawBetButtons(int x, int top, int mouseX, int mouseY) {
        label(dev.vibe.language.LanguageManager.translate("Bet"), x, top + 7, PAPER);
        for (int index = 0; index < SlotConfig.BETS.length; index++) {
            int bx = x + 34 + index * 53;
            button(bx, top, bx + 48, top + 22, String.valueOf(SlotConfig.BETS[index]), selectedBet == index);
        }
    }

    private final class LotusGames {
        private final int[] selections=new int[LotusTables.Table.values().length];
        private String pending;
        private long start;
        private LotusTables.Result result;

        void draw(LotusTables.Table table,int x,int y,int right) {
            long elapsed=System.currentTimeMillis()-start;
            LotusTables.Result shown=result!=null && result.table()==table ? result : null;
            boolean busy=pending!=null;
            int choice=selections[table.ordinal()];
            UI.aligned(g,table.rules,x,y+5,DIM);
            if (table==LotusTables.Table.BACCARAT) {
                felt(x,y,right,shown==null);
                if (shown!=null) {
                    int count=(int)Math.clamp(elapsed/271,0,6);
                    var player=shown.player();
                    var bank=shown.banker();
                    int pc=Math.min(player.size(),(count+1)/2);
                    int bc=Math.min(bank.size(),Math.min(count/2,count-pc)+(player.size()==2 && count==5 ? 1:0));
                    drawCards("Player",player.subList(0,pc),x,y+39,false);
                    drawCards("Banker",bank.subList(0,bc),x,y+104,false);
                    if (!busy) {
                        TITLE.aligned(g,String.valueOf(shown.first()),right-58,y+56,GOLD);
                        TITLE.aligned(g,String.valueOf(shown.second()),right-58,y+123,GOLD);
                    }
                }
            } else if (table==LotusTables.Table.DICE) {
                LotusGamesArt.dice(g,x,y+16,right,shown,elapsed);
            } else LotusGamesArt.derby(g,x,y+16,right,shown,elapsed);
            int pitch=(right-x+4)/table.options.size();
            for (int i=0;i<table.options.size();i++) {
                int bx=x+i*pitch;
                button(bx,y+185,bx+pitch-4,y+209,table.options.get(i),i==choice);
            }
            drawBetButtons(x,y+224,pointerX,pointerY);
            boolean funded=economy.getBalance()>=SlotConfig.BETS[selectedBet];
            button(x+44+SlotConfig.BETS.length*53,y+224,right,y+246,busy?"In play":funded?table.action:"Insufficient tokens",!busy && funded);
            UI.aligned(g,trim(notice,right-x),x,y+268,GOLD);
            UI.aligned(g,"Returns include your wager. Fractions round down to whole tokens.",x,y+292,DIM);
        }

        void click(Game game,int x,int y,int right,int mx,int my) {
            LotusTables.Table table=game.atrium();
            int pitch=(right-x+4)/table.options.size();
            for (int i=0;i<table.options.size();i++) {
                int bx=x+i*pitch;
                if (hit(bx,y+185,bx+pitch-4,y+209,mx,my)) {
                    selections[table.ordinal()]=i;
                    return;
                }
            }
            if (chooseBet(mx,my,x,y+224)) return;
            if (!hit(x+44+SlotConfig.BETS.length*53,y+224,right,y+246,mx,my)) return;
            int wager=SlotConfig.BETS[selectedBet];
            if (economy.getBalance()<wager) { notice="Not enough Vibe Tokens"; return; }
            var roll=LotusTables.play(table,selections[table.ordinal()],wager,outcomeRandom);
            var saved=economy.beginRound(game.title,wager,roll.description(),roll.payout(),System.currentTimeMillis());
            if (saved==null) { saveFailure(); return; }
            dealt.clear();
            pending=saved.getId();
            result=roll;
            start=System.currentTimeMillis();
            notice="In play   /   "+table.options.get(roll.choice())+"   /   "+wager+" Vibe Tokens";
            clickSound(.84f);
        }
    }

    private void drawHoldem(int x, int y, int right, int bottom, int mouseX, int mouseY) {
        rules("Heads-up Texas Hold'em | 3% virtual rake from winning and split pots", x, y);
        felt(x,y,right,holdem==null);
        if (holdem == null) {
            drawBetButtons(x, y + 180, mouseX, mouseY);
            int playLeft = x + 34 + SlotConfig.BETS.length * 53 + 10;
            boolean ready = economy.getPendingRound() == null && economy.getBalance() >= SlotConfig.BETS[selectedBet];
            button(playLeft, y + 180, right, y + 202, ready ? "Deal Hold'em" : "Not enough tokens", ready);
        } else {
            drawCards("Your hole cards", holdem.getPlayer(), x, y + 25, false);
            drawCards("Community cards", holdem.getBoard(), x, y + 76, false);
            drawCards("House cards", holdem.getHouse(), x, y + 127, !holdem.isComplete());
            String action = holdem.isComplete() ? "Settle showdown" : holdem.getStreet() == HoldemTable.Street.PREFLOP ? "Deal flop" : holdem.getStreet() == HoldemTable.Street.FLOP ? "Deal turn" : holdem.getStreet() == HoldemTable.Street.TURN ? "Deal river" : "Showdown";
            button(x, y + 180, right, y + 202, action, true);
        }
        label(trim(notice, right - x), x, bottom - 30, GOLD);
    }

    private void drawBlackjack(int x, int y, int right, int bottom, int mouseX, int mouseY) {
        rules("Six-deck blackjack | dealer stands on 17 | blackjack pays 3:2", x, y);
        felt(x,y,right,blackjack==null);
        if (blackjack == null) {
            drawBetButtons(x, y + 180, mouseX, mouseY);
            int playLeft = x + 34 + SlotConfig.BETS.length * 53 + 10;
            boolean ready = economy.getPendingRound() == null && economy.getBalance() >= SlotConfig.BETS[selectedBet];
            button(playLeft, y + 180, right, y + 202, ready ? "Deal Blackjack" : "Not enough tokens", ready);
        } else {
            drawCards("Dealer", blackjack.getDealerCards(), x, y + 24, !blackjack.isComplete());
            int handY = y + 78;
            for (int index = 0; index < blackjack.getHands().size(); index++) {
                BlackjackTable.Hand hand = blackjack.getHands().get(index);
                drawCards((!blackjack.isComplete() && index==blackjack.getActiveHand() ? "> " : "") + "Hand " + (index + 1) + ": " + hand.value(), hand.getCards(), x, handY + index * 48, false);
            }
            int actionsTop = y + 180;
            if (blackjack.isComplete()) button(x, actionsTop, right, actionsTop + 22, "Settle blackjack", true);
            else {
                int width = (right - x - 12) / 4;
                button(x, actionsTop, x + width, actionsTop + 22, "Hit", blackjack.canHit());
                button(x + width + 4, actionsTop, x + width * 2 + 4, actionsTop + 22, "Stand", true);
                button(x + width * 2 + 8, actionsTop, x + width * 3 + 8, actionsTop + 22, "Double", blackjack.canDouble());
                button(x + width * 3 + 12, actionsTop, right, actionsTop + 22, "Split", blackjack.canSplit());
            }
        }
        label(trim(notice, right - x), x, bottom - 30, GOLD);
    }

    private static final String ODDS = WeaponCase.odds();
    private static final int GRID = 176, CELL = 45;
    /** The open tab, or null for the Vibe Case. */
    private WeaponCase box = WeaponCase.WEAPONS;
    private WeaponCase.Result weaponResult;
    /** The won item covers the table until it is put away. */
    private boolean reveal;
    /** The weapon whose skins are listed below the case. */
    private Weapon listed = KnifeType.BUTTERFLY;
    private List<WeaponCase.Item> strip = sample(WeaponCase.WEAPONS);
    /** Where inside the winning tile the strip stops, and the tile that last clicked past. */
    private double stripRest;
    private int stripTile;

    private static WeaponSettings weapons() { return WeaponSettings.INSTANCE; }

    void showCase(WeaponCase next) { show(next); }

    private void show(WeaponCase next) {
        box = next;
        reveal = false;
        weaponResult = null;
        if (next == null) return;
        strip = sample(next);
        if (!next.weapons.contains(listed)) listed = next.weapons.getFirst();
    }

    /** One of each weapon with changing skins, for the strip of a closed case. */
    private static List<WeaponCase.Item> sample(WeaponCase box) {
        var items = new java.util.ArrayList<WeaponCase.Item>();
        for (int i=0;i<14;i++) items.add(new WeaponCase.Item(box.weapons.get(i%box.weapons.size()),box.skins().get((i*7+4)%box.skins().size())));
        return items;
    }

    private void drawStrip(int x, int top, int right, int tile, int tall, double at) {
        int cx = (x+right)/2;
        Glass.round(g,x,top,right-x,tall+12,7,DARK);
        g.enableScissor(x+4,top,right-4,top+tall+12);
        for (int i=0;i<strip.size();i++) {
            int l = cx+(int)Math.round((i-at)*tile)-tile/2;
            if (l>right || l+tile<x) continue;
            var item = strip.get(i);
            int color = caseRarityColor(item.rarity());
            boolean under = Math.abs(i-at)<.5;
            Glass.round(g,l+2,top+6,tile-4,tall,5,under ? 0xff3b3347 : 0xff272130);
            // The rarity shines up from the bottom of the tile.
            for (int k=0;k<4;k++) g.fill(l+4,top+6+tall-(k+1)*tall/8,l+tile-4,top+4+tall,HudPrimitives.alpha(color,.07f));
            Glass.round(g,l+2,top+2+tall,tile-4,4,2,color);
            int w = Math.min(tile-10,(tall-34)*2);
            WeaponArt.icon(g,item,false,l+(tile-w)/2,top+9,w,-1);
            UI.centered(g,item.weapon().label(),l,top+tall-27,tile,14,DIM);
            UI.centered(g,item.skin().label(),l,top+tall-14,tile,14,under ? GOLD : PAPER);
        }
        g.disableScissor();
        for (int k=0;k<18;k++) {
            int shade = HudPrimitives.alpha(DARK,.9f*(18-k)/18f);
            g.fill(x+4+k*3,top+2,x+7+k*3,top+tall+10,shade);
            g.fill(right-7-k*3,top+2,right-4-k*3,top+tall+10,shade);
        }
        Glass.round(g,cx-1,top-3,2,tall+18,1,GOLD);
        for (int k=0;k<5;k++) {
            g.fill(cx-5+k,top-4+k,cx+5-k,top-3+k,GOLD);
            g.fill(cx-5+k,top+tall+15-k,cx+5-k,top+tall+16-k,GOLD);
        }
    }

    private void drawWeaponCase(int x, int y, int right, int mouseX, int mouseY) {
        if (caseRoundId != null || reveal) { drawOpening(x,y,right); return; }
        label(switch (box) {
            case WEAPONS -> "Each skin is for one weapon. A skin you already own pays tokens.";
            case GLOVES -> "A skin also unlocks its gloves. One you already own pays tokens.";
            case VALORANT -> "A skin also unlocks its weapon. One you already own pays tokens.";
        },x,y,DIM);
        var skins = box.skins();
        drawStrip(x,y+17,right,92,68,3+(System.currentTimeMillis()%60000)/60000.0*box.weapons.size());
        boolean ready = economy.getPendingRound()==null && economy.getBalance()>=WeaponCase.PRICE;
        button(x,y+101,right,y+121,ready ? "Open for "+WeaponCase.PRICE+" tokens" : "Insufficient tokens",ready);
        for (var tab : weaponTabs(x,y+125,right)) button(tab.left,tab.top,tab.right,tab.top+16,tabName(tab.weapon),tab.weapon==listed);
        var won = economy.getSkins();
        String count = skins.stream().filter(skin -> won.contains(listed.id(skin))).count()+" of "+skins.size();
        label(count,right-4-UI.width(count),y+161,DIM);
        label(trim(notice.isEmpty() ? listed.label()+" skins" : notice,right-x-60),x,y+161,notice.isEmpty() ? PAPER : GOLD);
        int w = (right-x)/6;
        for (int i=0;i<skins.size();i++) {
            var skin = skins.get(i);
            int l = x+i%6*w, t = y+GRID+i/6*CELL;
            boolean owned = won.contains(listed.id(skin)), on = weapons().equipped(new WeaponCase.Item(listed,skin));
            row(l,t,l+w-4,t+41,on,owned && hit(l,t,l+w-4,t+41,mouseX,mouseY));
            WeaponArt.icon(g,new WeaponCase.Item(listed,skin),false,l+(w-4)/2-28,t+1,56,owned ? -1 : 0xff6d6676);
            UI.centered(g,skin.label(),l,t+26,w-4,14,on ? GOLD : owned ? PAPER : 0xff81768a);
            Glass.round(g,l+6,t+38,w-16,2,1,caseRarityColor(WeaponCase.rarity(skin)));
        }
        label(ODDS,x,y+314,DIM);
        button(right-84,y+309,right,y+327,"Inventory",false);
    }

    /** The strip takes the whole table, then the item it stopped on. */
    private void drawOpening(int x, int y, int right) {
        int cx = (x+right)/2, tall = 326;
        Glass.round(g,x,y,right-x,tall,8,DARK);
        long elapsed = System.currentTimeMillis()-caseStartedAt;
        if (weaponResult == null) { UI.centered(g,"Opening...",x,y,right-x,tall,PAPER); return; }
        if (!reveal) {
            float enter = (float)CasinoMotion.easeOut(elapsed,420);
            UI.centered(g,box.title,x,y+36,right-x,20,HudPrimitives.alpha(PAPER,enter));
            drawStrip(x+6,y+90+(int)((1-enter)*26),right-6,132,112,CasinoMotion.strip(elapsed,stripRest));
            return;
        }
        var item = weaponResult.item();
        int color = caseRarityColor(item.rarity());
        long shown = elapsed-CasinoMotion.STRIP_MS;
        float enter = (float)CasinoMotion.easeOut(shown,520);
        for (int k=0;k<9;k++) {
            int r = (int)((150-k*14)*enter);
            Glass.round(g,cx-r,y+118-r*2/3,r*2,r*4/3,r*2/3,HudPrimitives.alpha(color,.05f));
        }
        int w = (int)(300*(.72f+.28f*enter));
        WeaponArt.icon(g,item,true,cx-w/2,y+118-w/4,w,HudPrimitives.alpha(0xffffffff,enter));
        UI.centered(g,item.label(),x,y+208,right-x,20,PAPER);
        UI.centered(g,item.rarity().title,x,y+225,right-x,18,color);
        if (weaponResult.duplicate()) UI.centered(g,"You already own it, so it paid "+weaponResult.payout()+" tokens",x,y+243,right-x,18,DIM);
        else sparkles(cx,y+118,shown);
        button(cx-134,y+276,cx-4,y+300,"Use it",true);
        button(cx+4,y+276,cx+134,y+300,"Continue",true);
    }

    private record WeaponTab(Weapon weapon, int left, int top, int right) { }

    private static String tabName(Weapon weapon) { return weapon.label().replace(" Gloves",""); }

    /** Knives above guns. Longer names get more room. */
    private List<WeaponTab> weaponTabs(int x, int top, int right) {
        var tabs = new java.util.ArrayList<WeaponTab>();
        int line = top;
        for (var kind : Weapon.Kind.values()) {
            var row = box.weapons.stream().filter(weapon -> weapon.kind() == kind).toList();
            if (row.isEmpty()) continue;
            int text = 0;
            for (var weapon : row) text += UI.width(tabName(weapon));
            float space = (float)(right+4-x-text)/row.size(), at = x;
            for (var weapon : row) {
                float end = at+UI.width(tabName(weapon))+space;
                tabs.add(new WeaponTab(weapon,Math.round(at),line,Math.round(end)-4));
                at = end;
            }
            line += 18;
        }
        return tabs;
    }

    private void clickWeaponCase(int mouseX, int mouseY, int x, int y, int right) {
        if (caseRoundId != null) return;
        if (reveal) {
            int cx = (x+right)/2;
            boolean use = hit(cx-134,y+276,cx-4,y+300,mouseX,mouseY);
            if (!use && !hit(cx+4,y+276,cx+134,y+300,mouseX,mouseY)) return;
            var item = weaponResult.item();
            show(box);
            listed = item.weapon();
            notice = "";
            if (use) wear(item,true);
            return;
        }
        for (var tab : weaponTabs(x,y+125,right)) if (hit(tab.left,tab.top,tab.right,tab.top+16,mouseX,mouseY)) {
            listed = tab.weapon;
            notice = "";
            return;
        }
        if (hit(right-84,y+309,right,y+327,mouseX,mouseY)) { inventory(); return; }
        int w = (right-x)/6;
        var skins = box.skins();
        for (int i=0;i<skins.size();i++) {
            int l = x+i%6*w, t = y+GRID+i/6*CELL;
            if (!hit(l,t,l+w-4,t+41,mouseX,mouseY)) continue;
            var item = new WeaponCase.Item(listed,skins.get(i));
            if (economy.getSkins().contains(item.id())) wear(item,!weapons().equipped(item));
            else notice = "Win "+item.label()+" in a "+box.title+" first";
            return;
        }
        if (!hit(x,y+101,right,y+121,mouseX,mouseY)) return;
        var result = box.open(economy.getSkins(),outcomeRandom);
        var pending = economy.beginRound(box.title,WeaponCase.PRICE,result.label(),result.payout(),result.prize(),System.currentTimeMillis());
        if (pending == null) {
            notice = economy.getSaveError() != null ? economy.getSaveError() : economy.getBalance()<WeaponCase.PRICE
                    ? "A "+box.title+" costs "+WeaponCase.PRICE+" tokens" : "Unable to open "+box.title;
            return;
        }
        var tiles = new java.util.ArrayList<WeaponCase.Item>();
        for (int i=0;i<CasinoMotion.STRIP_STOP+5;i++) tiles.add(i==CasinoMotion.STRIP_STOP ? result.item() : box.draw(outcomeRandom));
        WeaponArt.prepare(result.item(),true);
        for (var tile : tiles) WeaponArt.prepare(tile,false);
        strip = tiles;
        stripRest = outcomeRandom.nextDouble()*.88-.44;
        stripTile = 3;
        weaponResult = result;
        caseRoundId = pending.getId(); caseStartedAt = System.currentTimeMillis(); notice = "";
    }

    /** Puts a won skin on its weapon and picks that weapon, or takes the skin off again. */
    private void wear(WeaponCase.Item item, boolean on) {
        var settings = weapons();
        if (on) settings.equip(item);
        else settings.skinSetting(item.weapon()).setValue(KnifeSkin.VANILLA.label());
        VibeFabric.saveSettings();
        clickSound(1.2f);
        notice = !on ? item.weapon().label()+" is back to Vanilla" : item.label()+" is in use"
                + (settings.connected() ? "" : ". To see it, install the Custommodelrender extension");
    }

    /** The tabs over the cases, from left to right. The last one is the Vibe Case. */
    private static final int TABS = WeaponCase.values().length+1;
    private int caseTab(int index, int right) { return right-TABS*84+index*84; }

    private void drawCases(int x, int y, int right, int bottom, int mouseX, int mouseY) {
        for (int i=0;i<TABS;i++) {
            var tab = i<TABS-1 ? WeaponCase.values()[i] : null;
            button(caseTab(i,right),y-27,caseTab(i,right)+80,y-8,tab==null ? "Vibe Case" : tab.title,box==tab);
        }
        if (box != null) { drawWeaponCase(x,y,right,mouseX,mouseY); return; }
        label("Each case holds a random collectible and a token payout",x,y,DIM);
        int cy = y+74, cx=(x+right)/2;
        boolean opening=caseRoundId!=null;
        long elapsed=System.currentTimeMillis()-caseStartedAt;
        double t=opening ? CasinoMotion.easeOut(elapsed,CasinoMotion.CASE_MS) : 1;
        Glass.round(g,x,cy-53,right-x,110,7,DARK);
        boolean revealed=caseResult!=null && !opening;
        int color=revealed ? caseRarityColor(caseResult.getRarity()) : GOLD;
        if (!revealed) {
            Glass.round(g,cx-45,cy-13,90,52,5,0xff8f344b);
            for (int i : new int[]{-1,1}) g.fill(cx+i*29-4,cy-13,cx+i*29+4,cy+39,GOLD);
            int lift=opening ? (int)(Math.sin(elapsed*.04)*2+Math.max(0,elapsed-1370)*.05) : 0;
            Glass.round(g,cx-47,cy-33-lift,94,27,6,0xffc24759);
            g.fill(cx-47,cy-13-lift,cx+47,cy-8-lift,GOLD);
            CasinoArt.icon(g,Symbol.CROWN,cx-14,cy-24-lift,28);
            if (opening) g.fill(x+6,cy+48,x+6+(int)((right-x-12)*t),cy+51,GOLD);
        } else {
            CasinoArt.icon(g,switch(caseResult.getRarity()) {
                case COMMON -> Symbol.LEAF; case RARE -> Symbol.RIFT; case MYTHIC -> Symbol.CROWN; case PRISMATIC -> Symbol.WILD;
            },cx-31,cy-46,62);
            UI.centered(g,caseResult.label(),x,cy+18,right-x,22,color);
            if (caseResult.getPayout()>casePrice) sparkles(cx,cy,elapsed-CasinoMotion.CASE_MS);
        }
        int betTop=y+151;
        drawBetButtons(x,betTop,mouseX,mouseY);
        int openLeft=x+34+SlotConfig.BETS.length*53+10;
        boolean ready=!opening && economy.getPendingRound()==null && economy.getBalance()>=SlotConfig.BETS[selectedBet];
        button(openLeft,betTop,right,betTop+22,opening ? "Opening..." : ready ? "Open Vibe Case" : "Insufficient tokens",ready);
        label(trim(notice,right-x),x,bottom-30,GOLD);
    }

    private String rouletteBetLabel() {
        return switch (rouletteChoice) {
            case STRAIGHT, SPLIT, STREET, CORNER -> rouletteChoice.label+" on "+rouletteNumber;
            default -> rouletteChoice.label;
        };
    }

    private void wheel(int x,int y,int right) {
        int cx=(x+right)/2,cy=y+118;
        long elapsed=System.currentTimeMillis()-rouletteStarted;
        double ball=CasinoMotion.ball(rouletteResult,elapsed);
        int pocket=CasinoMotion.pocket((int)Math.round(ball));
        Glass.round(g,cx-97,cy-97,194,194,97,0xff733445);
        Glass.round(g,cx-91,cy-91,182,182,91,GOLD);
        Glass.round(g,cx-88,cy-88,176,176,88,DARK);
        for (int i=0;i<37;i++) {
            int n=CasinoMotion.pocket(i);
            g.pose().pushMatrix().translate(cx,cy).rotate((float)(i*2*Math.PI/37));
            g.fill(-5,-84,6,-65,n==0 ? 0xff18ae81 : RouletteTable.isRed(n) ? 0xffcb3151 : 0xff392f42);
            g.pose().popMatrix();
        }
        HudPrimitives.ring(g,cx,cy,63,GOLD);
        double angle = ball*2*Math.PI/37;
        Glass.round(g,cx-4+(int)Math.round(75*Math.sin(angle)),cy-4-(int)Math.round(75*Math.cos(angle)),9,9,4,PAPER);
        TITLE.centered(g,String.valueOf(pocket),cx-42,cy-18,84,36,GOLD);
        UI.centered(g,"Your bet: "+rouletteBetLabel(),x,cy+102,right-x,21,DIM);
    }

    private void drawRoulette(int x, int y, int right, int bottom, int mouseX, int mouseY) {
        rules("European roulette | one zero | standard 2.70% virtual house edge", x, y);
        if (rouletteRoundId!=null) {
            wheel(x,y,right);
            label(trim(notice,right-x),x,bottom-30,GOLD);
            return;
        }
        int boardTop = y + 23, cellWidth = 34;
        row(x, boardTop, x + cellWidth, boardTop + 78, rouletteNumber == 0, false);
        label(dev.vibe.language.LanguageManager.translate("0"), x + 13, boardTop + 34, 0xFF72D59B);
        for (int number = 1; number <= 36; number++) {
            int index = number - 1, column = index / 3, row = index % 3, cx = x + cellWidth + column * cellWidth, cy = boardTop + row * 26;
            row(cx, cy, cx + cellWidth - 2, cy + 24, rouletteNumber == number, false);
            String text = String.valueOf(number); label(text, cx + (cellWidth - font.width(text)) / 2, cy + 8, RouletteTable.isRed(number) ? 0xFFFF6C75 : PAPER);
        }
        int controlTop = boardTop + 88;
        RouletteChoice[] values = RouletteChoice.values();
        for (int index = 0; index < values.length; index++) {
            int column = index % 6, row = index / 6, bx = x + column * 73, by = controlTop + row * 26;
            button(bx, by, bx + 68, by + 22, values[index].label, rouletteChoice == values[index]);
        }
        label(dev.vibe.language.LanguageManager.translate("Selected number: ") + rouletteNumber, x, controlTop + 76, DIM);
        drawBetButtons(x, controlTop + 91, mouseX, mouseY);
        int spinLeft = x + 34 + SlotConfig.BETS.length * 53 + 10;
        boolean ready = economy.getPendingRound() == null && economy.getBalance() >= SlotConfig.BETS[selectedBet];
        button(spinLeft, controlTop + 91, right, controlTop + 113, ready ? "Spin selected bet" : "Not enough tokens", ready);
        label(trim(notice, right - x), x, bottom - 30, GOLD);
        label(dev.vibe.language.LanguageManager.translate("Click a table number for straight / split / street / corner coverage."), x, bottom - 14, DIM);
    }

    private final java.util.Map<PlayingCard,Long> dealt = new java.util.IdentityHashMap<>();

    private void felt(int x,int y,int right,boolean ready) {
        Glass.round(g,x,y+16,right-x,157,24,0xff105047);
        Glass.roundOutline(g,x,y+16,right-x,157,24,2,0xff97683e);
        Glass.roundOutline(g,x+5,y+21,right-x-10,147,20,1,0x88ecce88);
        if (!ready) return;
        int cx=(x+right)/2;
        for (int i=-1;i<=1;i++) {
            g.pose().pushMatrix().translate(cx, y+94).rotate(.24f*i);
            back(i*17-15,-43+Math.abs(i)*3);
            g.pose().popMatrix();
        }
        TITLE.centered(g,GAMES[selectedGame].title,x,y+102,right-x,27,GOLD);
    }

    private void back(int x,int y) {
        Glass.round(g,x,y,30,40,4,PAPER);
        Glass.round(g,x+2,y+2,26,36,3,0xff842549);
        Glass.roundOutline(g,x+4,y+4,22,32,2,1,GOLD);
        CasinoArt.icon(g,Symbol.CROWN,x+6,y+11,18);
    }

    private void drawCards(String caption, List<PlayingCard> cards, int x, int y, boolean hidden) {
        UI.aligned(g,caption,x+14,y+16,PAPER);
        int pitch=Math.min(39, 292/Math.max(1,cards.size()));
        for (int index=0;index<cards.size();index++) {
            PlayingCard card=cards.get(index);
            int delay=index*38;
            long start = dealt.computeIfAbsent(card,key -> System.currentTimeMillis()+delay);
            double t = CasinoMotion.easeOut(System.currentTimeMillis()-start,380);
            int cx = x+126+index*pitch+(int)((1-t)*90);
            int cy = y-2-(int)((1-t)*12);
            boolean faceDown=hidden && (holdem!=null || index==1);
            if (t==0) continue;
            float w = faceDown ? 1f : Math.max(.04f,(float)Math.abs(1-2*t));
            g.pose().pushMatrix().translate(cx+15,cy).scale(w,1).translate(-15,0);
            if (faceDown || t<.5) back(0,0);
            else {
                Glass.round(g,0,0,30,40,4,PAPER);
                String rank = card.shortName();
                int ink = switch (card.getSuit()) {
                    case HEARTS, DIAMONDS -> 0xffb12046;
                    default -> DARK;
                };
                UI.centered(g,rank,0,0,30,18,ink);
                TITLE.centered(g,rank.substring(rank.length()-1),0,15,30,20,ink);
            }
            g.pose().popMatrix();
        }
    }

    static int caseRarityColor(VibeCaseTable.Rarity rarity) {
        return rarity == VibeCaseTable.Rarity.PRISMATIC ? 0xFFFF7BD5 : rarity == VibeCaseTable.Rarity.MYTHIC ? 0xFFFFB86C : rarity == VibeCaseTable.Rarity.RARE ? 0xFF75B9FF : DIM;
    }

    private void drawMines(int x, int y, int right, int bottom, int mouseX, int mouseY) {
        rules("5 x 5 grid | 3 mines | cash out whenever you choose", x, y);
        int gridTop = y + 21, cell = 42, gridSize = cell * 5;
        MinesTable board = minesRound==null ? lastMines : minesRound;
        for (int row = 0; row < 5; row++) for (int column = 0; column < 5; column++) {
            int index = row * 5 + column, cx = x + column * cell, cy = gridTop + row * cell;
            boolean revealed = board!=null && board.isRevealed(index);
            row(cx, cy, cx + cell - 2, cy + cell - 2, revealed, minesRound!=null && hit(cx, cy, cx + cell - 2, cy + cell - 2, mouseX, mouseY));
            if (revealed) {
                int size = 30;
                if (index==lastTile) size=(int)(30*CasinoMotion.easeOut(System.currentTimeMillis()-tileAt,235));
                if (board.isComplete() && index==lastTile) {
                    Glass.round(g,cx+1,cy+1,38,38,4,0xff842236);
                    for (int i=0;i<8;i++) {
                        double angle=i*Math.PI/4;
                        HudPrimitives.line(g,cx+20,cy+20,cx+20+size*.51f*(float)Math.sin(angle),
                                cy+20+size*.51f*(float)Math.cos(angle),2,PAPER);
                    }
                    Glass.round(g,cx+10,cy+10,20,20,10,DARK);
                    Glass.round(g,cx+14,cy+14,5,5,2,PAPER);
                } else if (size>0) CasinoArt.icon(g,Symbol.RIFT,cx+20-size/2,cy+20-size/2,size);
            }
        }
        int controlsX = x + gridSize + 16, controlsRight = right;
        if (minesRound == null) {
            label("Choose a wager", controlsX, gridTop + 8, PAPER);
            for (int i=0;i<SlotConfig.BETS.length;i++) {
                int bx=controlsX+i*49;
                button(bx,gridTop+29,bx+45,gridTop+51,String.valueOf(SlotConfig.BETS[i]),i==selectedBet);
            }
            boolean ready = economy.getPendingRound() == null && economy.getBalance() >= SlotConfig.BETS[selectedBet];
            button(controlsX, gridTop + 64, controlsRight, gridTop + 88, ready ? "Start Mines" : "Not enough tokens", ready);
        } else {
            label(dev.vibe.language.LanguageManager.translate("Safe tiles: ") + minesRound.safeReveals(), controlsX, gridTop + 8, PAPER);
            String potential = "Cash out " + (long) Math.floor(SlotConfig.BETS[selectedBet] * minesRound.multiplier());
            button(controlsX, gridTop + 25, controlsRight, gridTop + 47, potential, minesRound.safeReveals() > 0);
            label(dev.vibe.language.LanguageManager.translate("Multiplier ") + String.format(java.util.Locale.ROOT, "%.2fx", minesRound.multiplier()), controlsX, gridTop + 61, DIM);
        }
        label(trim(notice, right - x), x, gridTop + gridSize + 9, DIM);
    }

    private String allowanceLabel() {
        long next = economy.nextAllowanceAt(), remaining = Math.max(0L, next - System.currentTimeMillis());
        return remaining == 0L ? "Claim 100 tokens" : "Allowance in " + (remaining / 60000L + 1L) + "m";
    }
    private String trim(String text, int width) { return UI.fit(text == null ? "" : text, Math.max(1, width)); }
    private boolean hit(int x, int y, int right, int bottom, int mouseX, int mouseY) { return mouseX >= x && mouseX < right && mouseY >= y && mouseY < bottom; }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (!event.buttonInfo().isLeftMouse()) return false;
        layout();
        var local = new MouseButtonEvent(event.x() / scale, event.y() / scale, event.buttonInfo());
        if (!economy.isAdultVerified() && super.mouseClicked(local, twice)) return true;
        if (economy.isAdultVerified() && !atTable && !directory && dialogue == null) {
            interact(focus());
            return true;
        }
        click((int)local.x(), (int)local.y());
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return super.mouseDragged(new MouseButtonEvent(event.x() / scale, event.y() / scale, event.buttonInfo()),
                dx / scale, dy / scale);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(new MouseButtonEvent(event.x() / scale, event.y() / scale, event.buttonInfo()));
    }
    private void click(int mouseX, int mouseY) {
        layout();
        if (!economy.isAdultVerified()) { clickAgeGate(mouseX, mouseY); return; }
        if (directory) {
            int x=viewW/2-210,y=viewH/2-162;
            if (!hit(x,y,x+420,y+324,mouseX,mouseY) || hit(x+351,y+9,x+409,y+30,mouseX,mouseY)) directory=false;
            for (Destination area:AREAS) {
                int t=y+43+area.ordinal()*48;
                if (hit(x+13,t,x+407,t+43,mouseX,mouseY)) travel(area);
            }
            return;
        }
        if (paytable) {
            int x=viewW/2-210,y=viewH/2-174;
            if (!hit(x,y,x+420,y+348,mouseX,mouseY) || hit(x+350,y+9,x+409,y+29,mouseX,mouseY)) paytable=false;
            return;
        }
        if (confirmLeave || dialogue != null) {
            int x=viewW/2-184, y=viewH/2-76;
            if (hit(x+16,y+109,x+204,y+136,mouseX,mouseY)) {
                if (confirmLeave) confirmLeave=false;
                else visit(dialogue.game());
            } else if (hit(x+216,y+109,x+352,y+136,mouseX,mouseY)) {
                if (confirmLeave) forfeit();
                else dialogue=null;
            }
            return;
        }
        if (hit(left+panelWidth-126,top+8,left+panelWidth-12,top+31,mouseX,mouseY)) { onClose(); return; }
        if (selectedGame==Game.BOOK_OF_VIBE.ordinal() && hit(left+panelWidth-113,top+42,left+panelWidth-27,top+60,mouseX,mouseY)) {
            paytable=true;
            return;
        }
        if (animating()) return;
        int menuLeft = left + 14, menuRight = menuEdge(), bodyTop = top + 39, bottom = top + panelHeight - 14;
        for (int index = 0; index < GAMES.length; index++) {
            int y = bodyTop + 22 + index * 28;
            if (hit(menuLeft + 8, y, menuRight - 8, y + 24, mouseX, mouseY)) {
                if (economy.getPendingRound()==null) visit(GAMES[index]);
                else notice = "Finish your current round before switching games";
                return;
            }
        }
        int walletTop = bodyTop + 282;
        if (hit(menuLeft + 16, walletTop + 47, menuRight - 16, walletTop + 69, mouseX, mouseY)) {
            Transaction claim = economy.claimAllowance(System.currentTimeMillis());
            notice = claim == null ? "Allowance is not available yet" : "Added " + claim.getPayout() + " virtual tokens";
            return;
        }
        if (selectedGame == Game.MINES.ordinal()) { clickMines(mouseX, mouseY, menuRight + 27, bodyTop + 46, left + panelWidth - 27); return; }
        if (selectedGame == Game.POKER.ordinal()) { clickHoldem(mouseX, mouseY, menuRight + 32, bodyTop + 31, left + panelWidth - 32); return; }
        if (selectedGame == Game.BLACKJACK.ordinal()) { clickBlackjack(mouseX, mouseY, menuRight + 32, bodyTop + 31, left + panelWidth - 32); return; }
        if (selectedGame == Game.CASES.ordinal()) { clickCases(mouseX, mouseY, menuRight + 32, bodyTop + 31, left + panelWidth - 32); return; }
        if (selectedGame == Game.ROULETTE.ordinal()) { clickRoulette(mouseX, mouseY, menuRight + 32, bodyTop + 31, left + panelWidth - 32); return; }
        if (GAMES[selectedGame].atrium()!=null) {
            lotus.click(GAMES[selectedGame],menuRight+32,bodyTop+31,left+panelWidth-32,mouseX,mouseY);
            return;
        }
        if (pendingRoundId != null) return;
        int x = menuRight + 27, betTop = slotBetTop();
        for (int index = 0; index < SlotConfig.BETS.length; index++) {
            int bx = x + 34 + index * 53;
            if (hit(bx, betTop, bx + 48, betTop + 22, mouseX, mouseY)) { selectedBet = index; return; }
        }
        int spinLeft = x + 34 + SlotConfig.BETS.length * 53 + 10, contentRight = left + panelWidth - 27;
        if (hit(spinLeft, betTop, contentRight, betTop + 22, mouseX, mouseY)) startSpin();
    }

    private void clickAgeGate(int mouseX, int mouseY) {
        int gateLeft = left + (panelWidth - 360) / 2, gateTop = top + (panelHeight - 220) / 2;
        if (hit(gateLeft + 214, gateTop + 145, gateLeft + 332, gateTop + 168, mouseX, mouseY)) { onClose(); return; }
        if (!hit(gateLeft + 28, gateTop + 145, gateLeft + 204, gateTop + 168, mouseX, mouseY)) return;
        confirmAge();
    }

    private void confirmAge() {
        try {
            int age = Integer.parseInt(ageField.getValue().trim());
            if (age < 18) { onClose(); return; }
            if (economy.confirmAdultAge(age)) {
                ageField = null;
                notice = "Adult access verified";
                rebuildWidgets();
            }
        } catch (NumberFormatException ignored) { }
        if (ageField != null) gateError = "Enter a valid age to continue";
    }

    private void startSpin() {
        int bet = SlotConfig.BETS[selectedBet];
        Outcome predetermined = machine.spin(bet, outcomeRandom);
        SlotEconomy.PendingRound pending = economy.beginRound("Book of Vibe", bet, predetermined.resultLabel(), predetermined.getPayout(), System.currentTimeMillis());
        if (pending == null) { notice = economy.getSaveError() == null ? "Unable to place that virtual bet" : economy.getSaveError(); return; }
        nextStop = 0;
        previous = outcome;
        outcome = predetermined; pendingRoundId = pending.getId(); spinStartedAt = System.currentTimeMillis();
        clickSound(.65f);
        notice = "";
    }

    private void finishAnimatedRound() {
        Transaction transaction = economy.completeRound(pendingRoundId, System.currentTimeMillis());
        if (transaction == null) { saveFailure(); return; }
        pendingRoundId = null;
        recordRound(transaction);
        receipt = transaction;
        settledAt = System.currentTimeMillis();
        if (transaction.getNet() > 0L) notice = "You won " + transaction.getNet() + " Vibe Tokens";
        else if (transaction.getNet() == 0L) notice = "You broke even";
        else if (transaction.getPayout() == 0L) notice = "You lost " + transaction.getBet() + " Vibe Tokens";
        else notice = "You lost " + (-transaction.getNet()) + " Vibe Tokens";
    }

    private void clickHoldem(int mouseX, int mouseY, int x, int y, int right) {
        if (holdem == null) {
            int betTop = y + 180;
            if (chooseBet(mouseX, mouseY, x, betTop)) return;
            int playLeft = x + 34 + SlotConfig.BETS.length * 53 + 10;
            if (!hit(playLeft, betTop, right, betTop + 22, mouseX, mouseY)) return;
            int bet = SlotConfig.BETS[selectedBet];
            SlotEconomy.PendingRound pending = economy.beginRound("Texas Hold'em", bet, "Texas Hold'em showdown pending", 0L, System.currentTimeMillis());
            if (pending == null) { notice = "Unable to deal Hold'em"; return; }
            dealt.clear();
            holdem = new HoldemTable(bet, outcomeRandom); holdemRoundId = pending.getId(); notice = "Hold'em dealt. Reveal the flop."; return;
        }
        if (!hit(x, y + 180, right, y + 202, mouseX, mouseY)) return;
        if (!holdem.isComplete()) {
            holdem.advance();
            if (holdem.isComplete()) holdem.getHouse().forEach(dealt::remove);
            notice = holdem.isComplete() ? "Showdown ready" : "Texas Hold'em " + holdem.getStreet().name().toLowerCase(java.util.Locale.ROOT);
            return;
        }
        long payout = holdem.payout();
        if (!economy.updatePendingRound(holdemRoundId, holdem.result(), payout, System.currentTimeMillis())) { notice = "Unable to record showdown"; return; }
        if (finishTableRound(holdemRoundId)) { holdem = null; holdemRoundId = null; }
    }

    private void clickBlackjack(int mouseX, int mouseY, int x, int y, int right) {
        if (blackjack == null) {
            int betTop = y + 180;
            if (chooseBet(mouseX, mouseY, x, betTop)) return;
            int dealLeft = x + 34 + SlotConfig.BETS.length * 53 + 10;
            if (!hit(dealLeft, betTop, right, betTop + 22, mouseX, mouseY)) return;
            int bet = SlotConfig.BETS[selectedBet];
            SlotEconomy.PendingRound pending = economy.beginRound("Blackjack", bet, "Blackjack in progress", 0L, System.currentTimeMillis());
            if (pending == null) { notice = "Unable to deal Blackjack"; return; }
            dealt.clear();
            blackjack = new BlackjackTable(bet, outcomeRandom); blackjackRoundId = pending.getId(); notice = blackjack.isComplete() ? "Blackjack on the deal. Settle the cards." : "Blackjack dealt"; return;
        }
        int actionsTop = y + 180;
        if (!hit(x, actionsTop, right, actionsTop + 22, mouseX, mouseY)) return;
        if (blackjack.isComplete()) { settleBlackjack(); return; }
        int width = (right - x - 12) / 4;
        if (hit(x, actionsTop, x + width, actionsTop + 22, mouseX, mouseY)) blackjack.hit();
        else if (hit(x + width + 4, actionsTop, x + width * 2 + 4, actionsTop + 22, mouseX, mouseY)) blackjack.stand();
        else if (hit(x + width * 2 + 8, actionsTop, x + width * 3 + 8, actionsTop + 22, mouseX, mouseY) && blackjack.canDouble()) {
            long extra = SlotConfig.BETS[selectedBet];
            if (economy.increasePendingWager(blackjackRoundId, extra, System.currentTimeMillis())) blackjack.doubleDown(); else notice = "Not enough tokens to double";
        } else if (hit(x + width * 3 + 12, actionsTop, right, actionsTop + 22, mouseX, mouseY) && blackjack.canSplit()) {
            long extra = SlotConfig.BETS[selectedBet];
            if (economy.increasePendingWager(blackjackRoundId, extra, System.currentTimeMillis())) blackjack.split(); else notice = "Not enough tokens to split";
        }
        if (blackjack.isComplete()) {
            dealt.remove(blackjack.getDealerCards().get(1));
            notice = "Hand complete. Settle the cards.";
        }
    }

    private void settleBlackjack() {
        long payout = blackjack.payout(); String result = blackjack.result();
        if (!economy.updatePendingRound(blackjackRoundId, result, payout, System.currentTimeMillis())) { notice = "Unable to record Blackjack"; return; }
        if (finishTableRound(blackjackRoundId)) { blackjack = null; blackjackRoundId = null; }
    }

    private void clickCases(int mouseX, int mouseY, int x, int y, int right) {
        for (int i=0;i<TABS;i++) if (hit(caseTab(i,right),y-27,caseTab(i,right)+80,y-8,mouseX,mouseY)) {
            if (caseRoundId != null) return;
            show(i<TABS-1 ? WeaponCase.values()[i] : null);
            notice = "";
            return;
        }
        if (box != null) { clickWeaponCase(mouseX,mouseY,x,y,right); return; }
        int betTop = y + 151;
        if (chooseBet(mouseX, mouseY, x, betTop)) return;
        int openLeft = x + 34 + SlotConfig.BETS.length * 53 + 10;
        if (!hit(openLeft, betTop, right, betTop + 22, mouseX, mouseY) || caseRoundId != null) return;
        int bet = SlotConfig.BETS[selectedBet]; caseResult = VibeCaseTable.open(bet, outcomeRandom);
        SlotEconomy.PendingRound pending = economy.beginRound("Vibe Cases", bet, caseResult.label(), caseResult.getPayout(), System.currentTimeMillis());
        if (pending == null) { notice = "Unable to open Vibe Case"; return; }
        casePrice = bet;
        caseRoundId = pending.getId(); caseStartedAt = System.currentTimeMillis(); notice = "";
    }

    private void finishCaseOpening() {
        Transaction transaction = economy.completeRound(caseRoundId, System.currentTimeMillis());
        if (transaction == null) { saveFailure(); return; }
        recordRound(transaction);
        caseRoundId = null;
        if (box != null) {
            weapons().offerSkins(economy.getSkins());
            reveal = weaponResult != null;
            // A case from before the last restart has no strip to show.
            notice = reveal ? "" : transaction.getResult() + (transaction.getPayout() > 0 ? ", paid " + transaction.getPayout() + " tokens" : "");
            if (reveal) minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME,.9f+.15f*weaponResult.item().rarity().ordinal(),.35f));
            return;
        }
        notice = transaction.getResult() + (transaction.getNet() >= 0L ? ", won " + transaction.getNet() : ", lost " + (-transaction.getNet()));
    }

    private void clickRoulette(int mouseX, int mouseY, int x, int y, int right) {
        int boardTop = y + 23, cellWidth = 34;
        if (hit(x, boardTop, x + cellWidth, boardTop + 78, mouseX, mouseY)) { rouletteNumber = 0; return; }
        for (int number = 1; number <= 36; number++) {
            int index = number - 1, column = index / 3, row = index % 3, cx = x + cellWidth + column * cellWidth, cy = boardTop + row * 26;
            if (hit(cx, cy, cx + cellWidth - 2, cy + 24, mouseX, mouseY)) { rouletteNumber = number; return; }
        }
        int controlTop = boardTop + 88;
        RouletteChoice[] choices = RouletteChoice.values();
        for (int index = 0; index < choices.length; index++) {
            int column = index % 6, row = index / 6, bx = x + column * 73, by = controlTop + row * 26;
            if (hit(bx, by, bx + 68, by + 22, mouseX, mouseY)) { rouletteChoice = choices[index]; return; }
        }
        int betTop = controlTop + 91;
        if (chooseBet(mouseX, mouseY, x, betTop)) return;
        int spinLeft = x + 34 + SlotConfig.BETS.length * 53 + 10;
        if (!hit(spinLeft, betTop, right, betTop + 22, mouseX, mouseY)) return;
        int bet = SlotConfig.BETS[selectedBet]; RouletteTable.Result result = RouletteTable.spin(java.util.Collections.singletonList(rouletteBet(bet)), outcomeRandom);
        SlotEconomy.PendingRound pending = economy.beginRound("European Roulette", bet, result.label(), result.getPayout(), System.currentTimeMillis());
        if (pending == null) { notice = "Unable to spin roulette"; return; }
        rouletteRoundId=pending.getId();
        rouletteResult=result.getNumber();
        rouletteStarted=System.currentTimeMillis();
        notice = "Wheel in motion";
        clickSound(.7f);
    }

    private RouletteTable.Bet rouletteBet(long amount) {
        switch (rouletteChoice) {
            case RED: return RouletteTable.colour(true, amount);
            case BLACK: return RouletteTable.colour(false, amount);
            case ODD: return new RouletteTable.Bet(RouletteTable.Type.ODD, amount, rangeFiltered(1, 36, 2));
            case EVEN: return new RouletteTable.Bet(RouletteTable.Type.EVEN, amount, rangeFiltered(2, 36, 2));
            case LOW: return new RouletteTable.Bet(RouletteTable.Type.LOW, amount, range(1, 18));
            case HIGH: return new RouletteTable.Bet(RouletteTable.Type.HIGH, amount, range(19, 36));
            case DOZEN_ONE: return new RouletteTable.Bet(RouletteTable.Type.DOZEN, amount, range(1, 12));
            case DOZEN_TWO: return new RouletteTable.Bet(RouletteTable.Type.DOZEN, amount, range(13, 24));
            case DOZEN_THREE: return new RouletteTable.Bet(RouletteTable.Type.DOZEN, amount, range(25, 36));
            case COLUMN_ONE: return new RouletteTable.Bet(RouletteTable.Type.COLUMN, amount, rangeFiltered(1, 34, 3));
            case COLUMN_TWO: return new RouletteTable.Bet(RouletteTable.Type.COLUMN, amount, rangeFiltered(2, 35, 3));
            case COLUMN_THREE: return new RouletteTable.Bet(RouletteTable.Type.COLUMN, amount, rangeFiltered(3, 36, 3));
            case SPLIT: { int first = rouletteNumber == 0 ? 0 : rouletteNumber, second = first == 0 ? 1 : first % 3 == 0 ? first - 1 : first + 1; return new RouletteTable.Bet(RouletteTable.Type.SPLIT, amount, first, second); }
            case STREET: { int start = rouletteNumber == 0 ? 1 : ((rouletteNumber - 1) / 3) * 3 + 1; return new RouletteTable.Bet(RouletteTable.Type.STREET, amount, start, start + 1, start + 2); }
            case CORNER: { int base = rouletteNumber == 0 ? 1 : Math.max(1, Math.min(32, rouletteNumber - (rouletteNumber - 1) % 3)); return new RouletteTable.Bet(RouletteTable.Type.CORNER, amount, base, base + 1, base + 3, base + 4); }
            default: return new RouletteTable.Bet(RouletteTable.Type.STRAIGHT, amount, rouletteNumber);
        }
    }
    private int[] range(int first, int last) { int[] values = new int[last - first + 1]; for (int index = 0; index < values.length; index++) values[index] = first + index; return values; }
    private int[] rangeFiltered(int first, int last, int step) { int[] values = new int[(last - first) / step + 1]; for (int index = 0; index < values.length; index++) values[index] = first + index * step; return values; }

    private boolean chooseBet(int mouseX, int mouseY, int x, int betTop) {
        for (int index = 0; index < SlotConfig.BETS.length; index++) {
            int bx = x + 34 + index * 53;
            if (hit(bx, betTop, bx + 48, betTop + 22, mouseX, mouseY)) { selectedBet = index; return true; }
        }
        return false;
    }

    private boolean finishTableRound(String roundId) {
        Transaction transaction = economy.completeRound(roundId, System.currentTimeMillis());
        if (transaction == null) { saveFailure(); return false; }
        recordRound(transaction);
        notice = transaction.getResult() + (transaction.getNet() > 0L ? ", won " + transaction.getNet() : transaction.getNet() < 0L ? ", lost " + (-transaction.getNet()) : ", push");
        return true;
    }

    private void saveFailure() {
        nextRetry = System.currentTimeMillis()+1500;
        notice = economy.getSaveError()==null ? "Unable to save the round" : economy.getSaveError();
    }

    private void clickMines(int mouseX, int mouseY, int x, int gridTop, int right) {
        int cell = 42, gridSize = cell * 5;
        if (minesRound == null) {
            int controlsX = x + gridSize + 16, betTop = gridTop + 29;
            for (int index = 0; index < SlotConfig.BETS.length; index++) {
                int bx = controlsX + index * 49;
                if (hit(bx, betTop, bx + 45, betTop + 22, mouseX, mouseY)) { selectedBet = index; return; }
            }
            if (!hit(controlsX, gridTop+64, right, gridTop+88, mouseX, mouseY)) return;
            int bet = SlotConfig.BETS[selectedBet];
            SlotEconomy.PendingRound pending = economy.beginRound("Mines", bet, "Mine hit", 0L, System.currentTimeMillis());
            if (pending == null) { notice = "Unable to start Mines"; return; }
            lastMines=null;
            minesRound = new MinesTable(outcomeRandom); minesRoundId = pending.getId(); notice = "Mines round started"; return;
        }
        if (mouseX >= x && mouseX < x + gridSize && mouseY >= gridTop && mouseY < gridTop + gridSize) {
            int column = (mouseX - x) / cell, row = (mouseY - gridTop) / cell, index = row * 5 + column;
            if (minesRound.isRevealed(index)) return;
            lastTile=index;
            tileAt=System.currentTimeMillis();
            clickSound(1.3f);
            if (minesRound.reveal(index)) { notice = "Safe tile. Cash out or continue."; }
            else finishMines("Mine hit", 0L);
            return;
        }
        int controlsX = x + gridSize + 16;
        if (hit(controlsX, gridTop + 25, right, gridTop + 47, mouseX, mouseY) && minesRound.safeReveals() > 0) {
            finishMines("Mines cashout after " + minesRound.safeReveals() + " safe tiles", minesRound.cashout(SlotConfig.BETS[selectedBet]));
        }
    }

    private void finishMines(String result, long payout) {
        if (!economy.updatePendingRound(minesRoundId, result, payout, System.currentTimeMillis())) { notice = "Unable to record Mines result"; return; }
        if (finishTableRound(minesRoundId)) { lastMines=minesRound; minesRound = null; minesRoundId = null; }
    }


    @Override public boolean keyPressed(KeyEvent event) {
        if (ageField != null && event.isConfirmation()) {
            confirmAge();
            return true;
        }
        if (event.key()==KEY_ESCAPE) { onClose(); return true; }
        if (economy.isAdultVerified() && !atTable) {
            if (event.key()==KEY_M && dialogue==null) {
                floor.stop();
                directory=!directory;
                return true;
            }
            if (directory) {
                int index=event.key()-KEY_1;
                if (index>=0 && index<AREAS.length) travel(AREAS[index]);
                return true;
            }
            if (dialogue != null) {
                if (event.isConfirmation()) visit(dialogue.game());
                return true;
            }
            if (event.key()==KEY_I) { inventory(); return true; }
            if (event.key()==KEY_TAB) { visit(GAMES[selectedGame]); return true; }
            if (event.key()==KEY_E) { interact(focus()); return true; }
            if (floor.press(event.key())) return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean keyReleased(KeyEvent event) {
        floor.release(event.key());
        return super.keyReleased(event);
    }

    private void forfeit() {
        var pending=economy.getPendingRound();
        if (pending != null && economy.updatePendingRound(pending.getId(),"Forfeited",0,System.currentTimeMillis())
                && finishTableRound(pending.getId())) {
            minesRound=null;
            holdem=null;
            blackjack=null;
            atTable=false;
        } else notice="Could not close the round";
        confirmLeave=false;
    }

    @Override public void onClose() {
        if (directory) { directory=false; return; }
        if (paytable) { paytable=false; return; }
        if (dialogue != null) { dialogue = null; return; }
        if (confirmLeave) { confirmLeave=false; return; }
        if (atTable && economy.isAdultVerified()) {
            // Esc can skip the presentation, but still settles the original locked outcome.
            if (pendingRoundId!=null) finishAnimatedRound();
            if (caseRoundId!=null) finishCaseOpening();
            if (rouletteRoundId!=null && finishTableRound(rouletteRoundId)) rouletteRoundId=null;
            if (lotus.pending!=null && finishTableRound(lotus.pending)) lotus.pending=null;
            if (animating()) { minecraft.gui.setScreen(parent); return; }
            if (blackjack != null && blackjack.isComplete()) settleBlackjack();
            if (holdem != null && holdem.isComplete()) {
                if (economy.updatePendingRound(holdemRoundId, holdem.result(), holdem.payout(), System.currentTimeMillis()))
                    finishTableRound(holdemRoundId);
                if (economy.getPendingRound() == null) holdem = null;
            }
            if (economy.getPendingRound()!=null) {
                if (blackjack!=null && !blackjack.isComplete() || holdem!=null && !holdem.isComplete()
                        || minesRound!=null && !minesRound.isComplete()) confirmLeave=true;
                else minecraft.gui.setScreen(parent);
                return;
            }
            atTable=false;
            return;
        }
        minecraft.gui.setScreen(parent);
    }
    @Override public boolean isPauseScreen() { return false; }
}
