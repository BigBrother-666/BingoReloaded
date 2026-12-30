package io.github.steaf23.bingoreloaded.item;

import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.github.steaf23.bingoreloaded.lib.api.item.StackHandlePaper;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandlePaper;
import io.papermc.paper.event.block.BlockPreDispenseEvent;
import io.papermc.paper.event.entity.EntityLoadCrossbowEvent;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.function.Predicate;

public record InfiniteFireworkRocketListener(Predicate<PlayerHandle> canUse) implements Listener {

	private static boolean isInfiniteRocket(ItemStack stack) {
		return stack.getType() == Material.FIREWORK_ROCKET
				&& InfiniteFireworkRocket.ID.asString().equals(new StackHandlePaper(stack).compareKey());
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBoost(PlayerElytraBoostEvent event) {
		if (isInfiniteRocket(event.getItemStack())) {
			event.setShouldConsume(false);
			event.setCancelled(!canUse.test(new PlayerHandlePaper(event.getPlayer())));
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onLaunch(PlayerLaunchProjectileEvent event) {
		if (isInfiniteRocket(event.getItemStack())) {
			event.setShouldConsume(false);
			event.setCancelled(!canUse.test(new PlayerHandlePaper(event.getPlayer())));
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onLoadCrossbow(EntityLoadCrossbowEvent event) {
		if (!(event.getEntity() instanceof Player player)) {
			return;
		}
		// Vanilla only selects rockets as crossbow ammunition when held in the other hand.
		EquipmentSlot ammoHand = event.getHand() == EquipmentSlot.HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
		if (isInfiniteRocket(player.getInventory().getItem(ammoHand))) {
			event.setConsumeItem(false);
			event.setCancelled(!canUse.test(new PlayerHandlePaper(player)));
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onDispense(BlockPreDispenseEvent event) {
		// Automated launches have no participating player.
		if (isInfiniteRocket(event.getItemStack())) {
			event.setCancelled(true);
		}
	}
}
