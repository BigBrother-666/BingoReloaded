package io.github.steaf23.bingoreloaded.player;

import io.github.steaf23.bingoreloaded.lib.api.SafeDestinations;
import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class PlayerRespawnManagerTest {
    private final UUID id = UUID.randomUUID();
    private final WorldHandle world = proxy(WorldHandle.class, (self, method, args) -> { throw new AssertionError(method); });
    private final WorldPosition death = new WorldPosition(world, -3.75, 15.25, 6.5, 10, 90);
    private final List<WorldPosition> attempts = new ArrayList<>();
    private long now;
    private int searches, messages;
    private boolean cancelled;
    private CompletableFuture<WorldPosition> search = CompletableFuture.completedFuture(null);
    private final PlayerHandle player = proxy(PlayerHandle.class, (self, method, args) -> switch (method.getName()) {
        case "uniqueId" -> id;
        case "forEachAudience" -> { messages++; yield null; }
        case "teleportBlocking" -> {
            attempts.add((WorldPosition) args[0]);
            yield !cancelled;
        }
        default -> throw new AssertionError(method);
    });
    private final SafeDestinations safety = new SafeDestinations() {
        public CompletableFuture<Void> prepare(WorldPosition location, int radius) {
            assertSame(death, location);
            assertEquals(0, radius);
            return CompletableFuture.completedFuture(null);
        }
        public CompletableFuture<WorldPosition> afterDeath(WorldPosition location) {
            searches++;
            return search;
        }
        public WorldPosition nearby(WorldPosition location) { throw new AssertionError(); }
        public WorldPosition surface(WorldPosition location) { throw new AssertionError(); }
    };
    private final ServerSoftware platform = proxy(ServerSoftware.class, (self, method, args) -> switch (method.getName()) {
        case "safeDestinations" -> safety;
        case "getPlayerFromUniqueId" -> player;
        default -> throw new AssertionError(method);
    });
    private final PlayerRespawnManager manager = new PlayerRespawnManager(platform, 60, () -> now);

    private void back() {
        manager.returnAfterDeath(player, current -> true);
    }

    @Test
    void onlyTheCommandAfterTheWarningForcesTheExactLocationOnce() {
        manager.addPlayer(id, death);
        search = new CompletableFuture<>();
        back();
        back();
        assertEquals(0, messages);
        search.complete(null);
        assertEquals(1, messages);
        assertTrue(attempts.isEmpty());
        back();
        back();
        assertEquals(1, searches);
        assertEquals(List.of(death), attempts);
        assertTrue(manager.deathLocation(id).isEmpty());
    }

    @Test
    void warningDoesNotExtendExpiry() {
        manager.addPlayer(id, death);
        now = 59_999;
        back();
        now = 60_000;
        back();
        assertTrue(attempts.isEmpty());
        assertTrue(manager.deathLocation(id).isEmpty());
    }

    @Test
    void neitherPendingSearchNorWarningCarriesOverToAnotherDeath() {
        manager.addPlayer(id, death);
        search = new CompletableFuture<>();
        back();
        manager.addPlayer(id, death);
        search.complete(null);
        assertEquals(0, messages);
        back();
        assertEquals(1, messages);
        manager.addPlayer(id, death);
        var safe = death.clone().setY(32);
        search = CompletableFuture.completedFuture(safe);
        back();
        assertEquals(3, searches);
        assertEquals(List.of(safe), attempts);
    }

    @Test
    void cancelledTeleportPreservesTheRecordAndRequiresANewSafetyCheck() {
        manager.addPlayer(id, death);
        cancelled = true;
        var safe = death.clone().setY(32);
        search = CompletableFuture.completedFuture(safe);
        back();
        search = CompletableFuture.completedFuture(null);
        back();
        back();
        back();
        assertEquals(List.of(safe, death), attempts);
        assertEquals(3, searches);
        assertSame(death, manager.deathLocation(id).orElseThrow());
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
