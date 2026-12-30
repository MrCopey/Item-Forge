package dev.itemforge;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.argument.ItemStringReader;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryWrapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** A custom villager: its job, its biome and its trades. */
public class VillagerDesign {
    /** Command blocks take at most this many characters. */
    public static final int MAX_COMMAND = 32500;

    public static final String[] JOBS = {"armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman",
            "fletcher", "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith", "nitwit"};
    public static final String[] BIOMES = {"plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga"};

    /** One item slot of a trade. */
    public static class Slot {
        public String itemId = "";
        public int count = 1;
        public ItemSpec spec = new ItemSpec();
        /** Built from the fields above by {@link #rebuild}. */
        public ItemStack stack = ItemStack.EMPTY;

        public boolean isEmpty() {
            return stack.isEmpty();
        }

        public void clear() {
            itemId = "";
            count = 1;
            spec = new ItemSpec();
            stack = ItemStack.EMPTY;
        }

        public Slot copy() {
            Slot s = new Slot();
            s.itemId = itemId;
            s.count = count;
            s.spec = Presets.copy(spec);
            s.stack = stack.copy();
            return s;
        }

        /** Returns false if the game rejects the item. */
        public boolean rebuild(RegistryWrapper.WrapperLookup registries) {
            stack = ItemStack.EMPTY;
            if (itemId.isEmpty()) return true;
            try {
                var read = new ItemStringReader(registries).consume(new StringReader(spec.toItemString(itemId)));
                ItemStack built = new ItemStack(read.item(), 1, read.components());
                count = Math.max(1, Math.min(count, built.getMaxCount()));
                built.setCount(count);
                stack = built;
                return true;
            } catch (CommandSyntaxException | RuntimeException e) {
                return false;
            }
        }
    }

    public static class Trade {
        public Slot first = new Slot();
        public Slot second = new Slot();
        public Slot result = new Slot();
        /** How many times it can be bought before selling out; 0 means never sells out. */
        public int stock = 0;

        public boolean complete() {
            return (!first.isEmpty() || !second.isEmpty()) && !result.isEmpty();
        }

        public Trade copy() {
            Trade t = new Trade();
            t.first = first.copy();
            t.second = second.copy();
            t.result = result.copy();
            t.stock = stock;
            return t;
        }
    }

    public String job = "librarian";
    public String biome = "plains";
    public final List<Trade> trades = new ArrayList<>();
    public String name = "";
    /** Seconds between restocks; 0 means the timer is off. */
    public int restockSeconds = 0;
    public boolean staysStill = false;
    public boolean invincible = false;
    /** Lets the restock command find villagers summoned from this design. */
    private final String tag = "itemforge_" + Integer.toHexString(ThreadLocalRandom.current().nextInt(0x100000, 0x1000000));

    public boolean needsRestock() {
        return trades.stream().anyMatch(t -> t.stock > 0);
    }

    /** For a repeating, always active command block: refills every trade once per period. */
    public String restockCommand() {
        return "/execute if predicate {condition:\"minecraft:time_check\",period:" + restockSeconds * 20L
                + ",value:0} as @e[type=minecraft:villager,tag=" + tag
                + "] run data modify entity @s Offers.Recipes[].uses set value 0";
    }

    private static String item(Slot slot, RegistryWrapper.WrapperLookup registries) {
        NbtElement nbt = ItemStack.CODEC.encodeStart(registries.getOps(NbtOps.INSTANCE), slot.stack).getOrThrow();
        if (nbt instanceof NbtCompound compound) {
            // Costs can only require components, not their removal.
            compound.getCompound("components").ifPresent(components -> {
                for (String key : List.copyOf(components.getKeys())) {
                    if (key.startsWith("!")) components.remove(key);
                }
            });
        }
        return nbt.toString();
    }

    /** The /summon command, spawning at the given position. */
    public String command(String position, RegistryWrapper.WrapperLookup registries) {
        List<String> recipes = new ArrayList<>();
        for (Trade t : trades) {
            Slot buy = t.first.isEmpty() ? t.second : t.first;
            String recipe = "buy:" + item(buy, registries);
            if (!t.first.isEmpty() && !t.second.isEmpty()) recipe += ",buyB:" + item(t.second, registries);
            recipe += ",sell:" + item(t.result, registries);
            recipes.add("{" + recipe + ",maxUses:" + (t.stock > 0 ? t.stock : 999999) + ",rewardExp:0b}");
        }
        // Level 5 stops the game replacing the job or adding trades of its own.
        return "/summon minecraft:villager " + position
                + " {VillagerData:{profession:\"minecraft:" + job + "\",type:\"minecraft:" + biome + "\",level:5}"
                + ",PersistenceRequired:1b,Tags:[\"" + tag + "\"]" + extras()
                + ",Offers:{Recipes:[" + String.join(",", recipes) + "]}}";
    }

    private String extras() {
        String out = "";
        if (!name.isBlank()) out += ",CustomName:" + ItemSpec.quote(name.trim()) + ",CustomNameVisible:1b";
        if (staysStill) out += ",NoAI:1b";
        if (invincible) out += ",Invulnerable:1b";
        return out;
    }

    /** Stacks depend on the current world's registries, so rebuild them when the screen opens. */
    public void rebuild(RegistryWrapper.WrapperLookup registries) {
        for (Trade t : trades) {
            t.first.rebuild(registries);
            t.second.rebuild(registries);
            t.result.rebuild(registries);
        }
        trades.removeIf(t -> !t.complete());
    }
}
