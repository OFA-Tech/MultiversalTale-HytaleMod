# The rest of the solar system

Status: approved by the owner with the recommendations below, 2026-12-25. Built: facts for every body and the worlds
Titan, Europa, Callisto, Mercury and Io. Not seen in game. The text below is as proposed.
The jump described as missing under "Read first" has been connected since.

Owner decisions 8 (the whole real solar system) and 21 (sourced values, else unknown).

## Read first: our places have no low-gravity jump

`PlaceRules.speedScale()` works out the jump and landing numbers, but only its tests use it. No code gives it to the game.
On the Moon and on Mars a player jumps as on Earth. Step 4 of the places design ("Air, jump and landing") got the air only.

This is wrong today in `CHANGELOG.md` ("its jump, landing and day numbers"), in the Mars design ("jumps about 5.7
blocks") and in the in-game row that expects 5.7 blocks. Gravity is what makes most of these worlds differ, so fix it
before any new world. It is not part of this design and nothing was changed.

## Approaches

1. **Facts for every body, worlds for a few (recommended).** Cheap, honest, and a world is added when it has something
   of its own to do.
2. A world for every solid body. Twelve grounds and skies, many of which would play the same: grey or white, no air,
   cold.
3. Facts only. No new play.

## Which bodies

"Facts only" means a sheet with `"place": false`, as Sun, Phobos and Deimos have today.

| Body | Proposal | What a player can do there |
|---|---|---|
| Sun | facts only | Read the facts and see it. No ground, no visit |
| Jupiter, Saturn, Uranus, Neptune | facts only | The same. No surface is invented. Visiting by ship or a high platform is for later |
| Venus | facts only for now | See "Venus" below |
| Titan | world | Walk in thick, cold, unbreathable air under an orange haze |
| Mercury | world | The Moon's rules with much stronger sun and a very long day |
| Europa | world | Ice ground, Jupiter's radiation |
| Io | world | Sulfur and lava ground, Jupiter's radiation |
| Ganymede, Callisto, Ceres, Enceladus, Triton, Pluto | world, later | Ice and rock. Callisto is the calm base near Jupiter |
| Titania and other moons and dwarf planets | facts only, later | Too little known that would play differently |

## Values

NASA and JPL only. "Unknown" means this pass found no usable value, not that none exists. "Derived" is our arithmetic
from a sourced value, and the sheet says so in `note`.

Planets:

| | Radius km | Gravity m/s2 | Sunlight W/m2 | Distance 10^6 km | Year, days | Day (sunrise to sunrise), h | Tilt, degrees | Surface pressure | Temperature |
|---|---|---|---|---|---|---|---|---|---|
| Mercury | 2440.5 | 3.70 | 9082.7 | 57.909 | 87.969 | 4222.6 | 0.034 | under 5e-10 Pa | -180 to 430 C |
| Venus | 6051.8 | 8.87 | 2601.3 (above the clouds) | 108.210 | 224.701 | 2802.0 (turns backwards) | 177.36 | 92 bar | 464 C |
| Jupiter | 71492 | 25.92 at 1 bar | 50.26 | 778.479 | 4332.589 | 9.9259 | 3.13 | no surface | 165 K at 1 bar |
| Saturn | 60268 | 11.19 at 1 bar | 14.82 | 1432.041 | 10755.699 | 10.656 | 26.73 | no surface | 134 K at 1 bar |
| Uranus | 25559 | 9.01 at 1 bar | 3.69 | 2867.043 | 30685.4 | 17.24 (backwards) | 97.77 | no surface | 76 K at 1 bar |
| Neptune | 24764 | 11.27 at 1 bar | 1.508 | 4514.953 | 60189 | 16.11 | 28.32 | no surface | 72 K at 1 bar |
| Pluto | 1188 | 0.62 | 0.873 | 5869.656 | 90560 | 153.28 (backwards) | 119.51 | about 1.3 Pa | 24 to 38 K (another NASA page says 33 to 47 K) |

The Sun: radius 695700 km, gravity 274.0, effective temperature 5772 K.

Sources: `https://nssdc.gsfc.nasa.gov/planetary/factsheet/<name>fact.html`; Mercury's temperature range:
`https://science.nasa.gov/mercury/facts/`.

Moons and Ceres. Radius and GM from `https://ssd.jpl.nasa.gov/sats/phys_par/`, distance and period from
`https://ssd.jpl.nasa.gov/sats/elem/`, gravity derived as GM / radius². Ceres from
`https://ssd-api.jpl.nasa.gov/sbdb.api?sstr=Ceres&phys-par=1` and the NSSDC asteroid table (2.768 AU, 4.60 years).

| | Around | Radius km | Gravity m/s2 | Distance km | Period, days | Air | Temperature | Radiation |
|---|---|---|---|---|---|---|---|---|
| Io | Jupiter | 1821.5 | 1.80 | 421800 | 1.762732 | thin, sulfur dioxide | unknown | unknown |
| Europa | Jupiter | 1560.8 | 1.31 | 671100 | 3.525463 | thin, oxygen | unknown | unknown |
| Ganymede | Jupiter | 2631.2 | 1.43 | 1070400 | 7.155588 | thin, oxygen | 90 to 160 K by day | unknown |
| Callisto | Jupiter | 2410.3 | 1.24 | 1882700 | 16.690440 | thin, carbon dioxide | unknown | unknown |
| Enceladus | Saturn | 252.1 | 0.11 | 238400 | 1.370218 | unknown | about -201 C | unknown |
| Titan | Saturn | 2574.8 | 1.35 | 1221900 | 15.945448 | about 1.6 times Earth's pressure; about 95% nitrogen, 5% methane | -179 C | unknown |
| Titania | Uranus | 788.9 | 0.36 | 436298 | 8.705869 | unknown | unknown | unknown |
| Triton | Neptune | 1352.6 | 0.78 | 354800 | 5.8792 (backwards) | thin, nitrogen | -235 C | unknown |
| Ceres | Sun | 469.7 | 0.28 | 2.768 AU | 4.60 years; day 9.074 h | very thin | unknown | unknown |

Sources for air and temperature: the `facts` pages under `science.nasa.gov` for Ganymede, Titan, Io, Europa, Callisto,
Triton and Ceres; `https://science.nasa.gov/saturn/moons/enceladus/`. Callisto's radiation is unknown: the data set
first named here (`callisto-orb-all`) is the moon's orbit and measured none (lead, 2026-12-25).

For moons that always face their planet we would take the day as the orbit period, written as a `rule`.

Where the sheet has no field for something that matters: Venus' acid clouds, Titan's lakes and rain of methane, Io's
volcanoes, the oceans under the ice, backwards turning. They stay in the description text and in `note`. A facts-only
sheet also has no field for gravity, temperature or pressure (only radius, tilt, orbit and seasons), so the giants' row
above would mostly not be shown. Smallest step: let facts-only sheets carry those values, shown and never acted on.

## What the code cannot do yet

| Gap | Today | Smallest honest solution | Stays out |
|---|---|---|---|
| Low gravity | No jump change at all (above) | Apply `speedScale` to our worlds, together with the floating settings that already change the same numbers. Cap the jump: without one, Enceladus gives about 190 blocks and Ceres about 76 | Slow falling: the player's own game works out the fall |
| Temperature in thick air | With air at 6266 Pa or more we say nothing, so Titan at -179 C is harmless | The thin-air rule of Mars (day value in the sun, night value otherwise) also for air nobody can breathe, outside the main world | Wind chill, how fast thick air takes heat |
| Unknown pressure | No pressure danger, and the vacuum rules do not start | On airless moons write a `rule` value, as open space does ("almost none, we count it as none") | |
| Unknown night temperature | With no air, shade and night are at least as cold as the sunlit side (lead, 2026-12-25); never hot. With no sunlight value, nothing | Leave it unknown on the facts page. The sunlit side is still worked out from the sunlight | A guessed number |
| Too much pressure, heat a suit does not stop | No upper pressure limit, and the basic suit covers all heat | Nothing now; Venus stays facts only | Armoured suits, crushing |
| Very long days | Already work. Balanced takes the square root: Mercury about 11 h of play, Venus about 9 h. Real gives 176 and 117 game days | Nothing. Say it on the facts page | |
| Backwards days and orbits | A period must be above zero; the sun always rises in the east | Say it in the text | Sun rising in the west |
| Planet filling the sky | A sky file has one moon slot with a size, and it moves with the night | Facts only at first. A big still Jupiter is not possible with that slot | A drawn planet in a fixed place |
| Radiation near Jupiter | The scale works up to 1000 mSv/day, the suit halves it | No code. It needs a number (owner choice 2) | Shelter under ice |

### Venus

A world would be a place where 464 C does nothing through a basic suit and 92 bar does nothing at all. That is the one
body where a world today would teach the wrong thing. Facts only until there is a suit that can fail.

## What it costs

- **A body nobody visits** costs one small sheet read at start and one line in the sky model. No world, no thread.
- **Worlds we open at start today:** we make none at start. A world is made the first time somebody travels there
  (`Travel`, `PlaceWorlds`). From then on Hytale opens it at every start, like every saved world
  (`Universe` loads every folder under `worlds`; read in Hytale's source). On a fresh server that is none of ours;
  after visits to the Moon, Mars and open space it is three.
- **Each visited world adds** one world thread at 30 ticks a second that keeps running while empty (an empty world does
  not busy-wait, but its systems still tick), its own generator cache, a folder on disk, and load time at start.
- **Not measured:** seconds at start, megabytes of memory and disk per world. No server with our worlds was run. I would
  not guess. An in-game row should record start time, memory and folder size with 0, 1 and 3 of our worlds, before we
  go past Titan.
- If it turns out too much: letting empty worlds of ours stay unloaded until travel is possible in principle
  (`Universe.loadWorld`), but Hytale loads all saved worlds itself, and `gone()` relies on that. It needs its own
  design.

## Order

1. Fix the jump for the Moon and Mars (separate from this design, lead decides when).
2. Facts-only sheets for every body above, with the small change that lets them show their values. No art, no worlds.
3. **Titan.** The most different: thick air, cold that comes from the air, orange haze. Needs the temperature rule.
4. **Europa** with Callisto. Ice ground, one set of textures for both.
5. **Mercury.** Almost the Moon's code and ground; strong heat by day.
6. **Io.** Needs ground of its own and lava that is safe to stand next to.
7. Then, only when wanted: Ganymede, Ceres, Enceladus, Triton, Pluto.

Reused from the Moon and Mars: world creation and travel, the way back, suit and air, thin-air temperature, day length,
own black or coloured sky files, sheet checks, the facts page, the asset id test, texts in three languages. Each new
world is mostly a sheet, a ground file, a sky file and texts. Ground and sky colours can only be judged in game.

## Tests, before the code

Each shipped sheet loads and names only real asset ids; the values above are pinned; air nobody can breathe uses the
sheet's temperatures and the main world keeps its numbers; a facts-only sheet shows its values and causes no danger.

## Choices for the owner

1. **Which bodies get worlds.** Recommended: Titan, Europa, Callisto, Mercury, Io first; the others facts only until
   wanted. Titania facts only.
2. **Jupiter radiation without a NASA number.** Often quoted: Io 36, Europa 5.4, Ganymede 0.08 Sv/day, found only in a
   university course page and pages repeating it, not traced to a measurement. Recommended: keep unknown until a
   scientific paper is found; then those moons get their danger. Until then Europa and Io have no radiation, which is
   their main danger in reality.
3. **Venus.** Recommended: facts only.
4. **Gas giants.** Recommended: facts only; a visit belongs with ships.
5. **Highest jump.** Recommended: at most 20 blocks, with the facts page showing the real gravity.
6. **Long days.** Recommended: keep the square root of Balanced, no special cap.
