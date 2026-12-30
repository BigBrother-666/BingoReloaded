package io.github.steaf23.bingoreloaded.matchlog;

import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.gameloop.MatchListener;
import io.github.steaf23.bingoreloaded.gameloop.MatchListener.Completion;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataAccessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.github.steaf23.bingoreloaded.gameloop.MatchEndReason.*;
import static io.github.steaf23.bingoreloaded.matchlog.MatchEvent.*;
import static io.github.steaf23.bingoreloaded.matchlog.MatchEvent.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class MatchJournalTest {
    private final Player a = new Player(UUID.randomUUID(), "Alex");
    private final Player b = new Player(UUID.randomUUID(), "Bob");
    private final Player c = new Player(UUID.randomUUID(), "Charlie");
    private final Player viewer = new Player(UUID.randomUUID(), "Eve");
    private final Team red = new Team("red", "Red");
    private final Team blue = new Team("blue", "Blue");
    private final Task iron = new Task(1, "item", "minecraft:iron_ingot", "铁锭", 2);
    private final Task diamond = new Task(2, "item", "minecraft:diamond", "钻石", 1);
    private final Board first = new Board(red, List.of(a, b), 0, 0, List.of(iron, diamond));
    private final Board second = new Board(blue, List.of(c), 0, 0, List.of(iron, diamond));
    private final Created created = new Created("arena", "bingo", "normal", 3, "basic", 1, 2, 60, 0, 5,
            List.of(first, second), List.of(viewer));
    private final MatchLogOptions options = new MatchLogOptions(true, true, true, true, ZoneId.of("Asia/Shanghai"), 0, true);
    private final Instant origin = Instant.parse("2026-12-31T15:59:59Z");
    private final StringBuilder text = new StringBuilder();
    private final MatchLogWriter writer = new MatchLogWriter() {
        @Override public void append(String block) { text.append(block); }
        @Override public void discard() { text.setLength(0); }
    };
    private MatchJournal log = new MatchJournal("id", options, writer);

    private void at(int second, MatchEvent... events) throws IOException {
        for (var event : events) log.accept(new Time(origin.plusSeconds(second), second), event);
    }

    @Test void orderedMultiFinishSurvivesSpectatingLeavingAndRepeatedEnd() throws IOException {
        var redResult = new Board(red, List.of(a, b), 1, 1, List.of(diamond));
        var blueResult = new Board(blue, List.of(c), 1, 1, List.of(iron));
        at(0, created, new Started());
        at(1, new Completed(a, red, iron, 1, 1, Completion.GOAL), new Finished(redResult, 1, List.of(a, b)),
                new LeftTeam(a, first), new Presence(a, WITHDRAW, null), new Presence(a, LEAVE, null));
        at(3, new Completed(c, blue, diamond, 1, 1, Completion.GOAL), new Finished(blueResult, 2, List.of(c)),
                new Ended(FINISH_TARGET, red, List.of(blueResult)), new Ended(ADMIN_STOP, null, List.of()));
        String report = text.toString();
        assertTrue(report.contains("[2027-01-01 00:00:00 +08:00] [00:00:01] [任务完成]"));
        assertTrue(report.indexOf("[任务完成]") < report.indexOf("[队伍完赛]"));
        assertTrue(report.contains("达成胜利条件"));
        assertTrue(report.contains("获胜队伍 Red, Blue"));
        assertTrue(report.contains("#1 Alex (Red) | 完成任务 1 | 已完赛"));
        assertTrue(report.contains("#1 Bob (Red) | 完成任务 0 | 已完赛"));
        assertTrue(report.contains("#2 Charlie (Blue)"));
        assertTrue(report.contains("纯旁观人数 1 Eve"));
        assertFalse(report.contains("主动退赛"));
        assertEquals(1, report.lines().filter(s -> s.contains("[比赛结束]")).count());
    }

    @Test void onlyExplicitWithdrawalCountsAndHistorySurvivesEmptyTeam() throws IOException {
        at(0, created, new Started());
        at(1, new Presence(a, DISCONNECT, null), new Presence(a, ENTER, null),
                new LeftTeam(b, new Board(red, List.of(a), 0, 0, List.of(iron, diamond))), new Presence(b, JOIN_TEAM, blue),
                new Completed(a, red, iron, 1, 0, Completion.NORMAL), new LeftTeam(a, new Board(red, List.of(), 1, 0, List.of(diamond))),
                new Presence(a, WITHDRAW, null), new Presence(a, LEAVE, null),
                new Presence(viewer, LEAVE, null), new Presence(viewer, SPECTATE, null));
        at(10, new Ended(ADMIN_STOP, null, List.of(new Board(blue, List.of(b, c), 0, 0, List.of(iron)))));
        String report = text.toString();
        for (String label : List.of("玩家掉线", "玩家重连", "切换队伍", "主动退赛", "加入旁观"))
            assertEquals(1, report.lines().filter(s -> s.contains("[" + label + "]")).count(), label);
        assertTrue(report.contains("-- Alex (Red) | 完成任务 1 | 已退赛"));
        assertTrue(report.contains("离队时未完成任务 \n    #2 钻石"));
        assertTrue(report.contains("-- Red | 队伍得分 1"));
        assertTrue(report.contains("-- Bob (Blue) | 完成任务 0 | 未完赛"));
        assertTrue(report.contains("获胜队伍 无"));
        assertTrue(report.contains("参赛 3 | 完赛 0 | 未完赛 2 | 退赛 1"));
        assertTrue(report.contains("纯旁观人数 1 Eve"));
    }

    @Test void overtimeAndRotationsKeepOriginalTasksAndSingleWinner() throws IOException {
        log = new MatchJournal("id", new MatchLogOptions(false, false, false, true, ZoneId.of("UTC"), 0, false), writer);
        at(0, new Created("world", "hotswap", "card", 3, "basic", 0, 1, 60, 0, 5, List.of(first, second), List.of()),
                new Started(), new Presence(viewer, SPECTATE, null), new Presence(a, DISCONNECT, null), new Presence(a, ENTER, null));
        at(5, new Completed(a, red, iron, 1, -1, Completion.NORMAL), new Replaced(iron, diamond));
        at(60, new Deathmatch(true, List.of(red, blue)));
        at(65, new Revealed(diamond));
        at(70, new Completed(c, blue, diamond, 0, -1, Completion.DEATHMATCH), new Ended(DEATHMATCH, blue, List.of(first, second)));
        String report = text.toString();
        assertTrue(report.contains("Task replaced"));
        assertTrue(report.contains("minecraft:iron_ingot"));
        assertTrue(report.contains("[00:01:10] [Deathmatch completed]"));
        assertTrue(report.contains("#1 Charlie (Blue)"));
        assertTrue(report.contains("Winners Blue"));
        for (String hidden : List.of("Eve", "Disconnected", "Reconnected", "Initial tasks", "Remaining available tasks"))
            assertFalse(report.contains(hidden));
    }

    @Test void fileWritesAreIsolatedFlushedAndCancelledSelectively(@TempDir Path data) throws IOException {
        var warnings = new ArrayList<String>();
        var t = new Time(origin, 0);
        var expire = new MatchLogOptions(true, true, true, false, ZoneId.of("UTC"), 1, false);
        var folder = Files.createDirectories(data.resolve("match-logs/2026/12"));
        var old = Files.createFile(folder.resolve("2026-12-01_20-30-10_world_abcdef123456.log"));
        var other = Files.createFile(folder.resolve("notes.log"));
        for (Path file : List.of(old, other)) Files.setLastModifiedTime(file, FileTime.from(Instant.EPOCH));
        try (var service = new MatchLogService(data, warnings::add)) {
            var active = service.create("world/a", options, origin);
            var cancelled = service.create("world/a", expire, origin);
            var parallel = service.create("world/a", options, origin);
            active.accept(t, created);
            cancelled.accept(t, created);
            parallel.accept(t, created);
            cancelled.accept(t, new Ended(SHUTDOWN, null, List.of()));
            active.accept(t, new Started());
            active.accept(t, new Ended(TIME_LIMIT, null, List.of()));
            parallel.accept(t, new Ended(SHUTDOWN, null, List.of()));
        }
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertFalse(Files.exists(old));
        assertTrue(Files.exists(other));
        try (var paths = Files.list(folder)) {
            var logs = paths.filter(p -> p.getFileName().toString().contains("world_a")).toList();
            assertEquals(2, logs.size());
            var one = Files.readString(logs.getFirst());
            var two = Files.readString(logs.getLast());
            assertNotEquals(one.contains("比赛时间到"), two.contains("比赛时间到"));
            assertNotEquals(one.contains("未开始"), two.contains("未开始"));
            assertTrue(one.contains("比赛结算") && two.contains("比赛结算"));
        }
    }

    @Test void diskFailureDoesNotEscapeOrFloodConsole(@TempDir Path data) throws IOException {
        Files.createFile(data.resolve("match-logs"));
        var warnings = new ArrayList<String>();
        try (var service = new MatchLogService(data, warnings::add)) {
            var stream = service.create("arena", options, origin);
            var at = new Time(origin, 0);
            stream.accept(at, created);
            stream.accept(at, new Started());
            stream.accept(at, new Ended(TOO_FEW_TEAMS, null, List.of()));
        }
        assertEquals(1, warnings.size());
    }

    @Test void blitzTimeoutIsNotACancellationOrAutomaticWin() throws IOException {
        log = new MatchJournal("blitz", new MatchLogOptions(true, true, true, false, ZoneId.of("UTC"), 0, false), writer);
        at(0, new Created("arena", "blitz", "normal", 3, "basic", 0, 1, 60, 10, 5,
                List.of(first), List.of()), new Started());
        at(5, new Completed(a, red, iron, 1, -1, Completion.NORMAL));
        at(70, new Ended(TIME_LIMIT, null, List.of(new Board(red, List.of(a, b), 1, -1, List.of(diamond)))));
        assertTrue(text.toString().contains("Winners None"));
        assertTrue(text.toString().contains("Elapsed 00:01:10"));
        assertTrue(text.toString().contains("Bonus per task 00:00:10"));
        assertTrue(text.toString().contains("Unfinished 2"));
    }

    @Test void shutdownPreservesPreviouslyFinishedPlayersButDoesNotAwardMorePlaces() throws IOException {
        at(0, created, new Started());
        at(1, new Finished(first, 1, List.of(a, b)), new Presence(a, DISCONNECT, null));
        at(2, new Presence(a, SPECTATE, null), new Ended(SHUTDOWN, null, List.of(second)));
        assertTrue(text.toString().contains("获胜队伍 Red\n"));
        assertTrue(text.toString().contains("参赛 3 | 完赛 2 | 未完赛 1 | 退赛 0"));
        assertFalse(text.toString().contains("#2 Charlie"));
    }

    @Test void configDefaultsFallbackAndReload(@TempDir Path dataFolder) {
        var data = new TagDataAccessor(null, "config", false) {
            @Override public void load() {}
            @Override public void saveChanges() {}
        };
        var config = new BingoConfigurationData(data);
        var warnings = new ArrayList<String>();
        var before = MatchLogOptions.read(config, warnings::add);
        assertTrue(config.getOptionValue(BingoOptions.MATCH_LOG_ENABLED));
        assertFalse(before.chinese());
        data.setString("language", "zh_cn.yml");
        data.setString("match-logs.timezone", "invalid");
        data.setBoolean("match-logs.enabled", false);
        config.reload();
        var after = MatchLogOptions.read(config, warnings::add);
        assertTrue(after.chinese());
        assertFalse(config.getOptionValue(BingoOptions.MATCH_LOG_ENABLED));
        assertEquals(ZoneId.systemDefault(), after.zone());
        try (var service = new MatchLogService(dataFolder, warnings::add)) {
            assertSame(MatchListener.NONE, service.open(config, null, "world", 1, 5));
        }
        assertFalse(Files.exists(dataFolder.resolve("match-logs")));
        assertEquals(1, warnings.size());
    }
}
