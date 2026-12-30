package io.github.steaf23.bingoreloaded.matchlog;

import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;
import java.util.function.Consumer;

import static io.github.steaf23.bingoreloaded.data.config.BingoOptions.*;

record MatchLogOptions(boolean tasks, boolean spectators, boolean connections, boolean cancelled,
                       ZoneId zone, int retentionDays, boolean chinese) {
    static MatchLogOptions read(BingoConfigurationData config, Consumer<String> warn) {
        String timezone = config.getOptionValue(MATCH_LOG_TIMEZONE).trim();
        ZoneId zone = ZoneId.systemDefault();
        try {
            if (!"SYSTEM".equalsIgnoreCase(timezone)) zone = ZoneId.of(timezone);
        } catch (DateTimeException e) {
            warn.accept("Invalid match-logs.timezone " + timezone + ", using " + zone);
        }
        String language = config.getOptionValue(LANGUAGE).toLowerCase(Locale.ROOT);
        return new MatchLogOptions(config.getOptionValue(MATCH_LOG_TASKS), config.getOptionValue(MATCH_LOG_SPECTATORS),
                config.getOptionValue(MATCH_LOG_CONNECTIONS), config.getOptionValue(MATCH_LOG_CANCELLED), zone,
                config.getOptionValue(MATCH_LOG_RETENTION), language.matches("zh([_.-].*)?"));
    }
}
