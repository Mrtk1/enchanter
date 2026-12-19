# Enchanter (Minecraft 26.3)

A fully **client-side** enchantment command mod for **Fabric (Loader 0.20.1)** on **Minecraft 26.3** (also tested on **26.4**).

Nothing needs to be installed on the server — the command is registered on the client. It works in both **singleplayer** and **multiplayer** (you still need to be in **Creative mode**). Enchantments are synced to the server, so damage, tooltips, and anvil behavior work normally.

Full documentation: **[Enchanter wiki](https://mrtk1.github.io/enchanter/enchanter.html)**

## Commands

| Command | Description |
|---|---|
| `/enchanter all-possible max` | All enchantments valid for the held item, each at its own maximum level. Excludes `binding_curse` and `vanishing_curse`. |
| `/enchanter all-possible 255` | Same, but every enchantment at level 255. |
| `/enchanter all max` | Every enchantment in the game at its maximum level. Excludes only `binding_curse`. |
| `/enchanter all 255` | Same, but every enchantment at level 255. |
| `/enchanter one <enchantment> max` | Adds a single enchantment at its maximum level. |
| `/enchanter one <enchantment> 255` | Adds a single enchantment at level 255. |
| `/enchanter remove <enchantment>` | Removes an enchantment from the held item. |

- Tab completion is available for enchantment names (`sharpness` or `minecraft:sharpness`).
- `max` can be replaced with any level from 1 to 255.
- `all` / `all-possible` do not add `blast_protection` on armor.
- `all-possible` only adds enchantments valid for the item (e.g. only sword enchantments on a sword); `all` adds everything.

## Installation

1. Install [Fabric Loader 0.20.1](https://fabricmc.net/use/installer/) for Minecraft 26.3.
2. Place [Fabric API `0.165.0+26.3`](https://modrinth.com/mod/fabric-api) in `.minecraft/mods`.
3. Place `enchanter-1.0.0.jar` in `.minecraft/mods`.

> This jar is for **26.3 and newer (tested on 26.4)**. For Minecraft 1.20.1, build and use the jar from the `1.20.1` project instead. Do not put both Enchanter jars in the same `mods` folder.

## Building

```powershell
./gradlew.bat build
```

Output: `build/libs/enchanter-1.0.0.jar`

Requirements: **Java 25+** as the Gradle JVM, and internet access (Minecraft and dependencies download on the first build).

## How it works

The mod registers its command with the client-side command API (Fabric Command API v2) and, in Creative mode, updates the held item's `minecraft:enchantments` data component using the same `ServerboundSetCreativeModeSlotPacket` path vanilla uses. The change is therefore valid server-side as well.

## License

MIT — see [LICENSE](LICENSE). Copyright (c) 2026 Mrtk1.
