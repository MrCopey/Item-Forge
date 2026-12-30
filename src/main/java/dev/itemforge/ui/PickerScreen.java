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

    private static final int CARD_H = 26, GAP = 4;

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
        int w = Math.min(width - 24, 420), x = (width - w) / 2;
        int searchY = searching ? 30 : height / 2 - 14;

        if (searching) {
            centered("ITEM FORGE", width / 2, 12, ACCENT);
        } else {
            title(height / 2 - 62);
            centered("What do you want to make?", width / 2, height / 2 - 34, DIM);
        }

        // soft glow behind the search box
        box(x - 2, searchY - 2, w + 4, 32, 0x338B6CFF, 0x228B6CFF);
        field("search", x, searchY, w, 28, 28, "Search items by name or id...", () -> query, this::search);
        magnifier(x + 10, searchY + 9);
        ctx.fillGradient(x + 12, searchY + 27, x + w / 2, searchY + 28, ACCENT, ACCENT_2);
        ctx.fill(x + w / 2, searchY + 27, x + w - 12, searchY + 28, ACCENT_2);

        if (!searching) {
            centered("Start typing to see items", width / 2, searchY + 40, DIM);
            centered("Enter picks the first result  -  Esc closes", width / 2, searchY + 54, 0xFF66627F);
            return;
        }
        drawResults(x, w, searchY + 36);
    }

    private void drawResults(int x, int w, int top) {
        int bottom = height - 18;
        if (results.isEmpty()) {
            centered("No items match \"" + query.trim() + "\"", width / 2, top + 20, DIM);
            return;
        }

        int cols = Math.max(1, (w + GAP) / (130 + GAP));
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
            boolean first = i == 0;
            if (over) hovered = e;
            box(cx, cy, cardW, CARD_H, over ? 0xFF332A5E : PANEL, over ? ACCENT : first ? ACCENT_2 : BORDER);
            box(cx + 3, cy + 3, 20, 20, PANEL_2, BORDER);
            ctx.drawItem(e.icon, cx + 5, cy + 5);
            fitted(e.name, cx + 28, cy + 4, cardW - 32, TEXT);
            fitted(e.path, cx + 28, cy + 15, cardW - 32, DIM);
            click(cx, cy, cardW, CARD_H, () -> open(e));
        }
        clipEnd();

        if (contentH > viewH) {
            int bar = Math.max(16, viewH * viewH / contentH);
            int by = top + (viewH - bar) * scroll / (contentH - viewH);
            ctx.fill(x + w + 4, top, x + w + 6, bottom, PANEL_2);
            ctx.fill(x + w + 4, by, x + w + 6, by + bar, ACCENT);
        }
        centered(results.size() == 1 ? "1 item" : results.size() + " items", width / 2, height - 12, 0xFF66627F);
        if (hovered != null) {
            ctx.drawTooltip(textRenderer, Text.literal(hovered.name), mx, my);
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

    private void title(int y) {
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(width / 2f, y);
        m.scale(2f, 2f);
        centered("ITEM FORGE", 0, 0, TEXT);
        m.popMatrix();
        ctx.fillGradient(width / 2 - 40, y + 20, width / 2 + 40, y + 22, ACCENT, ACCENT_2);
    }

    private void centered(String s, int cx, int y, int color) {
        text(s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    private void magnifier(int x, int y) {
        box(x, y, 8, 8, 0xFF0C0C14, DIM);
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
