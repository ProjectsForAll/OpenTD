# project plan
this is going to be a BOU Paper plugin for 26.3

## gist
it will be a Tower Defense plugin. it will be based on Bloons TD stuff, but will be its own thing.

it will have a map system similar to DungeonQuest which is on this machine
it will also have an edit session system similar to DungeonQuest

### edit sessions
allow for:
- enemy entrance point (allow multiple, but bound to a path id)
- enemy exit point (allow multiple, but bound to a path id)
- setting a path (allow multiple, but bound to a path id)
  - done by setting points per path id. a path id will be bound to an entrance by path id
  - so mobs will pathfind from entrance to path points to exit
- setting placement blocks.
  - a tower can only be placed on placement blocks
  - placement blocks are just virtual blocks that are used to place towers on
  - the player will have a spawner block in their inventory called "Place Placement Block"
    - placing it will place a spot where a tower can be placed
- setting the map name
- setting the map description
- setting the map bounds

### wording
an instance is a spot where a map is played
an arena instance is an instance of a map that is being played
an edit instance/session is an instance of a map that is being edited
a tower is a structure that can be placed on placement blocks that will be used to defend the map and is specified by a yml like:
```yml
tower:
  structure:
    0: STONE # Bottom block
    1: COBBLE
    2: COBBLE
    3: TOWER_SHOOTER # the tower shooter block -> which will be a player head
  damage:
    hit-type: PURE_DAMAGE # can be: PURE_DAMAGE, SPLASH
    effect-type: ALL # can be: ALL, GROUND, AIR, etc. this is for what type of mob it effects
    pulse: # if enabled, damages the enemy every $rate millis and stops after $total millis
      enabled: false
      timing:
        # in milliseconds
        rate: 1000
        total: 3000
    amount: 10
    buff:
      enabled: true
      type: STONE
      modifier: BOSS
      percent: 1.50 # 1.0 = 100
```

### effects
display a shot guardian beam at enemies

### notes
when creating a map, the player will be warped into an edit instance/session with a blank map
in an arena instance:
  - don't allow:
    - placing/breaking blocks
    - hunger
    - damage
    - potions
    - trampling blocks
    - caught of fire
  - it will be night to allow for mobs to not burn, but the visible time will be able to be changed by the map settings.

# finally
add some default towers

## final notes
you can change and add settings to the tower config if needed/if you think it will help.