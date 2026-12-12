package dev.vibe.fabric.pit;

import java.util.*;
import java.util.regex.*;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** Only server-provided chest slots are searched; player inventory items never become menu buttons. */
public final class PitMenus {
    private PitMenus(){}
    private static final Pattern NOTIFICATION=Pattern.compile("(?s)^(?:STREAK|KILLSTREAK|KILLS?|(?:MULTI|DOUBLE|TRIPLE|QUADRUPLE|QUADRA|QUAD|QUINTUPLE|PENTA|MEGA)[ -]?KILL|BOUNTY(?: CLAIMED| INCREASED)?|ASSIST|PIT LEVEL UP|MEGASTREAK)!.*");
    public static String title(ChestMenu chest){
        var screen=Minecraft.getInstance().gui.screen();
        return screen==null?"":PitStatus.plain(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
    }
    public static String text(ItemStack item){
        if(item==null||item.isEmpty())return "";
        StringBuilder out=new StringBuilder(PitStatus.plain(item.getHoverName().getString()));
        var lore=item.get(DataComponents.LORE);
        if(lore!=null)for(var line:lore.lines())out.append('\n').append(PitStatus.plain(line.getString()));
        return out.toString();
    }
    public static int findPerkSlot(ChestMenu chest,int number){
        Pattern slot=Pattern.compile("perk slot\\s*#?"+number+"\\b",Pattern.CASE_INSENSITIVE);
        int size=chest.getRowCount()*9;
        for(int i=0;i<size;i++)if(slot.matcher(text(chest.getSlot(i).getItem())).find())return i;
        int fixed=10+number;
        if(fixed<size){ItemStack stack=chest.getSlot(fixed).getItem();
            if(PitPerk.from(stack)!=null||stack!=null&&"light_gray_dye".equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()))return fixed;
        }
        return -1;
    }
    public static int findItem(ChestMenu chest,String item){
        int size=chest.getRowCount()*9;
        for(int i=0;i<size;i++){ItemStack stack=chest.getSlot(i).getItem();if(stack!=null&&item.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()))return i;}return -1;
    }
    public static boolean locked(ItemStack stack){String s=text(stack).toLowerCase(Locale.ROOT);return s.contains("requires")||s.contains("locked")&&!s.contains("unlocked")||s.contains("not unlocked")||s.contains("not enough")||s.contains("insufficient")||s.contains("cannot afford")||s.contains("can't afford");}
    public static boolean prestigeReady(ItemStack stack){
        String s=text(stack).toLowerCase(Locale.ROOT);if(locked(stack)||!s.contains("click to prestige"))return false;
        if(s.contains("cooldown:")&&!s.matches("(?s).*cooldown:\\s*ready\\b.*"))return false;
        Matcher gold=Pattern.compile("gold this prestige\\s*:\\s*([\\d,.]+)\\s*/\\s*([\\d,.]+)").matcher(s);
        return !gold.find()||PitStatus.amount(gold.group(1))>=PitStatus.amount(gold.group(2));
    }
    public static boolean noisyMessage(String raw){return NOTIFICATION.matcher(PitStatus.plain(raw)).matches();}
}
