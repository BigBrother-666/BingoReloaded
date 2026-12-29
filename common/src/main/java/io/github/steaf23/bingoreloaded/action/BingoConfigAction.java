package io.github.steaf23.bingoreloaded.action;

import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.ConfigurationOption;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.lib.action.ActionResult;
import io.github.steaf23.bingoreloaded.lib.action.ActionTree;
import io.github.steaf23.bingoreloaded.lib.util.ComponentUtils;
import io.github.steaf23.bingoreloaded.util.BingoPlayerSender;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public class BingoConfigAction extends ActionTree {
    private final BingoConfigurationData configuration;

    public BingoConfigAction(BingoConfigurationData configuration) {
		super("bingoconfig", List.of("bingo.admin"));
		this.configuration = configuration;

        setAction((args) -> {
            if (getLastUser() == null) {
                return ActionResult.IGNORED;
            }

            if (args.length == 1) {
                return readOption(getLastUser(), args[0]);
            }
            if (args.length >= 2) {
                return writeOption(getLastUser(), args[0], String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            }

            return ActionResult.INCORRECT_USE;
        }).addTabCompletion(args ->
                switch (args.length) {
                    case 1 -> allOptionKeys(true);
                    default -> List.of();
                })
                .addUsage("<option> [new_value]");
    }

    private ActionResult readOption(Audience sender, String optionKey) {
        Optional<ConfigurationOption<?>> someOption = configuration.getOptionFromName(optionKey);

        if (someOption.isEmpty()) {
            BingoPlayerSender.sendMessage(ComponentUtils.MINI_BUILDER.deserialize("Config option '<red>" + optionKey + "</red>' doesn't exist."), sender);
            return ActionResult.INCORRECT_USE;
        }

        ConfigurationOption<?> option = someOption.get();
        String value = configuration.getOptionValue(option).toString();

        BingoPlayerSender.sendMessage(
                ComponentUtils.MINI_BUILDER.deserialize("Config option <yellow>" + optionKey + "</yellow> is set to: ")
                        .append(Component.text(value).color(getColorOfOptionValue(value))), sender);
        return ActionResult.SUCCESS;
    }

    private ActionResult writeOption(Audience sender, String optionKey, String value) {
        Optional<ConfigurationOption<?>> someOption = configuration.getOptionFromName(optionKey);

        if (someOption.isEmpty()) {
            BingoPlayerSender.sendMessage(ComponentUtils.MINI_BUILDER.deserialize("Config option '<red>" + optionKey + "</red>' doesn't exist."), sender);
            return ActionResult.INCORRECT_USE;
        }

        ConfigurationOption<?> option = someOption.get();

        if (option.isLocked()) {
            BingoPlayerSender.sendMessage(ComponentUtils.MINI_BUILDER.deserialize("<red>This option is not (yet) available, please wait for a future update.</red>"), sender);
            return ActionResult.INCORRECT_USE;
        }
        if (!option.canBeEdited()) {
            BingoPlayerSender.sendMessage(ComponentUtils.MINI_BUILDER.deserialize("<red>This option cannot be changed in-game. Please change it in the config.yml file and restart the server."), sender);
            return ActionResult.IGNORED; // logically this is incorrect_use but technically the command was not used incorrectly.
        }
        if (!configuration.setOptionValueFromString(option, value)) {
            BingoPlayerSender.sendMessage(ComponentUtils.MINI_BUILDER.deserialize("The value of option <yellow>" + optionKey + "</yellow> cannot be set to value <red>" + value), sender);
            return ActionResult.IGNORED; // logically this is incorrect_use but technically the command was not used incorrectly.
        }

        if (option.requiresRestart()) {
            BingoPlayerSender.sendMessage(Component.text("Saved " + optionKey + ". Restart the server to apply it.", NamedTextColor.GOLD), sender);
            return ActionResult.SUCCESS;
        }

        String newValue = configuration.getOptionValue(option).toString();

        BingoPlayerSender.sendMessage(ComponentUtils.MINI_BUILDER.deserialize("Value of option <yellow>" + optionKey + "</yellow> has been set to: ")
                .append(Component.text(newValue).color(getColorOfOptionValue(newValue))), sender);
        if (option == BingoOptions.LANGUAGE || option == BingoOptions.DISABLE_SCOREBOARD_SIDEBAR
                || option == BingoOptions.ENABLE_DEBUG_LOGGING || option == BingoOptions.MINIMUM_PLAYER_COUNT) {
            BingoPlayerSender.sendMessage(Component.text("Run /bingo reload config to refresh the current settings.", NamedTextColor.GOLD), sender);
        } else if (option.getEditUpdateTime() == ConfigurationOption.EditUpdateTime.AFTER_SESSION) {
            BingoPlayerSender.sendMessage(Component.text("This option applies to new sessions.", NamedTextColor.GOLD), sender);
        } else if (option.getEditUpdateTime() == ConfigurationOption.EditUpdateTime.AFTER_GAME) {
            BingoPlayerSender.sendMessage(Component.text("This option may take effect in the next game.", NamedTextColor.GOLD), sender);
        }

        return ActionResult.SUCCESS;
    }
    private List<String> allOptionKeys() {
        return allOptionKeys(false);
    }

    private List<String> allOptionKeys(boolean onlyEditable) {
        return configuration.getAvailableOptions().stream()
                .filter(o -> o.canBeEdited() || !onlyEditable)
                .map(ConfigurationOption::getConfigName)
                .toList();
    }

    private static boolean isValueNumeric(String value) {
        return value.matches("-?\\d+(\\.\\d+)?");
    }

    private TextColor getColorOfOptionValue(String value) {
        TextColor result = NamedTextColor.BLUE;
        if (BingoConfigAction.isValueNumeric(value)) {
            result = NamedTextColor.AQUA;
        }
        else if (value.equals("false")) {
            result = NamedTextColor.RED;
        }
        else if (value.equals("true")) {
            result = NamedTextColor.GREEN;
        }
		else if (value.equals("null")) {
			result = NamedTextColor.DARK_PURPLE;
		}

        return result;
    }
}
