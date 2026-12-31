package io.github.steaf23.bingoreloaded.gameloop;

import io.github.steaf23.bingoreloaded.api.BingoEventListener;
import io.github.steaf23.bingoreloaded.data.BingoLobbyData;
import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.PlayerSerializationData;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.data.helper.SerializablePlayer;
import io.github.steaf23.bingoreloaded.data.record.LeaderboardData;
import io.github.steaf23.bingoreloaded.data.world.WorldData;
import io.github.steaf23.bingoreloaded.data.world.WorldGroup;
import io.github.steaf23.bingoreloaded.data.world.WorldResetter;
import io.github.steaf23.bingoreloaded.gameloop.phase.BingoGame;
import io.github.steaf23.bingoreloaded.gameloop.phase.PregameLobby;
import io.github.steaf23.bingoreloaded.lib.api.BingoReloadedRuntime;
import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.event.EventResult;
import io.github.steaf23.bingoreloaded.lib.event.EventResults;
import io.github.steaf23.bingoreloaded.lib.util.ConsoleMessenger;
import io.github.steaf23.bingoreloaded.lib.util.DebugLogger;
import io.github.steaf23.bingoreloaded.matchlog.MatchLogService;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.BingoPlayer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.intellij.lang.annotations.Subst;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class GameManager {

	protected final Map<String, BingoSession> sessions;

	private final BingoReloadedRuntime runtime;
	private final BingoConfigurationData config;

	private final PlayerSerializationData playerData;
	private final BingoEventListener eventListener;
	private final WorldData worldData;
	private final BingoLobbyData lobbyData;
	private final LeaderboardData leaderboard;
	private final MatchLogService matchLogs;

	private final Set<UUID> teleportingPlayers;
	private final @Nullable WorldResetter worldResetter;
	private final ResetPlayerReturn playerReturn;

	public GameManager(@NotNull BingoReloadedRuntime runtime, BingoConfigurationData config) {
		this.runtime = runtime;
		this.config = config;

		this.lobbyData = new BingoLobbyData();
		this.leaderboard = new LeaderboardData();
		var server = runtime.getServerSoftware();
		this.matchLogs = new MatchLogService(server.getDataFolder().toPath(), server.getComponentLogger()::warn);

		@Subst("gamemanager:none") String settingsName = config.getOptionValue(BingoOptions.CUSTOM_WORLD_GENERATION);
		Key generationSettings = settingsName.equals("null") ? null : Key.key(settingsName);
		this.worldData = new WorldData(runtime.getServerSoftware(), new WorldData.Options(
				generationSettings,
				!config.getOptionValue(BingoOptions.DISABLE_NETHER),
				!config.getOptionValue(BingoOptions.DISABLE_THE_END))
		);

		this.sessions = new HashMap<>();
		this.playerData = new PlayerSerializationData();

		this.teleportingPlayers = new HashSet<>();
		this.worldResetter = config.getOptionValue(BingoOptions.CONFIGURATION) == BingoOptions.PluginConfiguration.MULTIPLE
				? runtime.worldResetter() : null;
		if (worldResetter == null && config.getOptionValue(BingoOptions.RESET_WORLDS_AFTER_GAME)) {
			ConsoleMessenger.warn("Ignoring resetWorldsAfterGame. World resets require MULTIPLE on a supported platform.");
		}
		this.playerReturn = new ResetPlayerReturn(this);

		this.eventListener = new BingoEventListener(this,
				config.getOptionValue(BingoOptions.DISABLE_ADVANCEMENTS),
				config.getOptionValue(BingoOptions.DISABLE_STATISTICS));

		if (config.getOptionValue(BingoOptions.CLEAR_DEFAULT_WORLDS)) {
			this.worldData.clearWorlds();
		}
	}

	private boolean resetEnabled() {
		return worldResetter != null && config.getOptionValue(BingoOptions.RESET_WORLDS_AFTER_GAME);
	}

	@Nullable PostGameWorldReset planWorldReset(BingoSession session, WorldGroup worlds) {
		if (!resetEnabled()) {
			return null;
		}
		return new PostGameWorldReset(session, worlds, playerReturn, () -> {
			for (BingoSession other : sessions.values()) {
				if (other != session && (other.ownsWorldId(worlds.overworldId())
						|| other.ownsWorldId(worlds.netherId()) || other.ownsWorldId(worlds.endId()))) {
					throw new IllegalStateException("Another session shares a world with " + worlds.worldName());
				}
			}
			return worldResetter.reset(worlds, () -> worldData.createWorldGroup(worlds.worldName()));
		});
	}

	public boolean returnPlayerFromSession(PlayerHandle player, BingoSession session) {
		return playerReturn.returnPlayer(player, session);
	}

	boolean teleportForReturn(PlayerHandle player, WorldPosition destination) {
		if (!teleportingPlayers.add(player.uniqueId())) {
			return false;
		}
		try {
			return player.teleportBlocking(destination);
		} finally {
			teleportingPlayers.remove(player.uniqueId());
		}
	}

	public void setup(List<String> worldNames) {
		for (String world : worldNames) {
			createSession(world);
		}

		ConsoleMessenger.log("Created world(s) " + worldNames);
	}

	public boolean createSession(String sessionName) {
		if (sessions.containsKey(sessionName)) {
			ConsoleMessenger.error("An instance of Bingo already exists in world '" + sessionName + "'!");
			return false;
		}

		BingoSession session = new BingoSession(this, worldData.createWorldGroup(sessionName), config);
		sessions.put(sessionName, session);
		return true;
	}

	public boolean destroySession(String sessionName) {
		if (!sessions.containsKey(sessionName)) {
			return false;
		}

		if (isSessionRunning(sessionName)) {
			endGame(sessionName);
		}
		WorldGroup group = worldData.getWorldGroup(sessionName);
		if (group == null) {
			ConsoleMessenger.bug("Could not destroy worlds from session properly", this);
			return false;
		}
		worldData.destroyWorldGroup(group);
		sessions.get(sessionName).destroy();
		sessions.remove(sessionName);
		return true;
	}

	public boolean startGame(String sessionName) {
		if (!sessions.containsKey(sessionName)) {
			ConsoleMessenger.log("Cannot start a game that doesn't exist, create it first using '/autobingo <world> create'!");
			return false;
		}

		if (sessions.get(sessionName).isResettingWorlds()) {
			ConsoleMessenger.log("World reset in progress", sessionName);
			return false;
		}
		if (isSessionRunning(sessionName)) {
			ConsoleMessenger.log("Could not start bingo because the game is already running on world '" + sessionName + "'!");
			return false;
		}

		sessions.get(sessionName).startGame();
		return true;
	}

	public boolean endGame(String sessionName) {
		if (!isSessionRunning(sessionName)) {
			ConsoleMessenger.log("Could not end bingo because no game was started on world '" + sessionName + "'!");
			return false;
		}

		BingoSession session = sessions.get(sessionName);
		session.endGame();
		return true;
	}

	public BingoSession getSession(String sessionName) {
		if (sessions.containsKey(sessionName)) {
			return sessions.get(sessionName);
		}
		return null;
	}

	public @Nullable BingoSession getSessionFromWorld(@NotNull WorldHandle world) {
		for (String session : sessions.keySet()) {
			BingoSession s = sessions.get(session);
			if (s.ownsWorld(world)) {
				return s;
			}
		}
		return null;
	}

	public String getNameOfSession(@Nullable BingoSession session) {
		if (session == null) {
			return "";
		}

		return getSessionNames().stream().filter(name -> getSession(name) != null).findFirst().orElse("");
	}

	public void refreshLobbies() {
		for (BingoSession session : sessions.values()) {
			session.clearProtectedTargets();
			if (session.phase() instanceof PregameLobby lobby && !session.isResettingWorlds()) {
				lobby.refreshConfiguration();
			}
		}
	}

	public boolean canReloadWorlds() {
		return sessions.values().stream().allMatch(session ->
				session.phase() instanceof PregameLobby && !session.isResettingWorlds()
						&& session.getPlayersInWorld().isEmpty() && session.teamManager.getParticipantCount() == 0);
	}

	public MatchListener listenToMatch(BingoGame game, int target, int countdown) {
		return matchLogs.open(config, game, game.getSession().worldName(), target, countdown);
	}

	public void onPluginDisable() {
		try {
			for (String session : new HashSet<>(sessions.keySet())) {
				sessions.get(session).destroy();
				sessions.remove(session);
			}
		} finally {
			matchLogs.close();
		}
	}

	public BingoConfigurationData getGameConfig() {
		return config;
	}

	public boolean isSessionRunning(String sessionName) {
		return sessions.containsKey(sessionName) && sessions.get(sessionName).isRunning();
	}

	public boolean canPlayerOpenMenus(PlayerHandle player) {
		return getSessionFromWorld(player.world()) != null;
	}

	public boolean teleportPlayerToSession(PlayerHandle player, String sessionName) {
		BingoSession session = sessions.get(sessionName);
		if (session != null && session.isResettingWorlds()) {
			return false;
		}
		WorldGroup bingoWorld = worldData.getWorldGroup(sessionName);
		if (bingoWorld == null) {
			return false;
		}

		return bingoWorld.teleportPlayer(player);
	}

	public @Nullable BingoSession getSessionOfPlayer(PlayerHandle player) {
		for (String sessionName : sessions.keySet()) {
			BingoSession session = sessions.get(sessionName);
			BingoParticipant participant = session.teamManager.getPlayerAsParticipant(player);
			if (participant != null) {
				return session;
			}
		}

		return null;
	}

	public Collection<String> getSessionNames() {
		return new ArrayList<>(sessions.keySet());
	}

	public EventResult<?> handlePlayerTeleport(final PlayerHandle player, final WorldPosition fromPos, final WorldPosition toPos) {
		WorldHandle sourceWorld = fromPos.world();
		WorldHandle targetWorld = toPos.world();

		// If the world didn't change, the event is not interesting for us
		if (sourceWorld == targetWorld) {
			return EventResult.IGNORE;
		}

		DebugLogger.addLog("Teleporting player already, returning early? " + teleportingPlayers.contains(player.uniqueId()));
		if (teleportingPlayers.contains(player.uniqueId())) {
			teleportingPlayers.remove(player.uniqueId());
			return EventResult.IGNORE;
		}

		if (sourceWorld == null) {
			ConsoleMessenger.bug("Source world is invalid", this);
			return EventResult.IGNORE;
		}
		if (targetWorld == null) {
			ConsoleMessenger.bug("Target world is invalid", this);
			return EventResult.IGNORE;
		}

		DebugLogger.addLog("Source world: " + sourceWorld.name());
		DebugLogger.addLog("Target world: " + targetWorld.name());

		BingoSession sourceSession = getSessionFromWorld(sourceWorld);
		BingoSession targetSession = getSessionFromWorld(targetWorld);
		if (targetSession != null && targetSession.isResettingWorlds() && sourceSession != targetSession) {
			return EventResult.CONSUME;
		}

		DebugLogger.addLog("Source session: " + (sourceSession != null ? getNameOfSession(sourceSession) : "<NULL>"));
		DebugLogger.addLog("Target session: " +  (targetSession != null ? getNameOfSession(targetSession) : "<NULL>"));

		// We could have gone through a portal, so still both worlds could be in the same session, so we can return.
		if (sourceSession == targetSession) {
			DebugLogger.addLog("Teleported using a portal, target session is the source session.");
			return EventResult.IGNORE;
		}

		// Other plugins can also send players directly into a dedicated pregame world.
		// Resolve their destination before changing either session or saving player data.
		var safety = getPlatform().safeDestinations();
		WorldPosition entry = null;
		if (safety != null && targetSession != null && targetSession.phase() instanceof PregameLobby
				&& config.getOptionValue(BingoOptions.CONFIGURATION) == BingoOptions.PluginConfiguration.MULTIPLE
				&& targetWorld.uniqueId().equals(targetSession.getOverworld().uniqueId())) {
			entry = safety.surface(toPos);
			if (entry == null) {
				BingoMessage.UNSAFE_DESTINATION.sendToAudience(player);
				return EventResult.CONSUME;
			}
		}

		boolean savePlayerInformation = config.getOptionValue(BingoOptions.SAVE_PLAYER_INFORMATION);

		boolean cancel = false;
		if (sourceSession != null) {
			if (targetSession == null) {
				DebugLogger.addLog("Player leaving the bingo world");
				player.clearInventory(); // If we are leaving a bingo world, we can always clear the player's inventory

				if (savePlayerInformation) {
					teleportingPlayers.add(player.uniqueId());
					DebugLogger.addLog("Scheduling player load...");
					// load player will teleport them, so we have to schedule it to make sure to do the right thing
					runtime.getServerSoftware().runTask(t -> {
						if (playerData.loadPlayer(player) == null) {
                        // Player data was not saved for some reason?
                        ConsoleMessenger.bug(Component.text("No saved player data could be found for ").append(player.displayName()), this);
                        // Using the boolean we can check if we were already teleporting the player.
						}
						DebugLogger.addLog("Player loaded?");
					});

					cancel = true;
				}
			}
			sourceSession.removePlayer(player);
		}

		if (targetSession != null) {
			if (savePlayerInformation && sourceSession == null) {
				DebugLogger.addLog("Saving player data as they are entering a session world");
                // Only save player data if it does not pertain to a bingo world
                SerializablePlayer serializablePlayer = SerializablePlayer.fromPlayer(runtime.getServerSoftware(), player);
                playerData.savePlayer(serializablePlayer, false);
			}

			// If the player was already playing in another session, remove them from that game first
			BingoSession previousSession = getSessionOfPlayer(player);
			if (previousSession != null) {
				BingoParticipant participant = previousSession.teamManager.getPlayerAsParticipant(player);
				if (participant != null) {
					previousSession.removeParticipant(participant);
				} else {
					// Maybe we can cheat it by creating a new team and then seeing if the player can be removed from automatic players...
					BingoPlayer playerProxy = new BingoPlayer(player, previousSession);
					previousSession.removeParticipant(playerProxy);
				}
				DebugLogger.addLog("Player teleported from one session to a different one(must be source session?) !");
			}

			if (safety == null) {
				player.setRespawnPoint(targetSession.getOverworld().spawnPoint(), true);
			} else if (entry != null) {
				WorldPosition spawn = entry;
				getPlatform().runTask(task -> {
					var online = getPlatform().getPlayerFromUniqueId(player.uniqueId());
					if (online != null && targetSession.phase() instanceof PregameLobby && targetSession.hasPlayer(online)
							&& online.world().uniqueId().equals(spawn.world().uniqueId())) {
						online.setRespawnPoint(spawn, true);
					}
				});
			}
			targetSession.addPlayer(player);
		}

		if (entry != null) return EventResults.playerMoveResult(false, true, entry);
		return new EventResult<>(cancel, null);
	}

	public EventResult<?> handlePlayerJoinsServer(final PlayerHandle player) {
		BingoSession targetSession = getSessionFromWorld(player.world());

		if (resetEnabled() && playerReturn.handleReconnect(player, targetSession)) {
			return EventResult.IGNORE;
		}
		if (targetSession != null) {
			targetSession.addPlayer(player);
		}

		return EventResult.IGNORE;
	}

	public EventResult<?> handlePlayerQuitsServer(final PlayerHandle player) {
		BingoSession sourceSession = getSessionFromWorld(player.world());

		if (sourceSession != null) {
			if (resetEnabled()) {
				playerData.markDisconnected(player.uniqueId(), player.world().uniqueId());
			}
			sourceSession.removePlayer(player, true);
		}

		runtime.getClientManager().playerLeavesServer(player);

		return EventResult.IGNORE;
	}

	public PlayerSerializationData getPlayerData() {
		return playerData;
	}

	public ServerSoftware getPlatform() {
		return runtime.getServerSoftware();
	}

	public BingoReloadedRuntime getRuntime() {
		return runtime;
	}

	public BingoEventListener eventListener() {
		return eventListener;
	}

	public BingoLobbyData getLobbyData() {
		return lobbyData;
	}

	public LeaderboardData getLeaderboard() {
		return leaderboard;
	}
}
