package dev.itemforge.ui;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A tiny immediate-mode toolkit: widgets are drawn every frame and register their own click areas. */
public abstract class ForgeScreen extends Screen {
    // A workshop look: parchment pages in wooden frames, with rust and forest green accents.
    static final int PANEL = 0xFFE9D8B4, PANEL_2 = 0xFFDBC597, BORDER = 0xFF7A5A36;
    static final int ACCENT = 0xFFA63D2F, ACCENT_2 = 0xFF2F6B4F, TEXT = 0xFF2E1E12, DIM = 0xFF6E563C;
    static final int BAD = 0xFFB02A2A, GOOD = 0xFF2E6B32;
    static final int HOVER = 0xFFF8ECC9, FIELD = 0xFFFAF2DC, HINT = 0xFF9C8464, CREAM = 0xFFFFF4D6;
    static final int SLATE = 0xFF2A211B, WOOD = 0xFF6B4423, WOOD_DARK = 0xFF2E1B0D, BRASS = 0xFFD9A93F;

    interface PointAction {
        void at(double x, double y, int button);
    }

    private record Hit(int x, int y, int w, int h, int[] clip, PointAction action, boolean draggable) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h
                    && (clip == null || (px >= clip[0] && px < clip[2] && py >= clip[1] && py < clip[3]));
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private Hit dragging;
    private int[] clip;
    protected DrawContext ctx;
    protected int mx, my;

    private String focus;
    private String buffer = "";
    private int cursor;
    private Consumer<String> focusSetter;
    private boolean focusSeen;

    /** A popup drawn over everything else; while open only it can be clicked. */
    protected Runnable modal;

    protected ForgeScreen() {
        super(Text.literal("Item Forge"));
    }

    protected abstract void draw();

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        ctx = context;
        mx = mouseX;
        my = mouseY;
        clip = null;
        hits.clear();
        focusSeen = false;
        helpText = null;
        if (modal != null) {
            mx = -1000;
            my = -1000;
        }
        draw();
        if (modal != null) {
            ctx.createNewRootLayer();
            hits.clear();
            mx = mouseX;
            my = mouseY;
            clip = null;
            helpText = null;
            ctx.fill(0, 0, width, height, 0xB0000000);
            modal.run();
        }
        if (!focusSeen) focus = null;
        if (helpText != null) drawHelp();
    }

    private String helpTitle;
    private String helpText;

    /** Explains a control when the mouse is over it. */
    void help(int x, int y, int w, int h, String title, String text) {
        if (text != null && hover(x, y, w, h)) {
            helpTitle = title;
            helpText = text;
        }
    }

    private void drawHelp() {
        List<OrderedText> lines = new ArrayList<>();
        lines.add(Text.literal(helpTitle).formatted(Formatting.GOLD).asOrderedText());
        lines.addAll(textRenderer.wrapLines(Text.literal(helpText), Math.min(190, width / 2)));
        ctx.drawOrderedTooltip(textRenderer, lines, mx, my);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, width, height, 0xC01A1008, 0xE00D0804);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ---- drawing helpers ----

    void area(int x, int y, int w, int h, PointAction action, boolean draggable) {
        hits.add(new Hit(x, y, w, h, clip == null ? null : clip.clone(), action, draggable));
    }

    void click(int x, int y, int w, int h, Runnable action) {
        area(x, y, w, h, (px, py, b) -> action.run(), false);
    }

    boolean hover(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h
                && (clip == null || (mx >= clip[0] && mx < clip[2] && my >= clip[1] && my < clip[3]));
    }

    void clipStart(int x1, int y1, int x2, int y2) {
        clip = new int[]{x1, y1, x2, y2};
        ctx.enableScissor(x1, y1, x2, y2);
    }

    void clipEnd() {
        clip = null;
        ctx.disableScissor();
    }

    /** A square, bevelled block. */
    void box(int x, int y, int w, int h, int fill, int border) {
        ctx.fill(x, y, x + w, y + h, border);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        if (w >= 10 && h >= 10) {
            ctx.fill(x + 1, y + 1, x + w - 1, y + 2, 0x50FFFFFF);
            ctx.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x30000000);
        }
    }

    /** A wooden frame with brass corners around a parchment page. */
    void window(int x, int y, int w, int h) {
        ctx.fill(x + 4, y + 4, x + w + 4, y + h + 4, 0x60000000);
        ctx.fill(x, y, x + w, y + h, WOOD_DARK);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, WOOD);
        for (int gy = y + 2; gy < y + h - 1; gy += 3) {
            ctx.fill(x + 1, gy, x + 5, gy + 1, 0x40000000);
            ctx.fill(x + w - 5, gy + 1, x + w - 1, gy + 2, 0x40000000);
        }
        ctx.fill(x + 5, y + 5, x + w - 5, y + h - 5, BRASS);
        ctx.fill(x + 6, y + 6, x + w - 6, y + h - 6, PANEL);
        for (int cx : new int[]{x + 1, x + w - 5}) {
            for (int cy : new int[]{y + 1, y + h - 5}) {
                ctx.fill(cx, cy, cx + 4, cy + 4, BRASS);
                ctx.fill(cx + 1, cy + 1, cx + 3, cy + 3, WOOD_DARK);
            }
        }
    }

    /** A red ribbon with a title on it, centred on {@code cx}. */
    void banner(String title, int cx, int y) {
        int half = textRenderer.getWidth(title) / 2 + 12;
        for (int side : new int[]{-1, 1}) {
            int tail = cx + side * (half + 5);
            ctx.fill(tail - 6, y + 4, tail + 6, y + 15, 0xFF6E241B);
            ctx.fill(tail + side * 3, y + 8, tail + side * 6, y + 11, WOOD);
        }
        box(cx - half, y, half * 2, 14, ACCENT, WOOD_DARK);
        ctx.drawCenteredTextWithShadow(textRenderer, title, cx, y + 3, CREAM);
    }

    /** A double ruled line. */
    void rule(int x, int y, int w) {
        ctx.fill(x, y, x + w, y + 1, BORDER);
        ctx.fill(x, y + 2, x + w, y + 3, 0x507A5A36);
    }

    void text(String s, int x, int y, int color) {
        ctx.drawText(textRenderer, s, x, y, color, false);
    }

    void fitted(String s, int x, int y, int w, int color) {
        text(textRenderer.getWidth(s) <= w ? s : textRenderer.trimToWidth(s, Math.max(0, w - 6)) + "..", x, y, color);
    }

    void button(int x, int y, int w, int h, String label, boolean selected, Runnable action) {
        boolean over = hover(x, y, w, h);
        box(x, y, w, h, selected ? ACCENT : over ? HOVER : PANEL_2, selected ? WOOD_DARK : over ? ACCENT : BORDER);
        int tw = Math.min(w - 4, textRenderer.getWidth(label));
        fitted(label, x + (w - tw) / 2, y + (h - 8) / 2, w - 4, selected ? CREAM : TEXT);
        click(x, y, w, h, action);
    }

    void toggle(int x, int y, int w, String label, boolean on, Consumer<Boolean> set) {
        box(x, y + 2, 22, 11, on ? ACCENT_2 : PANEL_2, on ? WOOD_DARK : BORDER);
        box(on ? x + 12 : x + 1, y + 3, 9, 9, CREAM, WOOD_DARK);
        fitted(label, x + 28, y + 4, w - 28, on ? TEXT : DIM);
        click(x, y, w, 15, () -> set.accept(!on));
    }

    /** A single-line text box. {@code key} must be unique on screen. */
    void field(String key, int x, int y, int w, String hint, Supplier<String> get, Consumer<String> set) {
        field(key, x, y, w, 15, 4, hint, get, set);
    }

    /** A text box of any height; {@code pad} is the space left of the text. */
    void field(String key, int x, int y, int w, int h, int pad, String hint,
               Supplier<String> get, Consumer<String> set) {
        boolean focused = key.equals(focus);
        if (focused) {
            focusSeen = true;
            focusSetter = set;
        }
        box(x, y, w, h, FIELD, focused ? ACCENT : hover(x, y, w, h) ? ACCENT_2 : BORDER);
        int ty = y + (h - 8) / 2;
        String value = focused ? buffer : get.get();
        int inner = w - pad - 4;
        if (value.isEmpty() && !focused) {
            fitted(hint, x + pad, ty, inner, HINT);
        } else {
            int from = 0;
            int caret = focused ? Math.min(cursor, value.length()) : 0;
            while (from < caret && textRenderer.getWidth(value.substring(from, caret)) > inner) from++;
            String shown = textRenderer.trimToWidth(value.substring(from), inner);
            text(shown, x + pad, ty, TEXT);
            if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
                int cx = x + pad + textRenderer.getWidth(value.substring(from, caret));
                ctx.fill(cx, ty - 1, cx + 1, ty + 9, ACCENT_2);
            }
        }
        click(x, y, w, h, () -> {
            focus = key;
            buffer = get.get();
            cursor = buffer.length();
            focusSetter = set;
        });
    }

    /** Puts the cursor in a text box without a click. Does nothing if it is already there. */
    void focusOn(String key, String value, Consumer<String> set) {
        if (key.equals(focus)) return;
        focus = key;
        buffer = value;
        cursor = value.length();
        focusSetter = set;
    }

    void unfocus() {
        focus = null;
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.contains(click.x(), click.y())) {
                focus = null;
                dragging = h.draggable ? h : null;
                h.action.at(click.x(), click.y(), click.button());
                return true;
            }
        }
        focus = null;
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging != null) dragging.action.at(click.x(), click.y(), click.button());
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return true;
    }

    private void edit(String next, int newCursor) {
        buffer = next;
        cursor = newCursor;
        focusSetter.accept(next);
    }

    private void insert(String s) {
        edit(buffer.substring(0, cursor) + s + buffer.substring(cursor), cursor + s.length());
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (focus == null) return false;
        int cp = input.codepoint();
        if (cp >= 32 && cp != 127 && cp != '\u00A7') insert(new String(Character.toChars(cp)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (focus != null) focus = null;
            else if (modal != null) modal = null;
            else close();
            return true;
        }
        if (focus == null) return false;
        boolean ctrl = (input.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
        cursor = Math.min(cursor, buffer.length());
        if (ctrl && key == GLFW.GLFW_KEY_V) {
            insert(client.keyboard.getClipboard().replace("\n", " ").replace("\r", "").replace("\u00A7", ""));
        } else if (ctrl && key == GLFW.GLFW_KEY_C) {
            client.keyboard.setClipboard(buffer);
        } else if (ctrl && key == GLFW.GLFW_KEY_A) {
            edit("", 0); // clear the box
        } else if (key == GLFW.GLFW_KEY_BACKSPACE && cursor > 0) {
            int prev = buffer.offsetByCodePoints(cursor, -1);
            edit(buffer.substring(0, prev) + buffer.substring(cursor), prev);
        } else if (key == GLFW.GLFW_KEY_DELETE && cursor < buffer.length()) {
            int next = buffer.offsetByCodePoints(cursor, 1);
            edit(buffer.substring(0, cursor) + buffer.substring(next), cursor);
        } else if (key == GLFW.GLFW_KEY_LEFT && cursor > 0) {
            cursor = buffer.offsetByCodePoints(cursor, -1);
        } else if (key == GLFW.GLFW_KEY_RIGHT && cursor < buffer.length()) {
            cursor = buffer.offsetByCodePoints(cursor, 1);
        } else if (key == GLFW.GLFW_KEY_HOME) {
            cursor = 0;
        } else if (key == GLFW.GLFW_KEY_END) {
            cursor = buffer.length();
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            focus = null;
        }
        return true;
    }
}
