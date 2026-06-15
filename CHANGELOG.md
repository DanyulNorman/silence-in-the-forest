# Changelog

## [0.1.1] — 2026-06-14

### Added

- **Vashta Shadow mob** — a hostile entity that spawns at a player's grave when the infection countdown expires.
  - Wears the dead player's skin on the body (all skin layers: jacket, sleeves, pants).
  - Head is replaced by a custom skull texture.
  - Named "Remains of [player]" with the name tag always visible.
  - Patrols within 10 blocks of the grave block; returns to anchor if wandering too far.
  - Targets and attacks players on sight.
  - Does not burn in sunlight.
  - Persists across chunk unloads (`setPersistenceRequired`).

- **Hatched block proximity threat** — once a placed infected block hatches (visually consumed), it begins exerting the same proximity infection pressure as active Vashta trees. Players must dismantle every hatched section of their base to make it safe again. Hatched block positions are saved to world data and persist across restarts.

- **Inventory contamination** — picking up any infected wood item converts all matching vanilla wood items already in the player's inventory to their infected equivalents. Stacks are merged correctly so the hotbar does not fill with duplicate "Oak Log" entries.

- **Debug command: `/sif debug countdown <seconds>`** — sets the death countdown duration for testing without waiting the full five minutes. Also clamps any active countdowns to the new ceiling.

### Changed

- **Death sequence** — on countdown expiry, the player's inventory is cleared into a grave chest before the kill. A Vashta Shadow is spawned and anchored to the grave position before `player.kill()` is called.
- **Infected oak log block break** — breaking a log from an active Vashta tree now adds the infected log directly to the player's inventory (discarding the vanilla drop entity) so it stacks immediately with any existing infected logs.
- **Version scheme reset** — previous build used `1.0.0`; versioning restarted at `0.1.1` to reflect the mod's pre-release status.

### Fixed

- Skull head rendering: `model.head` and `model.hat` are now both suppressed in the main render pass and re-drawn by a dedicated skull layer, ensuring the outer hat UV region (eye sockets, jaw gaps) is applied correctly.
- Arm transparency: switched renderer from `ZombieModel` to `PlayerModel` so all six skin layers (including outer sleeves and pants) are rendered, covering transparent base-layer pixels in the skull skin.
- Hatched block positions now removed from world data when the player breaks them (`onRemove` added to all six hatched block classes).

---

## [1.0.0] — initial build

- Fabric 1.20.1 dev environment (Loom 1.16-SNAPSHOT, Gradle 8.8, JDK 21).
- Vashta Nerada tree infection system: forest oak trees randomly activated on chunk load; player proximity in forest biomes accumulates infection time and marks the player.
- Night multiplier: proximity accumulates twice as fast after midnight.
- Randomised proximity threshold: each fresh approach to a tree rolls a new 30–60 second window before the player is marked.
- Infection spread: small chance to activate a nearby unactivated tree when a player is marked.
- Death countdown: 5-minute timer with vignette effect that darkens and narrows vision as time runs out.
- Sprint escape: sprinting continuously for 10 seconds removes the mark.
- Infected wood blocks: `infected_oak_log`, `infected_oak_planks`, stairs, slab, fence, fence gate — all with hatched variants that appear after the hatch timer fires.
- Hatch timer: placed infected blocks convert to hatched variants after 2–5 in-game days; marks the nearest player within 16 blocks on hatch.
- Vashta grave block: placed at death position, stores player inventory in a chest-like block entity.
- Debug commands: `/sif debug mark`, `unmark`, `immune`, `activatetree`, `cleartrees`, `showtrees`, `hatchnow`, `trees`.
- Client-side vignette overlay synced from server via packet.
- Tree debug outlines: magenta bounding boxes around active trees and infected blocks (toggled with `/sif debug showtrees`).
