# Settings

Admins change them in ControlCore's panel, under **Places**. Other mods can add dangers, weather kinds and sky events;
each gets its own switch there.

| Setting | Key | Default | What it does |
|---|---|---|---|
| Danger: no pressure | `multiversaltale:pressure-danger` | off | Whether it harms players |
| Danger: no pressure, speed | `multiversaltale:pressure-danger-speed` | 1.0 | 0.1 to 10; 2 is twice as fast |
| Danger: no air | `multiversaltale:air-danger` | off | Whether it harms players |
| Danger: no air, speed | `multiversaltale:air-danger-speed` | 1.0 | 0.1 to 10; 2 is twice as fast |
| Danger: cold | `multiversaltale:cold-danger` | off | Whether it harms players |
| Danger: cold, speed | `multiversaltale:cold-danger-speed` | 1.0 | 0.1 to 10; 2 is twice as fast |
| Danger: heat | `multiversaltale:heat-danger` | off | Whether it harms players |
| Danger: heat, speed | `multiversaltale:heat-danger-speed` | 1.0 | 0.1 to 10; 2 is twice as fast |
| Danger: radiation | `multiversaltale:radiation-danger` | on | Whether it harms players |
| Danger: radiation, speed | `multiversaltale:radiation-danger-speed` | 1.0 | 0.1 to 10; 2 is twice as fast. Only for other mods' radiation zones; a place's dose does not change |
| Length of days | `multiversaltale:realism` | balanced | real, balanced or off |
| Highest jump | `multiversaltale:jump-cap` | 20 | 3 to 20 blocks; a game choice, not science |
| Drifting: drag | `multiversaltale:drift-drag` | 0 | 0 to 50 percent of the speed lost each second; a game choice, not science |
| Sky events | `multiversaltale:sky-events` | on | Eclipses and other events show in the sky |
| Sky events: notice | `multiversaltale:sky-notices` | on | Players are told one game hour before |
| Sky and season notices | `multiversaltale:my-sky-notices` | on | Each player's own switch |
| Open-space body style | `multiversaltale:my-body-style` | round | Planets, moons and stars as balls (`round`) or cubes (`blocky`), each player |
| Stars below in open space | `multiversaltale:lower-stars` | on | Show me stars below me too (each player). |
| Seasons | `multiversaltale:seasons` | on | The year has seasons |
| Seasons: crops | `multiversaltale:season-crops` | on | Crops follow the seasons |
| Length of the year | `multiversaltale:year-days` | 0 | 0 is 365 days, else 8 to 364. On balanced |
| Moon and eclipses | `multiversaltale:moon-eclipses` | real | real or more. On balanced |
| Our own moon pictures | `multiversaltale:own-moon-pictures` | off | Eight moons; the month on balanced is 29 days, or 9 with more |
| Weather: storms | `multiversaltale:weather-storm` | on |  |
| Weather: auroras | `multiversaltale:weather-aurora` | on |  |
| Weather: meteors | `multiversaltale:weather-meteors` | on |  |
| Weather: tornados | `multiversaltale:weather-tornado` | on |  |
| Weather: dust storms | `multiversaltale:weather-dust-storm` | on |  |
| Weather hurts players | `multiversaltale:weather-hurts-players` | off | Lightning, meteors and tornados can hit |
| Weather breaks blocks | `multiversaltale:weather-breaks-blocks` | off | Craters, and tornados strip leaves |
| Emergency call: reach | `multiversaltale:call-reach` | 512 | Blocks, 16 to 10000 |
| Emergency call: wait | `multiversaltale:call-wait` | 60 | Seconds, 5 to 3600 |
| Travel during a fight | `multiversaltale:travel-in-fights` | off |  |
| Survivor's return: wait | `multiversaltale:survivor-wait` | 10 | Minutes, 1 to 1440 |
| Safe return instead of drifting | `multiversaltale:safe-return` | off | On or off |
| Space station: hit by bodies | `multiversaltale:station-hits` | close | close or off |
| Space station: air for a micro-planet | `multiversaltale:micro-planet-air` | 30000 | 1 to 1000000. A micro-planet whose known air stays below half for 72 real hours becomes an ordinary station again, after a warning; only checked time counts, so this can take weeks; the warning shows the hours left. |
| Space station: how many each | `multiversaltale:station-limit` | 1 | 1 to 10 |
| Space station: iron bars | `multiversaltale:station-iron` | 40 | 0 to 999 |
| Space station: copper bars | `multiversaltale:station-copper` | 20 | 0 to 999 |
| Ghosts | `multiversaltale:ghosts` | off | on or off |
| Ghosts: distance | `multiversaltale:ghost-range` | 32 | 8 to 128 |
| Ghosts: minutes | `multiversaltale:ghost-minutes` | 10 | 0 to 120 |
| Realms: the dead | `multiversaltale:realms-dead` | off | A realm whose sheet takes every death means nobody who dies becomes a ghost |
| Example realm | `multiversaltale:example-realm` | off | A calm pocket dimension players may enter with /realm enter and leave with /realm leave. Off: it does not show on the Places page or in /realm, and no world is made for it. |
| Other universes | `multiversaltale:other-universes` | off | Admins may visit a Mars of another universe, where it is always night. Off: it is not listed and no world is made for it; whoever is there can still go back. |
| Rooms: size | `multiversaltale:room-size` | 4096 | Blocks of air, 64 to 32768 |
| Rooms: distance | `multiversaltale:room-reach` | 64 | Blocks from the Air Maker, 8 to 127 |
| Rooms: search speed | `multiversaltale:room-speed` | 2000 | Blocks per world and tick, 100 to 20000 |
| Rooms: blocks that leak | `multiversaltale:leaky-blocks` | none | Block ids that let air through |
| Cold water | `multiversaltale:cold-water` | off | On a cold place, water is the strongest cold; off by default |
