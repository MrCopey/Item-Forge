package dev.itemforge.ui;

import net.minecraft.client.gui.screen.Screen;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itemforge.ItemSpec;
import dev.itemforge.Presets;
import dev.itemforge.StyledLine;
import net.minecraft.command.argument.ItemStringReader;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class EditorScreen extends ForgeScreen {
    private static final String[] TABS = {"Name & text", "Enchants", "Stats", "Basics", "Tools",
            "Wearing", "Food", "Totem", "Potion", "Special", "Info box", "Presets"};
    private static final Item[] TAB_ICONS = {Items.NAME_TAG, Items.ENCHANTED_BOOK, Items.DIAMOND_SWORD,
            Items.CRAFTING_TABLE, Items.IRON_PICKAXE, Items.IRON_CHESTPLATE, Items.GOLDEN_APPLE, Items.TOTEM_OF_UNDYING,
            Items.POTION, Items.FIREWORK_ROCKET, Items.PAPER, Items.CHEST};
    private static final String[] TAB_HELP = {
            "The item's name and the description lines under it.",
            "Add enchantments, even ones this item cannot normally have.",
            "Change numbers like attack damage, health or speed while the item is used.",
            "Durability, stack size, rarity and looks.",
            "Mining, combat and adventure mode rules.",
            "Let the item be worn, dyed or trimmed.",
            "Make the item edible and choose what eating it does.",
            "Make the item save you from death, like a Totem of Undying.",
            "Choose what potions and tipped arrows do.",
            "Player heads, fireworks, shields and furnaces.",
            "Hide parts of the pop-up you see when hovering the item.",
            "Ready-made items, and ones you have saved."};

    /** What each setting does, shown on hover. */
    private static final Map<String, String> HELP = Map.ofEntries(
            Map.entry("name_as_item_name", "Makes your name the item's normal name, so it is not shown in italics."),
            Map.entry("unbreakable", "The item never wears out."),
            Map.entry("glint", "The purple enchanted shine. Turn it on or off whatever the enchantments are."),
            Map.entry("rarity", "Sets the colour of the item's name."),
            Map.entry("max_stack", "How many fit in one inventory slot."),
            Map.entry("max_damage", "How much use the item takes before it breaks."),
            Map.entry("damage", "How worn the item already is. 0 is brand new."),
            Map.entry("repair_cost", "Extra experience levels an anvil charges for this item."),
            Map.entry("item_model", "Makes this item look like a different one."),
            Map.entry("model_data", "A number that texture packs use to swap the look. Ignore it without a pack."),
            Map.entry("mine_speed", "How fast it breaks blocks. A diamond pickaxe is 8."),
            Map.entry("disable_shield", "Hitting a shield with this stops it working for this many seconds."),
            Map.entry("enchantable", "Higher numbers get better results from an enchanting table."),
            Map.entry("cooldown", "Seconds you must wait before using it again."),
            Map.entry("can_break", "In adventure mode, the blocks this item may break."),
            Map.entry("can_place", "In adventure mode, the blocks this item may be placed on."),
            Map.entry("equip_slot", "Where on the body the item can be worn."),
            Map.entry("glider", "Lets you glide while wearing it. Set where it is worn too."),
            Map.entry("fireproof", "The dropped item does not burn in fire or lava."),
            Map.entry("dye", "Colour for leather armour and other dyeable items."),
            Map.entry("trim_material", "The colour of the armour trim. Needs a pattern too."),
            Map.entry("trim_pattern", "The shape of the armour trim. Needs a material too."),
            Map.entry("edible", "Lets any item be eaten."),
            Map.entry("nutrition", "Hunger restored. 2 points is one drumstick."),
            Map.entry("saturation", "How long before you get hungry again."),
            Map.entry("eat_seconds", "How long eating takes."),
            Map.entry("always_eat", "Can be eaten even with a full hunger bar."),
            Map.entry("totem", "Stops you dying while you hold it, then gets used up."),
            Map.entry("totem_clear", "Removes your current effects before adding the new ones."),
            Map.entry("potion", "The starting potion type."),
            Map.entry("potion_color", "Colour of the liquid."),
            Map.entry("skull_owner", "For player heads: whose face to show."),
            Map.entry("rocket_flight", "Higher numbers fly further."),
            Map.entry("rocket_shape", "The shape of the firework burst."),
            Map.entry("rocket_color", "Colour of the burst."),
            Map.entry("rocket_trail", "Sparks leave trails."),
            Map.entry("rocket_twinkle", "Sparks crackle."),
            Map.entry("shield_color", "Background colour of a shield."),
            Map.entry("fuel_item", "For furnaces: fuel already inside when you place it."),
            Map.entry("fuel_count", "How many of the fuel item."),
            Map.entry("note_sound", "For player heads: the sound a note block under it plays."),
            Map.entry("hide_tooltip", "Shows nothing at all when hovering the item."));
    private static final int[] PALETTE = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00,
            0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

    /** Kept between screens so the same settings can be moved to another item. */
    private static ItemSpec spec = new ItemSpec();
    private static int tab = 0;

    private final Item item;
    private final String itemId;
    private int scroll, contentHeight;
    private int left, right, y; // content column

    private StyledLine activeLine;
    private int selFrom = -1, selTo = -1;
    private String enchantQuery = "";
    private String presetName = "";
    private String count = "1";
    private String status = "";
    private int statusColor = DIM;

    private String parsedSource;
    private ItemStack preview = ItemStack.EMPTY;
    private String error = "";

    public EditorScreen(Item item) {
        this.item = item;
        this.itemId = Registries.ITEM.getId(item).toString();
        this.activeLine = spec.name;
    }

    /** Paper-based servers kick players who send a longer command than this. */
    private static final int MAX_SENT = 256;

    /** Set when another screen asked for an item: the give buttons become Done and Cancel. */
    private Screen parent;
    private Consumer<ItemSpec> onDone;

    public EditorScreen(Item item, ItemSpec start, Screen parent, Consumer<ItemSpec> onDone) {
        this(item);
        this.parent = parent;
        this.onDone = onDone;
        load(Presets.copy(start));
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    // ---- layout ----

    @Override
    protected void draw() {
        refreshPreview();
        int previewW = Math.max(108, Math.min(180, width * 28 / 100));
        int top = 52, bottom = height - 32;

        window(1, 1, width - 2, height - 2);
        ctx.drawItem(new ItemStack(item), 10, 8);
        fitted(new ItemStack(item).getName().getString(), 31, 13, width - 200, TEXT);
        if (onDone == null) {
            button(width - 162, 8, 76, 15, "Change item", false, () -> client.setScreen(new PickerScreen()));
        }
        button(width - 82, 8, 72, 15, "Reset all", false, () -> load(new ItemSpec()));

        // one bookmark for each group of settings
        int tabW = Math.min(30, (width - 16) / TABS.length);
        int tabX = (width - tabW * TABS.length) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int index = i, tx = tabX + i * tabW;
            boolean over = hover(tx, 26, tabW - 1, 22);
            boolean on = tab == i;
            box(tx, on ? 26 : 29, tabW - 1, on ? 23 : 19, on ? ACCENT : over ? HOVER : PANEL_2, WOOD_DARK);
            ctx.drawItem(new ItemStack(TAB_ICONS[i]), tx + (tabW - 17) / 2, on ? 29 : 31);
            click(tx, 26, tabW - 1, 22, () -> {
                tab = index;
                scroll = 0;
                unfocus();
            });
            help(tx, 26, tabW - 1, 22, TABS[i], TAB_HELP[i]);
        }
        rule(8, 48, width - 16);

        int cx = 9, cw = width - cx - previewW - 14;
        box(cx, top, cw, bottom - top, PANEL, BORDER);
        box(cx, top, cw, 15, WOOD, WOOD_DARK);
        ctx.drawTextWithShadow(textRenderer, TABS[tab], cx + 6, top + 4, CREAM);
        left = cx + 6;
        right = cx + cw - 6;
        scroll = Math.max(0, Math.min(scroll, contentHeight - (bottom - top - 15) + 10));
        y = top + 21 - scroll;
        clipStart(cx + 1, top + 16, cx + cw - 1, bottom - 1);
        switch (tab) {
            case 0 -> nameTab();
            case 1 -> enchantTab();
            case 2 -> attributeTab();
            case 3 -> generalTab();
            case 4 -> combatTab();
            case 5 -> wearTab();
            case 6 -> foodTab();
            case 7 -> totemTab();
            case 8 -> potionTab();
            case 9 -> specialTab();
            case 10 -> tooltipTab();
            default -> presetTab();
        }
        clipEnd();
        contentHeight = y + scroll - (top + 21);

        drawPreview(width - previewW - 9, top, previewW, bottom - top);
        drawActions(bottom);
    }

    private void drawPreview(int x, int top, int w, int h) {
        box(x, top, w, h, SLATE, WOOD_DARK);
        box(x, top, w, 15, WOOD, WOOD_DARK);
        ctx.drawTextWithShadow(textRenderer, "Preview", x + 6, top + 4, CREAM);
        clipStart(x + 2, top + 15, x + w - 2, top + h - 2);
        if (!error.isEmpty()) {
            int ly = top + 20;
            for (OrderedText line : textRenderer.wrapLines(Text.literal(error), w - 12)) {
                ctx.drawText(textRenderer, line, x + 6, ly, 0xFFFF8A80, false);
                ly += 10;
            }
        } else if (!preview.isEmpty()) {
            int ix = x + w / 2 - 24;
            box(ix - 4, top + 17, 56, 56, PANEL_2, BORDER);
            var m = ctx.getMatrices();
            m.pushMatrix();
            m.translate(ix, top + 21);
            m.scale(3f, 3f);
            ctx.drawItem(preview, 0, 0);
            m.popMatrix();

            int ly = top + 80;
            List<Text> lines = preview.getTooltip(Item.TooltipContext.create(client.world), client.player, TooltipType.BASIC);
            for (Text t : lines) {
                for (OrderedText line : textRenderer.wrapLines(t, w - 12)) {
                    ctx.drawText(textRenderer, line, x + 6, ly, 0xFFFFFFFF, true);
                    ly += 10;
                }
            }
        }
        clipEnd();
    }

    private void drawActions(int top) {
        int by = top + 7;
        if (onDone != null) {
            button(10, by, 70, 15, "Done", true, () -> {
                if (preview.isEmpty()) return;
                onDone.accept(spec);
                close();
            });
            button(84, by, 70, 15, "Cancel", false, this::close);
            return;
        }
        text("Count", 10, by + 4, DIM);
        field("count", 42, by, 32, "1", () -> count, s -> count = s);
        button(78, by, 78, 15, "Give (creative)", false, this::giveCreative);
        button(160, by, 66, 15, "Run /give", false, this::runGive);
        button(230, by, 62, 15, "Copy /give", false, () -> {
            String full = command();
            client.keyboard.setClipboard(full);
            say(full.length() > 256 ? "Copied. Too long for chat: use a command block" : "Copied. Paste it into chat",
                    GOOD);
        });
        if (!status.equals(shownStatus)) {
            shownStatus = status;
            shownAt = System.currentTimeMillis();
        }
        if (!status.isEmpty() && System.currentTimeMillis() - shownAt < 5000) {
            int sw = Math.min(width - 24, textRenderer.getWidth(status) + 14);
            box((width - sw) / 2, top - 16, sw, 15, CREAM, statusColor);
            fitted(status, (width - sw) / 2 + 7, top - 12, sw - 10, statusColor);
        }
    }

    private String shownStatus = "";
    private long shownAt;

    // ---- item building ----

    private int countValue() {
        try {
            return Math.max(1, Math.min(99, Integer.parseInt(count.trim())));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private String command() {
        return "/give @s " + spec.toItemString(itemId) + " " + countValue();
    }

    private void refreshPreview() {
        String source = spec.toItemString(itemId) + " " + countValue();
        if (source.equals(parsedSource) || client.world == null) return;
        parsedSource = source;
        try {
            StringReader reader = new StringReader(spec.toItemString(itemId));
            var result = new ItemStringReader(client.world.getRegistryManager()).consume(reader);
            if (reader.canRead()) throw new IllegalArgumentException("Unexpected text: " + reader.getRemaining());
            ItemStack stack = new ItemStack(result.item(), 1, result.components());
            stack.setCount(Math.min(countValue(), stack.getMaxCount()));
            preview = stack;
            error = "";
        } catch (CommandSyntaxException | RuntimeException e) {
            preview = ItemStack.EMPTY;
            error = e.getMessage() == null ? e.toString() : e.getMessage();
        }
    }

    private void say(String message, int color) {
        status = message;
        statusColor = color;
    }

    private void giveCreative() {
        if (preview.isEmpty()) {
            say("Fix the error in the preview first", BAD);
            return;
        }
        if (!client.player.getAbilities().creativeMode) {
            say("You need creative mode (or use Run /give)", BAD);
            return;
        }
        var inventory = client.player.getInventory();
        int slot = inventory.getSelectedSlot();
        for (int i = 0; i < 9; i++) {
            if (inventory.getStack(i).isEmpty()) {
                slot = i;
                break;
            }
        }
        inventory.setStack(slot, preview.copy());
        client.interactionManager.clickCreativeStack(preview.copy(), 36 + slot);
        say("Placed in hotbar slot " + (slot + 1), GOOD);
    }

    private void runGive() {
        if (preview.isEmpty()) {
            say("Fix the error in the preview first", BAD);
            return;
        }
        String full = command();
        if (full.length() - 1 > MAX_SENT) {
            // Creative mode can hand over the same item without sending a command.
            if (client.player.getAbilities().creativeMode) {
                giveCreative();
            } else {
                client.keyboard.setClipboard(full);
                say("Too long to send, so it was copied", BAD);
            }
            return;
        }
        client.player.networkHandler.sendChatCommand(full.substring(1));
        say("Sent. Needs permission to use /give", DIM);
    }

    private void load(ItemSpec next) {
        spec = next;
        activeLine = spec.name;
        selFrom = selTo = -1;
        unfocus();
    }

    // ---- shared rows ----

    private void heading(String title) {
        y += 2;
        text(title, left, y, ACCENT);
        rule(left, y + 10, right - left);
        y += 15;
    }

    private void note(String message) {
        for (OrderedText line : textRenderer.wrapLines(Text.literal(message), right - left)) {
            ctx.drawText(textRenderer, line, left, y, DIM, false);
            y += 10;
        }
        y += 3;
    }

    private void input(String label, String key, String hint) {
        int lw = Math.min(96, (right - left) / 2);
        fitted(label, left, y + 4, lw - 4, TEXT);
        help(left, y, right - left, 15, label, HELP.get(key));
        field("v:" + key, left + lw, y, right - left - lw, hint, () -> spec.get(key), s -> spec.set(key, s));
        y += 18;
    }

    private void flag(String label, String key) {
        toggle(left, y, right - left, label, spec.on(key), on -> spec.set(key, on ? "true" : ""));
        help(left, y, right - left, 15, label, HELP.get(key));
        y += 17;
    }

    private void choice(String label, String key, String... options) {
        int lw = Math.min(96, (right - left) / 2);
        fitted(label, left, y + 4, lw - 4, TEXT);
        String now = spec.get(key);
        help(left, y, right - left, 15, label, HELP.get(key));
        button(left + lw, y, right - left - lw, 15, now.isEmpty() ? "Default" : pretty(now), !now.isEmpty(),
                () -> pick(label, List.of(options), v -> spec.set(key, v)));
        y += 18;
    }

    private void registryChoice(String label, String key, java.util.Collection<Identifier> ids) {
        choice(label, key, java.util.stream.Stream.concat(java.util.stream.Stream.of(""),
                ids.stream().map(Identifier::toString).sorted()).toArray(String[]::new));
    }

    private void color(String label, String key) {
        int lw = Math.min(96, (right - left) / 2);
        fitted(label, left, y + 4, lw - 4, TEXT);
        help(left, y, right - left, 15, label, HELP.get(key));
        String now = spec.get(key);
        int rgb = now.isEmpty() ? -1 : Integer.parseInt(now);
        if (rgb >= 0) box(left + lw, y, 15, 15, 0xFF000000 | rgb, TEXT);
        button(left + lw + 19, y, 50, 15, "Choose", false,
                () -> pickColor(rgb < 0 ? 0x8B6CFF : rgb, c -> spec.set(key, Integer.toString(c))));
        button(left + lw + 72, y, 32, 15, "Off", false, () -> spec.set(key, ""));
        y += 18;
    }

    private static String pretty(String id) {
        return switch (id) {
            case "true" -> "Always on";
            case "false" -> "Always off";
            case "add_value" -> "Add amount";
            case "add_multiplied_base" -> "% of base";
            case "add_multiplied_total" -> "% of total";
            default -> id.replace("minecraft:", "").replace('_', ' ');
        };
    }

    // ---- name & lore ----

    private void nameTab() {
        heading("Name");
        lineField("name", spec.name, left, right - left, "Custom name...");
        y += 18;
        if (activeLine == spec.name) styleEditor();
        flag("Set as default name", "name_as_item_name");

        heading("Lore");
        for (int i = 0; i < spec.lore.size(); i++) {
            StyledLine line = spec.lore.get(i);
            int index = i;
            lineField("lore" + i, line, left, right - left - 48, "Lore line " + (i + 1));
            button(right - 46, y, 14, 15, "^", false, () -> swap(index, index - 1));
            button(right - 30, y, 14, 15, "v", false, () -> swap(index, index + 1));
            button(right - 14, y, 14, 15, "x", false, () -> {
                spec.lore.remove(line);
                activeLine = spec.name;
                selFrom = selTo = -1;
                unfocus();
            });
            y += 18;
            if (activeLine == line) styleEditor();
        }
        button(left, y, 80, 15, "+ Add line", false, () -> {
            spec.lore.add(new StyledLine());
            activeLine = spec.lore.get(spec.lore.size() - 1);
            selFrom = selTo = -1;
        });
        y += 20;
    }

    private void swap(int a, int b) {
        if (b < 0 || b >= spec.lore.size()) return;
        java.util.Collections.swap(spec.lore, a, b);
        unfocus();
    }

    private void lineField(String key, StyledLine line, int x, int w, String hint) {
        field(key, x, y, w, hint, line::text, s -> {
            line.setText(s);
            activeLine = line;
            selFrom = selTo = -1;
        });
        // The star opens the letter editor for this line.
        int fy = y;
        button(x + w - 13, fy + 1, 12, 13, "*", activeLine == line, () -> {
            activeLine = line;
            selFrom = selTo = -1;
        });
    }

    /** Applies a change to the selected letters, or to the whole line when nothing is selected. */
    private void forSelection(IntConsumer change) {
        int size = activeLine.chars.size();
        int a = selFrom < 0 ? 0 : Math.min(selFrom, selTo);
        int b = selFrom < 0 ? size - 1 : Math.max(selFrom, selTo);
        for (int i = a; i <= b && i < size; i++) change.accept(i);
    }

    private void styleEditor() {
        StyledLine line = activeLine;
        if (line.isEmpty()) return;
        int x = left, rowY = y;
        for (int i = 0; i < line.chars.size(); i++) {
            StyledLine.Ch c = line.chars.get(i);
            String s = new String(Character.toChars(c.cp));
            int w = Math.max(9, textRenderer.getWidth(s) + 4);
            if (x + w > right) {
                x = left;
                rowY += 14;
            }
            boolean selected = selFrom >= 0 && i >= Math.min(selFrom, selTo) && i <= Math.max(selFrom, selTo);
            box(x, rowY, w, 13, selected ? 0xFF8A5A2B : SLATE, selected ? BRASS : WOOD_DARK);
            text(s, x + 2, rowY + 3, 0xFF000000 | (c.color < 0 ? 0xFFFFFF : c.color));
            int index = i;
            // Left click starts a selection, right click extends it.
            area(x, rowY, w, 13, (px, py, b) -> {
                if (b == 1 && selFrom >= 0) selTo = index;
                else selFrom = selTo = index;
            }, false);
            x += w + 1;
        }
        y = rowY + 16;
        note("Left click a letter, right click another to select a range. No selection = whole line.");

        x = left;
        for (int rgb : PALETTE) {
            if (x + 12 > right) {
                x = left;
                y += 13;
            }
            box(x, y, 12, 12, 0xFF000000 | rgb, hover(x, y, 12, 12) ? ACCENT_2 : BORDER);
            click(x, y, 12, 12, () -> forSelection(i -> line.chars.get(i).color = rgb));
            x += 13;
        }
        y += 16;

        int bw = (right - left) / 4 - 2;
        button(left, y, bw, 14, "Custom", false,
                () -> pickColor(0x8B6CFF, c -> forSelection(i -> line.chars.get(i).color = c)));
        button(left + bw + 2, y, bw, 14, "Gradient", false, () -> pickColor(0xFF4D6D, from ->
                pickColor(0x38D6C4, to -> {
                    int a = selFrom < 0 ? 0 : Math.min(selFrom, selTo);
                    int b = selFrom < 0 ? line.chars.size() - 1 : Math.max(selFrom, selTo);
                    Presets.applyGradient(line, a, b, from, to);
                })));
        button(left + 2 * (bw + 2), y, bw, 14, "Select all", false, () -> selFrom = selTo = -1);
        button(left + 3 * (bw + 2), y, bw, 14, "Clear style", false, () -> forSelection(i -> {
            line.chars.get(i).color = -1;
            line.chars.get(i).flags = 0;
        }));
        y += 17;

        String[] names = {"Bold", "Italic", "Under", "Strike", "Magic"};
        int fw = (right - left) / names.length - 2;
        for (int f = 0; f < names.length; f++) {
            int bit = 1 << f;
            int a = selFrom < 0 ? 0 : Math.min(selFrom, selTo);
            boolean active = a < line.chars.size() && (line.chars.get(a).flags & bit) != 0;
            button(left + f * (fw + 2), y, fw, 14, names[f], active, () -> forSelection(i -> {
                if (active) line.chars.get(i).flags &= ~bit;
                else line.chars.get(i).flags |= bit;
            }));
        }
        y += 20;
    }

    // ---- enchantments ----

    private void enchantTab() {
        heading("Enchantments (" + spec.enchants.size() + " chosen)");
        field("enchantSearch", left, y, right - left, "Search enchantments...", () -> enchantQuery, s -> {
            enchantQuery = s;
            scroll = 0;
        });
        y += 18;
        List<RegistryEntry.Reference<Enchantment>> all = client.world.getRegistryManager()
                .getOrThrow(RegistryKeys.ENCHANTMENT).streamEntries()
                .sorted(java.util.Comparator.comparing(e -> e.value().description().getString()))
                .toList();

        int bw = (right - left) / 4 - 2;
        button(left, y, bw, 14, "Add all", false, () -> all.forEach(e ->
                spec.enchants.putIfAbsent(e.registryKey().getValue().toString(), e.value().getMaxLevel())));
        button(left + bw + 2, y, bw, 14, "All max", false, () -> all.forEach(e ->
                spec.enchants.computeIfPresent(e.registryKey().getValue().toString(), (k, v) -> e.value().getMaxLevel())));
        button(left + 2 * (bw + 2), y, bw, 14, "All 255", false, () -> spec.enchants.replaceAll((k, v) -> 255));
        button(left + 3 * (bw + 2), y, bw, 14, "Clear", false, spec.enchants::clear);
        y += 19;

        String q = enchantQuery.toLowerCase(Locale.ROOT);
        for (var entry : all) {
            String id = entry.registryKey().getValue().toString();
            String name = entry.value().description().getString();
            if (!(name + " " + id).toLowerCase(Locale.ROOT).contains(q)) continue;
            Integer level = spec.enchants.get(id);
            int max = entry.value().getMaxLevel();
            toggle(left, y, right - left, level == null ? name : name + "  " + level, level != null, on -> {
                if (on) spec.enchants.put(id, max);
                else spec.enchants.remove(id);
                unfocus();
            });
            y += 16;
            if (level != null) {
                int w = (right - left - 10) / 4 - 2;
                int x = left + 10;
                button(x, y, w, 14, "Min 1", level == 1, () -> spec.enchants.put(id, 1));
                button(x + w + 2, y, w, 14, "Max " + max, level == max, () -> spec.enchants.put(id, max));
                button(x + 2 * (w + 2), y, w, 14, "255", level == 255, () -> spec.enchants.put(id, 255));
                field("lvl:" + id, x + 3 * (w + 2), y, w, "custom", () -> String.valueOf(spec.enchants.get(id)), s -> {
                    try {
                        spec.enchants.put(id, (int) Math.max(1, Math.min(255, Long.parseLong(s.trim()))));
                    } catch (NumberFormatException ignored) {
                        // keep the previous level while the box is incomplete
                    }
                });
                y += 18;
            }
        }
    }

    // ---- attributes and effects ----

    private void attributeTab() {
        heading("Stat boosts");
        note("These replace the item's normal stats. For percentages, 0.5 means 50% more.");
        int i = 0;
        for (ItemSpec.Attribute a : spec.attributes) {
            String key = "attr" + (i++);
            int w = right - left;
            button(left, y, w - 17, 15, pretty(a.id), false,
                    () -> pick("Attribute", ids(Registries.ATTRIBUTE.getIds()), v -> a.id = v));
            button(right - 15, y, 15, 15, "x", false, () -> {
                spec.attributes.remove(a);
                unfocus();
            });
            y += 17;
            field(key, left, y, w / 4, "amount", () -> a.amount, s -> a.amount = s);
            button(left + w / 4 + 2, y, w / 2 - 4, 15, pretty(a.operation), false, () -> pick("Operation",
                    List.of("add_value", "add_multiplied_base", "add_multiplied_total"), v -> a.operation = v));
            button(left + w * 3 / 4, y, w - w * 3 / 4, 15, a.slot, false, () -> pick("Slot",
                    List.of("any", "mainhand", "offhand", "hand", "head", "chest", "legs", "feet", "armor", "body"),
                    v -> a.slot = v));
            y += 21;
        }
        button(left, y, 100, 15, "+ Add stat", false, () -> spec.attributes.add(new ItemSpec.Attribute()));
        y += 20;
    }

    private void effectList(String prefix, List<ItemSpec.Effect> list) {
        int i = 0;
        for (ItemSpec.Effect e : list) {
            String key = prefix + (i++);
            int w = right - left;
            button(left, y, w - 17, 15, pretty(e.id), false,
                    () -> pick("Effect", ids(Registries.STATUS_EFFECT.getIds()), v -> e.id = v));
            button(right - 15, y, 15, 15, "x", false, () -> {
                list.remove(e);
                unfocus();
            });
            y += 17;
            text("Lvl", left, y + 4, DIM);
            field(key + "l", left + 18, y, 30, "1", () -> e.level, s -> e.level = s);
            text("Secs", left + 52, y + 4, DIM);
            field(key + "s", left + 76, y, 40, "-1=inf", () -> e.seconds, s -> e.seconds = s);
            toggle(left + 122, y, w - 122, "Particles", e.particles, on -> e.particles = on);
            y += 21;
        }
        button(left, y, 90, 15, "+ Add effect", false, () -> list.add(new ItemSpec.Effect()));
        y += 20;
    }

    // ---- simple categories ----

    private void generalTab() {
        heading("General");
        flag("Unbreakable", "unbreakable");
        choice("Shimmer", "glint", "true", "false", "");
        choice("Rarity", "rarity", "common", "uncommon", "rare", "epic", "");
        input("Stack size", "max_stack", "1 - 99");
        if (spec.on("unbreakable")) {
            note("Durability settings are hidden: an unbreakable item never wears down.");
        } else {
            input("Total durability", "max_damage", "number (stack of 1)");
            input("Wear used up", "damage", "number");
        }
        input("Anvil penalty", "repair_cost", "number");
        input("Looks like", "item_model", "e.g. diamond_sword");
        input("Texture pack ID", "model_data", "number for packs");
    }

    private void combatTab() {
        heading("Tools and combat");
        input("Mining speed", "mine_speed", "e.g. 100");
        input("Stuns shields (s)", "disable_shield", "seconds");
        input("Table luck", "enchantable", "for the table");
        input("Reuse delay (s)", "cooldown", "seconds");
        heading("Adventure mode");
        input("Can break", "can_break", "stone or #logs");
        input("Can place on", "can_place", "grass_block");
        note("Attack damage and speed are on the Stats tab. Hover over a setting for help.");
    }

    private void wearTab() {
        heading("Wearable");
        choice("Wear it on", "equip_slot", "head", "chest", "legs", "feet", "offhand", "body", "");
        flag("Glides like an elytra", "glider");
        flag("Survives fire and lava", "fireproof");
        color("Dye colour", "dye");
        heading("Armour trim (pick both)");
        registryChoice("Material", "trim_material",
                client.world.getRegistryManager().getOrThrow(RegistryKeys.TRIM_MATERIAL).getIds());
        registryChoice("Pattern", "trim_pattern",
                client.world.getRegistryManager().getOrThrow(RegistryKeys.TRIM_PATTERN).getIds());
    }

    private void foodTab() {
        heading("Food");
        flag("Make it edible", "edible");
        input("Food points", "nutrition", "4");
        input("Fullness", "saturation", "2");
        input("Seconds to eat", "eat_seconds", "1.6");
        flag("Edible when full", "always_eat");
        heading("Effects when eaten");
        effectList("eat", spec.eatEffects);
    }

    private void totemTab() {
        heading("Totem");
        flag("Saves you from death", "totem");
        flag("Clear old effects first", "totem_clear");
        note("Works while held in either hand.");
        heading("Effects after saving you");
        effectList("totem", spec.totemEffects);
    }

    private void potionTab() {
        heading("Potion");
        note("For potions, splash and lingering potions and tipped arrows.");
        registryChoice("Base potion", "potion", Registries.POTION.getIds());
        color("Liquid colour", "potion_color");
        heading("Custom effects");
        effectList("potion", spec.potionEffects);
    }

    private void specialTab() {
        heading("Player head");
        input("Player name", "skull_owner", "username");
        heading("Firework rocket");
        input("Flight time", "rocket_flight", "0 - 255");
        choice("Explosion", "rocket_shape", "small_ball", "large_ball", "star", "creeper", "burst", "");
        color("Colour", "rocket_color");
        flag("Trail", "rocket_trail");
        flag("Twinkle", "rocket_twinkle");
        heading("Shield");
        choice("Base colour", "shield_color", "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
                "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black", "");
        heading("Furnace (place to use)");
        input("Fuel inside", "fuel_item", "e.g. coal");
        input("Fuel amount", "fuel_count", "64");
        heading("Head note block sound");
        registryChoice("Sound", "note_sound", Registries.SOUND_EVENT.getIds());
    }

    private void tooltipTab() {
        heading("Tooltip");
        flag("Hide whole tooltip", "hide_tooltip");
        for (String part : new String[]{"enchantments", "stored_enchantments", "attribute_modifiers", "unbreakable",
                "can_break", "can_place_on", "dyed_color", "potion_contents", "trim", "fireworks", "container"}) {
            boolean hidden = spec.hidden.contains(part);
            toggle(left, y, right - left, "Hide " + pretty(part), hidden, on -> {
                if (on) spec.hidden.add(part);
                else spec.hidden.remove(part);
            });
            y += 17;
        }
        heading("Advanced: raw code");
        note("Typed exactly as inside /give brackets, e.g. swing_animation={type:\"stab\"}");
        field("raw", left, y, right - left, "component=value,component=value", () -> spec.get("raw"),
                s -> spec.set("raw", s));
        y += 20;
    }

    private void presetTab() {
        heading("Built-in presets");
        for (Map.Entry<String, ItemSpec> p : Presets.builtIn().entrySet()) {
            button(left, y, right - left, 15, p.getKey(), false, () -> {
                load(p.getValue());
                say("Loaded " + p.getKey(), GOOD);
            });
            y += 17;
        }
        heading("Your presets");
        field("presetName", left, y, right - left - 52, "Preset name...", () -> presetName, s -> presetName = s);
        button(right - 50, y, 50, 15, "Save", false, () -> {
            if (presetName.isBlank()) {
                say("Type a preset name first", BAD);
                return;
            }
            Presets.saved().put(presetName.trim(), Presets.copy(spec));
            Presets.write();
            say("Saved " + presetName.trim(), GOOD);
        });
        y += 20;
        for (String name : new ArrayList<>(Presets.saved().keySet())) {
            button(left, y, right - left - 17, 15, name, false, () -> {
                load(Presets.copy(Presets.saved().get(name)));
                presetName = name;
                say("Loaded " + name, GOOD);
            });
            button(right - 15, y, 15, 15, "x", false, () -> {
                Presets.saved().remove(name);
                Presets.write();
            });
            y += 17;
        }
    }

    // ---- popups ----

    private static List<String> ids(java.util.Collection<Identifier> ids) {
        return ids.stream().map(Identifier::toString).sorted().toList();
    }

    /** A searchable list. An option of "" means "back to default". */
    private void pick(String title, List<String> options, Consumer<String> done) {
        String[] query = {""};
        int[] offset = {0};
        listScroll = offset;
        modal = () -> {
            int w = Math.min(220, width - 20), h = Math.min(220, height - 20);
            int x = (width - w) / 2, top = (height - h) / 2;
            box(x, top, w, h, PANEL, ACCENT);
            text(title, x + 8, top + 7, TEXT);
            button(x + w - 20, top + 3, 16, 14, "x", false, () -> modal = null);
            field("pick", x + 6, top + 20, w - 12, "Search...", () -> query[0], s -> {
                query[0] = s;
                offset[0] = 0;
            });
            List<String> shown = options.stream()
                    .filter(o -> pretty(o).contains(query[0].toLowerCase(Locale.ROOT))).toList();
            int listTop = top + 39, listH = h - 45;
            offset[0] = Math.max(0, Math.min(offset[0], shown.size() * 14 - listH));
            clipStart(x + 6, listTop, x + w - 6, listTop + listH);
            for (int i = 0; i < shown.size(); i++) {
                int ry = listTop + i * 14 - offset[0];
                if (ry < listTop - 14 || ry > listTop + listH) continue;
                String option = shown.get(i);
                button(x + 6, ry, w - 12, 13, option.isEmpty() ? "Default" : pretty(option), false, () -> {
                    modal = null;
                    done.accept(option);
                });
            }
            clipEnd();
        };
    }

    private int[] listScroll = {0};

    private void pickColor(int start, IntConsumer done) {
        float[] hsv = toHsv(start);
        String[] hex = {String.format("%06X", start)};
        Runnable sync = () -> hex[0] = String.format("%06X", fromHsv(hsv[0], hsv[1], hsv[2]));
        modal = () -> {
            int w = 176, h = 172;
            int x = (width - w) / 2, top = (height - h) / 2;
            box(x, top, w, h, PANEL, ACCENT);
            int sx = x + 8, sy = top + 8, sw = 140, sh = 100;
            for (int i = 0; i < sw; i++) {
                ctx.fillGradient(sx + i, sy, sx + i + 1, sy + sh,
                        0xFF000000 | fromHsv(hsv[0], i / (float) (sw - 1), 1), 0xFF000000);
            }
            box(sx + (int) (hsv[1] * (sw - 1)) - 2, sy + (int) ((1 - hsv[2]) * (sh - 1)) - 2, 5, 5,
                    0xFF000000 | fromHsv(hsv[0], hsv[1], hsv[2]), 0xFFFFFFFF);
            area(sx, sy, sw, sh, (px, py, b) -> {
                hsv[1] = clamp((float) (px - sx) / (sw - 1));
                hsv[2] = 1 - clamp((float) (py - sy) / (sh - 1));
                sync.run();
            }, true);

            int hx = sx + sw + 6;
            for (int i = 0; i < sh; i++) {
                ctx.fill(hx, sy + i, hx + 14, sy + i + 1, 0xFF000000 | fromHsv(i / (float) sh, 1, 1));
            }
            ctx.fill(hx - 2, sy + (int) (hsv[0] * sh), hx + 16, sy + (int) (hsv[0] * sh) + 1, 0xFFFFFFFF);
            area(hx, sy, 14, sh, (px, py, b) -> {
                hsv[0] = clamp((float) (py - sy) / sh) * 0.999f;
                sync.run();
            }, true);

            box(sx, sy + sh + 8, 30, 15, 0xFF000000 | fromHsv(hsv[0], hsv[1], hsv[2]), TEXT);
            text("#", sx + 37, sy + sh + 12, DIM);
            field("hex", sx + 46, sy + sh + 8, 60, "RRGGBB", () -> hex[0], s -> {
                hex[0] = s;
                if (s.matches("[0-9a-fA-F]{6}")) {
                    float[] n = toHsv(Integer.parseInt(s, 16));
                    System.arraycopy(n, 0, hsv, 0, 3);
                }
            });
            button(sx, top + h - 22, 78, 15, "Apply", true, () -> {
                modal = null;
                unfocus();
                done.accept(fromHsv(hsv[0], hsv[1], hsv[2]));
            });
            button(sx + 82, top + h - 22, 78, 15, "Cancel", false, () -> modal = null);
        };
    }

    private static float clamp(float f) {
        return Math.max(0, Math.min(1, f));
    }

    private static int fromHsv(float h, float s, float v) {
        return java.awt.Color.HSBtoRGB(h, s, v) & 0xFFFFFF;
    }

    private static float[] toHsv(int rgb) {
        return java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
    }

    @Override
    public boolean mouseScrolled(double x, double mouseY, double horizontal, double vertical) {
        if (modal != null) listScroll[0] -= (int) (vertical * 28);
        else scroll -= (int) (vertical * 24);
        return true;
    }
}
