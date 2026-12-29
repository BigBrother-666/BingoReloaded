package io.github.steaf23.bingoreloaded.data.config;

import io.github.steaf23.bingoreloaded.lib.data.core.DataStorage;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

public class BingoFinishOption extends ConfigurationOption<BingoFinishOption.Goal> {
    public record Goal(BigDecimal value, boolean percentage) {
        public static final Goal FIRST_TEAM = new Goal(BigDecimal.ONE, false);

        public int requiredTeams(int teamCount) {
            if (percentage) {
                return value.multiply(BigDecimal.valueOf(teamCount)).movePointLeft(2)
                        .setScale(0, RoundingMode.CEILING).intValueExact();
            }
            return value.min(BigDecimal.valueOf(teamCount)).intValueExact();
        }

        @Override
        public String toString() {
            return value.toPlainString() + (percentage ? "%" : "");
        }
    }

    public BingoFinishOption(String name) {
        super(name);
    }

    @Override
    public Optional<Goal> fromString(String value) {
        String input = value.strip();
        boolean percentage = input.endsWith("%");
        if (!input.matches(percentage ? "[0-9]+(\\.[0-9]+)?%" : "[0-9]+")) {
            return Optional.empty();
        }
        BigDecimal amount = new BigDecimal(percentage ? input.substring(0, input.length() - 1) : input);
        if (amount.signum() <= 0 || (percentage && amount.compareTo(BigDecimal.valueOf(100)) > 0)) {
            return Optional.empty();
        }
        return Optional.of(new Goal(amount, percentage));
    }

    @Override
    public void toDataStorage(DataStorage storage, @NotNull Goal value) {
        storage.setString(getConfigName(), value.toString());
    }
}
