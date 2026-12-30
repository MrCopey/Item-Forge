package dev.itemforge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every edit, independent of the item it is applied to. Also the preset format. */
public class ItemSpec {
    public static class Effect {
        public String id = "minecraft:regeneration";
        public String level = "1";
        public String seconds = "30";
        public boolean particles = true;
    }

    public static class Attribute {
        public String id = "minecraft:attack_damage";
        public String amount = "10";
        public String operation = "add_value";
        public String slot = "mainhand";
    }

    /** Free-form settings. A missing or empty value means "leave the item as it is". */
    public Map<String, String> values = new LinkedHashMap<>();
    public StyledLine name = new StyledLine();
    public List<StyledLine> lore = new ArrayList<>();
    public Map<String, Integer> enchants = new LinkedHashMap<>();
    public List<Attribute> attributes = new ArrayList<>();
    public List<Effect> potionEffects = new ArrayList<>();
    public List<Effect> eatEffects = new ArrayList<>();
    public List<Effect> totemEffects = new ArrayList<>();
    public Set<String> hidden = new LinkedHashSet<>();

    public String get(String key) {
        return values.getOrDefault(key, "").trim();
    }

    public boolean on(String key) {
        return "true".equals(get(key));
    }

    public void set(String key, String value) {
        if (value == null || value.isEmpty()) values.remove(key);
        else values.put(key, value);
    }

    public static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String id(String s) {
        s = s.trim();
        return quote(s.contains(":") ? s : "minecraft:" + s);
    }

    private static String num(String s, String fallback) {
        try {
            double d = Double.parseDouble(s.trim());
            if (Double.isNaN(d) || Double.isInfinite(d)) return fallback;
            return s.trim();
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int whole(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String effects(List<Effect> list) {
        List<String> out = new ArrayList<>();
        for (Effect e : list) {
            int amplifier = Math.max(0, Math.min(255, whole(e.level, 1) - 1));
            int seconds = whole(e.seconds, 30);
            int ticks = seconds < 0 ? -1 : (int) Math.min(Integer.MAX_VALUE, seconds * 20L);
            out.add("{id:" + id(e.id) + ",amplifier:" + amplifier + ",duration:" + ticks
                    + ",show_particles:" + e.particles + ",show_icon:true}");
        }
        return "[" + String.join(",", out) + "]";
    }

    private void number(List<String> c, String key, String component) {
        if (!get(key).isEmpty()) c.add(component + "=" + num(get(key), "0"));
    }

    private void flag(List<String> c, String key, String component) {
        if (on(key)) c.add(component + "={}");
    }

    private void text(List<String> c, String key, String component) {
        if (!get(key).isEmpty()) c.add(component + "=" + id(get(key)));
    }

    /** The same "item[component=value,...]" syntax that /give takes. */
    public String toItemString(String itemId) {
        List<String> c = new ArrayList<>();

        if (!name.isEmpty()) c.add((on("name_as_item_name") ? "item_name=" : "custom_name=") + name.toSnbt());
        if (!lore.isEmpty()) {
            List<String> lines = new ArrayList<>();
            for (StyledLine line : lore) lines.add(line.toSnbt());
            c.add("lore=[" + String.join(",", lines) + "]");
        }
        if (!enchants.isEmpty()) {
            List<String> e = new ArrayList<>();
            enchants.forEach((k, v) -> e.add(quote(k) + ":" + Math.max(1, Math.min(255, v))));
            String key = itemId.equals("minecraft:enchanted_book") ? "stored_enchantments" : "enchantments";
            c.add(key + "={" + String.join(",", e) + "}");
        }
        if (!attributes.isEmpty()) {
            List<String> a = new ArrayList<>();
            int i = 0;
            for (Attribute m : attributes) {
                a.add("{type:" + id(m.id) + ",amount:" + num(m.amount, "0") + "d,operation:" + quote(m.operation)
                        + ",slot:" + quote(m.slot) + ",id:\"itemforge:modifier_" + (i++) + "\"}");
            }
            c.add("attribute_modifiers=[" + String.join(",", a) + "]");
        }

        // General
        flag(c, "unbreakable", "unbreakable");
        if (!get("glint").isEmpty()) c.add("enchantment_glint_override=" + get("glint"));
        if (!get("rarity").isEmpty()) c.add("rarity=" + quote(get("rarity")));
        number(c, "max_stack", "max_stack_size");
        // Durability settings are hidden in the editor while unbreakable, so they are not applied either.
        if (!on("unbreakable")) {
            number(c, "max_damage", "max_damage");
            if (!get("max_damage").isEmpty() && get("max_stack").isEmpty()) c.add("max_stack_size=1");
            number(c, "damage", "damage");
        }
        number(c, "repair_cost", "repair_cost");
        text(c, "item_model", "item_model");
        if (!get("model_data").isEmpty()) c.add("custom_model_data={floats:[" + num(get("model_data"), "0") + "f]}");

        // Tool and combat
        if (!get("mine_speed").isEmpty()) {
            String speed = num(get("mine_speed"), "1") + "f";
            List<String> rules = new ArrayList<>();
            for (String tag : new String[]{"pickaxe", "axe", "shovel", "hoe"}) {
                rules.add("{blocks:\"#minecraft:mineable/" + tag + "\",speed:" + speed + ",correct_for_drops:true}");
            }
            c.add("tool={default_mining_speed:" + speed + ",damage_per_block:1,rules:[" + String.join(",", rules) + "]}");
        }
        if (!get("disable_shield").isEmpty()) {
            c.add("weapon={item_damage_per_attack:1,disable_blocking_for_seconds:" + num(get("disable_shield"), "0") + "f}");
        }
        if (!get("enchantable").isEmpty()) c.add("enchantable={value:" + Math.max(1, whole(get("enchantable"), 1)) + "}");
        if (!get("can_break").isEmpty()) c.add("can_break={blocks:" + quote(get("can_break")) + "}");
        if (!get("can_place").isEmpty()) c.add("can_place_on={blocks:" + quote(get("can_place")) + "}");

        // Wearing
        if (!get("equip_slot").isEmpty()) c.add("equippable={slot:" + quote(get("equip_slot")) + "}");
        flag(c, "glider", "glider");
        if (on("fireproof")) c.add("damage_resistant={types:\"#minecraft:is_fire\"}");
        if (!get("trim_material").isEmpty() && !get("trim_pattern").isEmpty()) {
            c.add("trim={material:" + id(get("trim_material")) + ",pattern:" + id(get("trim_pattern")) + "}");
        }
        number(c, "dye", "dyed_color");

        // Food
        if (on("edible") || !eatEffects.isEmpty()) {
            c.add("food={nutrition:" + Math.max(0, whole(get("nutrition"), 4)) + ",saturation:"
                    + num(get("saturation"), "2") + "f,can_always_eat:" + on("always_eat") + "}");
            String consume = "consumable={consume_seconds:" + num(get("eat_seconds"), "1.6") + "f";
            if (!eatEffects.isEmpty()) {
                consume += ",on_consume_effects:[{type:\"minecraft:apply_effects\",effects:" + effects(eatEffects) + "}]";
            }
            c.add(consume + "}");
        }
        if (!get("cooldown").isEmpty()) c.add("use_cooldown={seconds:" + num(get("cooldown"), "1") + "f}");

        // Totem
        if (on("totem")) {
            List<String> death = new ArrayList<>();
            if (on("totem_clear")) death.add("{type:\"minecraft:clear_all_effects\"}");
            if (!totemEffects.isEmpty()) {
                death.add("{type:\"minecraft:apply_effects\",effects:" + effects(totemEffects) + "}");
            }
            c.add("death_protection={death_effects:[" + String.join(",", death) + "]}");
        }

        // Potion
        List<String> potion = new ArrayList<>();
        if (!get("potion").isEmpty()) potion.add("potion:" + id(get("potion")));
        if (!get("potion_color").isEmpty()) potion.add("custom_color:" + num(get("potion_color"), "0"));
        if (!potionEffects.isEmpty()) potion.add("custom_effects:" + effects(potionEffects));
        if (!potion.isEmpty()) c.add("potion_contents={" + String.join(",", potion) + "}");

        // Special items
        if (!get("skull_owner").isEmpty()) c.add("profile={name:" + quote(get("skull_owner")) + "}");
        if (!get("shield_color").isEmpty()) c.add("base_color=" + quote(get("shield_color")));
        if (!get("rocket_flight").isEmpty() || !get("rocket_shape").isEmpty()) {
            String fw = "fireworks={flight_duration:" + Math.max(0, Math.min(255, whole(get("rocket_flight"), 1)));
            if (!get("rocket_shape").isEmpty()) {
                fw += ",explosions:[{shape:" + quote(get("rocket_shape")) + ",colors:[" + num(get("rocket_color"), "16711680")
                        + "],has_trail:" + on("rocket_trail") + ",has_twinkle:" + on("rocket_twinkle") + "}]";
            }
            c.add(fw + "}");
        }
        text(c, "note_sound", "note_block_sound");
        if (!get("fuel_item").isEmpty()) {
            int amount = Math.max(1, Math.min(99, whole(get("fuel_count"), 64)));
            c.add("container=[{slot:1,item:{id:" + id(get("fuel_item")) + ",count:" + amount + "}}]");
        }

        // Tooltip
        if (on("hide_tooltip") || !hidden.isEmpty()) {
            List<String> h = new ArrayList<>();
            for (String s : hidden) h.add(id(s));
            c.add("tooltip_display={hide_tooltip:" + on("hide_tooltip") + ",hidden_components:[" + String.join(",", h) + "]}");
        }

        if (!get("raw").isEmpty()) c.add(get("raw"));

        return c.isEmpty() ? itemId : itemId + "[" + String.join(",", c) + "]";
    }
}
