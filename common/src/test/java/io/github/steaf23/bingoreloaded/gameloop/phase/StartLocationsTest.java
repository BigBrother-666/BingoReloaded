package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.data.BingoLobby;
import io.github.steaf23.bingoreloaded.data.world.WorldGroup;
import io.github.steaf23.bingoreloaded.lib.api.BiomeType;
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

class StartLocationsTest {
    private final UUID id = UUID.randomUUID();
    private boolean ocean, unsafe, cancelled, stopped;
    private int prepared, sampled;
    private CompletableFuture<Void> ready = CompletableFuture.completedFuture(null);
    private final List<WorldPosition> teleports = new ArrayList<>(), respawns = new ArrayList<>();
    private final WorldHandle world = proxy(WorldHandle.class, (self, method, args) -> switch (method.getName()) {
        case "uniqueId" -> id;
        case "spawnPoint" -> new WorldPosition((WorldHandle) self, -2.1, -60, 10);
        case "highestBlockAt" -> ((WorldPosition) args[0]).clone().setY(70);
        case "biomeAtPos" -> new BiomeType() {
            public boolean isOcean() { return ocean; }
            public boolean isRiver() { return false; }
        };
        default -> throw new AssertionError(method);
    });

    private final SafeDestinations safety = new SafeDestinations() {
        public CompletableFuture<Void> prepare(WorldPosition center, int radius) {
            assertEquals(5, radius);
            prepared++;
            return ready;
        }

        public WorldPosition nearby(WorldPosition target) {
            return unsafe ? null : target.clone().moveXBlocks(1);
        }

        public WorldPosition surface(WorldPosition target) {
            sampled++;
            return unsafe ? null : target.clone().floor().setY(71)
                    .setX(Math.floor(target.x()) + 0.5).setZ(Math.floor(target.z()) + 0.5);
        }
    };
    private final StartLocations locations = new StartLocations(safety, world, 0, () -> !stopped);

    @Test
    void waitsForChunksAndSpreadsPlayersOnTheSurfaceAroundAFlooredNegativeCoordinate() {
        ready = new CompletableFuture<>();
        var result = locations.find(12, world.spawnPoint());
        assertFalse(result.isDone());
        assertEquals(0, sampled);
        ready.complete(null);
        var spots = result.join();
        assertEquals(12, spots.size());
        assertEquals(12, sampled);
        for (var spot : spots) {
            assertTrue(Math.abs(Math.floor(spot.x()) - (-3)) <= 5);
            assertTrue(Math.abs(Math.floor(spot.z()) - 10) <= 5);
            assertEquals(71, spot.y());
        }
    }

    @Test
    void allOceanAndZeroDistanceStopsAfterTenAreas() {
        ocean = true;
        assertTrue(locations.find(1, null).join().isEmpty());
        assertEquals(10, prepared);
        assertEquals(0, sampled);
    }

    @Test
    void noPlatformOrRawCoordinatesWhenSafetyRejectsEverything() {
        unsafe = true;
        assertTrue(locations.find(1, null).join().isEmpty());
        assertEquals(10, prepared);
        assertNull(new BingoLobby(world.spawnPoint()).destination(safety, 5));
        assertFalse(group(safety).teleportPlayer(player()));
        assertTrue(teleports.isEmpty());
    }

    @Test
    void stoppedGameDoesNotTouchWorldAfterChunksArrive() {
        ready = new CompletableFuture<>();
        var plan = locations.find(1, null);
        stopped = true;
        ready.complete(null);
        assertTrue(plan.join().isEmpty());
        assertEquals(0, sampled);
    }

    @Test
    void entryCommitsOnlySuccessfulSafeLandingAndKeepsLegacyFallback() {
        cancelled = true;
        assertFalse(group(safety).teleportPlayer(player()));
        assertTrue(respawns.isEmpty());
        cancelled = false;
        assertTrue(group(safety).teleportPlayer(player()));
        assertEquals(71, respawns.getFirst().y());
        assertSame(teleports.getLast(), respawns.getFirst());
        assertTrue(group(null).teleportPlayer(player()));
        assertEquals(-60, teleports.getLast().y());
        assertEquals(1, respawns.size());
    }

    @Test
    void lobbyUsesIndoorHeightAndRespectsZeroSpread() {
        var lobby = new BingoLobby(world.spawnPoint());
        assertEquals(-60, lobby.destination(safety, 5).y());
        assertEquals(-2.1, lobby.destination(null, 0).x());
    }

    private WorldGroup group(SafeDestinations finder) {
        var platform = proxy(ServerSoftware.class, (self, method, args) -> switch (method.getName()) {
            case "getWorld" -> world;
            case "safeDestinations" -> finder;
            default -> throw new AssertionError(method);
        });
        return new WorldGroup(platform, "test", id, id, id);
    }

    private PlayerHandle player() {
        return proxy(PlayerHandle.class, (self, method, args) -> switch (method.getName()) {
            case "world" -> world;
            case "position" -> teleports.getLast();
            case "teleportBlocking" -> teleports.add((WorldPosition) args[0]) && !cancelled;
            case "setRespawnPoint" -> respawns.add((WorldPosition) args[0]);
            default -> throw new AssertionError(method);
        });
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
