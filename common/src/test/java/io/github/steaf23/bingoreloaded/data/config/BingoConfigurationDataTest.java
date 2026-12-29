package io.github.steaf23.bingoreloaded.data.config;

import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataAccessor;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BingoConfigurationDataTest {
    private final TestConfig source = new TestConfig();
    private final BingoConfigurationData config = new BingoConfigurationData(source);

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
