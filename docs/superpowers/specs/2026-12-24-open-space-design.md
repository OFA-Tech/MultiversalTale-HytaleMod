# Open space

Date: 2026-12-24. Status: **approved by the lead session on 2026-12-24,** with all seven recommendations and five
additions: other ways to move, the way back under a pull, closed bodies, travel permission, and where the suit comes
from. It builds on [places and the Moon](2026-12-24-places-and-moon-design.md).

Marks: **[owner]** is a rule already approved in `FRAMEWORK-PLAN.md`, not reopened here. **[call]** is a proposal that can
be changed. **[test]** must be proven in game first. Hytale facts come from reading the 0.8.3 server source.

**Note (decision 76):** open space has zero gravity — nothing pulls a drifting player. This page still describes
planet pull in places (about lines 24, 47, 255-271, 297 and 308 of the approved text); decision 76 replaces them,
and this page is not rewritten.

## Goal

Open space is a place you can be in, not a loading screen. It is deadly, for reasons a player can see and prepare for.
Someone who falls off a ship drifts, and can be saved, save themselves, wait, or give up.

It fails if anyone can be stuck with no way out, if a player dies without knowing why, or if someone stays weightless in a
normal world.

## First version and later

| First version | Later, each with its own design |
|---|---|
| One open space, near the Moon | More regions, the star map, flying up from a planet |
| The five dangers, with warnings | Solar storms, radiation that changes genes |
| Drifting, the pull of a nearby planet, suit thrusters | Jetpacks, ships, stations, orbits |
| One basic suit | Better suits, tanks and air machines (TechnicalCore) |
| Emergency call, give up, the survivor's return | Rescue ships, ship crews |

## Open space as a place

It is a place sheet like any other, `multiversaltale:open_space`, with three additions to the sheet:

```json
{
  "id": "multiversaltale:open_space",
  "name": "multiversaltale.places.open_space.name",
  "world": { "terrain": "none", "weather": "MT_Open_Space_Sky" },
  "floating":       true,
  "bodies":         [ { "place": "multiversaltale:moon", "position": [0, 0, 0], "radius": 64 } ],
  "pressure":       { "value": 0, "unit": "Pa", "rule": "Almost none. We count it as none" },
  "temperatureMin": { "value": 116, "unit": "K", "source": "nasa-spacewalk", "note": "in the shade, near Earth" },
  "sunlight":       { "value": 1361.0, "unit": "W/m2", "source": "nssdc-moon" },
  "radiation":      { "unknown": "No source we may ship was found yet" }
}
```

- `floating`: nothing falls here. Without it a place behaves as it does today.
- `bodies`: planets and moons that pull. Each points to another place's sheet, and its surface gravity is read from there.
- `rule`: a third kind of value, next to "sourced" and "unknown". It is a game rule, and the page calls it that. It keeps
  made-up numbers from looking measured.

**World.** One lasting world, made when first needed, with Hytale's own `Void` generator, which places no blocks.
In worlds without cubic chunks Hytale damages and then kills anyone below height 0. The generator supports cubic chunks,
where that rule is skipped. Whether our world really gets them, and how far up and down a player can go, is **[test]**.

**Where the others connect**

| | Connects through |
|---|---|
| Planets and moons | `bodies`. Reaching one takes the player to that place, if it is open to them |
| Stations, later | A room answers "what is the air at this spot?" before the place does. The same question decides pressure and temperature |
| Ships, later | The same question, and a ship tells drifting to stop for people aboard. "Back" is a fixed point today: once ships move, the way back has to follow the ship or station the player left |
| Orbits, later | They move a body's `position`. Nothing else changes |

## The five dangers

Each danger is a meter from 0 to 100%. It fills while the player is exposed and empties while they are safe. At 100% it
does its harm every second until the exposure ends.

Speed of filling = human speed x race x (1 - what the suit covers) x how strong it is here x the admin's speed.
Once full, the harm is multiplied by the same factors. A meter empties twice as fast as a human's fills **[call]**.

Human values without a suit, at admin speed 1:

| Danger | Exposed when | First sign | Full after | Harm once full | Basis |
|---|---|---|---|---|---|
| Pressure | Below 6.3 kPa | At once | 10 s | Passes out. 5% health a second, dead after 30 s in all | 9 to 11 s is NASA's. The rest **[call]** |
| Air | Nothing to breathe | Breath bar | Hytale's breath bar | Hytale's own drowning, 20 a second | Built in step A |
| Cold | In the shade | Frost at 5 s | 60 s | Slower, 2% health a second | Faster than real **[owner]**, numbers **[call]** |
| Heat | In direct sunlight | 5 s | 60 s | Burns, 2% health a second | **[call]** |
| Radiation | A known level above 0 | 10% | 10 minutes at 1000 mSv a day, longer below **[call]** | Sickness: no natural healing | Waits for a source (decision 2) |

- **Air and pressure always kill first [owner].** A test checks this order for a human without a suit, at the default speeds.
- **Passing out** means the player cannot push, use items or attack. They can still be saved. The meter falls again as soon
  as they have pressure, and they wake up at 50% **[call]**.
- **Air keeps Hytale's bar.** We do not build a second one. The admin's air speed gives back or takes away part of the
  breath each second **[test]**.
- **Cold or heat, never both [owner].** The two meters push each other down first: warming up in the sun removes frost
  before it burns.
- Unknown never harms. That is the same rule as for air.
- Creative and protected players are never exposed.

### Shade and direct sunlight

- The star's direction is the one Hytale draws shadows with, so shade matches what players see. Hytale never lowers it
  below 45 degrees. A player is in the shade when a full block stands between their head
  and the star, up to 64 blocks away, or when a body does **[call]**. We look once a second, only at loaded blocks.
- **Temperature in the sun** is calculated from the sheet's sunlight: the temperature at which a dark surface facing the
  star gives off as much heat as it takes in. For 1361 W/m2 that is 394 K, or 120 °C. NASA gives 250 °F (121 °C) for
  spacewalks, so one formula fits, and it works at any distance from any star.
- **Temperature in the shade** is the sheet's low value.
- Cold starts below 0 °C and is at full strength at -157 °C. Heat starts above 45 °C and is at full strength at 121 °C.
  Both go up in a straight line between and stay at full strength beyond **[call]**.
- This is for places with almost no air (below 6.3 kPa). Where there is air, it decides the temperature, not the sunlight
  alone. Until a design covers that, such places give no cold or heat.

### Races

| Rating | Meter speed |
|---|---|
| Immune | 0 |
| Resistant | half |
| Normal | 1 |
| Weak | double |
| Stronger | 0, and HelixCore is told how strong the exposure is, so it can give the power |

The five factors are **[call]**. HelixCore answers "what is this player's rating for this danger?" through a ControlCore
service. If HelixCore is missing, has no answer or fails, the rating is Normal. MultiversalTale never decides what
"stronger" gives.

### Suits

- A suit says how much of each danger it covers, from 0 to 100%, how much gas it holds, and whether it has thrusters.
- "Covers what the race lacks" follows from the formula: a race immune to cold loses nothing with a suit that is weak
  against cold.
- While a suit has gas, the player breathes and has pressure. At zero gas both stop, and cold and heat protection stays.
- It uses gas only where air or pressure is missing and that danger is on. It fills up in 60 seconds where there is
  breathable air, but not under water **[call]**.
- **Every space suit has thrusters [owner].**
- MultiversalTale must work alone, so it needs one basic suit of its own (decision 1). It covers all five fully except
  radiation at 50%, and holds 10 minutes of gas **[call]**.
- **Where it comes from.** Admins can give the travel permission to everyone at any moment, so the suit must not depend on
  them by then. It has a recipe from the first version, at Hytale's own workbench and from Hytale's own materials. Before
  travel is open the recipe does no harm: it is a suit with nowhere to go. This replaces "without a recipe" in
  decision 1. The suit takes 10 iron bars, 8 light leather
  and 10 linen scraps, and gives the hand control too. The control alone takes 2 iron bars and 1 light leather.

**Suits of other mods** (approved by the lead session, 2026-12-25). `suits().register(modId, priority, suit)` takes the
place of the service `SuitSource` named below: a suit is data, so none of the mod's code runs in a turn.

- A suit is one item, the armour slot it is worn in, the cover of each danger it names, the seconds of gas it holds, and
  whether it has thrusters. The basic suit is the first entry, with thrusters.
- Refused, with one line in the log: a blank mod id or item, our basic suit's item, a cover outside 0 to 1, gas outside
  0 to 86,400, and a cover of air other than 0 or 1, because Hytale's breath is on or off.
- Gas is the item's durability, so it holds no more than the item's `MaxDurability`.
- Two mods on one item: the higher priority wins, then the mod id that comes first in the alphabet. Of several worn suits
  the chest one counts, then head, hands, legs.
- A suit whose mod is gone or closed its handle protects nothing. The item and its durability stay as they are.

### Warnings

Every danger has its own message, so colour is never the only sign. ControlCore's warning bar has no icons, so icons wait
for a screen of our own.

| Danger | First sign | At 75% | When it does harm |
|---|---|---|---|
| Pressure | "No pressure! Get inside or put on a suit" | Not used, it is too fast | "You are passing out" |
| Air | "No air here" | Suit gas: 25%, 10%, and "only enough to get back" | Hytale's own |
| Cold | "You are freezing. Find sunlight or shelter" | "Frostbite soon" | "The cold is hurting you" |
| Heat | "Direct sunlight. Find shade" | "Burns soon" | "The sun is burning you" |
| Radiation | "Radiation here" | "Radiation sickness soon" | "You have radiation sickness" |

Before travel, the Places page lists which dangers this player is not protected from, by their race and suit.

### Dangers are an open list

**Approved by the lead on 2026-12-24, with changes that are written in here.** The code has a fixed list of five today (`enum Danger`). It becomes a list of
entries with ids `modId:name` in ControlCore's `AddonTable`, before any other mod can read a danger. Ours are
`multiversaltale:pressure`, `air`, `cold`, `heat` and `radiation`, added with the same call as everybody else's.

| Part of a danger | Meaning |
|---|---|
| `id`, `name` | The name is a key in the language files, or plain text |
| `secondsToFull`, `firstSign`, `harmPerSecond` | As in the table of the five |
| `effect` | What a full meter does besides harm: nothing, slowed, no healing, or passing out |
| `opposite` | The id of a danger it pushes down first, as cold and heat do. Left out for most |
| `needsGas` | Whether a suit stops it only while it has gas |
| `stoppedByRooms` | Whether a full room keeps it out |
| `texts` | First sign, soon, harm, death. A missing "soon" shows none, as for pressure |

- **Only `multiversaltale:air` uses Hytale's breath bar.** Hytale has one bar, so a second danger on it is refused.
- **How strong an addon's danger is** comes from the service `DangerSource` or from a zone, see below. Without either it is 0.
- Several answers for one danger are added up, to 1 at most. Ratings and suits are asked by id: no rating is Normal, and a suit that
  does not name a danger does not cover it.
- **If a danger is taken out while the server runs,** only its own meters, warnings and effects end, at once. If another full
  meter also slows the player or stops healing, that stays. A zone that is taken out: see below (approved 2026-12-25).
- **Numbers are checked.** An entry with a number outside its range, or one that is not a real number, is refused, and the reason names the field.
  The ranges are ours **[call]**: `secondsToFull` 1 to 86,400, `harmPerSecond` 0 to 1,000, `firstSign` 0 to 1, a zone's `strength` above 0 to 1.
- **A `DangerSource` that throws, or answers NaN or below 0, counts as 0** and is logged once. The other sources still count.
- **Two ids can give one setting key:** `a.b:c` and `a:b.c` are both `a.b.c-danger`. The second one is refused with the reason, so one switch never
  works for two dangers.
- An id never changes once it is released.

**Saves and settings that use the old names:**

| Where | Today | After |
|---|---|---|
| Saved data | Nothing. Meters are only in memory, and a restart empties them | When part 7 saves them, it saves ids. A meter of a missing addon is kept and does nothing |
| Admin settings | `multiversaltale:cold-danger` and `cold-danger-speed`, from the enum's name | **The same keys for our five,** so no server loses its choice. An addon's are `<mod>.<name>-danger` and `-danger-speed` |
| Texts | `warnings.cold.harm`, `death.cold`, `settings.cold` | The same keys |

An addon's danger gets its switch and speed in ControlCore's panel too, with the same default as ours. ControlCore cannot remove a setting,
so it stays in the panel until a restart after the addon is gone. The chosen value is kept.

### Zones: rules for a part of a world

**Approved by the lead on 2026-12-24, with changes that are written in here.** Example: a swamp harms everybody until the swamp's boss is dead. A zone only says how strong
one danger is in one area. Meters, warnings, suits, ratings and switches are the ones above.

```json
{
  "id": "twilight:swamp",
  "place": "twilight:forest",
  "area": { "from": [100, 0, 100], "to": [300, 255, 300] },
  "danger": "twilight:acid_rain",
  "strength": 1,
  "until": "twilight_hydra_dead",
  "hint": "twilight.zones.swamp.hint"
}
```

- `area` is a box with two corners, or a list of biomes. `place` may be `multiversaltale:earth`, the main world.
- **Biomes work only where Hytale tells a player's biome** (approved 2026-12-25). Hytale 0.8.3 does so only in worlds of its old zone
  generator; in `HytaleGenerator` worlds, which our places use, it never does (read in source). There a biome zone is off and admins
  see why. That is why the example is a box.
- `strength` is above 0 and at most 1. Zones of one danger that overlap add up, together with other mods' sources, to 1 at most.
- A zone taken out, or reached through `until`, stops filling within a second and the meter drains as after walking out. Harm,
  slowing and warnings that only this zone caused stop as they do for a player who walks out. Another source of the same danger goes on.
- A `ProgressSource` that throws or takes over 10 ms five calls in a row is not asked again until its mod is loaded again or the
  server restarts. Other sources go on; zones that only it could answer do nothing, and admins see why.
- The hint shows only when the zone would really act on that player.
- Addons use `zones().register(modId, priority, zone)`. Admins put files in the folder `zones`. Both go through the same list as sky events.
- `hint` is shown on entering, so players know what ends it. It has the same pause as the travel message, so walking along the border does
  not repeat it.
- **`until` is optional.** The service `ProgressSource` answers "is this reached for this player?". Our link to HelixCore answers with
  `flags().has(name)`. One yes is enough, and it is asked outside our locks.
- **HelixCore's flags belong to the whole server, not to one player.** Once anybody kills the boss, the zone is open to all. For a rule
  per player, another mod can answer the same service, because it is asked with the player. The wiki says this clearly.
- **If nobody can answer, the zone does nothing,** and admins see why. That is the case without HelixCore. Otherwise the zone could never be
  opened. A zone without `until` always acts.
- An unknown danger or place switches off that zone only.
- `multiversaltale:air` is refused in a zone for now: Hytale asks about breathing only when the block at the head changes. Bad air is a
  danger of its own.
- After a respawn, zones do nothing for 60 seconds **[call]**, or a bed inside one would kill again and again.
- Zones never block entry, building or breaking. That is a different feature.

| Guess about Hytale | If it is wrong |
|---|---|
| `WorldMapTracker.getCurrentBiomeName()` is right for each player, also with the map switched off | Boxes only |

## Drifting

**All of this depends on test 9** in `spikes/moon-tests/PLAN.md`. The rules below are the same whichever way passes.

- A player who is not standing on something and not aboard keeps their speed and direction **[owner]**.
- The thrusters take nobody above 20 blocks/s **[call]**. Speed gained elsewhere, from a fast ship or a planet's pull, is
  kept: a push never takes away more than its own 0.5. Whether the world loads fast enough above 20 is **[test]**.
- Leaving the place always ends floating, by any route: travel, death, another mod's teleport, disconnect.

**Landing fast hurts** **[owner, 2026-12-28]**. A drifting player who lands on a deck takes Hytale's normal fall damage,
which starts above a downward speed of 21 blocks/s (read in the server's code, not seen in game). The one exception is the
first landing after weight starts for a drifting player (station gravity, table row 6). Thrusters stop at 20 blocks/s, so thruster drifting alone does not reach it.

**Pull of a body.** Surface gravity from its sheet, weaker with the square of the distance, as in real life. Sizes are game
sizes: the Moon is a ball with a radius of 64 blocks **[call]**. Beyond 8 radii there is no pull, so there are safe places
to wait. A body whose gravity is unknown does not pull.

| Distance from the centre | Pull |
|---|---|
| 1 radius (surface) | 1.62 blocks/s2 |
| 2 radii | 0.41 |
| 4 radii | 0.10, the value tried in test 9e |
| 8 radii | 0.03, then none |

**A body is open or closed for each player.** It is closed when its place is switched off, missing or "Unavailable", or
when the player may not travel there. A closed body does not pull that player and does not take them in. It has no blocks,
so they drift through it and out the other side, and cannot get stuck at its surface.

- We ask when the player comes within 8 radii, once a second while they are there, and again at the surface.
- At 2 radii we start opening the place's world, so it is ready on arrival. If it cannot open, or is not open when the
  player reaches the surface, the body is closed for them until they have been outside 8 radii.
- The player is told once, and why: "The Moon is not available right now" or "You may not land on the Moon".
- Speed gained before a body closes is kept, as always.
- The dangers, the survivor's return and the other ways out go on as before.

**Thrusters [owner].**

- One push changes the speed by 0.5 blocks/s where the player looks. Braking pushes against the current speed.
- Each push costs 10 seconds of breathing gas, so a full basic suit has 60 pushes or 30 blocks/s in all **[call]**. The
  real SAFER backpack could change speed by only 3 m/s in all, so this is ten times kinder.
- The suit shows gas left, speed, and distance to the place the player left from.
- **Before spending what is needed to get back**, it warns and asks for a second press. It never refuses.
  Holding the button is not an answer: the second press counts only after 1 second without one.
- A jetpack, power or ship uses no breathing gas. They call the API to push.
- How the player presses it: a hand control that comes with the suit, one click to push and the other to brake **[test]**.
  A key of our own would be better, but mod keys are not proven yet.

**Enough to get back.** "Back" is the last thing the player stood on or was aboard. We do not use the current speed alone:
it says nothing for a player who hangs still or moves away. Instead we work out the cheapest straight trip:

- For each return speed from 0.5 to 20 blocks/s: the pushes to turn the current speed into that one, the pushes to stop at
  the end, the pushes that cancel the pull of every open body along the way, and the air breathed during the trip.
- The smallest total is the gas needed. So hanging still, moving away and moving closer all give a real number.

| Answer | Shown |
|---|---|
| More than enough | Gas left, and gas needed |
| The next push would leave less than needed | "Only enough to get back. Press again to push anyway" |
| Less than needed | "You cannot get back with this gas. Call for help", with the call button. No number |
| An open body is in the way | "The Moon is in the way. Go around it first" |
| Nothing to get back to, as after an admin's travel | Gas left only |

The pull is counted as if the player always fights it. Someone who uses it cleverly may do better, so "cannot" is about the
direct way, and pushing stays allowed.

**If floating is impossible:** see the plan. The dangers, warnings, suits and ways out stay useful. Falling out of a ship
would then use the safe return, which the owner has to agree to first.

## Ways out

| Way | When | Cost |
|---|---|---|
| Push yourself back | Gas left | Gas |
| Be rescued | Someone comes | Nothing |
| Survivor's return **[owner]** | Alive after the admin's wait, 10 minutes by default **[call]** | Nothing lost |
| Give up **[owner]** | Stranded | A normal death |
| `/places back` | Not stranded, not in a fight | Nothing |

**Stranded** means all of these for 10 seconds **[call]**: floating, no block within reach, and no way to move. Passed out
always counts as no way to move. Otherwise it means no gas for a push **and** no other mod saying the player can move: a
flying race, a power or a jetpack is not stranded. Other mods answer through the service `CanMove`. One yes is enough. A
mod that fails to answer counts as no answer, so it can never lock a player out of giving up.

`/places back` is refused while stranded, or it would make the wait and the call pointless. A place that closes still
sends everyone back at once, stranded or not.

- **Survivor's return:** the wait counts only while the player is online and in space. It goes to the last safe place,
  using the list in the places design. Death or leaving space starts it again. Like every trip a player asks for, it is
  refused in a fight unless the admin allows that. After a crash the wait may be up to 5 minutes behind.
- **Give up:** a button held for 3 seconds. In chat, `/space giveup` and then `/space giveup confirm`. Blocked during a
  fight, using ControlCore's "in combat". The player respawns at the last safe place, and the server's death rules decide
  what they keep.
- With both open, the page shows them side by side, with what each one costs.

**Emergency call [owner].**

- One button sends the place, position, gas left and drift speed. The player chooses who gets it: group and crew, or everyone within
  512 blocks **[call]**.
- Groups come from any mod that offers the service `GroupSource`, such as HelixCore. Without one, only "everyone nearby" is shown. Crews come with ships.
- One call a minute **[call]**. The marker follows the player and ends with rescue, death, leaving, or after 10 minutes.
- When the player passes out it goes out by itself, once, to their group only, whatever they chose before, unless they
  switched that off (decision 5, and the lead on 2026-12-24).
- A rescuer within 4 blocks can **share air**, which moves half of the difference between the two suits, or **pull** the
  player along until they let go **[call]**. Pulling aboard comes with ships. Nobody can pull a player who has not called
  and is awake, so it cannot be used to kidnap.

## What is saved

Hytale saves the position. We save, per player: drift speed, the four meters of ours, the time already waited, the last
emergency choice, and the return point. Suit gas is kept on the suit.

| What happens | Result |
|---|---|
| Logging out in space | Everything stops, and goes on at the same values on return. Logging out neither heals nor harms |
| Restart | The same |
| Crash | The last save, at most 30 seconds old **[call]** |
| Death | Respawn at the last safe place. Meters, speed and wait are cleared |
| The place is removed or switched off | Players there are sent back first. Those offline join at their return point |
| Our save cannot be read | The player starts still, with empty meters, and the way back works. ControlCore keeps the damaged file |
| The mod is removed | Hytale puts them in the main world. Nothing of ours keeps acting on them |

## Getting there before ships

Admins only, by the same permission as the Moon: `/places go open_space` or the Places page. They arrive 10 radii from the
Moon, standing still, outside its pull. Without protection the page says so and asks again.

## Screens, commands and API

| Screen | Command | API |
|---|---|---|
| Space: meters, gas, speed, distance | `/space` | `space().state(player)` |
| Call for help, and who gets it | `/space call [group/near]` | `space().call(player, to)` |
| Return, with the time left | `/space return` | `space().returnHome(player)` |
| Give up | `/space giveup` | `space().giveUp(player)` |
| Rescue: share air, pull, let go | `/space help <player>` | `space().shareAir(from, to)`, `pull(from, to)` |
| Admin: speed and switch of each danger | ControlCore's settings | ControlCore's settings API |

| For other mods | |
|---|---|
| `dangers().register(modId, priority, danger)` | A new danger, with its meter, harm and texts. Our five use the same call |
| `zones().register(modId, priority, zone)` | A danger in one part of a world |
| Service `ProgressSource` | "Is this reached for this player?" Ends a zone. Our HelixCore link offers it |
| Service `DangerSource` | "How strong is this danger at this spot?" For reactors, rooms and items. Answers are added up |
| Service `DangerRating` | A player's rating for a danger. HelixCore offers it |
| Service `SuitSource` | The suit a player wears. TechnicalCore offers its suits here |
| Service `GroupSource` | Who is in a group with a player. They get the player's calls |
| Service `CanMove` | "Can this player still move by themselves in space?" For flying races, powers and jetpacks |
| `space().push(player, change)` | For jetpacks and powers. Costs no gas |
| `places().register(...)` | A new open space is only a new sheet |
| Events | `DangerStarted`, `PassedOut`, `Drifting`, `EmergencyCalled`, `Rescued`, `GaveUp` |

**Settings:** a switch and a speed (0.1 to 10) for each danger, the survivor's wait, safe return instead of drifting
**[owner]**, the reach of a call, and the wait between calls.

## What can be built when

| Part | Plain logic | Test 9 | Other in-game check | Needs |
|---|---|---|---|---|
| 1. The five dangers: meters, ratings, suits, order of death, sun and shade temperature | **Yes** | | | 0.22.2 |
| 2. The new sheet fields, pull of a body, gas and "enough to get back" | **Yes** | | | 0.22.2 |
| 3. Dangers in the game: harm, warnings, passing out, settings | | | Yes | 0.22.2 |
| 4. The empty world and its sky | | | Yes: height limits | 0.22.2 |
| 5. Drifting and pull in the game | | **Yes** | | 0.22.2 |
| 6. The basic suit and its thrusters | | **Yes** | Yes: the hand control | 0.22.2 |
| 7. Saving, travel, return, give up, emergency call, services | Partly | | Yes | **0.23.0** |
| 8. Race ratings, "stronger", groups | | | Yes | 0.23.0 and HelixCore |
| 9. Better suits, tanks, radiation from machines | | | | 0.23.0 and TechnicalCore |

Parts 1 and 2 do not depend on any test result. Nothing is released before part 7, because of the way back.

## Tests

- **Order:** a human without a suit dies of air or pressure first, in the sun and in the shade.
- **Each danger alone:** fills, warns once, harms, and empties again; each rating; each suit cover; each admin speed; switched
  off; unknown level.
- **Open list:** our five give the same numbers as before; the old setting keys still hold their values; an addon's danger that fills, harms and is
  taken out halfway, also while another full meter has the same effect; two mods with one id; two ids with one setting key; a second danger on the
  breath bar; no rating and no cover; each number too low, too high and NaN; a source that throws, answers NaN or below 0, beside a good one.
- **Zones:** inside, outside and on the edge; flag set while inside; nobody to answer; an answer that fails; unknown danger, place and biome;
  respawn inside; two zones on one spot; a full room; the hint while walking in and out; taken out while another danger has the same effect.
- **Sun and shade:** 1361 W/m2 gives 394 K; crossing between them removes frost before burning.
- **Pull:** the table above; two bodies at once; none beyond 8 radii; at the exact centre; a closed body; unknown gravity.
- **Closed bodies:** switched off, missing, unavailable, no permission, and closing while the player is inside.
- **Gas:** never below zero; the warning comes before the last useful push; no way to push while passed out.
- **Way back:** hanging still, moving away, moving closer, against a pull, with a body in the way, not possible any more,
  nothing to get back to.
- **Stranded:** each condition missing in turn; another mod says yes, says no, and fails; the wait survives a logout; give
  up refused in a fight.
- **Services:** none, one, several, one that fails. Without HelixCore everyone is Normal.
- **Saving:** every row of the table above.

## Numbers and their sources

All pages below were opened on 2026-12-24.

| Number | Source | May ship? |
|---|---|---|
| Body water boils below 47 mmHg (6.3 kPa). Unconscious in 9 to 11 s | [NASA ebullism review, 2023](https://www.nasa.gov/wp-content/uploads/2026/08/ebullism-cliff-2023.pdf), page 7. It names no paper there for either number | Yes, under the lead's NASA rule: plain numbers with credit |
| -250 °F to +250 °F on spacewalks | [NASA, spacesuit basics](https://www.nasa.gov/centers-and-facilities/johnson/spacewalk-spacesuit-basics/) | The same |
| 10 ft/s in all from 3 lb of nitrogen (SAFER) | [NASA, STS-64 press kit](https://www.nasa.gov/wp-content/uploads/2023/05/sts-064-press-kit.pdf), page 34 | The same. Only used as a comparison |
| 2.7 K far from any star | [NASA Goddard](https://cosmicopia.gsfc.nasa.gov/qa_sp_ht.html) | The same. For later regions |
| 1361 W/m2 | NASA's Moon fact sheet, already in the Moon's sheet | Already decided |
| Temperature in the sun | Our own calculation from the sunlight | Nothing to license |

**Not used, because not confirmed on a page we may ship from:** the 60 to 90 second rescue window, the 0.36 °C of cooling
in two minutes, the cold mouth and nose, and torn lungs. `space-exposure.md` marks its pages as not opened; the first four
rows here now are. **Radiation has no usable number yet:** the Moon measurement is non-commercial, and CDC's page refused
our request.

Everything marked **[call]** is a game rule, and the page never shows it as a real measurement.

## Decisions, all accepted as recommended

The recipe in "Suits" changes 1. For 3: the version that turns the dangers on says so in the changelog, and a server
where an admin has set a switch keeps it. The lead moved the moment on 2026-12-24: the dangers go on by default after the
owner's big test and before the first release that opens travel.

1. **A basic suit in MultiversalTale?** Recommendation: yes, one, given by admins and without a recipe. Without it, space is
   only a way to die when TechnicalCore is missing.
2. **Radiation without a source.** Recommendation: build the meter now, but open space gives none until we have a number.
   Machines and addons can already use it. Real space radiation harms over months, so a danger within minutes should be a
   solar storm, later, and called a game rule.
3. **Are the dangers on by default?** Recommendation: off until the basic suit exists, then on. This follows the accepted
   decision for air.
4. **Reaching a planet without a ship.** Recommendation: the player arrives at a safe spot on that place, and its own
   dangers apply. A deadly crash would be more real, but the approved rule only says the planet pulls them in.
5. **Who gets the automatic call from a player who never chose?** Recommendation: their group only, or nobody if they have
   none. Sending a helpless player's position to strangers helps attackers. The page asks for the choice before the first
   trip.
6. **Passing out after 10 seconds.** Recommendation: keep the real number. Admins who find it harsh lower the pressure speed.
7. **What to approve first.** Recommendation: parts 1 and 2, in one commit each, tests first.
