package io.github.steaf23.bingoreloaded.data.config;

import io.github.steaf23.bingoreloaded.cards.CardSize;
import io.github.steaf23.bingoreloaded.lib.data.core.DataAccessor;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataType;
import io.github.steaf23.bingoreloaded.lib.util.ConsoleMessenger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public class BingoConfigurationData
{
    public record VoteList(List<String> gamemodes, List<String> kits, List<String> cards, List<String> cardSizes, List<String> bingoLines)
    {
        public static final List<String> LINE_COUNTS = IntStream.rangeClosed(1, CardSize.X5.maxLines())
                .mapToObj(Integer::toString).toList();

        // Paper can return a mix of integers and strings from a YAML list.
        static List<String> parseBingoLines(List<?> values) {
            return values.stream().map(String::valueOf).filter(LINE_COUNTS::contains).distinct().toList();
        }

        public boolean isEmpty() {
            return this.gamemodes.isEmpty() && this.kits.isEmpty() && this.cards.isEmpty() && this.cardSizes.isEmpty() && bingoLines.isEmpty();
        }
    }

    public record HotswapConfig (int minimumExpiration, int maximumExpiration, int recoveryTime, boolean showExpirationAsDurability){}

    private final DataAccessor config;

    private Map<ConfigurationOption<?>, Object> options;

    public BingoConfigurationData(DataAccessor config) {
        this.config = config;
        this.options = new HashMap<>();

        // General
        setOptionValueForce(BingoOptions.CONFIGURATION, name -> BingoOptions.PluginConfiguration.valueOf(config.getString(name, "SINGULAR")));
        setOptionValueForce(BingoOptions.DEFAULT_WORLD_NAME, name -> config.getString(name, "world"));
        setOptionValueForce(BingoOptions.LANGUAGE, name -> config.getString(name, "en_us.yml"));
        setOptionValueForce(BingoOptions.SAVE_PLAYER_STATISTICS, name -> config.getBoolean(name, false));
 		setOptionValueForce(BingoOptions.PLAYER_GAMEMODE_AFTER_GAME, name -> BingoOptions.ConfigGamemode.valueOf(config.getString(name, "SURVIVAL")));
        setOptionValueForce(BingoOptions.VOTE_USING_COMMANDS_ONLY, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.SELECT_TEAMS_USING_COMMANDS_ONLY, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.DISABLE_SCOREBOARD_SIDEBAR, name -> config.getBoolean(name, false));
        // TODO: re-enable resource pack
//        setOptionValue(ConfigurationOption.USE_INCLUDED_RESOURCE_PACK, config.getBoolean("useIncludedResourcePack", true));
        setOptionValueForce(BingoOptions.USE_INCLUDED_RESOURCE_PACK, name -> false);
        setOptionValueForce(BingoOptions.USE_MAP_RENDERER, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.SHOW_UNIQUE_ADVANCEMENT_ITEMS, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.SHOW_UNIQUE_STATISTIC_ITEMS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.ENABLE_DEBUG_LOGGING, name -> config.getBoolean(name, false));
		setOptionValueForce(BingoOptions.DISABLE_CLIENT_MOD, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.MATCH_LOG_ENABLED, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.MATCH_LOG_TASKS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.MATCH_LOG_SPECTATORS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.MATCH_LOG_CONNECTIONS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.MATCH_LOG_CANCELLED, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.MATCH_LOG_TIMEZONE, name -> config.getString(name, "SYSTEM"));
        setOptionValueForce(BingoOptions.MATCH_LOG_RETENTION, name -> Math.max(0, config.getInt(name, 0)));
		setOptionValueForce(BingoOptions.LEADERBOARD_ENABLED, name -> config.getBoolean(name, true));
		setOptionValueForce(BingoOptions.LEADERBOARD_SAVE_CANCELLED_GAMES, name -> config.getBoolean(name, false));
		setOptionValueForce(BingoOptions.LEADERBOARD_USE_PRESETS, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.DISABLE_TEAM_PREFIX, name -> config.getBoolean(name, false));

        // Commands
        setOptionValueForce(BingoOptions.SEND_COMMAND_BEFORE_GAME_STARTS, name -> config.getList(name, TagDataType.STRING).stream().filter(Predicate.not(String::isEmpty)).toList());
        setOptionValueForce(BingoOptions.SEND_COMMAND_AFTER_GAME_ENDS, name -> config.getList(name, TagDataType.STRING).stream().filter(Predicate.not(String::isEmpty)).toList());
        setOptionValueForce(BingoOptions.SEND_COMMAND_AFTER_GAME_END_EVERY_PLAYER, name -> config.getList(name, TagDataType.STRING).stream().filter(Predicate.not(String::isEmpty)).toList());
        setOptionValueForce(BingoOptions.SEND_COMMAND_AFTER_GAME_END_WINNING_PLAYERS, name -> config.getList(name, TagDataType.STRING).stream().filter(Predicate.not(String::isEmpty)).toList());
        setOptionValueForce(BingoOptions.SEND_COMMAND_AFTER_GAME_END_LOSING_PLAYERS, name -> config.getList(name, TagDataType.STRING).stream().filter(Predicate.not(String::isEmpty)).toList());

        // Lobby
        setOptionValueForce(BingoOptions.SINGLE_PLAYER_TEAMS, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.MINIMUM_PLAYER_COUNT, name -> config.getInt(name, 4));
        setOptionValueForce(BingoOptions.PLAYER_WAIT_TIME, name -> config.getInt(name, 30));
        setOptionValueForce(BingoOptions.GAME_RESTART_TIME, name -> config.getInt(name, 20));
        setOptionValueForce(BingoOptions.USE_VOTE_SYSTEM, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.PREVENT_PLAYER_GRIEFING, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.COMMAND_RESTRICTIONS, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.RESTRICT_SPECTATORS, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.BLOCKED_COMMANDS, name -> new CommandRestrictionMatcher(config.getList(name, TagDataType.STRING)));

        setOptionValueForce(BingoOptions.PREGAME_PROTECTION, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.PREVENT_HOSTILE_SPAWNING, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.PREVENT_MOB_TARGETING, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.PREVENT_PLAYER_DAMAGE, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.PREVENT_MOB_GRIEFING, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.PREVENT_BLOCK_INTERACTIONS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.PROTECT_POST_GAME, name -> config.getBoolean(name, true));
		setOptionValueForce(BingoOptions.TELEPORT_TO_LOBBY_AFTER_GAME, name -> config.getBoolean(name, true));
		setOptionValueForce(BingoOptions.TELEPORT_TO_LOBBY_DELAY, name -> config.getDouble(name, 10.0D));
		setOptionValueForce(BingoOptions.TELEPORT_TO_LOBBY_SPREAD, name -> config.getInt(name, 5));
        setOptionValueForce(BingoOptions.VOTE_LIST, name -> new VoteList(
                config.getList("voteList.gamemodes", TagDataType.STRING),
                config.getList("voteList.kits", TagDataType.STRING),
                config.getList("voteList.cards", TagDataType.STRING),
                config.getList("voteList.cardsizes", TagDataType.STRING),
                VoteList.parseBingoLines(config.getList("voteList.bingolines", TagDataType.STRING))));

        // Gameplay
        setOptionValueForce(BingoOptions.BINGO_LINES_TO_WIN, name -> {
            int lines = config.getInt(name, 1);
            return Math.clamp(lines, 1, CardSize.X5.maxLines());
        });
        setOptionValueForce(BingoOptions.BINGO_TEAMS_TO_FINISH, name -> {
            if (!config.contains(name)) {
                return BingoFinishOption.Goal.FIRST_TEAM;
            }
            String value = config.getString(name, Integer.toString(config.getInt(name, 0)));
            return BingoOptions.BINGO_TEAMS_TO_FINISH.fromString(value).orElseGet(() -> {
                ConsoleMessenger.warn("Invalid bingoTeamsToFinish. Expected a positive team count or a percentage up to 100%. Using 1.");
                return BingoFinishOption.Goal.FIRST_TEAM;
            });
        });
        setOptionValueForce(BingoOptions.STARTING_COUNTDOWN_TIME, name -> config.getInt(name, 10));
        setOptionValueForce(BingoOptions.RESET_TIME_ON_GAME_START, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.TELEPORT_MAX_DISTANCE, name -> config.getInt(name, 1000000));
        setOptionValueForce(BingoOptions.PLAYER_TELEPORT_STRATEGY, name -> BingoOptions.PlayerTeleportStrategy.valueOf(config.getString(name, "ALL")));
        setOptionValueForce(BingoOptions.TELEPORT_AFTER_DEATH, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.TELEPORT_AFTER_DEATH_PERIOD, name -> config.getInt(name, 60));
        setOptionValueForce(BingoOptions.GO_UP_WAND_UP_DISTANCE, name -> config.getInt(name, 75));
        setOptionValueForce(BingoOptions.GO_UP_WAND_DOWN_DISTANCE, name -> config.getInt(name, 5));
        setOptionValueForce(BingoOptions.GO_UP_WAND_COOLDOWN, name -> config.getDouble(name, 5.0D));
        setOptionValueForce(BingoOptions.GO_UP_WAND_PLATFORM_LIFETIME, name -> config.getInt(name, 10));
        setOptionValueForce(BingoOptions.GRACE_PERIOD, name -> config.getInt(name, 30));
        setOptionValueForce(BingoOptions.REMOVE_TASK_ITEMS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.ENABLE_TEAM_CHAT, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.KEEP_SCOREBOARD_VISIBLE, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.SHOW_PLAYER_IN_SCOREBOARD, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.DISABLE_ADVANCEMENTS, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.DISABLE_STATISTICS, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.DISABLE_NETHER, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.DISABLE_THE_END, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.END_GAME_WITHOUT_TEAMS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.HOTSWAP_CONFIG, name -> new HotswapConfig(
                config.getInt(name + ".minimumExpirationTime", 3),
                config.getInt(name + ".maximumExpirationTime", 20),
                config.getInt(name + ".recoverTime", 10),
                config.getBoolean(name + ".showExpirationAsDurability", true)));
        setOptionValueForce(BingoOptions.ALLOW_VIEWING_ALL_CARDS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.DISABLE_CARD_MENU_FROM_ITEM, name -> config.getBoolean(name, false));

        // Player
        setOptionValueForce(BingoOptions.SAVE_PLAYER_INFORMATION, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.LOAD_PLAYER_INFORMATION_STRATEGY, name -> BingoOptions.LoadPlayerInformationStrategy.valueOf(
                config.getString(name, "AFTER_LEAVING_WORLD")));

        // Configuration: MULTIPLE
        setOptionValueForce(BingoOptions.DEFAULT_WORLDS, name -> new ConfigurationOption.StringList(config.getList(name, TagDataType.STRING)));
        setOptionValueForce(BingoOptions.CLEAR_DEFAULT_WORLDS, name -> config.getBoolean(name, true));
        setOptionValueForce(BingoOptions.RESET_WORLDS_AFTER_GAME, name -> config.getBoolean(name, false));
        setOptionValueForce(BingoOptions.CUSTOM_WORLD_GENERATION, name -> config.getString(name, "null"));
    }

    /**
     * Keep the object held by sessions and commands. Publish the new values only
     * after the entire file parses, leaving startup-only services consistent.
     */
    public Set<String> reload() {
        config.load();
        var next = new BingoConfigurationData(config);
        Set<String> restartRequired = new TreeSet<>();
        for (var entry : options.entrySet()) {
            var option = entry.getKey();
            if (option.requiresRestart() && !entry.getValue().equals(next.options.get(option))) {
                restartRequired.add(option.getConfigName());
                next.options.put(option, entry.getValue());
            }
        }
        options = next.options;
        return restartRequired;
    }

    public <DataType> @NotNull DataType getOptionValue(@Nullable ConfigurationOption<DataType> option) {
        if (!options.containsKey(option))
        {
            if (option != null)
            {
                ConsoleMessenger.bug("Cannot read config option " + option.getConfigName(), this);
            }
            else
            {
                ConsoleMessenger.bug("Config option does not exist, throwing error!", this);
            }

			throw new IllegalArgumentException();
        }
        return (DataType) options.get(option);
    }

    public <DataType> void setOptionValue(@NotNull ConfigurationOption<DataType> option, DataType value) {
        if (option.isLocked())
            return;

        options.put(option, value);
    }

    /**
     * @return true if the value was set to the option successfully.
     */
    public <DataType> boolean setOptionValueFromString(@NotNull ConfigurationOption<DataType> option, String value) {
        Optional<DataType> someValue = option.fromString(value);

        if (someValue.isPresent()) {
            DataType val = someValue.get();
            if (!option.requiresRestart()) {
                setOptionValue(option, val);
            }
            option.toDataStorage(config, val);
            config.saveChanges();
            return true;
        } else {
			return false;
		}
    }

    public <T> void setOptionValueForce(ConfigurationOption<T> option, Function<String, T> defaultValue) {
        try {
            options.put(option, defaultValue.apply(option.getConfigName()));
        } catch (IllegalArgumentException | ClassCastException e) {
            throw new IllegalArgumentException("Invalid value for " + option.getConfigName(), e);
        }
    }

    public @NotNull Optional<ConfigurationOption<?>> getOptionFromName(String name) {
        // Keep the old /bingoconfig names usable after aligning the YAML keys.
        if (name.equals("teleportAfterDeath")) return Optional.of(BingoOptions.TELEPORT_AFTER_DEATH);
        if (name.equals("teleportToLobbyAfterGame.delaySeconds")) return Optional.of(BingoOptions.TELEPORT_TO_LOBBY_DELAY);
        for (var o : options.keySet()) {
            if (o.getConfigName().equals(name)) {
                return Optional.of(o);
            }
        }
        return Optional.empty();
    }

    public Set<ConfigurationOption<?>> getAvailableOptions() {
        return options.keySet();
    }
}
