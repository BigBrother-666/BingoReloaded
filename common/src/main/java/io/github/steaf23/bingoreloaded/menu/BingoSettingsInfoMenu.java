package io.github.steaf23.bingoreloaded.menu;

import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.gameloop.vote.LobbyVotes;
import io.github.steaf23.bingoreloaded.gameloop.vote.VoteTicket;
import io.github.steaf23.bingoreloaded.lib.menu.InfoMenu;
import io.github.steaf23.bingoreloaded.player.EffectOptionFlags;
import io.github.steaf23.bingoreloaded.settings.BingoSettings;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemodes;
import io.github.steaf23.bingoreloaded.settings.gamemode.GamemodeFeature;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.jetbrains.annotations.NotNull;

/**
 * Manager of multiple player HUDs, to show similar contents, but allows for per-player options as well
 */
public class BingoSettingsInfoMenu extends InfoMenu
{
    public BingoSettingsInfoMenu() {
        setStatus(Component.empty());
    }

    public void setStatus(@NotNull Component status) {
        addField("status", status.color(NamedTextColor.RED));
    }

    private static Component withVotes(Component value, int count) {
        if (count == 0) return value;
        Component suffix = (count == 1 ? BingoMessage.SIDEBAR_VOTE : BingoMessage.SIDEBAR_VOTES)
                .asPhrase(Component.text(count)).color(NamedTextColor.GOLD);
        return Component.empty().append(value).appendSpace().append(suffix);
    }

    public void updateSettings(@NotNull BingoSettings settings, BingoConfigurationData config, LobbyVotes.Preview preview) {
        addField("gamemode", withVotes(settings.mode().asComponent(), preview.count(VoteTicket.CATEGORY_GAMEMODE)));
        addField("card_size", withVotes(settings.size().asComponent(), preview.count(VoteTicket.CATEGORY_CARDSIZE)));
        addField("kit", withVotes(settings.kit().getDisplayName(), preview.count(VoteTicket.CATEGORY_KIT)));
        addField("card", withVotes(VoteTicket.CATEGORY_CARD.getValueComponent(settings.cardName()), preview.count(VoteTicket.CATEGORY_CARD)));
        int lineVotes = settings.mode() == BingoGamemodes.BINGO ? preview.count(VoteTicket.CATEGORY_BINGO_LINES) : 0;
        Component goal = withVotes(settings.mode().winScoreText(settings), lineVotes);
        addField("win_goal", goal);
        addField("goal", goal);
		addField("team_size", config.getOptionValue(BingoOptions.SINGLE_PLAYER_TEAMS) ? Component.text("1").color(NamedTextColor.AQUA) : Component.text(Integer.toString(settings.maxTeamSize())));

		if (settings.mode().featureSet().contains(GamemodeFeature.BLITZ_TIMER)) {
			addField("duration", Component.text(settings.blitzStartDuration() * 10).append(Component.text(" (+" + (settings.blitzBonusDuration() * 10) + ")").color(NamedTextColor.GREEN)));
		}
		else if (settings.useCountdown()) {
			addField("duration", Component.text(Integer.toString(settings.countdownDuration())));
		}
		else {
			addField("duration", Component.text("∞").color(NamedTextColor.AQUA));
		}

		addField("effects", EffectOptionFlags.effectsToText(settings.effects()));
		addField("seed", Component.text(settings.seed()));
		addField("expire_hotswap", settings.expireHotswapTasks() ? Component.text("✔").color(NamedTextColor.GREEN) : Component.text("✕").color(NamedTextColor.RED));
		addField("separate_cards", settings.differentCardPerTeam() ? Component.text("✔").color(NamedTextColor.GREEN) : Component.text("✕").color(NamedTextColor.RED));
    }
}
