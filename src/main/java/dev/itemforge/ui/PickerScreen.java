package dev.itemforge.ui;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PickerScreen extends ForgeScreen {
    private record Entry(Item item, ItemStack icon, String search) {}

    private final List<Entry> all = new ArrayList<>();
    private String query = "";
    private int scroll;

    public PickerScreen() {
        for (Item item : Registries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            String search = (stack.getName().getString() + " " + Registries.ITEM.getId(item)).toLowerCase(Locale.ROOT);
            all.add(new Entry(item, stack, search));
        }
    }

    @Override
    protected void draw() {
        int w = Math.min(width - 20, 400), x = (width - w) / 2;
        box(x, 8, w, height - 16, PANEL, BORDER);
        ctx.fillGradient(x + 1, 9, x + w - 1, 11, ACCENT, ACCENT_2);
        text("ITEM FORGE  -  pick an item", x + 8, 16, TEXT);
        field("search", x + 8, 28, w - 16, "Search by name or id...", () -> query, s -> {
            query = s;
            scroll = 0;
        });

        String q = query.toLowerCase(Locale.ROOT).trim();
        List<Entry> shown = all.stream().filter(e -> e.search.contains(q)).toList();
        int cols = (w - 16) / 20, top = 48, bottom = height - 14;
        int rows = (shown.size() + cols - 1) / cols;
        scroll = Math.max(0, Math.min(scroll, rows * 20 - (bottom - top)));

        Entry hovered = null;
        clipStart(x + 8, top, x + w - 8, bottom);
        for (int i = 0; i < shown.size(); i++) {
            int cx = x + 8 + (i % cols) * 20, cy = top + (i / cols) * 20 - scroll;
            if (cy < top - 20 || cy > bottom) continue;
            Entry e = shown.get(i);
            boolean over = hover(cx, cy, 19, 19);
            if (over) hovered = e;
            box(cx, cy, 19, 19, over ? 0xFF3A2F70 : PANEL_2, over ? ACCENT : BORDER);
            ctx.drawItem(e.icon, cx + 2, cy + 2);
            click(cx, cy, 19, 19, () -> client.setScreen(new EditorScreen(e.item)));
        }
        clipEnd();
        if (hovered != null) {
            ctx.drawTooltip(textRenderer, Text.literal(hovered.icon.getName().getString()), mx, my);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll -= (int) (vertical * 40);
        return true;
    }
}
