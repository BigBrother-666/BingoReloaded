package io.github.steaf23.bingoreloaded.api.network;

import com.github.retrooper.packetevents.event.SimplePacketListenerAbstract;
import com.github.retrooper.packetevents.event.simple.PacketPlayReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandlePaper;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class SpectatorTeleportListener extends SimplePacketListenerAbstract implements Listener {
	private final Predicate<WorldHandle> isBingoWorld;
	// Only Bukkit's main thread resolves worlds. PacketEvents reads this set on the network thread.
	private final Set<UUID> playersInBingo = ConcurrentHashMap.newKeySet();

	public SpectatorTeleportListener(Predicate<WorldHandle> isBingoWorld) {
		this.isBingoWorld = isBingoWorld;
	}

	public void updateWorld(Player player) {
		if (isBingoWorld.test(new WorldHandlePaper(player.getWorld()))) {
			playersInBingo.add(player.getUniqueId());
		} else {
			playersInBingo.remove(player.getUniqueId());
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onJoin(PlayerJoinEvent event) {
		updateWorld(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onWorldChange(PlayerChangedWorldEvent event) {
		updateWorld(event.getPlayer());
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		playersInBingo.remove(event.getPlayer().getUniqueId());
	}

	@Override
	public void onPacketPlayReceive(PacketPlayReceiveEvent event) {
		// Only the spectator menu sends this UUID packet. Camera changes also use TeleportCause.SPECTATE.
		if (event.getPacketType() == PacketType.Play.Client.SPECTATE
				&& playersInBingo.contains(event.getUser().getUUID())) {
			event.setCancelled(true);
		}
	}
}
