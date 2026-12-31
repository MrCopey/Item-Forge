package dev.itemforge.ui;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itemforge.VillagerDesign;
import dev.itemforge.VillagerDesign.Slot;
import dev.itemforge.VillagerDesign.Trade;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.command.argument.ItemStringReader;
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
    private int left, top, w, listW;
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
        w = Math.min(width - 24, 300);
        left = (width - w) / 2;
        top = Math.max(18, (height - H - 40) / 2);
        tooltip = ItemStack.EMPTY;
        listW = w * 55 / 100;

        text("Villager", left, top - 12, TEXT);
        String job = pretty(DESIGN.job);
        text(job, left + w - textRenderer.getWidth(job), top - 12, DIM);
        window(left, top, w, H);
        ctx.fill(left + listW, top + 10, left + listW + 1, top + H - 10, BORDER);

        drawTrades();

        int px = left + listW + 8, pw = w - listW - 16;
        if (model != null) {
            InventoryScreen.drawEntity(ctx, px, top + 8, px + pw, top + H - 34, Math.min(54, pw / 2), 0.0625f,
                    mx, my, model);
        }
        button(px, top + H - 26, pw, 18, "Settings", false, this::settings);

        drawCommands(top + H + 6);
        if (!tooltip.isEmpty()) ctx.drawItemTooltip(textRenderer, tooltip, mx, my);
    }

    /** Everything about the villager itself, kept off the main screen. */
    private void settings() {
        status = "";
        modal = () -> {
            int mw = 200, mh = 152, x = (width - mw) / 2, y = (height - mh) / 2;
            window(x, y, mw, mh);
            text("Villager settings", x + 10, y + 10, TEXT);
            int sw = mw - 20;
            field("name", x + 10, y + 26, sw, "Name (optional)", () -> DESIGN.name, v -> DESIGN.name = v);
            help(x + 10, y + 26, sw, 15, "Name", "Shown above the villager's head. Leave empty for no name.");
            button(x + 10, y + 46, sw, 17, "Job: " + pretty(DESIGN.job), false,
                    () -> choose("Choose a job", VillagerDesign.JOBS, v -> DESIGN.job = v));
            button(x + 10, y + 66, sw, 17, "Biome style: " + pretty(DESIGN.biome), false,
                    () -> choose("Choose a biome", VillagerDesign.BIOMES, v -> DESIGN.biome = v));
            toggle(x + 10, y + 90, sw, "Stays still", DESIGN.staysStill, on -> DESIGN.staysStill = on);
            help(x + 10, y + 90, sw, 15, "Stays still", "The villager never walks or looks around.");
            toggle(x + 10, y + 108, sw, "Can't be hurt", DESIGN.invincible, on -> DESIGN.invincible = on);
            help(x + 10, y + 108, sw, 15, "Can't be hurt", "Mobs and survival players cannot damage it.");
            button(x + 10, y + mh - 24, sw, 17, "Done", true, () -> modal = null);
        };
    }

    private void drawCommands(int y) {
        boolean ready = !DESIGN.trades.isEmpty();
        int bw = Math.min(130, (w - 4) / 2), x = width / 2 - bw - 2;
        glowButton(x, y, bw, 20, "Get spawn egg", ready, this::giveEgg);
        help(x, y, bw, 20, "Get spawn egg",
                "Creative mode: puts an egg for this villager in your hotbar. Place it to spawn the villager.");
        glowButton(x + bw + 4, y, bw, 20, "Copy command", ready, this::copy);
        help(x + bw + 4, y, bw, 20, "Copy command", "Copies the /summon command, to paste into a command block.");
        String line = status.isEmpty() && !ready ? "Press + Add trade to start" : status;
        centred(line, width / 2, y + 24, DIM);
    }

    // ---- trade list ----

    private int maxScroll() {
        return Math.max(0, DESIGN.trades.size() + 1 - ROWS); // one extra row for the + button
    }

    private void drawTrades() {
        int max = maxScroll();
        scroll = Math.max(0, Math.min(scroll, max));
        int listTop = top + 12, listH = ROWS * ROW, x = left + 14, rowW = listW - 22;

        // a thin scroll bar on the far left, only once it is needed
        if (max > 0) {
            int knobH = Math.max(16, listH * ROWS / (ROWS + max));
            int travel = listH - knobH;
            int knob = listTop + travel * scroll / max;
            ctx.fill(left + 6, listTop, left + 9, listTop + listH, FIELD);
            ctx.fill(left + 6, knob, left + 9, knob + knobH, DIM);
            area(left + 4, listTop, 8, listH, (px, py, b) -> {
                double at = (py - listTop - knobH / 2.0) / Math.max(1, travel);
                scroll = (int) Math.round(Math.max(0, Math.min(1, at)) * max);
            }, true);
        }

        for (int row = 0; row < ROWS; row++) {
            int i = scroll + row, y = listTop + row * ROW;
            if (i < DESIGN.trades.size()) {
                Trade trade = DESIGN.trades.get(i);
                boolean over = hover(x, y, rowW, ROW - 3);
                ctx.fill(x, y, x + rowW, y + ROW - 3, over ? HOVER : PANEL_2);
                click(x, y, rowW, ROW - 3, () -> editTrade(trade));
                icon(trade.first, x + 4, y + 2);
                icon(trade.second, x + 24, y + 2);
                arrow(x + 48, y + 6, DIM);
                icon(trade.result, x + 66, y + 2);
                if (over) { // the remove button only shows for the row under the mouse
                    int cx = x + rowW - 16;
                    boolean cross = hover(cx, y + 4, 12, 13);
                    text("x", cx + 3, y + 6, cross ? BAD : DIM);
                    click(cx, y + 4, 12, 13, () -> {
                        DESIGN.trades.remove(trade);
                        status = "";
                    });
                }
            } else if (i == DESIGN.trades.size()) {
                boolean over = hover(x, y, rowW, ROW - 3);
                box(x, y, rowW, ROW - 3, over ? HOVER : PANEL, over ? ACCENT : BORDER);
                centred("+ Add trade", x + rowW / 2, y + 6, over ? ACCENT : DIM);
                click(x, y, rowW, ROW - 3, () -> editTrade(null));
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
            int mw = 300, mh = 212, x = (width - mw) / 2, y = (height - mh) / 2 + 4;
            ItemStack[] hovered = {ItemStack.EMPTY};
            window(x, y, mw, mh);
            text(existing == null ? "New trade" : "Change trade", x, y - 12, TEXT);

            for (int i = 0; i < 3; i++) {
                Slot slot = slots[i];
                int rx = x + 12, ry = y + 14 + i * 44, rw = mw - 24;
                ctx.fill(rx, ry, rx + rw, ry + 40, PANEL_2);
                text(names[i], rx + 6, ry + 8, i == 2 ? ACCENT : TEXT);
                text(i == 1 ? "optional" : "", rx + 6, ry + 22, HINT);
                help(rx, ry, 52, 40, names[i], tips[i]);

                int sx = rx + 56;
                boolean over = hover(sx, ry + 2, 36, 36);
                box(sx, ry + 2, 36, 36, FIELD, over ? ACCENT : BORDER);
                click(sx, ry + 2, 36, 36, () -> pickItem(slot));
                if (slot.isEmpty()) {
                    centred("+", sx + 18, ry + 16, ACCENT);
                    text("Click to pick an item", sx + 42, ry + 16, HINT);
                    continue;
                }
                var m = ctx.getMatrices();
                m.pushMatrix();
                m.translate(sx + 2, ry + 4);
                m.scale(2f, 2f);
                ctx.drawItem(slot.stack, 0, 0);
                m.popMatrix();
                if (over) hovered[0] = slot.stack;
                fitted(slot.stack.getName().getString(), sx + 42, ry + 7, rw - 104, TEXT);

                smallButton(sx + 42, ry + 21, 16, 14, "-", true, () -> addCount(slot, -1));
                centred(Integer.toString(slot.count), sx + 70, ry + 24, TEXT);
                smallButton(sx + 82, ry + 21, 16, 14, "+", true, () -> addCount(slot, 1));
                help(sx + 42, ry + 21, 56, 14, "Amount", "Hold Shift to change by 10.");
                smallButton(rx + rw - 42, ry + 5, 38, 14, "Edit", true, () -> customise(slot));
                help(rx + rw - 42, ry + 5, 38, 14, "Edit item", "Add a name, enchantments and more in the item editor.");
                smallButton(rx + rw - 42, ry + 21, 38, 14, "Clear", true, slot::clear);
            }

            // the trade in plain words
            String summary = draft.complete() ? describe(draft) : "Pick what the player pays and what they get.";
            int line = y + 148;
            for (var wrapped : textRenderer.wrapLines(Text.literal(message[0].isEmpty() ? summary : message[0]), mw - 28)) {
                if (line > y + 168) break;
                ctx.drawText(textRenderer, wrapped, x + 14, line, message[0].isEmpty() ? DIM : BAD, false);
                line += 10;
            }

            glowButton(x + 24, y + mh - 30, 122, 18, existing == null ? "Add trade" : "Save", draft.complete(), () -> {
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
            button(x + 154, y + mh - 30, 122, 18, "Cancel", false, () -> modal = null);
            if (!hovered[0].isEmpty()) ctx.drawItemTooltip(textRenderer, hovered[0], mx, my);
        };
    }

    private static String describe(Trade t) {
        StringBuilder out = new StringBuilder("Pay ");
        if (!t.first.isEmpty()) out.append(amount(t.first));
        if (!t.first.isEmpty() && !t.second.isEmpty()) out.append(" and ");
        if (!t.second.isEmpty()) out.append(amount(t.second));
        out.append(" to get ").append(amount(t.result)).append(".");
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
            text(title, x, y - 12, TEXT);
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

    private void giveEgg() {
        String command = command("~ ~ ~");
        if (!client.player.getAbilities().creativeMode) {
            // Without creative only a short command can safely be sent; anything longer gets copied.
            if (command.length() - 1 <= VillagerDesign.MAX_SENT) {
                client.player.networkHandler.sendChatCommand(command.substring(1));
                status = "Not in creative, so sent /summon instead";
            } else {
                client.keyboard.setClipboard(command("~ ~1 ~"));
                status = "Needs creative. Command copied instead";
            }
            return;
        }
        try {
            var registries = client.world.getRegistryManager();
            var read = new ItemStringReader(registries).consume(new StringReader(DESIGN.spawnEgg(registries)));
            ItemStack egg = new ItemStack(read.item(), 1, read.components());
            var inventory = client.player.getInventory();
            int slot = inventory.getSelectedSlot();
            for (int i = 0; i < 9; i++) {
                if (inventory.getStack(i).isEmpty()) {
                    slot = i;
                    break;
                }
            }
            inventory.setStack(slot, egg.copy());
            client.interactionManager.clickCreativeStack(egg, 36 + slot);
            status = "Egg is in hotbar slot " + (slot + 1) + ". Place it to spawn";
        } catch (CommandSyntaxException e) {
            status = "Could not make the egg: " + e.getMessage();
        }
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

    private void arrow(int x, int y, int color) {
        ctx.fill(x, y + 3, x + 7, y + 5, color);
        for (int i = 0; i < 4; i++) ctx.fill(x + 7 + i, y + 1 + i, x + 8 + i, y + 7 - i, color);
    }

    private void centred(String s, int cx, int y, int color) {
        text(s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    private void iconButton(int x, int y, int w, int h, ItemStack icon, String label, Runnable action) {
        boolean over = hover(x, y, w, h);
        box(x, y, w, h, over ? HOVER : PANEL_2, over ? ACCENT : BORDER);
        ctx.drawItem(icon, x + 3, y + (h - 16) / 2);
        fitted(label, x + 24, y + (h - 8) / 2, w - 27, TEXT);
        click(x, y, w, h, action);
    }

    /** The main action: solid green. */
    private void glowButton(int x, int y, int w, int h, String label, boolean active, Runnable action) {
        boolean over = active && hover(x, y, w, h);
        ctx.fill(x, y, x + w, y + h, !active ? PANEL_2 : over ? 0xFF63E69D : ACCENT);
        centred(label, x + w / 2, y + (h - 8) / 2, active ? ON_ACCENT : HINT);
        if (active) click(x, y, w, h, action);
    }

    private void smallButton(int x, int y, int w, int h, String label, boolean active, Runnable action) {
        if (active) {
            button(x, y, w, h, label, false, action);
        } else {
            box(x, y, w, h, PANEL_2, BORDER);
            centred(label, x + w / 2, y + (h - 8) / 2, HINT);
        }
    }
}
