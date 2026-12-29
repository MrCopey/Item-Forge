package dev.itemforge;

import java.util.ArrayList;
import java.util.List;

/** A line of text where every character has its own colour and formatting. */
public class StyledLine {
    public static final int BOLD = 1, ITALIC = 2, UNDERLINE = 4, STRIKE = 8, OBFUSCATED = 16;

    public static class Ch {
        public int cp;
        public int color = -1; // -1 = game default
        public int flags;

        public Ch() {}

        public Ch(int cp, int color, int flags) {
            this.cp = cp;
            this.color = color;
            this.flags = flags;
        }
    }

    public List<Ch> chars = new ArrayList<>();

    public String text() {
        StringBuilder sb = new StringBuilder();
        for (Ch c : chars) sb.appendCodePoint(c.cp);
        return sb.toString();
    }

    public boolean isEmpty() {
        return chars.isEmpty();
    }

    /** Applies an edit from a plain text box while keeping the styles of untouched characters. */
    public void setText(String next) {
        int[] now = next.codePoints().toArray();
        int start = 0;
        while (start < now.length && start < chars.size() && chars.get(start).cp == now[start]) start++;
        int end = 0;
        while (end < now.length - start && end < chars.size() - start
                && chars.get(chars.size() - 1 - end).cp == now[now.length - 1 - end]) end++;

        Ch template = start > 0 ? chars.get(start - 1) : chars.isEmpty() ? new Ch() : chars.get(0);
        List<Ch> result = new ArrayList<>(chars.subList(0, start));
        for (int i = start; i < now.length - end; i++) result.add(new Ch(now[i], template.color, template.flags));
        result.addAll(chars.subList(chars.size() - end, chars.size()));
        chars = result;
    }

    /** Serialises to an SNBT text component, merging runs that share a style. */
    public String toSnbt() {
        StringBuilder out = new StringBuilder("{text:\"\",italic:false,extra:[");
        int i = 0;
        boolean first = true;
        while (i < chars.size()) {
            Ch s = chars.get(i);
            StringBuilder run = new StringBuilder();
            while (i < chars.size() && chars.get(i).color == s.color && chars.get(i).flags == s.flags) {
                run.appendCodePoint(chars.get(i++).cp);
            }
            if (!first) out.append(',');
            first = false;
            out.append("{text:").append(ItemSpec.quote(run.toString()));
            if (s.color >= 0) out.append(",color:\"").append(String.format("#%06X", s.color)).append('"');
            out.append(",bold:").append((s.flags & BOLD) != 0);
            out.append(",italic:").append((s.flags & ITALIC) != 0);
            out.append(",underlined:").append((s.flags & UNDERLINE) != 0);
            out.append(",strikethrough:").append((s.flags & STRIKE) != 0);
            out.append(",obfuscated:").append((s.flags & OBFUSCATED) != 0);
            out.append('}');
        }
        if (first) out.append("\"\"");
        return out.append("]}").toString();
    }
}
