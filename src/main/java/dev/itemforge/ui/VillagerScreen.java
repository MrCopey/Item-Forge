package dev.itemforge.ui;

import dev.itemforge.VillagerDesign;
import dev.itemforge.VillagerDesign.Slot;
import dev.itemforge.VillagerDesign.Trade;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.village.VillagerData;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Laid out like the trading screen, with the inventory side replaced by a preview of the villager.
 * Panels, buttons and slots use the game's own sprites and colours, so resource packs apply.
 */
public class VillagerScreen extends ForgeScreen {
    private static final int W = 276, H = 166;
    private static final int ROW = 20, ROWS = 5;
    private static final int LABEL = 0xFF404040;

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

    /** The same darkening the game puts behind its own containers. */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
    }

    @Override
    protected void draw() {
        left = (width - W) / 2;
        top = Math.max(4, (height - H - 36) / 2);
        tooltip = ItemStack.EMPTY;

        panel(left, top, W, H);
        label("Trades", left + 40, top + 6);
        label(pretty(DESIGN.job) + " - " + DESIGN.trades.size() + (DESIGN.trades.size() == 1 ? " trade" : " trades"),
                left + 120, top + 6);

        drawTrades();
        vanillaButton(left + 5, top + 121, 109, 20, "Job: " + pretty(DESIGN.job), true,
                () -> choose("Villager job", VillagerDesign.JOBS, v -> DESIGN.job = v));
        vanillaButton(left + 5, top + 142, 109, 20, "Biome: " + pretty(DESIGN.biome), true,
                () -> choose("Villager biome", VillagerDesign.BIOMES, v -> DESIGN.biome = v));

        // preview
        int px = left + 118, py = top + 17, pw = 153, ph = 144;
        inset(px, py, pw, ph, 0xFF000000);
        if (model != null) {
            InventoryScreen.drawEntity(ctx, px + 1, py + 1, px + pw - 1, py + ph - 1, 58, 0.0625f, mx, my, model);
        }

        boolean ready = !DESIGN.trades.isEmpty();
        vanillaButton(left + 36, top + H + 3, 100, 20, "Run command", ready, this::run);
        vanillaButton(left + 140, top + H + 3, 100, 20, "Copy command", ready, this::copy);
        String line = status.isEmpty() && !ready ? "Press + to add a trade" : status;
        ctx.drawCenteredTextWithShadow(textRenderer, line, width / 2, top + H + 26, 0xFFFFFFFF);

        if (!tooltip.isEmpty()) ctx.drawItemTooltip(textRenderer, tooltip, mx, my);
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
        inset(left + 4, listTop - 1, 8, listH + 2, 0xFF8B8B8B);
        int travel = listH - 27;
        int knob = listTop + (max == 0 ? 0 : travel * scroll / max);
        sprite(max == 0 ? "container/villager/scroller_disabled" : "container/villager/scroller", left + 5, knob, 6, 27);
        if (max > 0) {
            area(left + 4, listTop, 8, listH, (x, y, b) -> {
                double at = (y - listTop - 13) / travel;
                scroll = (int) Math.round(Math.max(0, Math.min(1, at)) * max);
            }, true);
        }

        for (int row = 0; row < ROWS; row++) {
            int i = scroll + row, y = listTop + row * ROW;
            if (i < DESIGN.trades.size()) {
                Trade trade = DESIGN.trades.get(i);
                vanillaButton(left + 14, y, 88, ROW, "", true, () -> editTrade(trade));
                icon(trade.first, left + 17, y + 2);
                icon(trade.second, left + 38, y + 2);
                sprite("container/villager/trade_arrow", left + 62, y + 5, 10, 9);
                icon(trade.result, left + 80, y + 2);
                vanillaButton(left + 103, y + 3, 12, 14, "x", true, () -> {
                    DESIGN.trades.remove(trade);
                    status = "";
                });
            } else if (i == DESIGN.trades.size()) {
                vanillaButton(left + 14, y, 88, ROW, "+", true, () -> editTrade(null));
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
            panel(x, y, w, h);
            label(existing == null ? "New trade" : "Change trade", x + 8, y + 7);

            for (int i = 0; i < 3; i++) {
                Slot slot = slots[i];
                int cx = x + (i == 2 ? 196 : 36 + i * 64); // centre of the column
                label(names[i] + (i == 1 ? " (opt.)" : ""), cx - textRenderer.getWidth(names[i] + (i == 1 ? " (opt.)" : "")) / 2, y + 21);
                sprite("container/slot", cx - 9, y + 32, 18, 18);
                if (slot.isEmpty()) {
                    label("+", cx - 2, y + 37);
                } else {
                    ctx.drawItem(slot.stack, cx - 8, y + 33);
                    ctx.drawStackOverlay(textRenderer, slot.stack, cx - 8, y + 33);
                    if (hover(cx - 8, y + 33, 16, 16)) hovered[0] = slot.stack;
                }
                click(cx - 9, y + 32, 18, 18, () -> pickItem(slot));

                boolean filled = !slot.isEmpty();
                vanillaButton(cx - 27, y + 54, 16, 14, "-", filled, () -> addCount(slot, -1));
                String count = filled ? Integer.toString(slot.count) : "-";
                label(count, cx - textRenderer.getWidth(count) / 2, y + 57);
                vanillaButton(cx + 11, y + 54, 16, 14, "+", filled, () -> addCount(slot, 1));
                vanillaButton(cx - 27, y + 71, 54, 14, "Customise", filled, () -> customise(slot));
                vanillaButton(cx - 27, y + 87, 54, 14, "Clear", filled, slot::clear);
            }
            sprite("container/villager/trade_arrow", x + 145, y + 37, 10, 9);
            label(message[0], x + 8, y + 104);

            vanillaButton(x + 16, y + 112, 100, 16, existing == null ? "Add trade" : "Save", draft.complete(), () -> {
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
            vanillaButton(x + 124, y + 112, 100, 16, "Cancel", true, () -> modal = null);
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
            panel(x, y, w, h);
            label(title, x + 8, y + 7);
            for (int i = 0; i < options.length; i++) {
                String option = options[i];
                vanillaButton(x + 6 + (i % 2) * 96, y + 20 + (i / 2) * 18, 92, 16, pretty(option), true, () -> {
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

    // ---- vanilla-style drawing ----

    private static String pretty(String id) {
        return id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1);
    }

    private void label(String s, int x, int y) {
        ctx.drawText(textRenderer, s, x, y, LABEL, false);
    }

    private void sprite(String path, int x, int y, int w, int h) {
        ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla(path), x, y, w, h);
    }

    private void panel(int x, int y, int w, int h) {
        ctx.fill(x + 2, y, x + w - 2, y + h, 0xFF000000);
        ctx.fill(x, y + 2, x + w, y + h - 2, 0xFF000000);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF555555);
        ctx.fill(x + 1, y + 1, x + w - 3, y + h - 3, 0xFFFFFFFF);
        ctx.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFFC6C6C6);
    }

    private void inset(int x, int y, int w, int h, int fill) {
        ctx.fill(x, y, x + w, y + h, 0xFFFFFFFF);
        ctx.fill(x, y, x + w - 1, y + h - 1, 0xFF373737);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private void vanillaButton(int x, int y, int w, int h, String label, boolean active, Runnable action) {
        String look = !active ? "widget/button_disabled" : hover(x, y, w, h) ? "widget/button_highlighted" : "widget/button";
        sprite(look, x, y, w, h);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(label), x + w / 2, y + (h - 8) / 2,
                active ? 0xFFFFFFFF : 0xFFA0A0A0);
        if (active) click(x, y, w, h, action);
    }
}
