# Orbits, eclipses and seasons

Date: 2026-12-24. Status: **waiting for the lead's approval, no code yet.** It builds on
[places and the Moon](2026-12-24-places-and-moon-design.md) and [open space](2026-12-24-open-space-design.md).

Marks: **[owner]** is a rule already approved in `FRAMEWORK-PLAN.md`, not reopened here. **[call]** is a proposal that can be
changed. **[guess]** is read in the Hytale 0.8.3 source or its asset files and never seen in game.

## Goal

One model says where the Sun, the Earth and the Moon are. Eclipses, seasons and the Moon's own day all come from it, so they
never contradict each other **[owner]**. They are on by default, and admins can start them or switch them off **[owner]**.

It fails if an eclipse is announced and nobody can see it, if the drawn moon is not full during a lunar eclipse, if two mods
name two different seasons, or if a restart or an admin's time command breaks the calendar.

## First version and later

| First version | Later, each with its own design |
|---|---|
| Sun, Earth and Moon | Other planets and their moons (solar system sheets) |
| Solar and lunar eclipses, seen from the main world and from the Moon | Eclipses on other planets |
| Seasons that change how fast crops grow | Seasons that change the weather (planet weather, the next design) |
| Start, stop and off switches, a sky part on the Places page | Star map, moon events such as a blood moon |
| Events and questions for other mods | Bodies that move in open space |

Bodies in open space stay where they are for now. There is only one, so nothing could be seen moving, and moving it would
leave behind the players who float beside it.

## What the player sees

- **The Places page** gets a part "Sky": the season and its day, the moon, and the next eclipse of each kind, for example
  "Solar eclipse in 2 days, at noon".
- **One in-game hour before** an eclipse, everyone in the main world gets a short notice. Players can turn it off.
- **Solar eclipse:** the sky darkens at noon and the sun turns into a dark disc, for up to 2 real minutes.
- **Lunar eclipse:** the full moon turns red at midnight, for up to 1.3 real minutes.
- **On the Moon** during a lunar eclipse, the Earth covers the Sun and the daylight turns dark red.
- **A new season** is announced once, with what it does to crops.

An eclipse changes only what is seen. The server works out sunlight from the hour and offers no way to dim it **[guess]**, so
monsters and crops do not react. Other mods can react through the events below.

## The model

Everything is worked out from one number, the time, and nothing is added up from tick to tick. So a restart, a skipped night
or an admin's `/time` can never make it drift. Setting the time back sets the sky back.

**The clock** is the main world's own game time. Time passes there as Hytale does it: sleeping skips the night, and an empty
server or a paused clock stands still. Every fourth Hytale year has 366 days, which would shift Hytale's moon by a night. The
model stands still on that one day, so both stay together **[call]**.

**Sizes and angles are real.** From the NASA fact sheets for the [Sun](https://nssdc.gsfc.nasa.gov/planetary/factsheet/sunfact.html),
the [Earth](https://nssdc.gsfc.nasa.gov/planetary/factsheet/earthfact.html) and the
[Moon](https://nssdc.gsfc.nasa.gov/planetary/factsheet/moonfact.html), all opened on 2026-12-24:

| Value | Number |
|---|---|
| Earth's distance from the Sun | 149.598 million km |
| Moon's distance from the Earth | 0.3844 million km |
| Radius of the Sun, Earth, Moon | 695,700 km, 6,378.1 km, 1,738.1 km |
| Tilt of the Moon's orbit | 5.145 degrees |
| Tilt of the Earth's axis | 23.44 degrees |
| Earth's year, Moon's orbit, new moon to new moon | 365.256 days, 27.3217 days, 29.53 days |

Orbits are circles, and the slow turning of the Moon's orbit is left out **[call]**. So the model repeats real proportions, not
real dates.

**An eclipse** happens when the Moon is new or full and close enough to the line between Sun and Earth. "Close enough" follows
from the sizes above: 1.474 degrees for a solar one and 0.946 for a lunar one, 0.428 if the whole Moon is dark. The
main world stands for the whole Earth, so an eclipse that touches the Earth anywhere counts there **[call]**. At a single spot on
the real Earth, solar eclipses are much rarer.

### How long a month and a year last

| Setting | Month | Year | Season |
|---|---|---|---|
| Real | 29.53 days (23.6 real hours) | 365.256 days (12 real days) | 91.3 days |
| **Balanced (default)** | **5 days (4 real hours)** | **18 days (14.4 real hours)** | **4.5 days (3.6 real hours)** |
| Off | Hytale's own sky | none | none, no eclipses either |

Real hours assume Hytale's day of 48 minutes and a clock that never stops.

**Why 5 days.** Hytale's moon has five pictures, one a night, starting with the full moon. All 85 of its normal weather files
use them. With a month of 5 days, the model's full moon falls at midnight in the night Hytale draws it full. Half a month
later it is noon. So on Balanced **every solar eclipse is at noon and every lunar one at midnight**, where they can be seen.

**Why 18 days.** The square root rule used elsewhere gives 19.1, which leaves gaps of up to 68 hours without a solar eclipse.
I worked out several lengths:

| Month and year | Solar, on average | Longest wait | Lunar, on average | Longest wait | Hour |
|---|---|---|---|---|---|
| Real | 128 h | 165 h | 201 h | 449 h | any |
| 5.43 and 19.1 days, both by square root | 23.5 h | 30 h | 37 h | 100 h | any, so some are never seen |
| 5 and 19.1 days | 21.6 h | 68 h | 34 h | 76 h | noon, midnight |
| **5 and 18 days** | **18 h** | **28 h** | **36 h** | **36 h** | **noon, midnight** |

All waits are real hours. The 5 and 18 day sky repeats every 72 hours, with four solar and two lunar eclipses, and the Moon goes
fully dark in both lunar ones. That depends on where the Moon's orbit crosses the Earth's, which is one fixed number in the
code and is tested.

**What stays wrong.** Hytale's pictures go from full to new in five steps and jump back to full. The real moon needs half a
month to wane and half to grow. So on Balanced the picture is right around the full moon and wrong on some other nights. On
Real the pictures do not match the model at all, because they still change every night. During an eclipse our own sky is
shown, so the moon is right then on both settings.

If a server has changed Hytale's number of moon pictures, the model keeps its 5 days, and the log says that the pictures no longer match.

## The Moon's own day

The Moon always shows the Earth the same side, so one Moon day is exactly one month. Two things follow:

- **On Balanced a Moon day becomes 5 Hytale days instead of the approved 5.43,** so 4 real hours instead of 4.3. Otherwise the
  Moon's noon and the full moon would slowly drift apart. Real stays 29.53 days.
- **The Moon's clock follows the model.** Our Moon base lies on the side that faces the Earth, so it has noon at full moon.
  A lunar eclipse then darkens the Moon exactly at its noon.

**This also closes a gap in what is built.** `PlaceRules` works out the length of a day, but nothing uses the result yet, so
today a Moon day lasts as long as a normal one. Hytale has a setting for it in each world's configuration, and we set it there.
Once a minute, the Moon's time is compared with the model and corrected if it is more than a few seconds off. If an admin sets
the time in the Moon's world, it is therefore set back; the time has to be changed in the main world. The log says so once.

A place without an orbit keeps its own clock and only gets its day length.

## Eclipses in Hytale

Hytale sends the hour and the number of moon pictures to the game, not the picture itself, so the server cannot change the moon
directly. But weather files set the colours and sizes of the sun, the moon, the sky and the stars, and which moon is drawn. So an
eclipse is a weather of ours, and there are three: `MT_Solar_Eclipse`, `MT_Lunar_Eclipse` and `MT_Moon_Eclipse`.

- It is set for the whole world while the eclipse lasts. Hytale fades over 10 seconds on its own.
- **Afterwards** the world goes back to the weather in its saved configuration, which is where Hytale's own weather command
  keeps a fixed weather. We never write to that, so after a crash the normal weather is simply back.
- **If something else changes the weather** during an eclipse, such as an admin or Hytale's own events, theirs wins and we do
  not touch it again.
- **If a fixed weather is already set** when an eclipse begins, we leave it. The eclipse still counts, and the notice says that
  it is hidden.
- Rain stops for those two minutes, because a world has only one weather.

## Seasons

- The year starts in spring on day 0 of the world, followed by summer, autumn and winter, a quarter of the year each. The main
  world counts as the northern half.
- **A place has seasons if its sheet gives a tilt towards the Sun of 10 degrees or more** **[call]**. The Moon has none. Its
  sheet's 6.68 degrees are measured against its orbit around the Earth, so they are not used.
- Hytale has no axis tilt, so days do not get longer or shorter.

**Crops** **[call, all four are game rules]**:

| Season | Growth | |
|---|---|---|
| Spring | 1.25 times | |
| Summer | 1 | as today |
| Autumn | 1 | as today |
| Winter | 0.5 times | never zero, so nobody loses a harvest |

- This counts only under the open sky. A crop with a roof over it grows as always, so a greenhouse is the way through winter.
- Admins can set each number from 0.1 to 5.
- **How:** 75 crop files share the same three growth rules, water, fertiliser and light. Hytale multiplies them **[guess]**.
  We put our own rule around the one for light: it asks the original first and then applies the season. So no crop file is
  changed, and crops from other mods that use the light rule follow the seasons too. If another mod replaces that rule after
  us, seasons stop changing crops, and the log says so.
- **Known limit:** Hytale works out growth in one go when an area loads again, with the season of that moment. A field left in
  summer and visited in winter grew at winter speed the whole time. The other way round it gains.

## With HelixCore, and without it

HelixCore already has a calendar: named seasons with a number of days, counted from day 0 of the world. It is empty unless a
server's pack fills it. Race powers can depend on it.

**Two mods must not name two seasons.** Proposal **[call]**:

1. If HelixCore has a calendar, somebody wrote it for this server. **It decides the season in the main world,** and ours follows
   by name. A name we do not know leaves the crops as they are.
2. If it has none, **HelixCore asks us,** and its powers work with our seasons without a pack.
3. Eclipses always follow the orbits. A HelixCore calendar with another length of year does not move them.

This needs a small change in HelixCore, which is the lead's to pass on: read our season when its own calendar is empty, and let us
read its calendar. Until then, both mods work by themselves, and only servers with a HelixCore calendar could see two seasons.
Without HelixCore nothing is missing. TechnicalCore is not needed.

## The sheet

An orbit is one optional block **[owner]**. The Earth gets its first sheet for this. It describes the main world and is not a
place to travel to.

```json
"orbit": {
  "around": "multiversaltale:earth",
  "distance": { "value": 384400, "unit": "km", "source": "nssdc-moon" },
  "period":   { "value": 27.3217, "unit": "earth days", "source": "nssdc-moon" },
  "tilt":     { "value": 5.145, "unit": "degrees", "source": "nssdc-moon" },
  "facesParent": true
},
"radius":   { "value": 1738.1, "unit": "km", "source": "nssdc-moon" },
"axisTilt": { "unknown": "The source measures it against its orbit around the Earth, not towards the Sun" }
```

- Each value needs a source or a reason why it is unknown, as everywhere else. With a value unknown, whatever needs it is
  left out. Nothing is guessed.
- A broken orbit block loses the orbit, not the place. Two bodies that circle each other are refused with a clear message.
- The 5 and 18 days are game rules in the code, not in the sheets.
- NASA is already credited in the README and on the Places page. The Sun's fact sheet is added there.

## Commands, buttons and settings

| Command | Button on the Places page | Who |
|---|---|---|
| `/places sky` | Part "Sky" | Everyone |
| `/places eclipse start --kind=solar` | "Start" beside each kind | Admins |
| `/places eclipse stop` | "Stop" | Admins |

- **A started eclipse** lasts as long as a natural one and does not move the orbits, so the next natural one still comes when
  announced. It starts at any hour. If the sun or the moon is not up, the page says so first.
- **Stopping** also ends a natural eclipse.
- **Settings:** eclipses on or off, seasons on or off, crops follow the seasons on or off, the four crop numbers, notices on or
  off. The length of month and year follows the existing setting Real, Balanced or Off.
- Starting or changing a season by command is left out: the season follows from the time, so an admin changes the time.
- Texts and setting names are in English, Spanish and Brazilian Portuguese.

## For other mods

| What | For |
|---|---|
| `sky().season(world)` | Which season, which day of it, how many are left |
| `sky().next(kind)` | When the next eclipse is |
| `sky().now(world)` | Is there an eclipse, which kind, and how much is covered |
| Events `EclipseStarted`, `EclipseEnded`, `SeasonChanged` | Monsters, quests, race powers |

The answers come from the model without reading blocks. Events are sent outside our locks. A started eclipse is marked as such.

## What it costs

The model is a few sines. It runs once a second for the main world and once a minute for each world whose clock follows it. The
next eclipses are worked out once and kept until they are over or the time is changed; at most a few hundred new and full moons
have to be tried. The crop rule reads one kept number and the block's sky light.

## Guesses about Hytale

All of them stay in one adapter, except O2 and O3, which are asset files. The rows go into `docs/in-game-checks.md` with the code.

| # | Guess | If it is wrong |
|---|---|---|
| O1 | The first moon picture is drawn in the night after day 1, and changes at noon | Shift the month by whole days; one number |
| O2 | An eclipse weather can show a dark sun and darken the sky at noon | Darken the sky only, and use a screen effect |
| O3 | An eclipse weather can show a red full moon in any night, because all five pictures in it are the same | Use colours only |
| O4 | Setting the weather for a running world reaches every player and fades in 10 seconds | Set it for each player, and again after every teleport |
| O5 | After an eclipse the weather from the world's configuration is back | Remember the weather from before |
| O6 | A longer day set in a world's configuration works while the world runs, and is smooth | Set it before the world opens |
| O7 | Small corrections of the Moon's clock are not visible as a jump | Correct only while nobody is there |
| O8 | Our growth rule can replace the one for light after Hytale has loaded its files, and again after a reload | Ship our own light rule as a file. Another pack could then replace it |
| O9 | A crop's own block reports the sky light above it | Read the block above |
| O10 | The main world's date starts at day 1 of year 1 on a new server | Nothing breaks. The first season is then another one |

## Tests, before the code

- **Model:** the same time always gives the same sky; time set back and forward; the leap day; full moon at midnight and new
  moon at noon on Balanced; four solar and two lunar eclipses in 90 days, both lunar ones full; no wait above 28 and 36 hours.
- **Against the calculation in this document:** the limits of 1.474, 0.946 and 0.428 degrees; the averages on Real.
- **Moon:** its noon is the full moon on Real and on Balanced, after a hundred months too; one correction, not many, after `/time`.
- **Eclipses:** start, end, stop by an admin; a restart in the middle; a fixed weather before it; a weather changed during it; night
  skipped by sleeping; setting switched off in the middle; Off instead of Balanced.
- **Seasons:** first and last day of each; a place with no tilt, an unknown tilt and one just below 10 degrees.
- **Crops:** each season under the sky and under a roof; the original rule is still asked; no crop ever stops; our rule replaced
  by another mod.
- **HelixCore:** no HelixCore; an empty calendar; one with our names; one with others; HelixCore unloaded while running.
- **Sheets:** missing, unknown and broken orbit; two bodies that circle each other; a parent that does not exist.
- **Rights:** start and stop by a player without them, through the command, the page and an old page.

As before, every rule is then broken on purpose once, to see that a test notices.

## Build order

1. The model and the sheet: orbits, eclipses, seasons, plain logic.
2. Day length for all places, and the Moon's clock.
3. Eclipses in the main world and on the Moon, with settings, commands and notices.
4. Seasons and crops.
5. The page, the API, the link to HelixCore, in-game checks, README and changelog.

Each step is its own commit with a strict build.

## Decisions for the lead

1. **A month of 5 days on Balanced.** Recommendation: yes. It is the only length that fits Hytale's moon and puts every eclipse
   where it can be seen. It changes the approved Moon day from 5.43 to 5 days.
2. **A year of 18 days on Balanced.** Recommendation: yes. A season is then 3.6 real hours. For longer seasons, the same idea works
   with 28 days (5.6 hours), but the wait for a lunar eclipse grows to 56 hours.
3. **Who decides the season with HelixCore.** Recommendation: its calendar if the server has written one, otherwise ours.
4. **Winter halves the growth outdoors.** Recommendation: yes, never zero, and a roof avoids it. This is a change to the normal
   world that is on by default, so the changelog says so first.
5. **Eclipses only change the sky.** Recommendation: yes. More monsters or other effects belong to other mods, through the
   events.
6. **An eclipse anywhere on Earth counts for the main world.** Recommendation: yes. For a single spot they would almost never
   happen.
7. **Bodies in open space do not move yet.** Recommendation: yes, until the solar system sheets.
