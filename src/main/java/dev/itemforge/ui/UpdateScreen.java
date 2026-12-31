package dev.itemforge.ui;

import dev.itemforge.update.Updater;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Offers a new version. Nothing is downloaded unless the player presses Update. */
public class UpdateScreen extends ForgeScreen {
    private final Screen parent;

    public UpdateScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    protected void draw() {
        int w = Math.min(260, width - 20), h = 116, x = (width - w) / 2, y = (height - h) / 2;
        window(x, y, w, h);
        var release = Updater.release();
        if (release == null) {
            close();
            return;
        }
        String title = "Item Forge " + release.version();
        String message = switch (Updater.state()) {
            case DOWNLOADING -> "Downloading...";
            case READY -> "Downloaded. It installs when the game closes; then start Minecraft again.";
            case FAILED -> "The update did not work. Your current version is unchanged.";
            default -> "A new version is available. You have " + Updater.currentVersion() + ".";
        };
        text(title, x + 12, y + 12, ACCENT);
        int line = y + 30;
        for (var wrapped : textRenderer.wrapLines(Text.literal(message), w - 24)) {
            ctx.drawText(textRenderer, wrapped, x + 12, line, TEXT, false);
            line += 11;
        }

        int bw = (w - 30) / 2, by = y + h - 28;
        switch (Updater.state()) {
            case READY -> {
                button(x + 12, by, bw, 18, "Close game now", true, client::scheduleStop);
                button(x + 18 + bw, by, bw, 18, "Keep playing", false, this::close);
            }
            case DOWNLOADING -> button(x + 18 + bw, by, bw, 18, "Hide", false, this::close);
            default -> {
                button(x + 12, by, bw, 18, Updater.state() == Updater.State.FAILED ? "Try again" : "Update", true,
                        Updater::install);
                button(x + 18 + bw, by, bw, 18, "Later", false, this::close);
            }
        }
    }
}
