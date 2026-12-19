# Enchanter & Simple Components

Fabric mods for **Minecraft 1.20.1** and **Minecraft 26.3**, with English documentation hosted on GitHub Pages:
**https://mrtk1.github.io/enchanter/**

- **[Enchanter](docs/enchanter.html)** — client-side `/enchanter` commands to apply every enchantment at max level or 255, add a single enchantment, or remove one. No server installation required; works in singleplayer and multiplayer (Creative mode only).
- **[Simple Components](docs/simple-components.html)** — backports Minecraft 26.3's simplified item component syntax to `/give` on 1.20.1 (for example `/give @s totem_of_undying[max_stack_size=99, enchantments={unbreaking=3}]`). Multiplayer needs it on both client and server.

## Project layout

| Folder | Minecraft | Fabric Loader | Fabric API | Java | Output jar |
|---|---|---|---|---|---|
| `26.3/` | 26.3 (also 26.4) | 0.20.1 | `0.165.0+26.3` | 25+ | `26.3/build/libs/enchanter-1.0.0.jar` |
| `1.20.1/` | 1.20.1 | 0.16.14 | `0.92.13+1.20.1` | 17+ | `1.20.1/build/libs/enchanter-1.0.0.jar` |
| `components-1.20.1/` | 1.20.1 | 0.16.14 | `0.92.13+1.20.1` | 17+ | `components-1.20.1/build/libs/simplecomponents-1.0.0.jar` |

> Both Enchanter jars are named `enchanter-1.0.0.jar` and share the mod id `enchanter`. Only install the jar built for your Minecraft version, and do not put both Enchanter jars in the same `mods` folder. Use separate game directories or profiles if you play both versions.

> Simple Components uses the mod id `simplecomponents`, so it can share a 1.20.1 `mods` folder with the 1.20.1 Enchanter jar.

## Enchanter commands

| Command | Description |
|---|---|
| `/enchanter all-possible max` | Every enchantment valid for the held item, each at its maximum level. Excludes `binding_curse` and `vanishing_curse`. |
| `/enchanter all-possible 255` | Same, but every enchantment at level 255. |
| `/enchanter all max` | Every enchantment in the game at its maximum level. Excludes only `binding_curse`. |
| `/enchanter all 255` | Same, but every enchantment at level 255. |
| `/enchanter one <enchantment> max` | A single enchantment at its maximum level. |
| `/enchanter one <enchantment> 255` | A single enchantment at level 255. |
| `/enchanter remove <enchantment>` | Removes an enchantment from the held item. |

- `max` can be replaced with any level from 1 to 255.
- Tab completion is available for enchantment names (`sharpness` or `minecraft:sharpness`).
- `blast_protection` is not added by `all` / `all-possible` on armor.
- `all-possible` only adds enchantments valid for the item; `all` adds everything.

## Installation

- **Enchanter (26.3):** Fabric Loader 0.20.1 + Fabric API `0.165.0+26.3` + `26.3/build/libs/enchanter-1.0.0.jar`
- **Enchanter (1.20.1):** Fabric Loader 0.16.14 + Fabric API `0.92.13+1.20.1` + `1.20.1/build/libs/enchanter-1.0.0.jar`
- **Simple Components (1.20.1):** Fabric Loader 0.16.14 + Fabric API `0.92.13+1.20.1` + `components-1.20.1/build/libs/simplecomponents-1.0.0.jar` (client + server in multiplayer)

## Building

Inside each project folder:

```powershell
./gradlew.bat build
```

See `26.3/README.md`, `1.20.1/README.md`, and `components-1.20.1/README.md` for project details, and the [wiki](docs/index.html) for full command and component documentation.

## Wiki

The static wiki lives in `docs/` and is served with GitHub Pages from the `main` branch, `/docs` folder:

- `docs/index.html` — home and version matrix
- `docs/enchanter.html` — Enchanter commands, installation, and FAQ
- `docs/simple-components.html` — Simple Components syntax, components, examples, and limitations

## License

MIT — see [LICENSE](LICENSE). Copyright (c) 2026 Mrtk1.
