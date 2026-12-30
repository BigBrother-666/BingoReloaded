package io.github.steaf23.bingoreloaded.matchlog;

import io.github.steaf23.bingoreloaded.gameloop.MatchEndReason;

import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static io.github.steaf23.bingoreloaded.matchlog.MatchEvent.*;

final class MatchLogFormatter {
    private final MatchLogOptions options;
    private final DateTimeFormatter local;

    MatchLogFormatter(MatchLogOptions options) {
        this.options = options;
        local = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss XXX", Locale.ROOT).withZone(options.zone());
    }

    String tr(String zh, String en) { return options.chinese() ? zh : en; }

    private static String duration(long s) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }

    private String stamp(Time time) {
        return "[" + local.format(time.local()) + "] [" + duration(time.seconds()) + "]";
    }

    String line(Time time, String zh, String en, String body) {
        return stamp(time) + " [" + tr(zh, en) + "]" + (body.isBlank() ? "" : " " + body) + "\n";
    }

    String teams(Collection<Team> teams) {
        return teams.isEmpty() ? tr("无", "None") : teams.stream().map(Team::name).collect(Collectors.joining(", "));
    }

    String task(Task t) {
        String type = switch (t.type()) {
            case "item" -> tr("物品", "Item");
            case "statistic" -> tr("统计", "Statistic");
            case "advancement" -> tr("进度", "Advancement");
            default -> t.type();
        };
        return (t.slot() > 0 ? "#" + t.slot() + " " : "") + t.name()
                + " [" + type + " " + t.key() + " ×" + t.amount() + "]";
    }

    private String tasks(List<Task> tasks) {
        return tasks.isEmpty() ? tr("无", "None") : tasks.stream().map(this::task).collect(Collectors.joining("\n    ", "\n    ", ""));
    }

    String count(int amount) { return tr("完成任务 ", "Tasks ") + amount; }

    private String score(int points, int lines) {
        return tr("队伍得分 ", "Team score ") + points + (lines < 0 ? "" : tr(" | 连线 ", " | Lines ") + lines);
    }

    private String goal(Created game) {
        return switch (game.mode()) {
            case "bingo" -> tr("连线 ", "Lines ") + game.goal() + tr(" | 完赛队数 ", " | Finish target ") + game.finishTarget();
            case "complete" -> count(game.goal());
            case "lockout" -> tr("抢占任务", "Lockout");
            case "hotswap" -> game.goal() > 0 ? count(game.goal()) : tr("限时积分", "Timed score");
            case "blitz" -> tr("生存时间 | 每项加时 ", "Survival | Bonus per task ") + duration(game.bonus());
            default -> game.mode();
        };
    }

    String header(String id, Time at, Created game) {
        var out = new StringBuilder("========== BingoReloaded ").append(tr("比赛日志", "Match log")).append(" #").append(id)
                .append(" ==========\n").append(tr("世界 ", "World ")).append(game.world())
                .append(tr(" | 模式 ", " | Mode ")).append(game.mode())
                .append(tr(" | 任务卡 ", " | Card ")).append(game.card()).append(" ").append(game.size()).append("×").append(game.size())
                .append(tr(" | 套装 ", " | Kit ")).append(game.kit())
                .append("\n").append(tr("目标 ", "Goal ")).append(goal(game))
                .append(tr(" | 时限 ", " | Time limit ")).append(game.limit() < 0 ? "∞" : duration(game.limit()))
                .append(tr(" | 时区 ", " | Time zone ")).append(options.zone()).append("\n")
                .append(tr("参赛人数 ", "Players ")).append(game.teams().stream().mapToInt(t -> t.members().size()).sum()).append("\n");
        for (Board board : game.teams()) {
            out.append(board.team().name()).append(" [").append(board.team().id()).append("]\n");
            for (Player p : board.members()) out.append("  ").append(p.name()).append(" ").append(p.id()).append("\n");
            if (options.tasks()) out.append("  ").append(tr("初始任务 ", "Initial tasks ")).append(tasks(board.remaining())).append("\n");
        }
        if (options.spectators()) {
            out.append(tr("初始旁观人数 ", "Initial spectators ")).append(game.spectators().size()).append("\n");
            for (Player p : game.spectators()) out.append("  ").append(p.name()).append(" ").append(p.id()).append("\n");
        }
        return out.append("\n").append(tr("----- 比赛过程 [本地时间] [比赛用时] -----", "----- Timeline [local time] [elapsed] -----"))
                .append("\n").append(line(at, "比赛创建", "Match created", tr("开局倒计时 ", "Countdown ") + duration(game.countdown()))).toString();
    }

    String completion(Time at, Completed c, int personal) {
        return line(at, c.deathmatch() ? "加赛任务完成" : "任务完成", c.deathmatch() ? "Deathmatch completed" : "Task completed",
                c.player().name() + " (" + c.team().name() + ") " + task(c.task()) + " | "
                        + count(personal) + " | " + score(c.score(), c.lines())
                        + (c.decisive() ? tr(" | 达成胜利条件", " | Goal reached") : ""));
    }

    String finish(Time at, Board board, int place) {
        return line(at, "队伍完赛", "Team finished", "#" + place + " " + board.team().name()
                + " | " + score(board.score(), board.lines()));
    }

    private String reason(MatchEndReason reason) {
        return switch (reason) {
            case GOAL -> tr("达到胜利条件", "Goal reached");
            case FINISH_TARGET -> tr("达到指定完赛队伍数量", "Finish target reached");
            case NO_CONTENDERS -> tr("已无在线未完赛队伍", "No more online contenders");
            case TIME_LIMIT -> tr("比赛时间到", "Time limit reached");
            case DEATHMATCH -> tr("加赛决出胜负", "Deathmatch won");
            case ADMIN_STOP -> tr("管理员结束比赛", "Stopped by administrator");
            case TOO_FEW_TEAMS -> tr("参赛队伍不足", "Too few teams");
            case SHUTDOWN -> tr("服务器或插件关闭", "Server or plugin stopped");
            case ERROR -> tr("比赛异常中止", "Match aborted due to error");
        };
    }

    String report(Time at, Ended end, MatchSummary summary) {
        var out = new StringBuilder(line(at, "比赛结束", "Match ended", reason(end.reason())))
                .append(tr("\n========== 比赛结算 ==========\n", "\n========== Results ==========\n"))
                .append(tr("开始时间 ", "Started ")).append(summary.started == null ? tr("未开始", "Not started") : stamp(summary.started))
                .append(tr("\n结束时间 ", "\nEnded ")).append(stamp(at))
                .append(tr("\n比赛用时 ", "\nElapsed ")).append(duration(at.seconds()))
                .append(tr("\n结束原因 ", "\nReason ")).append(reason(end.reason()))
                .append(tr("\n获胜队伍 ", "\nWinners ")).append(teams(summary.finishes.keySet()))
                .append(tr("\n\n----- 队伍排名（-- 表示无正式名次）-----\n", "\n\n----- Teams (-- unplaced) -----\n"));
        var boards = summary.boards.values().stream().sorted(Comparator
                .comparingInt((Board b) -> summary.finishes.containsKey(b.team()) ? summary.finishes.get(b.team()).place() : Integer.MAX_VALUE)
                .thenComparing(Comparator.comparingInt(Board::score).reversed())).toList();
        for (Board board : boards) {
            var finish = summary.finishes.get(board.team());
            out.append(finish == null ? "--" : "#" + finish.place()).append(" ").append(board.team().name())
                    .append(" | ").append(score(board.score(), board.lines()));
            if (finish != null) out.append(" | ").append(stamp(finish.time()));
            else if (summary.eliminated.contains(board.team())) out.append(tr(" | 已淘汰", " | Eliminated"));
            out.append("\n");
            if (options.tasks()) out.append(tr("  剩余可用任务 ", "  Remaining available tasks ")).append(tasks(board.remaining())).append("\n");
        }
        out.append(tr("\n----- 玩家排名与贡献 -----\n", "\n----- Player standings and contributions -----\n"));
        var standings = summary.standings();
        int finished = 0, withdrawn = 0, total = 0, max = 0;
        for (var entry : standings) {
            out.append(entry.finish == null ? "--" : "#" + entry.place()).append(" ").append(entry.player.name())
                    .append(" (").append(entry.team.name()).append(") | ").append(count(entry.tasks.size())).append(" | ");
            if (entry.finish != null) {
                finished++;
                out.append(tr("已完赛 ", "Finished ")).append(stamp(entry.finish.time()));
            } else if (entry.withdrawn != null) {
                withdrawn++;
                out.append(tr("已退赛 ", "Withdrew ")).append(stamp(entry.withdrawn));
            } else {
                out.append(tr("未完赛", "Unfinished"));
                if (entry.atExit != null) out.append(tr("（已离队）", " (left team)"));
            }
            out.append("\n");
            total += entry.tasks.size();
            max = Math.max(max, entry.tasks.size());
        }
        out.append(tr("\n----- 个人任务明细 -----\n", "\n----- Individual tasks -----\n"));
        for (var entry : standings) {
            out.append(entry.player.name()).append(" ").append(entry.player.id()).append("\n");
            for (var c : entry.tasks) {
                out.append("  ").append(stamp(c.time())).append(" ").append(c.event().team().name()).append(" ")
                        .append(c.event().deathmatch() ? tr("[加赛] ", "[Deathmatch] ") : "").append(task(c.event().task())).append("\n");
            }
            if (entry.tasks.isEmpty()) out.append(tr("  暂无完成记录\n", "  No tasks completed\n"));
            if (options.tasks() && entry.atExit != null) {
                out.append(tr("  离队时未完成任务 ", "  Remaining at exit ")).append(tasks(entry.atExit.remaining())).append("\n");
            }
        }
        out.append(tr("\n----- 比赛统计 -----\n参赛 ", "\n----- Statistics -----\nPlayers ")).append(standings.size())
                .append(tr(" | 完赛 ", " | Finished ")).append(finished)
                .append(tr(" | 未完赛 ", " | Unfinished ")).append(standings.size() - finished - withdrawn)
                .append(tr(" | 退赛 ", " | Withdrawn ")).append(withdrawn).append(" | ").append(count(total)).append("\n");
        if (options.spectators()) out.append(tr("纯旁观人数 ", "Spectators only ")).append(summary.viewers.size()).append(" ")
                .append(summary.viewers.values().stream().map(Player::name).collect(Collectors.joining(", "))).append("\n");
        if (!summary.finishes.isEmpty()) {
            var winner = summary.finishes.values().iterator().next();
            out.append(tr("最快完赛 ", "Fastest finish ")).append(winner.board().team().name()).append(" ")
                    .append(stamp(winner.time())).append("\n");
        }
        if (summary.first != null) {
            int best = max;
            out.append(tr("最多任务 ", "Most tasks ")).append(standings.stream().filter(e -> e.tasks.size() == best)
                    .map(e -> e.player.name()).collect(Collectors.joining(", "))).append(" (").append(best).append(")\n")
                    .append(tr("首个任务 ", "First task ")).append(summary.first.event().player().name()).append(" ")
                    .append(stamp(summary.first.time())).append(" ").append(task(summary.first.event().task())).append("\n");
        }
        return out.append("========================================\n").toString();
    }
}
