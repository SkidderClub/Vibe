package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.game.meme.BoardGameMatch;
import dev.vibe.game.meme.ChessGameState;
import dev.vibe.game.meme.ConnectFourState;
import dev.vibe.game.meme.GameType;
import dev.vibe.game.meme.MemeGamePreferences;
import dev.vibe.game.meme.MemeGameState;
import dev.vibe.game.meme.TicTacToeState;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

public final class BoardGames {
    public final Module chess = action("Chess", "Play a complete chess match through Minecraft chat");
    public final Module ticTacToe = action("Tic Tac Toe", "Challenge a player or robot through Minecraft chat");
    public final Module fourWins = action("4 Wins", "Challenge a player or robot in a four-in-a-row match");
    private final Random random = new Random();
    private List<BoardGameMatch> matches = List.of();

    public void load(Path directory) {
        var preferences = MemeGamePreferences.get(directory.resolve("game-table.properties").toFile());
        matches = List.of(match(GameType.CHESS, new ChessGameState(), preferences),
                match(GameType.TIC_TAC_TOE, new TicTacToeState(), preferences),
                match(GameType.CONNECT_FOUR, new ConnectFourState(), preferences));
    }

    private static Module action(String name, String description) {
        return new Module(name, "Meme", description, null, List.of());
    }

    private BoardGameMatch match(GameType type, MemeGameState game, MemeGamePreferences preferences) {
        return new BoardGameMatch(type, game, preferences, () -> {
            var client = Minecraft.getInstance();
            return client.player == null ? null : client.player.getGameProfile().name();
        }, message -> {
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null) connection.sendChat(message);
        }, this::cue, this::sparkle);
    }

    public BoardGameMatch forModule(Module module) {
        if (module == chess) return matches.get(0);
        if (module == ticTacToe) return matches.get(1);
        return module == fourWins ? matches.get(2) : null;
    }

    public List<Module> launchers() { return List.of(chess, ticTacToe, fourWins); }
    public void tick() { matches.forEach(BoardGameMatch::tick); }
    public void receive(String line) { matches.forEach(game -> game.receiveChat(line)); }
    public void receive(String message, String sender) { matches.forEach(game -> game.receiveChat(message, sender)); }
    public void disconnect() { matches.forEach(BoardGameMatch::disconnected); }

    private void cue(boolean win) {
        var client = Minecraft.getInstance();
        if (client.player == null) return;
        client.player.playSound(SoundEvents.PLAYER_LEVELUP, win ? .8F : .45F, win ? 1.15F : 1F);
        if (win) client.player.playSound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, .6F, 1F);
    }

    private void sparkle() {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.level == null) return;
        for (int i = 0; i < 4; i++) {
            double x = player.getX() + (random.nextDouble() - .5) * 3;
            double y = player.getY() + .5 + random.nextDouble() * 2;
            double z = player.getZ() + (random.nextDouble() - .5) * 3;
            client.level.addParticle(ParticleTypes.FIREWORK, x, y, z,
                    (random.nextDouble() - .5) * .09, random.nextDouble() * .12, (random.nextDouble() - .5) * .09);
        }
    }
}
