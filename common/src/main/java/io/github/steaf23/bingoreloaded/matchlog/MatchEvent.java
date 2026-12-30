package io.github.steaf23.bingoreloaded.matchlog;

import io.github.steaf23.bingoreloaded.gameloop.MatchEndReason;
import io.github.steaf23.bingoreloaded.gameloop.MatchListener.Completion;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Only immutable values cross the game / writer thread boundary. */
sealed interface MatchEvent {
    record Time(Instant local, long seconds) {}
    record Player(UUID id, String name) {}
    record Team(String id, String name) {}
    record Task(int slot, String type, String key, String name, int amount) {}
    record Board(Team team, List<Player> members, int score, int lines, List<Task> remaining) {
        public Board {
            members = List.copyOf(members);
            remaining = List.copyOf(remaining);
        }
    }

    record Created(String world, String mode, String card, int size, String kit, int goal, int finishTarget,
                   long limit, int bonus, int countdown, List<Board> teams, List<Player> spectators) implements MatchEvent {
        public Created {
            teams = List.copyOf(teams);
            spectators = List.copyOf(spectators);
        }
    }
    record Started() implements MatchEvent {}
    enum Action { ENTER, SPECTATE, LEAVE, DISCONNECT, JOIN_TEAM, WITHDRAW }
    record LeftTeam(Player player, Board previous) implements MatchEvent {}
    record Presence(Player player, Action action, Team team) implements MatchEvent {}
    record Completed(Player player, Team team, Task task, int score, int lines, Completion completion) implements MatchEvent {
        boolean deathmatch() { return completion == Completion.DEATHMATCH; }
        boolean decisive() { return completion != Completion.NORMAL; }
    }
    record Replaced(Task oldTask, Task newTask) implements MatchEvent {}
    record Eliminated(Team team) implements MatchEvent {}
    record Deathmatch(boolean timeExpired, List<Team> contenders) implements MatchEvent {
        public Deathmatch { contenders = List.copyOf(contenders); }
    }
    record Revealed(Task task) implements MatchEvent {}
    record Finished(Board board, int place, List<Player> spectators) implements MatchEvent {
        public Finished { spectators = List.copyOf(spectators); }
    }
    record Ended(MatchEndReason reason, Team winner, List<Board> boards) implements MatchEvent {
        public Ended { boards = List.copyOf(boards); }
    }
}
