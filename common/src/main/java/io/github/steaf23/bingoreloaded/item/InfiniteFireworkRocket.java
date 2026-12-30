package io.github.steaf23.bingoreloaded.item;

import io.github.steaf23.bingoreloaded.BingoReloaded;
import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.gameloop.BingoSession;
import io.github.steaf23.bingoreloaded.gameloop.GameManager;
import io.github.steaf23.bingoreloaded.gameloop.phase.BingoGame;
import io.github.steaf23.bingoreloaded.lib.api.PlayerGamemode;
import io.github.steaf23.bingoreloaded.lib.api.item.ItemType;
import io.github.steaf23.bingoreloaded.lib.api.item.StackHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.event.EventResult;
import io.github.steaf23.bingoreloaded.lib.item.ItemTemplate;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.BingoPlayer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

public class InfiniteFireworkRocket extends GameItem {

	public static final Key ID = BingoReloaded.resourceKey("infinite_firework_rocket");

	public InfiniteFireworkRocket() {
		super(ID);
	}

	public static boolean canUse(GameManager manager, PlayerHandle player) {
		BingoSession session = manager.getSessionFromWorld(player.world());
		return session != null && session.getPhase() instanceof BingoGame game && game.hasStarted()
				&& player.gamemode() != PlayerGamemode.SPECTATOR
				&& game.getTeamManager().getPlayerAsParticipant(player) instanceof BingoPlayer participant
				&& participant.sessionPlayer().isPresent();
	}

	@Override
	public ItemTemplate defaultTemplate() {
		return new ItemTemplate(ItemType.of(Key.key("firework_rocket")),
				BingoMessage.ROCKET_ITEM_NAME.asPhrase().color(NamedTextColor.DARK_PURPLE).decorate(TextDecoration.BOLD, TextDecoration.ITALIC))
				.setFireworkFlightDuration(3)
				.setCooldownSeconds(0)
				.setGlowing(true);
	}

	@Override
	public EventResult<?> use(StackHandle stack, BingoParticipant participant, BingoConfigurationData config) {
		// Let vanilla launch the rocket. Paper controls consumption at launch or crossbow loading.
		return EventResult.IGNORE;
	}
}
