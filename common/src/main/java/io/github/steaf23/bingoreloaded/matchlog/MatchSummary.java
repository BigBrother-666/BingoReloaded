package io.github.steaf23.bingoreloaded.matchlog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.github.steaf23.bingoreloaded.matchlog.MatchEvent.*;

/** Writer-thread state. Keep official finish order and roster separate from subsequent presence changes. */
final class MatchSummary {
    record Contribution(Time time, Completed event) {}
    record Finish(int place, Time time, Board board) {}

    static final class Entry {
        final Player player;
        final List<Contribution> tasks = new ArrayList<>();
        Team team;
        Finish finish;
        Time withdrawn;
        Board atExit;

        Entry(Player player) { this.player = player; }

        int place() { return finish == null ? Integer.MAX_VALUE : finish.place(); }
    }

    final Map<UUID, Entry> players = new LinkedHashMap<>();
    final Map<UUID, Player> viewers = new LinkedHashMap<>();
    final Map<Team, Board> boards = new LinkedHashMap<>();
    final Map<Team, Finish> finishes = new LinkedHashMap<>();
    final Set<Team> eliminated = new HashSet<>();
    Contribution first;
    Time started;

    Entry assign(Player player, Team team) {
        viewers.remove(player.id());
        Entry entry = players.computeIfAbsent(player.id(), id -> new Entry(player));
        if (entry.finish == null) {
            entry.team = team;
            entry.atExit = null;
            entry.withdrawn = null;
        }
        return entry;
    }

    void board(Board board) {
        if (finishes.containsKey(board.team())) return;
        boards.put(board.team(), board);
        for (Player p : board.members()) assign(p, board.team());
    }

    void finish(Board board, Time time, int place) {
        if (finishes.containsKey(board.team())) return;
        board(board);
        Finish result = new Finish(place, time, board);
        finishes.put(board.team(), result);
        for (Player p : board.members()) {
            Entry entry = players.get(p.id());
            if (entry.finish == null) entry.finish = result;
        }
    }

    int complete(Time time, Completed task) {
        Entry entry = assign(task.player(), task.team());
        var item = new Contribution(time, task);
        if (first == null) first = item;
        entry.tasks.add(item);
        return entry.tasks.size();
    }

    List<Entry> standings() {
        return players.values().stream().sorted(Comparator.comparingInt(Entry::place)
                .thenComparing(e -> e.withdrawn != null || e.atExit != null)
                .thenComparing(e -> -e.tasks.size()).thenComparing(e -> e.player.name())).toList();
    }
}
