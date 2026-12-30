package dev.itemforge.ui;

import dev.itemforge.VillagerDesign;
import dev.itemforge.VillagerDesign.Slot;
import dev.itemforge.VillagerDesign.Trade;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.village.VillagerData;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Laid out like the trading screen, with the inventory side replaced by a preview of the villager,
 * in the Item Forge style.
 */
public class VillagerScreen extends ForgeScreen {
    private static final int W = 276, H = 166;
    private static final int ROW = 20, ROWS = 5;

    /** Kept while the game runs, so closing the screen does not lose the villager. */
    private static final VillagerDesign DESIGN = new VillagerDesign();

    private VillagerEntity model;
    private int scroll; // in rows
    private int left, top;
    private String status = "";
    private ItemStack tooltip = ItemStack.EMPTY;

    @Override
    protected void init() {
        if (client.world == null) return;
        DESIGN.rebuild(client.world.getRegistryManager());
        model = new VillagerEntity(EntityType.VILLAGER, client.world);
        dressModel();
    }

    private void dressModel() {
        var type = Registries.VILLAGER_TYPE.getEntry(Identifier.ofVanilla(DESIGN.biome)).orElseThrow();
        var job = Registries.VILLAGER_PROFESSION.getEntry(Identifier.ofVanilla(DESIGN.job)).orElseThrow();
        model.setVillagerData(new VillagerData(type, job, 5));
    }

    @Override
    protected void draw() {
        left = (width - W) / 2;
        top = Math.max(6, (height - H - 40) / 2);
        tooltip = ItemStack.EMPTY;
        sparks();

        window(left, top, W, H);
        ctx.drawItem(icon(DESIGN.job), left + 6, top + 2);
        text("VILLAGER FORGE", left + 26, top + 7, TEXT);
        String summary = pretty(DESIGN.job) + "  |  " + DESIGN.trades.size() + (DESIGN.trades.size() == 1 ? " trade" : " trades");
        text(summary, left + W - 8 - textRenderer.getWidth(summary), top + 7, ACCENT_2);
        hGradient(left + 4, top + 19, W - 8, 1, ACCENT, ACCENT_2);

        drawTrades();
        iconButton(left + 5, top + 123, 109, 19, icon(DESIGN.job), pretty(DESIGN.job),
                () -> choose("Choose a job", VillagerDesign.JOBS, v -> DESIGN.job = v));
        iconButton(left + 5, top + 144, 109, 19, icon(DESIGN.biome), pretty(DESIGN.biome),
                () -> choose("Choose a biome", VillagerDesign.BIOMES, v -> DESIGN.biome = v));

        drawPreview(left + 119, top + 23, 152, 139);

        boolean ready = !DESIGN.trades.isEmpty();
        glowButton(left + 30, top + H + 5, 104, 20, "Run command", ready, this::run);
        glowButton(left + 142, top + H + 5, 104, 20, "Copy command", ready, this::copy);
        String line = status.isEmpty() && !ready ? "Press + to add your first trade" : status;
        centred(line, width / 2, top + H + 30, DIM);

        if (!tooltip.isEmpty()) ctx.drawItemTooltip(textRenderer, tooltip, mx, my);
    }

    private void drawPreview(int x, int y, int w, int h) {
        box(x, y, w, h, 0xFF100E1C, BORDER);
        ctx.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0x008B6CFF, 0x558B6CFF);
        // a glowing platform for the villager to stand on
        int cx = x + w / 2, floor = y + h - 14;
        int glow = (int) (0x30 + 0x20 * pulse());
        disc(cx, floor, 50, 9, glow << 24 | 0x38D6C4);
        disc(cx, floor, 38, 6, 0xFF2A2446);
        disc(cx, floor, 30, 4, 0xFF3A2F70);
        if (model != null) {
            InventoryScreen.drawEntity(ctx, x + 1, y + 1, x + w - 1, y + h - 5, 54, 0.0625f, mx, my, model);
        }
        String biome = pretty(DESIGN.biome) + " " + pretty(DESIGN.job);
        centred(biome, cx, y + 6, TEXT);
    }

    // ---- trade list ----

    private int maxScroll() {
        return Math.max(0, DESIGN.trades.size() + 1 - ROWS); // one extra row for the + button
    }

    private void drawTrades() {
        int max = maxScroll();
        scroll = Math.max(0, Math.min(scroll, max));
        int listTop = top + 18, listH = ROWS * ROW;

        // scroll bar on the far left
        box(left + 4, listTop, 8, listH, 0xFF0C0C14, BORDER);
        int knobH = max == 0 ? listH - 4 : Math.max(16, (listH - 4) * ROWS / (ROWS + max));
        int travel = listH - 4 - knobH;
        int knob = listTop + 2 + (max == 0 ? 0 : travel * scroll / max);
        ctx.fillGradient(left + 6, knob, left + 10, knob + knobH, max == 0 ? BORDER : ACCENT, max == 0 ? BORDER : ACCENT_2);
        if (max > 0) {
            area(left + 4, listTop, 8, listH, (x, y, b) -> {
                double at = (y - listTop - 2 - knobH / 2.0) / Math.max(1, travel);
                scroll = (int) Math.round(Math.max(0, Math.min(1, at)) * max);
            }, true);
        }

        for (int row = 0; row < ROWS; row++) {
            int i = scroll + row, y = listTop + row * ROW;
            if (i < DESIGN.trades.size()) {
                Trade trade = DESIGN.trades.get(i);
                boolean over = hover(left + 14, y, 88, ROW - 1);
                box(left + 14, y, 88, ROW - 1, over ? 0xFF332A5E : PANEL_2, over ? ACCENT : BORDER);
                click(left + 14, y, 88, ROW - 1, () -> editTrade(trade));
                icon(trade.first, left + 17, y + 2);
                icon(trade.second, left + 36, y + 2);
                arrow(left + 60 + (over ? (int) (pulse() * 3) : 0), y + 6, over ? ACCENT_2 : DIM);
                icon(trade.result, left + 81, y + 2);
                boolean cross = hover(left + 104, y + 3, 12, 13);
                box(left + 104, y + 3, 12, 13, cross ? 0xFF5A2432 : PANEL_2, cross ? BAD : BORDER);
                text("x", left + 107, y + 5, cross ? BAD : DIM);
                click(left + 104, y + 3, 12, 13, () -> {
                    DESIGN.trades.remove(trade);
                    status = "";
                });
            } else if (i == DESIGN.trades.size()) {
                boolean over = hover(left + 14, y, 88, ROW - 1);
                int edge = over ? ACCENT : (0x60 + (int) (0x9F * pulse())) << 24 | 0x38D6C4;
                box(left + 14, y, 88, ROW - 1, over ? 0xFF332A5E : 0xFF141422, edge);
                centred("+ New trade", left + 58, y + 6, over ? TEXT : ACCENT_2);
                click(left + 14, y, 88, ROW - 1, () -> editTrade(null));
            }
        }
    }

    private void icon(Slot slot, int x, int y) {
        if (slot.isEmpty()) return;
        ctx.drawItem(slot.stack, x, y);
        ctx.drawStackOverlay(textRenderer, slot.stack, x, y);
        if (hover(x, y, 16, 16)) tooltip = slot.stack;
    }

    // ---- add or change a trade ----

    private void editTrade(Trade existing) {
        Trade draft = existing == null ? new Trade() : existing.copy();
        Slot[] slots = {draft.first, draft.second, draft.result};
        String[] names = {"Price", "Price 2", "Sells"};
        String[] message = {""};
        status = "";

        modal = () -> {
            int w = 240, h = 132, x = (width - w) / 2, y = (height - h) / 2;
            ItemStack[] hovered = {ItemStack.EMPTY};
            window(x, y, w, h);
            text(existing == null ? "NEW TRADE" : "CHANGE TRADE", x + 8, y + 7, TEXT);
            hGradient(x + 4, y + 17, w - 8, 1, ACCENT, ACCENT_2);

            for (int i = 0; i < 3; i++) {
                Slot slot = slots[i];
                int cx = x + (i == 2 ? 196 : 36 + i * 64); // centre of the column
                centred(names[i] + (i == 1 ? " (opt.)" : ""), cx, y + 21, i == 2 ? ACCENT_2 : DIM);
                boolean over = hover(cx - 10, y + 31, 20, 20);
                box(cx - 10, y + 31, 20, 20, 0xFF0C0C14, over ? ACCENT : i == 2 ? ACCENT_2 : BORDER);
                if (slot.isEmpty()) {
                    centred("+", cx, y + 37, ACCENT_2);
                } else {
                    ctx.drawItem(slot.stack, cx - 8, y + 33);
                    ctx.drawStackOverlay(textRenderer, slot.stack, cx - 8, y + 33);
                    if (hover(cx - 8, y + 33, 16, 16)) hovered[0] = slot.stack;
                }
                click(cx - 10, y + 31, 20, 20, () -> pickItem(slot));

                boolean filled = !slot.isEmpty();
                smallButton(cx - 27, y + 54, 16, 14, "-", filled, () -> addCount(slot, -1));
                String count = filled ? Integer.toString(slot.count) : "-";
                centred(count, cx, y + 57, TEXT);
                smallButton(cx + 11, y + 54, 16, 14, "+", filled, () -> addCount(slot, 1));
                smallButton(cx - 27, y + 71, 54, 14, "Customise", filled, () -> customise(slot));
                smallButton(cx - 27, y + 87, 54, 14, "Clear", filled, slot::clear);
            }
            arrow(x + 144, y + 37, ACCENT);
            centred(message[0], x + w / 2, y + 102, BAD);

            glowButton(x + 16, y + 112, 100, 16, existing == null ? "Add trade" : "Save", draft.complete(), () -> {
                int index = existing == null ? DESIGN.trades.size() : DESIGN.trades.indexOf(existing);
                if (existing == null) DESIGN.trades.add(draft);
                else DESIGN.trades.set(index, draft);
                if (command("~ ~1 ~").length() > VillagerDesign.MAX_COMMAND) {
                    if (existing == null) DESIGN.trades.remove(index);
                    else DESIGN.trades.set(index, existing);
                    message[0] = "No room: the command is at its limit";
                    return;
                }
                if (existing == null) scroll = maxScroll();
                modal = null;
            });
            smallButton(x + 124, y + 112, 100, 16, "Cancel", true, () -> modal = null);
            if (!hovered[0].isEmpty()) ctx.drawItemTooltip(textRenderer, hovered[0], mx, my);
        };
    }

    private void pickItem(Slot slot) {
        client.setScreen(new PickerScreen(this, item -> {
            slot.itemId = Registries.ITEM.getId(item).toString();
            slot.spec = new dev.itemforge.ItemSpec();
            slot.count = 1;
            slot.rebuild(client.world.getRegistryManager());
        }));
    }

    private void customise(Slot slot) {
        var item = Registries.ITEM.get(Identifier.of(slot.itemId));
        client.setScreen(new EditorScreen(item, slot.spec, this, spec -> {
            slot.spec = spec;
            slot.rebuild(client.world.getRegistryManager());
        }));
    }

    private void addCount(Slot slot, int direction) {
        slot.count += direction * (client.isShiftPressed() ? 10 : 1);
        slot.rebuild(client.world.getRegistryManager()); // also keeps the count within the stack size
    }

    // ---- job and biome ----

    private void choose(String title, String[] options, Consumer<String> set) {
        status = "";
        modal = () -> {
            int rows = (options.length + 1) / 2;
            int w = 200, h = 24 + rows * 18 + 4, x = (width - w) / 2, y = (height - h) / 2;
            window(x, y, w, h);
            text(title, x + 8, y + 7, TEXT);
            hGradient(x + 4, y + 17, w - 8, 1, ACCENT, ACCENT_2);
            for (int i = 0; i < options.length; i++) {
                String option = options[i];
                iconButton(x + 6 + (i % 2) * 96, y + 20 + (i / 2) * 18, 92, 17, icon(option), pretty(option), () -> {
                    set.accept(option);
                    dressModel();
                    modal = null;
                });
            }
        };
    }

    // ---- commands ----

    private String command(String position) {
        return DESIGN.command(position, client.world.getRegistryManager());
    }

    private void run() {
        String command = command("~ ~ ~");
        if (command.length() > VillagerDesign.MAX_COMMAND) {
            client.keyboard.setClipboard(command);
            status = "Too long to run, so it was copied";
            return;
        }
        client.player.networkHandler.sendChatCommand(command.substring(1));
        status = "Sent. Needs permission to use /summon";
    }

    private void copy() {
        // One block up, so a command block does not spawn the villager inside itself.
        String command = command("~ ~1 ~");
        client.keyboard.setClipboard(command);
        status = command.length() > 256 ? "Copied. Paste into a command block" : "Copied";
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (modal == null) scroll -= (int) Math.signum(vertical);
        return true;
    }

    // ---- drawing ----

    private static String pretty(String id) {
        return id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1);
    }

    /** The workstation for a job, or a typical block or plant for a biome. */
    private static ItemStack icon(String name) {
        return new ItemStack(switch (name) {
            case "armorer" -> Items.BLAST_FURNACE;
            case "butcher" -> Items.SMOKER;
            case "cartographer" -> Items.CARTOGRAPHY_TABLE;
            case "cleric" -> Items.BREWING_STAND;
            case "farmer" -> Items.COMPOSTER;
            case "fisherman" -> Items.BARREL;
            case "fletcher" -> Items.FLETCHING_TABLE;
            case "leatherworker" -> Items.CAULDRON;
            case "librarian" -> Items.LECTERN;
            case "mason" -> Items.STONECUTTER;
            case "shepherd" -> Items.LOOM;
            case "toolsmith" -> Items.SMITHING_TABLE;
            case "weaponsmith" -> Items.GRINDSTONE;
            case "plains" -> Items.GRASS_BLOCK;
            case "desert" -> Items.SAND;
            case "jungle" -> Items.JUNGLE_SAPLING;
            case "savanna" -> Items.ACACIA_SAPLING;
            case "snow" -> Items.SNOW_BLOCK;
            case "swamp" -> Items.LILY_PAD;
            case "taiga" -> Items.SPRUCE_SAPLING;
            default -> Items.EMERALD;
        });
    }

    /** Swings smoothly between 0 and 1. */
    private static float pulse() {
        return (float) (Math.sin(System.currentTimeMillis() / 350.0) + 1) / 2;
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int from = (a >>> shift) & 255, to = (b >>> shift) & 255;
            out |= Math.round(from + (to - from) * t) << shift;
        }
        return out;
    }

    private void hGradient(int x, int y, int w, int h, int from, int to) {
        for (int i = 0; i < w; i++) ctx.fill(x + i, y, x + i + 1, y + h, mix(from, to, i / (float) Math.max(1, w - 1)));
    }

    /** A panel with a soft glow and a gradient top edge. */
    private void window(int x, int y, int w, int h) {
        for (int i = 4; i >= 1; i--) box(x - i, y - i, w + i * 2, h + i * 2, 0x128B6CFF, 0x128B6CFF);
        box(x, y, w, h, PANEL, BORDER);
        hGradient(x + 2, y, w - 4, 2, ACCENT, ACCENT_2);
    }

    /** Small lights drifting up the screen. */
    private void sparks() {
        long time = System.currentTimeMillis();
        for (int i = 0; i < 36; i++) {
            int x = Math.floorMod(i * 97 + 13, width);
            int y = height - (int) Math.floorMod(time / (40 + i % 5 * 12) + i * 53L, (long) height + 1);
            int size = i % 4 == 0 ? 2 : 1;
            ctx.fill(x, y, x + size, y + size, i % 2 == 0 ? 0x668B6CFF : 0x6638D6C4);
        }
    }

    private void disc(int cx, int cy, int rx, int ry, int color) {
        for (int dy = -ry; dy <= ry; dy++) {
            int half = (int) (rx * Math.sqrt(1 - dy * dy / (double) (ry * ry + 1)));
            ctx.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    private void arrow(int x, int y, int color) {
        ctx.fill(x, y + 3, x + 7, y + 5, color);
        for (int i = 0; i < 4; i++) ctx.fill(x + 7 + i, y + 1 + i, x + 8 + i, y + 7 - i, color);
    }

    private void centred(String s, int cx, int y, int color) {
        text(s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    private void iconButton(int x, int y, int w, int h, ItemStack icon, String label, Runnable action) {
        boolean over = hover(x, y, w, h);
        box(x, y, w, h, over ? 0xFF332A5E : PANEL_2, over ? ACCENT : BORDER);
        ctx.drawItem(icon, x + 3, y + (h - 16) / 2);
        fitted(label, x + 24, y + (h - 8) / 2, w - 27, TEXT);
        click(x, y, w, h, action);
    }

    private void glowButton(int x, int y, int w, int h, String label, boolean active, Runnable action) {
        boolean over = active && hover(x, y, w, h);
        if (over) box(x - 2, y - 2, w + 4, h + 4, 0x338B6CFF, 0x558B6CFF);
        box(x, y, w, h, PANEL_2, over ? TEXT : BORDER);
        if (active) hGradient(x + 2, y + 2, w - 4, h - 4, over ? 0xFF7A5CF0 : 0xFF4B3A99, over ? 0xFF2FB8A8 : 0xFF23756C);
        centred(label, x + w / 2, y + (h - 8) / 2, active ? TEXT : 0xFF66627F);
        if (active) click(x, y, w, h, action);
    }

    private void smallButton(int x, int y, int w, int h, String label, boolean active, Runnable action) {
        if (active) {
            button(x, y, w, h, label, false, action);
        } else {
            box(x, y, w, h, 0xFF141422, 0xFF26263A);
            centred(label, x + w / 2, y + (h - 8) / 2, 0xFF55516C);
        }
    }
}
