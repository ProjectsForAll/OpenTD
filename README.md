# OpenTD

OpenTD is a tower defense game for Paper 26.3. Enemies march along paths that admins draw on
their own maps. Players spend shared money on towers that stand on placement pads, and each
tower shoots its target with a guardian beam. Every game runs in its own copy of the map, so
any number of groups can play at once.

## Requirements

- Paper 26.3 (Java 25)
- [BukkitOfUtils](https://modrinth.com/plugin/bukkitofutils) 1.19.6 or newer
- WorldEdit 7.4+, which stores the maps (FastAsyncWorldEdit works too: it provides the same API)

## Playing

| Command | What it does |
|---|---|
| `/td list` | Maps you can play (click one to start) |
| `/td play <map> (type)` | Start a game. `type` is `normal` (default) or `infinite` |
| `/td join <player>` | Join someone's game |
| `/td party help` | Party commands (see below) |
| `/td start` | Send the next wave (or use the green dye) |
| `/td leave` | Leave your game |
| `/td spawn` | Go to the main spawn |

To play:
1. Right click a glowing green pad to buy a tower there.
2. Right click a tower to upgrade it, change what it aims at, or sell it.
3. Use **Start Wave** to send the next wave. **Auto Start** sends waves one after another.

In an **infinite** game the waves never stop: after the map's last wave, that wave keeps coming
with tougher enemies each time, until you run out of lives.

Every enemy that reaches an exit costs lives. Clear every wave to win.

While playing you can fly over the map. You can't build, break blocks, get hungry, take damage,
gain potion effects, trample crops or catch fire. Your own inventory and state come back when
you leave, even after a crash.

## Parties

Play with friends by forming a party of up to 4 players (`parties.max-size` in `config.yml`).

| Command | What it does |
|---|---|
| `/td party invite <player>` | Invite someone, making a party if you have none |
| `/td party accept (<player>)` / `deny (<player>)` | Answer an invite (or click it in chat) |
| `/td party` | Show your party |
| `/td party chat <message>` | Talk to your party |
| `/td party leave` | Leave your party |
| `/td party kick <player>` / `promote <player>` / `disband` | Leader only |

When the leader runs `/td play <map>`, every party member who isn't already playing or editing
comes along. The party must fit the map's player limit. Invites expire after 60 seconds
(`parties.invite-seconds`), and parties end when the server restarts.

## Building a map

1. `/td admin create <id>`. This puts you in creative in a blank edit instance with the editor
   tools.
2. Build the map. Set its bounds with the **Bounds Wand** (left and right click two corners,
   or `/tdpos1`/`/tdpos2`), then choose **Set Bounds** in the editor menu (nether star).
3. **Player Spawn** (totem): right click where players appear.
4. Paths: `/td admin path <id>` makes a path and makes it the current one. The default is
   `main`. For the current path:
   - **Enemy Entrance** (lime dye): right click a block to add an entrance on it. A path can
     have several.
   - **Path Points** (blaze rod): right click blocks in walking order. Left click removes the
     last point. Sneak + right click switches to the next path.
   - **Enemy Exit** (red dye): right click to add an exit. Enemies leave through the exit
     nearest the path's last point.

   Enemies walk entrance → points → exit in straight lines, so put a point on every corner.
5. **Place Placement Block** (spawner): place it wherever a tower may stand. No real block
   appears; the spot is marked with a glowing pad. Left click near one to remove it.
6. `/td admin name <text>` and `/td admin description <text>` (MiniMessage works).
7. **Save** in the editor menu (or `/td admin save`), then `/td admin enable <id>`.
   `/td admin info <id>` lists anything still missing.

Change map settings with `/td admin set <map> <setting> <value>`:

| Setting | Meaning |
|---|---|
| `time` | Time of day players see (0-23999). The world itself stays at night so mobs never burn |
| `lives` | Starting lives |
| `money` | Starting money |
| `waves` | Wave set from `waves.yml` |
| `max-players` | Players per game |

## Towers (`plugins/OpenTD/towers/<id>.yml`)

OpenTD ships with ten towers:
- Pebble → Boulder
- Sniper → Deadeye
- Cannon → Dragon Cannon
- Frost Spire
- Venom Spitter
- Skyhunter
- Stonebreaker

Each tower is one file, and the file name is the tower id. Add, edit or delete them, then run
`/td admin reload`.

```yml
tower:
  name: "<gray>Pebble Tower"
  description: ["Cheap, steady single shots."]
  icon: COBBLESTONE          # shop item
  cost: 200
  buyable: true              # false: only reachable as an upgrade
  structure:                 # one block per height above the placement pad
    0: STONE # Bottom block
    1: COBBLESTONE
    2: COBBLESTONE
    3: TOWER_SHOOTER # the tower shooter block -> a head
  shooter:
    material: PLAYER_HEAD    # any head or skull
    texture: ""              # base64 skin texture (PLAYER_HEAD)
    owner: ""                # or a player name whose skin to use
  targeting:
    range: 8.0
    cooldown: 1000           # ms between shots
    priority: FIRST          # FIRST, LAST, STRONG, WEAK, CLOSE (players can change it)
  damage:
    hit-type: PURE_DAMAGE    # PURE_DAMAGE (target only) or SPLASH
    splash-radius: 2.5       # SPLASH only
    effect-type: ALL         # ALL, GROUND, AIR, BOSS, NON_BOSS
    pulse:                   # damage over time: amount every rate ms for total ms
      enabled: false
      timing:
        rate: 1000
        total: 3000
    amount: 10
    slow:                    # slow what it hits
      enabled: false
      percent: 0.5           # 0.5 = half speed
      duration: 2000
    buff:                    # bonus damage against matching enemies
      enabled: true
      type: STONE            # the enemy's type, or ANY
      modifier: BOSS         # one of the enemy's modifiers, or ANY
      percent: 1.50          # 1.0 = 100%
  upgrade:
    to: "pebble-2"           # tower id it upgrades into
    cost: 250
```

The buff applies when the enemy matches **both** `type` and `modifier`. Selling a tower refunds
`games.sell-percent` (70%) of everything spent on it.

## Enemies (`enemies.yml`) and waves (`waves.yml`)

Each enemy entry sets:
- its look: `name`, `entity`, `scale`;
- its stats: `health`, `speed` (blocks per second), `reward`, and `damage` (lives lost on
  reaching an exit);
- `movement`: `GROUND`, or `AIR` with a `fly-height`;
- `type` and `modifiers`, which tower buffs match against (`BOSS` is special);
- `children`: enemies spawned where it dies, such as the Brood Mother's hatchlings.

A wave lists a `bonus` and its groups. Each group is one line:

```yml
groups:
  - "grunt x10 every 800ms"
  - "brute x4 every 2s after 5000ms path north"
```

There are two sets:
- `default`: 20 waves, ending in the Taco King.
- `endless`: repeats its last wave, with health climbing each time.

## Admin

The admin commands are:
- `/td admin list`, `towers`, `enemies`, `waves`, `games`
- `/td admin info <map>`
- `/td admin enable`, `disable` and `delete <map>`. Deleted maps are moved to `maps/.deleted/`.
- `/td admin end <player>`
- `/td admin set-main-spawn`
- `/td admin reload`

`/td admin help` lists all of them.

Permissions:

| Node | What it gives |
|---|---|
| `opentd.play` | Playing (everyone) |
| `opentd.admin.edit` | Creating and editing maps |
| `opentd.admin.manage` | enable, disable, delete and set |
| `opentd.admin.info` | The listings |
| `opentd.admin.end` | Ending someone's game |
| `opentd.admin.set-main-spawn` | Setting the main spawn |
| `opentd.admin.reload` | Reloading |
| `opentd.admin` | Every admin node |

## Building

```powershell
.\gradlew.bat build    # build/libs/OpenTD-<version>.jar
```
