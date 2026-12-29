# Public API

Other mods use this mod through the interfaces in `net.ofatech.multiversaltale.api`. The services
implement them directly; there are no copies or adapters. Signatures use plain Java and `domain`
types (`Result`, `Error`, `PlayerId`, `PlayerInfo`, events), never Hytale types, so the
API survives Hytale updates.

| Type | Purpose |
|---|---|
| `MultiversalTaleApi` | entry point: `get()`, `find()`, `apiVersion()`, `events()`, `rooms()`, `sky()`, `dangers()`, `places()`, `worlds()`, `zones()`, `suits()`, `space()`, `stations()`, `launchBases()`, `ghosts()`, `realms()` |
| `MultiversalTaleEvents` | `subscribe(eventType, listener)` returning a closable `Subscription` |
| `PlacesApi` | `register(modId, priority, sheet)` brings a place; `list()`, `get(id)`, `whyUnavailable(id)` and `problems()` read them; `universeOf`, `counterpart` and `sourceOf` read other universes; `travel`, `goBack` and `reload` act ([Places](#places)) |
| `DangersApi` | `register(modId, priority, danger)` brings a danger of your mod ([Dangers](#dangers)) |
| `WorldsApi` | `at(world)` tells what a world is like, `bodies()` lists the sky bodies, `dangers(player)` says what threatens a player now ([Worlds](#worlds)) |
| `ZonesApi` | `register(modId, priority, zone)` brings a zone; `problems()` lists the ones refused ([Zones](#zones)) |
| `SuitsApi` | `register(modId, priority, suit)` brings a suit kind ([Suits](#suits)) |
| `SpaceApi` | for players out in space: `state`, `call`, `returnHome`, `giveUp`, `shareAir`, `pull`, `push` ([Space](#space)) |
| `StationsApi` | `list()`, `at(spot)` and `of(player)` read space stations; `linkChoices`, `previewLink` and `follow` link one to a body ([Stations](#stations)) |
| `LaunchBasesApi` | `list()` the launch bases; `place(actor)` and `remove(actor, confirmed)` |
| `GhostsApi` | `isGhost(player)` and `revive(player)` ([Ghosts](#ghosts)) |
| `RealmsApi` | `of`, `enter` and `leave` a realm; `watch`, `unwatch` and `watching` |
| `RoomsApi` | `at(spot)`: what the rooms say about a spot; `switchMachine(player, machine, on)`: switch an Air Maker with that player's rights |
| `SkyApi` | `addEvent(modId, priority, event)` and `addSeasons(modId, priority, set)`: bring your own sky events and seasons ([Sky events of your mod](#sky-events-of-your-mod)). `forecast(world, days)` lists what is due. Make events with `SkyEvent.builder(id, name, when)`; `minutes` is at most 10080. Admins can change or switch off what you bring. A change somebody makes in ControlCore's clash panel shows within 10 seconds. `now`, `next`, `moon`, `nextPhase`, `start`, `stop` and `season` answer (`season` also tells the day of the world's year and the year number, both from 1); `SeasonChanged` is published when a world gets another season. `start` and `stop` need `ofatech.multiversaltale.sky.run` and are written into ControlCore's History |

## Events

Subscribe with `events().subscribe(type, listener)`. Listeners are called one after the other, and one that throws is
logged while the others still hear the event. News (what our timers have to tell, and what the table marks so) is told by one thread of its own, in order, a
moment after it happened: a listener that hangs there delays only the other listeners' news, never our timers. At most
1000 such events wait; after that new ones are lost, and the log says so once. When the server stops we wait 2 seconds
for what is left. Everything else is told on the thread where it happens, and some of those hold up a world: **be
quick**, and move slow work to your own thread. An event can be told on one thread while another tells a second one, so
listeners must be safe for that.

| Event | When | Thread |
|---|---|---|
| `SkyEventStarted`, `SkyEventEnded` (says why) | a world's sky event starts or ends, also because the world closed. Not at server shutdown | our news thread |
| `MoonPhaseChanged`, `SeasonChanged` | the drawn moon or a world's season changes | our news thread |
| `DayStarted`, `NightStarted` | the sun's light comes or goes in the main world or one of our places (Hytale's own light, about 4:01 to 17:34 on the world's clock) | our news thread |
| `WorldWeatherChanged` | the weather a whole world is made to show changes, told up to two seconds late | our news thread |
| `WeatherStruck` | our lightning or a meteor struck, a tornado hit somebody, or another mod's kind was struck without throwing | our news thread |
| `PlaceChanged` | a place is added, changed or removed while the server runs, not for what is there when all mods have started | our news thread |
| `DangerStarted`, `DangerEnded` | a danger's first warning comes or goes for a player, also when the player leaves | the player's world; on leaving, the thread of `PlayerLeft`, or the player's world if a turn was running just then |
| `RoomFilled`, `RoomOpened`, `RoomEmptied` | the room of one Air Maker | the thread of a player's world |
| `PlaceEntering` (can be cancelled) | a player is about to travel to a place. See [Places](#places) | a thread of its own for each listener |
| `PlaceEntered`, `PlaceLeft` | a player is in a place now, however they got there, or is not any more, also on leaving the server. Told within seconds | our timer thread |
| `Drifting`, `EmergencyCalled` | a player starts to float; a call for help was heard by somebody | our news thread |
| `Rescued` | another player gave air to, or took hold of, one who was calling or passed out. Once per helper for each trouble: it starts with a call or passing out and is over when the player is neither. They can end their call and call again after the admin's call wait, which is new trouble; so is any passing out. After a server restart it is told once more | our news thread |
| `PassedOut`, `GaveUp` | a player passes out from a danger (again after joining or a restart, if still out); a lost player dies by their own choice | our news thread |
| `GhostEntering` | a player who died is about to stay as a ghost; `cancel()` leaves them an ordinary death. Answer at once and never block: the death waits for you. A listener that throws cancels nothing and is logged once for its mod | the world's thread |
| `RealmEntering` | a player is about to enter a realm; `cancel()` keeps them where they are | the asking thread |
| `RealmLeft` | a player is back in the normal world | our news thread |
| `GhostLeft` | a ghost is one no more: it came back to life, its time was up or ghosts were switched off | our news thread |
| `PlayerJoined`, `PlayerLeft` | Hytale's own events, translated | the thread Hytale raises them on |

`PlaceChanged` never comes if this mod is loaded after the server has started.

`PlaceChanged` names the place only. `places().get(id)` empty means it was removed; to tell added from changed, keep the
ids you have seen, from `places().list()`.

## Ghosts

`ghosts().isGhost(player)`, from any thread. A ghost is out of play: our travel, calls, give up, suits and teleport
requests already leave it alone. Ask before your own commands and powers act for a player. From ControlCore 0.29.0
our builds also hold ghosts, and stranded players, with its `PlayerActsApi`, so a mod that asks it needs no extra check for what that API covers.

`ghosts().revive(player)`, from any thread, brings a ghost back to life with Hytale's own respawn, as `/ghost return`
does, and `GhostLeft` follows once. It answers `REVIVED`, `NOT_A_GHOST` or `NOT_ONLINE` (nothing
changed and they are still a ghost: they left first, or the game would not let them out). **Your mod
decides who may:** no right is asked.

## Worlds

The main world has no place sheet of its own, so `worlds().at(world)` answers for it with Hytale's own rules, marked
as game rules: gravity 9.81 m/s2, air to breathe at 101325 Pa, air density 1.2 kg/m3 and a day of 1. Temperature,
sunlight and radiation are unknown, because Hytale has no such thing. These values only tell; they change nothing there.

`worlds().at(world)` tells what is known about a world by its name, from any thread, and never loads or changes it: the
place it is, its time, whether the sun gives light (the same day as the events above), where the
sun is (the direction of the drawn sun, which is above the horizon from about 4:48 to 19:12: from about 4:01 to 4:48
there is light with the sun still under it, and from about 17:34 to 19:12 it is night with the sun still drawn above it; where Hytale's sunlight cannot be read, day is the drawn sun's time, 4:48 to 19:12), what it goes around, what goes around it, and the values
of its place sheet. A value nobody gives says why it is unknown. A world that is not open has no time and no sun.

`place()` is empty for a world that is neither the main world nor a place of ours. A place with no moon has a `place()`
and empty `moons()`. The moon's phase, the season and the sky events are not here: read them from `sky()`.

`worlds().dangers(player)` gives the dangers that fill or are not yet empty for a player on the server.

`worlds().bodies()` gives the sun, planets and moons our sheets name, also those nobody can go to, with radius, tilt,
orbit and `surface()`: gravity, pressure, coldest and hottest, each a `Fact` that may be unknown. These values are for
showing only; a place's own values are on its sheet and in `at(world)`. A sheet with `"place": false` may name
`gravity`, `pressure`, `temperatureMin` and `temperatureMax`.

**Stars.** A sheet with `luminosity` is a star: it lights and heats open space, on top of the Sun. It is a number above
zero in `W`, sourced like the others, for example `"luminosity": { "value": 3.828e26, "unit": "W", "source": "..." }`
(the Sun's), or `{ "unknown": "why" }`. A star needs an `orbit` that leads to `multiversaltale:sun` to be anywhere. At 1 AU
a star gives 1361 W/m2 times its luminosity over the Sun's, falling with the square of the real distance, never more
than at its `radius`. Each star has its own shade. One with no known luminosity or no path gives nothing, and the log
says so when the server starts. It changes open space only: planets and moons keep the light and temperatures of their
sheets. `SkyBody.luminosity()` gives the field. Without it on the Sun's sheet, the Sun shines as it always did.

**The body as a whole.** `SkyBody.physics()` gives `mass` (kg), `meanTemperature` (K, at the surface), `airMolarMass`
(g/mol), `albedo` (Bond albedo, 0 to 1) and `emissivity` (above 0, to 1), each a `Fact`. A sheet gives them under the
same names, with the unit `ratio` for the last two; all may be left out. `SkyBody.escapeSpeed()` gives the speed in m/s
to leave from the surface. `physics()` also gives `rotationPeriod` (earth days). `synchronousAltitude()` gives the
height in m where one turn takes as long as the body's own, and `orbitSpeed(around)`, given the body it goes around,
its speed in m/s on a circle of its mean distance. ScienceCore works all three out; none is stored, and each is empty
where a value it needs is unknown. Where no source we may use gives a value,
our sheets leave it out: no shipped body has an emissivity, and of the moons only ours has an albedo.

A sheet may name what it is in: `"in": "<id>"` (a galaxy for a star system, a planet for a pocket dimension), to any
depth. A group that only holds others is a sheet with `id`, `name`, `"place": false`, `in` if it is in something, and
nothing else. `SkyBody.parent()` gives the id: what `in` names, else what the body goes around. An `in` that names
nothing there, or that leads back to itself, is ignored and reported.

An `orbit` may add `eccentricity` (unit `ratio`, under 0.9) and `closestPoint` (unit `degrees`, counted from the
line all bodies start on) for an oval path; without them it is a circle.

## Weather

`sky().weather(world)`, from any thread, gives the weather the whole world is made to show (`weather()`, so `forced()` is
true) and the id of our sky event if we forced it (`event()`). `weather()` is empty when Hytale picks the weather for each
player, so nobody can say what a world shows. The answer itself is empty for a world that is not open. It is looked at
once a second.

A sky event may have a `kind`: `multiversaltale:storm` or `multiversaltale:aurora`, both a look in the sky.
`multiversaltale:dust_storm` is Hytale's sand storm, on Mars a reddish one of our own with sight ending near 96 blocks:
poor sight, no harm, no push and no slowing, and it needs air of 100 Pa or more. No place ships with it; an admin adds
it to a sheet. For Mars we suggest `{ "kind": "multiversaltale:dust_storm", "everyDays": 10, "minutes": 10 }`.
`multiversaltale:tornado` is a column, one for each world, that starts 40 blocks from one player, passes within 8 of where
they stood and goes 96 blocks at 0.8 blocks a second, never into unloaded ground; 30 seconds later (less at a higher strength) comes the next.
Under the lightning switch and rules, nobody is slowed or hurt in its first 10 seconds. After that
a player within 6 blocks of it is slowed to 85% (not while they have frostbite) and takes a quarter of full health
at most every 5 seconds. Nothing pushes. With `multiversaltale:weather-breaks-blocks` on, a column older than 10 seconds
takes leaves and wild plants from the top of the ground within 6 blocks of it: at most 4 a second and 200 for one column,
through the same guarded change as craters, with no drops and never in the main world. A hedge a player built cannot be
told from a wild one, so it can go too unless the land is claimed. That the leaves are taken after the game's tick, and
that nothing drops, was read in the code and not seen in the game. `multiversaltale:meteors` needs no air and keeps the place's own sky: streaks fall 24 to 64
blocks from a player and crash 5 seconds later, hurting within 4 blocks under the same switch and rules as lightning;
it changes no block unless craters are on (below). A storm can also strike
with lightning, only with `multiversaltale:weather-hurts-players` on (off by default): it marks a spot near a player and
hits it 3 seconds later for a quarter of full health, which armour does not lower. A solid roof (not glass) or a full
room protects. Nobody is hit in their first minute in a storm, nor in the minute after a teleport, as the server records it (not how far somebody moved). A mod that sets a
player's position directly, without Hytale's teleport, does not restart that minute. Getting out of
bed does restart it, because Hytale records it as a teleport (read in its code, not seen in game).
A spot that cannot be hit within 1.5 seconds of its time is dropped. A sky event with a `kind`, from a file, an
entry or a mod's code, must name a `weather`, or it is refused. A kind of ours needs air of 100 Pa or more, so an entry for a place without it, or with unknown pressure, does nothing
there. With `multiversaltale:weather-breaks-blocks` on (off by default) a meteor leaves a crater of at most 30 natural
blocks, 8 a tick, through ControlCore's guarded change: claims (unless an admin set `controlcore:nature-in-claims`),
other mods' guards and blocks with content are respected. A block is natural by its id, so plain stone and soil in a build can break too, also
smooth stone from a furnace and soil from a farming bench, unless the land is claimed; and `controlcore:nature-changes-blocks` turns it off. At its
floor lie 1 to 3 blocks of ore, at most one crash with ore per real hour and 12 per UTC calendar day for the whole server (so up to 24 can fall within 24 hours around midnight), none
for meteors started by hand. The day is counted on the server's real clock, so a clock set forward a day allows a new
day of ore. A crater that cannot go on is dropped.

The strike of a weather kind added by another mod runs on the world's thread after the game's tick, never inside it, so
it may change blocks there through `blockChanges()`. That it runs after the tick was read in the code and not seen in
the game.

A place sheet asks for weather with `planetWeather`:

```json
"planetWeather": [ { "kind": "multiversaltale:storm", "everyDays": 20, "minutes": 60, "weather": "Zone2_Sand_Storm" } ]
```

`everyDays` is the average gap in game days (1 to 1000; for meteors a day counts as 48 real minutes, whatever
the day length), `minutes` (game minutes, 0 is the usual length), `weather` (a
Hytale weather id) and `strength` (0.1 to 3, how often lightning marks a spot) may be left out. Admins switch each kind off with
`multiversaltale:weather-storm` and `multiversaltale:weather-aurora`.

Weather forced by us is not saved with a world (read in Hytale's code). If the server stops while a change could not
be made any more, the world shows its configured weather after the next start.

## Weather kinds of your mod

`sky().addWeatherKind(modId, priority, kind)` adds weather of your own. We decide when and where it comes; your code does
what it does. **We cannot check what your code really does.** Say truthfully whether it hurts and whether it breaks
blocks, because the admin's switches follow what you say.

```java
Subscription dust = MultiversalTaleApi.get().sky().addWeatherKind("mymod", 0,
        WeatherKind.builder("mymod:dust", "mymod.weather.dust", (world, spot) -> dustDevil(world, spot))
                .needsAir()
                .hurtsPlayers()
                .weather("Zone2_Sand_Storm")
                .build());
```

A place has it when its sheet asks for it, like ours:

```json
"planetWeather": [ { "kind": "mymod:dust", "everyDays": 20, "minutes": 60 } ]
```

- The id starts with your mod's id and a colon. No kind of ours can be replaced. We do not check who passes a mod id, so
  a mod that passes yours could add a kind in your name: of two with one id the higher priority wins, then the first, and
  the log says so. The title is a translation key or plain text.
- `weather(id)` is the Hytale weather shown while it lasts. Without one the sheet's is used, or the place keeps its own.
  `needsAir()` keeps it to places with air of 100 Pa or more.
- While its sky shows, `strike(world, spot)` is called about once in 20 seconds for each player at strength 1, with a spot
  on the ground within 8 blocks of them. It runs on the world's thread after the game's tick, never inside it, so it may
  change blocks through ControlCore's `blockChanges()`, and only through it (that it runs after the tick was read in the
  code, not seen in the game). We hold no lock of ours while it runs.
- The admin has a switch for each kind, in ControlCore's panel, named with your mod's id. A kind that says
  `hurtsPlayers()` is also only called while "Weather hurts players" is on, one that says `breaksBlocks()` only while
  "Weather breaks blocks" is on, and one that says both needs both. Both are off by default and read before each call. Neither is ever called in the main
  world.
- Before a hurting kind strikes near a player, that player is warned and has 60 seconds, again after joining, a teleport,
  death or a world change. We keep spots 8 blocks away from players in their first minute, so a kind that reaches further
  than that can still hit them. Creative and protected players are not
  aimed at, but you must still leave them alone: a spot can be near them.
- A hurting kind gets the mark on the ground first, and `strike` is called 3 seconds later with that spot. Where the
  mark cannot be shown, or the sky has ended, the world was closed or the server restarted in between, it is not called.
  It is also dropped while somebody in that world has only just arrived: a player
  listed there who has had no turn holds strikes back for 10 seconds, then no longer counts (one who is dead, spectating
  or loading may get no turn). A teleport within a world in the last second
  before a strike can be missed.
- A call that throws is logged, at most once a minute. Five calls in a row that throw or take over 10 ms switch your kind
  off until your mod is loaded again or the server restarts, and only your kind: its sky and all other weather go on.
- Closing the `Subscription`, or unloading your mod, takes the kind away within a second and ends its events; a strike may still come in that second. A sheet that
  still asks for it keeps working, and the log says so once, and again if it came and went.
- `sky().weatherKinds(modId)` lists what your mod added.

## Sky events of your mod

We ship no event of our own for this. `addEvent` takes a `SkyEvent` or the text of a `sky_events` file and returns a
`SkyEventHandle`:

```java
SkyEventHandle moon = MultiversalTaleApi.get().sky().addEvent("mymod", 0, """
        { "id": "mymod:blood_moon", "name": "Blood moon", "when": "night", "weather": "Red_Sky",
          "chance": 0.3, "atLeast": 8, "moon": ["full"], "seasons": ["multiversaltale:autumn"] }
        """);
moon.start(world);
```

- `atLeast` (0 to 100) is the fewest nights from one to the next, only for `night` and `any_time`.
- `moon` (`new`, `waxing_crescent`, `first_quarter`, `waxing_gibbous`, `full`, `waning_gibbous`, `last_quarter`,
  `waning_crescent`) keeps a `night` event of the main world to nights with that moon, as players see it.
- `seasons` keeps it to those seasons of the place, by id. A place without seasons never has it.
- `handle.start(world)` and `handle.stop(world)` move only your own event, with no player and no permission. Refused while
  the admins have sky events or your event's switch off, and when another mod's event of the same id is in use. Starting
  one twice changes nothing. `close()` takes the event away.
- Each event has its own switch in ControlCore's panel, named with your mod's id, on by default. Off: it does not come,
  `start` is refused and a running one ends.
- Of two events at once the higher `rank` shows, also over our eclipses. An admin lowers yours with a file in
  `sky_events` that names its id and a `rank`.
- `forecast(world, days)` (1 to 100 game days) lists every event in the order it shows; one that something covers all the
  time says by what. Events started by hand, a weather set by command and a later change of settings are not foreseen.
- `SkyEventStarted.since()` is the same when a run is announced again after a restart or after something covered it, so
  keep it if you reward once.

## Services your mod can offer

We ask these through ControlCore's links. Without an answer everything works as if your mod were not there.

| Service | Question | If it fails |
|---|---|---|
| `AirTight` | Does this block hold air: yes, no, or by its shape? | Our list of leaking blocks and the shape decide |
| `SeasonCalendar` | The seasons and days of a calendar somebody wrote for this server, for the main world. Offer it like `AirTight`; answer from memory: it is asked about once a second, and earlier (also from a world's thread) if a season is needed before that. An error keeps the last answer. After five failures in a row ControlCore switches your link off, admins are told, and our own seasons count again. Of several calendars one counts: higher link priority, then mod id | Our own season sets and year |
| `AirMaker` | Does your machine run, and how many blocks can it fill? | It counts as switched off, so a full room keeps its air for 5 minutes |
| `CanMove` | Can this player still move by themselves in space? | No answer |
| `GroupSource` | Who is in a group with this player? | No answer |

Offer one in the `start` of a link, as ControlCore's `docs/api.md` describes under "Links between mods and services":

```java
context.offer(AirTight.class, 0, block -> block.startsWith("My_Force_Field") ? Tightness.YES : Tightness.BY_SHAPE);
```

Threads: `rooms().at(spot)` reads blocks, so call it only on the thread of the spot's world. `switchMachine` can be called
from any thread. We ask `AirTight` and `AirMaker` on the thread of some world, not always the same one, and never while we hold
a lock, so your mod may call ours while it answers.

If an `AirTight` mod fails, our list and the shape decide, not "no". A "no" would take the air from everybody in every room with
such a block. The price: a block that only your mod calls leaky, such as a grate with a full shape, holds air while your mod
fails.

Each time a machine of another mod stops, its full room keeps its air for a new 5 minutes. One second of power every few
minutes is therefore enough to keep a room full. If your machine should cost more, decide that in your mod, for example by
answering 0 until enough power for a longer run is there.

ControlCore switches a link off after five failures in a row. A machine of your own also needs our component in its block
file, see `AirMaker`.

## Crops and seasons
Only the main world, and a place whose sheet names a set (`"seasons": "multiversaltale:four_seasons"` is ours), has
seasons. A tilted `axisTilt` brings none by itself.

Seasons change every block that lists Hytale's growth rule `LightLevel`: the crops, the tree saplings, the wild grass, the
healing, mana and stamina plants, and the fishing trap. Berry bushes, mushrooms, cacti, lavender, sunflowers and tree sap
do not list it, so seasons leave them alone. A block of your mod follows the seasons by listing that rule.

A growth rule of your own with `LightLevel` as its parent must also give its `Type`. Without one it fails to load while
we are installed, because the parent it finds is our wrapper. Give every field too: Hytale hands only `Modifier` down
from a parent.

With `multiversaltale:season-crops` or `multiversaltale:seasons` off our rule stays in place and answers 1, so crops grow
by Hytale's own number. The rule itself goes when the mod is shut down.

## Eclipses and the length of the year

For admins. With the defaults (Balanced, a year of 365 days, "Moon and eclipses" on real, a game day of 48 minutes) a
solar and a lunar eclipse each come about every 146 hours of the world's clock, never more than 149 hours apart; the
first ones after about 75 and 73 hours. Of the new or full moons near each crossing of the orbits only the nearest one
counts, so with the defaults every lunar eclipse that comes by itself is total. With "more", about every 12 hours.

A shorter year on real can lock the 5-day month of Hytale's moon against the orbit. A year of 8 days never has a solar
eclipse, and one of 10 or 14 days never a lunar one. Some lengths wait thousands of days: 10, 15, 20, 25, 30 or 40 days
for a solar one, and 15, 20, 25, 30, 35, 40, 50, 60 or 70 for a lunar one, up to 7,320 days (about 5,900 hours). The
Places page shows the longest wait for the length that is set. With "more", the length of the year makes no
difference.

## Dangers
`dangers().register(modId, priority, danger)` adds a danger with its own meter, warnings and harm. Ids are
`modId:name` in lower case and never change once released. Titles and texts are translation keys or plain text.
`secondsToFull` is 1 to 86,400, `firstSign` 0 to 1 and `harmPerSecond` 0 to 1,000; an entry outside them is refused
and the message starts with the field. It gets its own switch and speed in ControlCore's panel, off like ours, and
they stay there until a restart after your mod is gone. Two ids that give one setting, such as `a.b:c` and `a:b.c`,
cannot both be added. Ids that start with `multiversaltale:` are ours and are refused to other mods, as is an id whose
setting `mod.name-danger-speed` would not start with a letter or a digit or would be longer than 128 characters. Two
mods with one id have one winner: the higher priority, then the mod that comes first in the alphabet.

A danger is only as strong as `DangerSource` says. Offer it in the `start` of a link, like the services above:

```java
context.offer(DangerSource.class, 0, (danger, player, spot) ->
        danger.equals("mymod:toxin") && inSwamp(spot) ? 1 : 0);
```

Answers of all mods are added up, to 1 at most, also for our own dangers. It is asked every second on the thread of
the player's world, only for dangers that are switched on. A full room keeps out dangers with `stoppedByRooms`, and
so does the time just after arriving, or before a room is searched, in a place whose air is not good: better no harm
than wrong harm.
An answer that is not a number from 0 up counts as 0. **Answer fast:** a source that throws or takes over 10 ms five
times in a row is asked only once a minute, until one answer is good again. A lambda that captures nothing is the same
object when offered again. A call that never returns cannot be stopped: it holds the thread of the world.
Each danger can have one `opposite`; ours keep each other.

## Zones

A zone makes one danger act in one part of a place. It never blocks entry, building or breaking. A danger's own switch
still decides: off means no harm.

```json
{
  "id": "mymod:swamp",
  "place": "multiversaltale:earth",
  "area": { "from": [100, 0, 100], "to": [300, 255, 300] },
  "danger": "mymod:acid_rain",
  "strength": 1,
  "until": "mymod_hydra_dead",
  "hint": "mymod.zones.swamp.hint"
}
```

Admins draw zones as files ending in `.json` in the folder `zones` of our plugin data, then `/places reload`. A file
with the id of a mod's zone changes it. Mods call `zones().register(modId, priority, json)` and close what they get back
to take the zone out, also when your mod shuts down: nothing does that for you. Two mods with one id have one winner: the higher priority, then the mod that comes first in the
alphabet.

- `area` is a box of two corners, both inside, or `{ "biomes": ["Name"] }`. Hytale tells a player's biome only in worlds
  of its old zone generator, never in the worlds of our places, so use a box there.
- `strength` is above 0 and at most 1. **Zones of one danger that overlap add up**, together with `DangerSource`, to 1
  at most.
- `until` and `hint` are optional. A mod answers `until` with `ProgressSource`; one yes is enough. If nobody answers,
  the zone does nothing.
- A zone taken out or reached stops filling within a second and the meter drains as after walking out.
- After a respawn, zones do nothing for 60 seconds.
- `multiversaltale:air` cannot be a zone's danger. A zone with an unknown place or danger is off; `/places reload` says
  why to those who may use it. A missing biome or answer shows there once a player has been in the zone.

A mod offers `ProgressSource` as a link, like `AirTight`. Return empty for a name that is not yours:

```java
context.offer(ProgressSource.class, 0, (player, name) ->
        name.equals("mymod_hydra_dead") ? Optional.of(hydraDead.contains(player)) : Optional.empty());
```

It is asked on the thread of the player's world, at most once a second for each player and name, and only while the
player is in such a zone and its danger can do something to them: not in creative, not protected, not dead, not in the
60 seconds after a respawn, not with the danger off or fully covered. That world waits for the answer, so answer from
memory; a call that never returns holds the world. A source that throws or takes over 10 ms five calls in a row for one
`until` name is not asked again until its mod is loaded again or the server restarts.

## Suits

`suits().register(modId, priority, suit)` makes an item of yours a suit. Close what it gives back when your mod stops;
the item then protects nothing and keeps its durability.

```java
api.suits().register("mymod", 0, new SuitKind(
        "MyMod_Hard_Suit", SuitKind.Slot.CHEST,
        Map.of("multiversaltale:air", 1.0, "multiversaltale:pressure", 1.0, "multiversaltale:radiation", 0.9),
        1200, true));
```

- The cover of a danger is 0 to 1, by the danger's id, your own dangers too. A danger you do not name is not covered.
- Air is 0 or 1, because Hytale's breath is on or off. A suit without air cover gives no breath, whatever its gas.
- Gas is 0 to 86,400 seconds. It is the item's durability: give the item a `MaxDurability` of at least that, or it holds
  no more than that. A suit covers air and pressure only while it has gas.
- The last value says whether it has thrusters: our hand control then pushes its wearer. Every suit fills up again
  where the basic suit does.
- Your item needs `"Armor": {"ArmorSlot": ...}` for the same slot, and `DurabilityLossOnHit` 0 and
  `DurabilityLossOnDeath` false, or hits and deaths take gas.
- When two mods register the same item, the higher priority wins, then the mod id. Admins see both on ControlCore's
  Health tab and may choose there.
- Of several worn suits the chest one counts, then head, hands, legs. Their covers are not added up.
- A refused suit (our basic suit's item, a value out of range) says why in one line of the log.

## Ratings

A mod with races or powers offers `DangerRating` as a link and says how a player stands up to a danger: immune (the meter
never fills), resistant (half speed), normal, weak (double) or stronger. **Stronger** does not fill the meter either;
instead `exposed` tells you each second how strong the danger is on the player, and what that gives is yours to decide.

```java
context.offer(DangerRating.class, 0, new DangerRating() {
    public Optional<Rating> rating(PlayerId player, String danger) {
        return vacuumBorn(player) && danger.equals("multiversaltale:pressure")
                ? Optional.of(Rating.IMMUNE)
                : Optional.empty();
    }
});
```

The first source with something to say counts: the higher link priority, then the mod id first in the alphabet. A source
that throws counts as not there, so the next one is asked; if none answers, the rating is Normal. It is asked on the
thread of the player's world, so answer from memory: at most once a second while the danger reaches the player, and when
the player looks at a place's details, which mark the dangers there. A source that throws or takes over 10 ms five calls
in a row for one danger is not asked again until its mod is loaded again or the server restarts. `exposed` is counted on
its own: one that fails there is still asked for ratings.

With HelixCore there, MultiversalTale itself answers `until` with HelixCore's flags: `"until": "mymod_hydra_dead"` ends
a zone once that flag is set. A HelixCore calendar with seasons also decides the season in the main world. Admins can
switch this link off with the others.

With TechnicalCore there, its solar panels follow our places: the sun is as strong as the place's sheet says next to
Earth's 1,361 W/m2 (1 where the sheet does not know), and while our solar eclipse runs in the main world it is what the
Moon leaves of the Sun. An eclipse started by hand has no orbit behind it, so it runs as a central one over its own
length. Worlds that are not ours count as Earth. It has its own link switch. In open space the clock keeps running
at Hytale's own day length, but the sky is fixed at noon for each player there; solar panels there give power at
any hour, not seen in game yet.

## Places

When a world cannot open, or a place has no safe spot to arrive at, trips there get the same answer from memory for
10 seconds, so a portal block that calls all the time costs nothing. `/places reload` forgets it.

`places().register(modId, priority, sheet)` adds a place from the JSON text of a place sheet, the same text as a file
in `places/`. A wrong sheet is refused and the message starts with the field. Ids starting with `multiversaltale` are
ours. An id has at most 64 characters and `modId` no control characters. Every method here that takes a `modId` refuses
`multiversaltale`: our own entries have no switch. The `modId` is only what the caller says, not
proof of who calls. Register in your setup, before Hytale opens saved worlds; its terrain and weather come from your
asset pack.
Admins change your place with `places/<mod>.<name>.json`.
A sheet may give `airDensity` in `kg/m3`; without it `worlds().at(world)` says it is unknown.
`pressure` decides where heat and cold come from. Below 100 Pa a body in the sun is as hot as `sunlight` makes it, and in
shade it has `temperatureMin`. From 100 Pa up to 6,266 Pa (about 6.3 kPa) there is still no air to live in, but enough to hold a
temperature: `temperatureMax` in the sun, `temperatureMin` otherwise, and `sunlight` is not used. An unknown value adds
no danger.

An own-land realm is the exception: with breathable air its `temperatureMax` and `temperatureMin` still burn in the sun
and freeze in the shade, using the same cold and heat danger, suits, race protections, warnings and admin settings as
everywhere else. Planets, moons, open space, stations and hidden layers are unchanged.

A `floating` place below 100 Pa is different, because there the star's light decides, not the temperatures. With
`sunlight` under `starlight.cold` it is cold, in sun and shade. From `starlight.heat` the sun heats, growing to full at
`starlight.full`. In between is neither, and from `starlight.cold` up shade is neither. The default is
`"starlight": { "cold": 4000, "heat": 9000, "full": 18000 }` in `W/m2`, and it needs `0 < cold <= heat < full`. A sheet with
`floating` and an unknown `sunlight` keeps the rules above. A room with pressure keeps the rules of rooms.

`eternal: "day"` or `eternal: "night"` fixes the sky at noon or midnight for each player there, whatever the world clock
shows. The clock keeps running: furnaces, crops and beds work, and the Realism day length still applies. `sunUp` answers
from the fixed sky — day never ends for eternal day, night never ends for eternal night — and TechnicalCore's solar
panels follow it: `alwaysDay` is true for eternal day, and panel strength is 0 at any hour for eternal night. Absent,
the place follows the world clock as before. No shipped place uses the field. Not seen in game yet.

A world stays with the mod and id it was made for, also while that mod is away. Another mod giving the same id, or
another id with the same world name (`a_b:c` and `a:b_c`), is off and `places().problems()` says why. While no world
exists, the higher priority wins, then the mod that comes first in the alphabet. Closing the returned handle takes the
place out, sends the players there back and leaves the world's files. A world that already exists and does not say
whose it is goes to no mod: your place is off, the world loads as it always did, and `places().problems()` says why.

A problem that switched a place off names its id in `place()`; the Places page shows that place as unavailable, and only those who may reload read why.
`list()`, `get(id)`, `whyUnavailable(id)` and `problems()` read what the Places page shows.
`universeOf(place)`, `counterpart(place, universe)` and `sourceOf(counterpart)` read the pairs of another universe;
they are empty while "Other universes" is off. A counterpart's id goes to `travel` as any other. `reload(player)` needs the
same right as `/places reload`.

`PlaceEntering` lets your mod keep a player out. It is asked before anything is opened, saved or moved, by every way to
a place: the page, `/places go` and `travel()`. `cancel(reason)` refuses, and the player reads your reason, or a plain
sentence of ours if it is blank. Write it in their language. Each listener gets an event of its own on a thread of its
own, so go to the world's thread yourself to read the player. It has one second; one that is slower or throws refuses
nothing, so do not rely on it as your only lock on something dangerous. Do not charge there: the trip can still fail.
The way back is never asked about. A teleport request never enters a place, and an admin's `/tp` or ControlCore's
Players screen does not ask.

`travel(player, id)` takes a player to a place, for your block or item, and `goBack(player)` takes them home. Call both
on the thread of the player's world. All checks of the Places page apply and cannot be switched off, and the player is
told the reason in the chat. ControlCore's teleport requests are held to our rules inside a place: whoever would be moved
needs the permission for that place, and is not stranded, on a trip or in a closed place. They are told only that it
could not be done. A request never enters a place from another world, and one in any other world is not ours to refuse.
It needs `ofatech.multiversaltale.travel`, or for one place
`ofatech.multiversaltale.travel.<mod>.<name>`, which nobody has by default. An answer of `ASKED` means the player was
told which of our dangers they are not protected from. A call takes them anyway if it comes 1 to 30 seconds later and
the player has been more than 3 blocks from where they were asked, and either came back or calls from there. How often
you call makes no difference, so standing in a portal is never an answer. The player can also use `/places go`.

## Realms

A realm can be a hidden layer of a world or a place with its own world. `api.realms().of(player)` returns the hidden layer first, otherwise the own-land realm the player stands in. `enter(player, id)` and `leave(player)` support both. Entry by API requires neither `playersMayEnter` nor travel permission. For own land, `enter` returning `OK` means travel started; arrival can still fail. `leave` leaves a hidden layer first or starts the trip home from own land. `RealmEntering` can be cancelled for both kinds, including when `/places go` enters own land. `RealmLeft` reports leaving a layer or moving out of an own-land world.

A sheet for it:

```json
{
  "id": "mymod:veil",
  "name": "server.places.veil.name",
  "place": false,
  "in": "multiversaltale:moon",
  "realm": { "chat": "in", "playersMayEnter": true, "useBlocks": false, "stayOnDeath": false }
}
```

`in` names the world. `seeing`, `chat`, `voice` and `hitting` each say what crosses: `both`, `in` (only from outside to inside), `out` or `none` (the default). `useBlocks` (default false) lets people in the realm use, break, place and pick up blocks, which every layer shares; without it they also pick up no dropped item by key, and are told why once. Private messages cross realms on purpose, as help calls do. ControlCore's teleport requests work only between two in the same layer: one can still be sent, and is refused when accepted, or just before the move, without saying where the other is. `stayOnDeath` defaults to false.

A hidden layer can be watched from outside. `"watchers": ["<player uuid>", ...]` in `realm` names who may, by `/realm watch <id>` or the Places page; admins always may. `watch(player, id)` lets your mod decide instead, `unwatch(player)` stops it and `watching(player)` tells which. A watcher sees who is inside and is never seen, read, heard or hit from inside; nobody reads or hears what the watcher says, and they use no block, hit nothing and travel nowhere. They are held by ControlCore's `PlayerActsApi` with `/realm` as the way out, which does not stop an admin's commands or ControlCore travel and messages. It ends when they leave the world or the server, enter a realm, lose the right, or the realm or our mod stops. Hidden layers are restored on rejoin, but end on death unless `stayOnDeath`, when the player moves to another world, when the layer is removed, or when the mod stops while the player is online.

Not separated until seen in game, so they can only say `both`, which is also what leaving them out means: `creaturesAndItems` (Hytale does not say who made one, so every layer shares them), `sounds`, `particles`, `systemMessages`, `collision`, `creatureNotice`, `walkOverPickup`, `weather`, `time`. Also not separated until seen in game, with no sheet field: what a hit starts besides its damage (a weapon's own effect, such as poison or slowing), harm with no player as its source (what a player placed, explosions: they can also damage the blocks of a realm's world, since Hytale does not say who caused one), a voice another mod sends to listeners it names, such as a radio.

For a realm with its own land, use an ordinary place sheet with `world` and add `"realm": {}`. The only field inside
`realm` is `playersMayEnter` (boolean, default false). `/realm enter` and **Enter realm** on the Places page use this
flag (admins always may enter) and ask about unprotected dangers before moving the player. `/places go` still needs
travel permission. `/realm leave` and **Leave realm** can take a player home without travel permission or a sheet
setting. Travel between own-land realms preserves the first return point. It survives logout and restart, and the
player rejoins in the realm. Death there sends the player home after respawn, or after their ghost ends; inventory
rules are unchanged. For a missing point or return world, ordinary travel fallbacks apply. Realms with own land
cannot be watched. `places().get(id)` and
`places().list()` include own-land realms. Their `PlaceSheet.realmPlayersMayEnter()` is present (including false), and
`realmParent()` gives the optional `in` on the Places page. A hidden layer can use the own-land realm's id in its `in`.

An own-land realm has no orbit or sky position and is absent from `worlds().bodies()` and station link choices.
An `orbit` on its sheet is reported and ignored, as with a layer. An ordinary body's `in` or `orbit.around` naming a
realm is also reported and ignored: the realm is a Places page entry, not a body. An admin override that would give an
orbiting place a `realm` is ignored in full; on an orbitless place the override may add `realm`, or use `"realm": null`
to remove an original own-land realm marker.

### Entering a realm after death

On an own-land place sheet, `"realm": { "death": {} }` opts every death in to death travel, and
`"realm": { "death": { "standing": "mymod:karma", "atMost": -50 } }` or `"atLeast": 50` opts in only deaths whose
standing is in range. The standing must be registered with HelixCore, and a sheet with a standing but no limit
is refused. Without HelixCore, or with one too old for standings, a sheet with a limit matches nobody and there is
no error. The server setting **Realms: the dead** (`multiversaltale:realms-dead`) is off by default. When enabled,
any death outside a realm can match, regardless of the Ghosts setting, the killer, claims, `playersMayEnter`, or
travel permission. Watching a hidden layer is still standing outside it. A death inside either kind of realm
matches nothing.

The highest-priority matching sheet wins, then the first ID alphabetically. The choice is saved at death.
The player gets Hytale's death screen and ordinary respawn before travel; a match does not become a ghost.
Worlds with their own death mode keep their rules, and travel waits for the player to return to play. A disconnect
or server stop leaves the trip due for the next join. Cancelling `RealmEntering` or `PlaceEntering`, removing
the destination realm, or a failed trip clears the choice. An airless respawn still sends the player home if
the realm trip is cancelled or fails.

A successful trip tells the player to use `/realm leave`. An existing return point stays; if there is none, an
ordinary world's respawn spot becomes the return point. A player already in a place without a return point can
leave for the main world's entrance. Hidden-layer sheets cannot set `realm.death`. `realm.death` supports `{}`
and `{ "standing": id, "atMost": n }` or `{ "standing": id, "atLeast": n }`; atMost and atLeast are mutually
exclusive.

## Realm portals and leave blocks

A content pack may put our `MT_EnterRealm {"Realm": id}` interaction on its own block or item to enter an own-land realm,
and `MT_LeaveRealm` on its own block or item to leave it and go home exactly as `/realm leave` does. The interactions
run on the world's thread and never block it; no block of our own ships.

The sheet must say `"realm": { "portal": true }`. `MT_EnterRealm` is refused, with one clear message per use at most,
when the realm is unknown, not own land, or its sheet has no `portal: true`. When allowed it replaces the
`ofatech.multiversaltale.travel` permission and does not require `playersMayEnter`; the pack's portal is its own way in.
All other rules of the existing own-land entry apply: ghost, watcher, travel cooldown and combat refusals, the danger
"ask first" question, `RealmEntering`/`PlaceEntering` cancellation, and the return-point rules. Using it while already
in that realm, or while a trip is pending, moves nothing and sends no new message. A portal for a hidden layer is
refused.

In another player's claim both interactions are refused, and `MT_LeaveRealm` does nothing for 5 seconds after arriving;
`/realm leave` always works.

`MT_LeaveRealm` works without any permission: from own land it starts the trip home by the same code path as
`/realm leave`; outside any realm it says so briefly.

```json
{
  "id": "mymod:hell",
  "name": "server.places.hell.name",
  "world": { "terrain": "Hell", "weather": "Hell_Sky" },
  "realm": { "playersMayEnter": false, "portal": true }
}
```

## Space

`space()` is for players out in space: `state` gives what their `/space` page shows, and `call`, `returnHome`, `giveUp`,
`shareAir` and `pull` do what the `/space` commands do. No permission is checked, so your mod decides who may use them.
`push` adds speed to a floating player, without gas, and takes nobody above 20 blocks/s.

## Using it from another mod

1. **Repository and dependency** (GitHub Packages needs a token with `read:packages`):

   ```kotlin
   repositories {
       maven {
           url = uri("https://maven.pkg.github.com/OFA-Tech/MultiversalTale-HytaleMod")
           credentials {
               username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
               password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
           }
       }
   }
   dependencies {
       compileOnly("net.ofatech:multiversaltale:0.1.0")
       vineImplementation("net.ofatech:multiversaltale:0.1.0") // run it in your dev server (not vineMod: see docs/platforms.md)
   }
   ```

   Until a release is published, run `./gradlew publishToMavenLocal` in this project and use
   `mavenLocal()` in the other mod instead of the GitHub Packages repository. Once releases exist you
   can also download the jar and use `compileOnly(files("libs/MultiversalTale-0.1.0.jar"))`.
2. **Manifest.** Use `manifest_dependencies = OFATech:MultiversalTale=>=0.1.0`, or
   `manifest_opt_dependencies` if your mod should work without it.
3. **Code.**

   ```java
   @Override
   protected void start() {
       MultiversalTaleApi.find().ifPresent(api -> {
           api.events().subscribe(PlayerJoined.class, event -> {
               // event.player()
           });
       });
   }
   ```

   `get()` throws if the mod is not loaded or not set up yet; `find()` returns empty instead. With an
   optional dependency, keep calls to our classes in a separate class that you only touch after
   `PluginManager.get().getPlugin(PluginIdentifier.fromString("OFATech:MultiversalTale"))` is non-null.

## Rules for maintainers

- Only interfaces and the provider live in `api`. Add a method to the interface and implement it in
  the service; never copy models.
- Everything public in `api` (and the `domain` types it exposes) has Javadoc.
- Semantic versioning on `MultiversalTaleApi.VERSION` and the mod version. Removing or changing a method is
  a major version bump; adding one is minor.
- The API is published at the end of `setup()` and withdrawn at the start of `shutdown()`.

## Publishing

`maven-publish` publishes `net.ofatech:multiversaltale` (the plugin jar plus sources and javadoc). The
artifact id is `mod_id` in lower case.

Pushing a `vX.Y.Z` tag runs `.github/workflows/release.yml`, which publishes to GitHub Packages and
attaches the mod jar to a GitHub Release (see "Releasing" in the README).

## Stations

`stations()` lists players' space stations: `list()`, `of(player)` and `at(spot)`. Only open stations are listed. `link()` is the id of the body a station goes with in open space, empty when it stays still.

- `gravityGenerators(station)` returns the block positions and states of loaded generators in an open station.
- `hasGeneratorWeight(feet)` checks whether those feet are in a known closed room covered by a running generator. It
  does not start a room search.
- `switchGravity(actor, block, on)` requests a switch on the block's world thread. Pass the integer block position as a
  `Spot`. Only the station owner or a recorded trusted member may switch it.
`linkChoices(actor, station)`, `previewLink(actor, station, body)` and `follow(actor, station, body)` change it; the actor must be the station's owner or an admin, and `""` is nothing. No station can follow a star (the Sun, or a body with a `luminosity`): none is listed, asking for one fails with `Station.Star`, and a saved link to one becomes `""`. `previewLink` completes off the calling thread. `follow` is refused during a hit and in the 24 hours before an announced one.
The events `StationCreated`, `StationTransferred` and `StationClosed` are told on the news thread.
