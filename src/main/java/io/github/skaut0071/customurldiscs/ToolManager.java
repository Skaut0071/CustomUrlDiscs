package io.github.skaut0071.customurldiscs;

import net.minecraft.client.Minecraft;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

public class ToolManager {
    private static final String YT_DLP_WIN_URL =
            "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe";
    private static final String YT_DLP_UNIX_URL =
            "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp";

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private static Path getBinDir() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("customurldiscs")
                .resolve("bin");
    }

    public static Path getConsentFile() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("customurldiscs")
                .resolve("consent.properties");
    }

    /** True once the user accepted the external download notice (saved on disk). */
    public static boolean hasConsent() {
        try {
            Path f = getConsentFile();
            return Files.exists(f) && Files.readString(f, StandardCharsets.UTF_8).contains("accepted=true");
        } catch (IOException e) {
            return false;
        }
    }

    public static void saveConsent() {
        try {
            Path f = getConsentFile();
            Files.createDirectories(f.getParent());
            Files.writeString(f, "accepted=true\naccepted_at=" + java.time.Instant.now() + "\ntool=yt-dlp\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** True when using a URL would make the mod download yt-dlp and the user has not accepted the notice yet. */
    public static boolean needsDownloadConsent() {
        return !hasConsent() && findYtDlpCommand() == null;
    }

    public static Path getLocalYtDlpPath() {
        return getBinDir().resolve(isWindows() ? "yt-dlp.exe" : "yt-dlp");
    }

    public static String findYtDlpCommand() {
        if (isCommandAvailable("yt-dlp", "--version")) {
            return "yt-dlp";
        }
        Path localBin = getLocalYtDlpPath();
        if (Files.exists(localBin)) {
            return localBin.toAbsolutePath().toString();
        }
        return null;
    }

    public static boolean isYtDlpAvailable() {
        return findYtDlpCommand() != null;
    }

    public static boolean isFfmpegAvailable() {
        return isCommandAvailable("ffmpeg", "-version");
    }

    public static boolean isDenoAvailable() {
        return isCommandAvailable("deno", "--version");
    }

    public static String ensureYtDlp(Consumer<String> onStatus) throws IOException, InterruptedException {
        String existing = findYtDlpCommand();
        if (existing != null) {
            return existing;
        }

        if (!hasConsent()) {
            throw new IOException("Download not accepted. Use local files only, or accept the notice first.");
        }
        onStatus.accept("§eFirst run: downloading yt-dlp...");
        Files.createDirectories(getBinDir());

        Path localBin = getLocalYtDlpPath();
        String url = isWindows() ? YT_DLP_WIN_URL : YT_DLP_UNIX_URL;
        Path tempFile = getBinDir().resolve(isWindows() ? "yt-dlp.exe.tmp" : "yt-dlp.tmp");

        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .connectTimeout(Duration.ofSeconds(15))
                .build();

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(2))
                .header("User-Agent", "CustomUrlDiscs-Mod/1.0")
                .GET()
                .build();

        HttpResponse<Path> response = client.send(request, HttpResponse.BodyHandlers.ofFile(tempFile));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            Files.deleteIfExists(tempFile);
            throw new IOException("Failed to download yt-dlp (HTTP " + response.statusCode() + ")");
        }

        Files.move(tempFile, localBin, StandardCopyOption.REPLACE_EXISTING);

        if (!isWindows()) {
            try {
                Files.setPosixFilePermissions(localBin, Set.of(
                        PosixFilePermission.OWNER_READ,
                        PosixFilePermission.OWNER_WRITE,
                        PosixFilePermission.OWNER_EXECUTE,
                        PosixFilePermission.GROUP_READ,
                        PosixFilePermission.GROUP_EXECUTE,
                        PosixFilePermission.OTHERS_READ,
                        PosixFilePermission.OTHERS_EXECUTE
                ));
            } catch (UnsupportedOperationException ignored) {
                localBin.toFile().setExecutable(true);
            }
        }

        return localBin.toAbsolutePath().toString();
    }

    public static String updateYtDlp(Consumer<String> onStatus) throws IOException, InterruptedException {
        String cmd = ensureYtDlp(onStatus);
        onStatus.accept("§eUpdating yt-dlp...");
        ProcessBuilder pb = new ProcessBuilder(cmd, "-U");
        pb.redirectErrorStream(true);
        Process p = pb.start();

        String lastLine = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    lastLine = line.trim();
                    System.out.println("[CustomUrlDiscs] " + lastLine);
                }
            }
        }
        int exit = p.waitFor();
        if (exit != 0) {
            return "§eUpdate note: " + shorten(lastLine, 48);
        }
        return "§a" + shorten(lastLine.isBlank() ? "yt-dlp updated!" : lastLine, 52);
    }

    public static String pickLocalAudioFile() {
        try {
            ProcessBuilder pb;
            if (isWindows()) {
                String script =
                        "Add-Type -AssemblyName System.Windows.Forms; " +
                        "$d = New-Object System.Windows.Forms.OpenFileDialog; " +
                        "$d.Filter = 'Audio Files (*.mp3;*.wav;*.ogg;*.flac;*.m4a)|*.mp3;*.wav;*.ogg;*.flac;*.m4a|All Files (*.*)|*.*'; " +
                        "if ($d.ShowDialog() -eq 'OK') { Write-Output $d.FileName }";
                pb = new ProcessBuilder("powershell", "-NoProfile", "-STA", "-Command", script);
            } else {
                pb = new ProcessBuilder(
                        "zenity", "--file-selection",
                        "--title=Select audio file",
                        "--file-filter=Audio | *.mp3 *.wav *.ogg *.flac *.m4a"
                );
            }
            pb.redirectErrorStream(false);
            Process p = pb.start();
            String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            p.getErrorStream().readAllBytes();
            p.waitFor();
            return output.isBlank() ? null : output;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isCommandAvailable(String command, String arg) {
        try {
            Process p = new ProcessBuilder(command, arg)
                    .redirectErrorStream(true)
                    .start();
            p.getInputStream().readAllBytes();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String shorten(String s, int max) {
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }
}