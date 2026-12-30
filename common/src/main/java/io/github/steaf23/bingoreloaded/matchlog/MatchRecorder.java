package io.github.steaf23.bingoreloaded.matchlog;

import io.github.steaf23.bingoreloaded.cards.BingoTaskCard;
import io.github.steaf23.bingoreloaded.cards.TaskCard;
import io.github.steaf23.bingoreloaded.gameloop.MatchEndReason;
import io.github.steaf23.bingoreloaded.gameloop.MatchListener;
import io.github.steaf23.bingoreloaded.gameloop.phase.BingoGame;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.tasks.GameTask;
import io.github.steaf23.bingoreloaded.tasks.data.AdvancementTask;
import io.github.steaf23.bingoreloaded.tasks.data.ItemTask;
import io.github.steaf23.bingoreloaded.tasks.data.StatisticTask;
import io.github.steaf23.bingoreloaded.util.timer.CountdownTimer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.steaf23.bingoreloaded.matchlog.MatchEvent.*;

/** The only adapter that reads live game objects. Snapshot before teams, cards or worlds can change. */
final class MatchRecorder implements MatchListener {
    private final BingoGame game;
    private final MatchLogOptions options;
    private final BiConsumer<Time, MatchEvent> sink;
    private final Consumer<String> warn;
    private boolean closed;
    private long overtimeStart;
    private boolean overtime;

    MatchRecorder(BingoGame game, MatchLogOptions options, BiConsumer<Time, MatchEvent> sink, Consumer<String> warn) {
        this.game = game;
        this.options = options;
        this.sink = sink;
        this.warn = warn;
    }

    private void emit(Supplier<MatchEvent> snapshot) {
        if (closed) return;
        try {
            long elapsed = game.getGameTimePassed();
            if (overtime) elapsed += TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - overtimeStart);
            sink.accept(new Time(Instant.now(), elapsed), snapshot.get());
        } catch (RuntimeException e) {
            warn.accept("Could not capture match event: " + e);
        }
    }

    void created(String world, int target, int countdown) {
        emit(() -> {
            var s = game.getSettings();
            String mode = s.mode().configName();
            int goal = switch (mode) {
                case "bingo" -> s.bingoLinesToWin();
                case "complete" -> Math.min(s.completeGoal(), s.size().fullCardSize);
                case "hotswap" -> s.useScoreAsWinCondition() ? s.hotswapGoal() : 0;
                default -> 0;
            };
            var viewers = options.spectators() ? game.getSession().getPlayersInWorld().stream()
                    .filter(p -> game.getTeamManager().getPlayerAsParticipant(p) == null)
                    .map(MatchRecorder::player).sorted(Comparator.comparing(Player::name)).toList() : List.<Player>of();
            return new Created(world, mode, s.cardName(), s.size().size, s.kit().configName, goal, target,
                    game.getTimer() instanceof CountdownTimer timer ? timer.getStartTime() : -1,
                    mode.equals("blitz") ? s.blitzBonusDuration() * 10 : 0, countdown, boards(), viewers);
        });
    }

    @Override public void started() { emit(Started::new); }

    @Override public void joined(PlayerHandle p, boolean spectator) {
        emit(() -> new Presence(player(p), spectator ? Action.SPECTATE : Action.ENTER, null));
    }

    @Override public void left(PlayerHandle p, boolean disconnected) {
        emit(() -> new Presence(player(p), disconnected ? Action.DISCONNECT : Action.LEAVE, null));
    }

    @Override public void joinedTeam(BingoParticipant p) {
        emit(() -> new Presence(player(p), Action.JOIN_TEAM, team(p.getTeam())));
    }

    @Override public void leftTeam(BingoParticipant p, BingoTeam previous) {
        if (previous != null) emit(() -> new LeftTeam(player(p), board(previous)));
    }

    @Override public void withdrew(PlayerHandle p) {
        emit(() -> new Presence(player(p), Action.WITHDRAW, null));
    }

    @Override public void completed(BingoParticipant p, GameTask task, Completion completion) {
        emit(() -> {
            var team = task.getCompletedByTeam().orElseThrow();
            var card = team.getCard().orElseThrow();
            int slot = completion == Completion.DEATHMATCH ? 0 : card.getTasks().indexOf(task) + 1;
            return new Completed(player(p), team(team), task(task, slot), card.getCompleteCount(team),
                    lines(card, team), completion);
        });
    }

    @Override public void replaced(int index, GameTask oldTask, GameTask newTask) {
        emit(() -> new Replaced(task(oldTask, index + 1), task(newTask, index + 1)));
    }

    @Override public void eliminated(BingoTeam team) {
        emit(() -> new Eliminated(team(team)));
    }

    @Override public void deathmatch(boolean timeExpired) {
        if (timeExpired && !overtime) {
            overtime = true;
            overtimeStart = System.nanoTime();
        }
        emit(() -> new Deathmatch(timeExpired, game.getTeamManager().getActiveTeams().getTeams().stream()
                .filter(t -> !t.outOfTheGame && !t.getMembers().isEmpty()).map(MatchRecorder::team).toList()));
    }

    @Override public void revealed(GameTask task) { emit(() -> new Revealed(task(task, 0))); }

    @Override public void finished(BingoTeam team, int place) {
        emit(() -> new Finished(board(team), place, team.getMembers().stream()
                .filter(p -> p.sessionPlayer().isPresent()).map(MatchRecorder::player).toList()));
    }

    @Override public void ended(MatchEndReason reason, BingoTeam winner) {
        emit(() -> new Ended(reason, winner == null ? null : team(winner), boards()));
        closed = true;
    }

    private List<Board> boards() {
        return game.getTeamManager().getActiveTeams().getTeams().stream()
                .filter(t -> !t.getMembers().isEmpty())
                .sorted(Comparator.comparing(BingoTeam::getIdentifier)).map(this::board).toList();
    }

    private Board board(BingoTeam team) {
        var members = team.getMembers().stream().map(MatchRecorder::player).sorted(Comparator.comparing(Player::name)).toList();
        var card = team.getCard().orElse(null);
        var remaining = new ArrayList<Task>();
        if (options.tasks() && card != null) {
            int slot = 0;
            for (GameTask t : card.getTasks()) {
                slot++;
                if (!t.isCompleted() && !t.isVoided()) remaining.add(task(t, slot));
            }
        }
        return new Board(team(team), members, card == null ? 0 : card.getCompleteCount(team), lines(card, team), remaining);
    }

    private static int lines(TaskCard card, BingoTeam team) {
        return card instanceof BingoTaskCard bingo ? bingo.completedLines(team) : -1;
    }

    private static Player player(PlayerHandle p) { return new Player(p.uniqueId(), p.playerName()); }
    private static Player player(BingoParticipant p) { return new Player(p.getId(), p.getName()); }

    private static Team team(BingoTeam team) {
        String name = plain(team.getName());
        return new Team(team.getIdentifier(), name.isBlank() ? team.getIdentifier() : name);
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component).replaceAll("\\R", " ");
    }

    private static Task task(GameTask task, int slot) {
        var data = task.data();
        String key = switch (data) {
            case ItemTask item -> item.itemType().key().asString();
            case AdvancementTask adv -> adv.advancement() == null ? "?" : adv.advancement().key().asString();
            case StatisticTask stat -> {
                var s = stat.statistic();
                yield s.statisticType().key().asString()
                        + (s.hasEntity() ? "/" + s.entityType().key().asString() : "")
                        + (s.hasItemType() ? "/" + s.itemType().key().asString() : "");
            }
            default -> data.getType().id;
        };
        String name = plain(data.getName());
        if (data instanceof ItemTask) {
            // Vanilla item names are client translation keys. Avoid printing the same key and amount twice.
            name = key.substring(key.indexOf(':') + 1).replace('_', ' ');
        }
        return new Task(slot, data.getType().id, key, name, data.getRequiredAmount());
    }
}
