package dev.vibe.fabric.module;

import dev.vibe.fabric.extension.AuraProvider;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Container for all Fabric 26.4 Combat modules. */
public final class CombatModules {
    public final ReachAndVelocity reachAndVelocity = new ReachAndVelocity();
    public final CriticalsAndReset critAndReset = new CriticalsAndReset();
    public final ShieldBreaker shieldBreaker = new ShieldBreaker();
    public final LeftClickerModule leftClicker = new LeftClickerModule();
    public final AimAssistModule aimAssist = new AimAssistModule();
    public final KillAuraModule killAura = new KillAuraModule();
    public final AutoTotemModule autoTotem = new AutoTotemModule();
    public final PearlBindModule pearlBind = new PearlBindModule();
    public final CrystalAuraModule crystalAura = new CrystalAuraModule();
    public final AnchorAuraModule anchorAura = new AnchorAuraModule();
    public final SurroundModule surround = new SurroundModule();
    public final SurroundBreakerModule surroundBreaker = new SurroundBreakerModule();
    public final HoleEspModule holeEsp = new HoleEspModule();
    public final ProjectileCombatModules projectiles = new ProjectileCombatModules();
    public final AutoBuffAndPicken buffAndPicken = new AutoBuffAndPicken();
    public final CombatNetworkModules network = new CombatNetworkModules();
    public final BacktrackModule backtrack = new BacktrackModule();

    /** Auras of extensions. They run instead of KillAura. */
    public final List<AuraProvider> auras = new CopyOnWriteArrayList<>();

    /** Keep only one aura running. The one that was switched on last wins. */
    private boolean auraActive;
    public void oneAura() {
        boolean other = auraActive();
        if (killAura.module.active() && other) {
            if (auraActive) auras.forEach(AuraProvider::disable);
            else killAura.module.enabled().set("Off");
        }
        auraActive = auraActive();
    }

    public boolean auraActive() {
        for (var aura : auras) if (aura.active()) return true;
        return false;
    }

    private LivingEntity auraTarget() {
        for (var aura : auras) if (aura.active() && aura.target() != null) return aura.target();
        return null;
    }

    public boolean killauraActive() {
        return killAura.module.active() || auraActive();
    }

    boolean auraHasTarget() {
        return killAura.module.active() && killAura.target() != null
                || auraTarget() != null;
    }

    public LivingEntity currentTarget() {
        if (killAura.module.active() && killAura.target() != null) return killAura.target();
        var target = auraTarget();
        if (target != null) return target;
        if (aimAssist.module.active() && aimAssist.target() != null) return aimAssist.target();
        return null;
    }

    public void tick(Minecraft client) {
        oneAura();
        reachAndVelocity.tick(client);
        critAndReset.tick(client);
        projectiles.tick(client);
        buffAndPicken.tick(client);
        aimAssist.tick(client);
        network.tick(client);
        backtrack.tick(client);
        holeEsp.tick(client);
    }

    public void input(LocalPlayer player) {
        reachAndVelocity.input(player);
        critAndReset.input(player);
        projectiles.input(player);
    }

    public void beforeAttack(Minecraft client, Entity target) {
        buffAndPicken.beforeAttack(client, target);
    }

    public void onAttack(Minecraft client, Entity target) {
        critAndReset.onAttack(client, target);
        backtrack.onAttack(client, target);
        dev.vibe.fabric.VibeFabric.MODULES.girlfriend.onAttack(client, target);
        buffAndPicken.finishPicken();
    }

    public void render(Minecraft client) {
        projectiles.render();
        surroundBreaker.render();
        holeEsp.render(client);
    }
}
