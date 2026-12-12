package dev.vibe.fabric.pit;

import java.util.*;
import java.util.regex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.*;
import net.minecraft.ChatFormatting;

/** Reads the actual sidebar (including team prefixes/suffixes), never the red score column. */
public final class PitStatus {
    public final int level,prestige;
    public final double gold;
    public final boolean active;
    private PitStatus(int level,int prestige,double gold,boolean active){this.level=level;this.prestige=prestige;this.gold=gold;this.active=active;}
    public static final PitStatus EMPTY=new PitStatus(-1,-1,0,false);
    private static final Pattern LEVEL=Pattern.compile("\\blevel\\s*[:»]?\\s*\\[?(?:(?:[IVXLCDM]+|\\d+)\\s*[-★]\\s*)?(\\d+)",Pattern.CASE_INSENSITIVE);
    private static final Pattern GOLD=Pattern.compile("\\bgold\\s*[:»]?\\s*([\\d][\\d,. ]*)",Pattern.CASE_INSENSITIVE);
    public static String plain(String text){return text==null?"":ChatFormatting.stripFormatting(text).replace('\u00a0',' ').replace('\u202f',' ').replace('\uff1a',':').replaceAll("[\\u200B-\\u200F\\u2060\\uFEFF]","").trim();}
    public static double amount(String text){try{return Double.parseDouble(text.replace(",", "").replace(" ","").trim());}catch(NumberFormatException e){return -1;}}
    public static PitStatus parse(Collection<String> lines,boolean rewoundConnection){
        int level=-1,prestige=-1;double gold=-1;boolean rewound=rewoundConnection;
        for(String raw:lines){String line=plain(raw);Matcher l=LEVEL.matcher(line),g=GOLD.matcher(line);
            if(l.find())try{level=Integer.parseInt(l.group(1));}catch(NumberFormatException ignored){}
            if(g.find())gold=amount(g.group(1));
            if(line.toLowerCase(Locale.ROOT).startsWith("prestige:"))prestige=roman(line.substring(line.indexOf(':')+1).trim());
            if(line.toLowerCase(Locale.ROOT).contains("rewound.cc"))rewound=true;
        }
        return new PitStatus(level,prestige,gold,rewound&&level>=0&&level<=120&&gold>=0&&Double.isFinite(gold));
    }
    public static Objective sidebar(Minecraft mc) {
        var board=mc.level.getScoreboard();
        var team=board.getPlayersTeam(mc.player.getScoreboardName());
        var slot=team==null?null:team.getColor().map(TeamColor::displaySlot).orElse(null);
        var objective=slot==null?null:board.getDisplayObjective(slot);
        return objective==null?board.getDisplayObjective(DisplaySlot.SIDEBAR):objective;
    }
    public static List<String> lines(Minecraft mc, Objective objective) {
        List<String> lines=new ArrayList<>();
        if(objective==null)return lines;
        var board=mc.level.getScoreboard();
        for(var entry:board.listPlayerScores(objective))if(!entry.owner().startsWith("#"))
            lines.add(PlayerTeam.formatNameForTeam(board.getPlayerTeam(entry.owner()),entry.ownerName()).getString());
        return lines;
    }
    public static PitStatus read(Minecraft mc) {
        if(mc.level==null||mc.player==null)return EMPTY;
        Objective primary=sidebar(mc);
        if(primary==null)return EMPTY;
        boolean connection=rewoundConnection(mc);
        List<String> rows=lines(mc,primary);
        PitStatus status=parse(rows,connection);
        if(status.active)return status;
        for(var slot:DisplaySlot.values()) {
            if(slot==DisplaySlot.LIST||slot==DisplaySlot.BELOW_NAME)continue;
            var alternative=mc.level.getScoreboard().getDisplayObjective(slot);
            if(alternative!=null&&alternative!=primary)rows.addAll(lines(mc,alternative));
        }
        return parse(rows,connection);
    }
    public static boolean inPit(Minecraft mc,PitStatus stats){
        if(mc.player==null||mc.level==null)return false;
        Objective objective=sidebar(mc);
        if(objective!=null&&rewoundConnection(mc)){
            String title=plain(objective.getDisplayName().getString()).toUpperCase(Locale.ROOT);
            if(title.equals("PIT")||title.equals("THE PIT")||title.equals("REWOUND PIT"))return true;
        }
        return stats.active;
    }
    private static boolean rewoundConnection(Minecraft mc) {
        if (mc.getCurrentServer() == null) return false;
        String host = mc.getCurrentServer().ip.toLowerCase(Locale.ROOT).split(":", 2)[0];
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host.equals("rewound.cc") || host.endsWith(".rewound.cc");
    }
    private static int roman(String value){
        if(value.matches("\\d+"))try{return Integer.parseInt(value);}catch(NumberFormatException ignored){}
        if(!value.matches("[IVXLCDM]+"))return -1;
        int total=0,last=0;for(int i=value.length()-1;i>=0;i--){int n=new int[]{1,5,10,50,100,500,1000}["IVXLCDM".indexOf(value.charAt(i))];total+=n<last?-n:n;last=n;}return total;
    }
}
