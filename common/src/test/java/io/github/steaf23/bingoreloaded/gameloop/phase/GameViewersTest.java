package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.data.world.WorldGroup;
import io.github.steaf23.bingoreloaded.lib.api.BingoReloadedRuntime.LanguageData;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.SharedDisplay;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataAccessor;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataType;
import io.github.steaf23.bingoreloaded.player.VirtualBingoPlayer;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GameViewersTest {
    private final Map<UUID, List<PlayerHandle>> online = new HashMap<>();
    private final List<UUID> worldReads = new ArrayList<>();
    private final List<UUID> messages = new ArrayList<>();
    private final Map<UUID, List<Component>> received = new HashMap<>();
    private final List<UUID> spectators = new ArrayList<>();
    private final ServerSoftware server = proxy(ServerSoftware.class, (p, method, args) -> {
        if (!method.getName().equals("getWorld")) throw new AssertionError(method);
        UUID id = (UUID) args[0];
        return proxy(WorldHandle.class, (world, operation, parameters) -> {
            if (!operation.getName().equals("players")) throw new AssertionError(operation);
            worldReads.add(id);
            return online.get(id);
        });
    });

    @Test
    void subscribesEveryoneButOnlyChangesTheModeOfNonParticipants() {
        var player = player();
        var spectator = player();
        var viewers = new ArrayList<PlayerHandle>();
        var display = proxy(SharedDisplay.class, (p, method, args) -> {
            if (!method.getName().equals("addPlayer")) throw new AssertionError(method);
            viewers.add((PlayerHandle) args[0]);
            return null;
        });
        var participant = new VirtualBingoPlayer(player.uniqueId(), "Player", null);
        BingoGame.setupViewers(Set.of(player, spectator), Set.of(participant), display);

        assertEquals(2, viewers.size());
        assertEquals(Set.of(player, spectator), Set.copyOf(viewers));
        assertEquals(List.of(spectator.uniqueId()), spectators);
    }

    @Test
    void completionReachesCurrentWorldGroupOnlyOnceEvenWithADisabledDimension() {
        UUID overworld = UUID.randomUUID(), nether = UUID.randomUUID(), other = UUID.randomUUID();
        var group = new WorldGroup(server, "match", overworld, nether, overworld);
        var player = player();
        var spectator = player();
        online.put(overworld, List.of(spectator));
        online.put(nether, List.of(player));
        online.put(other, List.of(player()));

        BingoMessage.COMPLETED.sendToAudience(group.audience());
        assertEquals(List.of(overworld, nether), worldReads);
        assertEquals(2, messages.size());
        assertEquals(Set.of(player.uniqueId(), spectator.uniqueId()), Set.copyOf(messages));

        messages.clear();
        online.put(overworld, List.of());
        BingoMessage.COMPLETED.sendToAudience(group.audience());
        assertEquals(List.of(player.uniqueId()), messages);
    }

    private final TagDataAccessor language = new TagDataAccessor(null, "languages/test", false) {
        @Override public boolean contains(String path) {
            // Other translations are outside this fixture and would log via the server.
            return !path.startsWith("gameStartMessages.") || super.contains(path);
        }
    };
    private final TagDataAccessor english = new TagDataAccessor(null, "languages/en_us", false);

    private void reloadLanguage() {
        BingoMessage.setLanguage(new LanguageData(language, english));
    }

    @Test
    void startMessagesUseLanguageFallbackUnlessExplicitlyDisabled() {
        english.setList("gameStartMessages.spectators", TagDataType.STRING, List.of("Watch"));
        language.setList("gameStartMessages.participants", TagDataType.STRING, List.of("One", "Two"));
        reloadLanguage();
        assertEquals(new BingoMessage.StartMessages(true, 9, List.of("One", "Two"), List.of("Watch")),
                BingoMessage.gameStartMessages());

        language.setBoolean("gameStartMessages.enabled", false);
        language.setInt("gameStartMessages.remainingSeconds", -1);
        language.setList("gameStartMessages.spectators", TagDataType.STRING, List.of());
        reloadLanguage();
        assertEquals(new BingoMessage.StartMessages(false, 0, List.of("One", "Two"), List.of()),
                BingoMessage.gameStartMessages());
    }

    @Test
    void countdownUsesCurrentRolesAndLeaveSendsOnlyTheSpectatorLines() {
        var config = new BingoConfigurationData(new TagDataAccessor(null, "config", false));
        language.setInt("gameStartMessages.remainingSeconds", 5);
        language.setList("gameStartMessages.participants", TagDataType.STRING, List.of(
                "<green><click:run_command:'/bingo view'>View</click></green>", "[teams]Team"));
        language.setList("gameStartMessages.spectators", TagDataType.STRING, List.of("Watch", "[viewCards]Cards"));
        reloadLanguage();
        var tips = new GameStartMessages(config, true);
        var participant = player();
        var watcher = player();
        var leftEarly = player();
        assertFalse(tips.isDue(6));
        tips.sendSpectatorTips(leftEarly);
        assertEquals(List.of(leftEarly.uniqueId(), leftEarly.uniqueId()), messages);

        assertTrue(tips.isDue(5));
        tips.sendCountdown(Set.of(participant, watcher, leftEarly), Set.of(participant.uniqueId()));
        assertFalse(tips.isDue(4));
        assertEquals(List.of(Component.text("View", NamedTextColor.GREEN).clickEvent(ClickEvent.runCommand("/bingo view")),
                Component.text("Team")), received.get(participant.uniqueId()));
        var watching = List.of(Component.text("Watch"), Component.text("Cards"));
        assertEquals(watching, received.get(watcher.uniqueId()));
        assertEquals(watching, received.get(leftEarly.uniqueId()));

        language.setList("gameStartMessages.spectators", TagDataType.STRING, List.of("Updated"));
        reloadLanguage();
        tips.sendSpectatorTips(participant);
        assertEquals(Component.text("Updated"), received.get(participant.uniqueId()).getLast());
        assertEquals(7, messages.size());
    }

    @Test
    void zeroSecondsSendsAtGoAndAnInvalidFormatDoesNotStopTheCountdown() {
        var config = new BingoConfigurationData(new TagDataAccessor(null, "config", false));
        language.setInt("gameStartMessages.remainingSeconds", 0);
        config.setOptionValue(BingoOptions.ENABLE_TEAM_CHAT, false);
        config.setOptionValue(BingoOptions.CONFIGURATION, BingoOptions.PluginConfiguration.MULTIPLE);
        language.setList("gameStartMessages.participants", TagDataType.STRING, List.of("§cLegacy", "[teamChat]Chat", "[teams]TP"));
        language.setList("gameStartMessages.spectators", TagDataType.STRING, List.of("[multiple]Leave"));
        reloadLanguage();
        var tips = new GameStartMessages(config, true);
        var participant = player();
        var watcher = player();
        assertFalse(tips.isDue(1));
        assertTrue(tips.isDue(0));
        tips.sendCountdown(Set.of(participant, watcher), Set.of(participant.uniqueId()));
        assertEquals(List.of(Component.text("§cLegacy"), Component.text("TP")), received.get(participant.uniqueId()));
        assertEquals(List.of(Component.text("Leave")), received.get(watcher.uniqueId()));
    }

    @Test
    void shortCountdownRespectsDisabledFeaturesAndTheMasterSwitch() {
        var config = new BingoConfigurationData(new TagDataAccessor(null, "config", false));
        language.setBoolean("gameStartMessages.enabled", false);
        config.setOptionValue(BingoOptions.ALLOW_VIEWING_ALL_CARDS, false);
        language.setList("gameStartMessages.participants", TagDataType.STRING, List.of("[teams]TP", "[teamChat]Chat"));
        language.setList("gameStartMessages.spectators", TagDataType.STRING, List.of("[multiple]Leave", "[viewCards]Cards", "[Bingo] Watch"));
        reloadLanguage();
        var tips = new GameStartMessages(config, false);
        var participant = player();
        var watcher = player();
        assertFalse(tips.isDue(3));
        tips.sendSpectatorTips(watcher);
        assertTrue(messages.isEmpty());

        language.setBoolean("gameStartMessages.enabled", true);
        reloadLanguage();
        assertTrue(tips.isDue(3));
        tips.sendCountdown(Set.of(participant, watcher), Set.of(participant.uniqueId()));
        assertEquals(List.of(watcher.uniqueId()), messages);
        assertEquals(List.of(Component.text("[Bingo] Watch")), received.get(watcher.uniqueId()));
        assertFalse(tips.isDue(0));
    }

    private PlayerHandle player() {
        UUID id = UUID.randomUUID();
        Audience recipient = new Audience() {
            @Override public void sendMessage(Component message) {
                messages.add(id);
                received.computeIfAbsent(id, ignored -> new ArrayList<>()).add(message);
            }
        };
        return proxy(PlayerHandle.class, (p, method, args) -> switch (method.getName()) {
            case "uniqueId" -> id;
            case "hashCode" -> id.hashCode();
            case "equals" -> p == args[0];
            case "audiences" -> List.of(recipient);
            case "forEachAudience", "sendMessage" -> InvocationHandler.invokeDefault(p, method, args);
            case "setGamemode" -> {
                assertEquals(PlayerGamemode.SPECTATOR, args[0]);
                spectators.add(id);
                yield null;
            }
            default -> throw new AssertionError(method);
        });
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
