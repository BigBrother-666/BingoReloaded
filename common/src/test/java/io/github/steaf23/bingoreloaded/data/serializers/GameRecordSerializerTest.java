package io.github.steaf23.bingoreloaded.data.serializers;

import io.github.steaf23.bingoreloaded.data.TeamData;
import io.github.steaf23.bingoreloaded.data.record.GameRecord;
import io.github.steaf23.bingoreloaded.lib.data.core.DataStorageSerializerRegistry;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataStorage;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GameRecordSerializerTest {
    private final GameRecordSerializer serializer = new GameRecordSerializer();
    private final Map<String, GameRecord.TeamRecord> teams = Map.of(
            "red", new GameRecord.TeamRecord(5, new TeamData.TeamTemplate("Red", NamedTextColor.RED), List.of()),
            "blue", new GameRecord.TeamRecord(6, new TeamData.TeamTemplate("Blue", NamedTextColor.BLUE), List.of()));

    @BeforeAll
    static void registerTeamSerializer() {
        DataStorageSerializerRegistry.addSerializer(new TeamTemplateStorageSerializer(), TeamData.TeamTemplate.class);
    }

    @Test
    void preservesFinishOrderAndTheLegacyWinnerField() {
        var storage = new TagDataStorage();
        var game = new GameRecord("bingo", GameRecord.SettingsType.PRESET, teams,
                List.of("red", "blue"), new Date(), 60);
        serializer.toDataStorage(storage, game);
        assertEquals("red", storage.getString("winning_team", ""));
        assertEquals(game, serializer.fromDataStorage(storage));
    }

    @Test
    void readsSingleWinnerAndCancelledGamesFromOldRecords() {
        var storage = new TagDataStorage();
        serializer.toDataStorage(storage, new GameRecord("bingo", GameRecord.SettingsType.PRESET,
                teams, "red", new Date(), 60));
        assertFalse(storage.contains("winning_teams"));
        assertEquals(List.of("red"), serializer.fromDataStorage(storage).winningTeams());
        storage.setString("winning_team", "");
        assertTrue(serializer.fromDataStorage(storage).winningTeams().isEmpty());
    }
}
