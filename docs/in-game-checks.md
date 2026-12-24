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
