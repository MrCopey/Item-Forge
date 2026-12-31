package dev.itemforge.ui;

import dev.itemforge.update.Updater;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Starts as just a search box; items appear once something is typed. */
public class PickerScreen extends ForgeScreen {
    private record Entry(Item item, ItemStack icon, String name, String path, String search) {}

    private static final int CARD_H = 22, GAP = 2;

    private final List<Entry> all = new ArrayList<>();
    private List<Entry> results = List.of();
    private String query = "";
    private int scroll;

    private final Screen parent;
    private final Consumer<Item> onPick;

    public PickerScreen() {
        this(null, null);
    }

    /** Picks an item for another screen, then leaves it to {@code onPick} to decide what opens next. */
    public PickerScreen(Screen parent, Consumer<Item> onPick) {
        this.parent = parent;
        this.onPick = onPick;
        for (Item item : Registries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            String name = stack.getName().getString();
            var id = Registries.ITEM.getId(item);
            String search = (name + " " + id).toLowerCase(Locale.ROOT);
            all.add(new Entry(item, stack, name, id.getPath(), search));
        }
    }

    private void search(String text) {
        query = text;
        scroll = 0;
        String q = text.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) {
            results = List.of();
            return;
        }
        // Names that start with the search come first, then shorter names.
        results = all.stream()
                .filter(e -> e.search.contains(q))
                .sorted(Comparator.<Entry, Boolean>comparing(e -> !e.name.toLowerCase(Locale.ROOT).startsWith(q))
                        .thenComparingInt(e -> e.name.length()))
                .toList();
    }

    @Override
    protected void draw() {
        focusOn("search", query, this::search); // typing always goes to the search box

        boolean searching = !query.trim().isEmpty();
        int w = Math.min(width - 32, 240), x = (width - w) / 2;
        int y = searching ? 16 : height / 2 - 11;
        if (!searching) centered("Search for an item", width / 2, y - 18, TEXT);
        searchBox(x, y, w);
        // Also reachable from here, for anyone who chose "Later".
        if (!searching && onPick == null && Updater.state() != Updater.State.NONE) {
            button(width / 2 - 60, y + 32, 120, 17, "Update available", false,
                    () -> client.setScreen(new UpdateScreen(this)));
        }
        if (searching) drawResults(x, w, 46);
    }

    private void searchBox(int x, int y, int w) {
        field("search", x, y, w, 22, 24, "Type a name...", () -> query, this::search);
        magnifier(x + 8, y + 6);
    }

    private void drawResults(int x, int w, int top) {
        int bottom = height - 10;
        if (results.isEmpty()) {
            centered("Nothing found", width / 2, top + 16, DIM);
            return;
        }

        int contentH = results.size() * (CARD_H + GAP) - GAP, viewH = bottom - top;
        scroll = Math.max(0, Math.min(scroll, contentH - viewH));

        clipStart(x, top, x + w, bottom);
        for (int i = 0; i < results.size(); i++) {
            int cy = top + i * (CARD_H + GAP) - scroll;
            if (cy + CARD_H < top || cy > bottom) continue;
            Entry e = results.get(i);
            boolean over = hover(x, cy, w, CARD_H);
            ctx.fill(x, cy, x + w, cy + CARD_H, over ? HOVER : PANEL);
            if (i == 0) ctx.fill(x, cy, x + 2, cy + CARD_H, ACCENT);
            ctx.drawItem(e.icon, x + 6, cy + 3);
            fitted(e.name, x + 28, cy + 7, w - 32, TEXT);
            click(x, cy, w, CARD_H, () -> open(e));
        }
        clipEnd();

        if (contentH > viewH) {
            int bar = Math.max(16, viewH * viewH / contentH);
            int by = top + (viewH - bar) * scroll / (contentH - viewH);
            ctx.fill(x + w + 4, by, x + w + 6, by + bar, BORDER);
        }
    }

    private void open(Entry e) {
        if (onPick == null) {
            client.setScreen(new EditorScreen(e.item));
        } else {
            client.setScreen(parent);
            onPick.accept(e.item);
        }
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    private void centered(String s, int cx, int y, int color) {
        text(s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    private void magnifier(int x, int y) {
        box(x, y, 8, 8, FIELD, DIM);
        ctx.fill(x + 6, y + 6, x + 8, y + 8, DIM);
        ctx.fill(x + 8, y + 8, x + 10, y + 10, DIM);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (!results.isEmpty()) open(results.get(0));
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll -= (int) (vertical * (CARD_H + GAP));
        return true;
    }
}
