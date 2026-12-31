package dev.itemforge.ui;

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

    private static final int CARD_H = 46, GAP = 4;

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
        int w = Math.min(width - 32, 400), x = (width - w) / 2;
        if (!searching) {
            int y = height / 2 - 52;
            window(x - 10, y, w + 20, 104);
            banner("ITEM FORGE", width / 2, y - 7);
            centered("What do you want to make?", width / 2, y + 18, TEXT);
            searchBox(x + 6, y + 36, w - 12);
            centered("Start typing to see items", width / 2, y + 68, DIM);
            centered("Enter picks the first result  -  Esc closes", width / 2, y + 82, HINT);
            return;
        }
        window(x - 10, 12, w + 20, height - 18);
        banner("ITEM FORGE", width / 2, 5);
        searchBox(x, 28, w);
        drawResults(x, w - 8, 56);
    }

    private void searchBox(int x, int y, int w) {
        field("search", x, y, w, 22, 24, "Search items by name or id...", () -> query, this::search);
        magnifier(x + 8, y + 6);
    }

    private void drawResults(int x, int w, int top) {
        int bottom = height - 26;
        if (results.isEmpty()) {
            centered("No items match \"" + query.trim() + "\"", width / 2, top + 20, DIM);
            return;
        }

        int cols = Math.max(1, (w + GAP) / (68 + GAP));
        int cardW = (w - (cols - 1) * GAP) / cols;
        int rows = (results.size() + cols - 1) / cols;
        int contentH = rows * (CARD_H + GAP) - GAP, viewH = bottom - top;
        scroll = Math.max(0, Math.min(scroll, contentH - viewH));

        Entry hovered = null;
        clipStart(x, top, x + w, bottom);
        for (int i = 0; i < results.size(); i++) {
            int cx = x + (i % cols) * (cardW + GAP), cy = top + (i / cols) * (CARD_H + GAP) - scroll;
            if (cy + CARD_H < top || cy > bottom) continue;
            Entry e = results.get(i);
            boolean over = hover(cx, cy, cardW, CARD_H);
            if (over) hovered = e;
            box(cx, cy, cardW, CARD_H, over ? HOVER : PANEL_2, over ? ACCENT : i == 0 ? ACCENT_2 : BORDER);
            var m = ctx.getMatrices();
            m.pushMatrix();
            m.translate(cx + cardW / 2f - 12, cy + 4);
            m.scale(1.5f, 1.5f);
            ctx.drawItem(e.icon, 0, 0);
            m.popMatrix();
            int nw = Math.min(cardW - 6, textRenderer.getWidth(e.name));
            fitted(e.name, cx + (cardW - nw) / 2, cy + 33, cardW - 6, TEXT);
            click(cx, cy, cardW, CARD_H, () -> open(e));
        }
        clipEnd();

        if (contentH > viewH) {
            int bar = Math.max(16, viewH * viewH / contentH);
            int by = top + (viewH - bar) * scroll / (contentH - viewH);
            box(x + w + 3, top, 6, viewH, WOOD, WOOD_DARK);
            box(x + w + 3, by, 6, bar, BRASS, WOOD_DARK);
        }
        centered(results.size() == 1 ? "1 item" : results.size() + " items", width / 2, height - 21, DIM);
        if (hovered != null) {
            ctx.drawTooltip(textRenderer, Text.literal(hovered.name + " (" + hovered.path + ")"), mx, my);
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
