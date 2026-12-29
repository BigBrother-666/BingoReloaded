package io.github.steaf23.bingoreloaded.gameloop.vote;

import io.github.steaf23.bingoreloaded.cards.CardSize;
import io.github.steaf23.bingoreloaded.settings.PlayerKit;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemode;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;

// Each player can cast a single vote for all categories, To keep track of this a VoteTicket will be made for every player that votes on something
public class VoteTicket
{
    public static final VoteCategory<BingoGamemode> CATEGORY_GAMEMODE = new GamemodeCategory();
    public static final VoteCategory<PlayerKit> CATEGORY_KIT = new KitCategory();
    public static final VoteCategory<String> CATEGORY_CARD = new CardCategory();
    public static final VoteCategory<CardSize> CATEGORY_CARDSIZE = new CardSizeCategory();
    public static final VoteCategory<Integer> CATEGORY_BINGO_LINES = new BingoLinesCategory();

    private final Map<VoteCategory<?>, String> votes = new HashMap<>();

    public boolean isEmpty() {
        return votes.isEmpty();
    }

    public boolean addVote(VoteCategory<?> category, String value) {
        if (category.getValidValues().contains(value)) {
            votes.put(category, value);
            return true;
        }
        return false;
    }

    public @Nullable String getVote(VoteCategory<?> category) {
        return votes.get(category);
    }

    public boolean containsCategory(VoteCategory<?> category) {
        return votes.containsKey(category);
    }

    public String toString() {
        List<String> result = new ArrayList<>();
        for (VoteCategory<?> category : votes.keySet()) {
            String part = category.getConfigName() + ": " + votes.get(category);
            result.add(part);
        }
        return String.join(", ", result);
    }

    public static VoteTicket getVoteResult(Collection<VoteTicket> tickets, List<String> allowedBingoLines) {
        return tally(tickets, (category, value) -> category != CATEGORY_BINGO_LINES || allowedBingoLines.contains(value))
                .result();
    }

    static Tally tally(Collection<VoteTicket> tickets, BiPredicate<VoteCategory<?>, String> allowed) {
        Map<VoteCategory<?>, Map<String, Integer>> counts = new HashMap<>();
        for (VoteTicket ticket : tickets) {
            ticket.votes.forEach((category, value) -> {
                if (allowed.test(category, value)) {
                    counts.computeIfAbsent(category, ignored -> new HashMap<>()).merge(value, 1, Integer::sum);
                }
            });
        }
        return new Tally(counts);
    }

    public record Tally(Map<VoteCategory<?>, Map<String, Integer>> counts) {
        public int count(VoteCategory<?> category, String value) {
            return counts.getOrDefault(category, Map.of()).getOrDefault(value, 0);
        }

        public VoteTicket result() {
            return select(null);
        }

        // A preview keeps its leader on ties. Only the actual game start draws randomly.
        VoteTicket select(@Nullable VoteTicket previous) {
            VoteTicket outcome = new VoteTicket();
            counts.forEach((category, options) -> {
                int highest = Collections.max(options.values());
                List<String> leaders = options.keySet().stream()
                        .filter(value -> options.get(value) == highest).sorted().toList();
                String choice;
                if (previous == null) {
                    choice = leaders.get(ThreadLocalRandom.current().nextInt(leaders.size()));
                } else {
                    String current = previous.getVote(category);
                    choice = current != null && leaders.contains(current) ? current : leaders.getFirst();
                }
                outcome.addVote(category, choice);
            });
            return outcome;
        }
    }
}

