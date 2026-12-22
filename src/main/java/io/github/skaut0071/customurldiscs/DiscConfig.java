package io.github.skaut0071.customurldiscs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;

public class DiscConfig {
    private static final Properties DATA = new Properties();
    private static final String TITLE_SUFFIX = ".title";
    private static final String START_SUFFIX = ".start";
    private static final String END_SUFFIX = ".end";
    private static boolean loaded = false;

    private static Path getConfigFile() {
        return DiscDownloader.getPackRoot().resolve("urls.properties");
    }

    public static synchronized void load() {
        if (loaded) return;
        DATA.clear();
        Path file = getConfigFile();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                DATA.load(in);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        loaded = true;
    }

    public static synchronized void save() {
        try {
            Path file = getConfigFile();
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                DATA.store(out, "CustomUrlDiscs - saved URLs, titles, and trim settings");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static synchronized String getUrl(String discName) {
        load();
        return DATA.getProperty(discName, "");
    }

    public static synchronized String getTitle(String discName) {
        load();
        return DATA.getProperty(discName + TITLE_SUFFIX, "");
    }

    public static synchronized String getStart(String discName) {
        load();
        return DATA.getProperty(discName + START_SUFFIX, "");
    }

    public static synchronized String getEnd(String discName) {
        load();
        return DATA.getProperty(discName + END_SUFFIX, "");
    }

    public static synchronized boolean hasCustomUrl(String discName) {
        load();
        return !DATA.getProperty(discName, "").isBlank();
    }

    public static synchronized void setDisc(String discName, String url, String title, String start, String end) {
        load();
        if (url == null || url.isBlank()) {
            removeDisc(discName);
            return;
        }
        DATA.setProperty(discName, url.trim());

        setOrRemove(discName + TITLE_SUFFIX, title);
        setOrRemove(discName + START_SUFFIX, start);
        setOrRemove(discName + END_SUFFIX, end);
        save();
    }

    private static void setOrRemove(String key, String value) {
        if (value != null && !value.isBlank()) {
            DATA.setProperty(key, value.trim());
        } else {
            DATA.remove(key);
        }
    }

    public static synchronized void removeDisc(String discName) {
        load();
        DATA.remove(discName);
        DATA.remove(discName + TITLE_SUFFIX);
        DATA.remove(discName + START_SUFFIX);
        DATA.remove(discName + END_SUFFIX);
        save();
    }

    public static synchronized void clearAll() {
        load();
        DATA.clear();
        save();
    }

    public static synchronized Set<String> allKeys() {
        load();
        return Set.copyOf(DATA.stringPropertyNames());
    }
}