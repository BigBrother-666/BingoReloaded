package io.github.steaf23.bingoreloaded.matchlog;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static io.github.steaf23.bingoreloaded.matchlog.MatchEvent.*;

final class MatchJournal {
    private final String id;
    private final MatchLogOptions options;
    private final MatchLogWriter writer;
    private final MatchLogFormatter fmt;
    private final MatchSummary summary = new MatchSummary();
    private final Set<UUID> spectators = new HashSet<>();
    private final Set<UUID> disconnected = new HashSet<>();
    private boolean ended;

    MatchJournal(String id, MatchLogOptions options, MatchLogWriter writer) {
        this.id = id;
        this.options = options;
        this.writer = writer;
        fmt = new MatchLogFormatter(options);
    }

    void accept(Time at, MatchEvent event) throws IOException {
        if (ended) return;
        String text = switch (event) {
            case Created start -> {
                start.teams().forEach(summary::board);
                for (var p : start.spectators()) {
                    spectators.add(p.id());
                    summary.viewers.put(p.id(), p);
                }
                yield fmt.header(id, at, start);
            }
            case Started ignored -> {
                summary.started = at;
                yield fmt.line(at, "比赛开始", "Match started", "");
            }
            case Presence presence -> presence(at, presence);
            case LeftTeam left -> {
                var entry = summary.players.get(left.player().id());
                if (entry == null || entry.finish != null) yield "";
                summary.board(left.previous());
                entry.atExit = left.previous();
                yield fmt.line(at, "离开队伍", "Left team", left.player().name() + " (" + entry.team.name() + ")");
            }
            case Completed task -> fmt.completion(at, task, summary.complete(at, task));
            case Replaced swap -> fmt.line(at, "任务更换", "Task replaced",
                    fmt.task(swap.oldTask()) + " -> " + fmt.task(swap.newTask()));
            case Eliminated out -> {
                summary.eliminated.add(out.team());
                yield fmt.line(at, "队伍淘汰", "Eliminated", out.team().name());
            }
            case Deathmatch dm -> fmt.line(at, "进入加赛", "Deathmatch",
                    (dm.timeExpired() ? fmt.tr("时间到，平分", "Tied at timeout") : fmt.tr("任务已全部完成", "Card exhausted"))
                            + " | " + fmt.teams(dm.contenders()));
            case Revealed reveal -> fmt.line(at, "加赛任务", "Deathmatch task", fmt.task(reveal.task()));
            case Finished result -> {
                if (summary.finishes.containsKey(result.board().team())) yield "";
                summary.finish(result.board(), at, result.place());
                StringBuilder lines = new StringBuilder(fmt.finish(at, result.board(), result.place()));
                for (var p : result.spectators()) {
                    if (spectators.add(p.id()) && options.spectators())
                        lines.append(fmt.line(at, "完赛后旁观", "Spectating after finish", p.name()));
                }
                yield lines.toString();
            }
            case Ended end -> {
                ended = true;
                if (end.reason().interrupted() && !options.cancelled()) {
                    writer.discard();
                    yield "";
                }
                end.boards().forEach(summary::board);
                String finish = "";
                if (end.winner() != null && summary.finishes.isEmpty()) {
                    Board winner = summary.boards.get(end.winner());
                    if (winner != null) {
                        summary.finish(winner, at, 1);
                        finish = fmt.finish(at, winner, 1);
                    }
                }
                yield finish + fmt.report(at, end, summary);
            }
        };
        if (!text.isEmpty()) writer.append(text);
    }

    private String presence(Time at, Presence event) {
        Player p = event.player();
        UUID key = p.id();
        var entry = summary.players.get(key);
        String who = p.name() + (entry == null ? "" : " (" + entry.team.name() + ")");
        return switch (event.action()) {
            case JOIN_TEAM -> {
                boolean switched = entry != null && entry.withdrawn == null && !entry.team.equals(event.team());
                summary.assign(p, event.team());
                spectators.remove(key);
                yield fmt.line(at, switched ? "切换队伍" : "加入队伍", switched ? "Changed team" : "Joined team",
                        who + " -> " + event.team().name());
            }
            case WITHDRAW -> {
                if (entry == null || entry.finish != null || entry.withdrawn != null) yield "";
                entry.withdrawn = at;
                spectators.add(key);
                yield fmt.line(at, "主动退赛", "Withdrew", who + " | " + fmt.count(entry.tasks.size()))
                        + (options.spectators() ? fmt.line(at, "进入旁观", "Started spectating", p.name()) : "");
            }
            case LEAVE, DISCONNECT -> {
                boolean watching = spectators.remove(key);
                if (event.action() == Action.DISCONNECT) {
                    disconnected.add(key);
                    if (!options.connections() || (entry == null && !options.spectators())) yield "";
                    yield fmt.line(at, "玩家掉线", "Disconnected", who);
                }
                if (watching || entry == null)
                    yield options.spectators() ? fmt.line(at, "离开旁观", "Stopped spectating", who) : "";
                yield fmt.line(at, "离开赛场", "Left match world", who);
            }
            case ENTER, SPECTATE -> {
                boolean reconnected = disconnected.remove(key);
                boolean watching = event.action() == Action.SPECTATE;
                if (watching && !options.spectators() && entry == null) yield "";
                String joined = reconnected && options.connections() ? fmt.line(at, "玩家重连", "Reconnected", who) : "";
                if (watching) {
                    if (entry == null) summary.viewers.put(key, p);
                    yield joined + (spectators.add(key) && options.spectators()
                            ? fmt.line(at, "加入旁观", "Joined as spectator", p.name() + " " + p.id()) : "");
                }
                if (reconnected) yield joined;
                yield fmt.line(at, "返回赛场", "Returned to match", who);
            }
        };
    }
}
