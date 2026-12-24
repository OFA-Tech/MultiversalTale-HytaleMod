# Places and the Moon

Date: 2026-12-24. Status: **approved by the lead session on 2026-12-24,** with all seven recommendations and two
additions: no return during a fight, and players who were offline when their place went away. Step 1 is built.
This is the first part of step 9 of `FRAMEWORK-PLAN.md`. Target: MultiversalTale 0.2.0.

Marks: **[owner, N]** is decision N of the plan. **[call]** is a proposal that can be changed. **[test]** must be
proven in game first. Hytale facts come from reading the 0.8.3 server source and game files. None of them has been run.

## Goal

One data file describes a place: its air, pressure, temperature, gravity, sunlight, day and sky. The first place is the
Moon. A player can go there and can always come back.

It fails if a player can be stuck there, if one bad file stops another place, or if a number has no source.

## First version and later

| First version | Later, each with its own design |
|---|---|
| Place sheets, read from files and from addons | Mars and the rest of the solar system |
| The Moon as a lasting world, with its own ground and sky | Craters, Moon ores, the Earth in the Moon's sky |
| Travel from a page or command, and the way back | Rockets, ships, star map, space stations |
| No air, higher jumps, softer landings, long days | Rooms that hold air, suits |
| Pressure, heat, cold and radiation shown as facts | The same four as dangers, by race |
| | Orbits, eclipses, seasons |

## The place sheet

Our own sheets are inside the mod. Admins change them with a file of the same name in the mod's `places/` folder, which
only needs the fields that differ. Addons register theirs through the API.

```json
{
  "id": "multiversaltale:moon",
  "name": "multiversaltale.places.moon.name",
  "world": { "terrain": "MT_Moon", "weather": "MT_Moon_Sky" },
  "gravity":        { "value": 1.62, "unit": "m/s2", "source": "nssdc-moon" },
  "pressure":       { "value": 3e-10, "unit": "Pa", "source": "nssdc-moon", "note": "night value" },
  "air":            { "unknown": "The source gives no shares and calls the mix poorly known" },
  "temperatureMin": { "value": 95, "unit": "K", "source": "nssdc-moon", "note": "equator" },
  "temperatureMax": { "value": 390, "unit": "K", "source": "nssdc-moon", "note": "equator" },
  "sunlight":       { "value": 1361.0, "unit": "W/m2", "source": "nssdc-moon" },
  "dayLength":      { "value": 29.53, "unit": "earth days", "source": "nssdc-moon", "note": "sunrise to sunrise" },
  "radiation":      { "unknown": "Measured, but no source we may ship was found yet" },
  "sources": {
    "nssdc-moon": { "url": "https://nssdc.gsfc.nasa.gov/planetary/factsheet/moonfact.html", "checked": "2026-12-24" }
  }
}
```

- **A value is a number with a unit and a source, or it is unknown with a reason.** A missing field counts as unknown.
- **Unknown is never zero.** The page says "Unknown", and the world keeps Hytale's normal behaviour for that field.
- An admin's changed number is shown as "set by this server", not under the original source.
- "Can I breathe here?" is worked out, not typed in. Below 6.3 kPa, where body fluids boil, nobody can breathe whatever
  the mix is. That settles the Moon even though its mix is unknown. Above it, the oxygen limits in
  `research/science/breathing.md` decide.
- Gravity is kept as written and compared with 9.80665 m/s2 only when used, so it never drifts by rounding.
- Later rooms, stations and orbits read the same sheet. An orbit is one more optional block in it.

**Unknown fields are kept and logged.** Approved by the lead on 2026-12-24, with changes that are written in here. Today one unknown field switches the whole place off.

- The place works as if the field were not there. The log and the admins' list name it: "gravty is not a field we know. It is kept but does
  nothing". So a typing mistake is still seen.
- This counts at every level: the sheet, `world`, `orbit`, a value, a source and a body.
- Other mods read it with `places().get(id).extra("mymod:tier")`, as JSON text. Addons write their fields as `modId:name`. Names
  without a mod are ours, so a later field of ours never meets one of theirs.
- **Still an error:** a known field with a wrong value, a required one that is missing, and a known field where it does not belong, such as
  `gravity` in a file with `"place": false`.

## One broken place never stops the others

| Problem | What happens |
|---|---|
| A file cannot be read, or a field is wrong | That place is off, with the file, field and reason in the log and on the page. The rest load |
| An admin's file is wrong | The original sheet is used, and admins are told |
| Two addons use the same id | ControlCore's clash rule through its `AddonTable`: higher priority wins, then mod id. Admins see both names |
| The world cannot be created or loaded | That place shows "Unavailable". Its files are not touched |
| A place is removed or switched off with people in it | They are sent back first. The world's files stay |

Hytale already loads each saved world on its own and only logs one that fails.

## The world

- One lasting world per place, `multiversaltale_moon`, made with `Universe.makeWorld` the first time someone travels
  there. After that Hytale loads it at every start, like any other world.
- Two players arriving first at the same moment share one creation. Hytale throws an error on the second otherwise.
- Hytale's instances are not used. They are copies made for a visit, and a Moon base has to stay.
- The world lists MultiversalTale as required, so without the mod Hytale leaves it unloaded instead of damaging it.
- Day length, jump numbers and the respawn rule live in Hytale's own per-world rules (`GameplayConfig` and
  `MovementConfig`). We fill them from the sheet when the server starts **[test]**.
- **Ground:** our own terrain file. Low grey hills from Hytale's basalt and stone, no water, plants or creatures.
- **Sky:** our own weather file. Black with stars day and night, no clouds. Whether stars show by day is **[test]**.

## Day length

A Moon day is 29.53 Earth days. A Hytale day is 48 real minutes.

| Setting **[owner, 10]** | Rule **[call]** | One Moon day |
|---|---|---|
| Real | 29.53 Hytale days | 23.6 real hours |
| Balanced (default) | square root of that: 5.43 Hytale days | 4.3 real hours |
| Off | Hytale's day | 48 real minutes |

The square root keeps the order of the planets and works for all of them. Day and night are equal halves on the Moon.

## Gravity: what it can and cannot do

**Hytale 0.8.3 has no gravity setting for a world or a player.** The pull is a fixed 32 blocks/s2 in the server code, and
the player's own fall is worked out by their game, not by the server. So we cannot promise real Moon falling.

| Part | Can we? |
|---|---|
| Jump height | Yes, through the world's movement rules |
| Damage from landing | Yes, through the same rules |
| Slow, floating fall for players | **Not known.** No setting for it was found |
| Dropped items and falling blocks | Probably, with our own code after Hytale's **[test]** |
| Creatures | Not per world. Their pull is set per kind of creature |
| Arrows and other shots | Not per world. Their pull is set per kind of shot |

At 0.165 of normal pull, ignoring air drag:

| | Normal | Real Moon | What we can promise |
|---|---|---|---|
| Jump height | 2.2 blocks | 13.2 blocks | 13.2 blocks |
| Time in the air | 0.74 s | 4.5 s | 1.8 s |

The jump must never ship without the landing change. A 13-block jump lands at 29 blocks/s, and Hytale starts hurting
at 21, so every full jump would cost about 31% of the player's health. The limit moves from 21 to 51.7.
The two limits for rolling out of a fall (25 and 31) must move by the same factor, or a roll would stop helping.

HelixCore resets movement to the world's rules before adding its own speed. Because our numbers are in those rules, both
work together.

**To prove in game [test]:**

1. The jump reaches about 13 blocks and does not hurt.
2. Whether `Mass`, `DragCoefficient` or a small upward push every tick slows a player's fall without shaking. A real Moon
   fall takes 2.46 times as long. The engine notes ask for "at least three times", which is more than the real Moon, so
   the pass mark here is 2.2 to 2.7 times.
3. Items and falling blocks slowed by our own code.
4. Leaving the Moon puts everything back to normal, also after a disconnect.

If test 2 fails, the page says "Higher jumps, normal falling" instead of claiming Moon gravity.
If it passes, the jump speed and landing limits stay Hytale's own: a weaker pull already gives the 13.2 blocks, and both
together would give 80.

## Air

- Hytale asks "can this player breathe?" through `BreathingCheckEvent`. We answer no when the place has no breathable
  air. Hytale then empties its own breath bar and deals 20 damage a second once it is empty.
- Hytale asks only when the block or liquid at the player's head changes. So we also ask on arrival, or a player could
  land on the Moon and keep breathing.
- We only ever change a yes to a no, and never for creative or protected players. In a liquid we do not answer at all:
  there HelixCore turns a no into a yes for races that breathe water. So the order of the two mods does not matter.
- One function answers "what is the air at this spot?". Today it returns the place's air. Rooms will answer first later,
  and ask again when a door opens.
- **There is no suit yet, so with this on the Moon can only be visited for as long as one breath lasts.** See decision 2.

## Travel and the way back

**Going**

1. Check the right to travel, that the place is available, and that the player is not already travelling.
2. Create or load the world. After 30 seconds travel stops waiting, tells the player why, and leaves them where they are
   **[call]**. See "A world that never finishes opening".
3. Find a safe spot: solid ground with two free blocks above it.
4. Save the return point. If it cannot be saved, the trip does not start.
5. Teleport, then apply air.

**A world that never finishes opening.** Only the player's wait ends, not the opening.

- No second opening starts while one runs, because two could touch the same folder.
- The next traveller joins the running one, with 30 seconds of their own.
- If it finishes late, nobody is moved. The place is simply ready for the next trip.
- If it never finishes, the place shows "Still opening" and every trip there ends after 30 seconds, until a restart.
- Nothing is saved or changed for the player before the world is ready, so a logout or restart while waiting is harmless.

**Coming back** goes to the first of these that works: the saved point; a safe spot near it; that world's spawn; the
main world's spawn.

- The return point is where the player left an ordinary world. Going from the Moon to Mars later does not replace it.
- Coming back is free, needs no permission, and works when the place's sheet is broken or switched off.
- It is erased only after the player has arrived in an ordinary world, by our way back or by any other teleport.

**Not during a fight.** `/places go`, `/places back` and their buttons are refused while the player is in combat, and say
so: "You are in a fight. Try again in a few seconds." One admin setting, off by default, allows all of them.

- A fight is a hit given to or taken from another player or a creature. Choking and falling are not a fight, so a player
  out of air on the Moon can always leave.
- **We ask ControlCore.** The lead is asking for "in combat" in its 0.23.0 API, counting only damage with an attacker.
- Hytale's own mark is not enough. `DamageDataComponent.getLastCombatAction()` is set for every kind of damage.
- Fallback, only if ControlCore cannot offer it: one small damage listener of our own that notes the time of damage with an
  attacker (`Damage.EntitySource`), with the world's `OutOfCombatDelaySeconds` (5 seconds unless a file changes it).
- Being sent back because a place closes, or after death, is never refused.

**Players who were offline when their place went away.** When a player joins, still has a return point, and the world
Hytale picked is not an available place, we use the list above, starting with the saved point.

- `PlayerConnectEvent` allows this: it fires before the player enters a world, and its world can be changed.
- When the old world is missing, Hytale has already dropped the player's position and picked the main world. We set both
  the world and the position. If the place is only switched off, its world still exists and Hytale would put the player
  back in it, so the position must be replaced there too.
- The point is erased after the player has arrived, so a lost connection while joining does not lose it.
- If no way back is found within 10 seconds, the join goes on in the world Hytale picked. The point is kept, and the next
  join tries again.
- The same rule covers players who are online when Hytale removes a place's world or it crashes
  (`DrainPlayerFromWorldEvent`).

| What goes wrong | Result |
|---|---|
| Death on the Moon | **Respawn at the return point.** Hytale's default is to respawn in the same world, which without air would kill the player again and again |
| Logging out there, or a restart | They come back on the Moon, and the way back still works |
| The Moon is removed, switched off or missing when they join | They join at their return point, then the rest of the list |
| The mod is removed | Hytale puts them in the main world and forgets the old position. The Moon's files stay |
| The teleport fails halfway | Hytale takes the player out of the old world before adding them to the new one. What they see is **[test]** |

Beds on the Moon do not change the respawn until rooms hold air.

## Screens, commands and API

Everything on screen has an API, and every command has a screen.

| Screen: Places | Command | API |
|---|---|---|
| List, with "Unavailable" and why | `/places` | `places().list()` |
| Facts of a place, with unknowns, and the credit to each source | `/places info <place>` | `places().get(id)` |
| Travel, with a warning about air | `/places go <place>` | `places().travel(player, id)` |
| Return | `/places back` | `places().goBack(player)` |
| Admin: problems, reload | `/places reload` | `places().problems()`, `reload()` |

- Addons add places with `places().register(modId, priority, sheet)`. It opens with ControlCore 0.23.0. See "Places from addons".
- **None of `places()` is in the public API yet.** The page and the commands work, but no other mod can call them.
- Events: `PlaceEntering` (can be cancelled), `PlaceEntered`, `PlaceLeft`.
- The realism level, the air switch and the travel right are ControlCore settings, so they show in its panel.
- Texts in the same languages as ControlCore.

### Places from addons

Approved by the lead on 2026-12-24, with changes that are written in here.

- `sheet` is the same JSON text as a file, so there is one reader and one set of checks. A wrong sheet is refused with the field and the
  reason, and touches no other place.
- Built as: `places().reload(player)` checks the player's right, like the button. Which mod wins an id is decided here and
  not in ControlCore's AddonTable, because the owner of a saved world goes before priority; clashes show in`problems()`.
  Ids starting with `multiversaltale` are refused.
- Terrain and weather come from the addon's own asset pack. If one is missing, the place stays closed, as for ours.
- Addons register in their setup, before Hytale opens saved worlds. One registered later works from then on.
- An admin's file for it is `places/<mod>.<name>.json`. Files without a place are reported only after all mods have started.
- **Two ids can give one world name:** `a_b:c` and `a:b_c` are both `a_b_c`. Today this would stop every place from loading.
  - **The id a world was made for keeps it.** The other place is off with the reason, also when its mod sorts first and was added later. So nobody
    takes over a world with everything built in it.
  - The id is in a small file in the world's folder, written before Hytale makes the world. It moves with the folder and goes when the world is
    deleted. A folder with nothing but this file is a world that was never finished, and its id may make it.
  - The alphabet decides only while no world exists.
  - If the file is missing or cannot be read, neither place opens, and admins see why. The check at server start does the same, before Hytale
    opens the saved world.
- **Two ids cannot give one permission:** a place id has no dots (small letters, digits and `_` only), so
  `a.b:c` is refused as a wrong sheet and no second check is needed.
- If the addon leaves, players there are sent back as for any closed place. The world's files stay.

### Trips started by a block or an item

Approved by the lead on 2026-12-24, with changes that are written in here. An addon's block or item calls `places().travel(player, id)`, and `places().goBack(player)` for the
way home. The class `Travel` already checks the permission, fights, being stranded and the pause between trips. It also finds the safe
spot, saves the return point before the move and stops after 30 seconds. **Two things are missing:**

1. **It is not public.** See above.
2. **The question about dangers is asked by the Places page, not by `Travel`.** A direct call would skip it. It moves to one place that the
   page, the command and the API all go through.

- The call gives back how the trip ended, with one new answer: `ASKED`. The player has read the question and has 30 seconds to try again.
- **Standing in a portal is not an answer.** A portal may call every tick, so a second call counts only after 1 second without any. The
  player has to step out and in again. The thrusters have the same rule.
- We tell the player the reason in their language. The same text is not repeated within 5 seconds.
- An addon cannot switch a check off.
- Built as: the reason, and the waiting line, are sent to the chat; arriving says nothing. The page and the command
  ask by the same rule as a portal, so a click counts only after 1 second without one.
- **Permission:** travel is for admins only at first, so an addon's portal would refuse everybody else. A second permission for one place,
  `ofatech.multiversaltale.travel.<mod>.<name>`, lets a server open that place without opening the Moon. Nobody has it by default. The Places
  page shows admins which permission each place needs, so they can help a player who was refused.

## With and without the other mods

- **ControlCore** is required, and is the only one of our mods in the manifest. The others connect through its links.
- **Shared materials** come in a later stage. The Moon uses only Hytale's own blocks, so it does not need them.
- **HelixCore** missing: everyone uses human limits. Present: races can change them later through a link.
- **TechnicalCore** missing: travel uses the page. Present: rockets and air machines come later and call the same API.

## Build order

| Step | ControlCore |
|---|---|
| 1. Sheet reader, checks, the Moon's sheet, and the jump, landing and day numbers. No game needed | 0.22.2 |
| 2. In-game tests with throwaway code (`spikes/moon-tests/PLAN.md`): world rules filled from the sheet, the four gravity tests, stars by day, the failed teleport. Needs the lead's go-ahead for the server | 0.22.2 |
| 3. The world, its ground and sky | 0.22.2 |
| 4. Air, jump and landing | 0.22.2 |
| 5. Places page with list and facts, `/places`, `/places info`, `/places reload`, their API and texts | 0.22.2 |
| 6. Return points with `saves()`, then travel, respawn, `/places go` and `/places back` | **0.23.0** |
| 7. Open to addons, one commit each: a. unknown fields are kept; b. dangers by id and `dangers().register`; c. `places()` in the API with `register`; d. trips for blocks and items; e. zones | **0.23.0** |

**When step 7 comes** (approved): a to d after step 2 of the orbits design and before its step 3. The orbits' step 5 shows sheets and
dangers to other mods, so a and b must be done by then. Zones (e) come after the orbits' step 5.

Nothing is released before step 6, because a place without a safe way back must not ship. MultiversalTale 0.2.0 therefore
requires ControlCore 0.23.0. Only steps 6 and 7 touch `saves()`, `AddonTable` and "in combat".

## Tests

- **Sheets:** each wrong field alone; unknown stays unknown; an admin's partial file; one bad file among good ones; every
  shipped number has a source.
- **Unknown fields:** at every level; in an admin's file; read back by another mod; a known field in the wrong place is still refused.
- **Places from addons:** a wrong sheet beside a good one; two mods with one id; taken out with people inside; an
  admin's file for it.
- **Two ids with one world name:** no world yet; the mod that sorts first added after the world exists; the saved id missing or damaged, at start and
  later; a world that was never finished. An id with a dot.
- **Trips from a block:** every refusal of the page; the question asked, answered, and not answered by standing still; the permission for one
  place does not open another, and nobody has it by default; admins see its name on the page and others do not.
- **Numbers:** jump, landing limit and day length for the three settings.
- **Air:** Moon, normal air, unknown air, water, protected player.
- **Way back:** every step of the list failing in turn; a save that fails; two trips at once; Moon to another place and
  back; place removed with people in it.
- **Waiting:** a world that never opens; one that opens after the limit moves nobody; a second traveller starts no second
  opening; a logout while waiting.
- **Fights:** refused after a hit given and after a hit taken; allowed after the delay; allowed while choking or after a
  fall; allowed with the admin setting; a closing place still sends a fighting player back.
- **Joining after the place went away:** removed, switched off and missing, each with a saved point; the point's own world
  gone too; no saved point; place still available, so nothing changes; connection lost while joining, then joining again.
- **On a server, after the lead allows it:** go, die, log out, restart, return; the mod removed and put back.

## Open facts

- **NASA: decided by the lead on 2026-12-24.** The plain numbers may ship, with credit. We use no logo, copy no text or
  whole table, and imply no endorsement. The credit is on the Places page, where players see it, and in the README. The
  fact sheet states no terms of its own. NASA's
  [media guidelines](https://www.nasa.gov/nasa-brand-center/images-and-media/) allow factual use with credit, but do not
  name tables of numbers.
- **Zhang 2020 is not shipped, agreed by the lead.** It is CC BY-NC 4.0, and non-commercial only does not fit our MIT
  licence. Radiation stays unknown until another source is found.
- The fact sheet divides by 9.80 for Earth and we use 9.80665. Both give 0.165.
- Moon pressure is a night value. No daytime value was found.

## Decisions, all accepted as recommended

1. **Who can travel before rockets exist?** Recommendation: admins only at first, with a permission to open it to
   everyone. A free trip for all would spoil rockets later.
2. **Is the lack of air deadly before suits exist?** Recommendation: build it, but ship it switched off until a suit or an
   air room exists. The page says "No air here. Danger is off on this server".
3. **Day length on Balanced.** Recommendation: the square root rule, so a Moon day lasts 4.3 real hours.
4. **Gravity on Balanced.** Recommendation: the real number, so 13-block jumps. Off gives normal jumps.
5. **If slow falling cannot be done:** ship higher jumps with normal falling, or wait? Recommendation: ship it and say so
   on the page.
6. **Death on the Moon.** Recommendation: respawn at the return point, with the server's normal item loss.
7. **Look of the ground.** Recommendation: plain grey hills first. Craters come after, once we have tried Hytale's terrain
   tools.
