package io.github.steaf23.bingoreloaded.data.config;

import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataAccessor;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BingoConfigurationDataTest {
    private final TestConfig source = new TestConfig();
    private final BingoConfigurationData config = new BingoConfigurationData(source);

    @Test
    void commandRestrictionsAreDisabledByDefaultAndReloadTogether() {
        assertFalse(config.getOptionValue(BingoOptions.COMMAND_RESTRICTIONS));
        assertFalse(config.getOptionValue(BingoOptions.RESTRICT_SPECTATORS));
        source.setBoolean("commandRestrictions.enabled", true);
        source.setBoolean("commandRestrictions.restrictSpectators", true);
        source.setList("commandRestrictions.blockedCommands", TagDataType.STRING, List.of("home"));
        assertTrue(config.reload().isEmpty());
        assertTrue(config.getOptionValue(BingoOptions.COMMAND_RESTRICTIONS));
        assertTrue(config.getOptionValue(BingoOptions.RESTRICT_SPECTATORS));
        assertTrue(config.getOptionValue(BingoOptions.BLOCKED_COMMANDS).matches("/home base"));

        source.setList("commandRestrictions.blockedCommands", TagDataType.STRING, List.of("warp"));
        assertTrue(config.reload().isEmpty());
        assertFalse(config.getOptionValue(BingoOptions.BLOCKED_COMMANDS).matches("/home"));
        assertTrue(config.getOptionValue(BingoOptions.BLOCKED_COMMANDS).matches("/warp"));
    }

    @Test
    void lobbyProtectionAndStartTimeCanBeConfiguredIndependentlyOnReload() {
        var protections = List.of(BingoOptions.PREGAME_PROTECTION, BingoOptions.PREVENT_HOSTILE_SPAWNING,
                BingoOptions.PREVENT_MOB_TARGETING, BingoOptions.PREVENT_PLAYER_DAMAGE,
                BingoOptions.PREVENT_MOB_GRIEFING, BingoOptions.PREVENT_BLOCK_INTERACTIONS,
                BingoOptions.PROTECT_POST_GAME);
        for (var option : protections) {
            assertTrue(config.getOptionValue(option));
            assertSame(option, config.getOptionFromName(option.getConfigName()).orElseThrow());
        }
        assertTrue(config.getOptionValue(BingoOptions.RESET_TIME_ON_GAME_START));
        source.setBoolean("pregameProtection.preventBlockInteractions", false);
        source.setBoolean("resetTimeOnGameStart", false);
        assertTrue(config.reload().isEmpty());
        assertFalse(config.getOptionValue(BingoOptions.PREVENT_BLOCK_INTERACTIONS));
        assertTrue(config.getOptionValue(BingoOptions.PREVENT_HOSTILE_SPAWNING));
        assertFalse(config.getOptionValue(BingoOptions.RESET_TIME_ON_GAME_START));

        for (var option : protections) {
            assertTrue(config.setOptionValueFromString(option, "false"));
        }
        source.setBoolean("resetTimeOnGameStart", true);
        assertTrue(config.reload().isEmpty());
        assertTrue(config.getOptionValue(BingoOptions.RESET_TIME_ON_GAME_START));
        for (var option : protections) assertFalse(config.getOptionValue(option));
    }

    @Test
    void readsLineGoalAndFiltersVoteChoicesIndependently() {
        var goal = BingoOptions.BINGO_LINES_TO_WIN;
        assertEquals(1, config.getOptionValue(goal));
        assertTrue(config.getOptionValue(BingoOptions.VOTE_LIST).isEmpty());
        source.setInt("bingoLinesToWin", 3);
        source.setList("voteList.bingolines", TagDataType.STRING, List.of("3", "2", "3", "0", "13", "-1", "x", "12"));
        config.reload();
        assertEquals(3, config.getOptionValue(goal));
        var votes = config.getOptionValue(BingoOptions.VOTE_LIST);
        assertFalse(votes.isEmpty());
        assertEquals(List.of("3", "2", "12"), votes.bingoLines());
        assertEquals(List.of("1", "5"), BingoConfigurationData.VoteList.parseBingoLines(List.of(1, "5", 5, 1.5)));
        assertTrue(config.setOptionValueFromString(goal, "10"));
        config.reload();
        assertEquals(10, config.getOptionValue(goal));
        assertFalse(config.setOptionValueFromString(goal, "abc"));
        source.setInt("bingoLinesToWin", 0);
        config.reload();
        assertEquals(1, config.getOptionValue(goal));
    }

    @Test
    void readsNumericAndPercentageFinishGoalsFromConfigAndCommands() {
        var option = BingoOptions.BINGO_TEAMS_TO_FINISH;
        assertEquals(1, config.getOptionValue(option).requiredTeams(8));
        source.setInt("bingoTeamsToFinish", 2);
        config.reload();
        assertEquals(2, config.getOptionValue(option).requiredTeams(8));
        assertEquals(1, config.getOptionValue(option).requiredTeams(1));

        source.setString("bingoTeamsToFinish", "30%");
        config.reload();
        var goal = config.getOptionValue(option);
        assertEquals(1, goal.requiredTeams(3));
        assertEquals(2, goal.requiredTeams(5));
        assertEquals(3, goal.requiredTeams(8));
        assertEquals(3, goal.requiredTeams(10));
        assertTrue(config.setOptionValueFromString(option, "100%"));
        config.reload();
        assertEquals(8, config.getOptionValue(option).requiredTeams(8));
        assertEquals(3, goal.requiredTeams(8));
        assertTrue(config.setOptionValueFromString(option, "2"));
        config.reload();
        assertEquals(2, config.getOptionValue(option).requiredTeams(8));
    }

    @Test
    void rejectsInvalidTargetsAndRoundsPercentagesExactly() {
        var option = BingoOptions.BINGO_TEAMS_TO_FINISH;
        for (String invalid : new String[]{"", "-1", "0", "2.5", "0%", "101%", "ten", "30%%"}) {
            assertFalse(config.setOptionValueFromString(option, invalid), invalid);
        }
        assertEquals(1, config.getOptionValue(option).requiredTeams(8));
        assertEquals(7, option.fromString("7%").orElseThrow().requiredTeams(100));
        assertEquals(2, option.fromString("12.5%").orElseThrow().requiredTeams(9));
    }

    @Test
    void reloadReadsDiskAndRefreshesTheExistingObject() {
        source.onLoad = () -> {
            source.setInt("minimumPlayerCount", 3);
            source.setBoolean("resetWorldsAfterGame", true);
            source.setString("language", "zh_cn.yml");
        };
        assertTrue(config.reload().isEmpty());
        assertEquals(3, config.getOptionValue(BingoOptions.MINIMUM_PLAYER_COUNT));
        assertTrue(config.getOptionValue(BingoOptions.RESET_WORLDS_AFTER_GAME));
        assertEquals("zh_cn.yml", config.getOptionValue(BingoOptions.LANGUAGE));
    }

    @Test
    void usesTheKeysFromConfigYml() {
        source.setInt("hotswapMode.minimumExpirationTime", 5);
        source.setInt("hotswapMode.maximumExpirationTime", 35);
        source.setInt("hotswapMode.recoverTime", 11);
        source.setBoolean("hotswapMode.showExpirationAsDurability", false);
        source.setDouble("teleportToLobbyAfterGame.delay", 2.5);
        source.setBoolean("teleportBackAfterDeathMessage", false);
        config.reload();
        assertEquals(new BingoConfigurationData.HotswapConfig(5, 35, 11, false),
                config.getOptionValue(BingoOptions.HOTSWAP_CONFIG));
        assertEquals(2.5, config.getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_DELAY));
        assertFalse(config.getOptionValue(BingoOptions.TELEPORT_AFTER_DEATH));
    }

    @Test
    void restartOnlyChangesAreReportedWithoutChangingTheRunningMode() {
        source.setString("configuration", "MULTIPLE");
        source.setInt("minimumPlayerCount", 8);
        assertTrue(config.setOptionValueFromString(BingoOptions.ENABLE_TEAM_CHAT, "false"));
        assertTrue(config.getOptionValue(BingoOptions.ENABLE_TEAM_CHAT));
        assertEquals(Set.of("configuration", "enableTeamChat"), config.reload());
        assertEquals(BingoOptions.PluginConfiguration.SINGULAR, config.getOptionValue(BingoOptions.CONFIGURATION));
        assertEquals(8, config.getOptionValue(BingoOptions.MINIMUM_PLAYER_COUNT));
        assertFalse(new BingoConfigurationData(source).getOptionValue(BingoOptions.ENABLE_TEAM_CHAT));
    }

    @Test
    void aParseFailureDoesNotPublishPartialChanges() {
        source.setInt("minimumPlayerCount", 2);
        config.reload();
        source.setInt("minimumPlayerCount", 10);
        source.setString("playerTeleportStrategy", "INVALID");
        var error = assertThrows(IllegalArgumentException.class, config::reload);
        assertTrue(error.getMessage().contains("playerTeleportStrategy"));
        assertEquals(2, config.getOptionValue(BingoOptions.MINIMUM_PLAYER_COUNT));
        source.setString("playerTeleportStrategy", "TEAM");
        config.reload();
        assertEquals(10, config.getOptionValue(BingoOptions.MINIMUM_PLAYER_COUNT));
    }

    private static class TestConfig extends TagDataAccessor {
        Runnable onLoad = () -> {};

        TestConfig() {
            super(null, "config", false);
        }

        @Override public void load() { onLoad.run(); }
        @Override public void saveChanges() {}
    }
}
