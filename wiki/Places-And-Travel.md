# Places and travel

Each place has its own world, made when it is first needed. A trip moves you only when the other side is ready and a
safe spot is found. A trip that fails leaves you where you are. Travel is refused in a fight. Going back needs no permission. A fight also
stops the way back.

A day on another place has its own length. A Moon day lasts 4 real hours on the default setting. You jump higher where
gravity is low, up to 20 blocks.
Where a day lasts two main-world days or more, the facts page says so and how long that is to play, from the
server's own day length and realism setting. Venus says it too, though nobody can go there.

## Places you can visit

| Place | Gravity (m/s2) | Pressure (Pa) | Coldest (K) | Hottest (K) | Sunlight (W/m2) | Day (Earth days) |
|---|---|---|---|---|---|---|
| Callisto | 1.24 | 0 | unknown | unknown | 50.26 | 16.69044 |
| Europa | 1.31 | 0 | 50 | 140 | 50.26 | 3.525463 |
| Io | 1.8 | 0 | 90 | unknown | 50.26 | 1.762732 |
| Mars | 3.73 | 636 | 184 | 242 | 586.2 | 1.0275 |
| Mars, always night | 3.73 | 636 | 184 | 242 | 586.2 | 1.0275 |
| Mercury | 3.7 | 5e-10 | 93 | 703 | 9082.7 | 175.94 |
| Moon | 1.62 | 3e-10 | 95 | 390 | 1361.0 | 29.53 |
| Open Space | unknown | 0 | 116 | unknown | 1361.0 | unknown |
| Quiet Hollow | 9.81 | 101325 | 288 | 298 | 1361 | 1 |
| Titan | 1.35 | 162000 | 94 | 94 | 14.82 | 15.945448 |

## Open space

The time is counted as noon: there is no day or night, although the sky is drawn as night so that stars show. Sunlight follows where you are: 1,361 W/m² as far from the Sun as
the Earth is, more nearer, less farther out. Your shade is a wall or a planet between you and the Sun's true direction,
which is level with you, while the sky's sun is drawn overhead. The Places page there shows distances from where you are,
without day or night. With ControlCore 0.28.0 its commands cannot change the time there.

A place sheet can set `eternal: "day"` or `eternal: "night"`: the clock keeps running, but each player there sees a
fixed sky at noon or midnight, cleared when they leave. `sunUp` answers from the fixed sky — day never ends for eternal
day, night never ends for eternal night — and solar panels follow it (full power at any hour for eternal day, none at
any hour for eternal night). Only "Mars, always night" of another universe uses
the field.

### Your space stations

The Places page lists open stations you own or are a trusted member of. Other stations are private, even when an admin
opens Places. If you leave or are removed, the name is gone the next time you open the page. If you have no open
stations to see, the heading is hidden. The names are for reference; station travel is still on the **Space stations**
page and uses its usual permissions.

## Facts only

For the Sun, the planets and the moons the page also says where each one is now, seen from where you are: how far,
and whether it is seen by day or by night (less than 90 degrees from the Sun is day; this does not say whether it is
above the horizon, and nothing is drawn in the sky). Planets are measured in AU, a planet and its own moons in km. Planets go round on oval paths, moons on circles. All bodies start in one line at the world's first day: that is a game
rule, not the real sky. Planets speed up with a short year; moons keep their real period. There are no such lines when
the sky is left to Hytale.

The list on the Places page is also the star map: what is in or goes around something comes under it (galaxies, star systems, planets, moons, pocket dimensions,
however a mod or admin arranges them), nearest first. A place
that is switched off by a fault shows as **Unavailable**; only admins who may reload read why.

The Places page also shows these. Nobody can go there and the values change nothing.

| Place | Gravity (m/s2) | Pressure (Pa) | Coldest (K) | Hottest (K) | Sunlight (W/m2) | Day (Earth days) |
|---|---|---|---|---|---|---|
| Ceres | 0.28 | unknown | unknown | unknown | unknown | unknown |
| Deimos | unknown | unknown | unknown | unknown | unknown | unknown |
| Earth | 9.81 | 101325 | unknown | unknown | unknown | 1 |
| Enceladus | 0.11 | unknown | 72 | 72 | unknown | unknown |
| Ganymede | 1.43 | unknown | 90 | 160 | unknown | unknown |
| Jupiter | 25.92 | unknown | 165 | 165 | unknown | unknown |
| Neptune | 11.27 | unknown | 72 | 72 | unknown | unknown |
| Phobos | unknown | unknown | unknown | unknown | unknown | unknown |
| Pluto | 0.62 | 1.3 | 24 | 38 | unknown | unknown |
| Saturn | 11.19 | unknown | 134 | 134 | unknown | unknown |
| Sun | 274.0 | unknown | 5772 | 5772 | unknown | unknown |
| Another universe | unknown | unknown | unknown | unknown | unknown | unknown |
| Titania | 0.36 | unknown | unknown | unknown | unknown | unknown |
| Triton | 0.78 | unknown | 38 | 38 | unknown | unknown |
| Uranus | 9.01 | unknown | 76 | 76 | unknown | unknown |
| Venus | 8.87 | 9200000 | 737 | 737 | unknown | 116.75 |

`unknown` means no source we may use was found. We do not guess.

## Your own places

Admins and mods add places with a JSON file. See [For mod authors](For-Mod-Authors).

A place sheet with `world` and `"realm": {}` is a realm with its own land. The Places page lists it under the entry it
names with `in`. It has no orbit or sky position and cannot be watched. Use `/realm enter <id>` or **Enter realm**
when its sheet allows players or you are an admin. `/places go` works with ordinary travel permission. A hidden
layer can be part of an own-land realm. Travel between realms keeps the first return point: leave with `/realm leave`
or **Leave realm**, or return automatically after respawning. Logging out keeps your world and return point.

The realm's `temperatureMax` and `temperatureMin` burn and freeze even where the air is breathable, with the same cold
and heat danger, suits and race protections as anywhere else.

## Another universe

Off by default. When an admin turns on the server setting "Other universes", admins see "Another universe" on the
Places page. Its one place, "Mars, always night", repeats our Mars in a world of its own: the same kind of land and
the same values, but not the same map, and nothing built on one is on the other. It is not drawn in open space.
Turning the setting off keeps the worlds and the way back. Its ground light at night is not seen in game yet.

## Sources

The numbers come from these pages of US government science agencies, mostly NASA and JPL. NASA does not endorse this
mod.

- https://ssd.jpl.nasa.gov/planets/approx_pos.html (read 2026-12-26)
- https://ssd-api.jpl.nasa.gov/sbdb.api?sstr=pluto (read 2026-12-26)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/asteroidfact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/earthfact.html (read 2026-12-24)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/jupiterfact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/joviansatfact.html (read 2026-12-26)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/saturniansatfact.html (read 2026-12-26)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/uraniansatfact.html (read 2026-12-26)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/neptuniansatfact.html (read 2026-12-26)
- https://science.nasa.gov/photojournal/nighttime-temperatures-on-southern-io/ (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/marsfact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/mercuryfact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/moonfact.html (read 2026-12-24)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/neptunefact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/plutofact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/saturnfact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/sunfact.html (read 2026-12-24)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/uranusfact.html (read 2026-12-25)
- https://nssdc.gsfc.nasa.gov/planetary/factsheet/venusfact.html (read 2026-12-25)
- https://science.nasa.gov/jupiter/jupiter-moons/ganymede/facts/ (read 2026-12-25)
- https://science.nasa.gov/mercury/facts/ (read 2026-12-25)
- https://science.nasa.gov/neptune/moons/triton/ (read 2026-12-25)
- https://science.nasa.gov/saturn/moons/enceladus/ (read 2026-12-25)
- https://science.nasa.gov/saturn/moons/titan/facts/ (read 2026-12-25)
- https://ssd-api.jpl.nasa.gov/sbdb.api?sstr=Ceres&phys-par=1 (read 2026-12-25)
- https://science.nasa.gov/mission/europa-clipper/mission-faq/ (read 2026-12-25)
- https://ssd.jpl.nasa.gov/sats/elem/ (read 2026-12-25)
- https://ssd.jpl.nasa.gov/sats/phys_par/ (read 2026-12-25)
- https://www.jpl.nasa.gov/news/nasa-curiosity-first-mars-age-measurement-and-human-exploration-help (read 2026-12-25)
- https://www.nasa.gov/centers-and-facilities/johnson/spacewalk-spacesuit-basics/ (read 2026-12-24)
