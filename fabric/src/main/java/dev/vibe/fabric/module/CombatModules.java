package dev.vibe.fabric.module;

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
    public final AIAuraModules aiAura = new AIAuraModules();
    public final ProjectileCombatModules projectiles = new ProjectileCombatModules();
    public final AutoBuffAndPicken buffAndPicken = new AutoBuffAndPicken();
    public final CombatNetworkModules network = new CombatNetworkModules();

    public CombatModules() {
        killAura.module.enabled().onChange(v -> {
            if ("On".equals(v)) {
                aiAura.aiAura.enabled().set("Off");
                aiAura.aiAuraV2.enabled().set("Off");
            }
        });
        aiAura.aiAura.enabled().onChange(v -> {
            if ("On".equals(v)) {
                killAura.module.enabled().set("Off");
                aiAura.aiAuraV2.enabled().set("Off");
            }
        });
        aiAura.aiAuraV2.enabled().onChange(v -> {
            if ("On".equals(v)) {
                killAura.module.enabled().set("Off");
                aiAura.aiAura.enabled().set("Off");
            }
        });
    }

    public boolean killauraActive() {
        return killAura.module.active() || aiAura.active();
    }

    boolean auraHasTarget() {
        return killAura.module.active() && killAura.target() != null
                || aiAura.active() && aiAura.target() != null;
    }

    public LivingEntity currentTarget() {
        if (killAura.module.active() && killAura.target() != null) return killAura.target();
        if (aiAura.active() && aiAura.target() != null) return aiAura.target();
        if (aimAssist.module.active() && aimAssist.target() != null) return aimAssist.target();
        return null;
    }

    public void tick(Minecraft client) {
        reachAndVelocity.tick(client);
        critAndReset.tick(client);
        projectiles.tick(client);
        buffAndPicken.tick(client);
        aiAura.tick(client);
        aimAssist.tick(client);
        network.tick(client);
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
        network.onAttack(target);
        buffAndPicken.finishPicken();
    }

    public void render(Minecraft client) {
        projectiles.render();
        network.render(client);
        surroundBreaker.render();
        holeEsp.render(client);
    }
}
