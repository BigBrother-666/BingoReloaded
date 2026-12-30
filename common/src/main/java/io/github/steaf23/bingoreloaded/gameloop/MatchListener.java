package io.github.steaf23.bingoreloaded.gameloop;

import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.tasks.GameTask;
import org.jetbrains.annotations.Nullable;

/** Game-thread notifications. Implementations must not change the outcome of the match. */
public interface MatchListener {
    MatchListener NONE = new MatchListener() {};
    enum Completion { NORMAL, GOAL, DEATHMATCH }

    default void started() {}
    default void joined(PlayerHandle player, boolean spectator) {}
    default void left(PlayerHandle player, boolean disconnected) {}
    default void joinedTeam(BingoParticipant player) {}
    default void leftTeam(BingoParticipant player, @Nullable BingoTeam previous) {}
    default void withdrew(PlayerHandle player) {}
    default void completed(BingoParticipant player, GameTask task, Completion completion) {}
    default void replaced(int slot, GameTask previous, GameTask next) {}
    default void eliminated(BingoTeam team) {}
    default void deathmatch(boolean timeExpired) {}
    default void revealed(GameTask task) {}
    default void finished(BingoTeam team, int place) {}
    default void ended(MatchEndReason reason, @Nullable BingoTeam winner) {}
}
