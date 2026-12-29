package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Adds the player under the crosshair to the friends, or removes them again. */
public final class MidClickFriends {
    private final Option wheel = Option.toggle("Mouse Wheel", true);
    private final Option walls = Option.toggle("Through Walls", false);
    private final Option key = Option.action("Friend Key", InputConstants.UNKNOWN.getValue(), this::keyPressed);
    public final Module module = Modules.toggle("MCF", "Client",
            "Middle click a player at any distance to add or remove a friend", false, wheel, key, walls);
    private long lastClick;

    /** A press of the mouse wheel. True when it was aimed at a player, so that no block is picked. */
    public boolean wheelPressed(InputConstants.Key pressed) {
        if (!module.active() || !wheel.on() || !pressed.equals(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_MIDDLE)))
            return false;
        return change();
    }

    private void keyPressed() { if (module.active()) change(); }

    private boolean change() {
        var client = Minecraft.getInstance();
        Player target = target(client);
        if (target == null) return false;
        long now = System.nanoTime();
        // The extra key may sit on the mouse wheel too.
        if (now - lastClick < 120_000_000L) return true;
        lastClick = now;
        String name = target.getGameProfile().name(), shown = VibeFabric.MODULES.nameProtect.displayName(client, name);
        var friend = VibeFabric.FRIENDS.find(name);
        String title, detail;
        try {
            if (friend == null) {
                VibeFabric.FRIENDS.add(name, "");
                title = "Friend added";
                detail = shown + " is now your friend";
            } else {
                VibeFabric.FRIENDS.remove(friend);
                title = "Friend removed";
                detail = shown + " is no longer your friend";
            }
        } catch (IOException | IllegalArgumentException error) {
            title = "Friends";
            detail = error instanceof IOException ? "Could not save your friends" : shown + " is not a player";
        }
        VibeFabric.HUD.notice("mcf", title, detail);
        return true;
    }

    private Player target(Minecraft client) {
        if (client.level == null || client.player == null) return null;
        var camera = client.gameRenderer.mainCamera();
        Vec3 eye = camera.position(), look = new Vec3(camera.forwardVector());
        Player best = find(client.level.players().stream().filter(player -> player != client.player && !player.isSpectator()).toList(), eye, look);
        if (best == null || walls.on()) return best;
        Vec3 end = best.getBoundingBox().getCenter();
        for (Vec3 point : List.of(end, best.getEyePosition(), eye.add(look.scale(eye.distanceTo(end)))))
            if (client.level.clip(new ClipContext(eye, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player)).getType()
                    == HitResult.Type.MISS) return best;
        return null;
    }

    /** The first player on the line of sight. Far away the box grows a little, as nobody can aim at a few pixels. */
    static Player find(List<? extends Player> players, Vec3 eye, Vec3 look) {
        Player best = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (Player player : players) {
            double distance = eye.distanceTo(player.getBoundingBox().getCenter());
            var box = player.getBoundingBox().inflate(.1 + distance * .008);
            var hit = box.clip(eye, eye.add(look.scale(distance + 4)));
            if (hit.isEmpty() && !box.contains(eye) || distance >= nearest) continue;
            nearest = distance;
            best = player;
        }
        return best;
    }
}
