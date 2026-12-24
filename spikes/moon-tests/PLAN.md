# Moon tests: plan

Throwaway code for step 2 of the [places design](../../docs/superpowers/specs/2026-12-24-places-and-moon-design.md).
**Status: compiled, never run.** It runs only after the owner says start.

It is a separate small mod, `MoonTests.jar`. It is not part of the MultiversalTale build or jar, and needs neither
MultiversalTale nor ControlCore. The folder is deleted when the results are in the design.

## What is needed

- The owner's go-ahead, and no other Hytale server running.
- An empty Hytale 0.8.3 server folder made for this, never a world someone cares about.
- One player with admin rights, in Adventure mode with full health. Someone has to play: jumping and looking at the sky
  cannot be done from the server.

`pwsh spikes/moon-tests/build.ps1` makes `spikes/moon-tests/build/MoonTests.jar`. Put it in that server's `mods` folder.

## Commands

`/moontest <test>`, and for a number `/moontest <test> --value=0.5`. Answers go to the chat and the server log.

| Test | What it does |
|---|---|
| `go`, `back` | To the test world (flat basalt, made on first use), and to the main world |
| `up` | Test world only. Builds a 3x3 platform with its top that many blocks above the ground (1 to 100) near 9, 9 and puts the player on it. The last platform is removed |
| `barrel` | Test world only. Drops Hytale's `Debug_Falling_Barrel` from 10 blocks, next to the platform |
| `rules` | Hytale's normal rules and ours, as the server really loaded them |
| `show` | The movement numbers the player has now |
| `mass`, `drag` | Multiplies that number for the player |
| `push` | Pushes the player up every tick, so that this share of the pull is left |
| `reset` | Mass, drag and push back to the world's rules |
| `items` | Share of the pull left for items and falling blocks in the test world. 1 is off |
| `sky` | 1: see-through black sky. 2: solid black sky |
| `time` | Shows the time. With a value below 1, first moves to that part of the day |
| `dead` | Teleports the player to a world that has just closed |

Every jump or fall is measured by itself, in every world: height, seconds, landing speed, health, and whether the
player rolled. "Times normal" is the fall time compared with a fall from the same height at Hytale's pull of 32, without
air drag.

## Tests

Test 4 is in the main world on purpose: a weaker pull must be tried with the normal jump.

Do each one in the main world first where it says "normal", so we compare with a measured value and not only with a
calculated one. Repeat every jump three times, holding the jump key.

| # | Do | Expected | Pass |
|---|---|---|---|
| 1. Rules from numbers | Start the server, `rules` | Ours: jump 29.03, landing 51.67 / 61.51 / 76.27, day and night 7825 s each. Base speed and hitbox the same as normal | All as expected, and no "failed" or validation error in the log |
| 2. Day length | In each world: `time --value=0.4`, wait at least 10 real minutes, `time`. See "During the two waits" | Progress grows by 0.0208 a minute normally and by 0.0046 in the test world. The log has the exact times | Within 5% |
| 3. Jump and landing | Jump in the main world, `go`, jump there. Then `up --value=13` and walk off the edge, and the same with `up --value=60`. **Do not roll** | Normal: 2.2 blocks. Test world: 13.2 blocks. The jump and the 13-block fall land near 29, no damage. 60 blocks lands near 62 and costs about 46% of full health | 12 to 14 blocks, no damage from the jump and from 13 blocks, damage from 60 blocks with "rolled: false" |
| 4a. Slow fall by mass | In the **main world**, with the normal jump: `mass` with 0.165, 0.5, 2 and 6, one jump each, `reset` between them | Probably only changes the top speed, not the pull | 2.2 to 2.7 times normal, no shaking |
| 4b. Slow fall by drag | The same with `drag` | As 4a | As 4a |
| 4c. Slow fall by push | In the main world: `push --value=0.165`, then jump | If the player's game adds up the pushes, a real Moon jump: 13.2 blocks up, 4.5 s in all, 2.46 times normal, landing near 12 | As 4a, for five jumps in a row |
| 5a. Items | `/give Rock_Basalt --quantity=10`, `go`, `up --value=10`. Drop one item over the edge with `items` at 1, then one with `items --value=0.165` | The fall takes about 2.46 times as long | 2.2 to 2.7 times, smooth, and the item can be picked up where it is seen |
| 5b. Falling blocks | From the same platform: `barrel` with `items` at 1, then at 0.165. Nobody has to hold or place the barrel. Sand does not fall in Hytale | As 5a | 2.2 to 2.7 times, and it breaks on the ground as it does with `items` at 1 |
| 6. Leaving is clean | In the test world set `mass --value=0.5` and `push --value=0.165`, `reset`, `back`, `show`, jump. Then `go`, disconnect, join, `show`, `back`, `show`, jump | In the main world: jump 11.80 and a jump of 2.2 blocks, both times | As expected, both times |
| 7. Stars by day | `go`, `time --value=0.5`, look up. `sky --value=2`, look up. Again at 0.0 | Stars at noon with sky 1 | Stars seen at noon on a black sky in at least one of the two |
| 8. Failed teleport | `dead`. Write down what the player sees. After 20 seconds the test tries to bring them back | The log says `FAILED`, "in no world: true", "still connected: true". Then "bring back: worked" | The player is back and can move, without joining again |

**Test 3, rolling.** 60 blocks lands between our limits, where a roll takes away part of the damage or all of it. The
expected 62 is without air drag, so the real landing may be a little slower. Before the fall:
`/player stats settomax Health`.

| Landing speed | Without a roll | With a roll |
|---|---|---|
| Up to 51.67 | No damage | No damage |
| 51.67 to 61.51 | 10% to 43% | No damage |
| 61.51 to 76.27 | 43% and more. From about 68 it kills | A third less |

A fall with "rolled: true" cannot pass or fail test 3. If its damage fits the table, our roll limits work: write it down
as extra. Then fill the health and fall again without rolling.

**Test 5, times.** The fall time of items and barrels is in the server log only: the `ms` of the last line minus that of
the first line of the same fall. Compare the same thing at 1 and at 0.165.

**During the two waits of test 2.** Stay in that world, and use `time` with a value only to start the wait.

| Wait | Do meanwhile | Not meanwhile |
|---|---|---|
| Main world | 1, the normal jumps of 3, and 4a, 4b, 4c | 5, 6, 7, 8 |
| Test world | The rest of 3, then 5a and 5b | 6, 7, 8 |

6 and 8 leave the world, and 7 changes the clock. If the tests take longer than 10 minutes, let them: up to 15 is fine, and
the change per minute is what counts. So the order is: main world wait, test world wait, 7, 6, 8.

Take a video of 4, 5 and 7. Shaking and stars are judged by eye, and the numbers cannot show them.

## What each result decides

| Result | Then |
|---|---|
| 1 or 2 fails | Our rules cannot be made from the sheet when the server starts. They become files in the jar, and an admin's changed number needs another way |
| 3 fails | No higher jumps until it is understood |
| 4a, 4b or 4c passes | That one is used, **and the jump speed stays Hytale's own**. A weaker pull already makes the jump higher. Both together would give 80 blocks. If more than one passes: mass or drag before push, because push sends a message every tick |
| 4a, 4b and 4c all fail | Accepted decision 5: ship higher jumps, and the page says "Higher jumps, normal falling" |
| 5a or 5b fails | That one falls normally on the Moon, and the page does not claim otherwise |
| 6 fails | Stop. Nothing of this ships until leaving is clean |
| 7 fails | The Moon has stars only at night, or we look for another way |
| 8: bringing back works | Travel does the same at once when a teleport fails, to the return point |
| 8: bringing back fails | Travel must check that the world is open just before the teleport, and a failure ends in a clear disconnect message |

## Known limits

- Test 8 covers a world that has closed. It does not cover an error while the player is joining: there Hytale's code
  disconnects the player.
- Test 4c is measured on one connection. A slow connection may shake more, so a pass needs a second try with lag before
  it ships.
- The numbers are the Moon on Balanced, written in the test code. They match what `PlaceRules` gives.
- Test 8 can leave the player in no world if bringing them back fails. Joining again is the way out. It comes last for
  that reason.

## Results

Empty until the tests have run.
