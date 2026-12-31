package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.BingoReloaded;
import io.github.steaf23.bingoreloaded.api.BingoEvents;
import io.github.steaf23.bingoreloaded.cards.CardFactory;
import io.github.steaf23.bingoreloaded.cards.LockoutTaskCard;
import io.github.steaf23.bingoreloaded.cards.TaskCard;
import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.BingoSound;
import io.github.steaf23.bingoreloaded.data.BingoStatType;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.gameloop.BingoSession;
import io.github.steaf23.bingoreloaded.gameloop.MatchEndReason;
import io.github.steaf23.bingoreloaded.gameloop.MatchListener;
import io.github.steaf23.bingoreloaded.item.BingoItems;
import io.github.steaf23.bingoreloaded.item.GameItem;
import io.github.steaf23.bingoreloaded.lib.api.BiomeType;
import io.github.steaf23.bingoreloaded.lib.api.InteractAction;
import io.github.steaf23.bingoreloaded.lib.api.PlatformResolver;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.PotionEffectInstance;
import io.github.steaf23.bingoreloaded.lib.api.SafeDestinations;
import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.StatusEffectType;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.item.ItemType;
import io.github.steaf23.bingoreloaded.lib.api.item.StackHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.SharedDisplay;
import io.github.steaf23.bingoreloaded.lib.event.EventResult;
import io.github.steaf23.bingoreloaded.lib.event.EventResults;
import io.github.steaf23.bingoreloaded.lib.util.ConsoleMessenger;
import io.github.steaf23.bingoreloaded.lib.world.BlockHelper;
import io.github.steaf23.bingoreloaded.menu.BingoGameInfoMenu;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.BingoPlayer;
import io.github.steaf23.bingoreloaded.player.EffectOptionFlags;
import io.github.steaf23.bingoreloaded.player.PlayerRespawnManager;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.player.team.TeamManager;
import io.github.steaf23.bingoreloaded.settings.BingoSettings;
import io.github.steaf23.bingoreloaded.settings.PlayerKit;
import io.github.steaf23.bingoreloaded.settings.gamemode.GamemodeFeature;
import io.github.steaf23.bingoreloaded.tasks.GameTask;
import io.github.steaf23.bingoreloaded.tasks.TaskGenerator;
import io.github.steaf23.bingoreloaded.tasks.data.ItemTask;
import io.github.steaf23.bingoreloaded.tasks.tracker.TaskProgressTracker;
import io.github.steaf23.bingoreloaded.util.ActionBarManager;
import io.github.steaf23.bingoreloaded.util.BingoPlayerSender;
import io.github.steaf23.bingoreloaded.util.timer.BlitzTimer;
import io.github.steaf23.bingoreloaded.util.timer.CountdownTimer;
import io.github.steaf23.bingoreloaded.util.timer.CounterTimer;
import io.github.steaf23.bingoreloaded.util.timer.GameTimer;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

public class BingoGame implements GamePhase
{
    private final ServerSoftware platform;
    private final BingoSession session;
    private final BingoSettings settings;
    private final BingoGameInfoMenu scoreboard;
    private final TeamManager teamManager;
    private final PlayerRespawnManager respawnManager;
    private final TaskProgressTracker progressTracker;
    private final BingoConfigurationData config;
    private GameTimer timer;
    private CountdownTimer startingTimer;
    private final GameStartMessages startMessages;
    private boolean gameStarted;
    private boolean ended;
    private final BingoFinishes finishes;
    private MatchListener matchEvents = MatchListener.NONE;
    private boolean worldsRetired;
    private final ActionBarManager actionBarManager;
    //Used to override bed spawns if they get broken to reset spawn point to game spawn point.
    private final Map<UUID, WorldPosition> playerSpawnPoints;
    private final BingoItems items;

    private GameTask deathMatchTask;

    private final BiConsumer<BingoGame, @Nullable BingoTeam> onGameEndedCallback;

	private final @Nullable WorldPosition startPosition;

    private int displayBonusTime = 0;

    public BingoGame(ServerSoftware platform, @NotNull BingoSession session, @NotNull BingoSettings settings, @NotNull BingoConfigurationData config, BiConsumer<BingoGame, @Nullable BingoTeam> onGameEndedCallback, @Nullable WorldPosition atPosition) {
		this.platform = platform;
		this.session = session;
        this.config = config;
        this.teamManager = session.teamManager;
        this.startMessages = new GameStartMessages(config, teamManager.getMaxTeamSize() > 1);
        this.finishes = new BingoFinishes(settings.mode(), config.getOptionValue(BingoOptions.BINGO_TEAMS_TO_FINISH),
                Math.toIntExact(teamManager.getActiveTeams().getOnlineTeamCount()));
        this.scoreboard = session.gameInfoMenu;
        this.settings = settings;
        this.actionBarManager = new ActionBarManager(session);
        this.progressTracker = new TaskProgressTracker(platform, this);
		this.onGameEndedCallback = onGameEndedCallback;
        this.items = session.items();

		this.respawnManager = new PlayerRespawnManager(platform, config.getOptionValue(BingoOptions.TELEPORT_AFTER_DEATH_PERIOD));
        this.playerSpawnPoints = new HashMap<>();

		this.startPosition = atPosition;
    }

    public MatchListener matchEvents() {
        return matchEvents;
    }

    private void start() {
        this.gameStarted = false;
        // Create timer
        if (settings.mode().featureSet().contains(GamemodeFeature.BLITZ_TIMER))
            timer = new BlitzTimer(settings.blitzStartDuration() * 10, settings.blitzBonusDuration() * 10, this::onCountdownTimerFinished);
        else if (settings.useCountdown())
            timer = new CountdownTimer(settings.countdownDuration() * 60, 5 * 60, 60, this::onCountdownTimerFinished);
        else
            timer = new CounterTimer();
        timer.addNotifier(time ->
        {
            Component timerMessage = timer.getTimeDisplayMessage(false);
            getProgressTracker().updateStatisticProgress();

            if (settings.mode().featureSet().contains(GamemodeFeature.BLITZ_TIMER)) {
                if (time <= 5) {
                    session.playSound(BingoSound.BLITZ_TIMEOUT_5.sound());
                }
                else if (time <= 10) {
                    session.playSound(BingoSound.BLITZ_TIMEOUT_10.sound());
                }

                if (displayBonusTime > 0) {
                    displayBonusTime--;
                    timerMessage = timerMessage.append(Component.text(" (+" + GameTimer.getTimeAsString(settings.blitzBonusDuration() * 10L) + ")").color(NamedTextColor.GREEN));
                }
            }

            Component finalMessage = timerMessage;
            actionBarManager.requestMessage(p -> finalMessage, 0);
            actionBarManager.update();
        });

        deathMatchTask = null;
        WorldHandle world = session.getOverworld();
        if (world == null) {
            matchEvents = session.getGameManager().listenToMatch(this, finishes.target(), 0);
            stop(MatchEndReason.ERROR);
            return;
        }

        world.setStorming(false);

        // Generate cards
        Set<TaskCard> uniqueCards = CardFactory.generateCardsForGame(this);

        BingoMessage.GIVE_CARDS.sendToAudience(session);
        SafeDestinations safety = platform.safeDestinations();
        if (safety == null) {
            teleportPlayersToStart(world);
        } else if (startPosition != null || config.getOptionValue(BingoOptions.PLAYER_TELEPORT_STRATEGY)
                != BingoOptions.PlayerTeleportStrategy.NONE) {
            startOnSurface(world, safety, uniqueCards);
            return;
        }
        finishSetup(uniqueCards);
    }

    private void startOnSurface(WorldHandle world, SafeDestinations safety, Set<TaskCard> cards) {
        var locations = new StartLocations(safety, world, config.getOptionValue(BingoOptions.TELEPORT_MAX_DISTANCE),
                this::preparing);
        var groups = new ArrayList<Collection<BingoParticipant>>();
        if (startPosition != null) {
            groups.add(teamManager.getParticipants());
        } else {
            switch (config.getOptionValue(BingoOptions.PLAYER_TELEPORT_STRATEGY)) {
                case ALL -> groups.add(teamManager.getParticipants());
                case TEAM -> teamManager.getActiveTeams().forEach(team -> groups.add(team.getMembers()));
                case ALONE -> teamManager.getParticipants().forEach(player -> groups.add(List.of(player)));
                case NONE -> { }
            }
        }

        // Resolve all groups before moving anyone. Keep the session in the protected pre-start phase.
        Map<UUID, WorldPosition> plan = new HashMap<>();
        List<CompletableFuture<Void>> requests = new ArrayList<>();
        for (var group : groups) {
            var players = group.stream().filter(p -> p.sessionPlayer().isPresent()).toList();
            if (players.isEmpty()) continue;
            requests.add(locations.find(players.size(), startPosition).thenAccept(spots -> {
                for (int i = 0; i < spots.size(); i++) plan.put(players.get(i).getId(), spots.get(i));
            }));
        }
        CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new)).thenRun(() -> {
            if (!preparing()) return;
            teleportToPreparedSpawns(plan, safety);
            if (preparing()) finishSetup(cards);
        }).exceptionally(failure -> {
            if (preparing()) {
                platform.getComponentLogger().error("Could not start Bingo in " + session.worldName(), failure);
                BingoMessage.START_TELEPORT_FAILED.sendToAudience(session.worldAudience(), NamedTextColor.RED);
                end(null, MatchEndReason.ERROR);
            }
            return null;
        });
    }

    private void teleportToPreparedSpawns(Map<UUID, WorldPosition> plan, SafeDestinations safety) {
        var participants = teamManager.getActiveTeams().getAllOnlineParticipants();
        if (participants.isEmpty()) throw new IllegalStateException("No players left during spawn preparation");
        // Other groups may have taken several seconds to load. Recheck all columns before moving anyone.
        for (BingoParticipant participant : participants) {
            if (participant.sessionPlayer().isEmpty()) continue;
            WorldPosition planned = plan.get(participant.getId());
            WorldPosition checked = planned == null ? null : safety.surface(planned);
            if (checked == null || checked.x() != planned.x() || checked.z() != planned.z()) {
                throw new IllegalStateException("No safe spawn for " + participant.getName());
            }
            plan.put(participant.getId(), checked);
        }
        for (BingoParticipant participant : participants) {
            if (!preparing()) return;
            PlayerHandle player = participant.sessionPlayer().orElse(null);
            if (player == null) continue;
            WorldPosition destination = plan.get(participant.getId());
            // Chunks are loaded, so Paper can report the result synchronously.
            if (!player.teleportBlocking(destination)) {
                throw new IllegalStateException("Start teleport cancelled for " + player.playerName());
            }
            WorldPosition actual = player.position();
            if (!actual.world().uniqueId().equals(destination.world().uniqueId()) || !session.hasPlayer(player)
                    || actual.x() != destination.x() || actual.y() != destination.y() || actual.z() != destination.z()) {
                throw new IllegalStateException("Unexpected start location for " + player.playerName());
            }
            player.setRespawnPoint(actual, true);
            playerSpawnPoints.put(player.uniqueId(), actual);
        }
    }

    private boolean preparing() {
        return !ended && !worldsRetired && session.phase() == this;
    }

    private void finishSetup(Set<TaskCard> uniqueCards) {
        // Show settings to player inside a hover message
        Component hoverMessage = Component.text()
                .append(BingoMessage.OPTIONS_GAMEMODE.asPhrase()).append(Component.text(": "))
                .append(settings.mode().asComponent())
                .append(Component.text(" "))
                .append(settings.size().asComponent()).append(Component.text("\n"))
                .append(BingoMessage.OPTIONS_KIT.asPhrase()).append(Component.text(": "))
                .append(settings.kit().getDisplayName()).append(Component.text("\n"))
                .append(BingoMessage.OPTIONS_EFFECTS.asPhrase()).append(Component.text(": \n"))
                .append(Component.join(JoinConfiguration.separator(Component.text("\n")), EffectOptionFlags.effectsToText(settings.effects()))).append(Component.text("\n"))
                .append(timer instanceof CountdownTimer countdownTimer ?
                        GameTimer.getTimeAsComponent(countdownTimer.getStartTime()) : Component.text("∞"))
                .build();
        BingoPlayerSender.sendMessage(BingoMessage.createHoverableMessage(
                Component.empty(),
                BingoMessage.SETTINGS_HOVER.asPhrase(),
                HoverEvent.showText(hoverMessage),
                Component.empty()), session);

        var participants = teamManager.getParticipants();
        setupViewers(session.getPlayersInWorld(), participants, session.gameDisplay);
        participants.forEach(p ->
        {
            if (p.sessionPlayer().isPresent()) {
                PlayerHandle player = p.sessionPlayer().get();

                p.giveKit(settings.kit());
                returnCardToPlayer(settings.kit().getCardSlot(), p);
                player.addEffect(new PotionEffectInstance(StatusEffectType.of("minecraft:resistance"),
                        BingoReloaded.ONE_SECOND * config.getOptionValue(BingoOptions.STARTING_COUNTDOWN_TIME))
                        .setAmplifier(100)
                        .setParticles(false));
                player.setLevel(0);
                player.setExp(0.0f);
				getSession().getGameManager().getRuntime().getClientManager().updateCard(player, p.getCard().orElse(null));
            } else if (!p.alwaysActive()) {
                // If the player is not online, we can remove them from the game, as they probably did not intend on playing in this session
                session.removeParticipant(p);
            }
        });

		getProgressTracker().setUpdateClient(false); // Don't trigger a bunch of packets for no reason.
        for (TaskCard card : uniqueCards) {
            card.getTasks().forEach(t -> getProgressTracker().startTrackingTask(t));
        }
		getProgressTracker().setUpdateClient(true);

        // Post-start Setup
        scoreboard.setup(settings);
        session.gameDisplay.update(scoreboard);

        // Countdown before the game actually starts
        startingTimer = new CountdownTimer(Math.max(1, config.getOptionValue(BingoOptions.STARTING_COUNTDOWN_TIME)), 6, 3, this::onStartingTimerFinished);
        matchEvents = session.getGameManager().listenToMatch(this, finishes.target(), startingTimer.getStartTime());
        startingTimer.addNotifier(time -> {
            if (startMessages.isDue(time)) {
                startMessages.sendCountdown(session.getPlayersInWorld(), participantIds(teamManager.getParticipants()));
            }
            Component timeComponent = Component.text(time);
            if (time == 0) {
                timeComponent = Component.text("GO").color(NamedTextColor.GREEN).decorate(TextDecoration.BOLD);
                BingoPlayerSender.sendTitle(timeComponent, session);
            }

            TextColor color = NamedTextColor.WHITE;
            float pitch;
            if (time <= startingTimer.lowThreshold) {
                pitch = 1.414214f;
                color = NamedTextColor.RED;
            } else if (time <= startingTimer.medThreshold) {
                pitch = 1.059463f;
                color = NamedTextColor.GOLD;
            } else {
                pitch = 0.890899f;
            }

            BingoPlayerSender.sendTitle(timeComponent.color(color), session);

            if (time <= startingTimer.lowThreshold && time > 0) {
                playSound(BingoSound.COUNTDOWN_TICK_1.builder().volume(1.2f - time / 10.0f + 0.2f).pitch(pitch).build());
                playSound(BingoSound.COUNTDOWN_TICK_2.builder().volume(1.2f - time / 10.0f + 0.2f).pitch(pitch).build());
            }
        });

        List<String> commandBeforeGame = config.getOptionValue(BingoOptions.SEND_COMMAND_BEFORE_GAME_STARTS);
        for (String command : commandBeforeGame) {
            String commandToSend = command.replace("{world}", session.getGameManager().getNameOfSession(session));
            platform.sendConsoleCommand(commandToSend);
        }

        platform.runTask(BingoReloaded.ONE_SECOND, task -> {
            if (!ended && !worldsRetired) {
                startingTimer.start();
            }
        });
    }

    public void sendSpectatorTips(PlayerHandle player) {
        startMessages.sendSpectatorTips(player);
    }

    private static Set<UUID> participantIds(Set<BingoParticipant> participants) {
        Set<UUID> participantIds = new HashSet<>();
        participants.forEach(p -> participantIds.add(p.getId()));
        return participantIds;
    }

    static void setupViewers(Set<PlayerHandle> viewers, Set<BingoParticipant> participants, SharedDisplay display) {
        Set<UUID> participantIds = participantIds(participants);
        for (PlayerHandle player : viewers) {
            if (!participantIds.contains(player.uniqueId())) {
                player.setGamemode(PlayerGamemode.SPECTATOR);
            }
            display.addPlayer(player);
        }
    }

    public boolean hasStarted() {
        return gameStarted;
    }

    private Map<UUID, String> getWinningPlayers(@Nullable BingoTeam winningTeam) {
        Map<UUID, String> winningPlayers = new HashMap<>();
        if (!getFinishedTeams().isEmpty()) {
            for (var members : getFinishedTeams().values()) {
                for (BingoParticipant member : members) {
                    if (member instanceof BingoPlayer) {
                        winningPlayers.put(member.getId(), member.getName());
                    }
                }
            }
        } else if (winningTeam != null) {
            for (BingoParticipant member : winningTeam.getMembers()) {
                member.sessionPlayer().ifPresent(p -> winningPlayers.put(p.uniqueId(), p.playerName()));
            }
        }
        return winningPlayers;
    }

    public void end(@Nullable BingoTeam winningTeam) {
        end(winningTeam, winningTeam == null ? MatchEndReason.ADMIN_STOP : MatchEndReason.GOAL);
    }

    private void end(@Nullable BingoTeam winningTeam, MatchEndReason reason) {
        if (ended) {
            return;
        }
        ended = true;
        matchEvents.ended(reason, winningTeam);
        Map<UUID, String> winningPlayers = getWinningPlayers(winningTeam);
        List<PlayerHandle> losingPlayers = teamManager.getParticipants().stream()
                .filter(p -> p.getTeam() != null && !winningPlayers.containsKey(p.getId()))
                .flatMap(p -> p.sessionPlayer().stream())
                .toList();
        if (winningTeam != null) {
            winningPlayers.keySet().forEach(id -> BingoReloaded.incrementPlayerStat(id, BingoStatType.WINS));
            losingPlayers.forEach(player -> BingoReloaded.incrementPlayerStat(player, BingoStatType.LOSSES));
            playSound(BingoSound.GAME_WON.sound());
        }

        // If the starting timer was still running
        if (startingTimer != null) {
            startingTimer.stop();
        }
        BingoPlayerSender.sendMessage(timer.getTimeDisplayMessage(false), session.worldAudience());
        timer.stop();

        if (!config.getOptionValue(BingoOptions.KEEP_SCOREBOARD_VISIBLE)) {
            scoreboard.setup(settings);
            session.gameDisplay.update(scoreboard);
        }

        getTeamManager().getParticipants().forEach(p -> {
            p.takeEffects(false);
            p.sessionPlayer().ifPresent(player -> {
                int tasksCompleted = p.getAmountOfTaskCompleted();
                if (tasksCompleted > BingoReloaded.getPlayerStat(player, BingoStatType.RECORD_TASKS)) {
                    BingoReloaded.setPlayerStat(player, BingoStatType.RECORD_TASKS, tasksCompleted);
                }
            });
        });

        session.sendMessage(Component.text(" "));
        playSound(BingoSound.GAME_ENDED.sound());

        List<String> command = config.getOptionValue(BingoOptions.SEND_COMMAND_AFTER_GAME_ENDS);
        for (String cmd : command) {
            String commandToSend = cmd.replace("{world}", session.getGameManager().getNameOfSession(session));
            platform.runTask( task -> platform.sendConsoleCommand(commandToSend)); // Send the command in the next tick so we have time to wrap up the game.
        }

        List<String> commandAllPlayers = config.getOptionValue(BingoOptions.SEND_COMMAND_AFTER_GAME_END_EVERY_PLAYER);
        for (String cmd : commandAllPlayers) {
            platform.runTask(task -> {
                for (var player : session.getPlayersInWorld()) {
                    String commandToSend = cmd.replace("{player}", player.playerName());
                    platform.sendConsoleCommand(commandToSend);
                }
            });
        }

        List<String> commandWinningPlayers = config.getOptionValue(BingoOptions.SEND_COMMAND_AFTER_GAME_END_WINNING_PLAYERS);
        for (String cmd : commandWinningPlayers) {
            platform.runTask(task -> {
                for (String name : winningPlayers.values()) {
                    String commandToSend = cmd.replace("{player}", name);
                    platform.sendConsoleCommand(commandToSend);
                }
            });
        }

        List<String> commandLosingPlayers = config.getOptionValue(BingoOptions.SEND_COMMAND_AFTER_GAME_END_LOSING_PLAYERS);
        for (String cmd : commandLosingPlayers) {
            platform.runTask(task -> {
                for (var player : losingPlayers) {
                    String commandToSend = cmd.replace("{player}", player.playerName());
                    platform.sendConsoleCommand(commandToSend);
                }
            });
        }

        onGameEndedCallback.accept(this, winningTeam);
        worldsRetired = session.isResettingWorlds();
    }

    public void bingo(@NotNull BingoTeam team) {
        bingo(team, MatchEndReason.GOAL);
    }

    private void bingo(@NotNull BingoTeam team, MatchEndReason reason) {
        if (ended) {
            return;
        }
        if (requiresMultipleTeams()) {
            finishLine(team);
            return;
        }
        BingoMessage.BINGO.sendToAudience(session.worldAudience(), team.getColoredName());
        end(team, reason);
    }

    public Map<BingoTeam, List<BingoParticipant>> getFinishedTeams() {
        return finishes.teams();
    }

    public boolean requiresMultipleTeams() {
        return finishes.target() > 1;
    }

    private void finishLine(BingoTeam team) {
        if (!finishes.record(team)) {
            return;
        }
        matchEvents.finished(team, finishes.teams().size());
        BingoMessage.BINGO_FINISH.sendToAudience(session.worldAudience(), team.getColoredName(),
                Component.text(finishes.teams().size()), Component.text(finishes.target()),
                BingoMessage.bingoLines(settings.bingoLinesToWin()));
        for (BingoParticipant member : team.getMembers()) {
            member.takeEffects(false);
            member.sessionPlayer().ifPresent(player -> {
                player.setGamemode(PlayerGamemode.SPECTATOR);
                sendSpectatorTips(player);
            });
        }
        checkRemainingTeams();
    }

    private void checkRemainingTeams() {
        if (!ended && requiresMultipleTeams() && finishes.shouldEnd(teamManager.getActiveTeams().getAllOnlineParticipants())) {
            endWithFinishers(finishes.teams().size() >= finishes.target()
                    ? MatchEndReason.FINISH_TARGET : MatchEndReason.NO_CONTENDERS);
        }
    }

    private void endWithFinishers(MatchEndReason reason) {
        var winners = finishes.teams().sequencedKeySet();
        Component names = Component.join(JoinConfiguration.commas(true),
                winners.stream().map(BingoTeam::getColoredName).toList());
        BingoMessage.BINGO_WINNERS.sendToAudience(session.worldAudience(), names);
        end(winners.getFirst(), reason);
    }

    public long getGameTime() {
        if (timer != null) {
            return timer.getTime();
        }
        return 0;
    }

    public long getGameTimePassed() {
        if (timer != null) {
            return timer.getIntervalsPassed();
        }
        return 0;
    }

    public BingoSettings getSettings() {
        return settings;
    }

    public BingoConfigurationData getConfig() {
        return config;
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }

    public GameTimer getTimer() {
        return timer;
    }

    public ActionBarManager getActionBar() {
        return actionBarManager;
    }

    public void returnCardToPlayer(int cardSlot, BingoParticipant participant) {
        if (participant.sessionPlayer().isEmpty() || getFinishedTeams().containsKey(participant.getTeam()))
            return;

		StackHandle cardItem = getSession().getGameManager().getRuntime().createCardItemForPlayer(participant);
        participant.giveBingoCard(cardSlot, cardItem);
        participant.sessionPlayer().get().setGamemode(PlayerGamemode.SURVIVAL);
    }

    public void startDeathMatch(int seconds) {
        startDeathMatch(seconds, false);
    }

    private void startDeathMatch(int seconds, boolean timeExpired) {
        matchEvents.deathmatch(timeExpired);
        BingoMessage.DEATHMATCH_START.sendToAudience(session.worldAudience());

        playSound(BingoSound.DEATHMATCH_INITIATED.sound());
        startDeathMatchRecurse(seconds);
    }

    //FIXME: don't use recursion to create tasks..
    private void startDeathMatchRecurse(int countdown) {
        if (worldsRetired) {
            return;
        }
        if (countdown == 0) {
            deathMatchTask = TaskGenerator.generateDeathmatchTask(this);

            BingoPlayerSender.sendTitle(
                    Component.text("GO").color(NamedTextColor.GOLD).decorate(TextDecoration.BOLD),
                    BingoMessage.DEATHMATCH_SEARCH.asPhrase().color(NamedTextColor.DARK_PURPLE).decorate(TextDecoration.ITALIC),
                    session
            );

            if (!(deathMatchTask.data() instanceof ItemTask itemTask)) {
                ConsoleMessenger.bug("Cannot play deathmatch with a non-item task!", this);
                end(null, MatchEndReason.ERROR);
                return;
            }

            matchEvents.revealed(deathMatchTask);
            for (BingoParticipant p : getTeamManager().getParticipants()) {
                if (p.sessionPlayer().isEmpty())
                    continue;
                p.showDeathMatchTask(itemTask);
            }

            playSound(BingoSound.DEATHMATCH_REVEAL.sound());

            return;
        }

        Component countdownComponent = Component.text(countdown);
        NamedTextColor color = switch (countdown) {
            case 1 -> NamedTextColor.RED;
            case 2 -> NamedTextColor.GOLD;
            default -> NamedTextColor.GREEN;
        };

        BingoPlayerSender.sendTitle(countdownComponent.color(color), session);
        BingoPlayerSender.sendMessage(countdownComponent.color(color), session);

        platform.runTask(BingoReloaded.ONE_SECOND, task -> startDeathMatchRecurse(countdown - 1));
    }

    public void teleportPlayerAfterDeath(PlayerHandle player) {
        if (player == null) return;
        WorldPosition death = respawnManager.deathLocation(player.uniqueId()).orElse(null);
        if (death == null) {
            BingoMessage.RESPAWN_EXPIRED.sendToAudience(player, NamedTextColor.RED);
            return;
        }
        SafeDestinations safety = platform.safeDestinations();
        if (safety == null) {
            respawnManager.removeDeadPlayer(player.uniqueId());
            player.teleportAsync(death);
            return;
        }
        WorldPosition safe = safety.nearby(death);
        if (safe == null || !player.teleportBlocking(safe)) {
            BingoMessage.UNSAFE_DESTINATION.sendToAudience(player, NamedTextColor.RED);
            return;
        }
        respawnManager.removeDeadPlayer(player.uniqueId());
    }

    public static void spawnPlatform(WorldPosition platformLocation, int size, boolean clearArea) {
        BlockHelper.buildPlatform(ItemType.of("minecraft:white_stained_glass"), platformLocation, size, size, true, null);

        if (!clearArea) {
            return;
        }

        BlockHelper.buildCuboid(ItemType.AIR, platformLocation.clone(), size, size, 3, false, null);
    }

    public static void removePlatform(WorldPosition platformLocation, int size) {
        // The cleanup task can outlive a short round and its world.
        if (PlatformResolver.get().getWorld(platformLocation.world().uniqueId()) == null) {
            return;
        }
        BlockHelper.buildPlatform(ItemType.AIR, platformLocation, size, size, true, ItemType.of("minecraft:white_stained_glass"));
    }

    private void teleportPlayersToStart(WorldHandle world) {
        int gracePeriod = config.getOptionValue(BingoOptions.GRACE_PERIOD);

        // Platform should at least last as long as the starting countdown time.
        int platformLifetime = Math.max(config.getOptionValue(BingoOptions.STARTING_COUNTDOWN_TIME), Math.max(0, gracePeriod - 5)) * BingoReloaded.ONE_SECOND;
        if (startPosition != null) {

			WorldPosition spawnLocation = startPosition.clone().setY(BlockHelper.getHighestBlockYAtPos(startPosition));
			if (!getTeamManager().getParticipants().isEmpty()) {
				spawnPlatform(spawnLocation, 5, true);

				platform.runTask(platformLifetime, task ->
						BingoGame.removePlatform(spawnLocation, 5));
			}

			Set<BingoParticipant> players = getTeamManager().getParticipants();
			players.forEach(p -> teleportPlayerToStart(p, spawnLocation, 5));
			return;
		}

		switch (config.getOptionValue(BingoOptions.PLAYER_TELEPORT_STRATEGY)) {
            case ALONE -> {
                for (BingoParticipant p : getTeamManager().getParticipants()) {
                    WorldPosition platformLocation = getRandomSpawnLocation(world);
                    if (!getTeamManager().getParticipants().isEmpty()) {
                        spawnPlatform(platformLocation.clone(), 5, true);

                        platform.runTask(platformLifetime, task ->
                                BingoGame.removePlatform(platformLocation, 5));
                    }
                    teleportPlayerToStart(p, platformLocation, 5);
                }
            }
            case TEAM -> {
                for (BingoTeam t : getTeamManager().getActiveTeams()) {
                    WorldPosition teamLocation = getRandomSpawnLocation(world);

                    Set<BingoParticipant> players = t.getMembers();
                    if (!players.isEmpty()) {
                        spawnPlatform(teamLocation, 5, true);

                        platform.runTask(platformLifetime, task ->
                                BingoGame.removePlatform(teamLocation, 5));
                    }
                    players.forEach(p -> teleportPlayerToStart(p, teamLocation, 5));
                }
            }
            case ALL -> {
                WorldPosition spawnLocation = getRandomSpawnLocation(world);
                if (!getTeamManager().getParticipants().isEmpty()) {
                    spawnPlatform(spawnLocation, 5, true);

                    platform.runTask(platformLifetime, task ->
                            BingoGame.removePlatform(spawnLocation, 5));
                }

                Set<BingoParticipant> players = getTeamManager().getParticipants();
                players.forEach(p -> teleportPlayerToStart(p, spawnLocation, 5));
            }
            default -> {
            }
        }
    }

    private void teleportPlayerToStart(BingoParticipant participant, WorldPosition to, int spread) {
        if (participant.sessionPlayer().isEmpty())
            return;
        PlayerHandle player = participant.sessionPlayer().get();

        WorldPosition playerLocation = BlockHelper.getRandomPosWithinRange(to, spread, spread);
        playerLocation.moveYBlocks(5);
        player.teleportAsync(playerLocation);

        WorldPosition spawnLocation = to.clone().moveYBlocks(2);
        player.setRespawnPoint(spawnLocation, true);
        playerSpawnPoints.put(player.uniqueId(), spawnLocation);
    }

    private WorldPosition getRandomSpawnLocation(WorldHandle world) {
        int teleportMaxDistance = config.getOptionValue(BingoOptions.TELEPORT_MAX_DISTANCE);

        WorldPosition randomPosition = BlockHelper.getRandomPosWithinRange(new WorldPosition(world, 0.0D, 0.0D, 0.0D), teleportMaxDistance, teleportMaxDistance);
        WorldPosition location = new WorldPosition(world, randomPosition.x(), BlockHelper.getHighestBlockYAtPos(randomPosition), randomPosition.z());

        //find a not-ocean biome to start the game in
        while (isOceanBiome(world.biomeAtPos(location))) {
            randomPosition = BlockHelper.getRandomPosWithinRange(new WorldPosition(world, 0.0D, 0.0D, 0.0D), teleportMaxDistance, teleportMaxDistance);
            location = new WorldPosition(world, randomPosition.x(), BlockHelper.getHighestBlockYAtPos(randomPosition), randomPosition.z());
        }

        return location;
    }

    /**
     * Counts RIVER as ocean biome!
     *
     * @param biome biome to check
     * @return true if the biome is considered to be an ocean-like biome
     */
    public static boolean isOceanBiome(BiomeType biome) {
        return biome.isOcean() || biome.isRiver();
    }

    public @Nullable GameTask getDeathMatchTask() {
        return deathMatchTask;
    }

    public TaskProgressTracker getProgressTracker() {
        return progressTracker;
    }

    public void playSound(Sound sound) {
        session.playSound(sound);
    }

// @EventHandlers ========================================================================

    public void onBingoTaskCompleted(@NotNull BingoParticipant participant, GameTask task) {
        Component timeString = GameTimer.getTimeAsComponent(getGameTimePassed());
        BingoTeam team = task.getCompletedByTeam().orElse(null);

        if (team == null) {
            ConsoleMessenger.bug("Player " + participant.getName() + " is not in a team?", this);
            return;
        }

        var audience = session.worldAudience();
        BingoMessage.COMPLETED.sendToAudience(audience, NamedTextColor.AQUA,
                task.data().getName(),
                participant.getDisplayName().color(team.getColor()).decorate(TextDecoration.BOLD),
                timeString.color(NamedTextColor.WHITE));

        audience.playSound(BingoSound.TASK_COMPLETED.sound());

        displayBonusTime = 4;

        scoreboard.updateTeamScores();
        session.gameDisplay.update(scoreboard);

		teamManager.getParticipants().forEach(a -> {
			if (a.sessionPlayer().isEmpty()) {
				return;
			}

			session.getGameManager().getRuntime().getClientManager().updateCard(a.sessionPlayer().get(), a.getCard().orElse(null));
		});


        participant.sessionPlayer().ifPresent(player -> {
            BingoReloaded.incrementPlayerStat(player, BingoStatType.TASKS);
        });

        boolean won = participant.getCard().isPresent() && participant.getCard().get().hasTeamWon(team);
        matchEvents.completed(participant, task, won ? MatchListener.Completion.GOAL : MatchListener.Completion.NORMAL);
        if (won) {
            bingo(team);
            return;
        }


        // Start death match when all tasks have been completed in lockout
        BingoTeam leadingTeam = teamManager.getActiveTeams().getLeadingTeam();
        if (leadingTeam == null) {
            return;
        }
        Optional<TaskCard> card = teamManager.getActiveTeams().getLeadingTeam().getCard();
        if (!(card.orElse(null) instanceof LockoutTaskCard lockoutCard)) {
            return;
        }

        if (teamManager.getActiveTeams().getTotalCompleteCount() == lockoutCard.size.fullCardSize) {
            startDeathMatch(5);
        }
    }

    public void onDeathmatchTaskComplete(BingoParticipant participant, GameTask deathMatchTask) {
        BingoTeam team = deathMatchTask.getCompletedByTeam().orElse(null);
        if (participant == null) {
            // I guess it was not actually completed?
            ConsoleMessenger.bug("Task not completed correctly...?", this);
            return;
        }

        if (team == null) {
            ConsoleMessenger.bug("Player " + participant.getName() + " completing Deathmatch task is not in a team?", this);
            return;
        }

        matchEvents.completed(participant, deathMatchTask, MatchListener.Completion.DEATHMATCH);
        bingo(team, MatchEndReason.DEATHMATCH);
    }

    public EventResult<?> handlePlayerFallDamage(PlayerHandle player) {

        BingoParticipant participant = getTeamManager().getPlayerAsParticipant(player);
        if (participant == null || participant.sessionPlayer().isEmpty()) {
            return EventResult.IGNORE;
        }

        if (!getTeamManager().getParticipants().contains(participant)) {
            return EventResult.IGNORE;
        }

        if (settings.effects().contains(EffectOptionFlags.NO_FALL_DAMAGE)) {
            return EventResult.CONSUME;
        } else {
            return EventResult.IGNORE;
        }
    }

    public EventResult<EventResults.PlayerDeathResult> handlePlayerDeath(PlayerHandle player, Collection<? extends StackHandle> droppedItems) {
        BingoParticipant participant = getTeamManager().getPlayerAsParticipant(player);
        if (participant == null || participant.sessionPlayer().isEmpty())
            return new EventResult<>(false, null);

        boolean keepInventory = false;
        if (settings.effects().contains(EffectOptionFlags.KEEP_INVENTORY)) {
            keepInventory = true;
        } else {
            for (StackHandle drop : droppedItems) {
                var data = drop.getStorage();
                if (data.getBoolean("kit_item", false)
                        || PlayerKit.CARD_ITEM.isCompareKeyEqual(drop)) {
                    drop.setAmount(0);
                }
            }
        }

        WorldPosition deathCoords = player.position();
        if (config.getOptionValue(BingoOptions.TELEPORT_AFTER_DEATH)) {
            Arrays.stream(BingoMessage.RESPAWN.convertForPlayer(player)).reduce(Component::append).ifPresent(hoverable -> {
                BingoPlayerSender.sendMessage(BingoMessage.createHoverCommandMessage(
                                Component.empty(),
                                hoverable,
                                null,
                                Component.empty(),
                                "/bingo back"),
                        player);
                respawnManager.addPlayer(player.uniqueId(), deathCoords);
            });
        }

        return EventResults.playerDeathResult(false, keepInventory);
    }

    public EventResult<EventResults.PlayerRespawnResult> handlePlayerRespawn(PlayerHandle player, boolean isBedSpawn, boolean isAnchorSpawn) {
        BingoParticipant participant = getTeamManager().getPlayerAsParticipant(player);
        if (participant == null || participant.sessionPlayer().isEmpty())
            return EventResults.playerRespawnResult(false, false, null);

        if (!(participant instanceof BingoPlayer bingoPlayer))
            return EventResults.playerRespawnResult(false, false, null);

        if (getFinishedTeams().containsKey(participant.getTeam())) {
            player.setGamemode(PlayerGamemode.SPECTATOR);
            return EventResults.playerRespawnResult(false, false, null);
        }

        if (!settings.effects().contains(EffectOptionFlags.KEEP_INVENTORY)) {
            returnCardToPlayer(settings.kit().getCardSlot(), bingoPlayer);
            bingoPlayer.giveKit(settings.kit());
        } else {
            bingoPlayer.giveEffects(settings.effects(), 0);
        }

        WorldPosition spawn = playerSpawnPoints.get(bingoPlayer.getId());
        if (isBedSpawn || isAnchorSpawn || spawn == null) {
            return EventResults.playerRespawnResult(false, false, null);
        }
        SafeDestinations safety = platform.safeDestinations();
        if (safety != null) {
            // The original surface may have been mined or built over during the match.
            spawn = safety.surface(spawn);
            if (spawn == null) return EventResults.playerRespawnResult(false, false, null);
            playerSpawnPoints.put(bingoPlayer.getId(), spawn);
        } else if (player.respawnPoint() != null) {
            return EventResults.playerRespawnResult(false, false, null);
        }
        player.setRespawnPoint(spawn, true);
        return EventResults.playerRespawnResult(false, true, spawn);
    }

    public void onStartingTimerFinished() {
        if (ended || gameStarted || worldsRetired) {
            return;
        }
        if (config.getOptionValue(BingoOptions.RESET_TIME_ON_GAME_START)) {
            WorldHandle world = session.getOverworld();
            if (world != null) {
                world.setTimeOfDay(0);
            }
        }
        matchEvents.started();
        timer.start();
        gameStarted = true;
        playSound(BingoSound.START_COUNTDOWN_FINISHED_1.sound());
        playSound(BingoSound.START_COUNTDOWN_FINISHED_2.sound());

        teamManager.getParticipants().forEach(p -> p.giveEffects(settings.effects(), config.getOptionValue(BingoOptions.GRACE_PERIOD)));
    }

    public void onCountdownTimerFinished() {
        endWithPotentialWinner(true);
    }

    public void endWithPotentialWinner(boolean canDeathmatch) {
        stop(canDeathmatch ? MatchEndReason.TIME_LIMIT : MatchEndReason.ADMIN_STOP);
    }

    public void stop(MatchEndReason reason) {
        if (ended) {
            return;
        }
        if (!getFinishedTeams().isEmpty()) {
            endWithFinishers(reason);
            return;
        }
        BingoTeam leadingTeam = getTeamManager().getActiveTeams().getLeadingTeam();

        Set<BingoTeam> tiedTeams = new HashSet<>();
        tiedTeams.add(leadingTeam);

        if (!settings.mode().canEndInDraw() || leadingTeam == null) {
            end(null, reason);
            return;
        }

        int leadingPoints = leadingTeam.getCompleteCount();
        for (BingoTeam team : getTeamManager().getActiveTeams()) {
            if (team.getCompleteCount() == leadingPoints) {
                tiedTeams.add(team);
            } else {
                team.outOfTheGame = true;
            }
        }

        // If only 1 team is "tied" for first place, make that team win the game
        if (tiedTeams.size() == 1) {
            bingo(leadingTeam, reason);
        } else if (reason == MatchEndReason.TIME_LIMIT) {
            startDeathMatch(5, true);
        } else {
            end(null, reason);
        }
    }

    public EventResult<?> handlePlayerMove(final PlayerHandle player, WorldPosition from, WorldPosition to) {
        if (gameStarted)
            return EventResult.IGNORE;

        BingoParticipant participant = teamManager.getPlayerAsParticipant(player);
        if (participant == null)
            return EventResult.IGNORE;

        return EventResult.CONSUME;
    }

    public EventResult<?> handlePlayerStackDamaged(PlayerHandle player, StackHandle item) {
        if (settings.effects().contains(EffectOptionFlags.NO_DURABILITY)) {
            // Only disable durability for tools and armor due to some advancements being dependent on durability
            // decreasing, for example "this boat has legs" https://bugs.mojang.com/browse/MC-183764
            if (item.isTool() || item.isArmor()) {
                return EventResult.CONSUME;
            }
        }

        return EventResult.IGNORE;
    }

    @Override
    public void setup() {
        start();
    }

    @Override
    public void end() {
        // Check leading team etc...
        endWithPotentialWinner(false);
    }

    @Override
    public EventResult<?> handlePlayerInteracted(PlayerHandle player, @Nullable StackHandle stack, InteractAction action) {
        BingoParticipant participant = getTeamManager().getPlayerAsParticipant(player);
        if (participant == null || participant.sessionPlayer().isEmpty())
            return EventResult.IGNORE;

        // Spectators should not be able to interact with custom items.
        if (participant.sessionPlayer().get().gamemode() == PlayerGamemode.SPECTATOR) {
            return EventResult.IGNORE;
        }

        if (stack == null || stack.type().isAir())
            return EventResult.IGNORE;

        if (!action.rightClick())
            return EventResult.IGNORE;

        GameItem gameItem = items.getItem(stack);

        if (gameItem != null) {
            if (!gameStarted)
                return EventResult.IGNORE;

            return gameItem.use(stack, participant, config);
        } else if (PlayerKit.CARD_ITEM.isCompareKeyEqual(stack) && !config.getOptionValue(BingoOptions.DISABLE_CARD_MENU_FROM_ITEM)) {
            // Only show item task as deathmatch tasks.
            if (deathMatchTask == null) {
                participant.showCard(null);
                return action.interactiveBlock() ? EventResult.CONSUME : EventResult.IGNORE;
            } else if (!(deathMatchTask.data() instanceof ItemTask itemTask)) {
                return EventResult.CONSUME;
            } else {
                participant.showCard(itemTask);
                return EventResult.CONSUME;
            }
        }

        return EventResult.IGNORE;
    }

    @Override
    public @NotNull BingoSession getSession() {
        return session;
    }

    // Take care of player effects =======================
    @Override
    public void handlePlayerJoinedSessionWorld(PlayerHandle player) {
        BingoParticipant participant = teamManager.getPlayerAsParticipant(player);
        if (session.hasPlayer(player)) {
            matchEvents.joined(player, participant == null || getFinishedTeams().containsKey(participant.getTeam()));
        }
        if (!(participant instanceof BingoPlayer bingoPlayer))
            return;

        if (getFinishedTeams().containsKey(participant.getTeam())) {
            player.setGamemode(PlayerGamemode.SPECTATOR);
            return;
        }
        bingoPlayer.giveEffects(settings.effects(), config.getOptionValue(BingoOptions.GRACE_PERIOD));
    }

    @Override
    public void handlePlayerLeftSessionWorld(PlayerHandle player) {
        BingoParticipant participant = teamManager.getPlayerAsParticipant(player);
        if (participant instanceof BingoPlayer bingoPlayer) {
            bingoPlayer.takeEffects(false);
        }
        checkRemainingTeams();
    }

    @Override
    public void handleSettingsUpdated(BingoSettings newSettings) {

    }

    @Override
    public void handleParticipantJoinedTeam(BingoEvents.TeamParticipantEvent event) {
        matchEvents.joinedTeam(event.participant());
        if (!(event.participant() instanceof BingoPlayer player))
            return;

        if (getFinishedTeams().containsKey(player.getTeam())) {
            player.sessionPlayer().ifPresent(handle -> handle.setGamemode(PlayerGamemode.SPECTATOR));
            return;
        }
        player.giveEffects(settings.effects(), config.getOptionValue(BingoOptions.GRACE_PERIOD));
    }

    @Override
    public void handleParticipantLeftTeam(BingoEvents.TeamParticipantEvent event) {
        matchEvents.leftTeam(event.participant(), event.team());
        if (event.participant() instanceof BingoPlayer player) {
            player.takeEffects(false);
        }
        if (requiresMultipleTeams() && !getFinishedTeams().isEmpty()) {
            // Switching teams emits a leave followed by a join in the same tick.
            platform.runTask(task -> checkRemainingTeams());
        }
    }

	@Override
	public boolean canViewCard() {
		return gameStarted;
	}

    public boolean useAdvancements() {
        return !(platform.areAdvancementsDisabled() || config.getOptionValue(BingoOptions.DISABLE_ADVANCEMENTS));
    }

    public boolean useStatistics() {
        return !config.getOptionValue(BingoOptions.DISABLE_STATISTICS);
    }
}
