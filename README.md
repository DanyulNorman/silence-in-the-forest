# Silence in the Forest

> *They are everywhere. If you see two shadows — run.*

## About

Silence in the Forest is a **mob and atmosphere addition** for Fabric 1.20.1. It introduces a single, self-contained threat inspired by the Vashta Nerada: microscopic predators that live in the shadows of deep forests.

**This mod does not overhaul progression, change world generation, or add new dimensions.** It adds one hostile entity, a handful of infected wood block variants, and a set of escalating visual effects tied to infection. That focused scope makes it a clean drop-in alongside other horror or survival packs — it layers on top without competing with them.

**Vanilla compatible.** No shaders required. The second-shadow effect renders as a flat blob under vanilla lighting and automatically upgrades to a real depth-casting shadow when [Iris Shaders](https://irisshaders.dev/) is installed and a shaderpack is active, with no extra configuration.

## How It Works

Spending time near active Vashta trees in forest biomes starts an invisible countdown. Once marked:

- A darkening vignette closes in from the edges of the screen, narrowing your vision as time runs out.
- A second shadow appears at your feet — slightly offset, slightly wrong — that follows a half-second behind your every move.
- Sprint continuously for 10 seconds to escape the mark before the countdown expires.

When the countdown reaches zero, your inventory is stripped and carried by a **Vashta Shadow** — a hostile mob wearing your exact skin and tattered cloth — that spawns at your death location and patrols the area. A grave marker is placed and your coordinates are sent to chat. You must find and kill it to recover your gear.

## Requirements

- Minecraft 1.20.1
- [Fabric Loader](https://fabricmc.net/) 0.19.3+
- [Fabric API](https://modrinth.com/mod/fabric-api) 0.92.9+1.20.1
- Java 17+
- Iris Shaders *(optional — enhances the second shadow effect only)*

## Roadmap

Possible future updates, roughly in priority order:

- **Slim arm skin support** — the Vashta Shadow currently assumes the classic (Steve) skin model; Alex/slim-arm skins have different UV coordinates and are not yet handled correctly.
- **Ambient sound design** — directional audio cues near active trees and while marked (rustling, distant static, the sound of something just out of sight).
- **Config file** — expose countdown duration, patrol radius, sprint escape time, and second shadow offset as user-tunable values rather than hardcoded constants.
- **Multiplayer polish** — the shadow and infection system function in multiplayer but have not been formally tested for edge cases (simultaneous deaths, cross-player shadow targeting).
- **Biome weighting** — limit or increase infection pressure by biome type; dark forests could be far more dangerous than sparse plains.
- **Lore item** — a findable in-world journal hinting at the nature of the threat, usable as a discovery hook in adventure maps.

## License

GPL-3.0-or-later
