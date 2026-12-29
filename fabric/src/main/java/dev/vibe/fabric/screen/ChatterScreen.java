package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.chatter.*;
import dev.vibe.chatter.ChatterData.*;
import java.io.IOException;
import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Skeet workspace with rule drafts, a match preview and a separate private password manager. */
public final class ChatterScreen extends Screen {
    private enum Page { RULES, PASSWORDS, GENERATION }
    private final dev.vibe.fabric.module.ClientModules module = VibeFabric.MODULES.client;
    private final ChatterEngine engine;
    private final Screen parent;
    private final Map<String,Field> fields=new LinkedHashMap<>();
    private final List<Hit> hits=new ArrayList<>();
    private Page page=Page.RULES;
    private Rule draft;
    private Password password;
    private String passwordKey,confirmation="",notice="";
    private String insertionField="message";
    private Generation generation;
    private boolean perServer,reveal,error,bindingTrigger;
    private int left,top,scroll;
    private int pointerX,pointerY;
    private String draggingPhaseSlider;
    private float scale=1;
    private static final int WIDTH=704,HEIGHT=438;
    public ChatterScreen(Screen parent) { super(Component.literal("Chatter")); this.parent = parent; engine = module.chatterEngine(); }
    @Override protected void init(){
        Map<String,String> previous=new HashMap<>();for(Map.Entry<String,Field> e:fields.entrySet())previous.put(e.getKey(),e.getValue().getText());
        scale=Math.min(1F,Math.min(width/720F,height/458F));left=(Math.round(width/scale)-WIDTH)/2;top=Math.max(12,(Math.round(height/scale)-HEIGHT)/2);
        if(draft==null)draft=engine.data().rules.isEmpty()?new Rule():engine.data().rules.get(0).copy();
        if(generation==null){generation=engine.data().generation.copy();perServer=engine.data().perServer;}
        layout();for(Map.Entry<String,String> e:previous.entrySet())if(fields.containsKey(e.getKey()))put(e.getKey(),e.getValue());
        
    }
    private void layout(){
        fields.clear();reveal=false;confirmation="";
        if(page==Page.RULES){
            input("trigger",252,94,428,512,false);input("message",252,176,428,512,false);input("slot",252,176,428,1,false);
            input("min",252,222,96,5,false);input("max",362,222,96,5,false);input("cooldown",472,222,208,6,false);input("test",252,325,428,512,false);fillRule();
        }else if(page==Page.PASSWORDS){
            input("search",22,98,196,96,false);input("name",252,105,428,16,false);input("server",252,157,428,255,false);input("password",252,209,310,64,true);fillPassword();
        }else{input("length",252,104,120,2,false);input("letters",252,281,196,2,false);input("digits",474,281,206,2,false);fillGeneration();}
    }
    private void input(String id,int x,int y,int width,int limit,boolean secret){
        Field value=secret?new SecretField(fields.size(),left+x+5,top+y+6,width-10,10):new Field(fields.size(),textFont,left+x+5,top+y+6,width-10,10);
        value.setMaxStringLength(limit);value.setEnableBackgroundDrawing(false);value.setTextColor(TEXT);fields.put(id,value);
    }
    private Field field(String id){return fields.get(id);}private String text(String id){return field(id).getText();}private void put(String id,Object text){field(id).setText(String.valueOf(text));}
    private void fillRule(){put("trigger",draft.trigger);put("message",draft.message);put("slot",draft.hotbarSlot+1);put("min",draft.minimum);put("max",draft.maximum);put("cooldown",draft.cooldown);}
    private List<Field> activeFields(){List<Field> result=new ArrayList<>();for(Map.Entry<String,Field> e:fields.entrySet())if(page!=Page.RULES||!(e.getKey().equals("message")&&draft.action!=Action.MESSAGE||e.getKey().equals("slot")&&draft.action!=Action.INTERACT||e.getKey().equals("trigger")&&draft.source==Source.HOTKEY||(e.getKey().equals("min")||e.getKey().equals("max"))&&draft.action==Action.BLINK_PHASE))result.add(e.getValue());return result;}
    private void setAction(Action action){draft.action=action;for(Field field:fields.values())field.setFocused(false);draggingPhaseSlider=null;}
    private void fillPassword(){put("name",password==null?"":password.name);put("server",password==null?"":password.server);put("password",password==null?"":password.value);}
    private void fillGeneration(){put("length",generation.length);put("letters",generation.lettersLength);put("digits",generation.digitsLength);}

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        this.graphics = graphics; int mouseX = graphics.mouseX(), mouseY = graphics.mouseY(); float partial = 1;
        hits.clear();int mx=Math.round(mouseX/scale),my=Math.round(mouseY/scale);
        pointerX=mx;pointerY=my;
        graphics.pose().pushMatrix().scale(scale);
        try{
            window(left,top,left+WIDTH,top+HEIGHT,"Chatter","");label("Chat, on your terms.",12,32,MUTED);
            button(464,28,148,22,module.chatter.active()?"Chatter: enabled":"Chatter: disabled",module.chatter.active(),() -> module.chatter.enabled().adjust(1));
            button(626,0,28,18,"",page!=Page.RULES,()->navigate(page==Page.RULES?Page.PASSWORDS:Page.RULES));gear(left+640,top+9);
            button(664,0,28,18,"x",false,this::close);
            if(page==Page.RULES)rules(mx,my);else{
                button(12,62,216,24,"< Message rules",false,()->navigate(Page.RULES));
                button(242,62,214,24,"Saved passwords",page==Page.PASSWORDS,()->navigate(Page.PASSWORDS));
                button(464,62,228,24,"Generation",page==Page.GENERATION,()->navigate(Page.GENERATION));
                if(page==Page.PASSWORDS)passwords(mx,my);else generation();
            }
            graphics.fill(left+12,top+410,left+692,top+411,BORDER);
            String footer=!engine.available()?engine.status():notice.isEmpty()?engine.status()+"   |   "+engine.pending()+" queued":notice;
            label(trim(footer,668),18,420,error||!engine.available()?0xFFFF8B90:MUTED);
        }finally{graphics.pose().popMatrix();}
    }
    private void rules(int mx,int my){
        panel(left+12,top+62,left+230,top+400,"Message rules");panel(left+242,top+62,left+692,top+400,"Rule details");
        List<Rule> values=engine.data().rules;scroll=Math.max(0,Math.min(scroll,Math.max(0,values.size()-5)));int y=86;
        for(int i=scroll;i<values.size()&&y+48<=352;i++,y+=52){Rule value=values.get(i);
            row(left+20,top+y,left+222,top+y+48,value.id.equals(draft.id),hover(mx,my,20,y,202,48));
            check(28,y+8,value.enabled,()->{if(clean()){boolean old=value.enabled;value.enabled=!old;if(!persist())value.enabled=old;draft=value.copy();fillRule();}});
            label(trim(value.source==Source.HOTKEY?"Hotkey: "+(value.hotkey==0?"Unbound":dev.vibe.fabric.LegacyKeys.label(value.hotkey)):value.trigger,160),46,y+9,TEXT);label(trim(value.source.name().toLowerCase(java.util.Locale.ROOT)+"  "+(value.action==Action.MESSAGE?"Message":value.action==Action.INTERACT?"Interact slot "+(value.hotbarSlot+1):value.action==Action.BLINK_PHASE?"BlinkPhase":"Leave server")+"  "+(value.action==Action.BLINK_PHASE?seconds(value.phaseDuration):value.minimum+" - "+value.maximum+" ms"),184),28,y+29,MUTED);
            hit(44,y,178,48,()->{if(clean()){draft=value.copy();fillRule();notice="";}});
        }
        scrollbar(225,86,256,values.size(),5);
        button(22,358,92,22,"Add rule",false,()->{if(clean()&&values.size()<64){draft=new Rule();fillRule();say("New rule: enter a trigger and action.",false);}});
        button(122,358,96,22,"Duplicate",false,()->{if(clean()&&values.size()<64){draft=draft.copy();draft.id=UUID.randomUUID().toString();fillRule();say("Duplicated rule. Save to add it.",false);}});
        label(values.size()+" of 64 rules",24,387,MUTED);
        label("Source",252,82,TEXT);int sx=310;for(Source source:Source.values()){String name=source==Source.CHAT?"Chat":source==Source.TITLE?"Title":source==Source.SUBTITLE?"Subtitle":source==Source.HOTKEY?"Hotkey":"Any";button(sx,78,66,14,name,draft.source==source,()->{draft.source=source;bindingTrigger=false;field("trigger").setFocused(false);});sx+=72;}
        if(draft.source==Source.HOTKEY){button(252,97,172,18,bindingTrigger?"Press a key...":draft.hotkey==0?"Choose hotkey":dev.vibe.fabric.LegacyKeys.label(draft.hotkey),bindingTrigger,()->bindingTrigger=true);label("Triggers while playing. Escape cancels binding.",252,119,MUTED);}else{drawField("trigger",252,94,428);label("* matches any text. The ? character is literal.",252,119,MUTED);}
        label("Action",252,139,MUTED);button(302,134,84,22,"Message",draft.action==Action.MESSAGE,()->setAction(Action.MESSAGE));button(392,134,89,22,"Leave server",draft.action==Action.LEAVE,()->setAction(Action.LEAVE));button(487,134,83,22,"Interact",draft.action==Action.INTERACT,()->setAction(Action.INTERACT));button(576,134,104,22,"BlinkPhase",draft.action==Action.BLINK_PHASE,()->setAction(Action.BLINK_PHASE));
        boolean phase=draft.action==Action.BLINK_PHASE;
        label(draft.action==Action.MESSAGE?"Message to send":draft.action==Action.INTERACT?"Hotbar slot (1 to 9)":phase?"Blocks to walk through":"No additional action settings",252,164,MUTED);field("message").setEnabled(draft.action==Action.MESSAGE);field("slot").setEnabled(draft.action==Action.INTERACT);if(draft.action==Action.INTERACT)drawField("slot",252,176,428);else if(draft.action==Action.MESSAGE)drawField("message",252,176,428);
        if(phase)button(252,176,428,22,"Select blocks   ("+draft.phaseBlocks.size()+" selected)",false,this::selectPhaseBlocks);
        label(phase?"Start delay":"Min delay (ms)",252,210,MUTED);label(phase?"Time delay":"Max delay (ms)",362,210,MUTED);label("Cooldown (ms)",472,210,MUTED);
        if(phase){phaseSlider("start",252);phaseSlider("duration",362);}else{drawField("min",252,222,96);drawField("max",362,222,96);}drawField("cooldown",472,222,208);
        check(252,255,draft.oncePerConnection,()->draft.oncePerConnection=!draft.oncePerConnection);label("Once per connection",270,256,TEXT);check(514,255,draft.enabled,()->draft.enabled=!draft.enabled);label("Rule enabled",532,256,TEXT);
        if(phase){label("Time delay is how long BlinkPhase stays active.",252,280,MUTED);label("Selected block collisions return when the timer ends.",252,296,MUTED);}else{
            label("Insert a placeholder",252,280,MUTED);int x=252;
            for(String token:new String[]{"%name%","%password%","%pass%","%s","%n"}){int w=textFont.getStringWidth(token)+16;button(x,292,w,20,token,false,()->insert(token));x+=w+6;}
        }
        label("Try incoming text",252,314,MUTED);drawField("test",252,325,428);
        boolean match=!text("test").isEmpty()&&ChatterEngine.matches(text("trigger"),text("test"),currentName());
        label(draft.source==Source.HOTKEY?"Hotkey rules run in-game. Repeated held keys are ignored.":text("test").isEmpty()?"Preview only. This never sends a message.":match?"Match: the selected action would run.":"No match: check text and wildcard order.",252,352,match?0xFFB0D581:MUTED);
        button(252,372,96,22,"Save rule",false,this::saveRule);button(356,372,84,22,"Discard",false,this::discard);
        button(448,372,124,22,"Rearm rules",false,()->{engine.cancel();say("One-time rules can run again on the next matching chat line.",false);});
        button(580,372,100,22,confirmation.equals(draft.id)?"Confirm delete":"Delete",false,this::deleteRule);
    }
    private static String seconds(int milliseconds){return String.format(Locale.ROOT,"%.1f s",milliseconds/1000.0);}
    private void phaseSlider(String id,int x){
        int value=id.equals("start")?draft.phaseStartDelay:draft.phaseDuration;
        inputBox(left+x,top+222,left+x+96,top+244);
        label(seconds(value),x+5,225,TEXT);
        int fill=Math.round(86*Math.min(1F,value/10000F));
        graphics.fill(left+x+5,top+238,left+x+91,top+241,BORDER);
        graphics.fill(left+x+5,top+238,left+x+5+fill,top+241,accent(.2F));
        graphics.fill(left+x+4+fill,top+236,left+x+7+fill,top+243,TEXT);
        hit(x,222,96,22,()->{draggingPhaseSlider=id;movePhaseSlider(pointerX);});
    }
    private void movePhaseSlider(int mouseX){
        int x=draggingPhaseSlider.equals("start")?252:362;
        int value=Math.round(Math.max(0,Math.min(1,(mouseX-left-x-5)/86F))*100)*100;
        if(draggingPhaseSlider.equals("start"))draft.phaseStartDelay=value;else draft.phaseDuration=Math.max(100,value);
    }
    private void selectPhaseBlocks(){
        try{draft=editedRule();minecraft.gui.setScreen(new BlockPickerScreen(this,"BlinkPhase blocks",draft.phaseBlocks,List.of("minecraft:glass"),blocks->draft.phaseBlocks=new ArrayList<>(blocks)));}
        catch(IllegalArgumentException failure){say(failure.getMessage(),true);}
    }
    private List<Password> visiblePasswords(){List<Password> values=new ArrayList<>();String needle=text("search").toLowerCase(Locale.ROOT);for(Password p:engine.data().passwords)if((p.name+" "+p.server).toLowerCase(Locale.ROOT).contains(needle))values.add(p);values.sort(Comparator.comparing((Password p)->p.name.toLowerCase(Locale.ROOT)).thenComparing(p->p.server));return values;}
    private void passwords(int mx,int my){
        panel(left+12,top+92,left+230,top+400,"");drawField("search",22,98,196);if(text("search").isEmpty()&&!field("search").isFocused())label("Search accounts...",29,104,MUTED);
        List<Password> values=visiblePasswords();scroll=Math.max(0,Math.min(scroll,Math.max(0,values.size()-4)));int y=132;
        for(int i=scroll;i<values.size()&&y+46<=338;i++,y+=50){Password value=values.get(i);row(left+20,top+y,left+222,top+y+46,value.key().equals(passwordKey),hover(mx,my,20,y,202,46));
            label(trim(value.name,184),28,y+9,TEXT);label(trim(value.server.isEmpty()?"All servers":value.server,184),28,y+27,MUTED);
            hit(20,y,202,46,()->{if(clean()){password=value.copy();passwordKey=value.key();fillPassword();reveal=false;}});
        }
        if(values.isEmpty()){label("No saved accounts",28,143,MUTED);label("Passwords appear after",28,163,MUTED);label("register or login rules run.",28,177,MUTED);}
        scrollbar(225,132,200,values.size(),4);button(22,352,196,22,"Add current account",false,this::addCurrentAccount);label(engine.data().passwords.size()+" saved accounts",24,385,MUTED);
        panel(left+242,top+92,left+692,top+400,"");label("Username",252,93,TEXT);drawField("name",252,105,428);
        label("Server address",252,145,TEXT);drawField("server",252,157,428);label("Leave empty to use this entry on all servers.",252,183,MUTED);
        label("Password",252,197,TEXT);drawField("password",252,209,310);button(570,209,110,22,reveal?"Hide":"Show",reveal,()->reveal=!reveal);
        label("Stored encrypted. Kept out of shareable profiles.",252,241,MUTED);label("Edit the password your server accepts. Saving here",252,263,MUTED);label("does not change the password on the server.",252,277,MUTED);
        button(252,302,130,22,"Generate draft",false,()->put("password",engine.examplePassword(engine.data().generation)));
        button(390,302,130,22,"Copy password",false,()->{if(!text("password").isEmpty()){minecraft.keyboardHandler.setClipboard(text("password"));say("Password copied.",false);}});
        button(252,344,130,22,"Save password",false,this::savePassword);button(390,344,130,22,"Discard",false,this::discard);button(528,344,152,22,passwordKey!=null&&passwordKey.equals(confirmation)?"Confirm delete":"Delete entry",false,this::deletePassword);label("Generation settings are in the next tab.",252,383,MUTED);
    }
    private void generation(){
        panel(left+12,top+92,left+230,top+400,"Placeholders");int y=120;
        for(String[] item:new String[][]{{"%name%","Your Minecraft username"},{"%password%","Saved account password"},{"%pass%","Same as %password%"},{"%s","Fresh random letters"},{"%n","Fresh random digits"}}){label(item[0],24,y,TEXT);label(item[1],24,y+16,MUTED);y+=46;}
        label("Repeated password tokens",24,360,MUTED);label("use the same saved value.",24,374,MUTED);panel(left+242,top+92,left+692,top+400,"");
        label("Password length",252,93,TEXT);drawField("length",252,104,120);label("4 - 64 characters",386,111,MUTED);
        check(252,143,generation.lower,()->generation.lower=!generation.lower);label("Lowercase",270,144,TEXT);check(474,143,generation.upper,()->generation.upper=!generation.upper);label("Uppercase",492,144,TEXT);
        check(252,169,generation.digits,()->generation.digits=!generation.digits);label("Digits",270,170,TEXT);check(474,169,generation.symbols,()->generation.symbols=!generation.symbols);label("Symbols",492,170,TEXT);
        check(252,201,generation.excludeAmbiguous,()->generation.excludeAmbiguous=!generation.excludeAmbiguous);label("Avoid confusing characters (O, 0, I, l)",270,202,TEXT);
        check(252,231,perServer,()->perServer=!perServer);label("Separate passwords for each server",270,232,TEXT);
        label("Random letters length (%s)",252,267,MUTED);label("Random digits length (%n)",474,267,MUTED);drawField("letters",252,281,196);drawField("digits",474,281,206);
        label("Changes affect new passwords only.",252,318,MUTED);label("Existing accounts keep their saved password.",252,333,MUTED);button(252,360,160,22,"Save generation",false,this::saveGeneration);button(420,360,122,22,"Discard",false,this::discard);
    }
    private void drawField(String id,int x,int y,int width){inputBox(left+x,top+y,left+x+width,top+y+22);Field value=field(id);if(value instanceof SecretField)((SecretField)value).shown=reveal;value.drawTextBox();}
    private void insert(String token){if(token.equals("%name%")&&insertionField.equals("trigger")){field("trigger").setFocused(true);field("trigger").writeText(token);}else if(draft.action==Action.MESSAGE){field("message").setFocused(true);field("message").writeText(token);}}
    private void button(int x,int y,int width,int height,String text,boolean active,Runnable action){
        boolean over=hover(pointerX,pointerY,x,y,width,height);
        graphics.fill(left+x,top+y,left+x+width,top+y+height,active?0xFF29252F:over?0xFF2A2A30:0xFF202025);
        border(left+x,top+y,left+x+width,top+y+height,active?accent(.2F):over?0xFF5A5963:0xFF35363C);
        if(active)graphics.fill(left+x+1,top+y+height-2,left+x+width-1,top+y+height-1,accent(.2F));
        textFont.drawStringWithShadow(text,left+x+(width-textFont.getStringWidth(text))/2,top+y+Glass.capTop(height),TEXT);
        hit(x,y,width,height,action);
    }
    private void check(int x,int y,boolean enabled,Runnable action){graphics.fill(left+x,top+y,left+x+11,top+y+11,FIELD);border(left+x,top+y,left+x+11,top+y+11,BORDER);if(enabled)graphics.fill(left+x+3,top+y+3,left+x+8,top+y+8,accent(.2F));hit(x,y,13,13,action);}
    private void label(String text,int x,int y,int color){textFont.drawStringWithShadow(text,left+x,top+y,color);}private String trim(String text,int width){return textFont.trimStringToWidth(text,width);}
    private void hit(int x,int y,int width,int height,Runnable action){hits.add(new Hit(left+x,top+y,width,height,action));}private boolean hover(int mx,int my,int x,int y,int w,int h){return mx>=left+x&&mx<left+x+w&&my>=top+y&&my<top+y+h;}
    private void scrollbar(int x,int y,int height,int size,int visible){if(size<=visible)return;int thumb=Math.max(12,height*visible/size),offset=(height-thumb)*scroll/(size-visible);graphics.fill(left+x,top+y+offset,left+x+2,top+y+offset+thumb,accent(.3F));}
    private void gear(int x,int y) {
        for (int ring = 0; ring < 2; ring++) {
            double previousX = x, previousY = y;
            for (int i = 0; i <= 32; i++) {
                double angle = i * Math.PI / 16;
                double radius = ring == 0 ? (i % 4 < 2 ? 6 : 4.5) : 2;
                double nextX = x + Math.cos(angle) * radius, nextY = y + Math.sin(angle) * radius;
                if (i > 0) HudPrimitives.line(graphics, (float)previousX, (float)previousY, (float)nextX, (float)nextY, 1, MUTED);
                previousX = nextX;
                previousY = nextY;
            }
        }
    }
    private void say(String message,boolean failed){notice=message;error=failed;}private int number(String id){try{return Integer.parseInt(text(id));}catch(NumberFormatException failure){throw new IllegalArgumentException("Enter whole numbers in delay and length fields.");}}
    private Rule editedRule(){Rule v=draft.copy();v.trigger=text("trigger");v.message=text("message");if(v.action==Action.INTERACT)v.hotbarSlot=number("slot")-1;if(v.action!=Action.BLINK_PHASE){v.minimum=number("min");v.maximum=number("max");}v.cooldown=number("cooldown");return v;}
    private Rule savedRule(){for(Rule value:engine.data().rules)if(value.id.equals(draft.id))return value;return null;}
    private static boolean same(Rule a,Rule b){return a.trigger.equals(b.trigger)&&a.message.equals(b.message)&&a.action==b.action&&a.source==b.source&&a.hotbarSlot==b.hotbarSlot&&a.hotkey==b.hotkey&&a.enabled==b.enabled&&a.oncePerConnection==b.oncePerConnection&&a.minimum==b.minimum&&a.maximum==b.maximum&&a.cooldown==b.cooldown&&a.phaseStartDelay==b.phaseStartDelay&&a.phaseDuration==b.phaseDuration&&a.phaseBlocks.equals(b.phaseBlocks);}
    private boolean dirty(){if(fields.isEmpty())return false;try{
        if(page==Page.RULES){Rule v=editedRule(),saved=savedRule();return !same(v,saved==null?new Rule():saved);}
        if(page==Page.PASSWORDS){if(password==null)return !text("name").isEmpty()||!text("password").isEmpty()||!text("server").isEmpty();return !text("name").equals(password.name)||!text("server").equals(password.server)||!text("password").equals(password.value)||passwordKey==null;}
        Generation v=editedGeneration(),s=engine.data().generation;return v.length!=s.length||v.lettersLength!=s.lettersLength||v.digitsLength!=s.digitsLength||v.lower!=s.lower||v.upper!=s.upper||v.digits!=s.digits||v.symbols!=s.symbols||v.excludeAmbiguous!=s.excludeAmbiguous||perServer!=engine.data().perServer;
    }catch(IllegalArgumentException failure){return true;}}
    private boolean clean(){if(!dirty())return true;say("Save or Discard your changes first.",true);return false;}
    private boolean persist(){
        try {
            engine.save();
            VibeFabric.saveSettings();
            say("Saved locally.", false);
            return true;
        } catch (IOException | IllegalArgumentException failure) {
            say(failure.getMessage(), true);
            return false;
        }
    }
    private void saveRule(){if(!engine.available())return;try{Rule value=editedRule();value.validate();List<Rule> values=engine.data().rules;Rule old=savedRule();int index=old==null?values.size():values.indexOf(old);if(old==null&&values.size()>=64)throw new IllegalArgumentException("You can save up to 64 rules.");if(old==null)values.add(value);else values.set(index,value);if(!persist()){if(old==null)values.remove(value);else values.set(index,old);return;}draft=value.copy();}catch(IllegalArgumentException failure){say(failure.getMessage(),true);}}
    private void deleteRule(){Rule saved=savedRule();if(saved==null){discard();return;}if(!confirmation.equals(saved.id)){confirmation=saved.id;say("Click Confirm delete to remove this rule.",false);return;}int i=engine.data().rules.indexOf(saved);engine.data().rules.remove(saved);if(!persist()){engine.data().rules.add(i,saved);return;}draft=engine.data().rules.isEmpty()?new Rule():engine.data().rules.get(0).copy();fillRule();confirmation="";}
    private void savePassword(){if(!engine.available())return;try{Password value=new Password(text("name").trim(),ChatterEngine.normalizeServer(text("server")),text("password"));value.validate();List<Password> values=engine.data().passwords;Password old=null;for(Password p:values){if(p.key().equals(passwordKey))old=p;else if(p.key().equals(value.key()))throw new IllegalArgumentException("That username and server already have a password.");}int i=old==null?values.size():values.indexOf(old);if(old==null&&values.size()>=1000)throw new IllegalArgumentException("Password limit reached.");if(old==null)values.add(value);else values.set(i,value);if(!persist()){if(old==null)values.remove(value);else values.set(i,old);return;}password=value.copy();passwordKey=value.key();fillPassword();}catch(IllegalArgumentException failure){say(failure.getMessage(),true);}}
    private void addCurrentAccount(){
        if(!clean())return;Password selected=null;
        for(Password value:engine.data().passwords)if(value.name.equalsIgnoreCase(currentName())) {
            if(value.server.equalsIgnoreCase(currentServer())){selected=value;break;}
            if(value.server.isEmpty())selected=value;
        }
        if(selected!=null){password=selected.copy();passwordKey=selected.key();}
        else{password=new Password(currentName(),engine.data().perServer?currentServer():"",engine.examplePassword(engine.data().generation));passwordKey=null;}
        fillPassword();reveal=false;
    }
    private void deletePassword(){if(passwordKey==null){discard();return;}if(!passwordKey.equals(confirmation)){confirmation=passwordKey;say("Click Confirm delete to remove this local password.",false);return;}List<Password> values=engine.data().passwords;for(int i=0;i<values.size();i++)if(values.get(i).key().equals(passwordKey)){Password old=values.remove(i);if(!persist()){values.add(i,old);return;}break;}password=null;passwordKey=null;fillPassword();confirmation="";}
    private Generation editedGeneration(){Generation v=generation.copy();v.length=number("length");v.lettersLength=number("letters");v.digitsLength=number("digits");return v;}
    private void saveGeneration(){if(!engine.available())return;try{Generation value=editedGeneration();value.validate();Generation old=engine.data().generation;boolean scope=engine.data().perServer;engine.data().generation=value;engine.data().perServer=perServer;if(!persist()){engine.data().generation=old;engine.data().perServer=scope;return;}generation=value.copy();}catch(IllegalArgumentException failure){say(failure.getMessage(),true);}}
    private void discard(){if(page==Page.RULES){Rule saved=savedRule();draft=saved==null?(engine.data().rules.isEmpty()?new Rule():engine.data().rules.get(0).copy()):saved.copy();fillRule();}else if(page==Page.PASSWORDS){password=null;if(passwordKey!=null)for(Password p:engine.data().passwords)if(p.key().equals(passwordKey))password=p.copy();fillPassword();}else{generation=engine.data().generation.copy();perServer=engine.data().perServer;fillGeneration();}say("Changes discarded.",false);}
    private void navigate(Page next){if(!clean())return;page=next;scroll=0;notice="";layout();}private String currentName(){return minecraft.getUser().getName();}private String currentServer(){return minecraft.getCurrentServer()==null?"":ChatterEngine.normalizeServer(minecraft.getCurrentServer().ip);}private void close(){if(clean())minecraft.gui.setScreen(parent);}
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        int x = Math.round((float)event.x() / scale), y = Math.round((float)event.y() / scale);
        pointerX = x; pointerY = y;
        var active = activeFields();
        for (var entry : fields.entrySet()) {
            var field = entry.getValue();
            if (!active.contains(field)) continue;
            field.setFocused(field.isMouseOver(x, y));
            field.mouseClicked(new MouseButtonEvent(x, y, event.buttonInfo()), twice);
            if (field.isFocused() && (entry.getKey().equals("trigger") || entry.getKey().equals("message"))) insertionField = entry.getKey();
        }
        if (event.isLeftMouse()) for (Hit hit : List.copyOf(hits)) if (hit.inside(x, y)) { hit.action.run(); return true; }
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if (event.isLeftMouse() && draggingPhaseSlider != null) { movePhaseSlider(Math.round((float)event.x() / scale)); return true; }
        return false;
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) { draggingPhaseSlider = null; return true; }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (vertical == 0 || page == Page.GENERATION) return false;
        scroll = Math.max(0, scroll + (vertical > 0 ? -1 : 1)); return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (bindingTrigger) {
            if (event.key() != InputConstants.KEY_ESCAPE) draft.hotkey = dev.vibe.fabric.LegacyKeys.code(event.key());
            bindingTrigger = false; return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) { close(); return true; }
        if (event.key() == InputConstants.KEY_TAB) {
            var values = activeFields(); int index = -1;
            for (int i = 0; i < values.size(); i++) if (values.get(i).isFocused()) index = i;
            values.forEach(field -> field.setFocused(false));
            values.get((index + 1) % values.size()).setFocused(true); return true;
        }
        if (event.key() == InputConstants.KEY_RETURN) {
            if (page == Page.RULES) saveRule(); else if (page == Page.PASSWORDS) savePassword(); else saveGeneration();
            return true;
        }
        for (var field : activeFields()) if (field.isFocused()) { confirmation = ""; return field.keyPressed(event); }
        return false;
    }
    @Override public boolean charTyped(CharacterEvent event) {
        for (var field : activeFields()) if (field.isFocused()) { confirmation = ""; return field.charTyped(event); }
        return false;
    }
    @Override public void onClose() { close(); }
    @Override public void removed() { reveal = false; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor graphics) { graphics.fill(0,0,width,height,0xda08080b); }
    private static final class Hit{final int x,y,w,h;final Runnable action;Hit(int x,int y,int w,int h,Runnable action){this.x=x;this.y=y;this.w=w;this.h=h;this.action=action;}boolean inside(int px,int py){return px>=x&&py>=y&&px<x+w&&py<y+h;}}

    private GuiGraphicsExtractor graphics;
    private final TextFont textFont = new TextFont();
    private static final int TEXT = SkeetToolPaint.TEXT, MUTED = SkeetToolPaint.MUTED,
            BORDER = 0xff303137, FIELD = 0xff0c0c0d;
    private void window(int x,int y,int right,int bottom,String title,String detail) { SkeetToolPaint.window(graphics,font,x,y,right-x,bottom-y,title,detail); }
    private void panel(int x,int y,int right,int bottom,String caption) { SkeetToolPaint.panel(graphics,font,x,y,right-x,bottom-y,caption); }
    private void row(int x,int y,int right,int bottom,boolean active,boolean hover) { SkeetToolPaint.row(graphics,x,y,right-x,bottom-y,active,hover); }
    private void border(int x,int y,int right,int bottom,int tint) { SkeetToolPaint.border(graphics,x,y,right-x,bottom-y,tint); }
    private void inputBox(int x,int y,int right,int bottom) { graphics.fill(x,y,right,bottom,FIELD); border(x,y,right,bottom,BORDER); }
    private static int accent(float phase) { return SkeetToolPaint.accent(phase); }
    private final class TextFont {
        int getStringWidth(String text) { return font.width(text); }
        String trimStringToWidth(String text,int width) { return font.plainSubstrByWidth(text,Math.max(0,width)); }
        void drawStringWithShadow(String text,int x,int y,int tint) { graphics.text(font,text,x,y,tint,true); }
    }
    private class Field extends EditBox {
        Field(int id,TextFont ignored,int x,int y,int width,int height) { super(ChatterScreen.this.font,x,y,width,height,Component.empty()); setTextShadow(false); }
        void setMaxStringLength(int length) { setMaxLength(length); }
        void setEnableBackgroundDrawing(boolean value) { setBordered(value); }
        String getText() { return getValue(); }
        void setText(String value) { setValue(value); }
        void writeText(String value) { insertText(value); }
        void setEnabled(boolean enabled) { setEditable(enabled); }
        void drawTextBox() { extractRenderState(graphics); }
    }
    private final class SecretField extends Field {
        boolean shown;
        SecretField(int id,int x,int y,int width,int height) {
            super(id,textFont,x,y,width,height);
            addFormatter((value,index) -> net.minecraft.util.FormattedCharSequence.forward(shown ? value : "*".repeat(value.length()),net.minecraft.network.chat.Style.EMPTY));
        }
    }
}
