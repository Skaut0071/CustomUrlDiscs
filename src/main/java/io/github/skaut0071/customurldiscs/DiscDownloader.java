package io.github.skaut0071.customurldiscs;

import net.minecraft.client.Minecraft;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class DiscDownloader {
    public static final String PACK_NAME = "CustomUrlDiscs";
    public static final String PACK_ID = "file/" + PACK_NAME;
    private static final Pattern PERCENT_PATTERN = Pattern.compile("(\\d{1,3}(?:\\.\\d+)?)%");

    public static Path getPackRoot() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("resourcepacks")
                .resolve(PACK_NAME);
    }

    public static Path getRecordsDir() {
        return getPackRoot()
                .resolve("assets")
                .resolve("minecraft")
                .resolve("sounds")
                .resolve("records");
    }

    public static Path getLangFile() {
        return getPackRoot()
                .resolve("assets")
                .resolve("minecraft")
                .resolve("lang")
                .resolve("en_us.json");
    }

    public static boolean isPackEnabled() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.resourcePacks.contains(PACK_ID);
    }

    public static void enablePackAndReload() {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.resourcePacks.contains(PACK_ID)) {
            mc.options.resourcePacks.add(PACK_ID);
            mc.options.save();
        }
        mc.reloadResourcePacks();
    }

    private static boolean autoEnableDone = false;
    private static int autoEnableTicks = 0;

    /** Enables the pack automatically, once per game session, as soon as the client is up (title screen or later). */
    public static void autoEnableOnce(Minecraft mc) {
        if (autoEnableDone) return;
        // wait ~5s after startup so the initial resource load has finished
        if (++autoEnableTicks < 100) return;
        autoEnableDone = true;
        ensureResourcePackExists();
        if (!isPackEnabled()) {
            enablePackAndReload();
        }
    }

    public static void ensureResourcePackExists() {
        try {
            Path packRoot = getPackRoot();
            Files.createDirectories(getRecordsDir());

            Path mcmeta = packRoot.resolve("pack.mcmeta");
            // Resource pack format 97.x (Minecraft 26.3). Rewritten whenever it differs so old packs get fixed.
            String json = """
                    {
                      "pack": {
                        "description": "CustomUrlDiscs (Auto-generated)",
                        "min_format": [97, 0],
                        "max_format": [97, 999]
                      }
                    }
                    """;
            if (!Files.exists(mcmeta) || !json.equals(Files.readString(mcmeta, StandardCharsets.UTF_8))) {
                Files.writeString(mcmeta, json, StandardCharsets.UTF_8);
            }
            Path packPng = packRoot.resolve("pack.png");
            if (!Files.exists(packPng)) {
                try (java.io.InputStream in = DiscDownloader.class.getResourceAsStream("/icon.png")) {
                    if (in != null) Files.copy(in, packPng);
                }
            }
            DiscConfig.load();
            writeLangOverrides();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static String escapeJson(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    public static void writeLangOverrides() {
        try {
            Path langFile = getLangFile();
            List<String> entries = new ArrayList<>();

            for (String key : DiscConfig.allKeys()) {
                if (key.endsWith(".title") || key.endsWith(".start") || key.endsWith(".end")) {
                    continue;
                }
                String title = DiscConfig.getTitle(key);
                if (title.isBlank()) continue;

                String escaped = escapeJson(title);
                entries.add("  \"jukebox_song.minecraft." + key + "\": \"" + escaped + "\"");
                entries.add("  \"item.minecraft.music_disc_" + key + ".desc\": \"" + escaped + "\"");
            }

            if (entries.isEmpty()) {
                Files.deleteIfExists(langFile);
                return;
            }

            Files.createDirectories(langFile.getParent());
            String json = "{\n" + String.join(",\n", entries) + "\n}\n";
            Files.writeString(langFile, json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static boolean isLocalFilePath(String input) {
        try {
            Path p = Path.of(input);
            return Files.isRegularFile(p);
        } catch (Exception e) {
            return false;
        }
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    public static void downloadAndReplace(String discName,
                                          String source,
                                          String customTitle,
                                          String startTime,
                                          String endTime,
                                          boolean normalizeVolume,
                                          Consumer<String> onStatus,
                                          Consumer<Float> onProgress,
                                          Consumer<Boolean> onComplete) {
        CompletableFuture.runAsync(() -> {
            try {
                ensureResourcePackExists();
                Path recordsDir = getRecordsDir();
                Path tempBase = recordsDir.resolve(discName + "_tmp");
                Path finalOgg = recordsDir.resolve(discName + ".ogg");

                if (isLocalFilePath(source)) {
                    convertLocalFile(discName, Path.of(source), customTitle, startTime, endTime,
                            normalizeVolume, finalOgg, onStatus, onProgress, onComplete);
                    return;
                }

                onProgress.accept(0.03f);
                String ytDlpCmd = ToolManager.ensureYtDlp(onStatus);

                onProgress.accept(0.08f);
                onStatus.accept("§eStarting yt-dlp...");

                StringBuilder ffmpegArgs = new StringBuilder("-ac 1 -ar 44100");
                if (normalizeVolume) {
                    ffmpegArgs.append(" -af loudnorm");
                }
                if (startTime != null && !startTime.isBlank()) {
                    ffmpegArgs.append(" -ss ").append(startTime.trim());
                }
                if (endTime != null && !endTime.isBlank()) {
                    ffmpegArgs.append(" -to ").append(endTime.trim());
                }

                ProcessBuilder pb = new ProcessBuilder(
                        ytDlpCmd,
                        "--no-playlist",
                        "--newline",
                        "--no-simulate",
                        "--print", "TITLE:%(title)s",
                        "-x",
                        "--audio-format", "vorbis",
                        "--postprocessor-args", "ffmpeg:" + ffmpegArgs,
                        "-o", tempBase.toString() + ".%(ext)s",
                        "--force-overwrites",
                        source
                );
                pb.redirectErrorStream(true);
                Process process = pb.start();

                String lastLine = "";
                String detectedTitle = "";
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.isBlank()) continue;
                        String trimmed = line.trim();
                        System.out.println("[CustomUrlDiscs] " + trimmed);

                        if (trimmed.startsWith("TITLE:")) {
                            detectedTitle = trimmed.substring("TITLE:".length()).trim();
                            continue;
                        }

                        lastLine = trimmed;

                        if (trimmed.contains("[download]")) {
                            Matcher m = PERCENT_PATTERN.matcher(trimmed);
                            if (m.find()) {
                                float pct = Float.parseFloat(m.group(1));
                                float mapped = 0.08f + (Math.min(pct, 100f) / 100f) * 0.72f;
                                onProgress.accept(mapped);
                                onStatus.accept(String.format("§eDownloading... %.1f%%", pct));
                            }
                        } else if (trimmed.contains("[ExtractAudio]") || trimmed.contains("ffmpeg")) {
                            onProgress.accept(0.85f);
                            onStatus.accept(normalizeVolume ? "§eConverting & normalizing..." : "§eConverting to Ogg Vorbis...");
                        }
                    }
                }

                int exitCode = process.waitFor();

                Path downloadedOgg = recordsDir.resolve(discName + "_tmp.ogg");
                if (exitCode != 0 || !Files.exists(downloadedOgg)) {
                    String shortErr = lastLine.length() > 52 ? lastLine.substring(0, 52) + "..." : lastLine;
                    onProgress.accept(0f);
                    onStatus.accept("§cFailed (" + exitCode + "): " + shortErr);
                    onComplete.accept(false);
                    return;
                }

                String finalTitle = (customTitle != null && !customTitle.isBlank()) ? customTitle.trim() : detectedTitle;
                Files.deleteIfExists(finalOgg);
                Files.move(downloadedOgg, finalOgg);
                DiscConfig.setDisc(discName, source, finalTitle, startTime, endTime);
                writeLangOverrides();

                finishReload(discName, finalTitle, onStatus, onProgress, onComplete);
            } catch (Exception e) {
                onProgress.accept(0f);
                onStatus.accept("§cError: " + e.getMessage());
                onComplete.accept(false);
            }
        });
    }

    private static void convertLocalFile(String discName,
                                         Path inputFile,
                                         String customTitle,
                                         String startTime,
                                         String endTime,
                                         boolean normalizeVolume,
                                         Path finalOgg,
                                         Consumer<String> onStatus,
                                         Consumer<Float> onProgress,
                                         Consumer<Boolean> onComplete) throws IOException, InterruptedException {
        onProgress.accept(0.25f);
        onStatus.accept(normalizeVolume ? "§eConverting & normalizing local file..." : "§eConverting local file...");

        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg");
        cmd.add("-y");
        if (startTime != null && !startTime.isBlank()) {
            cmd.add("-ss");
            cmd.add(startTime.trim());
        }
        cmd.add("-i");
        cmd.add(inputFile.toAbsolutePath().toString());
        if (endTime != null && !endTime.isBlank()) {
            cmd.add("-to");
            cmd.add(endTime.trim());
        }
        cmd.add("-vn");
        cmd.add("-ac");
        cmd.add("1");
        cmd.add("-ar");
        cmd.add("44100");
        if (normalizeVolume) {
            cmd.add("-af");
            cmd.add("loudnorm");
        }
        cmd.add("-c:a");
        cmd.add("libvorbis");
        cmd.add("-q:a");
        cmd.add("5");
        cmd.add(finalOgg.toAbsolutePath().toString());

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        String lastLine = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    lastLine = line.trim();
                    System.out.println("[CustomUrlDiscs] " + lastLine);
                }
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0 || !Files.exists(finalOgg)) {
            String shortErr = lastLine.length() > 52 ? lastLine.substring(0, 52) + "..." : lastLine;
            onProgress.accept(0f);
            onStatus.accept("§cffmpeg failed (" + exitCode + "): " + shortErr);
            onComplete.accept(false);
            return;
        }

        String defaultTitle = stripExtension(inputFile.getFileName().toString());
        String finalTitle = (customTitle != null && !customTitle.isBlank()) ? customTitle.trim() : defaultTitle;
        DiscConfig.setDisc(discName, inputFile.toAbsolutePath().toString(), finalTitle, startTime, endTime);
        writeLangOverrides();

        finishReload(discName, finalTitle, onStatus, onProgress, onComplete);
    }

    private static void finishReload(String discName,
                                     String finalTitle,
                                     Consumer<String> onStatus,
                                     Consumer<Float> onProgress,
                                     Consumer<Boolean> onComplete) {
        onProgress.accept(0.95f);
        onStatus.accept("§aSaved! Reloading packs...");
        Minecraft.getInstance().execute(() -> {
            Minecraft.getInstance().reloadResourcePacks();
            onProgress.accept(1.0f);
            if (!finalTitle.isBlank()) {
                onStatus.accept("§aDone! '" + discName + "' → " + finalTitle);
            } else {
                onStatus.accept("§aDone! Replaced '" + discName + "'.");
            }
            onComplete.accept(true);
        });
    }

    public static void resetDisc(String discName, Consumer<String> onStatus, Consumer<Boolean> onComplete) {
        CompletableFuture.runAsync(() -> {
            try {
                Path ogg = getRecordsDir().resolve(discName + ".ogg");
                Files.deleteIfExists(ogg);
                DiscConfig.removeDisc(discName);
                writeLangOverrides();

                onStatus.accept("§eReset '" + discName + "'. Reloading packs...");
                Minecraft.getInstance().execute(() -> {
                    Minecraft.getInstance().reloadResourcePacks();
                    onStatus.accept("§a'" + discName + "' restored to default.");
                    onComplete.accept(true);
                });
            } catch (IOException e) {
                onStatus.accept("§cReset failed: " + e.getMessage());
                onComplete.accept(false);
            }
        });
    }

    public static void resetAll(Consumer<String> onStatus, Consumer<Boolean> onComplete) {
        CompletableFuture.runAsync(() -> {
            try {
                Path recordsDir = getRecordsDir();
                if (Files.exists(recordsDir)) {
                    try (Stream<Path> files = Files.list(recordsDir)) {
                        for (Path file : files.toList()) {
                            if (file.getFileName().toString().endsWith(".ogg")) {
                                Files.deleteIfExists(file);
                            }
                        }
                    }
                }
                DiscConfig.clearAll();
                writeLangOverrides();

                onStatus.accept("§eCleared all discs. Reloading packs...");
                Minecraft.getInstance().execute(() -> {
                    Minecraft.getInstance().reloadResourcePacks();
                    onStatus.accept("§aAll discs restored to default.");
                    onComplete.accept(true);
                });
            } catch (IOException e) {
                onStatus.accept("§cReset all failed: " + e.getMessage());
                onComplete.accept(false);
            }
        });
    }

    public static void exportPackZip(Consumer<String> onStatus, Consumer<Boolean> onComplete) {
        CompletableFuture.runAsync(() -> {
            try {
                ensureResourcePackExists();
                Path packRoot = getPackRoot();
                Path zipPath = packRoot.getParent().resolve("CustomUrlDiscs-export.zip");

                try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath));
                     Stream<Path> paths = Files.walk(packRoot)) {
                    for (Path p : paths.toList()) {
                        if (Files.isDirectory(p)) continue;
                        String entryName = packRoot.relativize(p).toString().replace('\\', '/');
                        zos.putNextEntry(new ZipEntry(entryName));
                        Files.copy(p, zos);
                        zos.closeEntry();
                    }
                }

                onStatus.accept("§aExported: resourcepacks/CustomUrlDiscs-export.zip");
                onComplete.accept(true);
            } catch (IOException e) {
                onStatus.accept("§cExport failed: " + e.getMessage());
                onComplete.accept(false);
            }
        });
    }
}