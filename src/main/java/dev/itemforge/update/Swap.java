package dev.itemforge.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Runs in its own Java process after the game closes, because a jar that is in use cannot be replaced.
 * It may only use the JDK: nothing else is on its class path.
 * Arguments: the game's process id, the old jar, the downloaded file, the new jar.
 */
public final class Swap {
    private Swap() {}

    public static void main(String[] args) throws Exception {
        var game = ProcessHandle.of(Long.parseLong(args[0]));
        if (game.isPresent()) game.get().onExit().get();
        swap(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]));
    }

    static void swap(Path oldJar, Path staged, Path newJar) throws InterruptedException {
        if (!Files.exists(staged)) return;
        // Windows can hold the old jar for a moment after the game has gone.
        for (int attempt = 0; attempt < 60; attempt++) {
            try {
                Files.deleteIfExists(oldJar);
                Files.move(staged, newJar, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (IOException e) {
                Thread.sleep(500);
            }
        }
        // Still locked: the old jar stays, and the next game session offers the update again.
    }
}
