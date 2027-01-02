package io.github.steaf23.bingoreloaded.gameloop;

import io.github.steaf23.bingoreloaded.BingoReloaded;
import io.github.steaf23.bingoreloaded.api.BingoEvents;
import io.github.steaf23.bingoreloaded.api.TeamDisplay;
import io.github.steaf23.bingoreloaded.data.BingoCardData;
import io.github.steaf23.bingoreloaded.data.BingoLobby;
import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.data.config.ConfigurationOption;
import io.github.steaf23.bingoreloaded.data.world.WorldGroup;
import io.github.steaf23.bingoreloaded.gameloop.phase.BingoGame;
import io.github.steaf23.bingoreloaded.gameloop.phase.GamePhase;
import io.github.steaf23.bingoreloaded.gameloop.phase.PostGamePhase;
import io.github.steaf23.bingoreloaded.gameloop.phase.PregameLobby;
import io.github.steaf23.bingoreloaded.gameloop.vote.VoteCategory;
import io.github.steaf23.bingoreloaded.gameloop.vote.VoteTicket;
import io.github.steaf23.bingoreloaded.item.BingoItems;
import io.github.steaf23.bingoreloaded.lib.api.DimensionType;
import io.github.steaf23.bingoreloaded.lib.api.PlatformResolver;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.item.ItemType;
import io.github.steaf23.bingoreloaded.lib.api.item.StackHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.SharedDisplay;
import io.github.steaf23.bingoreloaded.lib.event.EventResult;
import io.github.steaf23.bingoreloaded.lib.event.EventResults;
import io.github.steaf23.bingoreloaded.lib.util.ConsoleMessenger;
import io.github.steaf23.bingoreloaded.menu.BingoGameInfoMenu;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.BingoPlayer;
import io.github.steaf23.bingoreloaded.player.team.BasicTeamManager;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.player.team.SoloTeamManager;
import io.github.steaf23.bingoreloaded.player.team.TeamManager;
import io.github.steaf23.bingoreloaded.settings.BingoSettings;
import io.github.steaf23.bingoreloaded.settings.BingoSettingsBuilder;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemodes;
import io.github.steaf23.bingoreloaded.settings.PlayerKit;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.audience.ForwardingAudience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.List;

/**
 * This class represents a session of a bingo game on a single world(group).
 * A game world must only have 1 session since bingo events for a session are propagated through the world
 */
public class BingoSession implements ForwardingAudience
{
    public BingoSettingsBuilder settingsBuilder;
    public final BingoGameInfoMenu gameInfoMenu;
    public final SharedDisplay gameDisplay;
    public final TeamManager teamManager;
    private final GameManager gameManager;
    private final BingoConfigurationData config;
    private final TeamDisplay teamDisplay;
    private final BingoItems items;
    private final Map<UUID, PlayerGamemode> pendingPostGameModes = new HashMap<>();

    // A bingo session controls 1 group of worlds
    private WorldGroup worlds;
    private @Nullable PostGameWorldReset worldReset;
    private GamePhase phase;

    public BingoSession(GameManager gameManager, @NotNull WorldGroup worlds, BingoConfigurationData config) {
		this.gameManager = gameManager;
        this.worlds = worlds;
        this.config = config;
        this.items = new BingoItems();

        boolean showPlayerInScoreboard = config.getOptionValue(BingoOptions.SHOW_PLAYER_IN_SCOREBOARD);
		this.gameInfoMenu = new BingoGameInfoMenu(this, showPlayerInScoreboard);
        this.gameDisplay = gameManager.getRuntime().createGameDisplay();
        this.settingsBuilder = new BingoSettingsBuilder(this);
        if (config.getOptionValue(BingoOptions.SINGLE_PLAYER_TEAMS)) {
            this.teamManager = new SoloTeamManager(this);
        } else {
            this.teamManager = new BasicTeamManager(this);
        }

        if (config.getOptionValue(BingoOptions.DISABLE_TEAM_PREFIX)) {
            this.teamDisplay = TeamDisplay.DISABLED;
        } else {
            this.teamDisplay = gameManager.getRuntime().createTeamDisplay(this);
        }

        this.phase = null;

        //TODO: decide a better place for this command
//        BingoReloaded.getInstance().registerCommand("bingobot", new BotCommand(this));

        gameManager.getPlatform().runTask(10L, (t) -> {
            for (PlayerHandle p : PlatformResolver.get().getOnlinePlayers()) {
                if (hasPlayer(p)) {
                    addPlayer(p);
                }
            }
        });
        prepareNextGame();
    }

    public boolean isRunning() {
        return phase instanceof BingoGame;
    }

	public boolean canPlayersViewCard() {
		return phase.canViewCard();
	}

    // A game owns the session during teleportation and the release countdown too.
    public boolean isPregameProtected() {
        return config.getOptionValue(BingoOptions.PREGAME_PROTECTION)
                && (phase instanceof PregameLobby
                || phase instanceof BingoGame game && !game.hasStarted()
                || phase instanceof PostGamePhase && config.getOptionValue(BingoOptions.PROTECT_POST_GAME));
    }

    public boolean protectionEnabled(ConfigurationOption<Boolean> option) {
        return isPregameProtected() && config.getOptionValue(option);
    }

    void clearProtectedTargets() {
        if (protectionEnabled(BingoOptions.PREVENT_MOB_TARGETING)) {
            worlds.loadedWorlds().forEach(WorldHandle::clearMobPlayerTargets);
        }
    }

    public GamePhase phase() {
        return phase;
    }


	public boolean startGame() {
		return startGame(null);
	}

    public boolean startGame(@Nullable WorldPosition atPosition) {
        if (!(phase instanceof PregameLobby lobby)) {
            ConsoleMessenger.error("Cannot start a game on this world if it is not in the lobby phase!");
            return false;
        }

        VoteTicket votes = lobby.getVoteResult();
        BingoSettingsBuilder gameSettings = votes.isEmpty() ? settingsBuilder : settingsBuilder.applyVoteResult(votes);
        BingoSettings settings = gameSettings.view();

        BingoCardData cardsData = new BingoCardData();
        if (!cardsData.getCardNames().contains(settings.cardName())) {
            BingoMessage.NO_CARD.sendToAudience(this, NamedTextColor.RED, Component.text(settings.cardName()));
            return false;
        }

        if (teamManager.getParticipantCount() == 0) {
            ConsoleMessenger.log("Could not start bingo since no players have joined!", worlds.worldName());
            teamManager.reset();
            return false;
        }

        announceVotes(votes, settings);
        if (settings.mode() == BingoGamemodes.BINGO) {
            if (gameSettings.requestedBingoLines() > settings.bingoLinesToWin()) {
                BingoMessage.BINGO_LINES_CAPPED.sendToAudience(this, settings.size().asComponent(),
                        BingoMessage.bingoLines(settings.bingoLinesToWin()));
            }
            BingoMessage.INFO_BINGO_GOAL.sendToAudience(this, BingoMessage.bingoLines(settings.bingoLinesToWin()));
        }

        teamManager.setup();

        // First make sure the previous phase (PregameLobby) is ended.
        phase.end();
        phase = new BingoGame(gameManager.getPlatform(), this, settings, config, this::onGameEnded, atPosition);
        phase.setup();

		return true;
    }

    public void endGame() {
        if (!isRunning()) return;

        phase.end();
    }

    public void pauseAutomaticStart() {
        if (!(phase instanceof PregameLobby lobbyPhase)) {
            return;
        }

        lobbyPhase.playerCountTimerTogglePause();
    }

    public boolean isResettingWorlds() {
        return worldReset != null;
    }

    @Nullable PostGameWorldReset pendingReset() {
        return worldReset;
    }

    public void finishPostGame() {
        if (worldReset != null) {
            worldReset.start();
        } else {
            prepareNextGame();
        }
    }

    void finishWorldReset(WorldGroup replacement) {
        worlds = replacement;
        worldReset = null;
        prepareNextGame();
    }

    public void prepareNextGame() {
        teamManager.reset();
        tryRestorePlayerDataAfterGame();

        // When we came from the PostGamePhase we need to make sure to end it properly
        if (phase != null) {
            phase.end();
            gameDisplay.clearPlayers();
        }

        phase = new PregameLobby(this, config);
        clearProtectedTargets();
        phase.setup();

        getOverworld().players().forEach(p -> {
			getGameManager().getRuntime().getClientManager().updateCard(p, null);

            if (teamManager.getPlayerAsParticipant(p) == null) {
                teamManager.addMemberToTeam(new BingoPlayer(p, this), "auto");
            }
        });
    }

    /**
     * Remove participant from an active game or lobby as if they chose leave game in the team selector.
     * Does not force the player out of the world (use removePlayer for that instead)
     *
     * @param player participant to remove from the active game or lobby.
     */
    public void removeParticipant(@NotNull BingoParticipant player) {
        teamManager.removeMemberFromTeam(player);
    }

    public boolean leaveTeam(PlayerHandle player) {
        BingoParticipant participant = teamManager.getPlayerAsParticipant(player);
        if (!isRunning() && !(phase instanceof PregameLobby)) {
            return teamManager.removeMemberFromTeam(participant);
        }
        if (!teamManager.removeMemberFromTeamWithoutMessage(participant)) {
            return false;
        }

        if (phase instanceof BingoGame game) {
            player.setGamemode(PlayerGamemode.SPECTATOR);
            game.matchEvents().withdrew(player);
            broadcastPlayerStatus(BingoMessage.PLAYER_STARTED_SPECTATING, player);
            game.sendSpectatorTips(player);
        } else {
            broadcastPlayerStatus(BingoMessage.PLAYER_WILL_SPECTATE, player);
        }
        return true;
    }

    public boolean canLeaveGame(PlayerHandle player) {
        if (config.getOptionValue(BingoOptions.CONFIGURATION) != BingoOptions.PluginConfiguration.MULTIPLE) {
            return false;
        }
        if (phase instanceof PregameLobby) {
            return teamManager.getPlayerAsParticipant(player) == null;
        }
        return player.gamemode() == PlayerGamemode.SPECTATOR;
    }

    public boolean leaveGame(PlayerHandle player) {
        if (!hasPlayer(player) || !canLeaveGame(player)) {
            return false;
        }
        if (!gameManager.returnPlayerFromSession(player, this)) {
            BingoMessage.LEAVE_RETURN_FAILED.sendToAudience(player, NamedTextColor.RED);
            return false;
        }

        broadcastPlayerStatus(BingoMessage.PLAYER_LEFT_GAME, player);
        return true;
    }

    private void broadcastPlayerStatus(BingoMessage message, PlayerHandle player) {
        message.sendToAudience(worldAudience(), player.displayName());
    }

    public void onGameEnded(BingoGame game, @Nullable BingoTeam winningTeam) {
		int gameRestartTime = config.getOptionValue(BingoOptions.GAME_RESTART_TIME);

		worldReset = gameManager.planWorldReset(this, worlds);
		if (worldReset != null) {
			worldReset.scheduleLobbyReturn(gameRestartTime);
		} else if (config.getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_AFTER_GAME)) {
			BingoLobby lobby = gameManager.getLobbyData().getCreatedLobby();
			if (lobby != null && lobby.spawnPosition() != null) {
				double delaySeconds = config.getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_DELAY);
				int spread = config.getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_SPREAD);
				delaySeconds = Math.min(delaySeconds, gameRestartTime);

				Runnable sendPlayers = () -> getPlayersInWorld().forEach(p -> teleportToLobby(p, lobby, spread));
				if (delaySeconds > 0.0) {
					gameManager.getPlatform().runTask((long) (delaySeconds * BingoReloaded.ONE_SECOND), t -> sendPlayers.run());
				} else {
					sendPlayers.run();
				}
			}
		}

        addGameToLeaderboard(game, winningTeam);

		BingoOptions.ConfigGamemode gamemode = config.getOptionValue(BingoOptions.PLAYER_GAMEMODE_AFTER_GAME);

		PlayerGamemode mode = switch (gamemode) {
			case SURVIVAL -> PlayerGamemode.SURVIVAL;
			case SPECTATOR -> PlayerGamemode.SPECTATOR;
			case ADVENTURE -> PlayerGamemode.ADVENTURE;
			case CREATIVE -> PlayerGamemode.CREATIVE;
			default -> null;
		};
		if (mode != null) {
			getPlayersInWorld().forEach(p -> p.setGamemode(mode));
			// Winners who disconnected while spectating missed the world-wide mode change.
			for (var members : game.getFinishedTeams().values()) {
				for (BingoParticipant member : members) {
					if (member instanceof BingoPlayer && gameManager.getPlatform().getPlayerFromUniqueId(member.getId()) == null) {
						pendingPostGameModes.put(member.getId(), mode);
					}
				}
			}
		}

		phase = new PostGamePhase(this, gameRestartTime);
        clearProtectedTargets();
        phase.setup();
    }

    public void onSettingUpdated(BingoSettings newSettings) {
        phase.handleSettingsUpdated(newSettings);
        teamManager.handleSettingsUpdated(newSettings);
    }

    private void teleportToLobby(PlayerHandle player, BingoLobby lobby, int spread) {
        WorldPosition destination = lobby.destination(gameManager.getPlatform().safeDestinations(), spread);
        if (destination == null) {
            BingoMessage.UNSAFE_DESTINATION.sendToAudience(player, NamedTextColor.RED);
            return;
        }
        player.teleportAsync(destination);
    }

    public void addPlayer(PlayerHandle player) {
        onPlayerJoinedSessionWorld(player);

		// Teleport players always to the lobby if they haven't played before if the game is not running.
		if (teamManager.getPlayerAsParticipant(player) == null || !isRunning()) {
			BingoLobby lobby = gameManager.getLobbyData().getCreatedLobby();

			int spread = config.getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_SPREAD);
			if (config.getOptionValue(BingoOptions.CONFIGURATION) == BingoOptions.PluginConfiguration.SINGULAR && lobby != null && lobby.spawnPosition() != null) {
				teleportToLobby(player, lobby, spread);
			}
		}
        BingoReloaded.sendResourcePack(player);
    }

    public void addGameToLeaderboard(BingoGame game, @Nullable BingoTeam winningTeam) {
        if (!config.getOptionValue(BingoOptions.LEADERBOARD_ENABLED)) {
            return;
        }

        if (!config.getOptionValue(BingoOptions.LEADERBOARD_SAVE_CANCELLED_GAMES) && winningTeam == null) {
            return;
        }

        gameManager.getLeaderboard().saveGame(settingsBuilder, game, winningTeam);
    }

    public void removePlayer(PlayerHandle player) {
        removePlayer(player, false);
    }

    void removePlayer(PlayerHandle player, boolean disconnected) {
        if (phase instanceof BingoGame game) game.matchEvents().left(player, disconnected);
        onPlayerLeftSessionWorld(player);
    }

    public EventResult<?> handlePlayerDroppedStack(PlayerHandle player, StackHandle stack) {
		if (PlayerKit.CARD_ITEM.isCompareKeyEqual(stack) ||
				PlayerKit.VOTE_ITEM.isCompareKeyEqual(stack) ||
				PlayerKit.TEAM_ITEM.isCompareKeyEqual(stack) ||
                !items.canItemLeaveInventory(stack)) {
            return EventResult.CONSUME;
        }
        return EventResult.IGNORE;
	}

    public void onPlayerJoinedSessionWorld(PlayerHandle player) {
        gameManager.getPlatform().runTask(t -> {
            PlayerGamemode pendingMode = pendingPostGameModes.remove(player.uniqueId());
            if (pendingMode != null && !isRunning() && player.gamemode() == PlayerGamemode.SPECTATOR) {
                player.setGamemode(pendingMode);
            }
            teamManager.handlePlayerJoinedSessionWorld(player);
            phase.handlePlayerJoinedSessionWorld(player);

            if (phase instanceof BingoGame game && hasPlayer(player)) {
                gameDisplay.addPlayer(player);
                if (player.gamemode() == PlayerGamemode.SPECTATOR
                        && teamManager.getPlayerAsParticipant(player) == null) {
                    broadcastPlayerStatus(BingoMessage.PLAYER_STARTED_SPECTATING, player);
                    game.sendSpectatorTips(player);
                }
            }
            teamDisplay.update();
        });
    }

    public void onPlayerLeftSessionWorld(PlayerHandle player) {
        // The countdown can finish before the scheduled team cleanup runs.
        if (phase instanceof PregameLobby lobby) {
            lobby.removeVotes(player.uniqueId());
        }
        // Clear player's teams before anything else.
        // This is because they might join another bingo as a result of leaving this one, so we have to remove the player's team display at this moment
        teamDisplay.clearTeamsForPlayer(player);
		getGameManager().getRuntime().getClientManager().updateCard(player, null);


        getGameManager().getPlatform().runTask(t -> {
            teamManager.handlePlayerLeftSessionWorld(player);
            phase.handlePlayerLeftSessionWorld(player);

            player.clearAllEffects();

            if (isRunning()) {
                BingoMessage.LEAVE.sendToAudience(player);
            }

            gameDisplay.removePlayer(player);
            teamDisplay.update();

            checkOnlineTeams();
        });
    }

    private void checkOnlineTeams() {
        if (!(phase instanceof BingoGame game)) {
            return;
        }
        long onlineTeams = teamManager.getActiveTeams().getOnlineTeamCount();
        if (shouldEndForTeamCount(onlineTeams, config.getOptionValue(BingoOptions.END_GAME_WITHOUT_TEAMS),
                settingsBuilder.view().maxTeamCount(), game.requiresMultipleTeams())) {
            ConsoleMessenger.log(Component.text("Ending game because there is no competition anymore.").color(NamedTextColor.LIGHT_PURPLE), Component.text(worlds.worldName()));
            game.stop(MatchEndReason.TOO_FEW_TEAMS);
        }
    }

    static boolean shouldEndForTeamCount(long onlineTeams, boolean endWithOneTeam, int maxTeamCount,
                                         boolean requiresMultipleTeams) {
        return onlineTeams == 0
                || (onlineTeams == 1 && endWithOneTeam && maxTeamCount != 1 && !requiresMultipleTeams);
    }

    public void onParticipantJoinedTeam(final BingoEvents.TeamParticipantEvent event) {
        phase.handleParticipantJoinedTeam(event);
        teamDisplay.update();
    }

    public void onParticipantLeftTeam(final BingoEvents.TeamParticipantEvent event) {
        phase.handleParticipantLeftTeam(event);
        teamDisplay.update();
        if (phase instanceof BingoGame game) {
            // A team switch removes the participant before adding them to the new team.
            gameManager.getPlatform().runTask(task -> {
                if (phase == game) {
                    checkOnlineTeams();
                }
            });
        }
    }

    public EventResult<EventResults.PlayerMoveResult> handlePlayerPortalEvent(final PlayerHandle player, final WorldPosition fromPos, @NotNull WorldPosition toPos) {
        WorldHandle origin = fromPos.world();
        WorldHandle target = toPos.world();

        WorldPosition targetLocation = new WorldPosition(toPos);
        if (origin.uniqueId().equals(worlds.overworldId())) {
            // coming from the OW we can go to either the nether or the end
            if (target.dimension() == DimensionType.NETHER) {
                // Nether
                if (config.getOptionValue(BingoOptions.DISABLE_NETHER)) {
                    return EventResults.playerMoveResult(true, false, null);
                }
                targetLocation.setWorld(worlds.getNetherWorld());
            } else if (target.dimension() == DimensionType.THE_END) {
                // The End
                if (config.getOptionValue(BingoOptions.DISABLE_THE_END)) {
                    return EventResults.playerMoveResult(true, false, null);
                }
                targetLocation.setWorld(worlds.getEndWorld());
            } else {
                ConsoleMessenger.bug("Could not catch player going through portal", this);
            }
        } else if (origin.uniqueId().equals(worlds.netherId())) {
            // coming from the nether we can only go to the OW
            targetLocation.setWorld(worlds.getOverworld());
        } else if (origin.uniqueId().equals(worlds.endId())) {
            // coming from the end we can go to either the overworld or to the end spawn from an outer portal.
            if (target.dimension() == DimensionType.OVERWORLD) {
                // Overworld
                targetLocation.setWorld(worlds.getOverworld());
            } else if (target.dimension() == DimensionType.THE_END) {
                // The End
                targetLocation.setWorld(worlds.getEndWorld());
            } else {
                ConsoleMessenger.bug("Could not catch player going through portal", this);
            }
        }

        return EventResults.playerMoveResult(false, true, targetLocation);
    }

    public EventResult<?> handlePlayerBlockBreak(PlayerHandle player, WorldPosition position, ItemType block) {
        if (!isRunning() && config.getOptionValue(BingoOptions.PREVENT_PLAYER_GRIEFING) && !BingoReloaded.isAdmin(player)) {
            BingoMessage.NO_GRIEFING.sendToAudience(player);
            return EventResult.CONSUME;
        }
        return EventResult.IGNORE;
    }

    public EventResult<?> handlePlayerBlockPlace(PlayerHandle player, WorldPosition position, ItemType block) {
        if (!isRunning() && config.getOptionValue(BingoOptions.PREVENT_PLAYER_GRIEFING) && !BingoReloaded.isAdmin(player)) {
            BingoMessage.NO_GRIEFING.sendToAudience(player);
            return EventResult.CONSUME;
        }
        return EventResult.IGNORE;
    }

    public WorldHandle getOverworld() {
        return worlds.getOverworld();
    }

    public boolean ownsWorld(@NotNull WorldHandle world) {
        return ownsWorldId(world.uniqueId());
    }

    boolean ownsWorldId(UUID id) {
        return worlds.hasWorld(id);
    }

    public BingoConfigurationData getPluginConfig() {
        return config;
    }

    private void announceVotes(VoteTicket votes, BingoSettings settings) {
        boolean announced = false;
        for (VoteCategory<?> category : List.of(VoteTicket.CATEGORY_GAMEMODE, VoteTicket.CATEGORY_KIT,
                VoteTicket.CATEGORY_CARD, VoteTicket.CATEGORY_CARDSIZE, VoteTicket.CATEGORY_BINGO_LINES)) {
            if (!votes.containsCategory(category)) continue;
            if (category == VoteTicket.CATEGORY_BINGO_LINES && settings.mode() != BingoGamemodes.BINGO) continue;
            if (!announced) {
                sendMessage(Component.text(" "));
                announced = true;
            }
            BingoMessage.VOTE_WON.sendToAudience(this, category.asComponent(),
                    category.getValueComponent(votes.getVote(category)).decorate(TextDecoration.BOLD));
        }
        if (announced) sendMessage(Component.text(" "));
    }

    public boolean hasPlayer(@NotNull PlayerHandle p) {
        return ownsWorld(p.world());
    }

    public @Nullable GamePhase getPhase() {
        return phase;
    }

    public String worldName() {
        return worlds.worldName();
    }

    public void destroy() {
        if (phase instanceof BingoGame game) game.matchEvents().ended(MatchEndReason.SHUTDOWN, null);
        gameDisplay.clearPlayers();
        teamDisplay.reset();
    }

    public Set<PlayerHandle> getPlayersInWorld() {
        return worlds.getPlayers();
    }

    /** Public match updates include spectators. The session itself targets participants only. */
    public Audience worldAudience() {
        return worlds.audience();
    }

    @Override
    public @NotNull Iterable<? extends Audience> audiences() {
        return teamManager.getParticipants();
    }

    public GameManager getGameManager() {
        return gameManager;
    }

    public BingoItems items() {
        return items;
    }

    public void tryRestorePlayerDataAfterGame() {
        if (config.getOptionValue(BingoOptions.SAVE_PLAYER_INFORMATION) &&
                config.getOptionValue(BingoOptions.LOAD_PLAYER_INFORMATION_STRATEGY) == BingoOptions.LoadPlayerInformationStrategy.AFTER_GAME) {
            for (BingoParticipant participant : teamManager.getParticipants()) {
                participant.sessionPlayer().ifPresent(player -> {
                    teamManager.removeMemberFromTeam(participant);
                    gameManager.getPlayerData().loadPlayer(player);
                });
            }
        }
    }
}
