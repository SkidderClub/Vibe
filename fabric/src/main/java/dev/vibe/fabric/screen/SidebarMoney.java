package dev.vibe.fabric.screen;

import dev.vibe.auction.Money;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;

/** The balance that a server shows in its scoreboard. */
public final class SidebarMoney {
    private SidebarMoney() { }

    static Objective objective(Minecraft client) {
        if (client.level == null || client.player == null) return null;
        var board = client.level.getScoreboard();
        var team = board.getPlayersTeam(client.player.getScoreboardName());
        var slot = team == null ? null : team.getColor().map(TeamColor::displaySlot).orElse(null);
        var objective = slot == null ? null : board.getDisplayObjective(slot);
        return objective == null ? board.getDisplayObjective(DisplaySlot.SIDEBAR) : objective;
    }

    /** Null when the scoreboard has no balance. A line with nothing but "$ 2.1K" wins over a named one. */
    public static Money read(Minecraft client) {
        var objective = objective(client);
        if (objective == null) return null;
        var board = objective.getScoreboard();
        Money named = null;
        for (var row : board.listPlayerScores(objective)) {
            if (row.isHidden()) continue;
            String line = PlayerTeam.formatNameForTeam(board.getPlayersTeam(row.owner()), row.ownerName()).getString();
            Money money = Money.balance(line);
            if (money != null) return money;
            if (named == null) named = Money.namedBalance(line);
        }
        return named;
    }
}
