# Orbits, eclipses and seasons

Date: 2026-12-24. Status: **approved by the lead with changes, which are in this text.**
Open: how many days a month has on Balanced, and whether we show our own moon pictures, see "The moon in the sky". It builds on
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
| Sky events and season sets from addons, and the API for them | Bodies that move in open space |

Bodies in open space stay where they are for now. There is only one, so nothing could be seen moving, and moving it would
leave behind the players who float beside it.

## What the player sees

- **The Places page** gets a part "Sky": the season, its day and the days left, the phase of the moon, the next eclipse of each kind,
  for example "Solar eclipse in 2 days, at noon", and the longest wait for each kind.
- **One in-game hour before** an eclipse, everyone in the main world gets a short notice. Players can turn it off.
- **Solar eclipse:** the sky darkens at noon and the sun turns into a dark disc, for up to 2 real minutes.
- **Lunar eclipse:** the full moon turns red at midnight, for up to 1.3 real minutes.
- **On the Moon** during a lunar eclipse, the Earth covers the Sun and the daylight turns dark red.
- **A new season** is announced once, with its length and what it does to crops. The notice for winter says that crops under a
  roof keep growing as always.

An eclipse changes only what is seen. The server works out sunlight from the hour and offers no way to dim it **[guess]**, so
monsters and crops do not react. Other mods can react through the events below.

## The model

Everything is worked out from one number, the time, and nothing is added up from tick to tick. So a restart, a skipped night
or an admin's `/time` can never make it drift. Setting the time back sets the sky back.

**The clock** is the main world's own game time. Time passes there as Hytale does it: sleeping skips the night, and an empty
server or a paused clock stands still. Every fourth Hytale year has 366 days, which would shift Hytale's moon by a night. **Only the
Moon** stands still on that one day, so both stay together **[call]**. The Sun and the seasons follow the date, leap day included.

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

The year in the game is Hytale's own calendar year, 365.25 days on average **[owner]**.

Orbits are circles, and the slow turning of the Moon's orbit is left out **[call]**. So the model repeats real proportions, not
real dates.

**An eclipse** happens when the Moon is new or full and close enough to the line between Sun and Earth. "Close enough" follows
from the sizes above: 1.474 degrees for a solar one and 0.946 for a lunar one, 0.428 if the whole Moon is dark. The
main world stands for the whole Earth, so an eclipse that touches the Earth anywhere counts there **[call]**. At a single spot on
the real Earth, solar eclipses are much rarer.

### How long a month and a year last

| Setting | Month | Year | Season |
|---|---|---|---|
| Real | 29.53 days (23.6 real hours) | 365.25 days (292 real hours) **[owner]** | about 91.3 days (73 real hours) |
| **Balanced (default)** | **5 days (4 real hours)** | **365.25 days (292 real hours) [owner]** | **about 91.3 days (73 real hours)** |
| Off | Hytale's own sky | none | none, no eclipses either |

Real hours assume Hytale's day of 48 minutes and a clock that never stops.

**The year is Hytale's own date.** Each season is a quarter of the year of that date, which has 365 or 366 days, so the seasons can
never drift from the date. Day 1 of a new world is the first day of spring.

**Admins can choose a shorter year** on Balanced, from 8 to 364 whole days. It is counted from day 1 of the world, not from the date.
The page shows the longest wait for each eclipse that follows from it, worked out by the model. A few lengths, such as 10, 20 or 30
days, never have a solar eclipse. The page says that too.

**Why a month of 5 days.** Hytale's moon has five pictures, one a night, starting with the full moon. All 85 of its normal weather
files use them. With a month of 5 days, the model's full moon falls at midnight in the night Hytale draws it full. Half a month
later it is noon. So on Balanced **every solar eclipse is at noon and every lunar one at midnight**, where they can be seen.

### How often eclipses come

An eclipse needs the Sun near the line where the Moon's orbit crosses the Earth's, which is twice a year. With a month of 5 days, several
new moons fit into that time. Left alone, that gives about six solar eclipses in a row and then none for 5 real days. That is neither real nor
good to play. So Balanced has an admin setting, **"How often eclipses come"**. Both choices are **game rules**, and the page says so.

| Choice | What it does |
|---|---|
| **Often** | The crossing line turns, so the Sun meets the same crossing every 18 days |
| **Rare** | The line stands still, and only the first eclipse of each run counts |

Worked out over 400 years with their leap days, in real hours, with a month of 5 days:

| | Eclipse | Per year | Average wait | Longest wait |
|---|---|---|---|---|
| **Often** | Solar | 16.2 | 18 h | 28.8 h |
| | Lunar, all with the whole Moon dark | 8.1 | 36 h | 36.8 h |
| **Rare** | Solar | 2 | 146 h | 148 h |
| | Lunar | 2 | 146 h | 148 h |
| Real, 29.53 days | Solar | 2.3 | 128 h | 166 h |
| | Lunar | 1.4 | 202 h | 450 h |

- **The default is the owner's choice.** Until he decides it is Often. It is kept in one place.
- **Rare hides the others of a run everywhere:** no sky, no notice, no event, and not in `sky().next`. Entries of addons that start at an
  eclipse follow what is shown.
- A run belongs to one crossing. The first eclipse in it counts, whichever day the server was started on.
- **Switching the setting during an eclipse** ends it if the new choice does not have it, with the reason "over".
- The year, the date and the seasons are the same in both. The setting Real is not touched.

### The moon in the sky

What the API says must match what players see **[owner]**. Hytale has five pictures, one a night: full, gibbous, half, crescent, new, and
then full again. The growing half is missing.

**Raising the number of pictures is not the way.** Hytale takes the picture from the day of the year and starts again every new year, so with
8 or 30 pictures the moon would jump. And a monster's weight for a picture beyond the end of its list counts as 0.

**Open, with the lead: changing the pictures inside the five slots.** Every 5 game days at noon, when the moon should be below the horizon,
the players in the main world get the right pictures for the next five nights **[guess]**; also when they enter, and after a time command. Only
copies of what is sent are changed, and only for weathers with Hytale's normal five moons, 85 of 108. A weather with a moon of its own
keeps it. The pictures are ours, not Hytale's mirrored.

Then a month can have any length. It should be a whole, odd number of days, so that solar eclipses stay at noon and lunar ones at midnight. How
long it is on Balanced is one number in the model. **It stays 5 until the lead decides.** The turning of the line belongs to that number and
has to be worked out again with it.

**Without our own pictures** the month stays 5 days, and the API reports the phase of the picture that is drawn. Players then never see
a waxing crescent, a first quarter or a waxing gibbous moon.

Every answer therefore has two parts: the **drawn phase**, which is what addons should use, and the **true angle** of the model. With our own
pictures, or during an eclipse, they agree. On Real without our own pictures they do not.

If a server has changed Hytale's number of moon pictures, the model keeps its month, and the log says that the pictures no longer match.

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

An eclipse is an entry in the list of sky events below, and the same applies to every entry with a weather.

- It is set for the whole world while the eclipse lasts. Hytale fades over 10 seconds on its own.
- **Afterwards** the world goes back to the weather in its saved configuration, which is where Hytale's own weather command
  keeps a fixed weather. We never write to that, so after a crash the normal weather is simply back.
- **If something else changes the weather** during an eclipse, such as an admin or Hytale's own events, theirs wins and we do
  not touch it again.
- **If a fixed weather is already set** when an eclipse begins, we leave it. The eclipse still counts, and the notice says that
  it is hidden.
- Rain stops for those two minutes, because a world has only one weather.

## Sky events are an open list

An addon must be able to rebuild what our inspirations do, with our public API only **[owner]**. So an eclipse is not built in; it is an
entry in a list that addons and admins can add to.

```json
{
  "id": "multiversaltale:lunar_eclipse",
  "name": "multiversaltale.sky.lunar_eclipse",
  "when": "lunar_eclipse",
  "chance": 1,
  "places": ["multiversaltale:earth"],
  "minutes": 0,
  "weather": "MT_Lunar_Eclipse",
  "rank": 100,
  "warn": true
}
```

| Field | Meaning |
|---|---|
| `id` | `modId:name` |
| `name` | A key in the language files, or plain text |
| `when` | `solar_eclipse`, `lunar_eclipse`, `full_moon`, `new_moon`, `night`, or `never` for one that is only started by hand |
| `chance` | From 0 to 1, for each of those moments |
| `places` | Ids of places. The main world is `multiversaltale:earth` |
| `minutes` | Game minutes. 0 is the natural length: the eclipse itself, or the whole night |
| `weather` | A Hytale weather, or left out for an event that changes nothing in the sky |
| `rank` | Who wins if two want the same world, see below |
| `warn` | Whether players get the notice one game hour before |

- **We ship three entries:** `solar_eclipse` and `lunar_eclipse` in the main world, and `moon_eclipse` on the Moon at the moment of a
  lunar eclipse. No blood moon or anything else.
- **Chance is not rolled.** It follows from the world's seed, the event's id and the number of the night, so the next one can be announced,
  and a restart or a time set back gives the same answer.
- **Full and new moon** mean the night whose midnight is closest; if two are equally close, the later one. They work only for
  the main world. An entry that names another place with them is refused with a clear message.
- **Addons** add entries through our API. They land in ControlCore's `AddonTable`, so two mods with the same id have one winner whatever the
  loading order, and admins see the clash on the Health tab.
- **Admins** put files in the folder `sky_events`. A file with a known id changes only the fields it names; a file with a new id is a new
  event. An admin's file always wins over a mod. A broken file is reported and ignored, and the others stay.
- **Every entry can be switched off** by admins.

### Two events in one world

**One world shows one event at a time. At every moment, the winner is, in this order:**

1. the one an admin started by hand, the latest if there are several;
2. the one with the higher `rank`; eclipses have 100, and 0 is the default;
3. the one whose id comes first in the alphabet.

This depends only on the time and the entries, never on which mod loaded first or which event began first. The loser does nothing at
all: no weather, no notice and no "started" event. If it still has time left when the winner ends, it begins then. If it was already
running when the winner came, it ends with the reason "replaced".

**Planet weather uses this same rule and the same place in the code,** so a storm and an eclipse can never fight over one sky.

## Seasons

- The year starts in spring, followed by summer, autumn and winter, a quarter of the year each. The main world counts as the
  northern half.
- **A place has seasons if its sheet gives a tilt towards the Sun of 10 degrees or more** **[call]**, or names a set of seasons. The Moon
  has none. Its sheet's 6.68 degrees are measured against its orbit around the Earth, so they are not used.
- **Other normal worlds have none.** Only the main world stands for the Earth.
- Hytale has no axis tilt, so days do not get longer or shorter.

**Seasons are data too.** A set has names, an order, each season's share of the year and its crop number. Ours is the default:

```json
{
  "id": "multiversaltale:four_seasons",
  "seasons": [
    { "id": "spring", "name": "multiversaltale.season.spring", "share": 1, "crops": 1.5 },
    { "id": "summer", "name": "multiversaltale.season.summer", "share": 1, "crops": 1 },
    { "id": "autumn", "name": "multiversaltale.season.autumn", "share": 1, "crops": 1 },
    { "id": "winter", "name": "multiversaltale.season.winter", "share": 1, "crops": 0.5 }
  ]
}
```

- Shares are parts of the year, never days: a season with share 2 is twice as long as one with share 1.
- Addons and admins add sets the same way as sky events. The admin folder is `seasons`.
- A place's sheet may name a set with `"seasons": "modId:name"`. If that set is missing, the place has no seasons, and the log says so.

**Crops** **[call, all four are game rules]**:

| Season | Growth | |
|---|---|---|
| Spring | 1.5 times | |
| Summer | 1 | as today |
| Autumn | 1 | as today |
| Winter | 0.5 times | never zero, so nobody loses a harvest |

- The four average 1, so a whole year grows as much as today.
- This counts only under the open sky. A crop with a roof over it grows as always, so a greenhouse is the way through winter.
  Winter lasts about 73 real hours, so the notice says this.
- Each number may be from 0.1 to 5. Admins change it in their file for the set, because sets can have any seasons.
- **How:** 75 crop files share the same three growth rules, water, fertiliser and light. Hytale multiplies them **[guess]**.
  We put our own rule around the one for light: it asks the original first and then applies the season. So no crop file is
  changed, and crops from other mods that use the light rule follow the seasons too. If another mod replaces that rule after
  us, seasons stop changing crops, and the log says so.
- **Fields nobody was near:** Hytale works out their growth in one go when the area loads again. The rule is not told how much time has
  passed, but it gets the crop's block, which has the time of its last growth saved **[guess]**. So we use the average over
  the seasons in between, and a field left in summer and visited in winter grows correctly. If that time is missing or lies in
  the future, the season of now is used.

## With HelixCore, and without it

HelixCore already has a calendar: named seasons with a number of days, counted from day 0 of the world. It is empty unless a
server's pack fills it. Race powers can depend on it.

**Two mods must not name two seasons.**

1. If HelixCore has a calendar, somebody wrote it for this server. **It decides the season in the main world.** It gives us its whole list
   of names and days, not only today's season, so crops can use the average there too. A season of the same name in our set gives the
   crop number. A name we do not know counts as 1.
2. If it has none, **HelixCore asks us,** and its powers work with our seasons without a pack.
3. **It asks for a world, not for a day.** HelixCore takes the day from the world the player is in, so on the Moon it would name a season
   from the Moon's clock. A place without seasons answers "none".
4. Eclipses always follow the orbits. A HelixCore calendar with another length of year does not move them.

The lead passes this on to HelixCore. Until then both mods work by themselves. Without HelixCore nothing is missing.
TechnicalCore is not needed.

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
- The 5 days are a game rule in the code, not in the sheets.
- `"seasons"` is a second optional field, see above.
- NASA is already credited in the README and on the Places page. The Sun's fact sheet is added there.

## Commands, buttons and settings

| Command | Button on the Places page | Who |
|---|---|---|
| `/places sky` | Part "Sky" | Everyone |
| `/places sky start --event=multiversaltale:solar_eclipse` | "Start" beside each event | Admins |
| `/places sky stop` | "Stop" | Admins |

Both act on the world the admin is in.

- **A started event** lasts as long as a natural one and does not move the orbits, so the next natural one still comes when
  announced. It starts at any hour. If the sun or the moon is not up, the page says so first.
- **Stopping** also ends a natural event. Neither is saved: after a restart, a started event is over, and a stopped natural one that
  still has time left goes on.
- **Settings:** sky events on or off, seasons on or off, crops follow the seasons on or off, notices on or off, and on Balanced
  the length of the year and how often eclipses come. The length of the month follows the existing setting Real, Balanced or Off.
- Starting or changing a season by command is left out: the season follows from the time, so an admin changes the time.
- Texts and setting names are in English, Spanish and Brazilian Portuguese.

## For other mods

Everything a button does is in the API too, with the same rights check, on behalf of a player.

| What | For |
|---|---|
| `sky().season(world)` | Which season, which day of it, how many are left. Empty where there are none |
| `sky().now(world)` | Which event is running, until when, and whether it was started by hand |
| `sky().next(world, event)` | When that event comes next. Empty if it does not come within the next 400 days |
| `sky().start(player, world, event)`, `sky().stop(player, world)` | The two buttons |
| `sky().addEvent(modId, priority, event)`, `sky().addSeasons(modId, priority, set)` | New entries. Closing the answer takes them out again |
| `sky().moon(world)` | The moon now, see below. Empty for a world without one |
| `sky().nextPhase(world, phase)` | When that phase is drawn next. Empty if players never see it |
| Event `MoonPhaseChanged` | The drawn phase before and after, once per change |
| Events `SkyEventStarted`, `SkyEventEnded`, `SeasonChanged` | Monsters, quests, race powers |
| Service `SeasonCalendar` | A mod with its own calendar, such as HelixCore, gives us its seasons and their days |

Events are named by their id everywhere, never by a fixed list. `SkyEventEnded` says why: over, stopped or replaced. The answers come from
the model without reading blocks, so they can be asked from any thread. Other mods are called outside our locks.

With this an addon can build a blood moon (`full_moon` with a chance, its own weather, and more monsters on `SkyEventStarted`) or six seasons
with their own crops.

**The moon's answer:** the drawn phase (new, waxing crescent, first quarter, waxing gibbous, full, waning gibbous, last quarter or waning
crescent), how much of it is lit from 0 to 1, whether it grows, whether it is up now, and the true angle. In the main world it is
up while Hytale draws it, which is at night **[guess]**. The Moon itself has no moon.

### Everything else about a world

An addon can read every detail of a world **[owner]**. `worlds().at(world)` is one read-only answer. It never loads or changes a world.

| Detail | Today in the API | Comes with |
|---|---|---|
| The air of a room at one spot | Yes, `rooms().at(spot)` | |
| Season, sky event, moon | No | Step 1, the shape; step 3 and 4, the answers |
| Gravity, air, pressure, temperature, sunlight, radiation, length of day | No, only in the sheet | Step 5 |
| Density of the air | No, and not in the sheet either | Step 5, as a new optional value. Unknown where no source gives it |
| Time, date, day or night, where the sun stands | No | Step 5 |
| Its moons, and what it circles | No | Step 5, from the orbits |
| The dangers for one player | No | Step 5, `worlds().dangers(player)` |
| Weather | No | The planet weather design |

- **Every number comes with its source, its note or game rule, or the reason why it is unknown.** An unknown is never given as 0.
- Values of the sheet can be read for a place whose world is closed. Time, day or night and the sun are empty then.
- A world that is not a place of ours gives its time and date, and "unknown" for the rest.
- **What changes has an event:** `SeasonChanged`, `MoonPhaseChanged`, the sky events, `DayStarted` and `NightStarted`, `PlaceChanged` when an
  admin's file changes a value, and `DangerStarted` and `DangerEnded` for a player.

## What it costs

The model is a few sines. It runs once a second for the main world and once a minute for each world whose clock follows it. The
next events are worked out once and kept until they are over, the time is changed or the list changes; at most 400 days are looked at. The crop rule reads one kept number and the block's sky light.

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
| O10 | The main world's date starts at day 1 of year 1 on a new server | Count the date from the world's first day, so spring still comes first |
| O12 | The moon is above the horizon at night only | Give up saying whether it is up, or shift the hours |
| O13 | The game takes new weather data while playing and shows the new moon without a flicker | Keep Hytale's five pictures and a month of 5 days |
| O11 | A crop's block has the time of its last growth when the rule is asked | Use the season of the moment, and write the limit in the README |

## Tests, before the code

- **Model:** the same time always gives the same sky; time set back and forward; full moon at midnight and new moon at
  noon on Balanced, after a hundred leap years too; the first day of spring is day 1 of every year; the numbers in the table above.
- **Shorter year:** 18 days; one with no solar eclipse; longest wait shown.
- **Sky events:** every `when`; the same chance after a restart and with the time set back; two at once in every order of loading; a loser
  that begins later; by hand over natural; unknown weather, place or id; an admin's file that changes, adds and breaks.
- **Often and Rare:** number per year and longest wait over 400 years with leap days; Rare hides the rest from now, next, notices, events and
  addon entries; switching during an eclipse, both ways.
- **Moon phases:** each picture; the drawn phase and the true angle; a phase never seen; a world without a moon; one event per change.
- **Season sets:** shares that are not equal; a set that is missing; one taken out while it is in use.
- **Against the calculation in this document:** the limits of 1.474, 0.946 and 0.428 degrees; the averages on Real.
- **Moon:** its noon is the full moon on Real and on Balanced, after a hundred months too; one correction, not many, after `/time`.
- **Eclipses:** start, end, stop by an admin; a restart in the middle; a fixed weather before it; a weather changed during it; night
  skipped by sleeping; setting switched off in the middle; Off instead of Balanced.
- **Seasons:** first and last day of each; a place with no tilt, an unknown tilt and one just below 10 degrees.
- **Crops:** each season under the sky and under a roof; the average over one change of season, over a whole year and over ten; the original rule is still asked; no crop ever stops; our rule replaced
  by another mod.
- **HelixCore:** the Moon answers "none"; no HelixCore; an empty calendar; one with our names; one with others; HelixCore unloaded while running.
- **Sheets:** missing, unknown and broken orbit; two bodies that circle each other; a parent that does not exist.
- **Rights:** start and stop by a player without them, through the command, the page and an old page.

As before, every rule is then broken on purpose once, to see that a test notices.

## Build order

1. The model, the sheet, the two lists and the shape of `sky()`, so HelixCore can build against it. Plain logic.
2. Day length for all places, and the Moon's clock.
3. Eclipses in the main world and on the Moon, with settings, commands and notices.
4. Seasons and crops.
5. The page, the rest of the API with everything about a world, the link to HelixCore, in-game checks, README and changelog.

Each step is its own commit with a strict build.

## Decided

By the owner: the year has 365.25 days and four equal seasons, on Balanced and in the main world too.

By the lead: a month of 5 days, also for the Moon; day 1 is the first day of spring; HelixCore's calendar decides if the server wrote
one; winter halves outdoor growth, on by default; eclipses change only the sky; one anywhere on Earth counts for the main world; bodies
in open space do not move yet; open lists for sky events and seasons; start and stop in the API.

Also by the lead: Often and Rare as an admin setting on Balanced, instead of eclipses in long runs.

**Open:** the default of that setting (owner); the month on Balanced and our own moon pictures (lead).
