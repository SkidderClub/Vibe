package dev.vibe.module.impl.meme;

import dev.vibe.game.meme.BoardGameMatch;
import dev.vibe.game.meme.GameType;
import dev.vibe.game.meme.MemeGameState;
import dev.vibe.game.meme.MemeGamePreferences;
import dev.vibe.module.Category;
import dev.vibe.module.Module;
import dev.vibe.ui.game.MemeGameGui;
import java.io.File;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumParticleTypes;
import org.lwjgl.input.Keyboard;

/** Adapts the shared board games to the Legacy client. */
public abstract class MemeGameModule extends Module {
    private final Minecraft minecraft = Minecraft.getMinecraft();
    private final Random random = new Random();
    private final BoardGameMatch match;

    protected MemeGameModule(String name, String description, GameType type, MemeGameState game) {
        super(name, description, Category.MEME, Keyboard.KEY_NONE);
        match = new BoardGameMatch(type, game,
                MemeGamePreferences.get(new File(minecraft.mcDataDir, "vibe/game-table.properties")),
                () -> minecraft.thePlayer == null ? null : minecraft.thePlayer.getName(),
                text -> minecraft.thePlayer.sendChatMessage(text), this::cue, this::sparkle);
    }

    @Override protected void onEnable() {
        if (isConfigLoading()) { setEnabled(false); return; }
        minecraft.displayGuiScreen(new MemeGameGui(this));
    }

    public final BoardGameMatch getMatch() { return match; }
    public final GameType getType() { return match.getType(); }
    public final MemeGameState getGame() { return match.getGame(); }
    public final MemeGamePreferences getPreferences() { return match.getPreferences(); }
    public final String getOpponent() { return match.getOpponent(); }
    public final String getPendingOpponent() { return match.getPendingOpponent(); }
    public final String getNotice() { return match.getNotice(); }
    public final boolean isRobotGame() { return match.isRobotGame(); }
    public final boolean hasActiveGame() { return match.hasActiveGame(); }
    public final boolean isWaitingForAcceptance() { return match.isWaitingForAcceptance(); }
    public final boolean isMyTurn() { return match.isMyTurn(); }
    public final int getLocalSide() { return match.getLocalSide(); }
    public final boolean canRequestMove() { return match.canRequestMove(); }
    public final boolean requestMove() { return match.requestMove(); }
    public final boolean request(String player) { return match.request(player); }
    public final boolean accept() { return match.accept(); }
    public final void startRobot(boolean playerStarts) { match.startRobot(playerStarts); }
    public final boolean play(String move) { return match.play(move); }
    public final void cancel() { match.cancel(); }
    public final void tick() { match.tick(); }
    public final void receiveChat(String raw) { match.receiveChat(raw); }

    private void cue(boolean win) {
        if (minecraft.thePlayer == null) return;
        minecraft.thePlayer.playSound("random.levelup", win ? .8F : .45F, win ? 1.15F : 1F);
        if (win) minecraft.thePlayer.playSound("fireworks.largeBlast", .6F, 1F);
    }

    private void sparkle() {
        if (minecraft.theWorld == null || minecraft.thePlayer == null) return;
        for (int index = 0; index < 4; index++) {
            double x = minecraft.thePlayer.posX + (random.nextDouble() - 0.5D) * 3.0D;
            double y = minecraft.thePlayer.posY + 0.5D + random.nextDouble() * 2.0D;
            double z = minecraft.thePlayer.posZ + (random.nextDouble() - 0.5D) * 3.0D;
            minecraft.theWorld.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, x, y, z,
                    (random.nextDouble() - 0.5D) * 0.09D, random.nextDouble() * 0.12D, (random.nextDouble() - 0.5D) * 0.09D);
        }
    }

}
