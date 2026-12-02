package dev.vibe.hud;

import dev.vibe.Vibe;
import dev.vibe.pit.PitStatus;
import dev.vibe.statistics.StatisticsService;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;

/** Bounded session history. A tracked target dying is explicitly weaker evidence than a server death message. */
public final class SessionJournal implements StatisticsService.ActivityListener {
    public static final SessionJournal INSTANCE=new SessionJournal();
    private static final String PLAYER_NAME = "([A-Za-z0-9_]{1,16})";
    private static final Pattern SERVER_DEATH = Pattern.compile(PLAYER_NAME + " (?:" + String.join("|",
            "was (?:killed|slain|shot|eliminated|struck down|hunted down|bitten|bested|exterminated) by",
            "was (?:knocked|thrown) into the void by", "was (?:knocked off a cliff|scared off an edge|bzzz'd off the edge) by",
            "(?:got rekt|got roasted|met their end|stumbled on a trap set|be sent to Davy Jones' locker) by",
            "(?:fought to the edge|lost a drinking contest) with",
            "was (?:filled full of lead|given the cold shoulder|locked outside during a snow storm) by",
            "was (?:turned to dust|turned to ash|turned into space dust|sent into orbit|buzzed to death|chewed up) by",
            "was (?:mushed|oinked|glazed in BBQ sauce|wrapped into a gift) by")
            + ") " + PLAYER_NAME + "[.!](?: +FINAL KILL!)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PIT_KILL = Pattern.compile("KILL! on (?:\\[[^\\]\\r\\n]{1,16}\\] +)?"
            + PLAYER_NAME + " +\\+[0-9][0-9,.]*XP +\\+[0-9][0-9,.]*g", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEGACY_COLOR = Pattern.compile("\u00ba[0-9a-fk-or]", Pattern.CASE_INSENSITIVE);
    public static final class Entry {
        public final String kind,actor,victim,account,label;public final UUID actorId,victimId;public final ItemStack weapon;public final boolean confirmed,playerVictim,observedDeath;public final long time,wallTime;
        public Entry(String kind,String actor,String victim,UUID actorId,UUID victimId,ItemStack weapon,boolean confirmed,String label,String account){this(kind,actor,victim,actorId,victimId,weapon,confirmed,label,account,true,true);}
        public Entry(String kind,String actor,String victim,UUID actorId,UUID victimId,ItemStack weapon,boolean confirmed,String label,String account,boolean playerVictim,boolean observedDeath){this.playerVictim=playerVictim;this.observedDeath=observedDeath;this.kind=kind;this.actor=actor;this.victim=victim;this.actorId=actorId;this.victimId=victimId;this.weapon=weapon==null?null:weapon.copy();this.confirmed=confirmed;this.label=label;this.account=account;time=System.nanoTime()/1000000;wallTime=System.currentTimeMillis();}
    }
    private final Deque<Entry> history=new ArrayDeque<>();private StatisticsService statistics;private Object world;private boolean dead;private String profile;
    private SessionJournal(){}
    public List<Entry> entries(){return new ArrayList<>(history);}
    public void tick(){Minecraft mc=Minecraft.getMinecraft();Vibe v=Vibe.getInstance();StatisticsService next=v==null?null:v.getStatistics();if(next!=statistics){if(statistics!=null)statistics.removeActivityListener(this);statistics=next;if(next!=null)next.addActivityListener(this);}
        if(world!=mc.theWorld){world=mc.theWorld;dead=false;}if(mc.thePlayer!=null){boolean d=mc.thePlayer.isDead||mc.thePlayer.getHealth()<=0;if(d&&!dead)add(new Entry("Death","",mc.thePlayer.getName(),null,mc.thePlayer.getUniqueID(),null,true,"You died",account()));dead=d;}
        String p=v==null||v.getConfig()==null?null:v.getConfig().getActiveName();if(p!=null&&!p.equals(profile)){if(profile!=null)add(new Entry("Profile","","",null,null,null,true,"Profile: "+p,account()));profile=p;}
    }
    private static String account(){Minecraft mc=Minecraft.getMinecraft();return mc.thePlayer==null?mc.getSession().getUsername():mc.thePlayer.getName();}
    public void bookmark(){add(new Entry("Bookmark","","",null,null,null,true,"Bookmark",account()));}
    private void add(Entry entry){history.addFirst(entry);while(history.size()>64)history.removeLast();}
    @Override public void onActivity(StatisticsService.Activity action,BlockPos pos,EntityLivingBase target){Minecraft mc=Minecraft.getMinecraft();if(action!=StatisticsService.Activity.KILL||target==null||mc.thePlayer==null)return;addKill(mc.thePlayer.getName(),target.getName(),mc.thePlayer.getUniqueID(),target.getUniqueID(),mc.thePlayer.getHeldItem(),false,target instanceof EntityPlayer,target.getHealth()<=0||target.deathTime>0);}
    private void addKill(String actor,String victim,UUID actorId,UUID victimId,ItemStack weapon,boolean confirmed){addKill(actor,victim,actorId,victimId,weapon,confirmed,true,true);}
    private void addKill(String actor,String victim,UUID actorId,UUID victimId,ItemStack weapon,boolean confirmed,boolean playerVictim,boolean observedDeath){long now=System.nanoTime()/1000000;for(Iterator<Entry> i=history.iterator();i.hasNext();){Entry e=i.next();if(now-e.time>3500)break;if(e.kind.equals("Kill")&&sameVictim(e,victim,victimId)){
            if(e.confirmed||!confirmed&&(e.observedDeath||!observedDeath))return;
            i.remove();break;
        }}
        add(new Entry("Kill",actor,victim,actorId,victimId,weapon,confirmed,actor+(actor.isEmpty()?"":" → ")+victim,account(),playerVictim,observedDeath));
    }

    private static boolean sameVictim(Entry entry, String name, UUID id) {
        return id != null && entry.victimId != null ? id.equals(entry.victimId) : entry.victim.equalsIgnoreCase(name);
    }

    public void chat(IChatComponent component) {
        Minecraft mc = Minecraft.getMinecraft();
        if (component == null || mc.thePlayer == null || mc.theWorld == null || translatedDeath(mc, component)) return;
        // Plugin announcements arrive as literal text. Match the entire line so
        // names quoted in normal chat, or bed destruction messages, never count.
        if (!(component instanceof ChatComponentText)) return;
        String raw = component.getUnformattedText();
        if (raw.length() > 256) return;
        String plain = PitStatus.plain(LEGACY_COLOR.matcher(raw).replaceAll(""));
        Matcher death = SERVER_DEATH.matcher(plain);
        if (death.matches()) {
            confirmedKill(mc, death.group(2), death.group(1));
            return;
        }
        Matcher pit = PIT_KILL.matcher(plain);
        if (pit.matches()) confirmedKill(mc, mc.thePlayer.getName(), pit.group(1));
    }

    private boolean translatedDeath(Minecraft mc, IChatComponent component) {
        if (component instanceof ChatComponentTranslation) {
            ChatComponentTranslation message = (ChatComponentTranslation) component;
            Object[] args = message.getFormatArgs();
            if (message.getKey() != null && message.getKey().startsWith("death.") && args.length > 0) {
                confirmedKill(mc, args.length > 1 ? name(args[1]) : "", name(args[0]));
                return true;
            }
        }
        for (IChatComponent sibling : component.getSiblings()) if (translatedDeath(mc, sibling)) return true;
        return false;
    }

    private void confirmedKill(Minecraft mc, String killer, String victim) {
        EntityPlayer actor = killer.equalsIgnoreCase(mc.thePlayer.getName()) ? mc.thePlayer : mc.theWorld.getPlayerEntityByName(killer);
        EntityPlayer target = mc.theWorld.getPlayerEntityByName(victim);
        addKill(killer, victim, actor == null ? null : actor.getUniqueID(), target == null ? null : target.getUniqueID(),
                actor == null ? null : actor.getHeldItem(), true);
    }
    private static String name(Object value){return value instanceof IChatComponent?((IChatComponent)value).getUnformattedText():String.valueOf(value);}
}
