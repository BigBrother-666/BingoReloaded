package io.github.steaf23.bingoreloaded.action;

import io.github.steaf23.bingoreloaded.BingoReloaded;
import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.gameloop.BingoSession;
import io.github.steaf23.bingoreloaded.gameloop.phase.BingoGame;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandlePaper;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

public record CommandRestrictionListener(BingoReloaded bingo) implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        var config = bingo.config();
        if (!config.getOptionValue(BingoOptions.COMMAND_RESTRICTIONS)
                || event.getPlayer().hasPermission("bingo.commandrestriction.bypass")
                || !config.getOptionValue(BingoOptions.BLOCKED_COMMANDS).matches(event.getMessage())) {
            return;
        }

        var player = new PlayerHandlePaper(event.getPlayer());
        BingoSession session = bingo.getGameManager().getSessionFromWorld(player.world());
        if (session == null || !(session.getPhase() instanceof BingoGame game) || !game.hasStarted()) {
            return;
        }

        if (player.gamemode() == PlayerGamemode.SPECTATOR) {
            if (!config.getOptionValue(BingoOptions.RESTRICT_SPECTATORS)) return;
        } else if (session.teamManager.getPlayerAsParticipant(player) == null) {
            return;
        }

        event.setCancelled(true);
        BingoMessage.COMMAND_BLOCKED.sendToAudience(player, NamedTextColor.RED);
    }
}
