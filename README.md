# Item Forge (Fabric 1.21.11, client side)

A client-side Fabric mod for Minecraft 1.21.11 with a visual item editor: custom enchantments, coloured names and lore, attributes, effects and presets.

Press **I** in game (rebind in Controls), pick an item, edit it.

Press **V** to open the villager editor and build a custom villager with its own trades.

## Build
Needs JDK 21. Open this folder in IntelliJ, let Gradle sync, then run the `runClient` task,
or `./gradlew build` and put `build/libs/itemforge-<version>.jar` in your mods folder with Fabric API.

## Getting the item
* **Give (creative)**: you must be in creative mode.
* **Run /give**: you need permission to use /give.
* **Copy /give**: long commands do not fit in chat; paste them into a command block.

A client mod cannot create real items on a server that does not allow one of the above.

## Limits
* Enchantment levels are 1-255; the game rejects anything higher.
* 1.21.11 has no component that makes an item burn as fuel. The Furnace option pre-loads fuel into a furnace item.

## Controls
* `*` on a name or lore line opens the letter colour editor.
* Left click a letter, right click another to select a range.
* Ctrl+A clears a text box, Ctrl+V pastes.
