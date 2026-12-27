# Suits and dangers

All dangers but radiation are off until an admin switches them on.

The Guide in ControlCore's hub (Places, Dangers, Suits, Rooms) explains each danger and how to protect against it.

| Danger | Id | Seconds to full | What helps |
|---|---|---|---|
| No pressure | `multiversaltale:pressure` | 10 | A suit with gas, or a room |
| No air | `multiversaltale:air` | Hytale's breath bar | A suit with gas, or a room |
| Cold | `multiversaltale:cold` | 60 | A suit, or a room |
| Heat | `multiversaltale:heat` | 60 | A suit, or a room |
| Radiation | `multiversaltale:radiation` | 600 | A suit stops half |

The radiation of a place counts for ScienceCore's dose, not for a meter of ours; other mods' radiation zones still fill
ours. Each full block above your head halves it, up to 4 blocks. Glass, slabs and other part blocks do not count. A
place whose radiation is unknown adds nothing and says so. The Places page shows the real rate and, beside it, what it
brings into the dose bar per hour played, before suit, race, roof and the bar's fall. An admin who clears a player's dose in ScienceCore empties
our meter too. A race's protection from the radiation of places needs a HelixCore with the ScienceCore link.

Where no air holds the heat, the sunny side is hot and the shade is cold.

An own-land realm with air to breathe is the exception: its sheet's `temperatureMax` and `temperatureMin` still burn in
the sun and freeze in the shade. A suit or a race's protection works against them as everywhere else.

Open space is different: it is cold. Without a suit you freeze there, in the sun as in the shade, unless you are close to
a star. What counts is how strong its light is where you are:

| Sunlight where you are | In the sun | In the shade |
|---|---|---|
| Under 4,000 W/m² | Cold | Cold |
| 4,000 to 9,000 W/m² | Neither | Neither |
| 9,000 to 18,000 W/m² | Heat, growing to full | Neither |
| From 18,000 W/m² | Full heat | Neither |

When a star's heat starts to harm you, you look on fire. The fire is only a look: the heat does the harm. An admin can
change the three borders in the open space sheet (`starlight`). In open space the light grows toward the Sun:
heat starts at about Mercury's distance.

## The Basic Space Suit

Made at the Workbench. It gives air and pressure for 10 minutes and fills up again where there is air. The screen shows
gas, speed and the distance to your last foothold.
