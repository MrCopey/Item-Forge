package dev.itemforge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Presets {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("itemforge_presets.json");
    private static Map<String, ItemSpec> saved;

    public static Map<String, ItemSpec> saved() {
        if (saved == null) {
            saved = new LinkedHashMap<>();
            try {
                if (Files.exists(FILE)) {
                    Map<String, ItemSpec> read = GSON.fromJson(Files.readString(FILE),
                            new TypeToken<LinkedHashMap<String, ItemSpec>>() {}.getType());
                    if (read != null) saved.putAll(read);
                }
            } catch (IOException | RuntimeException e) {
                System.err.println("[Item Forge] Could not read presets: " + e);
                try {
                    Files.copy(FILE, FILE.resolveSibling("itemforge_presets.broken.json"));
                } catch (IOException ignored) {
                    // a backup already exists
                }
            }
        }
        return saved;
    }

    public static void write() {
        try {
            Files.writeString(FILE, GSON.toJson(saved()));
        } catch (IOException e) {
            System.err.println("[Item Forge] Could not save presets: " + e);
        }
    }

    public static ItemSpec copy(ItemSpec spec) {
        return GSON.fromJson(GSON.toJson(spec), ItemSpec.class);
    }

    public static Map<String, ItemSpec> builtIn() {
        Map<String, ItemSpec> m = new LinkedHashMap<>();

        ItemSpec god = new ItemSpec();
        for (String e : new String[]{"sharpness", "efficiency", "fortune", "looting", "unbreaking", "mending"}) {
            god.enchants.put("minecraft:" + e, 255);
        }
        god.set("unbreakable", "true");
        god.name = gradient("Godforged", 0xFFD34D, 0xFF4D6D);
        m.put("God Tool", god);

        ItemSpec totem = new ItemSpec();
        totem.set("totem", "true");
        totem.set("totem_clear", "true");
        totem.set("max_stack", "64");
        totem.totemEffects.add(effect("regeneration", "3", "45"));
        totem.totemEffects.add(effect("absorption", "5", "20"));
        totem.totemEffects.add(effect("fire_resistance", "1", "40"));
        totem.name = gradient("Second Chance", 0x7CFFB2, 0x4DA3FF);
        m.put("Super Totem", totem);

        ItemSpec food = new ItemSpec();
        food.set("edible", "true");
        food.set("always_eat", "true");
        food.set("nutrition", "20");
        food.set("saturation", "20");
        food.set("eat_seconds", "0.5");
        food.set("glint", "true");
        food.eatEffects.add(effect("speed", "3", "60"));
        food.eatEffects.add(effect("strength", "2", "60"));
        m.put("Power Snack", food);

        ItemSpec wings = new ItemSpec();
        wings.set("glider", "true");
        wings.set("equip_slot", "chest");
        wings.set("unbreakable", "true");
        m.put("Wearable Wings", wings);

        ItemSpec rainbow = new ItemSpec();
        rainbow.name = gradient("Rainbow", 0xFF5555, 0x55AAFF);
        rainbow.set("glint", "true");
        m.put("Shiny Name", rainbow);
        return m;
    }

    private static ItemSpec.Effect effect(String id, String level, String seconds) {
        ItemSpec.Effect e = new ItemSpec.Effect();
        e.id = "minecraft:" + id;
        e.level = level;
        e.seconds = seconds;
        return e;
    }

    public static StyledLine gradient(String text, int from, int to) {
        StyledLine line = new StyledLine();
        line.setText(text);
        applyGradient(line, 0, line.chars.size() - 1, from, to);
        return line;
    }

    public static void applyGradient(StyledLine line, int first, int last, int from, int to) {
        for (int i = first; i <= last && i < line.chars.size(); i++) {
            float t = last == first ? 0 : (i - first) / (float) (last - first);
            int rgb = 0;
            for (int shift = 16; shift >= 0; shift -= 8) {
                int a = (from >> shift) & 255, b = (to >> shift) & 255;
                rgb |= Math.round(a + (b - a) * t) << shift;
            }
            line.chars.get(i).color = rgb;
        }
    }
}
