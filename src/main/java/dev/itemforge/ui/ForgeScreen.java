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
    static final int BG = 0xF0101019, PANEL = 0xFF191926, PANEL_2 = 0xFF222234, BORDER = 0xFF35354F;
    static final int ACCENT = 0xFF8B6CFF, ACCENT_2 = 0xFF38D6C4, TEXT = 0xFFEDEBFA, DIM = 0xFF9995B5;
    static final int BAD = 0xFFFF6B7A, GOOD = 0xFF7CFFB2;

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
        lines.add(Text.literal(helpTitle).formatted(Formatting.AQUA).asOrderedText());
        lines.addAll(textRenderer.wrapLines(Text.literal(helpText), Math.min(190, width / 2)));
        ctx.drawOrderedTooltip(textRenderer, lines, mx, my);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, width, height, 0xE0120F24, 0xF008080F);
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

    void box(int x, int y, int w, int h, int fill, int border) {
        // rounded: the border is drawn as four edges so the corners stay open
        ctx.fill(x + 2, y, x + w - 2, y + 1, border);
        ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
        ctx.fill(x, y + 2, x + 1, y + h - 2, border);
        ctx.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    void text(String s, int x, int y, int color) {
        ctx.drawText(textRenderer, s, x, y, color, false);
    }

    void fitted(String s, int x, int y, int w, int color) {
        text(textRenderer.getWidth(s) <= w ? s : textRenderer.trimToWidth(s, Math.max(0, w - 6)) + "..", x, y, color);
    }

    void button(int x, int y, int w, int h, String label, boolean selected, Runnable action) {
        boolean over = hover(x, y, w, h);
        box(x, y, w, h, selected ? 0xFF4B3A99 : over ? 0xFF303049 : PANEL_2, selected ? ACCENT : over ? ACCENT_2 : BORDER);
        int tw = Math.min(w - 4, textRenderer.getWidth(label));
        fitted(label, x + (w - tw) / 2, y + (h - 8) / 2, w - 4, TEXT);
        click(x, y, w, h, action);
    }

    void toggle(int x, int y, int w, String label, boolean on, Consumer<Boolean> set) {
        box(x, y + 2, 22, 11, on ? 0xFF2F8F83 : PANEL_2, on ? ACCENT_2 : BORDER);
        ctx.fill(on ? x + 13 : x + 2, y + 4, on ? x + 20 : x + 9, y + 11, TEXT);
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
        box(x, y, w, h, 0xFF0C0C14, focused ? ACCENT : hover(x, y, w, h) ? ACCENT_2 : BORDER);
        int ty = y + (h - 8) / 2;
        String value = focused ? buffer : get.get();
        int inner = w - pad - 4;
        if (value.isEmpty() && !focused) {
            fitted(hint, x + pad, ty, inner, 0xFF66627F);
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
