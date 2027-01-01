package io.github.steaf23.bingoreloaded.data.config;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class CommandRestrictionMatcher {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private final List<String> rules;

    public CommandRestrictionMatcher(List<String> commands) {
        rules = commands.stream()
                .map(CommandRestrictionMatcher::normalize)
                .filter(rule -> !rule.isEmpty())
                .distinct()
                .toList();
    }

    private static String normalize(String input) {
        String command = input.strip();
        if (command.startsWith("/")) command = command.substring(1).stripLeading();
        return WHITESPACE.matcher(command).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    public boolean matches(String input) {
        String command = normalize(input);
        if (matchesPrefix(command)) return true;

        // Only the command label can supply a namespace, never an argument.
        int colon = command.indexOf(':');
        int space = command.indexOf(' ');
        return colon > 0 && (space < 0 || colon < space) && matchesPrefix(command.substring(colon + 1));
    }

    private boolean matchesPrefix(String command) {
        for (String rule : rules) {
            if (command.startsWith(rule) && (command.length() == rule.length() || command.charAt(rule.length()) == ' ')) {
                return true;
            }
        }
        return false;
    }
}
