# Planet weather (decision 23)

Status: **approved by the lead with changes**, 2026-12-24. Build step 1 is built,
not seen in game. **[source]** = read in Hytale or ControlCore code or assets,
not run. **[game]** = only the game can tell.

## What a player sees

A storm rolls over, green light moves across a night sky, a whirlwind crosses the plain, a stone falls and leaves a hole.
The chat warns before anything that can hurt. A roof or a full room keeps them safe.

## Three switches

1. **Showing:** each kind has its own on/off switch, **on** where a sheet asks for the kind.
2. **Hurting:** one switch, `weather-hurts-players`, **off**. Off means no damage, push or slowing, and no warning speaks of danger.
3. **Blocks:** `weather-breaks-blocks`, **off**.

## What other mods can read (step 1)

`sky().weather(world)`: the weather the world shows now, whether it is forced, and the id of our event if we forced it.
Unknown (empty) when Hytale cannot tell, for example a world that is not open or weather Hytale picks per player. Any
thread may ask. `WorldWeatherChanged` is sent on a change, found by the sky's own turn, so up to a second late.

## The model: a kind of weather is a sky event that can also do something

Planet weather is **not** a second system. An entry is a `SkyEvent` with one new value, `kind`, naming what it does while
it is shown. The kinds are ours or an addon's; an entry without one only changes the sky, as today.

Reused as built: the clash rule, weather forced and put back, the one-hour notice and each player's switch, start and
stop with rights and History, the Places page, `/places sky`, admin files, `/places reload`, `SkyEventStarted` and
`SkyEventEnded`, and the API. New: a moment `ANY_TIME` (once a game day at a time drawn from the world's seed, taken with
`chance`), the sheet field, the kinds and their effects.

### The sheet

```json
"planetWeather": [ { "kind": "multiversaltale:meteors", "everyDays": 20, "minutes": 60, "strength": 1 } ]
```

`everyDays` is the average gap in game days (1 to 1000), `strength` 0.1 to 3 scales how often it strikes, not how hard one
hit is. The main world has no sheet: its entries are sky event files like any other. Admins change both.

Every value here stays an admin setting or a sheet value where that makes sense.

**Weather fits the place.** Each kind says whether it needs air. Storm, tornado and aurora need a pressure of at least
100 Pa (a game rule; Mars passes, the Moon does not). A sheet that asks for one where there is no air, or where pressure
is unknown, is kept and reported as a problem, and that entry does nothing. Meteor crashes need nothing.

### Who gets the sky

One world has one weather, so one rule, unchanged: started by hand, then `rank`, then id. Ranks: eclipses 100, tornado 50,
meteors 40, storm 10, aurora 5. The loser does nothing at all, so a storm under an eclipse neither shows nor hurts.
A fixed weather of an admin, or one another mod set, is never overwritten. While it hides our event, **the event does no
harm and breaks nothing**: nobody is hurt by weather they cannot see.

**A forced weather covers the whole world**, not a region [source]. A storm is a storm everywhere in that world.

## The four kinds

| Kind | Sky | Players | Creatures | Blocks |
|---|---|---|---|---|
| Aurora | night colours | nothing | nothing | nothing |
| Storm (rain, sand, snow) | Hytale's storm weathers | lightning near a player: a marked spot, 3 s later damage within 3 blocks | nothing | nothing, and no fire: claims do not cover fire |
| Tornado | storm sky, a moving column | slowed and damaged within 6 blocks of its path | nothing | leaves and plants on the path |
| Meteors | streaks | crashes 24 to 64 blocks from a player (while they can hurt, one in four within 8): marked spot, 5 s later damage within 4 blocks | nothing | a small crater of at most 30 blocks |

One hit takes at most a quarter of full health, at most once in 5 seconds per player.

**Protection.** Under a roof (the same test as for crops: whatever keeps rain off) or in a full room, nothing hits a
player. Glass is therefore no roof. A meteor hits the highest block of its column, so it can break an unclaimed roof if
block damage is on; the player below is still not hurt by that strike.

## Block damage

Only through `blockChanges()` as `BlockActor.nature("ofatech.multiversaltale")`, on the world's thread [source]:

- ControlCore refuses claims unless an admin set `nature-in-claims` (off by default), refuses blocks with content, asks
  other mods' guards, and limits us to 16 changes a tick. **Our own limit is 8 a tick**; the rest of a crater waits.
- We only break natural blocks from a list (soil, grass, sand, gravel, stone, leaves, plants). Anything a player would
  build with beyond these is never touched. Natural stone used in a wall can be: a claim is what protects a build.
- Our own switch `weather-breaks-blocks`, **off**. Off means crashes and tornadoes leave nothing. ControlCore's `nature-changes-blocks` also turns it off.
- `Blocks.Busy` waits a tick; any other refusal drops that block. A crash is never retried later.

**What a crash leaves, and why it cannot be farmed.** With block damage on: the crater and at its floor 1 to 3 blocks of
Hytale ore (mostly iron, rarely better). Limits, all server-wide: at most one crash with ore per real hour, at most 12 a
real day, whatever the player count or time commands; a crash started by hand leaves no ore. The count is saved, so a
restart does not reset it. It uses the real clock: a clock set back gives no new ore. An unreadable count file means no
  ore, never a fresh count. The count is saved before the ore is placed. Craters do not fill and ore does not regrow.
- A crater not finished when the area unloads, the place closes or the server stops is dropped, never continued. A crater
  whose floor was refused gets no ore. Five refusals before anything broke give the crater up: it lies in a claim.
  Ten seconds of nothing but "busy" give it up too.
- Natural is told by the block's id, which is the same for stone made in a furnace and soil from a farming bench: plain
  stone and soil in a build can break, unless the land is claimed. The list stays, or craters would look broken.
- The 12 a day are UTC calendar days, so up to 24 can fall within 24 hours around midnight.

## Warnings and fairness

- With hurting on, a kind that can hurt always warns: the one-hour notice (about 2 real minutes on Balanced), and if started by hand or
  joined mid-event, a chat line at once, with 60 seconds before the first hit. Each strike then has its marked spot and
  sound. A player's notice switch hides the chat line of harmless kinds only.
- **No harm for 30 seconds after arriving or logging in**, or after respawning. A player who arrives into a harmful
  event gets the 60 seconds of warning from the same moment, so **the warning ends last**: the first hit comes at least
  60 seconds after arriving.
- Protection and both times are checked again at the moment of the hit, not only when the spot is marked.
- A spot not looked at within 1.5 s of its time is dropped without a hit (the turn comes once a second).
- The dead, the invulnerable and creative players are left alone, as with dangers.

## When nobody is there, and when things stop

- No player within 96 blocks: no strikes, no block changes. Nothing is made up later.
- We never load a chunk. A strike that would land in an unloaded one is skipped.
- Restart: what comes is worked out again from seed and time, as eclipses are; a start by hand is forgotten; forced
  weather is not saved [source]; craters stay.
- A place closing or a mod being removed ends the event (`SkyEventEnded`) and its strikes.

## Admins and addons

- The switches are in ControlCore's panel, so on screen, by command and by API, with History [source]. A single entry is switched off with `"enabled": false`.
- Start and stop: the sky's own, `ofatech.multiversaltale.sky.run`, written into History. Starting takes an entry.
- Read: `sky().now(world)`, `next`, the two events. New event `WeatherStruck` (world, kind, spot), after a hit.
- Add: `sky().addWeatherKind(modId, priority, kind)`: an id, whether it needs air, and `strike(world, spot)` called on
  the world's thread while its event is shown and a player is near. It does its own effect with its own code; blocks must
  go through `blockChanges()`, which we cannot force on another mod. A kind that throws (also an `Error`) or takes over
  10 ms five times in a row is switched off until a restart, is logged once, and **only that kind** stops; its sky stays.

## What Hytale can show

| Thing | Mark | Fallback |
|---|---|---|
| Forced weather per world; storm, sand and snow storm weathers exist | [source] | - |
| Particles and sounds at a spot by name (`Explosion_Big`, `Lightning`, thunder, wind) | [source] | - |
| Damage to a player, and the roof test | [source], both used by us already | - |
| No meteor, tornado or aurora asset in the game | [source] | we ship our own |
| Particles seen from 64 blocks | [game] | crash closer, 16 to 32 blocks |
| A falling streak before a crash | [game] | marked spot and sound only |
| A tornado column of moving particles reads as a tornado | [game] | storm sky and wind, called a whirlwind, no column |
| Pushing a player by setting velocity feels right | [game] | damage and slow only |
| An aurora from sky colours in a weather asset | [game] | a tinted night sky |

`ExplosionUtils` breaks blocks itself, past the claims [source], so it is used only for show or not at all.

## Build order

1. **Smallest first step: the sheet field, `ANY_TIME`, the air rule, per-kind switches, aurora and storm as sky only, and
   reading the weather.** No harm, no blocks. It proves frequency and clashes in game.
2. Lightning: warnings, grace time, roof, damage. **Built, not seen in game.** One spot per player every 20 s on
   average at strength 1, within 8 blocks of them. The warning comes at once, whether the event was due or not.
   A teleport, as Hytale records it on the player (`TeleportRecord`), starts the minute again; how far somebody moved does not count (lead, 2026-12-25).
3. Meteors without blocks, then craters and ore. **Meteors, with and without blocks, are built, not seen in game**, with lightning's
   rate (one spot per player every 20 s on average at strength 1). They keep the place's own sky; no shipped sheet asks
   for them yet.
4. Tornado, in two parts. **4a, without blocks** (plan below). 4b, leaves and plants on the path, **built, not seen in
   game** (limits below).
5. `addWeatherKind`.

## Plan for 4a (lead, 2026-12-25)

- Kind `multiversaltale:tornado`: storm sky, air rule as for storms, rank 50, its own switch. Warning, minute, teleport,
  join, roof, room, quarter of health once in 5 s and the hidden-sky rule are the storm's, in the same code.
- One column per world. It starts 40 blocks from a player, passes within 8 blocks of where they stood, and ends after
  96 blocks, at unloaded ground, or with the event, place or mod. The next comes 30 s later, divided by the strength.
  It harms nobody in its first 10 s, because it may have started on top of another player than the one it was made for.
- Seen before it arrives: the column itself from 40 blocks, and ground marks 6 and 12 blocks ahead of it.
- Speeds in blocks a second, from Hytale's `MovementConfig/Default.json`: walking 1.65, running 5.5, sprinting 7.0.
  **The column moves at 0.8.** Within 6 blocks of it a player is slowed to 85% (walking 1.40), so a walker in the middle
  is out of reach within 12 s in every direction. Our frostbite slows to 50% (0.83): no tornado slowing on top of it.
- **No push.** We cannot make sure a push respects walls, cliff edges, claims and rooms: damage and slowing only.

## 4b (lead, 2026-12-25)

- Only with `weather-breaks-blocks` on, read before every block, through ControlCore's nature path. Never in the main
  world, and not while the main world is unknown.
- Only `Plant_Leaves_*`, `Plant_Grass_*` and `Plant_Bush_*` but berry bushes. A player's hedge cannot be told apart.
- Within 6 blocks of the column where it is now, in loaded ground, after its first 10 s. No drops, no ore.
- At most 4 a step (one a second) and 200 for one column. Refused or busy blocks are left; nothing is queued.
- Finding them: 8 random spots a step, only the top of each (the height and the block above it), so at most 16 block
  reads and 8 height reads a second in a world, and nothing under a roof.

## Which place gets which weather? (Moon meteors and a Mars with none approved by the owner, 2026-12-25)

The Moon sheet ships with meteors; no other shipped place or main-world file asks for any of these four. "Yes" means we would ship the entry; harm
and block damage stay off until an admin turns them on. The reasons are general planetary science, not looked up again
for this table; how often is a game choice, not a measurement.

| Place | Storm | Meteors | Tornado | Dust storm |
|---|---|---|---|---|
| Earth (main world) | no: Hytale already brings its own rain and storms; only aurora is approved here | no: our air burns up almost all of them | no: real, but only aurora is approved here | no: a desert event that Hytale's own weather covers |
| Moon | no: no air | **yes, about once a game day**: no air, so every meteoroid reaches the ground | no: no air | no: no air to carry dust |
| Mars | no: none at the start (approved); no rain falls | no: none at the start; thin air lets more through than on Earth | no: none at the start; dust devils are real and an admin can add one | no: none at the start; its best-known weather, an admin can add it |
| Open space | no: no air | no: a crash needs ground | no: no air | no: no air |
| Phobos, Deimos, Sun | no world to stand in | no world | no world | no world |

Built: `{ "kind": "multiversaltale:meteors", "everyDays": 5.43, "minutes": 60, "strength": 1 }` on the Moon.
The proposal said `everyDays` 1; that was wrong, because `everyDays` counts the main world's days of 48 minutes, not
the Moon's. A Moon day on Balanced is 5.43 of them (4.3 real hours), so the showers come about once a Moon day there.
They keep that pace under Real (a Moon day of 23.6 hours, so about 6 showers in one) and Off (about one in 5 days).
Meteor showers keep that pace in real time when the main world's day length changes (lead, 2026-12-25). A day longer
than the gap holds one shower.

Nobody is hurt and no block breaks unless an admin switches that on. For an admin who adds Mars weather: dust storm `everyDays` 10, tornado 20.

## Tests before code

Air rule per kind and sheet; bad sheet values; `ANY_TIME` same result after restart; clash with an eclipse and with a
fixed weather, including no harm while hidden; no harm under a roof, in a room, in the grace time or with nobody near;
the warning ending after the grace time; protection found at the hit; limits per tick, per hour and per day, also after a
restart, a clock set back and an unreadable count file; a dropped crater; a refused block change; a failing kind stops alone.

## Decided (lead, 2026-12-24; working defaults, the owner may change them)

| # | Question | Default |
|---|---|---|
| W1 | Do harmful kinds ship on? | They show; hurting is its own switch, off |
| W2 | Block damage? | Off |
| W3 | Ore in craters? | Yes, with the two server-wide limits, only where block damage is on |
| W4 | Are creatures hurt? | No |
| W5 | Harm while another weather hides the event? | No |
| W6 | Kinds in the main world? | Aurora only |
| W7 | Glass greenhouses against lightning? | Glass is no roof |
