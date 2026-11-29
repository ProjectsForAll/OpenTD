> **Note:** This file was written specifically for Claude (Claude Code), so
> some wording may not fit other agents exactly — e.g. Claude-specific tool
> names, skills, or features. Interpret those in terms of your own equivalents.
>
> The master copy of the global rules these instructions build on lives at
> `{USER HOME}/.claude/CLAUDE.md` (e.g. `C:\Users\<user>\.claude\CLAUDE.md`).
> Read it as well; rules there apply unless this file overrides them.

# OpenTD

A tower defense plugin for **Paper 26.3** built on BukkitOfUtils (BOU). It plays like Bloons
TD but is its own game. `PROJECT-PLAN.md` is the user's original design. The plugin follows
it, with the additions listed under "Beyond the plan" below. Maps, the void world, edit
sessions and stashes copy DungeonQuest (`C:\Development\Java\Plugins\DungeonQuest`; read its
`AGENTS.md`), which copies OpenDuels.

## Build

```powershell
.\gradlew.bat build          # build/libs/OpenTD-<version>.jar
```

- Compiled for **Java 25** (`options.release = 25`) on a JDK 25 toolchain. This differs from
  DungeonQuest's `--release 11`: WorldEdit 7.4's API types (`BlockVector3` and the rest) are
  records, which javac cannot resolve below release 16, and Paper 26.x needs Java 25 anyway.
  The code is still written in Java 11 style (Lombok `@Value @Accessors(fluent = true)` where
  a record would go); keep it that way for consistency with the other DrakGG plugins.
- Gradle 9.6.1; its daemon runs on Java 25 (`gradle/gradle-daemon-jvm.properties`).
- `compileOnly` dependencies:
  - paper-api `26.3.build.175-stable`. Check another line with `.\gradlew.bat compileJava '-PpaperApi=<version>'`.
  - BOU `gg.drak:BukkitOfUtils:1.19.6`. Never shade it.
  - WorldEdit `worldedit-core` + `worldedit-bukkit` 7.4.6 (EngineHub repo). Only the plain
    WorldEdit API is used, never FAWE-only calls, so WorldEdit or FastAsyncWorldEdit can be
    installed.
  - On a NeoForge + Paper hybrid (NeoFastPaper at `C:\Development\Java\ServerSoftware\NeoFastPaper`,
    Youer), the **WorldEdit NeoForge mod** works too. It has no `BukkitAdapter`, so every
    Bukkit world goes through `map/WorldEditBridge.adapt`. The bridge uses `BukkitAdapter` when
    the plugin is there. Otherwise it passes `CraftWorld.getHandle()` (the `ServerLevel`) to
    `NeoForgeAdapter.get().fromNativeWorld`, by reflection. `WorldEditBridge.source()` detects
    the mod through `net.neoforged.fml.ModList` (mod id `worldedit`). Never import
    `com.sk89q.worldedit.bukkit.*` outside the bridge. Plugin classloaders on NeoFastPaper have
    the game-layer loader as parent, so the mod's `com.sk89q.worldedit.*` classes resolve.
    The mod path is **untested** on a running server. The `HybridModding` skill covers hybrids
    in general; update it with anything learned here.

  Nothing is shaded.
- There are no tests. **Status (2026-11-28):** smoke-tested on Paper 26.3-262 with BOU 1.19.6,
  first with FAWE 2.16.3 and then with WorldEdit 7.4.6. It enables, writes its default files,
  creates the world, and the console admin commands work. The in-game flows have **not** been
  tested with a client: editing, saving and pasting maps, playing games, the guardian beams,
  and the menus.
- **WorldEdit runs on the main thread.** `Schematics` copies and pastes blocks on the main
  thread and reads and writes schematic files on its worker. It clears 4 chunk columns per
  tick so ending a game never freezes the server. Never call the WorldEdit API off the main
  thread: plain WorldEdit is not thread-safe, unlike FAWE.

## Layout (`src/main/java/gg/drak/opentd`)

| Package | Contents |
|---|---|
| `OpenTD` | `BetterPlugin` main; builds every service in `onBaseEnabled()`; holds `ENEMY_KEY`/`PART_KEY`; is a world generator (`VoidGenerator`) |
| `config/` | BOU `SimpleConfiguration`: `MainConfig` (`config.yml`), `Messages` (`messages.yml`, MiniMessage) |
| `world/` | `VoidGenerator`, `TDWorld` (the OpenTD world: wiped on start, frozen at night, X-stretch allocator) |
| `map/` | `TDMap` (a map: settings, spawn, paths, placement spots), `MapPath`, `MapRegistry` (`maps/<id>/`), `Offset`, `Schematics` (WorldEdit save/paste/clear: world work on the main thread, file IO on its own thread), `WorldEditBridge` (Bukkit world → WorldEdit world, plugin or NeoForge mod) |
| `edit/` | `EditInstance` + `EditService` (edit sessions), `EditTools`, `EditListener`, `EditMenu`, `PathsMenu` |
| `arena/` | `ArenaInstance` + `ArenaService` (games: waves, movement, towers, money, lives), `GameType` (`NORMAL`/`INFINITE`), `Enemy`, `PlacedTower`, `ArenaItems` (hotbar), `ArenaListener` (arena rules and clicks), `TowerShopMenu`, `TowerMenu`, `TowerInfo` |
| `tower/` | `TowerType` (one `towers/<id>.yml`), `TowerRegistry`, `HitType`, `EffectType`, `TargetPriority` |
| `enemy/` | `EnemyType`/`EnemyRegistry` (`enemies.yml`), `Wave`, `WaveSet`, `WaveRegistry` (`waves.yml`) |
| `party/` | `Party` (leader, members, open invites), `PartyService` (invites, leaving, leader hand-off, party chat; in memory only) |
| `instance/` | `Instance` base, `InstanceListener` (stay inside, quit/join, respawn), `Passage` |
| `profile/` | `StashService` (`stashes/<uuid>.yml`), `MainSpawn` |
| `gui/` | `Menu`/`Buttons`, copied from DungeonQuest (BOU `ScreenInstance` + `GuiLayout` shell) |
| `commands/` | `BaseCommand` (BOU `SimplifiedCommand`), `OpenTDCommand`, `PosCommand` |
| `util/` | `Text` (MiniMessage), `Tasks` (BOU `TaskManager`), `Locations`, `Cuboid`, `Items` |

## Commands

| Command | Permission | Purpose |
|---|---|---|
| `/td (list\|play <map> (type)\|join <player>\|leave\|start\|spawn\|help)` (aliases `/opentd`, `/otd`) | `opentd.play` | Play. `type` is `normal` (default) or `infinite`; `start` sends the next wave; `spawn` leaves any instance for the main spawn |
| `/td party (info\|create\|invite <player>\|accept (<player>)\|deny (<player>)\|leave\|kick <player>\|promote <player>\|disband\|chat <message>\|help)` | `opentd.play` | Parties. `invite` makes a party if needed; the leader's `/td play` brings every free member |
| `/td admin create <map>` | `opentd.admin.edit` | Make a map; a player is put straight into a blank edit instance |
| `/td admin edit <map>`, `save`, `exit`, `discard` | `opentd.admin.edit` | Edit sessions (`edit` creates the map if missing) |
| `/td admin name <text>`, `description <text>` | `opentd.admin.edit` | Set the edited map's name/description (MiniMessage; saved with the session) |
| `/td admin path (<id>\|delete <id>)`, `placement` | `opentd.admin.edit` | Choose/create the current path, delete one; get a "Place Placement Block" |
| `/tdpos1`, `/tdpos2` | `opentd.admin.edit` | Bounds selection corners where the editor stands |
| `/td admin enable\|disable\|delete <map>`, `set <map> <setting> <value>` | `opentd.admin.manage` | Settings: `name`, `description`, `time`, `lives`, `money`, `waves`, `max-players` |
| `/td admin help\|info <map>\|list\|towers\|enemies\|waves\|games` | `opentd.admin.info` | Listings |
| `/td admin end <player>` | `opentd.admin.end` | Stop a player's game |
| `/td admin set-main-spawn`, `reload` | `opentd.admin.set-main-spawn`, `opentd.admin.reload` | |

A new admin subcommand needs these four things:
- an entry in `OpenTDCommand.ADMIN_SUBCOMMANDS`;
- a case in `group()`;
- a case in `admin()`;
- a line in `help.admin`.

Its group's node must also exist in `plugin.yml`.

## Conventions

- Every command must be declared in `plugin.yml`, because BOU binds it by name when the command
  object is constructed. Construct each command once, in `OpenTD.onBaseEnabled()`.
- `SimpleConfiguration.init()` runs from the superclass constructor, before subclass fields
  exist. Config classes therefore keep no instance fields, and message defaults are a static map.
- Read whole numbers with `int` defaults. A `Long` default comes back as an `Integer` from
  YAML and fails its cast. Decimals go through `MainConfig.decimal`.
- Player-facing text is MiniMessage with `{name}` placeholders. `Text.apply` escapes values;
  pass `Text.raw(...)` for values that are themselves MiniMessage, such as map names, enemy
  names and tower names.
- Menus close through `Menu.closeThen(...)`, never `closeInventory()` inside a click.
- **The OpenTD world** (`world.name`, default `opentd_world`):
  - It is never saved, and its chunks are wiped on every start.
  - Its time is frozen at `world.time` (18000, night), so enemies never burn.
  - Each player sees their map's `settings.time` through `setPlayerTime(time, false)`, which is reset on leaving.
  - Its difficulty is always normal, because peaceful removes hostile enemies.
  - Gamerules come from `world.gamerules.<id>`.
- **Instances** sit side by side along X at `z = 0`, sharing `TDWorld.allocate` and
  `world.max-instances`. A stretch is released only in the completion callback of the
  `Schematics` clear. A game clears its map's x/z footprint from the paste height to the world top, which
  also covers the tower blocks. An edit session clears only the chunks loaded during it,
  as in DungeonQuest.
- **Maps** are saved with their air, using the bounds' lowest corner as the clipboard origin, and
  pasted with that corner at the instance origin. Every spawn, path point, entrance, exit and
  placement spot is an `Offset` from that corner.
  - Path points, entrances and exits sit on top of the clicked block (`+0.5, +1, +0.5`).
  - Placement spots are the block the editor placed into, which is tower height 0.
  - A save accepts offsets up to two blocks above the bounds.
- **Games** copy the map with `TDMap.snapshot()` when they start, so saves and reloads never
  change a running game. Money and lives are shared by every player in the game.
  - A wave set in `waves.yml` can itself be `endless: true`: after its last wave, that wave
    repeats with `endless-health-step` (default 0.15, so +15%) more enemy health per repeat,
    and the game only ends when the lives run out. The bundled `endless` set is one.
  - Each game has a `GameType`. `NORMAL` plays the map's wave set as written, endless or not.
    `INFINITE` always plays it endless, through `WaveSet.asEndless()`.
- **Enemies do not pathfind.** Each one has its own health (vanilla damage is cancelled), and
  is `setAI(false)` with no gravity, non-collidable and non-persistent. It is teleported
  along its route every tick: a random entrance of its path, the path's points, then the exit
  nearest the last point. AIR enemies fly `fly-height` above the route.
  - Wave groups without a `path` take the map's complete paths in turn.
  - Children (`children:`) spawn where the parent died, partway along the same route.
  - Spawned enemies go to `ArenaInstance.incoming` and join `enemies` at a safe point in the
    tick. Never add to `enemies` directly: spawning can happen while it is being iterated.
- **Placement blocks are virtual.** The editor places a `SPAWNER` item tagged `placement`
  ("Place Placement Block"). The place event is cancelled and the spot is recorded.
  - In the editor, a spot shows as a glowing glass pad (`BlockDisplay`).
  - In a game, each spot gets a pad plus an `Interaction` hitbox. Right clicking the hitbox
    opens the shop, or the tower menu once something is built. The hitbox grows to the
    tower's height.
  - `PlayerInteractEntityEvent` is filtered to `HAND` and debounced.
- **Towers** are real blocks, placed with physics off.
  - The blocks they replace are remembered and put back when the tower is sold or upgraded.
  - A head or skull shooter is not a block but an `ItemDisplay` at the shooter's centre (its
    block is left as air). Each shot turns it, yaw and pitch, straight at the target through
    `setRotation`, interpolated by `setTeleportDuration`. The skull model is lifted 0.25 in
    the display's transformation so it turns around its own centre.
    `effects.head-yaw-offset` (degrees, default 0) corrects the facing if a head looks away.
    Any other shooter material stays a plain, unturned block.
  - The shot beam is an invisible, AI-less, invulnerable `Guardian`. Its eye sits at the head's
    centre, it is pointed at the target with `setTarget` + `setLaser(true)`, and it is cleared
    after `effects.beam-ticks`. With `effects.guardian-beam: false`, a particle line is
    drawn instead.
  - Guardians are tagged `PART_KEY` and mapped in `spotOf`, so clicks on them also open the
    tower's menu.
- **Arena rules** (`ArenaListener`), for players in a game:
  - no block place or break;
  - no hunger, damage, potion effects (ADDED/CHANGED) or fire;
  - no trampling: PHYSICAL interact is cancelled, and `EntityInteractEvent` and
    `EntityChangeBlockEvent` are cancelled in the world;
  - no using map blocks (doors, chests);
  - no dropping or moving hotbar items.

  Enemies and game parts take no damage, never burn and never target anyone.
- **Stashes**: games and edit sessions both take a full stash. Stashes are written before the
  player is touched, never overwritten, and deleted only after a restore. A player who joins
  with a stash gets it back. `EditTools.strip` removes editor tools and arena hotbar items,
  because both carry `EditTools.TOOL_KEY`.
- **Parties** (`PartyService`) are kept in memory only and end when the server stops.
  - A player is in at most one party. It holds `parties.max-size` players (default 4), the
    leader included. Invites last `parties.invite-seconds` (default 60).
  - Only the leader may `/td play`. Members already playing or editing stay behind; the rest
    must fit the map's `max-players`, or the game does not start.
  - Quitting the server leaves the party. A leader who leaves passes the party to the
    longest-standing member, and a party down to one member ends.
  - Party membership does not tie anyone to a game: leaving the game keeps the party, and
    leaving the party keeps the game.
- Players and editors cannot teleport out of their instance except through OpenTD:
  `Passage.allow`/`done` wraps every teleport the plugin makes.
- The default towers, `enemies.yml` and `waves.yml` are written from the jar only when absent.
  The `towers/` folder is filled only when the folder itself does not exist, so towers a
  server deleted stay deleted. When adding a bundled tower, add its id to
  `TowerRegistry.DEFAULTS`.
- The bundled map `taco` (`src/main/resources/maps/taco/`: `config.yml` + `map.schem`) is
  written the same way: only when the `maps/` folder does not exist. When adding a bundled
  map, add its id to `MapRegistry.DEFAULTS`.

## Tower config: how the plan's keys are read

The plan's example keys are kept as they are: `structure.<n>`, `damage.hit-type`,
`damage.effect-type`, `damage.pulse.enabled`, `damage.pulse.timing.rate`/`total`,
`damage.amount`, `damage.buff.enabled`/`type`/`modifier`/`percent`. Their interpretation:

- `structure`: one block per height above the placement spot, with `0` at the bottom. A
  `TOWER_SHOOTER` entry is the head, `shooter.material`, which is a player head by default.
  Unknown materials become stone.
- `hit-type`: `PURE_DAMAGE` hits the target only. `SPLASH` hits every matching enemy within
  `splash-radius` of the target.
- `effect-type`: which enemies it targets and splashes. `ALL`, `GROUND` and `AIR` use the
  enemy's `movement`. `BOSS` and `NON_BOSS` use the `BOSS` modifier.
- `pulse`: the hit becomes damage over time. `amount` lands at once and then every `rate` ms,
  until `total` ms have passed.
- `buff`: when enabled, damage is multiplied by `percent` against enemies whose `type` equals
  `buff.type` **and** whose `modifiers` contain `buff.modifier`. `ANY` (or blank) matches
  everything.

## Beyond the plan

The plan didn't ask for any of these:
- a player spawn point per map;
- tower `name`, `description`, `icon`, `cost`, `buyable`, `shooter.*`, `targeting.*`
  (range, cooldown, FIRST/LAST/STRONG/WEAK/CLOSE), `splash-radius`, `slow`, and an
  `upgrade` chain;
- the enemy roster and waves DSL;
- shared money and lives, the auto-start toggle, `/td join`, selling at `games.sell-percent`;
- the infinite game type (`/td play <map> infinite`);
- parties (`/td party`);
- map settings: lives, starting money, wave set, max players.

## Data

- `config.yml`, `messages.yml`: plugin settings and text.
- `towers/<id>.yml`: one tower each. `enemies.yml`: every enemy. `waves.yml`: wave sets
  (`endless`, `endless-health-step`, then the waves).
- `maps/<id>/config.yml` + `map.schem`: one map. Deleted maps are moved to
  `maps/.deleted/<id>-<time>/`.
- `stashes/<uuid>.yml`: players currently in an instance, or who were when the server stopped.
