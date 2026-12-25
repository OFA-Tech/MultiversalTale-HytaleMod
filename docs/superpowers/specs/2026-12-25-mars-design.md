# Mars

Date: 2026-12-25. Status: **approved by the lead on 2026-12-25,** with the answers under "Decided". Owner decision 8: the real solar system, starting with the Moon and
Mars. It builds on [places and the Moon](2026-12-24-places-and-moon-design.md) and
[orbits](2026-12-24-orbits-eclipses-seasons-design.md). **[call]** is a proposal; **[choice N]** is listed at the end.

## Goal

A player with a suit can travel to Mars, walk on red ground under a Mars sky, read real facts about it, and come back.

## The sheet

Source `nssdc-mars`: <https://nssdc.gsfc.nasa.gov/planetary/factsheet/marsfact.html>. Source `jpl-rad`:
<https://www.jpl.nasa.gov/news/nasa-curiosity-first-mars-age-measurement-and-human-exploration-help>. Both checked
2026-12-25. NASA's numbers ship with credit, as for the Moon.

| Field | Value | Source and note |
|---|---|---|
| gravity | 3.73 m/s2 | `nssdc-mars`, mean |
| pressure | 636 Pa | `nssdc-mars`, mean radius; 400 to 870 Pa over the seasons |
| air | CO2 95.1 %, N2 2.59 %, Ar 1.94 %, O2 0.16 %, CO 0.06 % | `nssdc-mars`, by volume |
| airDensity | 0.016 kg/m3 | `nssdc-mars`, +/- 0.006 |
| temperatureMin (night) | 184 K (-89 C) | `nssdc-mars`, one site (Viking 1) |
| temperatureMax (day) | 242 K (-31 C) | `nssdc-mars`, same site |
| sunlight | 586.2 W/m2 | `nssdc-mars`, 43 % of Earth's |
| dayLength | 1.0275 earth days | `nssdc-mars`, 24.6597 hours |
| radiation | 0.67 mSv/day | `jpl-rad`, Gale Crater, August 2012 to June 2013, no large solar storm |
| radius | 3396.2 km | `nssdc-mars`, equator |
| axisTilt | 25.19 degrees | `nssdc-mars` |
| orbit around the Sun | 227,956,000 km, 686.980 days, 1.848 degrees | `nssdc-mars`; does not face the Sun |

**Its moons**, two body-only sheets circling Mars, both facing it:

| | Distance from Mars' centre | Period | Tilt | Radius |
|---|---|---|---|---|
| Phobos | 9,378 km | 0.31891 days | 1.08 degrees | 11.2 km (mean of three axes, our working) |
| Deimos | 23,459 km | 1.26244 days | 1.79 degrees | 6.3 km (same) |

Nothing on this list is unknown. Not covered by any value: dust in the air, sky colour, ground material.

## What the Moon code already gives

With only the sheet, the ground and the names:

- Its own lasting world, travel, the way back, its own permission (`ofatech.multiversaltale.travel.multiversaltale.mars`),
  the facts page with sources, and the admin's override file.
- No air and no pressure: 636 Pa is below the 6.3 kPa where body water boils. The suit and air rooms work as on the Moon.
- Jumps about 5.7 blocks instead of 2.2, and landing limits moved to match. Falling looks normal, as on the Moon.
  (Until the jump fix that followed this design, the numbers were only calculated and Mars jumped like Earth.)
- A day of about 48.7 real minutes on Balanced (49.3 on Real).
- The moons listed for the world (page and API), from their orbits.

**Not there, although the Moon's design says so:** neither the Moon nor open space has its own sky file. Both worlds show
Hytale's `Void` sky today.

## Code that must change

1. `PlaceFiles`: ship `mars.json`, `phobos.json`, `deimos.json`; Mars circles only the Sun, the moons only Mars.
2. **Temperature in thin air [choice 1].** Today anything below 6.3 kPa counts as vacuum, so the sunlight sets the heat of a
   body in the sun. On Mars that gives 319 K at noon, a slight *heat* danger on a planet that never gets above -31 C.
3. **Seasons [choice 2].** A tilt of 10 degrees or more gives seasons today, with the Earth's year. Wrong for Mars.
4. Names and texts in every language file, the source credit in the README, and the in-game rows.

Radiation needs no change. At 0.67 of the 1,000 mSv/day that counts as full strength, it is shown but does no noticeable harm.

## Ground and sky

- **Ground [call]:** the Moon's low hills, a little taller, with `Soil_Gravel_Sand_Red` on top, `Rock_Sandstone_Red` under
  it, then `Rock_Stone` and bedrock. A red tint, no water, plants, creatures, ores or craters.
- **Sky [call]:** our own `MT_Mars_Sky`: a hazy butterscotch day, a sun two thirds as wide as on Earth (from the two orbit
  distances), a dark night with stars. The colours are our choice of look and are not sourced. Whether it looks right is
  only seen in game.
- **With it [call]:** the two missing sky files for the Moon and open space, as their own commit.

## Weather

636 Pa passes our 100 Pa rule, so an admin can already add storm, tornado, aurora and meteors. The first two use a rain
storm sky and, for the storm, lightning, which do not fit Mars.

**A real dust storm is not one of our kinds.** It would need: the kind `multiversaltale:dust_storm`, its own weather file
(thick reddish haze), the air rule, a rank like the storm's, its switch and names. **No harm and no push [call]:** air this
thin cannot move a person, even at the measured 17 to 30 m/s; the danger is that one cannot see **[choice 4]**.

## Tests, before the code

The sheet loads with every value sourced; a moon circling the wrong body is refused; a Moon to Mars trip keeps the return
point; suit and air as on the Moon; cold at day and night and no heat; no season on Mars, seasons on Earth unchanged; the
jump and day numbers for the three settings.

## Decided (lead, 2026-12-25)

1. **Thin air (100 Pa up to 6.3 kPa):** the sheet's day value in the sun, its night value otherwise. The Moon, open space and
   the main world keep their numbers. The author's guide says what this range means for another mod's sheet.
2. **No seasons on Mars for now.** The rule becomes: the main world, or a sheet that names a season set. A sheet of another
   mod that loses its seasons by this is listed where admins see it.
3. **Phobos and Deimos:** facts only.
4. **Dust storm:** a second step, under decision 23. Poor sight only: no harm, no push, no slowing. Own switch and names.
5. **No weather shipped on Mars,** the dust storm included. Admins add it.

The page tells players that Mars is reached like the Moon, by permission, until ships exist. Block and weather ids are
looked up in Hytale's own assets, and a test or build check fails on one that does not exist, if that works without the game.

Order: thin air; season rule; sheets, ground, sky and texts; sky files of the Moon and open space; dust storm.

## Later

A real Mars year of 687 days, with seasons.
