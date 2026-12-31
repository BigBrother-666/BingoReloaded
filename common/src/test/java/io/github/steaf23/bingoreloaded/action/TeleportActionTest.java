package io.github.steaf23.bingoreloaded.action;

import io.github.steaf23.bingoreloaded.lib.action.ActionResult;
import io.github.steaf23.bingoreloaded.lib.action.ActionTree;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.SafeDestinations;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.VirtualBingoPlayer;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TeleportActionTest {
	private final BingoTeam red = new BingoTeam("red", NamedTextColor.RED, Component.empty(), Component.empty());
	private final BingoTeam blue = new BingoTeam("blue", NamedTextColor.BLUE, Component.empty(), Component.empty());
	private final Set<BingoParticipant> participants = new HashSet<>();
	private final List<PlayerHandle> online = new ArrayList<>();
	private final List<WorldPosition> teleports = new ArrayList<>();
	private final PlayerHandle alice = player("Alice", red, PlayerGamemode.SURVIVAL);
	private final PlayerHandle bob = player("Bob", red, PlayerGamemode.SURVIVAL);
	private final PlayerHandle carol = player("Carol", blue, PlayerGamemode.SURVIVAL);
	private final PlayerHandle viewer = player("Viewer", null, PlayerGamemode.SPECTATOR);
	private SafeDestinations safety;
	private final ActionTree bingo = new ActionTree("bingo", List.of()).addSubAction(
			new TeleportAction(() -> safety, player -> TeleportAction.targets(player, online, participants)));

	@Test
	void resolvesTeammatesNearTheirCurrentHeightButSpectatorsStillTeleportDirectly() {
		var safe = bob.position().clone().setY(-40).moveXBlocks(1);
		var results = new ArrayList<>(List.of(safe));
		safety = (SafeDestinations) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{SafeDestinations.class}, (proxy, method, args) -> {
					assertEquals("nearby", method.getName());
					assertSame(bob.position(), args[0]);
					return results.isEmpty() ? null : results.removeFirst();
				});
		assertEquals(ActionResult.SUCCESS, bingo.execute(alice, "tp", "Bob"));
		assertEquals(ActionResult.ERROR_REPORTED, bingo.execute(alice, "tp", "Bob"));
		assertEquals(ActionResult.ERROR_REPORTED, bingo.execute(alice, "tp", "Carol"));
		assertEquals(ActionResult.SUCCESS, bingo.execute(viewer, "tp", "Carol"));
		assertEquals(List.of(safe, carol.position()), teleports);
	}

	@Test
	void completionUsesCurrentSenderAndOnlyTheFirstArgument() {
		player("Watcher", null, PlayerGamemode.SPECTATOR);
		player("Bystander", null, PlayerGamemode.SURVIVAL);
		assertEquals(List.of("tp"), bingo.tabComplete(alice, ""));
		assertEquals(List.of("Alice", "Bob", "Carol", "Watcher"), bingo.tabComplete(viewer, "tp", ""));
		assertEquals(List.of("Bob"), bingo.tabComplete(alice, "tp", "bO"));
		assertEquals(List.of(), bingo.tabComplete(alice, "tp", "ob"));
		assertEquals(List.of(), bingo.tabComplete(carol, "tp", ""));
		assertEquals(List.of(), bingo.tabComplete(alice, "tp", "Bob", ""));
		assertEquals("/bingo tp <playername>", bingo.usage("tp"));
		assertEquals(ActionResult.INCORRECT_USE, bingo.execute(alice, "tp"));
		assertEquals(ActionResult.INCORRECT_USE, bingo.execute(alice, "tp", "Bob", "extra"));
	}

	@Test
	void requiresAnExactNameAndRechecksPresenceAfterCompletion() {
		assertEquals(ActionResult.SUCCESS, bingo.execute(alice, "tp", "bOB"));
		assertEquals(List.of("Bob"), bingo.tabComplete(alice, "tp", ""));
		online.remove(bob);
		assertEquals(List.of(), bingo.tabComplete(alice, "tp", ""));
		for (String name : List.of("Bob", "Carol", "Alice", "Viewer")) {
			assertEquals(ActionResult.ERROR_REPORTED, bingo.execute(alice, "tp", name));
		}
		assertEquals(ActionResult.ERROR_REPORTED, bingo.execute(viewer, "tp", "Car"));
		assertEquals(List.of(bob.position()), teleports);
	}

	@Test
	void spectatorModeTakesPrecedenceOverTeamMembership() {
		PlayerHandle other = player("Other", null, PlayerGamemode.SPECTATOR);
		assertEquals(List.of("Bob"), bingo.tabComplete(alice, "tp", ""));
		bob.setGamemode(PlayerGamemode.SPECTATOR);
		assertEquals(ActionResult.ERROR_REPORTED, bingo.execute(alice, "tp", "Bob"));
		assertEquals(List.of(), bingo.tabComplete(alice, "tp", ""));
		red.outOfTheGame = true;
		assertEquals(ActionResult.SUCCESS, bingo.execute(bob, "tp", "Carol"));
		assertEquals(ActionResult.SUCCESS, bingo.execute(bob, "tp", "Other"));
		assertEquals(List.of(carol.position(), other.position()), teleports);
	}

	private PlayerHandle player(String name, BingoTeam team, PlayerGamemode initialMode) {
		UUID id = UUID.randomUUID();
		if (team != null) {
			var member = new VirtualBingoPlayer(id, name, null);
			team.addMember(member);
			participants.add(member);
		}
		WorldHandle world = (WorldHandle) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{WorldHandle.class}, (proxy, method, args) -> { throw new AssertionError(method); });
		var position = new WorldPosition(world, online.size(), 64, 0);
		var mode = new PlayerGamemode[]{initialMode};
		PlayerHandle handle = (PlayerHandle) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{PlayerHandle.class}, (proxy, method, args) -> switch (method.getName()) {
					case "uniqueId" -> id;
					case "playerName" -> name;
					case "gamemode" -> mode[0];
					case "setGamemode" -> mode[0] = (PlayerGamemode) args[0];
					case "position" -> position;
					case "teleportBlocking" -> teleports.add((WorldPosition) args[0]);
					case "forEachAudience" -> null;
					case "equals" -> proxy == args[0];
					default -> throw new AssertionError(method);
				});
		online.add(handle);
		return handle;
	}
}
