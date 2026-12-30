#!/usr/bin/env bash
# Prints the release description: what's new, then how to install.
set -euo pipefail
prop() { grep "^$1=" gradle.properties | cut -d= -f2- | tr -d '\r'; }
version=$(prop mod_version)

printf "## What's new in %s\n\n" "$version"
cat "release-notes/$version.md"
cat <<TEXT

## How to install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) $(prop loader_version) or newer for Minecraft $(prop minecraft_version).
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) for Minecraft $(prop minecraft_version).
3. Download \`itemforge-$version.jar\` from the Assets section below.
4. Put both jars in your \`mods\` folder. Remove any older Item Forge jar.
5. Start the Fabric profile. Press **I** for the item editor or **V** for the villager editor.

This is a client-side mod. Creating items needs creative mode or permission to use /give. Summoning villagers needs permission to use /summon.
TEXT
