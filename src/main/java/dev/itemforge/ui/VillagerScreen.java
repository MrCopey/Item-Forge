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


    @Override
    protected void draw() {
        w = Math.min(width - 8, 400);
        sideW = w >= 360 ? 112 : 92;
        listW = Math.max(132, w / 2 - 8);
        left = (width - w) / 2;
        top = Math.max(12, (height - H - 40) / 2 + 6);
        tooltip = ItemStack.EMPTY;

        window(left, top, w, H);
        // the spine of the book
        int spine = left + listW + 8;
        ctx.fill(spine - 3, top + 6, spine + 3, top + H - 6, 0x18000000);
        ctx.fill(spine - 1, top + 6, spine + 1, top + H - 6, 0x40000000);
        banner("VILLAGER LEDGER", width / 2, top - 7);

        drawTrades();
        drawPortrait(spine + 6, top + 16, left + w - sideW - 14 - spine - 6, H - 26);
        drawSettings(left + w - sideW - 10, top + 16, sideW);
        drawCommands(top + H + 7);

        if (!tooltip.isEmpty()) ctx.drawItemTooltip(textRenderer, tooltip, mx, my);
    }

    /** The villager in a picture frame. */
    private void drawPortrait(int x, int y, int pw, int h) {
        box(x, y, pw, h, BRASS, WOOD_DARK);
        box(x + 3, y + 3, pw - 6, h - 6, SLATE, WOOD_DARK);
        ctx.fillGradient(x + 4, y + 4, x + pw - 4, y + h - 4, 0xFF5B7F95, 0xFFB9C9A8);
        ctx.fill(x + 4, y + h - 24, x + pw - 4, y + h - 4, 0xFF5E7D3A);
        ctx.fill(x + 4, y + h - 24, x + pw - 4, y + h - 22, 0xFF7FA04C);
        if (model != null && pw > 24) {
            InventoryScreen.drawEntity(ctx, x + 4, y + 4, x + pw - 4, y + h - 8, Math.min(52, pw * 3 / 5), 0.0625f,
                    mx, my, model);
        }
        String shown = DESIGN.name.isBlank() ? pretty(DESIGN.job) : DESIGN.name.trim();
        box(x + 5, y + h - 17, pw - 10, 12, PANEL, WOOD_DARK);
        int sw = Math.min(pw - 14, textRenderer.getWidth(shown));
        fitted(shown, x + (pw - sw) / 2, y + h - 15, pw - 14, TEXT);
    }

    // ---- villager settings ----

    private void drawSettings(int x, int y, int sw) {
        text("Details", x, y, ACCENT);
        rule(x, y + 9, sw);
        field("name", x, y + 14, sw, "Name (optional)", () -> DESIGN.name, v -> DESIGN.name = v);
        help(x, y + 14, sw, 15, "Name", "Shown above the villager's head. Leave empty for no name.");

        iconButton(x, y + 33, sw, 18, icon(DESIGN.job), pretty(DESIGN.job),
                () -> choose("Choose a job", VillagerDesign.JOBS, v -> DESIGN.job = v));
        help(x, y + 33, sw, 18, "Job", "Changes the villager's outfit. Your trades stay the same.");
        iconButton(x, y + 54, sw, 18, icon(DESIGN.biome), pretty(DESIGN.biome),
                () -> choose("Choose a biome", VillagerDesign.BIOMES, v -> DESIGN.biome = v));
        help(x, y + 54, sw, 18, "Biome style", "The clothing style. It does not move the villager anywhere.");

        toggle(x, y + 78, sw, "Stays still", DESIGN.staysStill, on -> DESIGN.staysStill = on);
        help(x, y + 78, sw, 15, "Stays still", "The villager never walks or looks around. Good for shops.");
        toggle(x, y + 96, sw, "Can't be hurt", DESIGN.invincible, on -> DESIGN.invincible = on);
        help(x, y + 96, sw, 15, "Can't be hurt", "Mobs and survival players cannot damage it.");
    }

    private void drawCommands(int y) {
        boolean ready = !DESIGN.trades.isEmpty();
        int bw = Math.min(130, (w - 4) / 2), x = width / 2 - bw - 2;
        glowButton(x, y, bw, 20, "Get spawn egg", ready, this::giveEgg);
        help(x, y, bw, 20, "Get spawn egg",
                "Creative mode: puts an egg for this villager in your hotbar. Place it to spawn the villager.");
        glowButton(x + bw + 4, y, bw, 20, "Copy command", ready, this::copy);
        help(x + bw + 4, y, bw, 20, "Copy command", "Copies the /summon command, to paste into a command block.");
        String line = status.isEmpty() && !ready ? "Press + New trade to start" : status;
        centred(line, width / 2, y + 24, CREAM);
    }

    // ---- trade list ----

    private int maxScroll() {
        return Math.max(0, DESIGN.trades.size() + 1 - ROWS); // one extra row for the + button
    }

    private void drawTrades() {
        int max = maxScroll();
        scroll = Math.max(0, Math.min(scroll, max));
        text("Trades (" + DESIGN.trades.size() + ")", left + 22, top + 16, ACCENT);
        rule(left + 22, top + 25, listW - 24);
        int listTop = top + 32, listH = ROWS * ROW, rowW = listW - 24;

        // scroll bar on the far left: a brass handle on a wooden rail
        box(left + 10, listTop, 8, listH, WOOD, WOOD_DARK);
        int knobH = max == 0 ? listH - 4 : Math.max(16, (listH - 4) * ROWS / (ROWS + max));
        int travel = listH - 4 - knobH;
        int knob = listTop + 2 + (max == 0 ? 0 : travel * scroll / max);
        box(left + 11, knob, 6, knobH, max == 0 ? BORDER : BRASS, WOOD_DARK);
        if (max > 0) {
            area(left + 10, listTop, 8, listH, (x, y, b) -> {
                double at = (y - listTop - 2 - knobH / 2.0) / Math.max(1, travel);
                scroll = (int) Math.round(Math.max(0, Math.min(1, at)) * max);
            }, true);
        }

        for (int row = 0; row < ROWS; row++) {
            int i = scroll + row, x = left + 22, y = listTop + row * ROW;
            ctx.fill(x, y + ROW - 1, x + rowW, y + ROW, 0x507A5A36); // ledger ruling
            if (i < DESIGN.trades.size()) {
                Trade trade = DESIGN.trades.get(i);
                boolean over = hover(x, y, rowW - 16, ROW - 2);
                if (over) box(x, y, rowW - 16, ROW - 2, HOVER, ACCENT);
                click(x, y, rowW - 16, ROW - 2, () -> editTrade(trade));
                help(x, y, rowW - 16, ROW - 2, "Trade " + (i + 1), "Click to change it.");
                int gap = Math.max(0, (rowW - 16 - 84) / 3);
                icon(trade.first, x + 3, y + 3);
                icon(trade.second, x + 22 + gap / 2, y + 3);
                arrow(x + 46 + gap + (over ? (int) (pulse() * 3) : 0), y + 7, over ? ACCENT : DIM);
                icon(trade.result, x + 66 + gap * 2, y + 3);
                int cx = x + rowW - 13;
                boolean cross = hover(cx, y + 5, 12, 12);
                box(cx, y + 5, 12, 12, cross ? HOVER : ACCENT, WOOD_DARK);
                text("x", cx + 3, y + 7, cross ? ACCENT : CREAM);
                click(cx, y + 5, 12, 12, () -> {
                    DESIGN.trades.remove(trade);
                    status = "";
                });
                help(cx, y + 5, 12, 12, "Remove", "Deletes this trade.");
            } else if (i == DESIGN.trades.size()) {
                boolean over = hover(x, y, rowW, ROW - 2);
                box(x, y + 1, rowW, ROW - 3, over ? HOVER : PANEL_2, over ? ACCENT : BORDER);
                centred("+ New trade", x + rowW / 2, y + 7, over ? ACCENT : TEXT);
                click(x, y, rowW, ROW - 2, () -> editTrade(null));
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
            banner(existing == null ? "NEW TRADE" : "CHANGE TRADE", width / 2, y - 7);

            for (int i = 0; i < 3; i++) {
                Slot slot = slots[i];
                int rx = x + 12, ry = y + 14 + i * 44, rw = mw - 24;
                box(rx, ry, rw, 40, i == 2 ? 0xFFDCE3B8 : PANEL_2, i == 2 ? ACCENT_2 : BORDER);
                text(names[i], rx + 6, ry + 8, i == 2 ? ACCENT_2 : ACCENT);
                text(i == 1 ? "optional" : "", rx + 6, ry + 22, HINT);
                help(rx, ry, 52, 40, names[i], tips[i]);

                int sx = rx + 56;
                boolean over = hover(sx, ry + 2, 36, 36);
                box(sx, ry + 2, 36, 36, FIELD, over ? ACCENT : WOOD_DARK);
                click(sx, ry + 2, 36, 36, () -> pickItem(slot));
                if (slot.isEmpty()) {
                    centred("+", sx + 18, ry + 16, ACCENT);
                    text("Click the box to pick an item", sx + 42, ry + 16, HINT);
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
            banner(title, width / 2, y - 7);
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

    /** The main action: a red seal of a button. */
    private void glowButton(int x, int y, int w, int h, String label, boolean active, Runnable action) {
        boolean over = active && hover(x, y, w, h);
        box(x, y, w, h, !active ? PANEL_2 : over ? 0xFFC2503F : ACCENT, WOOD_DARK);
        if (active) box(x + 2, y + 2, w - 4, h - 4, over ? 0xFFC2503F : ACCENT, BRASS);
        centred(label, x + w / 2, y + (h - 8) / 2, active ? CREAM : HINT);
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
