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
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.village.VillagerData;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Laid out like the trading screen, with the inventory side replaced by a preview of the villager,
 * in the Item Forge style.
 */
public class VillagerScreen extends ForgeScreen {
    private static final int H = 164;
    private static final int ROW = 24, ROWS = 5;

    /** Kept while the game runs, so closing the screen does not lose the villager. */
    private static final VillagerDesign DESIGN = new VillagerDesign();

    private VillagerEntity model;
    private int scroll; // in rows
    private int left, top, w, listW, sideW;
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

    private static final int[] RESTOCK_TIMES = {0, 30, 60, 300, 600, 1200};
    private static final String[] RESTOCK_NAMES = {"Off", "30 sec", "1 min", "5 min", "10 min", "20 min"};
    private static final int[] STOCKS = {0, 1, 5, 12, 64};

    @Override
    protected void draw() {
        w = Math.min(width - 8, 400);
        listW = 140;
        sideW = w >= 360 ? 114 : 100;
        left = (width - w) / 2;
        top = Math.max(4, (height - H - 40) / 2);
        tooltip = ItemStack.EMPTY;
        sparks();

        window(left, top, w, H);
        ctx.drawItem(icon(DESIGN.job), left + 6, top + 3);
        text("VILLAGER FORGE", left + 26, top + 7, TEXT);
        String hint = "Hover over anything for help";
        if (textRenderer.getWidth(hint) < w - 130) text(hint, left + w - 8 - textRenderer.getWidth(hint), top + 7, DIM);
        hGradient(left + 4, top + 20, w - 8, 1, ACCENT, ACCENT_2);

        drawTrades();
        drawPreview(left + listW + 8, top + 26, w - listW - sideW - 16, H - 31);
        drawSettings(left + w - sideW - 4, top + 26, sideW);
        drawCommands(top + H + 5);

        if (!tooltip.isEmpty()) ctx.drawItemTooltip(textRenderer, tooltip, mx, my);
    }

    private void drawPreview(int x, int y, int pw, int h) {
        box(x, y, pw, h, 0xFF100E1C, BORDER);
        ctx.fillGradient(x + 1, y + 1, x + pw - 1, y + h - 1, 0x008B6CFF, 0x558B6CFF);
        int cx = x + pw / 2, floor = y + h - 14, rx = Math.min(46, pw / 2 - 4);
        int glow = (int) (0x30 + 0x20 * pulse());
        disc(cx, floor, rx, 9, glow << 24 | 0x38D6C4);
        disc(cx, floor, rx * 3 / 4, 6, 0xFF2A2446);
        disc(cx, floor, rx * 3 / 5, 4, 0xFF3A2F70);
        if (model != null && pw > 30) {
            InventoryScreen.drawEntity(ctx, x + 1, y + 1, x + pw - 1, y + h - 5, Math.min(56, pw * 3 / 5), 0.0625f,
                    mx, my, model);
        }
        String shown = DESIGN.name.isBlank() ? pretty(DESIGN.job) : DESIGN.name.trim();
        int sw = Math.min(pw - 4, textRenderer.getWidth(shown));
        fitted(shown, cx - sw / 2, y + 6, pw - 4, TEXT);
    }

    // ---- villager settings ----

    private void drawSettings(int x, int y, int sw) {
        text("VILLAGER", x, y, ACCENT_2);
        field("name", x, y + 11, sw, "Name (optional)", () -> DESIGN.name, v -> DESIGN.name = v);
        help(x, y + 11, sw, 15, "Name", "Shown above the villager's head. Leave empty for no name.");

        iconButton(x, y + 29, sw, 18, icon(DESIGN.job), pretty(DESIGN.job),
                () -> choose("Choose a job", VillagerDesign.JOBS, v -> DESIGN.job = v));
        help(x, y + 29, sw, 18, "Job", "Changes the villager's outfit. Your trades stay the same.");
        iconButton(x, y + 49, sw, 18, icon(DESIGN.biome), pretty(DESIGN.biome),
                () -> choose("Choose a biome", VillagerDesign.BIOMES, v -> DESIGN.biome = v));
        help(x, y + 49, sw, 18, "Biome style", "The clothing style. It does not move the villager anywhere.");

        int index = 0;
        for (int i = 0; i < RESTOCK_TIMES.length; i++) {
            if (RESTOCK_TIMES[i] == DESIGN.restockSeconds) index = i;
        }
        int next = RESTOCK_TIMES[(index + 1) % RESTOCK_TIMES.length];
        text("Restock timer", x, y + 72, DIM);
        button(x, y + 82, sw, 16, RESTOCK_NAMES[index], index > 0, () -> {
            DESIGN.restockSeconds = next;
            status = "";
        });
        help(x, y + 71, sw, 27, "Restock timer",
                "Refills sold out trades this often. It needs a second command in a repeating command block: "
                        + "press Copy restock below. Click to change the time.");

        toggle(x, y + 104, sw, "Stays still", DESIGN.staysStill, on -> DESIGN.staysStill = on);
        help(x, y + 104, sw, 15, "Stays still", "The villager never walks or looks around. Good for shops.");
        toggle(x, y + 121, sw, "Can't be hurt", DESIGN.invincible, on -> DESIGN.invincible = on);
        help(x, y + 121, sw, 15, "Can't be hurt", "Mobs and survival players cannot damage it.");
    }

    private void drawCommands(int y) {
        boolean ready = !DESIGN.trades.isEmpty();
        boolean timer = ready && DESIGN.restockSeconds > 0 && DESIGN.needsRestock();
        int bw = Math.min(110, (w - 8) / 3), x = width / 2 - (bw * 3 + 8) / 2;
        glowButton(x, y, bw, 20, "Summon now", ready, this::run);
        help(x, y, bw, 20, "Summon now", "Spawns the villager where you are standing. Needs permission to use /summon.");
        glowButton(x + bw + 4, y, bw, 20, "Copy summon", ready, this::copy);
        help(x + bw + 4, y, bw, 20, "Copy summon", "Copies the command, to paste into a command block.");
        glowButton(x + 2 * (bw + 4), y, bw, 20, "Copy restock", timer, () -> {
            client.keyboard.setClipboard(DESIGN.restockCommand());
            status = "Copied. Use a Repeating, Always Active command block";
        });
        help(x + 2 * (bw + 4), y, bw, 20, "Copy restock", timer
                ? "Paste into a command block set to Repeating and Always Active. Time must be passing in the world."
                : "Turn on the restock timer and give at least one trade a stock limit.");
        String line = status.isEmpty() && !ready ? "Press + New trade to start" : status;
        centred(line, width / 2, y + 25, DIM);
    }

    // ---- trade list ----

    private int maxScroll() {
        return Math.max(0, DESIGN.trades.size() + 1 - ROWS); // one extra row for the + button
    }

    private void drawTrades() {
        int max = maxScroll();
        scroll = Math.max(0, Math.min(scroll, max));
        text("TRADES (" + DESIGN.trades.size() + ")", left + 15, top + 26, ACCENT_2);
        int listTop = top + 37, listH = ROWS * ROW - 2, cardW = listW - 14;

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
            int i = scroll + row, x = left + 15, y = listTop + row * ROW;
            if (i < DESIGN.trades.size()) {
                Trade trade = DESIGN.trades.get(i);
                boolean over = hover(x, y, cardW - 14, ROW - 2);
                box(x, y, cardW - 14, ROW - 2, over ? 0xFF332A5E : PANEL_2, over ? ACCENT : BORDER);
                click(x, y, cardW - 14, ROW - 2, () -> editTrade(trade));
                help(x, y, cardW - 14, ROW - 2, "Trade " + (i + 1), "Click to change it.");
                icon(trade.first, x + 3, y + 3);
                icon(trade.second, x + 22, y + 3);
                arrow(x + 44 + (over ? (int) (pulse() * 3) : 0), y + 7, over ? ACCENT_2 : DIM);
                icon(trade.result, x + 61, y + 3);
                String stock = trade.stock == 0 ? "no limit" : "x" + trade.stock;
                fitted(stock, x + 80, y + 7, cardW - 14 - 82, trade.stock == 0 ? 0xFF66627F : ACCENT_2);
                int cx = x + cardW - 12;
                boolean cross = hover(cx, y + 4, 12, 13);
                box(cx, y + 4, 12, 13, cross ? 0xFF5A2432 : PANEL_2, cross ? BAD : BORDER);
                text("x", cx + 3, y + 6, cross ? BAD : DIM);
                click(cx, y + 4, 12, 13, () -> {
                    DESIGN.trades.remove(trade);
                    status = "";
                });
                help(cx, y + 4, 12, 13, "Remove", "Deletes this trade.");
            } else if (i == DESIGN.trades.size()) {
                boolean over = hover(x, y, cardW, ROW - 2);
                int edge = over ? ACCENT : (0x60 + (int) (0x9F * pulse())) << 24 | 0x38D6C4;
                box(x, y, cardW, ROW - 2, over ? 0xFF332A5E : 0xFF141422, edge);
                centred("+ New trade", x + cardW / 2, y + 7, over ? TEXT : ACCENT_2);
                click(x, y, cardW, ROW - 2, () -> editTrade(null));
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
        String[] names = {"You pay", "And also", "You get"};
        String[] tips = {"What the player hands over.", "Optional second payment. Leave empty for just one.",
                "What the villager gives back."};
        String[] message = {""};
        status = "";

        modal = () -> {
            int mw = 306, mh = 214, x = (width - mw) / 2, y = (height - mh) / 2;
            ItemStack[] hovered = {ItemStack.EMPTY};
            window(x, y, mw, mh);
            text(existing == null ? "NEW TRADE" : "CHANGE TRADE", x + 10, y + 8, TEXT);
            hGradient(x + 4, y + 20, mw - 8, 1, ACCENT, ACCENT_2);

            for (int i = 0; i < 3; i++) {
                Slot slot = slots[i];
                int cardX = x + (i == 0 ? 8 : i == 1 ? 102 : 210), cardW = 88, cardY = y + 26;
                int cx = cardX + cardW / 2;
                box(cardX, cardY, cardW, 104, PANEL_2, i == 2 ? ACCENT_2 : BORDER);
                centred(names[i], cx, cardY + 5, i == 2 ? ACCENT_2 : DIM);
                help(cardX, cardY, cardW, 16, names[i], tips[i]);

                boolean over = hover(cx - 18, cardY + 17, 36, 36);
                box(cx - 18, cardY + 17, 36, 36, 0xFF0C0C14, over ? ACCENT : BORDER);
                click(cx - 18, cardY + 17, 36, 36, () -> pickItem(slot));
                if (slot.isEmpty()) {
                    centred("+", cx, cardY + 31, ACCENT_2);
                    centred(i == 1 ? "optional" : "pick item", cx, cardY + 58, 0xFF66627F);
                    continue;
                }
                var m = ctx.getMatrices();
                m.pushMatrix();
                m.translate(cx - 16, cardY + 19);
                m.scale(2f, 2f);
                ctx.drawItem(slot.stack, 0, 0);
                m.popMatrix();
                if (over) hovered[0] = slot.stack;
                String itemName = slot.stack.getName().getString();
                int nw = Math.min(cardW - 6, textRenderer.getWidth(itemName));
                fitted(itemName, cx - nw / 2, cardY + 57, cardW - 6, TEXT);

                smallButton(cx - 34, cardY + 69, 16, 14, "-", true, () -> addCount(slot, -1));
                centred(Integer.toString(slot.count), cx, cardY + 72, TEXT);
                smallButton(cx + 18, cardY + 69, 16, 14, "+", true, () -> addCount(slot, 1));
                help(cx - 34, cardY + 69, 68, 14, "Amount", "Hold Shift to change by 10.");
                smallButton(cardX + 4, cardY + 86, 50, 14, "Edit", true, () -> customise(slot));
                help(cardX + 4, cardY + 86, 50, 14, "Edit item", "Add a name, enchantments and more in the item editor.");
                smallButton(cardX + 57, cardY + 86, 27, 14, "x", true, slot::clear);
                help(cardX + 57, cardY + 86, 27, 14, "Remove", "Empties this slot.");
            }
            centred("+", x + 99, y + 58, DIM);
            arrow(x + 196, y + 58, ACCENT);

            // stock
            text("Stock", x + 10, y + 139, TEXT);
            help(x + 8, y + 135, 40, 16, "Stock", "How many times this can be bought before it sells out.");
            for (int i = 0; i < STOCKS.length; i++) {
                int value = STOCKS[i];
                button(x + 46 + i * 40, y + 135, 38, 16, value == 0 ? "No limit" : Integer.toString(value),
                        draft.stock == value, () -> draft.stock = value);
            }
            field("stock", x + 250, y + 135, 48, "other", () -> draft.stock == 0 ? "" : Integer.toString(draft.stock),
                    v -> {
                        try {
                            draft.stock = Math.max(0, Math.min(999998, Integer.parseInt(v.trim())));
                        } catch (NumberFormatException e) {
                            if (v.isBlank()) draft.stock = 0;
                        }
                    });

            // the trade in plain words
            String summary = draft.complete() ? describe(draft) : "Pick what the player pays and what they get.";
            int line = y + 157;
            for (var wrapped : textRenderer.wrapLines(Text.literal(message[0].isEmpty() ? summary : message[0]), mw - 20)) {
                if (line > y + 177) break;
                ctx.drawText(textRenderer, wrapped, x + 10, line, message[0].isEmpty() ? DIM : BAD, false);
                line += 10;
            }

            glowButton(x + 30, y + mh - 24, 118, 18, existing == null ? "Add trade" : "Save", draft.complete(), () -> {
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
            button(x + 158, y + mh - 24, 118, 18, "Cancel", false, () -> modal = null);
            if (!hovered[0].isEmpty()) ctx.drawItemTooltip(textRenderer, hovered[0], mx, my);
        };
    }

    private static String describe(Trade t) {
        StringBuilder out = new StringBuilder("Pay ");
        if (!t.first.isEmpty()) out.append(amount(t.first));
        if (!t.first.isEmpty() && !t.second.isEmpty()) out.append(" and ");
        if (!t.second.isEmpty()) out.append(amount(t.second));
        out.append(" to get ").append(amount(t.result)).append(". ");
        out.append(t.stock == 0 ? "Never sells out." : "Sells out after " + t.stock + (t.stock == 1 ? " purchase." : " purchases."));
        return out.toString();
    }

    private static String amount(Slot slot) {
        return slot.count + " " + slot.stack.getName().getString();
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
        status = DESIGN.restockSeconds > 0 && DESIGN.needsRestock()
                ? "Sent. Now press Copy restock for the timer" : "Sent. Needs permission to use /summon";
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
