package com.luismarcelo.creepypasta;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class CreepyConfig {
    public static boolean ENABLE_WORLD_DAMAGE = true;
    public static boolean ENABLE_CHAT_GLITCHES = true;
    public static boolean ENABLE_LIGHTNING = true;
    public static boolean ENABLE_DAY_NIGHT_GLITCH = true;
    public static int MAX_PHASE = 1000;
    public static int RANDOM_SCREAMER_MIN_TICKS = 20 * 60 * 6;
    public static int RANDOM_SCREAMER_EXTRA_TICKS = 20 * 60 * 6;

    private CreepyConfig() {}

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("creepypasta.properties");
        Properties defaults = new Properties();
        defaults.setProperty("enable_world_damage", "true");
        defaults.setProperty("enable_chat_glitches", "true");
        defaults.setProperty("enable_lightning", "true");
        defaults.setProperty("enable_day_night_glitch", "true");
        defaults.setProperty("max_phase", "1000");
        defaults.setProperty("random_screamer_min_ticks", String.valueOf(RANDOM_SCREAMER_MIN_TICKS));
        defaults.setProperty("random_screamer_extra_ticks", String.valueOf(RANDOM_SCREAMER_EXTRA_TICKS));

        Properties props = new Properties(defaults);
        try {
            if (Files.notExists(path)) {
                Files.createDirectories(path.getParent());
                try (Writer writer = Files.newBufferedWriter(path)) {
                    defaults.store(writer, "Full Creepypasta settings. WARNING: world damage modifies blocks.");
                }
            }
            try (Reader reader = Files.newBufferedReader(path)) {
                props.load(reader);
            }
        } catch (IOException e) {
            CreepyPastaMod.LOGGER.warn("Could not load creepypasta config, using defaults.", e);
        }

        ENABLE_WORLD_DAMAGE = Boolean.parseBoolean(props.getProperty("enable_world_damage", "true"));
        ENABLE_CHAT_GLITCHES = Boolean.parseBoolean(props.getProperty("enable_chat_glitches", "true"));
        ENABLE_LIGHTNING = Boolean.parseBoolean(props.getProperty("enable_lightning", "true"));
        ENABLE_DAY_NIGHT_GLITCH = Boolean.parseBoolean(props.getProperty("enable_day_night_glitch", "true"));
        MAX_PHASE = readInt(props, "max_phase", 1000);
        RANDOM_SCREAMER_MIN_TICKS = readInt(props, "random_screamer_min_ticks", 20 * 60 * 6);
        RANDOM_SCREAMER_EXTRA_TICKS = readInt(props, "random_screamer_extra_ticks", 20 * 60 * 6);
    }

    private static int readInt(Properties props, String key, int fallback) {
        try {
            return Integer.parseInt(props.getProperty(key, String.valueOf(fallback)).trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
