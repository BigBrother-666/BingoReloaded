package io.github.steaf23.bingoreloaded.gameloop;

public enum MatchEndReason {
    GOAL, FINISH_TARGET, NO_CONTENDERS, TIME_LIMIT, DEATHMATCH,
    ADMIN_STOP, TOO_FEW_TEAMS, SHUTDOWN, ERROR;

    public boolean interrupted() {
        return this == ADMIN_STOP || this == TOO_FEW_TEAMS || this == SHUTDOWN || this == ERROR;
    }
}
