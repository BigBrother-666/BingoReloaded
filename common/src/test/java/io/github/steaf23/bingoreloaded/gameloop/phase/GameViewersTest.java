package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.world.WorldGroup;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.SharedDisplay;
import io.github.steaf23.bingoreloaded.player.VirtualBingoPlayer;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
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

    private PlayerHandle player() {
        UUID id = UUID.randomUUID();
        Audience recipient = new Audience() {
            @Override public void sendMessage(Component message) {
                messages.add(id);
            }
        };
        return proxy(PlayerHandle.class, (p, method, args) -> switch (method.getName()) {
            case "uniqueId" -> id;
            case "hashCode" -> id.hashCode();
            case "equals" -> p == args[0];
            case "audiences" -> List.of(recipient);
            case "forEachAudience" -> InvocationHandler.invokeDefault(p, method, args);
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
