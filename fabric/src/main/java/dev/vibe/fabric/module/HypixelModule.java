package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.companion.WalkPathfinder;
import dev.vibe.fabric.companion.WorldWalkTerrain;
import dev.vibe.fabric.pit.PitStatus;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.HypixelWeaponsScreen;
import dev.vibe.setting.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import dev.vibe.fabric.command.FabricCommands;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HypixelModule {
    private final List<Modules.Option> options=new ArrayList<>();
    private <T extends Setting<?>> T addSetting(T setting){options.add(Modules.Option.legacy(setting));return setting;}
    private Minecraft mc;
    private boolean running;
    public static final String MURDER = "Murder Mystery", BLOCK_PARTY = "BlockParty", PIT_BOT = "PitBot";
    private final MultiSelectSetting modes = addSetting(new MultiSelectSetting("Modes", Arrays.asList(MURDER, BLOCK_PARTY, PIT_BOT), Arrays.asList(MURDER)));
    private final BooleanSetting weaponEditor = addSetting(new BooleanSetting("Open weapon editor", false,
            () -> modes.isSelected(MURDER)));
    private final StringSetting murderWeapons = addSetting(new StringSetting("Murder weapons", MurderWeapons.DEFAULTS, 16384, () -> modes.isSelected(MURDER)));
    private final BooleanSetting detectBow = addSetting(new BooleanSetting("Detect bow", true, () -> modes.isSelected(MURDER)));
    private final BooleanSetting murdererTracer = addSetting(new BooleanSetting("Murderer tracer", true, () -> modes.isSelected(MURDER)));
    private final BooleanSetting announce = addSetting(new BooleanSetting("Announce murderer", false, () -> modes.isSelected(MURDER)));
    private final BooleanSetting silentMurderer = addSetting(new BooleanSetting("Auto Weapon", false, () -> modes.isSelected(MURDER)));
    public final dev.vibe.inventory.ItemSwitching switching = new dev.vibe.inventory.ItemSwitching(s->options.add(Modules.Option.legacy(s)),"Silent",()->modes.isSelected(MURDER)&&silentMurderer.isEnabled());
    private final ColorSetting murdererColor = addSetting(new ColorSetting("Murderer ESP color", 0xFFFF4B57, () -> modes.isSelected(MURDER)));
    private final ColorSetting bowColor = addSetting(new ColorSetting("Bow ESP color", 0xFF54A8FF, () -> modes.isSelected(MURDER) && detectBow.isEnabled()));
    private final BooleanSetting highlightGold = addSetting(new BooleanSetting("Highlight dropped gold", true, () -> modes.isSelected(MURDER)));
    private final BooleanSetting goldPath = addSetting(new BooleanSetting("Path to closest gold", false, () -> modes.isSelected(MURDER)));
    private final ColorSetting goldColor = addSetting(new ColorSetting("Gold highlight color", 0x60FFD64A, () -> modes.isSelected(MURDER) && highlightGold.isEnabled()));
    private final BooleanSetting blockPartyMove = addSetting(new BooleanSetting("Move automatically", true, () -> modes.isSelected(BLOCK_PARTY)));
    private final NumberSetting blockPartyRange = addSetting(new NumberSetting("Dance floor range", 10, 4, 20, 1, () -> modes.isSelected(BLOCK_PARTY)));
    private final StringSetting pitTarget = addSetting(new StringSetting("Walk to player", "", 16, () -> modes.isSelected(PIT_BOT)));
    private final BooleanSetting pitSprint = addSetting(new BooleanSetting("Auto sprint", true, () -> modes.isSelected(PIT_BOT)));
    private final BooleanSetting pitPathfinding = addSetting(new BooleanSetting("Pathfinding", true, () -> modes.isSelected(PIT_BOT)));
    private final NumberSetting pitDistance = addSetting(new NumberSetting("Follow distance", 1.5, 1, 6, .25, () -> modes.isSelected(PIT_BOT)));

    private final Map<String, String> murderers = new HashMap<String, String>();
    private final Set<String> bowUsers = new HashSet<String>();
    private final Set<String> announced = new HashSet<String>();
    private final Random random = new Random();
    private Object observedWorld;
    private boolean murderRoundActive, localMurderer, localSpectator;
    private String cachedWeaponValue;
    private Set<String> cachedWeapons = Collections.emptySet();
    private boolean forcedForward;
    private int oldFps=-1;
    private boolean oldPauseOnLostFocus, forcedSprint;
    private List<BlockPos> pitPath = Collections.emptyList();
    private BlockPos pathGoal;
    private int pathIndex, pathAge, stuckTicks;
    private double lastX, lastZ;
    private String pitStatus = "Set Walk to player";
    private List<BlockPos> goldRoute=List.of();
    private BlockPos goldTarget;
    private int nextGoldUpdate;
    private int blockPartyColor = -1;
    private BlockPos blockPartyTarget;
    private static final String[] ACCUSATIONS = {
            "I saw %s with a %s", "I think %s is the murderer, he killed someone with a %s", "Watch out, %s has a %s",
            "%s is holding a %s", "%s looks like the murderer with that %s", "Careful around %s and the %s",
            "I spotted %s using a %s", "%s is suspicious with a %s", "The murderer is probably %s with a %s",
            "%s has the murderer weapon: %s", "I just saw %s carrying a %s", "Keep distance from %s, they have a %s",
            "%s may be the murderer because of the %s", "%s is armed with a %s", "%s is suspicious; I saw a %s",
            "%s was seen with a %s", "I believe %s is the murderer with a %s", "Potential murderer: %s holding a %s",
            "%s has an illegal %s", "I saw a %s in %s's hand", "%s is not safe; they have a %s", "%s looks armed with a %s"
    };


    public final Modules.Module module=new Modules.Module("Hypixel","Meme","Murder Mystery, BlockParty and PitBot helpers",Modules.Option.toggle("Enabled",false),List.copyOf(options));
    private boolean isEnabled(){return module.active();}
    public MultiSelectSetting getModes() { return modes; }
    public StringSetting getMurderWeapons() {
        // Upgrade only the previous stock list in memory. Custom lists and files stay user-controlled.
        if (!murderWeapons.getValue().equals(cachedWeaponValue) && MurderWeapons.isLegacyDefault(murderWeapons.getValue()))
            murderWeapons.setValue(MurderWeapons.DEFAULTS);
        return murderWeapons;
    }
    public BooleanSetting getHighlightGold() { return highlightGold; }
    public BooleanSetting getGoldPath() { return goldPath; }
    public ColorSetting getGoldColor() { return goldColor; }
    public StringSetting getPitTarget() { return pitTarget; }

    public void tick(Minecraft client) {
        mc=client;
        if(weaponEditor.isEnabled()){
            weaponEditor.setEnabled(false);
            if(!(client.gui.screen() instanceof HypixelWeaponsScreen))
                client.gui.setScreen(new HypixelWeaponsScreen(this,client.gui.screen()));
        }
        if(!isEnabled()){
            if(running){resetRound();resetPath();releaseMovement();restoreFps();observedWorld=null;running=false;}
            return;
        }
        running=true;
        if (observedWorld != mc.level) { resetRound(); resetPath(); releaseMovement(); }
        observedWorld = mc.level;
        if (mc.player == null || mc.level == null) { resetRound(); releaseMovement(); restoreFps(); resetPath(); return; }
        updateMurderContext();
        if (murderRoundActive) scanMurderers();
        if (modes.isSelected(PIT_BOT)) tickPitBot();
        else {
            restoreFps(); resetPath();
            if (modes.isSelected(BLOCK_PARTY) && onHypixel()) tickBlockParty();
            else releaseMovement();
        }
    }

    public void receiveChat(String raw) {
        if (!isEnabled() || raw == null) return;
        String lower = raw.replaceAll("\u00a7[0-9A-FK-ORa-fk-or]", "").toLowerCase(Locale.ROOT);
        if (modes.isSelected(MURDER) && (lower.contains("you died") || lower.contains("you are now spectating") || lower.contains("you are a spectator"))) {
            localSpectator = true; localMurderer = false; return;
        }
        if (lower.contains("game over") || lower.contains("murderer has won") || lower.contains("innocents win")
                || lower.contains("murderer was") || lower.contains("victory")) { resetRound(); return; }
        if (!modes.isSelected(BLOCK_PARTY)) return;
        if (!lower.contains("color")) return;
        String[] colors = {"white","orange","magenta","light blue","yellow","lime","pink","gray","silver","cyan","purple","blue","brown","green","red","black"};
        for (int i = 0; i < colors.length; i++) if (lower.contains(colors[i])) { blockPartyColor = i; blockPartyTarget = null; return; }
    }

    public int visualColor(LivingEntity entity) {
        if (!isMurderMysteryActive() || !(entity instanceof Player)) return 0;
        String name = entity.getName().getString().toLowerCase(Locale.ROOT);
        if (murderers.containsKey(name)) return murdererColor.getArgb();
        return detectBow.isEnabled() && bowUsers.contains(name) ? bowColor.getArgb() : 0;
    }
    public int murdererColor(LivingEntity entity) {
        return isMurderMysteryActive() && entity instanceof Player
                && murderers.containsKey(entity.getName().getString().toLowerCase(Locale.ROOT)) ? murdererColor.getArgb() : 0;
    }
    public boolean isSpectating() {
        return localSpectator || mc.player == null || mc.player.isDeadOrDying()
                || mc.player.isSpectator();
    }

    public boolean suppressVisuals() { return mc!=null && isEnabled() && modes.isSelected(PIT_BOT) && mc.player != null && mc.level != null; }
    public boolean blockEscapeMenu() { return suppressVisuals(); }

    public void renderWorld() {
        if(!isMurderMysteryActive())return;
        if(!localMurderer&&murdererTracer.isEnabled())for(var player:mc.level.players()) {
            if(player==mc.player||!player.isAlive()||murdererColor(player)==0)continue;
            var camera=mc.gameRenderer.mainCamera();
            Gizmos.line(camera.position().add(mc.player.getLookAngle().scale(.2)),player.getBoundingBox().getCenter(),murdererColor.getArgb(),1.7f).setAlwaysOnTop();
            break;
        }
        if(!highlightGold.isEnabled()&&!goldPath.isEnabled())return;
        ItemEntity nearest=null;
        for(var entity:mc.level.entitiesForRendering())if(entity instanceof ItemEntity item&&isDroppedGold(item)){
            if(highlightGold.isEnabled())Gizmos.cuboid(item.getBoundingBox(),GizmoStyle.strokeAndFill(goldColor.getArgb()|0xff000000,1f,goldColor.getArgb())).setAlwaysOnTop();
            if(nearest==null||item.distanceToSqr(mc.player)<nearest.distanceToSqr(mc.player))nearest=item;
        }
        if(goldPath.isEnabled()&&nearest!=null){
            var prev=mc.player.position();
            if(mc.player.tickCount>=nextGoldUpdate||!nearest.blockPosition().equals(goldTarget)){
                goldTarget=nearest.blockPosition();
                var terrain=new WorldWalkTerrain(mc.level,mc.player);
                goldRoute=WalkPathfinder.find(terrain,mc.player.blockPosition(),goldTarget,32,1024);
                nextGoldUpdate=mc.player.tickCount+10;
            }
            for(var pos:goldRoute){
                var next=net.minecraft.world.phys.Vec3.atBottomCenterOf(pos).add(0,.1,0);
                Gizmos.line(prev,next,goldColor.getArgb()|0xff000000,2);prev=next;
            }
        }
    }

    public void banner(GuiGraphicsExtractor g){
        if(!suppressVisuals())return;
        g.fill(0,0,g.guiWidth(),g.guiHeight(),0xff000000);
        g.pose().pushMatrix();g.pose().scale(2,2);
        g.centeredText(mc.font,"PITBOT IS ENABLED",g.guiWidth()/4,8,0xffff4048);
        g.pose().popMatrix();
        g.centeredText(mc.font,pitStatus,g.guiWidth()/2,38,0xffffb8b8);
    }

    private void scanMurderers() {
        Set<String> weapons = weaponNames();
        for (Object value : mc.level.players()) {
            if (!(value instanceof Player) || value == mc.player || ((Player) value).isDeadOrDying()) continue;
            Player player = (Player) value;
            ItemStack held = player.getMainHandItem();
            String key = player.getName().getString().toLowerCase(Locale.ROOT);
            // Detection also supplies Path; the Detect bow switch controls only the ESP override.
            if (held != null && held.getItem() == Items.BOW) bowUsers.add(key);
            if (!MurderWeapons.matches(weapons, held)) continue;
            if (!murderers.containsKey(key)) {
                String item = vanillaItemName(held);
                murderers.put(key, item);
                if (!isSpectating()) {
                    FabricCommands.say("\u00a7fMurderer detected: \u00a7c" + player.getName().getString() + " \u00a77(" + item + ")");
                    if (announce.isEnabled() && announced.add(key)) mc.player.connection.sendChat(String.format(Locale.ROOT, ACCUSATIONS[random.nextInt(ACCUSATIONS.length)], player.getName().getString(), item));
                }
            }
        }
    }

    private void updateMurderContext() {
        var objective=PitStatus.sidebar(mc);
        // The connection address can be a proxy. The visible game sidebar identifies the round.
        if (!modes.isSelected(MURDER) || objective == null
                || !plain(objective.getDisplayName().getString()).contains("murder mystery")) {
            if (murderRoundActive) resetRound();
            return;
        }
        boolean round = false, knownRole = false, murderer = false, spectator = false;
        for(String row:PitStatus.lines(mc,objective)){
            String line=plain(row);
            if (line.startsWith("role:")) { round = knownRole = true; murderer = line.contains("murderer"); }
            if (line.contains("spectating") || line.startsWith("role:") && (line.contains("spectator") || line.contains("dead"))) spectator = true;
            if (line.contains("innocents left:") || line.contains("time left:")) round = true;
        }
        if (!round) { if (murderRoundActive) resetRound(); return; }
        if (!murderRoundActive) localSpectator = false;
        murderRoundActive = true;
        localSpectator |= spectator;
        if (knownRole) localMurderer = murderer;
        else if (mc.player.getInventory() != null) {
            for (ItemStack item : mc.player.getInventory().getNonEquipmentItems()) if (isMurderWeapon(item)) { localMurderer = true; break; }
        }
    }

    private static String plain(String value) {
        return value == null ? "" : net.minecraft.ChatFormatting.stripFormatting(value)
                .replace('\u00a0', ' ').trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public boolean isMurderMysteryActive() {
        return mc!=null && isEnabled() && modes.isSelected(MURDER) && murderRoundActive && observedWorld == mc.level
                && mc.level != null && mc.player != null && !mc.player.isDeadOrDying();
    }

    public boolean isMurderMysteryPathTarget(LivingEntity entity, boolean toMurderer, boolean toBowHolders) {
        if (!isMurderMysteryActive() || !(entity instanceof Player) || entity == mc.player || entity.isDeadOrDying()) return false;
        String name = entity.getName().getString().toLowerCase(Locale.ROOT);
        return localMurderer ? toBowHolders && bowUsers.contains(name) && !murderers.containsKey(name)
                : toMurderer && murderers.containsKey(name);
    }

    public boolean usesMurderMysteryPathTargets(boolean toMurderer, boolean toBowHolders) {
        return isMurderMysteryActive() && (localMurderer ? toBowHolders : toMurderer);
    }

    public boolean shouldHighlightGold(ItemEntity item) {
        return isMurderMysteryActive() && highlightGold.isEnabled() && isDroppedGold(item);
    }

    public boolean isGoldPathTarget(ItemEntity item) {
        return isMurderMysteryActive() && goldPath.isEnabled() && isDroppedGold(item);
    }

    private static boolean isDroppedGold(ItemEntity item) {
        ItemStack stack = item == null || !item.isAlive() ? null : item.getItem();
        return stack != null && !stack.isEmpty() && stack.getItem() == Items.GOLD_INGOT;
    }

    private void tickBlockParty() {
        if (!blockPartyMove.isEnabled() || blockPartyColor < 0) { if (!modes.isSelected(PIT_BOT)) releaseMovement(); return; }
        if (blockPartyTarget == null || !isCorrectPartyBlock(blockPartyTarget)) blockPartyTarget = nearestPartyBlock();
        if (blockPartyTarget == null) { if (!modes.isSelected(PIT_BOT)) releaseMovement(); return; }
        double dx = blockPartyTarget.getX() + .5D - mc.player.getX(), dz = blockPartyTarget.getZ() + .5D - mc.player.getZ();
        if (dx * dx + dz * dz < .20D) { if (!modes.isSelected(PIT_BOT)) releaseMovement(); return; }
        steer((float) (Math.atan2(dz, dx) * 180.0D / Math.PI - 90.0D), true, false, "HypixelBlockParty");
    }

    private void tickPitBot() {
        if (oldFps < 0) {
            oldFps = mc.options.framerateLimit().get();
            oldPauseOnLostFocus = mc.options.pauseOnLostFocus;
        }
        mc.options.framerateLimit().set(30);
        mc.options.pauseOnLostFocus = false;
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.PauseScreen) mc.gui.setScreen(null);
        if (mc.player.isDeadOrDying() || mc.player.getHealth() <= 0) { stopPit("Waiting for respawn"); return; }
        String wanted = pitTarget.getValue().trim(); if (wanted.isEmpty()) { stopPit("Set Walk to player"); return; }
        Player target = null;
        for (Object value : mc.level.players()) if (value instanceof Player && value != mc.player
                && !((Player)value).isDeadOrDying() && ((Player) value).getName().getString().equalsIgnoreCase(wanted)) { target = (Player) value; break; }
        if (target == null) { stopPit("Waiting for " + wanted); return; }
        double dx = target.getX() - mc.player.getX(), dz = target.getZ() - mc.player.getZ();
        if (dx * dx + dz * dz <= pitDistance.getDouble()*pitDistance.getDouble() && Math.abs(target.getY()-mc.player.getY())<1.25) {
            stopPit("Following " + target.getName().getString() + " - in range"); return;
        }
        boolean jump = false;
        if (pitPathfinding.isEnabled()) {
            BlockPos goal = BlockPos.containing(target.getX(),target.getY(),target.getZ());
            BlockPos feet = BlockPos.containing(mc.player.getX(),mc.player.getY(),mc.player.getZ());
            WorldWalkTerrain terrain = new WorldWalkTerrain(mc.level,mc.player);
            double travelled = Math.pow(mc.player.getX()-lastX,2)+Math.pow(mc.player.getZ()-lastZ,2);
            stuckTicks = forcedForward && travelled < .0025 ? stuckTicks+1 : 0;
            lastX=mc.player.getX();lastZ=mc.player.getZ();
            boolean recover=stuckTicks>=15;
            if (!goal.equals(pathGoal) || ++pathAge>=10 || recover
                    || pathIndex<pitPath.size() && !terrain.canStand(pitPath.get(pathIndex))) {
                pitPath=WalkPathfinder.find(terrain,feet,goal,32,4096);
                if(recover && !pitPath.isEmpty() && terrain.canStand(feet)) {
                    // Recenter before the next turn if an off-center player
                    // clipped a corner of an otherwise valid block-grid path.
                    pitPath=new java.util.ArrayList<BlockPos>(pitPath);
                    pitPath.add(0,feet);
                }
                pathGoal=goal;pathIndex=0;pathAge=0;
                if(recover)stuckTicks=0;
            }
            while (pathIndex<pitPath.size()) {
                BlockPos point=pitPath.get(pathIndex);
                dx=point.getX()+.5-mc.player.getX();dz=point.getZ()+.5-mc.player.getZ();
                if (dx*dx+dz*dz>.12 || Math.abs(point.getY()-mc.player.getY())>.6) break;
                pathIndex++;
            }
            if (pathIndex>=pitPath.size()) {
                releaseMovement();pitStatus="Waiting for a path to " + target.getName().getString();return;
            }
            BlockPos next=pitPath.get(pathIndex);
            dx=next.getX()+.5-mc.player.getX();dz=next.getZ()+.5-mc.player.getZ();
            jump=terrain.standingY(next)>mc.player.getY()+.4;
        } else resetPath();
        pitStatus="Following " + target.getName().getString();
        steer((float)(Math.toDegrees(Math.atan2(dz,dx))-90), pitSprint.isEnabled(), jump, "PitBot");
    }

    private void stopPit(String status) { pitStatus=status;resetPath();releaseMovement(); }
    private void resetPath() { pitPath=Collections.emptyList();pathGoal=null;pathIndex=pathAge=stuckTicks=0; }

    private void steer(float yaw,boolean sprint,boolean jump,String owner) {
        String other=owner.equals("PitBot")?"HypixelBlockParty":"PitBot";
        MoveFix.clearForcedMovement(other);MoveFix.release(other);
        if(VibeFabric.MODULES.moveFix.active()){
            if(!MoveFix.request(mc.player,owner,40,yaw,mc.player.getXRot()))return;
        }else mc.player.setYRot(yaw);
        MoveFix.setForcedMovement(owner,1,0,jump&&mc.player.onGround());
        forcedForward=true;
        boolean canSprint=sprint&&mc.player.getFoodData().getFoodLevel()>6&&!mc.player.isShiftKeyDown()
                &&!mc.player.isUsingItem()&&!mc.player.horizontalCollision;
        if(canSprint||forcedSprint)mc.player.setSprinting(canSprint);
        forcedSprint=canSprint;
    }
    private BlockPos nearestPartyBlock() {
        BlockPos best = null; double bestDistance = Double.MAX_VALUE;
        int range = blockPartyRange.getInt(), y = (int) Math.floor(mc.player.getY() - .5D);
        for (int x = -range; x <= range; x++) for (int z = -range; z <= range; z++) {
            BlockPos pos = BlockPos.containing(mc.player.getX() + x, y, mc.player.getZ() + z);
            if (!isCorrectPartyBlock(pos)) continue;
            double dx = pos.getX() + .5D - mc.player.getX(), dz = pos.getZ() + .5D - mc.player.getZ(), distance = dx * dx + dz * dz;
            if (distance < bestDistance) { best = pos; bestDistance = distance; }
        }
        return best;
    }
    private boolean isCorrectPartyBlock(BlockPos pos) {
        String[] colors={"white","orange","magenta","light_blue","yellow","lime","pink","gray","light_gray","cyan","purple","blue","brown","green","red","black"};
        return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).getPath().equals(colors[blockPartyColor]+"_wool");
    }
    private boolean isMurderWeapon(ItemStack stack) {
        return MurderWeapons.matches(weaponNames(), stack);
    }
    private Set<String> weaponNames() {
        String value = getMurderWeapons().getValue();
        if (!value.equals(cachedWeaponValue)) { cachedWeaponValue = value; cachedWeapons = MurderWeapons.parse(value); }
        return cachedWeapons;
    }
    private String itemKey(ItemStack stack){return MurderWeapons.itemId(stack);}
    private String vanillaItemName(ItemStack stack) { String key = itemKey(stack).replace('_', ' '); StringBuilder result = new StringBuilder(); for (String word : key.split(" ")) if (!word.isEmpty()) result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' '); return result.toString().trim(); }
    private boolean onHypixel(){return mc.getCurrentServer()!=null&&mc.getCurrentServer().ip.toLowerCase(Locale.ROOT).contains("hypixel.net");}
    private void resetRound() { goldRoute=List.of();goldTarget=null;murderers.clear(); bowUsers.clear(); announced.clear(); murderRoundActive = localMurderer = localSpectator = false; blockPartyColor = -1; blockPartyTarget = null; }
    private void restoreFps(){
        if(oldFps>=0){mc.options.framerateLimit().set(oldFps);mc.options.pauseOnLostFocus=oldPauseOnLostFocus;oldFps=-1;}
    }
    private void releaseMovement(){
        if(forcedSprint&&mc.player!=null)mc.player.setSprinting(false);
        forcedSprint=forcedForward=false;
        for(String owner:List.of("PitBot","HypixelBlockParty")){MoveFix.release(owner);MoveFix.clearForcedMovement(owner);}
    }

    public HotbarSwitches.Lease beginAttack(Player target) {
        if(!isMurderMysteryActive()||isSpectating()||!silentMurderer.isEnabled()||target==mc.player||target.level()!=mc.level||!target.isAlive())return null;
        int best=-1,priority=0;
        for(int i=0;i<9;i++){
            var stack=mc.player.getInventory().getItem(i);
            if(stack.isEmpty())continue;
            String name=plain(stack.getHoverName().getString());
            int rank=itemKey(stack).endsWith("_sword")?3:!isMurderWeapon(stack)?0:
                name.contains("knife")||name.contains("sword")||name.contains("weapon")?2:1;
            if(rank>priority){priority=rank;best=i;}
        }
        return best<0?null:HotbarSwitches.acquire(mc,switching,best);
    }
}
