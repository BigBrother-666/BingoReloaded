package io.github.steaf23.bingoreloaded.gameloop.vote;

import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.github.steaf23.bingoreloaded.gameloop.vote.VoteTicket.*;

public final class LobbyVotes {
    private final BingoConfigurationData config;
    private final Map<UUID, VoteTicket> tickets = new HashMap<>();
    private VoteTicket previous = new VoteTicket();

    public LobbyVotes(BingoConfigurationData config) {
        this.config = config;
    }

    public boolean cast(UUID player, VoteCategory<?> category, String value) {
        if (!config.getOptionValue(BingoOptions.USE_VOTE_SYSTEM) || !allowed(category, value)) return false;
        VoteTicket ticket = tickets.getOrDefault(player, new VoteTicket());
        if (value.equals(ticket.getVote(category)) || !ticket.addVote(category, value)) return false;
        tickets.put(player, ticket);
        return true;
    }

    public boolean remove(UUID player) {
        return tickets.remove(player) != null;
    }

    public List<VoteTicket> tickets() {
        return List.copyOf(tickets.values());
    }

    // A reload can remove choices while players still have tickets or an open vote menu.
    private boolean allowed(VoteCategory<?> category, String value) {
        var list = config.getOptionValue(BingoOptions.VOTE_LIST);
        if (category == CATEGORY_GAMEMODE) return list.gamemodes().contains(value);
        if (category == CATEGORY_CARD) return list.cards().contains(value);
        if (category == CATEGORY_CARDSIZE) return list.cardSizes().contains(value);
        if (category == CATEGORY_KIT) return list.kits().contains(value);
        return category == CATEGORY_BINGO_LINES && list.bingoLines().contains(value);
    }

    private Tally tally() {
        return config.getOptionValue(BingoOptions.USE_VOTE_SYSTEM)
                ? VoteTicket.tally(tickets.values(), this::allowed) : new Tally(Map.of());
    }

    public VoteTicket result() {
        return tally().result();
    }

    public Preview preview() {
        Tally tally = tally();
        previous = tally.select(previous);
        return new Preview(previous, tally);
    }

    public record Preview(VoteTicket leaders, Tally tally) {
        public int count(VoteCategory<?> category) {
            String leader = leaders.getVote(category);
            return leader == null ? 0 : tally.count(category, leader);
        }
    }
}
