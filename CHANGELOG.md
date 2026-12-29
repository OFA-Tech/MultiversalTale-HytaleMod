# Changelog

## Unreleased

- The Places page no longer disconnects you when a place is listed four or more levels deep, such as a realm inside
  other realms. Not seen in game.
- The ground of "Mars, always night" should be lit like a clear night, under the same black starry sky. A world made
  before this keeps its old night. Not seen in game.
- Addons can read which universe a place is in and which place repeats which (`PlacesApi.universeOf`,
  `counterpart`, `sourceOf`), and send a player to a counterpart with `travel`, through the usual checks.
- Our moon pictures are now pure grey and have lost their slight tints. Not seen in game.
- Planets and moons are now grey art, coloured by the game, so that a server pack can give them other colours. They should look about as before. The blocky Sun now glows like the round one. Not seen in game.
- Server packs can describe another universe on a sheet: which places it repeats and what differs there. A repeated place keeps the values its world was made with. Not seen in game.
- Dying in open space no longer puts you on the Moon on the way back: you go straight home. Not seen in game.
- Open space, blocky style: planets and moons are darker so that they do not glow like stars, and the blocky Earth has green land on a blue sea. Not seen in game.
- Another universe, first step: a server setting, off by default, lets admins visit a Mars where it is always night, in its own world. Not seen in game.
- Giving up: a slider held too long is now answered as too long, not too short, and counts again only after it is moved off the end. Not seen in game.
- Open space: each player can choose "blocky" instead of "round" for how planets, moons and stars look ("Open-space body style" in the settings). Round stays the default. Not seen in game.
- While you are stranded, the Space page now has your ways out: call your group or everyone nearby, go back
  (with the minutes left), and give up by holding the slider. The answer to a press is also shown on the page, because chat is hidden while a page is open. Not seen in game.
- Open space now looks like night, with a see-through top of the sky so that stars show. Sunlight, heat and solar power there are counted as before. Planets and moons there are lit by themselves, so they can be read at night. Small stars are also drawn below you there, which each player can switch off. Our Sun is drawn there as a ball, in the colour its heat gives, where its light and heat come from, and Hytale's own sky sun is hidden. Fixed: the Sun and the planets no longer show twice, one above the other. A few small stars now also start just above eye level. The fix and the added stars are not seen in game.
- The message a stranded player gets for a refused command now names the ways out (`/space call`, `/space return`, `/space giveup`) instead of pointing at `/space`, which does not list them. Seen in game in English on 2026-12-29 with one player, before the closing full stop was added.
- The Places page opens on the place you are in. In a world that is no place, such as the main world, it opens on the Earth, and on the first entry of the list when there is no Earth. Not seen in game.
- Open space: floating is now sent to the player's game as their whole speed, because the old way left a player falling for ever. A player who travels in also starts at rest. Seen in game on 2026-12-29 with one player, no suit, at about 200 to 1000 frames a second: a traveller arrived without falling, drift speeds of about 3 blocks a second were kept east, south, up and down, and a stop held at once sideways. At rest the player still sinks slowly, about 0.036 blocks a second. Low frame rates have not been tried.
- The Moon's clock no longer stands at noon, jumping back about once a minute, during a new world's first day with the five-day month. The Moon also moves along its orbit that day instead of standing at full.
- A place's world now has its day length and time as soon as it opens, not up to a minute later. Seen in game on 2026-12-28: the clock running on the first day and being set when the Moon opened. Not checked: the Moon moving along its orbit on day 1, later days and a restart.

- New admin setting "Space station: air for a micro-planet" (`multiversaltale:micro-planet-air`), default 30,000 blocks of air, 1 to 1,000,000. Used by the micro-planet shrink rule below. Players cannot make a micro-planet yet; not seen in game yet.

- A micro-planet whose known station air stays under half that threshold for 72 real hours becomes an ordinary station again at its current logical spot, after a warning in chat. Unknown air neither adds nor resets the count; known air at or above half resets it to zero; server-off time does not count. The 72 hours count only while the air can be checked, so for a station nobody visits it can take weeks; the warning shows the hours left. Players cannot make a micro-planet yet; not seen in game yet.

- Model asset keys now match Hytale's casing (MT_Body_Uranus, not MT_Body_uranus), so the server no longer warns that an asset key has an incorrect format. Not seen in game.

- New admin setting "Cold water" (off by default). With "Cold" also on, a player whose feet are in water on a place whose coldest temperature is known and below 0 C gets the strongest cold. Suits and rooms protect exactly as from other cold; lava, other fluids and empty cells do nothing. Not seen in game yet.

- The Places page lists open space stations you own or are trusted on. The list is private and offers no new travel action. Not seen in game yet.

- Guide pages in ControlCore's hub: Places, Dangers, Suits and Rooms. Each danger says what it does and how a suit or a room protects against it, with fill times, warning times and suit coverage taken straight from the mod's own rules. Not seen in game yet.

- A claimed bed can keep you on an airless world after respawn when you land in a sealed room that still holds air.
  This also works at a station you can visit. Leaking rooms and switched-off machines send you home; a successful
  bed respawn keeps your way back. Not seen in game yet.

- Station gravity: existing stations float until you place and switch on a Gravity Generator. It gives normal weight in
  closed station rooms, even without air. Open decks still float. The generator starts off; the owner and trusted
  members can switch it. With TechnicalCore installed it needs 100 W. Not seen in game yet.

- A place's higher or lower jump is now a ControlCore movement factor on each player, so it combines with the
  admin's jump percent and other mods' factors (at most 5 times in all) and a freeze wins. It starts up to two
  seconds after arrival. Not seen in game.
- A player an admin froze in ControlCore is now held still in open space: drifting and thrusters no longer move
  them. Not seen in game.
- Realms: a place sheet can describe a layer of a world. Enter with `/realm enter`, the Places page or `realms()`; players only where the sheet says `playersMayEnter`. People in different layers do not see, chat with, hear or hit each other, and someone in a realm leaves the world's blocks alone unless the sheet allows it. Teleport requests between layers are refused. Creatures, items, sounds and weather are shared by every layer. Admins, and players a sheet names in `watchers`, can watch a realm from outside with `/realm watch`, and can do nothing else while they do. Not seen in game yet.
- Own-land realms: add `realm` to a place sheet with a `world` to list it under its `in` on the Places page. Enter
  by `/realm enter`, the Places page or `realms().enter`; `/places go` keeps ordinary travel permissions. Leave
  through `/realm leave`, the page, or by respawning after death. Trips between realms keep the first return point.
  These realms cannot be watched and stay out of sky and station links. Not seen in game.
- A content pack's own block or item can use our `MT_EnterRealm {"Realm": id}` interaction to enter an own-land realm
  whose sheet says `realm.portal: true`, and `MT_LeaveRealm` to leave it and go home exactly as `/realm leave` does.
  The portal replaces the travel permission and does not require `playersMayEnter`. Unknown realms, realms without their
  own land, and sheets without `portal: true` are refused with a message. Not seen in game.
- Own-land realms: `temperatureMin` and `temperatureMax` now burn and freeze even where the air is breathable, using the
  same cold and heat danger, suits, race protections, warnings and admin settings as everywhere else. Planets, moons, open
  space, stations and hidden layers behave exactly as today. Not seen in game.
- New admin setting "Realms: the dead" (off by default). A realm whose sheet says `"death": {}` takes every death of a
  player who dies outside any realm: after the ordinary death screen and respawn, the player is moved to the realm and
  never becomes a ghost. The choice survives a disconnect or server stop, and the player's way home is kept. Worlds
  with their own death mode keep their rules. Not seen in game.
- A death sheet can also limit by a HelixCore standing: `"realm": { "death": { "standing": "mymod:karma", "atMost": -50 } }`
  takes deaths at that standing or below, and `"atLeast": n` takes deaths at that standing or above. atMost and atLeast
  cannot both be given. The standing must be registered with HelixCore, or the sheet matches nobody and is listed among
  the place problems; without HelixCore, or with one too old for standings, it matches nobody with no error. Not seen in game.
- Ghosts and stranded players can no longer use another player's claim through trust, type commands, use ControlCore's
  warps, spawn or teleport requests, or send private messages. A ghost keeps `/ghost` and a stranded player keeps
  `/space`. Admins are not stopped, except on claims while admin mode is off. A ghost no longer starts on a claim that
  only trust lets it use. Needs ControlCore 0.29.0. Not seen in game.
- A dust storm on Mars now has its own reddish weather, with sight ending near 96 blocks. Mars still does not ship with
  dust storms; an admin adds them. Not seen in game yet.
- A station can no longer follow a star: none is offered, and one that did now stays still where it was. Not seen in
  game yet.
- A station closed by a micro-planet moves whoever is on it beside the planet or moon nearest the station, not beside
  the Moon. A planet or moon still closes it beside itself. Not seen in game yet.
- New admin setting "Drifting: drag" (0 to 50 percent a second, 0 as before). Not seen in game yet.
- New admin setting "Highest jump" (3 to 20 blocks, 20 as before). Not seen in game yet.
- For other mods: a body's mass, mean temperature, air molar mass and albedo, where NASA gives them, and the speed
  needed to leave it (`SkyBody.physics()` and `escapeSpeed()`), its speed on its orbit (`orbitSpeed(around)`) and
  the height of a synchronous orbit (`synchronousAltitude()`). Needs a ScienceCore that has those two formulas.
- In open space every star now gives light and heat, each by its own strength and distance and with its own shade. Another mod makes a star by giving its sheet a `luminosity`. With only our Sun nothing changes. Planets and moons keep their own values. Not seen in game yet.
- In open space the clock keeps running at Hytale's own day length: furnaces, crops and beds work there. Only the sky stays fixed at noon for each player in it, and leaves again on a planet or after rejoin. Solar panels there give power at any hour. Not seen in game yet.
- A place sheet can set `eternal: "day"` or `eternal: "night"`: the clock keeps running, but each player there sees a fixed sky at noon or midnight, cleared when they leave. `sunUp` answers from the fixed sky: day never ends for eternal day, night never ends for eternal night. Solar panels: TechnicalCore's `alwaysDay` is true for eternal day; for eternal night panel strength is 0 at any hour. No shipped place uses the field. Not seen in game yet.
- One damaged record no longer stops the rest: in `stations.json` a player name that cannot be read is skipped (an owner's leaves their station set aside until the file is mended), with a copy of the file kept first; in `launch-bases.json` the other bases can be placed and removed again. The log names what was skipped.
- Lightning, meteors and another mod's strikes that were already marked no longer come once nobody is within 96 blocks of the spot.
- One unreadable entry in `players.json` no longer empties everybody's: only that entry or value is skipped, the file as it was is kept as `players.json.skipped`, and the log says how much was skipped.
- A body or star from another mod that is too wide for its room in open space gets no area (before, a traveller could arrive inside it); the log says so.
- Needs ControlCore 0.29.0 or newer. A refused teleport request now tells the traveller why: you are a ghost, stranded, already travelling, or not allowed in the place you are in.
- If ControlCore will not trust a station's member in its claim (its `claim-trusted` setting is too low), the log now says which station.
- A new station is only built where nothing is: something there, even one block or water, is left alone and the next spot tried (5 at most, then you are told and pay nothing). Undoing a failed purchase takes only the floor it placed. After a crash the log says where a half-made floor was left. Not seen in game yet.
- The radiation of a place now counts for ScienceCore's dose, halved by each full block above you (up to 4), and no
  longer fills a meter of ours. The radiation danger is on by default. A race's protection from it needs a HelixCore with
  the ScienceCore link. Not seen in game yet.
- The Places page shows, beside a place's real radiation, how fast it fills ScienceCore's dose bar at the server's pace.
- A place that names a weather file, terrain file or biome the game does not have is warned about once in the log
  after the server starts, and listed for admins with the other place problems. Not seen in game yet.
- For other mods: the season of a world now also tells the day of the year and the year number (`sky().season`).
- Admins can place a launch base, a small ready-made meeting point, in one of our places or in the main world, with `/launchbase` or the Places page, and remove it again. It only goes into empty space on even ground, its land becomes a server claim that anyone may use and only admins build on, and removing it takes only its own blocks. It has no storage. Other mods can do the same through `launchBases()`. Not seen in game yet.
- Example realm `multiversaltale:quiet_hollow`: a small, calm pocket dimension with flat ground, one sky and breathable air. Players enter and leave with `/realm enter` and `/realm leave`. Controlled by the new admin setting "Example realm" (`multiversaltale:example-realm`), off by default: with it off the realm does not appear on the Places page, in `/realm` or in the API, and no world is created. Not seen in game yet.
### Changed
- A sheet can say what it is in (`"in"`), so mods and admins can group places into galaxies, star systems or pocket dimensions on the Places page.
- A facts page says when a day there is very long and how long it is to play, from the server's settings. Venus now has its day length.
- The Places page is the star map: moons come under their planet, nearest first, and a chosen body says what it goes around and how far. A place that a fault switches off stays in the list as **Unavailable**; why is now read by admins only, also for a world that did not open.
- Ghosts, off until an admin turns them on: whoever dies stays as a ghost near the spot, unseen and unable to act, until they use **Come back to life**, `/ghost return` or the time is up. No ghost after a kill by a player (with HelixCore, also by a player's or a group's creature, summons included) or on claimed land you may not use, and none while the claims cannot be read. A ghost's typed commands are refused, other mods' too; their own screens and items may still work (not seen in game). Other mods can bring a ghost back (`ghosts().revive`).
- Admins can turn on a safe return: whoever drifts 16 blocks away from where they last stood in space is put back there. Off by default.
- You see the planets and moons in open space, growing as they come near, each spinning at its real rate (counted on Hytale's default 48-minute day), the nearer one in front. No Sun is drawn yet. Not seen in game yet.
- Open space is entered beside the body you come from, from the main world beside the Earth.
- Admins: open space is now laid out around the planets and moons. Something built there before, away from the Moon and
  from any station, may no longer be reachable. Its blocks stay saved.
- Whoever comes back to deep space where a planet or moon has moved to since they left is put beside it.
- Flying out of the surroundings of a moon or planet in open space moves you to the next one at the same spot, with your
  speed. Not seen in game yet.
- Space stations: buy one for 40 iron and 20 copper bars (adjustable) with **Space stations** on the MultiversalTale page or `/station`. One each, up to 8 members, claimed land, weight in rooms with air. Closing keeps the blocks and refunds nothing.
- A station's owner can change what it follows: one of the 5 nearest bodies, or nothing (**Follows** on the page, `/station follow`). No block moves. A station that follows nothing can be crossed by a body.
- In open space the map and compass mark other players where they really are.
- Open space is cold: without a suit you freeze there in the sun too, unless you are close to a star. Close to a star
  the sun heats you, you look on fire, and shade is the way out. The borders are `starlight` in the sheet.
- Seasons: only the main world and a place whose sheet names a season set have them. A tilted axis no longer brings them;
  the log names another mod's place that relied on it.
- A place with 100 Pa to 6.3 kPa of air takes its heat and cold from `temperatureMax` and `temperatureMin`, not from the
  sunlight.
- What our timers tell (sky, day and night, weather, places) now reaches listeners on a thread of its own, so a listener
  of another mod that hangs no longer stops our timers.
- Needs ScienceCore 0.4.0 or newer: body-water boiling pressure, the real month, the Celsius-to-kelvin danger
  thresholds, the open-space body size, and unit conversions all come from ScienceCore now. Game rules stay.

### Added
- Where no air holds the heat and the night temperature is unknown, shade is as cold as the sunlit side:
  Callisto and Io no longer stop being cold when you step out of the sun. Europa has its temperatures, and Io its night one.
- Five more places: Titan (thick, cold air nobody can breathe), Europa and Callisto (ice), Mercury and Io (lava in the
  low ground). The Places page also lists the rest of the solar system with its sourced values; nobody can go there and
  those values change nothing.
- In air nobody can breathe, a place's day and night temperatures apply, however thick the air is.
- Other mods can bring sky events of their own: rules for nights apart, moon phases and seasons, starting and stopping
  their own event, and a list of what is due. Each such event has a switch in ControlCore's panel.
- Everything our commands do can be done without typing: **Ctrl + F**, Mod Hub, **MultiversalTale** opens the Places and
  Space pages and helps a floating player nearby. [docs/screens.md](docs/screens.md) lists the control for each command.
  Not seen in game yet.
- Meteors fall on the Moon about every 4 real hours. They are for show: they hurt nobody and break nothing
  unless an admin switches that on. Mars starts with no weather. Not seen in game yet.
- The moon turns red only when a lunar eclipse is total; in a partial one it is only dimmed, and so is the daylight on
  the Moon. With the default settings every lunar eclipse that comes by itself is total, about every 146 hours of the
  world's clock. Not seen in game yet.
- While weather may hurt players, one meteor in four lands within 8 blocks of a player, with the same mark 5 seconds
  ahead. Not seen in game yet.
- "Our own moon pictures", a setting that is off until an admin switches it on: eight moons of our own, the true phase,
  and a month of 29 days (9 with "More eclipses") on Balanced. Not seen in game yet.
- Danger meters and drift speed are kept over a server restart. Not seen in game yet.
- In open space there is no gravity: a drifting player keeps speed and direction, and no planet or moon pulls them. Reaching 16 blocks above a body's surface still lands you there, if you may travel to it; a body you may not land on, or that cannot open, lets you pass through. Landing on the Earth takes you back to where you left it. Not seen in game yet.
- In open space the suit says when the Moon, or another body you may land on, is in the way back. Not seen in game yet.
- Open space has no day or night: the time stands at noon. Sunlight, cold and heat there follow how far from the Sun you are, and shade is what stands between you and the Sun's direction, though the sky's sun is drawn overhead. The Places page there shows how far a body is from where you are, and no day or night. With ControlCore 0.28.0 the time there cannot be changed by its commands. Not seen in game yet.
- `players.json` and `ore.json` carry a version number. A file from a newer version is left untouched.
- Other mods are told when a player enters or leaves a place (`PlaceEntered`, `PlaceLeft`).
- After a death in a place without air, respawn takes you back to where you left from. Not seen in game yet.
- Other mods can make their own items suits (`suits().register`), with their own cover and gas.
- Other mods can refuse a trip to a place (`PlaceEntering`), with their own words. The way back cannot be refused.
- The Moon and open space have their own black sky with stars, not Hytale's `Void` sky. Not seen in game yet.
- Mars: a world of its own with red ground and its own sky, real numbers with sources, and its two moons on the facts
  page. You travel there like to the Moon, by permission, until ships exist. Not seen in game yet.
- ControlCore's teleport requests cannot get around a place's travel permission, move a stranded player or act in a
  closed place. Requests in the main world are not touched. Not seen in game yet.
- Races and powers: another mod says how a player stands up to a danger (`DangerRating`), from immune to stronger, and
  hears how strong it is for the stronger. Not seen in game yet.
- With HelixCore, a zone's `until` is answered by HelixCore's flags, and its calendar decides the season of the main
  world. Its own link switch for admins. Not seen in game
  yet.
- With TechnicalCore, its solar panels follow the sun of each place (Mars gives 0.43 of Earth's), and dim in a solar
  eclipse, one started by hand too. Its own link switch for admins. Not seen in game yet.
- Fixed: with a shortened year, the next eclipse was not shown when it was more than 4,000 days away.
- Zones: a danger in one part of a place, from a file in the folder `zones` or from another mod (`zones().register`),
  with an optional end that another mod answers (`ProgressSource`) and a hint on entering. See docs/api.md. Not seen in
  game yet.
- Other mods can add weather kinds (`sky().addWeatherKind`). A place's sheet asks for one by its id; each gets a switch,
  and the switches for harm and for block damage apply to what the mod says it does. We cannot check what it really does.
  A hurting kind marks its spot first and strikes 3 seconds later.
  Other mods also hear `WeatherStruck`. Not seen in game yet.
- Storms and auroras: a place's sheet can ask for them (`planetWeather`), and the main world has a rare aurora at night.
  Nothing is broken, and nothing hurts unless lightning is switched on (below). Admins switch each kind off. Other mods can read the weather a world is
  made to show and hear it change. Not seen in game yet.
- Dust storms: a sheet can ask for `multiversaltale:dust_storm`, with its own switch. Poor sight only. No place ships
  with it. Not seen in game yet.
- Tornados: a sheet can ask for `multiversaltale:tornado`. A column starts near one player, one for each world, and crosses
  slowly under a storm sky; with weather
  hurting switched on it slows and hurts players near it, after the same warning as lightning. No push. With
  `multiversaltale:weather-breaks-blocks` on it also strips leaves and wild plants, hedges included unless claimed, never
  in the main world. No shipped place asks for it yet. Not seen in game.
- Season growth of crops stays within 0.1 to 5 times Hytale's own.
- Day and night for other mods and on the Places page now follow Hytale's sunlight, so it is never called night while the
  sun can still burn.
- Meteors: a sheet can ask for `multiversaltale:meteors`. Streaks fall under the place's own sky and hurt only with the
  same switch as lightning; no block changes. Storms and auroras now also cover a place's own sky, which hid them before.
  Not seen in game yet.
- Craters: with `multiversaltale:weather-breaks-blocks` on (off by default), a meteor leaves a small crater in natural
  blocks with a little ore, never in a claim unless an admin allowed it. Limits keep the ore from being farmed. Not seen
  in game yet.
- Lightning: with `multiversaltale:weather-hurts-players` on (off by default), a storm marks spots near players and
  strikes them 3 seconds later for a quarter of full health, which armour does not lower. A roof (not glass) or a full room protects. Nobody is hit
  in their first minute in a storm or under meteors, and they are warned; a teleport starts that warning again, and so does
  getting out of bed (read in Hytale's code, not seen) or joining. A strike that is more than 1.5 seconds late is dropped. A sky event with a kind needs a
  weather. Not seen in game yet.
- Other mods can read gravity, air and day length of the main world too, marked as game rules.
- Place sheets: one file per place, where every value has a unit and a source or is marked unknown. A wrong file turns
  off only its own place. A field we do not know is kept and named in the log and by `/places reload`, and the place
  still works.
- The Moon's sheet, and its jump, landing and day numbers. On the Moon and Mars players jump higher (13.2 and about 5.7 blocks on Balanced) and a full jump hurts nobody; falling looks as usual.
- Open space's sheet. A value can also be a game rule, which is kept apart from measured ones.
- Air: players choke in places without breathable air. Off until an admin switches on `multiversaltale:air-danger`, and
  not seen in game yet.
- Pressure, cold, heat and radiation: warnings, passing out, frostbite and harm in places without air. Each danger has its
  own switch and speed, all but radiation are off until an admin switches them on, and none has been seen in game yet.
  Texts are in English, Spanish and Brazilian Portuguese.
- One lasting world per place, made when it is first needed. One that cannot open says why and never stops the others.
- The Moon's ground: low grey hills of basalt and stone. Not seen in game yet.
- Drifting: in open space players keep their speed and direction until something stops them. Not seen in game yet.
- The Basic Space Suit and its Thruster Control, made at the Workbench. The suit gives air and pressure for 10 minutes,
  fills up again where there is air, and shows gas, speed and the distance to the last foothold. Each push or brake uses
  10 seconds of gas, and it asks first when only enough is left to get back. Not seen in game yet.
- Giving up: players who float with no way to move for 10 seconds can end it with `/space giveup`, a normal death. It asks
  first and is refused in a fight. Other mods can say that a player can still move (`CanMove`). Not seen in game yet.
- The survivor's return: players who stay alive in space for 10 minutes can go back to where they left the ordinary
  world without losing anything, with a button on the Places page or `/space return`. Only time online counts, and admins
  set the wait with `multiversaltale:survivor-wait`. Not seen in game yet.
- The emergency call: `/space call` sends a floating player's place, position, speed and gas to their group or to everyone
  nearby, with a marker that follows them. Passing out calls the group, and only the group; `/space call auto off` stops
  that. Groups come from mods that offer `GroupSource`. Not seen in game yet.
- Rescue: a floating player within 4 blocks of another can give them half of the difference between the two suits' air
  with `/space help <player>`, or pull them along with `/space help <player> pull`, only if they called for help or
  passed out. `/space help stop` lets go, from either side. Not seen in game yet.
- The Space page: `/space` shows your meters, suit gas, drift speed and the distance to your last foothold, and follows
  them while it is open. Not seen in game yet.
- For other mods: `space()` (state, call, return, give up, share air, pull, push) and the events `Drifting`,
  `PassedOut`, `EmergencyCalled`, `Rescued` and `GaveUp`.
- Return points: where a player left an ordinary world is kept until they are back in one, also while they are offline.
- Other mods can add places with `places().register`. A world stays with the mod and id it was made for, so a mod
  added later never takes it over.
- Blocks and items of other mods can start a trip and the way back, with the same checks as the Places page.
- A permission for one place: `ofatech.multiversaltale.travel.<mod>.<name>`.
- Travel to places and back: the player moves only when the other side is ready and a safe spot is found, and a trip that
  fails leaves them where they are. Refused in a fight unless an admin allows it with `multiversaltale:travel-in-fights`.
  Players whose place went away, while online or offline, land where they left the ordinary world. That includes places
  whose sheet is gone or broken after `/places reload`.
  Not seen in game yet.
- The Places page (`/places`): every place with its numbers, their sources and its dangers, and buttons to go, go back,
  call for help, choose who gets the automatic call and give up. `/places go`, `back`, `info` and `reload` do the same in
  the chat. Going needs `ofatech.multiversaltale.travel`, going back needs nothing. Not seen in game yet.
- Sky events and seasons as open lists: our three eclipses and four seasons, more from other mods through `sky()`, and
  admins' files in the folders `sky_events` and `seasons`, read again by `/places reload`, which also names what is wrong
  in them. `"enabled": false` switches an entry off. Our sky events change the weather of the worlds they are in, `/places sky` and the Places page say what runs and
  what comes, and admins start and stop events there (`ofatech.multiversaltale.sky.run`). Each player can switch the sky and season
  notices off for themselves.
- Seasons: the year has four, the Places page says which and for how long, and a new one is announced. Admins switch
  them off with `multiversaltale:seasons`. A mod with its own calendar gives it to us as a `SeasonCalendar` and decides the
  season of the main world.
- Crops under the open sky grow 1.5 times as fast in spring and half as fast in winter; water, fertiliser and other mods
  still count. That is everything that lists Hytale's `LightLevel` growth rule, tree saplings and the fishing trap
  included; berry bushes, mushrooms, cacti, lavender, sunflowers and tree sap stay as they are. A roof is anything that keeps the rain off a crop, so glass is not one. A field nobody was near grows by
  the seasons that passed. Admins change the numbers in a season set or switch it off. Nothing of it is saved in a world.
  Not seen in game yet.
- Dangers as an open list: other mods add their own through `dangers()`, and say how strong any danger is at a spot
  with `DangerSource`. Each new one gets a switch and a speed, off like ours. Not seen in game yet.
- The Places page and `/places sky` show the moon's phase as it is drawn, say when a world has no moon, and say whether
  how often eclipses come is as in reality or a game rule. Not seen in game yet.
- Other mods can read everything about a world with `worlds()`, never loading or changing it, and hear days, nights,
  changed places and players' dangers. A sheet can give `airDensity`. Not seen in game yet.
- Days of their own length: a Moon day lasts one month of the main world, 4 real hours, and it is noon on the Moon when
  the moon is full. Admins choose real, balanced or off with `multiversaltale:realism`. The time on the Moon follows the
  main world and stops with it, so change it there. Not seen in game yet.
- Rooms that hold air: the Air Maker, made at the Workbench from 12 iron and 8 copper bars, fills a closed room of up to
  4,096 blocks in 10 seconds. Inside there is no harm from missing air, pressure, cold or heat, and suits fill up. Doors
  and partial blocks count by their real shape; fences, bars, cages, ladders and leaves always leak. A hole leaves 10
  seconds of air with a warning, and the machine's page shows where the air goes. Admins set the size, the distance, the
  search speed and more leaking blocks (`multiversaltale:room-size`, `room-reach`, `room-speed`, `leaky-blocks`). Not seen
  in game yet.
- For other mods: `MultiversalTaleApi.rooms()`, the events `RoomFilled`, `RoomOpened` and `RoomEmptied`, and the services
  `AirMaker`, for machines of their own, and `AirTight`, for blocks that look different from how they work.
- A place whose terrain file names a missing biome stays closed, so it is never filled with other ground.

## 0.1.0

### Added
- The MultiversalTale project: identity, build, layered structure and the public API entry point
  (`MultiversalTaleApi`, `MultiversalTaleEvents`). There is no gameplay yet.
- Starting or stopping a sky event by command, page or API shows in ControlCore's History with who did it.
- Requires ControlCore 0.27.0 or newer and ScienceCore 0.3.1 or newer.
