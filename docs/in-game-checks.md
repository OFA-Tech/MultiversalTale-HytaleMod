# In-game checks for the owner

What to look at once each part can run in the game. None of this has been seen in game yet. The Moon tests with throwaway
code are a separate list: [spikes/moon-tests/PLAN.md](../spikes/moon-tests/PLAN.md).

## Air

Needs a way to reach the Moon (step 6 of the [places design](superpowers/specs/2026-12-24-places-and-moon-design.md)), one
player in Adventure mode, and `multiversaltale:air-danger`, which is off at first.

| # | Do | Expected |
|---|---|---|
| A1 | Go to the Moon with the danger off | Normal breathing |
| A2 | Stand still there and switch the danger on | The breath bar starts to empty within a few seconds, without moving |
| A3 | Wait until it is empty | Health drops until the player leaves or dies |
| A4 | Switch the danger off while choking, standing still | The breath bar fills again |
| A5 | Arrive on the Moon with the danger on, and do not move | The breath bar starts to empty |
| A6 | Go back to the main world while choking, and do not move | Breathing returns |
| A7 | Creative mode on the Moon, then back to Adventure | No choking in Creative, choking in Adventure |
| A8 | Dive under water in the main world with the danger on | Same as without the mod |
| A9 | With HelixCore, a race that breathes under water, on the Moon | Chokes on the Moon, and still breathes under water at home |

## Pressure, cold, heat and radiation

Needs a way to reach a place without air, and one player in Adventure mode with full health and no suit. Each danger has
its own switch (`multiversaltale:pressure-danger`, `cold-danger`, `heat-danger`, `radiation-danger`), all off at first, and
a speed (`...-speed`), 1 at first. Switch on only the one being checked. Times can be a second off.

| # | Do | Expected |
|---|---|---|
| D1 | Arrive with every danger off | No warning and no harm |
| D2 | Pressure on | A warning at once. After 10 s the player passes out: dark screen, no moving, no items, no attacks. Dead about 20 s later, with "You died without air pressure!" |
| D3 | Pressure on, and switch it off while passed out | The player can move again after about 3 s, and the warning goes away |
| D4 | Cold on, stand in the shade | Warning at 5 s, "Frostbite soon" at 45 s. At 60 s: frost on the screen, half speed, health drops |
| D5 | Heat on, stand in sunlight | Warning at 5 s, "Burns soon" at 45 s, health drops from 60 s |
| D6 | Heat on, step under a full block, then under glass | The block gives shade. Glass does not |
| D7 | Cold and heat on, get frostbite, then stand in sunlight | The frost goes first, and only then the heat starts |
| D8 | Heat on, at night | No heat. With cold on, it is cold everywhere |
| D9 | Air on, air speed 2, then 0.5 | The breath bar empties twice as fast, then half as fast |
| D10 | Die from a danger, then respawn | No warning, dark screen or slowness is left over |
| D11 | Leave the server with frostbite and join again | Frostbite is still there, and goes away in a safe place |
| D12 | Restart the server while a player is passed out or has frostbite | It ends within 3 s of joining, even if our mod is gone. Meters are not saved yet |
| D13 | Creative mode with everything on | No warning and no harm |
| D14 | Wear armour and repeat D2 | The same harm as without armour |
| D15 | Set the game to Spanish, then to Brazilian Portuguese, and repeat D2 and D4. Look at our settings in the panel | Warnings, death messages and settings are in that language |
| D16 | Stay passed out, then keep frostbite for 20 s | The dark screen, the frost and the slowness stay steady, without a flicker each second |

Radiation has no check yet: no place has a radiation value that we may ship.

### Guesses behind these checks

All of them come from reading Hytale 0.8.3, and all of them are in `HytaleBodies` or the two effect files in
`src/main/resources/Server/Entity/Effects/Status/`.

| Guess | Check | If it is wrong |
|---|---|---|
| An effect with `DisableAll` and disabled abilities stops a player completely | D2 | Set the speed to 0 in the effect, and refuse item use in our own code |
| The screen pictures of our two effects show and fit | D2, D4 | Choose another picture in the effect file |
| `Environment` damage goes through armour | D14 | Use the damage kind `Suffocation` |
| Hytale's sun direction matches the light players see. It is never lower than 45 degrees, so shade is not exact at sunrise and sunset | D5, D6 | Calculate the direction from the time of day |
| A block with `Solid` opacity is one that gives shade | D6 | Use the block's material instead |
| Changing the breath bar each second adds to Hytale's own 6% a second | D9 | Leave the air speed at 1 and hide the setting |
| Both effects last 3 s and are started again each second with `Overwrite`, which only resets their time. So they end alone if our turns stop | D12, D16 | If the renewal flickers, renew only when less than 2 s are left |
| A saved effect goes on with the time it had left | D11, D12 | Remove both effects when a player joins |
| Hytale's language module knows each player's game language | D15 | Ask ControlCore for a warning that takes a translation key |

Read in the source, so not a guess: `setStatChangeSuppressed`, which stops healing during radiation sickness, is never
saved. Its field is `transient` and its comment says "never persisted". A restart or rejoining clears it, so nobody can
lose healing for good. If only our turns stopped, it would last until the player rejoins.

## The places' worlds

Needs travel, which is not built yet.

| # | Do | Expected |
|---|---|---|
| W1 | Start a new server and look in its `universe/worlds` folder | No `multiversaltale_` world yet |
| W2 | Go to open space for the first time | An empty world opens: no blocks, no creatures |
| W3 | Build something there, restart, and go back | It is still there |
| W4 | In open space, go below height 0 and above 320 | No harm, and blocks can be placed there |
| W5 | Stop the server, move `config.json` out of the open space world's folder, start and travel | "Unavailable" with the reason, the other places work, and the other files in the folder are unchanged |
| W6 | Start the server once without our mod, then with it again | The world stays unloaded without the mod, and is back unchanged with it |
| W7 | Log out on the Moon and stop the server. In `config.json` of the Moon's world, change the terrain name `MT_Moon` to `MT_Missing`. Start and join | The log says there is no terrain file `MT_Missing`, and the Moon stays closed. The player joins at their return point. If there is none, Hytale puts them at the main world's spawn, says the old world was not found, and forgets the old position |
| W8 | Put `MT_Moon` back, restart and go to the Moon | It opens as it was, with no ground of Hytale's own in it |
| W9 | Restart with an undamaged Moon | It opens at start. If the log says `MT_Moon` is missing, our check runs too early |

### The Moon's ground

Not seen in game. Hytale's own reader accepts both files, and the heights below were calculated with its terrain code.

| # | Do | Expected |
|---|---|---|
| G1 | Go to the Moon | Low, smooth grey hills between about height 90 and 110. No water, plants, creatures, holes or floating rocks |
| G2 | Dig down | 4 blocks of basalt, then stone, then one layer of bedrock at height 0 |
| G3 | Look at the sky | Hytale's own `Void` sky. The Moon's black sky with stars is not made yet |
| G4 | Walk far in one direction | The hills go on without seams or a repeating pattern |

### Guesses behind these checks

All of them come from reading Hytale 0.8.3, and all of them are in `HytaleWorldOpener`.

| Guess | Check | If it is wrong |
|---|---|---|
| The `Void` generator gives a world without a lower limit | W4 | Put the Moon and the arrival point high above 0, and turn players back before they reach it |
| A world that lists our mod as required is skipped, not damaged, without the mod | W6 | Tell admins to back up before removing the mod |
| Cancelling `AddWorldEvent` at server start keeps a broken world closed and leaves the server and the other worlds alone | W5, W7 | Move the damaged folder aside before Hytale looks at it, and tell admins where it is |

Read in the source: a saved world that names a missing weather or rules file does not load at the next start. So we name
the sky only when its file exists, and name no rules of our own yet. Hytale opens every folder in `universe/worlds` at
start, and one with missing or damaged settings becomes an ordinary new world. We cancel that for our own places, because
it would write into the damaged world. We also cancel it when the saved world's terrain file is missing. The order allows
that: mods set up, then all asset files load, then mods start, and only then do saved worlds open.
