package io.github.steaf23.bingoreloaded.lib.data.core;

import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.lib.api.PaperServerSoftware;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Specific yaml data accessor for the config.yml file provided by Bukkit.
 */
public class ConfigDataAccessor extends YamlDataStorage implements DataAccessor
{
    private final PaperServerSoftware platform;

    public ConfigDataAccessor(PaperServerSoftware platform) {
        super(platform.getConfig());
        this.platform = platform;
    }

    /**
     * Not needed since this is the main config file.
     * @return empty string
     */
    @Override
    public String getLocation() {
        return "";
    }

    @Override
    public String getFileExtension() {
        return ".yml";
    }

    @Override
    public void load() {
        // Bukkit reloadConfig() logs malformed YAML and silently falls back to defaults.
        // Reject it before replacing Bukkit's current configuration.
        var candidate = new YamlConfiguration();
        try {
            candidate.load(new File(platform.getDataFolder(), "config.yml"));
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalArgumentException("Cannot read config.yml: " + e.getMessage(), e);
        }
        var defaults = platform.getConfig().getDefaults();
        if (defaults != null) {
            for (String key : defaults.getKeys(true)) {
                Object expected = defaults.get(key);
                Object value = candidate.get(key);
                if (value == null) continue;
                // The finish goal accepts counts and percentage strings and validates both on load.
                if (key.equals(BingoOptions.BINGO_TEAMS_TO_FINISH.getConfigName())) continue;
                if ((expected instanceof Boolean && !(value instanceof Boolean))
                        || (expected instanceof Integer && !(value instanceof Integer))
                        || (expected instanceof Double && !(value instanceof Number))
                        || (expected instanceof String && !(value instanceof String))
                        || (expected instanceof List<?> && !(value instanceof List<?>))
                        || (defaults.isConfigurationSection(key) && !candidate.isConfigurationSection(key))) {
                    throw new IllegalArgumentException("Invalid type for " + key);
                }
            }
        }
        String language = candidate.getString("language", "en_us.yml").replace(".yml", "");
        try (var resource = platform.getResource("languages/" + language + ".yml")) {
            if (resource == null) {
                throw new IllegalArgumentException("Unknown language " + language);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Cannot read language " + language, e);
        }
        platform.reloadConfig();
        config = platform.getConfig();
    }

    @Override
    public void saveChanges() {
        platform.saveConfig();
    }

    @Override
    public boolean isInternalReadOnly() {
        return false;
    }
}
