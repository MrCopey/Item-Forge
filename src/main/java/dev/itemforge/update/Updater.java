package dev.itemforge.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipFile;

/** Looks for a newer release on GitHub and, only when asked to, downloads it. */
public final class Updater {
    private static final Logger LOG = LoggerFactory.getLogger("itemforge");
    private static final String LATEST = "https://api.github.com/repos/MrCopey/Item-Forge/releases/latest";
    private static final String DOWNLOADS = "https://github.com/MrCopey/Item-Forge/releases/download/";

    public record Release(String version, String url, String sha256) {}

    public enum State { NONE, AVAILABLE, DOWNLOADING, READY, FAILED }

    private static volatile State state = State.NONE;
    private static volatile Release release;
    private static boolean hooked;

    private Updater() {}

    public static State state() {
        return state;
    }

    public static Release release() {
        return release;
    }

    private static ModContainer mod() {
        return FabricLoader.getInstance().getModContainer("itemforge").orElseThrow();
    }

    public static String currentVersion() {
        return mod().getMetadata().getVersion().getFriendlyString();
    }

    private static HttpClient http() {
        return HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10)).build();
    }

    private static HttpRequest get(String url) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "ItemForge")
                .timeout(Duration.ofSeconds(60)).build();
    }

    /** Checks in the background. Being offline is not an error worth showing. */
    public static void check() {
        CompletableFuture.runAsync(() -> {
            try {
                var response = http().send(get(LATEST), HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) return;
                JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                String version = json.get("tag_name").getAsString().replaceFirst("^v", "");
                if (!isNewer(version, currentVersion())) return;
                for (JsonElement element : json.getAsJsonArray("assets")) {
                    JsonObject asset = element.getAsJsonObject();
                    String url = asset.get("browser_download_url").getAsString();
                    JsonElement digest = asset.get("digest");
                    if (!asset.get("name").getAsString().equals("itemforge-" + version + ".jar")) continue;
                    // Only take a file from this project that GitHub has given a checksum for.
                    if (!url.startsWith(DOWNLOADS) || digest == null || digest.isJsonNull()) return;
                    release = new Release(version, url, digest.getAsString().replaceFirst("^sha256:", ""));
                    state = State.AVAILABLE;
                }
            } catch (Exception e) {
                LOG.info("Could not check for an Item Forge update: {}", e.toString());
            }
        });
    }

    static boolean isNewer(String candidate, String current) {
        String[] a = candidate.split("\\."), b = current.split("\\.");
        try {
            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                int x = i < a.length ? Integer.parseInt(a[i]) : 0;
                int y = i < b.length ? Integer.parseInt(b[i]) : 0;
                if (x != y) return x > y;
            }
        } catch (NumberFormatException e) {
            return false;
        }
        return false;
    }

    /** Downloads the release beside the current jar. It is swapped in once the game has closed. */
    public static void install() {
        if (state != State.AVAILABLE && state != State.FAILED) return;
        state = State.DOWNLOADING;
        Release wanted = release;
        CompletableFuture.runAsync(() -> {
            try {
                Path current = mod().getOrigin().getPaths().get(0).toAbsolutePath();
                if (!Files.isRegularFile(current) || !current.toString().endsWith(".jar")) {
                    throw new IOException("Item Forge is not running from a jar file");
                }
                // Not ending in .jar, so the game ignores it until it is moved into place.
                Path staged = current.resolveSibling("itemforge-" + wanted.version() + ".jar.update");
                Path part = current.resolveSibling(staged.getFileName() + ".part");
                var response = http().send(get(wanted.url()), HttpResponse.BodyHandlers.ofFile(part));
                if (response.statusCode() != 200) throw new IOException("Download failed: " + response.statusCode());
                String sha = HexFormat.of().formatHex(
                        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(part)));
                if (!sha.equalsIgnoreCase(wanted.sha256())) {
                    Files.delete(part);
                    throw new IOException("The download did not match its checksum");
                }
                try (ZipFile zip = new ZipFile(part.toFile())) {
                    if (zip.getEntry("fabric.mod.json") == null) throw new IOException("Not a Fabric mod");
                }
                Files.move(part, staged, StandardCopyOption.REPLACE_EXISTING);
                swapOnExit(current, staged, current.resolveSibling("itemforge-" + wanted.version() + ".jar"));
                state = State.READY;
            } catch (Exception e) {
                LOG.warn("Could not install the Item Forge update", e);
                state = State.FAILED;
            }
        });
    }

    private static synchronized void swapOnExit(Path current, Path staged, Path target) throws IOException {
        if (hooked) return;
        // The helper runs from a copy, so it holds no lock on anything in the mods folder.
        Path helper = Files.createTempFile("itemforge-update", ".jar");
        Files.copy(staged, helper, StandardCopyOption.REPLACE_EXISTING);
        String java = ProcessHandle.current().info().command()
                .orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        ProcessBuilder swap = new ProcessBuilder(java, "-cp", helper.toString(), Swap.class.getName(),
                Long.toString(ProcessHandle.current().pid()), current.toString(), staged.toString(), target.toString())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                swap.start();
            } catch (IOException e) {
                LOG.warn("Could not start the Item Forge updater", e);
            }
        }));
        hooked = true;
    }
}
