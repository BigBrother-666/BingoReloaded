package io.github.steaf23.bingoreloaded.action;

import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.lib.action.ActionResult;
import io.github.steaf23.bingoreloaded.lib.action.ActionTree;
import io.github.steaf23.bingoreloaded.lib.api.ActionUser;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.SafeDestinations;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

final class TeleportAction extends ActionTree {
	private final Function<PlayerHandle, List<PlayerHandle>> resolveTargets;

	TeleportAction(Supplier<SafeDestinations> safety, Function<PlayerHandle, List<PlayerHandle>> resolveTargets) {
		super("tp", List.of());
		this.resolveTargets = resolveTargets;
		addUsage("<playername>");
		setAction(args -> {
			if (args.length != 1) {
				return ActionResult.INCORRECT_USE;
			}
			if (!(getLastUser() instanceof PlayerHandle player)) {
				return ActionResult.NO_PERMISSION;
			}

			var target = resolveTargets.apply(player).stream()
					.filter(p -> p.playerName().equalsIgnoreCase(args[0]))
					.findFirst();
			if (target.isEmpty()) {
				BingoMessage.TP_UNAVAILABLE.sendToAudience(player, NamedTextColor.RED);
				return ActionResult.ERROR_REPORTED;
			}
			WorldPosition destination = target.get().position();
			SafeDestinations finder = safety.get();
			if (finder != null && player.gamemode() != PlayerGamemode.SPECTATOR) {
				destination = finder.nearby(destination);
				if (destination == null) {
					BingoMessage.UNSAFE_DESTINATION.sendToAudience(player, NamedTextColor.RED);
					return ActionResult.ERROR_REPORTED;
				}
			}
			if (!player.teleportBlocking(destination)) {
				BingoMessage.TP_UNAVAILABLE.sendToAudience(player, NamedTextColor.RED);
				return ActionResult.ERROR_REPORTED;
			}
			return ActionResult.SUCCESS;
		});
	}

	@Override
	public List<String> tabComplete(ActionUser user, String... arguments) {
		if (!(user instanceof PlayerHandle player) || arguments.length != 1) {
			return List.of();
		}
		String prefix = arguments[0];
		return resolveTargets.apply(player).stream()
				.map(PlayerHandle::playerName)
				.filter(name -> name.regionMatches(true, 0, prefix, 0, prefix.length()))
				.distinct()
				.sorted(String.CASE_INSENSITIVE_ORDER)
				.toList();
	}

	static List<PlayerHandle> targets(PlayerHandle player, Collection<PlayerHandle> online, Set<BingoParticipant> participants) {
		boolean spectator = player.gamemode() == PlayerGamemode.SPECTATOR;
		if (!spectator) {
			BingoTeam team = participants.stream()
					.filter(p -> p.getId().equals(player.uniqueId()))
					.map(BingoParticipant::getTeam)
					.filter(t -> t != null && !t.outOfTheGame)
					.findFirst().orElse(null);
			if (team == null) {
				return List.of();
			}
			participants = team.getMembers();
		}

		Set<UUID> members = participants.stream().map(BingoParticipant::getId).collect(Collectors.toSet());
		return online.stream()
				.filter(p -> !p.uniqueId().equals(player.uniqueId()))
				.filter(p -> p.gamemode() == PlayerGamemode.SPECTATOR ? spectator : members.contains(p.uniqueId()))
				.toList();
	}
}
