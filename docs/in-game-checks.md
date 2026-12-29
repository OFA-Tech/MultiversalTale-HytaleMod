# In-game checks for the owner

What to look at once each part can run in the game. None of this has been seen in game yet. The Moon tests with throwaway
code are a separate list: [spikes/moon-tests/PLAN.md](../spikes/moon-tests/PLAN.md).

In the order to test them: go down each group. Group 1 is what could lose items, break a build or keep a world
from loading: use a throwaway server or a copy, some of it needs a restart. Group 2 is one player in one go.
A section can be in more than one group; its guesses and remarks are in the group where most of it is.
Nothing is held back from testing, but rows marked **2 players** need a second account, which the owner does not have.

## 1. First: what could lose items or lock a world

### The places' worlds

Where and who: open space and the Moon; `ofatech.multiversaltale.travel`, and access to the server's files.

| # | Do | Expected |
|---|---|---|
| W6 | Start the server once without our mod, then with it again | The world stays unloaded without the mod, and is back unchanged with it |

### World owner files

Where and who: a new server and the places' worlds; `ofatech.multiversaltale.travel`, and access to the server's files.

- [ ] A new place of ours (the Moon, on a server without it) still opens the first time.
- [ ] A new place of another mod still opens the first time, and again after a restart.
- [ ] An ordinary world with the world name of a mod's place still loads; **Reload places** and the place's line say why the place is off.

### The places' worlds: Travel

Where and who: main world, Moon and open space; `ofatech.multiversaltale.travel`.

| # | Do | Expected |
|---|---|---|
| T10 | Go to the Moon and end the server's process at once, start, join, go back | You stand where you left the ordinary world |

### Mars

Where and who: Moon and Mars; `ofatech.multiversaltale.travel` and `ofatech.multiversaltale.travel.multiversaltale.mars`.

- [ ] Stop the server after a visit to the Moon: `GameplayConfig` in the Moon's `config.json` is `Default`. Start again:
      the Moon loads and jumps high
- [ ] End the server process while somebody is on the Moon: `GameplayConfig` in the Moon's `config.json` is `Default`.
      Start again: the Moon loads, and jumps high once a player is there
- [ ] The same without the mod at the next start: every world loads
- [ ] Load the mod while the server runs: jumps stay as usual and the log says once that a restart is needed
- [ ] Unload the mod with somebody on the Moon: their jump goes back to normal

### Rooms that hold air

Where and who: Moon (H16 main world); `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

| # | Do | Expected |
|---|---|---|
| H18 | With a full room on the Moon and nobody there, remove the Moon's world with Hytale's own world command, keep its files, and load it again | The room is full again within about 10 s of somebody arriving, and the log shows no errors |
| H19 | Remove the Moon's world and delete its folder, travel there again, and place a machine where the old one stood | It starts with "Looking for holes..." and no air. The old machines no longer count towards the 10 |

### The survivor's return

Where and who: open space; `ofatech.multiversaltale.travel`, admin for the setting.

| # | Do | Expected |
|---|---|---|
| R4 | Go back with the button | You stand where you left the ordinary world, with all items, health and suit gas as they were |

### Seasons and crops

Where and who: main world and a second world with seasons; admin.

- [ ] With `multiversaltale:seasons` off, and again with the mod removed, crops grow as in plain Hytale.

### The suit and its thrusters

Where and who: open space and main world; `ofatech.multiversaltale.travel`, Adventure mode.

| # | Do | Expected |
|---|---|---|
| S3 | Wear the suit in the main world, get hit, and die | The suit's bar does not drop, and it cannot be repaired |

### Planet weather and lightning

Where and who: main world, Moon and other places; admin with `ofatech.multiversaltale.sky.run`.

- [ ] With `multiversaltale:weather-breaks-blocks` on: a crash leaves a bowl 5 across and 3 deep with ore at the bottom,
      no dropped items, no errors. A second crash within the hour has no ore.
- [ ] A crash in a claim changes nothing; across a claim border only the unclaimed side breaks.
- [ ] A crash on a chest, planks, farmland or a path leaves them. Note what happens to a chest standing above the crater.
- [ ] With `controlcore:nature-changes-blocks` off no crater appears.
- [ ] Unclaimed plain stone and soil that a player placed, also smooth stone from a furnace, breaks in a crater: the
  switch's text says so in all three languages.

### Tornado

Where and who: a place other than the main world, then the main world; admin with `ofatech.multiversaltale.sky.run`.

- [ ] With `multiversaltale:weather-breaks-blocks` on, outside the main world: after 10 seconds leaves and wild grass
  under the column go, a few each second, with no drops. Note how it looks, and what hangs or falls when the leaves or
  the soil-standing plants around go (vines, leaves that lost their support: do they drop items?).
- [ ] Crops, saplings, berry bushes, trunks, soil and stone stay; so do plants under a roof or in a claim. Note plants
  under a glass roof.
- [ ] In the main world, with the switch off, after the event ends: nothing breaks.

### Dying and respawning

Where and who: Moon and open space; `ofatech.multiversaltale.travel`.

| Check | Do this | Look for this |
|---|---|---|
| BED1 | On the Moon, use an unclaimed bed in a sealed room and confirm the claim in Hytale's bed screen. Let its Air Maker fill the room. Die far away, then respawn | You wake at the bed, stay in the room without losing air or health while it is checked, and **Go back** still takes you to the ordinary world |
| BED2 | Open the room, then die and respawn while its remaining air is still leaking | You return to the ordinary world |
| BED3 | Close and refill the room, switch off the Air Maker, then die and respawn before the leftover air runs out | You return to the ordinary world |
| BED4 | Block the saved bed landing but leave a nearby fallback spot inside the full room. Die and respawn. Repeat with all the fallback spots blocked and the world spawn away from the bed | The nearby landing lets you stay while its room is full; the world-spawn landing sends you to the ordinary world |
| BED5 | On the Moon or in open space, die and respawn without using a claimed bed | You return to the ordinary world with a message |
| BED6 | Respawn at the bed while the room is still being checked; stop and restart the server before it is confirmed, then rejoin | You return to the ordinary world; the interrupted wait does not clear the way home |

For the station check, use a station in open space. A second player (the owner) is needed to remove access.

| Check | Do this | Look for this |
|---|---|---|
| BED7 | Claim a bed in a station's sealed, full room as a member, then die and respawn. Repeat after the owner removes your access | You stay on the first respawn and return to the ordinary world on the second |

### Ghosts: leaving and a killed server

Where and who: a throwaway server with **Ghosts** on (Ctrl + F, Mod Hub, settings); access to the server's files.

| # | Do | Expected |
|---|---|---|
| GH1 | Die, and as a ghost leave the server and join again | You are a ghost again, at the same place |
| GH2 | As a ghost, stop the server, take our mod out, start and join | You are an ordinary player and can be hurt |
| GH3 | As a ghost, kill the server process, take our mod out, start and join | You can be hurt, and you can break, place and open things. You may start in the air where the ghost was. If not, report it before anything else |

## 2. One player, in one go

### The screens: nothing needs typing

Do these first: every later row uses these screens. [screens.md](screens.md) lists the control for every command.

- [ ] As a new player without any permission, press **Ctrl + F**, open **Mod Hub**: **MultiversalTale** is there.
- [ ] Its **Places** button opens the Places page and its **Space** button the Space page, and neither is closed again at
      once by the panel. No error in the log.
- [ ] The buttons of the page read in your language (try Portuguese or Spanish).
- [ ] As that player, open the Places page: **Go** is grey and the page says you may not travel yet. There is no
      **Reload places** and no sky **Start** button.
- [ ] With nobody else online, **Give air**, **Pull** and **Stop pulling** each answer in words.

### The Guide pages

Open them from ControlCore's hub: **Ctrl + F**, then the **Guide** tab. It lists the chapters of every mod.

| # | Do | Expected |
|---|---|---|
| GU1 | Open the Guide tab | MultiversalTale's chapters are listed: Places, Dangers, Suits, Rooms |
| GU2 | Open each of Places, Dangers, Suits and Rooms | Each page opens, shows its title and its facts, and nothing is cut off |
| GU3 | Repeat in Spanish and Brazilian Portuguese | Every page is in that language |
| GU4 | With **Cold** on, stand in a cold place in a suit with no gas left | The cold meter does not rise, as the Suits page says |

### Realms: the dead

Where and who: the main world, the Moon, and a test pack with an own-land sheet that says `"realm": {"death": {}}`.
An admin changes **Realms: the dead** in the server settings; the tester needs no realm entry permission.
Use the travel permission to reach the Moon. For RD5 also use an enterable hidden layer of the main world.

| # | Do | Expected |
|---|---|---|
| RD1 | From a marked spot in the main world, go to the Moon and die. Respawn, then `/realm leave` | With **Realms: the dead** on, the death screen and respawn come before arrival in the realm. Leaving takes you to the marked spot, not the Moon |
| RD2 | Quit on the death screen and rejoin. Repeat with a slow-opening realm and quit or stop the server while it opens | The saved trip can finish on the next join; leaving still takes you home |
| RD3 | Die in the main world with **Realms: the dead** off. Turn it on and repeat with **Ghosts** off and then on | With the setting off, ordinary death or ghost rules apply. With it on, both deaths respawn and go to the realm without ghost mode |
| RD4 | Die with a match in a world that sets its own mode on death. If the mode lets you return to play, do so | The world's own mode and death rules still apply; the realm move waits until the player is back in play |
| RD5 | Die inside own land, inside the hidden layer, then outside that layer while watching it | An inside death never matches the death realm. The watcher matches, travels after respawn, and stops watching the old layer |
| RD6 | **2 players.** Let the other player kill you on their claim with the setting on | You respawn and go to the realm without becoming a ghost |
| RD7 | Remove the destination sheet, make its world fail to open, or cancel the trip from a test mod after a Moon death matched | After respawn, the player goes home using the saved return point. The broken or refused trip is not retried |
| RD8 | RD8 to RD14 need HelixCore and a test mod that registers `test:karma`. Test pack's own-land sheet says `"realm": { "death": { "standing": "test:karma", "atMost": -50 } }`, standing registered at -50 | The death takes the player to the realm |
| RD9 | Same sheet, standing at -51 | The death takes the player to the realm |
| RD10 | Same sheet, standing at -49 | No match: ordinary death or ghost rules apply |
| RD11 | Same sheet, standing at 0 | No match: ordinary death or ghost rules apply |
| RD12 | Sheet says `"atLeast": 50`, standing at 50 | The death takes the player to the realm |
| RD13 | Same sheet, standing at 49 | No match: ordinary death or ghost rules apply |
| RD14 | Sheet says `"atMost": -50` but `test:karma` is not registered with HelixCore | No match, no error; the sheet is listed once among the place problems |

### Ghosts

Where and who: a server with **Ghosts** on and **Realms: the dead** off; a second account for GH7 and GH8.

| # | Do | Expected |
|---|---|---|
| GH4 | Die of a fall | No death screen; you fly and see the world. You can break, place, open, pick up and hit nothing. The view stays in first person, also after the camera key, and you cannot watch through another player |
| GH5 | Fly 40 blocks away, and into walls | You are put back within 32 blocks; walls stop you |
| GH6 | Press **Come back to life**; die again and type `/ghost return` | Both give an ordinary respawn with health |
| GH7 | **2 players.** As a ghost, type in chat while a living player watches where you are | They see no model, name, held item or sound of you, and do not get your message |
| GH8 | **2 players.** Let another player kill you, then die on their claimed land | The normal death screen both times |
| GH11 | **2 players.** With HelixCore, let another player's named summon or adopted creature, then a group's creature, kill you | The normal death screen each time |
| GH12 | **2 players.** With HelixCore, let another player's summon without a name of its own kill you | The normal death screen |
| GH9 | Die on the Moon as a ghost, then try to travel from the Places page | Refused: a ghost cannot travel. You take no dangers, you do not drift, and no call for help is offered |
| GH10 | As a ghost, kill the server process, start it again with our mod and join | Either a full ghost (you fly, touch nothing, can come back) or an ordinary living player, never a mix |
| GH13 | With ghosts on, give up in open space | You become a ghost, as after any death |
| GH14 | As a ghost, have an admin move you to another world; die again with **Ghosts: minutes** at 1 and wait | Both times the ghost ends with an ordinary respawn |
| GH15 | As a ghost, use `/ghost return` and close the game in the same second; join again (try a few times) | Either an ordinary respawned player, or still a full ghost who can come back. Never alive where you died without a respawn |
| GH16 | With ghosts on, die in a world that sets its own game mode on death, such as a hardcore one | That world's rules, as without our mod. No ghost |
| GH17 | As a ghost, leave the server; stop it, take our mod out, start and join | You are an ordinary player and can be hurt |
| GH18 | **2 players.** As a ghost on your friend's claim border (they trust you), type `/spawn`, `/msg`, another mod's command and `/ghost return` | All but the last are refused with the ghost's reason; `/ghost return` works. The friend's claim keeps you out while you are a ghost |
| GH19 | **2 players.** Let your friend trust you, then die on their claim with ghosts on | The normal death screen, no ghost |
| GH20 | **2 players.** Float stranded, then type `/spawn` and `/msg`; then `/space`, `/space call` and `/space giveup` | The first two are refused with the stranded reason, the `/space` ones work. Once rescued, `/spawn` works again |

### Realm portals

Where and who: a content pack that places one of our portal blocks or items; the pack's sheet.

The Hytale side cannot be tested here: moving a player through Hytale needs the running game, which this checkout does not start. What the code does is covered by tests:

- `MT_EnterRealm {"Realm": id}` on a pack's block or item enters an own-land realm whose sheet says `realm.portal: true`. It refuses, with one message per use at most, when the realm is unknown, not own land, or its sheet has no `portal: true`. Used while already in that realm or while a trip is pending it moves nothing and says nothing new.
- `MT_LeaveRealm` on a pack's block or item leaves by exactly the same code path as `/realm leave`: from own land it takes the player home (the saved return point), and outside any realm it says so briefly. It needs no permission.
- A portal block inside another player's ControlCore claim follows that claim's rules: ControlCore's claim guard stops block changes, not a block's use, so our interaction checks the claim itself before letting the player through.

| # | Do | Expected |
|---|---|---|
| RP1 | Read `docs/api.md` Realms and try `MT_EnterRealm` / `MT_LeaveRealm` from a test pack | Entering works only for an own-land realm with `portal: true`; leaving goes home by the same path as `/realm leave` |


### The places' worlds

Where and who: open space and the Moon; `ofatech.multiversaltale.travel`, and access to the server's files.

Travel on the Places page. Going needs the permission `ofatech.multiversaltale.travel`, which only admins have at first.

| # | Do | Expected |
|---|---|---|
| W1 | Start a new server and look in its `universe/worlds` folder | No `multiversaltale_` world yet |
| W2 | Go to open space for the first time | An empty world opens: no blocks, no creatures |
| W4 | In open space, go below height 0 and above 320 | No harm, and blocks can be placed there |

### World owner files

Where and who: a new server and the places' worlds; `ofatech.multiversaltale.travel`, and access to the server's files.

Our folder and owner file are now written before Hytale makes a new world.

### The places' worlds: Travel

Where and who: main world, Moon and open space; `ofatech.multiversaltale.travel`.

The rules are tested without the game. Finding a spot and moving the player are in `HytaleMovers` and were only read in
Hytale 0.8.3.

| # | Do | Expected |
|---|---|---|
| T1 | Go to the Moon | You arrive standing on the ground, not in the air at height 140 |
| T2 | Go to open space | You arrive floating near height 1, and do not fall |
| T3 | Return | You stand exactly where you left |
| T4 | Leave, have someone fill that spot with blocks, return | You arrive beside it or above it, never inside a block |
| T5 | Leave from the air while flying, return | You arrive on the ground below, without damage |
| T6 | Cut the connection during the loading screen, then join again | You are in one of the two worlds. On the Moon, the way back still works |
| T7 | Die while the Moon is still opening | You are not moved, and respawn as usual |
| T9 | Stand on the Moon while an admin removes its world | You land where you left the ordinary world |
| T11 | Stand on the Moon, move its sheet out of the places folder, and press **Reload places** on the Places page. Repeat while floating, stranded, in open space | Within 1 s you are sent to where you left the ordinary world, and told that the place was closed |

| Guess | Check | If it is wrong |
|---|---|---|
| `Teleport.setOnComplete` reports when the player is in the new world, and when that failed | T1, T6 | Wait for the player's first turn in the new world instead |
| Loading the blocks around a spot first is enough to find ground | T1, T4 | Keep them loaded while searching, as Hytale's respawn does |
| A world and position set in `PlayerConnectEvent` and `DrainPlayerFromWorldEvent` are where the player lands | T8, T9 | Let them land, keep the point, and move them with a normal trip |
| The game waits 10 seconds for a join | T8 | Shorten `JOIN_LIMIT` in `Travel` |
| `PlayerRef` holds a position that is at most a moment old | T3 | Read it on the world's own thread |

If a move takes longer than 30 seconds we call it failed. Should Hytale finish it after all, the return point is saved
again, so the way back works.

### Mars

Where and who: Moon and Mars; `ofatech.multiversaltale.travel` and `ofatech.multiversaltale.travel.multiversaltale.mars`.

Permission: `ofatech.multiversaltale.travel.multiversaltale.mars`.

- [ ] Go to Titan, Europa, Callisto, Mercury and Io from the Places page, each with the basic suit. Each opens, you
      arrive standing on ground, **Back** works, and the ground and sky look as named: Titan orange haze over dark sand;
      Europa and Callisto ice under a black sky; Mercury the Moon's ground; Io yellow-dark ground with lava in low places.
- [ ] Io: walk next to a lava pool without touching it and take no harm. Look whether lava flows where it should not and
      whether a second arrival at the same place is still on dry ground.
- [ ] Titan without a suit: the air runs out and the cold harms you; there is no pressure warning.
- [ ] Jumps: about 16 blocks on Titan and Europa, 17 on Callisto, 12 on Io, 6 on Mercury; landing from your own jump
      does not hurt.
- [ ] **Required before any release:** record server start time, memory and the `worlds` folder's size with none, one, three and all of our worlds saved.
- [ ] The Places page lists the planets and moons after the places, with their names in all three languages; the list
      scrolls to the last one. Choosing Jupiter shows its values with their source, says nobody can go there, and **Go**
      stays grey.
- [ ] The Places page lists Mars and says it is reached by permission until ships exist; its page shows every fact with a source
- [ ] Travel there with a suit: low hills of red sand over red sandstone, nothing growing, no creatures
- [ ] The sky: hazy butterscotch by day, a smaller sun, a bluish dusk, dark with stars at night, no moon drawn
- [ ] Jumps are about 5.7 blocks and a full jump hurts nobody; a day lasts about 49 minutes
- [ ] Moon on Balanced: a jump is about 13 blocks, a full jump hurts nobody, falling looks as usual, and the page says "Higher jumps, normal falling"
- [ ] On the very first visit to a new world the jump is already high on arrival
- [ ] With another mod's speed or flight on a player, open a new place for the first time and change realism: the speed
      or flight stays
- [ ] With ControlCore's jump setting at half for that world: half of the Moon's jump, not of the main world's
- [ ] The same numbers after travel there and back, death, respawn, rejoin, a teleport and a change of game mode; the main world jumps as always
- [ ] Change realism to Off while somebody stands on the Moon: within a minute the jump is normal, and nothing else about their movement changed
- [ ] Set "Highest jump" to 5 while somebody stands on the Moon: within a minute a full jump is about 5 blocks; set it back to 20 and it is about 13 again
- [ ] A place's jump now comes through ControlCore: on the Moon it is high within a second or two of arrival, ControlCore's player movement line names MultiversalTale's factor there and not in the main world, and a frozen player on the Moon cannot jump
- [ ] Without a suit: pressure and air harm; with it, mild cold by day and stronger cold at night, never heat
- [ ] From the Moon to Mars and then back: you return to where you first left the main world
- [ ] Add `multiversaltale:dust_storm` to Mars's `planetWeather`, reload, start it there: a reddish sand storm, the ground
      gone at about 96 blocks but the path near you readable, by day and by night; no damage, no push, walking as fast
      as before; under a roof no sand blows; switching it off ends it

### Days on the Moon

Where and who: Moon, with time commands in the main world; admin with `ofatech.multiversaltale.travel`.

Needs: an admin with `ofatech.multiversaltale.travel`, and the setting `multiversaltale:realism` on `balanced`.

| # | Do | Expected |
|---|---|---|
| MD1 | Set the main world to midnight of day 2 (the first full moon), go to the Moon and wait a minute | It is noon there |
| MD2 | Stay on the Moon for 10 minutes and watch the sun and the shadows | The sun moves slowly and evenly, with no jump each minute |
| MD3 | Set the time in the Moon's world with Hytale's time command, and wait a minute | It goes back, and the log says so once |
| MD4 | Skip a night in the main world by sleeping, while somebody is on the Moon | The Moon's sun jumps once by about a tenth of its day |
| MD5 | Change the setting to `off`, then back to `balanced`, while on the Moon | The day runs at normal speed, then slowly again, without going out and in |
| MD7 | Stop the time in the main world with Hytale's command while on the Moon, wait 3 minutes, and let it go on | Within a minute the Moon's sun stands still, after at most one small jump. It goes on within a minute |
| MD8 | Set the main world's time dilation to 4, and stay on the Moon for 5 minutes | After at most one jump the Moon's sun moves four times as fast, without a jump each minute |

Guesses behind Days on the Moon:

All of them come from reading Hytale 0.8.3, and all are in `HytaleWorldClocks`.

| Guess | Check | If it is wrong |
|---|---|---|
| The length of a day can be changed while a world runs, through Hytale's own settings reader | MD5, MD6 | Set it before the world opens |
| The game shows a slow day smoothly | MD2 | Send the time more often |
| Small corrections of the clock are not visible | MD2 | Correct only while nobody is there |
| Hytale's switch for stopped time and its time dilation can be read from the main world | MD7, MD8 | Read them on the main world's own thread |

Guess about ControlCore, to check once a mod adds a danger: a setting registered while the server runs shows in the
panel. If not, it shows after the panel is opened again or a restart.

Known limit: a time dilation set in the Moon's own world is not taken into account, so its clock is put right each minute.

### Rooms that hold air

Where and who: Moon (H16 main world); `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

Go to the Moon on the Places page (pick **Moon**, **Go**), which needs the travel permission. One player in Adventure mode, with
`multiversaltale:air-danger` on, a suit, two Air Makers, stone, glass and a door. H11 also needs a second player who is not
an admin.

| # | Do | Expected |
|---|---|---|
| H1 | Craft the Air Maker at the Workbench, under Survival: 12 iron bars, 8 copper bars. Look at it in Spanish and Brazilian Portuguese too | The item with its name and text. It looks like Hytale's ornate bronze block |
| H2 | Build a closed stone room, place the Air Maker inside, and use it | The page opens: "Filling", then after 10 s "This room holds air." with the size, and nothing is cut off |
| H3 | Take the suit off inside | No harm. The suit fills up |
| H4 | Break a wall block | Within about 2 s the warning "The room is open!" counts down from 10 s, then breathing stops |
| H5 | Break it again after filling, and close it within 8 s | The warning goes away and the air stays |
| H6 | Leave a hole and press "Show where the air goes" | Marks lead from the machine through the hole for about 10 s, and the page names a position. Only you see them |
| H6a | Make a way longer than 100 blocks to the hole and press the button; then press it and change world | At most 100 marks, the one at the hole among them; none shows in the other world |
| H7 | Close the hole with a glass block, then make the whole roof of glass | Both times the room fills |
| H8 | Put a closed door in the wall, fill the room, open the door, then close it within 8 s | Full with the door closed, a leak while it is open, and nothing lost |
| H9 | Put a fence, iron bars, leaves, then a lower slab in the hole | Each leaks. A stone wall block and a full block do not |
| H10 | Blow a hole in the wall, and set off an explosion beside the machine | The hole is noticed. The machine stays |
| H20 | With one Air Maker placed, count yours. Break it by hand and pick up what drops | Exactly one Air Maker drops, and the count goes down by one |
| H21 | **2 players.** Damage an Air Maker that gives air, by hand as another player and with an explosion, again and again | No item drops while it stays. If it does break, exactly one drops and no copy stays behind |
| H22 | Place one, travel far enough that its chunk unloads, come back, then restart the server | The one machine is there, nothing lies on the ground, and it can still be broken for exactly one item |
| H14 | Put two machines in one room and break one | No warning, and the air stays |
| H15 | Fill a room near the limit of 4,096 blocks and open and close its door for a minute, with the server's tick time in view | Below 1 ms more for each tick |
| H16 | Place a machine in the main world | "The air is already good here." |
| H17 | Place an eleventh machine | Refused: "You can have 10 Air Makers. Break one first." |

Guesses behind Rooms that hold air:

All of them come from reading Hytale 0.8.3. Reading blocks is in `HytaleAirBlocks`, everything else about the machine is in the
same package, and its block is `MT_Air_Maker.json`.

| Guess | Check | If it is wrong |
|---|---|---|
| Hytale's counter for each area rises on every block change, doors and explosions included | H4, H8, H10 | Also search again on the place, break and use events |
| An open door has another shape for the server, also in the second block it swings into | H8 | Go by whether the door is open or closed |
| Blocks close as their collision shape shows, apart from our list of leaking blocks | H7, H9 | Add the block to `multiversaltale:leaky-blocks`, then to our list |
| A block without a shape of its own counts as full | H2, H9 | Count it as empty |
| Hytale's map of the highest blocks counts glass as a roof (`openToSky`) | H7 | Always say no there. The page then says "too big" instead of "open" |
| Our marks are visible, last about 10 s, and are sent only to the player who pressed | H6 | Use another particle. The page names the position either way |
| The block's file loads, opens our page and has a recipe | H1, H2 | Correct the file the log names |
| Our data on the block survives unloading and a restart | H12, H13 | Save the machines through ControlCore's `saves()` |
| Breaking, damage and explosions can be refused | H10, H11 | It drops as an item and the room keeps 10 s of air |
| Hytale tells us when a world closes, before another one can have its name (`AirMakerSystems.Closing`) | H18, H19 | Use Hytale's `RemoveWorldEvent`, and compare the world's id on every tick |
| A world that was made again has another id, and one that is only closed keeps its id | H18, H19 | Save an id of our own in the world |
| 2,000 searched blocks in a tick take less than 1 ms on a real server | H15 | Lower `multiversaltale:room-speed` |
| Another mod can use our `AirTight` and `AirMaker` without either mod listing the other in its manifest | Same as G5 | List the other mod as an optional dependency |

### The survivor's return

Where and who: open space; `ofatech.multiversaltale.travel`, admin for the setting.

Set `multiversaltale:survivor-wait` to 1 minute. One player in open space, with the dangers off.

| # | Do | Expected |
|---|---|---|
| R1 | Open the Places page at once | "Go back in 1 min" is greyed out. Once stranded, giving up is beside it, each with its cost, and nothing is cut off |
| R2 | Log out after 30 s, wait 2 minutes, join, and press the return button on the Places page | Refused: 1 minute more. It works about 30 s later, also while stranded |
| R5 | Open the Places page on the Moon and in the main world, without having given up or passed out | No return button is shown |

Seen on 2026-12-28: after the 10-minute wait the page offered **Go back now**, and one click moved the player from open space to the main world where they had joined (850.5 121 246.5). Items, health and suit gas were not reported.

Seen on 2026-12-29 (build c7390f8, one player): from the main world, the Places page opens on the Earth.

After a crash the wait can be up to 5 minutes behind, because our player file is written that often.

### Seasons and crops

Where and who: main world and a second world with seasons; admin.

- [ ] In spring a crop under the open sky is ripe in about two thirds of the usual time; in winter it takes about twice as long.
- [ ] A crop under a stone or wooden roof grows as always in winter. Under glass it follows the season.
- [ ] Watered and fertilised crops are still faster than dry ones in every season.
- [ ] Leave a field, let a season pass, come back: it has grown by what the seasons allow.
- [ ] A pumpkin or melon field under the open sky follows the season, and ripens fully.
- [ ] A field in a second world with seasons follows that world's season.
- [ ] `/time` forward a few seasons: nothing ripens further than Hytale allows. Back again: nothing shrinks.
- [ ] Berry bushes grow as in plain Hytale in winter; the fishing trap is slower.
- [ ] A season with slow crops really slows a crop on a fresh server, and the log has no crop error.

### The places' worlds: The Places page and its commands

Where and who: main world and Moon; an admin, and a player without the travel permission.

What the page shows and does is tested without the game. How it is drawn (`PlacesPage`, the four `.ui` files) and how
the command is read (`SpecCommand`) were only checked against Hytale 0.8.3's source and its own pages.

| # | Do | Expected |
|---|---|---|
| P1 | As an admin, open the Places page | A page with the places at the left, the chosen one's numbers and dangers at the right, the buttons and the NASA credit below. Nothing is cut off |
| P2 | Repeat in Spanish and Brazilian Portuguese | Everything is in that language |
| P3 | Choose the other place, then press Go | The first press names the dangers you are not protected from, if any are switched on. The next one travels, and the page closes on arrival |
| P4 | As a player without the travel permission, open the page and pick the Moon | Go is greyed out, and the page says why |
| P5 | On the Moon, as that player, press Go back | You return. No permission is needed |
| P6 | Take the travel permission away while an admin has the page open, then press Go | Refused |
| P8 | Float until stranded, open the page, drag the slider to its end, hold it for 1 s and let go. Then hold it for 3 s and let go | The first time it only says to hold for 3 s, and the slider goes back. The second time you die: "You gave up, lost in space" |
| P9 | While floating, use both call buttons, and switch the automatic call off and on | The group or the players near are called, and the switch says on or off |
| P10 | Optional, for those who use commands: type `/places go moon`, `/places info open space`, `/places back`, `/places reload` and `/space call near` | Each works as written, without `--action=` |
| P15 | Open the Places page and read the list | Planets come under the Sun and moons under their planet, each level indented; no text is cut off or pushed off the page |
| P16 | Scroll the list to its end | It scrolls, every place can be chosen, and the facts at the right stay readable |
| P17 | As an admin, break one place sheet, press **Reload places**; then look as a player without the reload permission | The place is in the list as Unavailable. Only the admin reads why. It comes back after the file is repaired and reloaded |
| P18 | Open the Moon, Mercury, Titan and Venus on the Places page, then change the realism setting to Off and look again | With the default settings each says a day is very long and how long to play (Mercury about 11 h, Venus about 9 h), and a real day there lasts about that; with Off no page says it |
| P19 | On the Places page, open the Sun, Mars and the Moon, then travel to the Moon and open the Earth | Under the facts: how far it is now and "Seen by day" or "Seen by night" (the Sun: distance only; nothing for where you stand); AU for planets, km between Earth and Moon. Both lines can be read without being cut off |
| P11 | Die, and before respawning press **Ctrl + F** and try to open the Places page | The page does not open, and the respawn screen stays |
| P12 | With a danger switched on and no suit, double-click Go | You stay, and the question stays. A click after 1 s travels |
| P13 | While stranded, drag the slider to its end, move the mouse off the slider and let go there. Wait 6 s, then touch the slider briefly | If the game told us of the release, the slider goes back at once. If not, it goes back after 6 s with a message. The brief touch never gives up |
| P14 | While stranded, drag the slider to its end and hold it for 10 s | After 6 s it goes back with a message, and you do not die |
| STP1 | From the default world, open Places with no stations. With `ofatech.multiversaltale.travel`, build a station and open Places again, then close the station and reopen Places | The heading appears only while your open station is listed. The name is readable and has no travel button |
| STP2 | With several stations, including two with the same name and a station named `<b>Órbita</b> {x}`, scroll the right side of Places; repeat in Spanish and Brazilian Portuguese | All station names can be read, the duplicate appears twice, the brackets and braces show as typed, and the heading is translated |

| Guess | Check | If it is wrong |
|---|---|---|
| A slider reports its value while it is dragged, and when the mouse lets go. Hytale's own entity page listens for both | P8 | Two buttons, "Give up" and then "Yes, give up" after 3 s |
| A release outside the slider may not be reported, so a hold ends by itself after 6 s | P13, P14 | Change `HOLD_LIMIT` in `PlacesModule` |
| Extra words after a command reach us as they were typed. Hytale's `/ban` reads its reason that way | P10 | Make each word a subcommand |
| Emptying the lists and filling them again keeps the page usable | P1, P3 | Draw the whole page again with `rebuild` |

### The places' worlds: The Moon's ground

Where and who: Moon; `ofatech.multiversaltale.travel`.

Not seen in game. Hytale's own reader accepts both files, and the heights below were calculated with its terrain code.

| # | Do | Expected |
|---|---|---|
| MG1 | Go to the Moon | Low, smooth grey hills between about height 90 and 110. No water, plants, creatures, holes or floating rocks |
| MG2 | Dig down | 4 blocks of basalt, then stone, then one layer of bedrock at height 0 |
| MG3 | Look at the sky | A black sky with stars, a white sun by the Moon's clock, no moon drawn |
| MG4 | Walk far in one direction | The hills go on without seams or a repeating pattern |

Guesses behind The places' worlds: The Moon's ground:

All of them come from reading Hytale 0.8.3, and all of them are in `HytaleWorldOpener`.

| Guess | Check | If it is wrong |
|---|---|---|
| The `Void` generator gives a world without a lower limit | W4 | Put the Moon and the arrival point high above 0, and turn players back before they reach it |
| A world that lists our mod as required is skipped, not damaged, without the mod | W6 | Tell admins to back up before removing the mod |
| Cancelling `AddWorldEvent` at server start keeps a broken world closed and leaves the server and the other worlds alone | W5, W7 | Move the damaged folder aside before Hytale looks at it, and tell admins where it is |

Read in the source: a saved world that names a missing weather or rules file does not load at the next start. So we name
the sky only when its file exists, and name no rules of our own yet. Hytale opens every folder in `universe/worlds` at
start, and one with missing or damaged settings becomes an ordinary new world. We cancel that for our own places, because
it would write into the damaged world. We also cancel it when the saved world's terrain file, or a biome it names, is
missing. The order allows
that: mods set up, then all asset files load, then mods start, and only then do saved worlds open.

A terrain file that names a missing biome, from an admin or an addon, would load. Hytale only writes a warning. If the
default biome is missing, the whole world becomes empty. If another one is missing, the default biome's ground takes its
place. Either would be saved for good, so we keep that world closed too. A biome file that exists but is wrong inside is
not covered.

### Air

Where and who: Moon; `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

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

### Pressure, cold, heat and radiation

Where and who: Moon; `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

Needs a way to reach a place without air, and one player in Adventure mode with full health and no suit. Each danger has
its own switch (`multiversaltale:pressure-danger`, `cold-danger`, `heat-danger`, `radiation-danger`), all off at first, and
a speed (`...-speed`), 1 at first. Radiation is on at first. Switch on only the one being checked. Times can be a second off.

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
| D8a | Cold on, stand in open sun, then 60 and 70 blocks from a tall wall that is between you and the sun | The wall gives shade at 60 blocks and not at 70 |
| D8b | Weather on, leave an animal outside in a storm or meteor shower next to you | Only you are warned and hurt; the animal is left alone |
| D8c | Wear a suit whose item holds less durability than the suit's gas | The bar and the warnings count the item's durability, not more |
| D9 | Air on, air speed 2, then 0.5 | The breath bar empties twice as fast, then half as fast |
| D10 | Die from a danger, then respawn | No warning, dark screen or slowness is left over |
| D11 | Leave the server with frostbite and join again | Frostbite is still there, and goes away in a safe place |
| D13 | Creative mode with everything on | No warning and no harm |
| D14 | Wear armour and repeat D2 | The same harm as without armour |
| D15 | Set the game to Spanish, then to Brazilian Portuguese, and repeat D2 and D4. Look at our settings in the panel | Warnings, death messages and settings are in that language |
| D16 | Stay passed out, then keep frostbite for 20 s | The dark screen, the frost and the slowness stay steady, without a flicker each second |
| CW1 | On the Moon in direct sunlight, with Cold and Cold water on, pour water and stand in it | The cold meter fills at its strongest speed: warning, then frostbite and harm |
| CW2 | Same spot and water, but Cold water off | The water does nothing; no cold warning or harm |
| CW3 | With Cold and Cold water on, stand in a sealed full room (no breathable air there) and pour water | The room keeps the cold water out; no cold from the water |

Radiation, on Mars, with ScienceCore 0.3.1 and `/sc-dose` or its screen to read the dose:

| # | Do | Expected |
|---|---|---|
| D17 | Stand in the open for 5 minutes | ScienceCore's dose grows at Mars's rate. No warning or meter of ours |
| D18 | Repeat under 1, then 4 full blocks, then under glass | Half, then a sixteenth of the rate. Glass changes nothing |
| D19 | Wear the Basic Space Suit in the open | ScienceCore counts what the suit stops |
| D20 | Fill our meter in another mod's radiation zone, then `/sc-dose-clear <player>` | Our meter and warning empty within a second |
| D21 | A race immune to radiation, with a HelixCore without the ScienceCore link, then with it | Takes the dose without the link, none with it |
| D22 | Read Mars on the Places page, change ScienceCore's pace, open it again | Real rate unchanged, game rate follows the pace. The Moon says unknown |

Guesses behind Pressure, cold, heat and radiation:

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

**Not proven:** that radiation sickness stops healing at all. Hytale's `TriggerVolumeNoHealSystem` sets the health suppression
switch every tick to match its own no-heal volumes (read in the source, not run), so what our `setStatChangeSuppressed`
sets probably lasts about one tick. The switch is never saved, so nobody can lose healing for good.

### Drifting

Where and who: open space; `ofatech.multiversaltale.travel`, Adventure mode.

Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission. One player in Adventure mode with every danger off.
Nothing pulls you in open space: you keep your speed and direction. Players arrive 10 radii from the body they come from, floating.

| # | Do | Expected |
|---|---|---|
| F1 | In open space, step off a block slowly and let go of the keys. Wait 30 s | The player goes on at the same speed in a straight line: a slow sink of about 0.036 blocks a second (about 1 block in 30 s), no rising, no shaking |
| F2 | Jump off a block | The player keeps rising at the speed they left with |
| F2b | Set "Drifting: drag" to 50, drift and watch for 5 seconds; then set it back to 0 | The speed halves about every second, with no jerking; at 0 it is kept again |
| F3 | Hold each movement key and jump for 3 s while floating | Nothing changes |
| F4 | Drift into a wall | The player stops there within about a second, and stays there without shaking |
| F5 | Drift onto the top of a block | The player stands and walks as usual |
| F7 | Travel, die, or be teleported to the main world while floating. Then jump | The player falls at once, and the jump is as high as always |
| F11 | Travel to open space from the Moon. Then fly to about 2 radii from the Moon (128 blocks from its centre) and let go | You arrive 640 blocks out, floating, with no pull. You keep floating: nothing speeds you up or slows you down |
| F12 | Stand on a block, then drift to the far side of the Moon with the suit on | The suit says the Moon is in the way |
| F13 | With the travel permission, drift into the Moon at walking pace | You arrive at a safe spot on the Moon and walk as usual there. **Back** on the Places page returns you to where you left the main world |
| F14 | Again, as fast as the thrusters go (20 blocks/s) | The same: you never come out the other side |
| F15 | Without the permission for the Moon, drift into it | Told once "You may not land on Moon". No pull, and you pass through. Flying far out and back says it once more |
| F35 | In open space, drift down onto the Moon from far out, then do the same at the Earth after flying to its area | The Moon takes you to its surface from about 16 blocks above the drawn size; the Earth takes you back to the spot you left the main world from |
| F36 | Fly to Mars's area with and without the permission to travel there, then to Jupiter's | No pull anywhere: Mars lands you if you may travel there, or says you may not land and lets you pass; Jupiter neither pulls nor takes you in |
| F38 | As an admin in the Overworld, on flat ground, `/launchbase place`. Then look at each side, open the door as a player with no permission, and try to break a block with that player | A 9 by 9 stone base appears in front of you with the door facing you; the door opens and both its halves are there; the player cannot break anything |
| F39 | Do F38 on Mars, then stand inside with the door shut, without a suit | The room holds air and you can breathe; the Air Maker works and only an admin can switch it |
| F40 | Stand facing a hill, then a ledge, and `/launchbase place` at each | Nothing is placed; the message names what is in the way |
| F41 | Put one block inside a base and `/launchbase remove`. Take it away, press remove on the Places page and then confirm | First it names your block and keeps everything; then the whole base goes, the door with both halves, and the claim is gone |
| F42 | Place a base far from anyone else in a world, restart the server, then remove it from beside it | It is still known and removing works after the chunks were unloaded |
| F44 | With a test mod whose sheet is a star (`luminosity`, `orbit` around the Sun), go to that star in open space without a suit, then stand behind a wall of full blocks from it | Close to it you heat up even though the Sun is far; behind the wall the star's heat stops |
| F45 | With the star test mod of F44, fly next to the star and open **Follows** on a station; then type `/station follow` | The star and the Sun are in neither list |
| F43 | In open space, far from any station, set a chest with items on the spot the next station would go (the coordinates of the last one, one step on in the grid), then buy a station with another player | The chest and its items are untouched, the station appears at a later spot with its whole floor, and the price is taken once |
| F17 | Land, go to **Open Space** again from the Places page, and do not move | You float still: the old speed does not come back |
| F18 | In open space, wait 5 minutes, then look at the sun again. Also leave and come back | The sun stands still, high overhead, in full daylight; there is no night |
| F19 | With ControlCore 0.28.0, run `/time 0` in open space, then set the time there on ControlCore's World page. Also run Hytale's own `/time` if it is still there | The clock accepts the change and keeps running at it; only the sky you see stays at noon, and it goes back to the world's own sky on a planet |
| F46 | In open space, wait 5 minutes, then look at the sun again. Also leave the server and rejoin in open space | **Not seen in game yet.** The sun stays at noon while you wait, and is noon again after rejoin. The clock itself keeps running: a furnace smelts, a crop grows, and a bed still sets a respawn |
| F47 | Go to the Moon or the main world from open space | The sun and sky go back to the world's own time of day |
| F48 | **2 players.** One in open space, one on the Moon, both look at the sun at the same moment | One sees high noon, the other sees the Moon's own sunrise or sunset; each sees their own sky |
| F49 | In open space, walk into and out of a player-only time trigger volume that an admin built | Known limit: the volume replaces or clears the fixed noon sky until the player changes world |
| F50 | An admin pauses the clock in open space, then restarts the server | **Not seen in game yet.** If the saved clock was stopped at exactly noon, it runs again once; any other stopped time stays paused |
| F51 | **Eternal day.** Admin sets `eternal: "day"` on a place sheet, reloads, goes there | **Not seen in game yet.** The clock keeps running (a furnace smelts, a crop grows). The sun stays at noon; `sunUp` says day. Leave and come back: the sun is noon again |
| F52 | **Eternal night.** Admin sets `eternal: "night"` on a place sheet, reloads, goes there | **Not seen in game yet.** The clock keeps running. The sun stays at midnight; `sunUp` says night. Solar panels give nothing at any hour. Leave and come back: the sun is midnight again |
| F53 | Travel from an eternal day place to an eternal night place and back | **Not seen in game yet.** The sky changes to midnight on arrival, back to noon on return; the clock never pauses |
| F54 | **Wrong value.** Admin sets `eternal: "dawn"` on a place sheet and reloads | The sheet is refused with a message starting with `eternal`; the place stays off or keeps its old sheet |
| F20 | **2 players.** Two players in open space, thousands of blocks apart, open the map and look at the compass | Each sees the other with their name. If the map or compass does not work in an empty world, note it: finding each other then needs our own marker |
| F21 | In open space, open the Places page, choose the Moon, fly 2,000 blocks, choose it again | Only a distance, no "Seen by day" or "night" line, and by the Moon the distance to it changed by about 27 km for each block; in open space far from any body, by a great many more |
| F22 | Cold and heat on, no suit, stand in open sun in open space. Then wear the suit | Frostbite comes as in the shade, and the sun never warms you. With the suit, nothing |
| F23 | Admin: set `starlight` in the open space sheet to `{"cold": 100, "heat": 500, "full": 1000}`, restart, heat on, stand in open sun without a suit | "Direct sunlight. Find shade", then "Burns soon". When health starts to drop, you look on fire. The health drops no faster than on the Moon |
| F24 | While on fire: step into shade. Then burn again and, in turn, die, leave the server, travel to the main world | In shade the harm stops and the fire goes within seconds, with no frost. After each of the others no fire is left |
| F25 | Burning from Hytale's own fire or lava, arrive in open space and leave it again | Hytale's burn keeps its own time and harm; ours neither shortens nor removes it |
| F26 | Travel to open space from the main world, from Mars and from a station trip; open the map each time | From the main world and Mars you float thousands of blocks from the Moon's spot, each in its own place, with nothing around yet; the game draws steadily that far out and you can move. A station trip arrives on the station |
| F27a | By the Moon, stand behind a wall that is between you and the Sun (see the Places page or F23: walk round it until the warning stops), then behind the Moon itself | Both give shade. Say whether it is understandable that the drawn sun is overhead while the shade is to one side |
| F27 | Operator, realism on. In open space fly straight out from the Moon past 900 blocks, with thrusters on, then with them off, then turn round and fly back | A short hitch at the edge. You keep your speed, fly the same way past the things you see and look the same way (note it if the view or speed is turned wrong). No bouncing at the edge |
| F28 | Cross the edge riding something, and again while another player chases and hits you | The mount comes with you and you are still on it. The chaser crosses at the same place and arrives beside you |
| F30 | Cross the edge in creative flight, and again while passed out and drifting | Both are moved to the next surroundings like anyone, once |
| F33 | On the station page pick another body under **Follows** and press **Follow this** twice, then **Nothing**, twice. Open the Places page from the deck each time | The first press says sunlight, cold or heat and the next crossing; the second changes it; distances change and no block moves. If a crossing is named, wait for it, once on the deck and once logged out on it: warnings arrive, you are moved beside the body, also on joining, travel there is refused, it opens by itself with the loose items still there, and they disappear some time later, also if the server was killed while it was closed |
| F37 | (Two players.) In open space, one by the Moon and one by the Earth: both open the map. Then both on the deck of one station, then on the decks of two | Each sees the other once, named, toward where the other really is, never where their blocks would put them; on one deck the game's own mark; after leaving open space the marks are normal again. A player hidden by a vanish mod stays hidden |
| F31 | Throw an item over an edge, once with someone on the far side and once with nobody there | With someone there it appears on the far side. With nobody it waits at the edge, does not fall or vanish early, and crosses when the far side is loaded |
| F32 | Shoot an arrow over an edge, and lead a creature to it | The arrow ends at the edge. The creature is put back inside and does not cross or jitter. A ridden mount is not put back |
| F34 | Stand beside the Moon in open space and look around, fly to it and away, then have a second player stand there too | Balls with their own pictures: the Moon grows as you near it, smoothly, without trailing you or flickering, lit and not hidden by the sky. A moon in front of its planet hides part of it and the two never cut into each other. Watched for a few minutes from arrival, each spins about its tilted axis without a hitch once per turn (Jupiter turns once in about 20 minutes and Saturn in about 21; the Moon, Mercury, Venus and other slow ones barely move). Venus, Uranus, Pluto and Triton turn backward. No Sun. Nobody walks into one, and the other player sees one of each, not yours too. Leaving open space leaves none behind |
| F29 | Log out in open space, then on a copy of the server delete the area of where you were (an added body's mod) and join | You stand beside the Moon at once, without speed, before you can do anything |

Guesses behind Drifting:

All of them come from reading Hytale 0.8.3, and all of them are in `HytaleFloating`. Only that class knows how floating
works, so another way replaces only that class.

| Guess | Check | If it is wrong |
|---|---|---|
| Setting the whole speed every tick holds a player up (way 3 of test 9). Chosen because HelixCore found that forced flight ignores pushes up and down | F1, F2 | Way 1, cancelling only the pull. Then way 2, forced flight, which may only allow sideways drifting |
| Each new speed replaces what the pull added since the last one. The pull is 32 blocks/s2, so half a tick of it is added back | F1 | Rises about half a block each second: remove that half tick. Sinks: make it larger |
| Air drag 1, air friction 0 and air control 0 mean no slowing down and no steering | F1, F3 | Without that, keys are a free thruster and open space must not ship |
| The speed the game reports is the player's real speed when they leave the ground | F1, F2 | Work it out from the last positions |
| Moving at less than half the speed for a second means a wall, not lag | F4, F9 | Look for a block in the way instead |
| Putting back the seven air settings is enough to walk and jump as usual. HelixCore changes none of the seven, and when it resets all settings, ours are set again on the next tick | F5, F7, F10 | Reset all movement settings, and tell HelixCore to apply its own again |

### The suit and its thrusters

Where and who: open space and main world; `ofatech.multiversaltale.travel`, Adventure mode.

From S4 in open space. Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission.
One player in Adventure mode, with air and pressure on from S4.

| # | Do | Expected |
|---|---|---|
| S1 | Craft the Basic Space Suit at the Workbench, under Survival: 10 iron bars, 8 light leather, 10 linen scraps | One suit and one Thruster Control. The control can also be crafted alone |
| S2 | Look at both items, wear the suit, hold the control. Repeat in Spanish and Brazilian Portuguese | Names and texts in that language. The suit looks like Hytale's diving chest piece, the control like its spyglass |
| S4 | Go to open space with the suit, and wait 60 s | No harm. The bar at the top shows the gas falling by 10% a minute |
| S5 | Take the suit off, then put it on again | The dangers start at once, then stop. The breath bar follows without moving |
| S6 | Wait until the gas is at 25%, 10% and 0% | "Suit gas low", "Suit gas almost empty", then the dangers start |
| S7 | Go home with an empty suit on | It is full after 60 s, and the bar at the top goes away |
| S8 | While floating, hold the control, look somewhere and click the first button | One push that way of 0.5 blocks/s for each click, and 10 s of gas less |
| S9 | Click the second button until you stop, then once more | Each click slows you. At rest it does nothing and costs nothing |
| S10 | Hold the first button for 3 s | Write down whether it pushes once or goes on, about 4 times a second at most |
| S11 | Click with little gas left, far from where you last stood | "Only enough to get back. Press again to push anyway". A second click pushes, if it comes 1 to 5 s after the last one. Holding the button for 3 s keeps the question open and pushes nothing |
| S12 | Click without a suit, then on the ground, then with less than 10 s of gas | A message says why, and nothing moves |
| S13 | Use the gas for 5 minutes with the control in the hand and the inventory open | The hand does not shake and the inventory does not close or jump each second |
| S15 | At home with a half full suit, put your head under water for 10 s, then come up | It fills only above water |
| S16 | Wear a suit with no gas in open space with cold and heat on | It stays on, no harm from cold or heat, and it fills again at home |

Guesses behind The suit and its thrusters:

All of them come from reading Hytale 0.8.3. The gas is in `WornSuit`, the buttons are in `HytaleThrusters`, and the items are
in `src/main/resources/Server/Item/Items/MultiversalTale/`.

| Guess | Check | If it is wrong |
|---|---|---|
| The suit's durability can hold the gas. Hytale then saves it and draws the item's bar | S3, S6, S14 | Keep the gas in the item's own data, without a bar |
| Changing the durability once a second is not seen or heard | S13 | Write it every 5 s and at each push |
| An interaction of our own runs for each click, on the server only | S8, S9, S10 | A command and a button on our own screen |
| A push from the interaction is used on the next tick, because we set the whole speed anyway | S8 | See the guesses under "Drifting" |
| Both items of the recipe reach the player | S1 | Nothing is lost: the control has its own recipe |
| Hytale's pictures and models for the diving chest piece and the spyglass fit until we have our own | S2 | Make our own first |

### Giving up

Where and who: open space; `ofatech.multiversaltale.travel`, Adventure mode.

Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission.
One player in Adventure mode, floating without a suit, with the dangers off.

| # | Do | Expected |
|---|---|---|
| G1 | Open the Places page in the main world, then after floating for 5 s | Neither time is there a give up slider |
| G2 | Float for 10 s more than 4 blocks from any block, open the Places page, move the give up slider part of the way and wait 5 s, then move it to its end | Nothing happens until the slider is at its end. Then an ordinary death: "You gave up, lost in space", and the server's death rules decide what you keep |
| G3 | The same within 4 blocks of a block, and with a suit that has gas | Refused |
| G4 | **2 players.** Get hit by another player while stranded, then move the give up slider to its end at once | Refused because of the fight. It works again after Hytale's combat delay |

Guesses behind Giving up:

| Guess | Check | If it is wrong |
|---|---|---|
| Adding Hytale's death component, as its `/kill` does, gives a death with our text and the usual death rules (`HytaleBodies.die`) | G2 | Deal the damage through `DamageSystems.executeDamage` |
| Four blocks to each side of the head is as far as a player can grab | G2, G3 | Change `ARM_REACH` in `HytaleBodies` |
| Another mod can use our `CanMove` class without either mod listing the other in its manifest | G5 | List the other mod as an optional dependency |

### Sky events

Where and who: main world and Moon; admin with `ofatech.multiversaltale.sky.run`.

- [ ] The Places page in the main world and on the Moon lists what runs, what comes and, in the main world, the longest waits.
- [ ] The solar eclipse **Start** button on the Places page at noon changes the weather; **Stop** puts the old weather back.
- [ ] Optional, for those who use commands: `/places sky start --event=multiversaltale:solar_eclipse` does the same: Hytale lets the `--event=` form through.
- [ ] Look at this first, before anything counts on it: switch "Our own moon pictures" on at night in the main world.
      The moon changes to ours without a flicker or a disconnect, and a growing moon is lit on the right.
- [ ] With it on, the moon you see has the phase the Places page names, also the next night and after reconnecting.
- [ ] Switch it off, or go to another place: Hytale's moon is back. No error in the log.
- [ ] With it on, start a lunar eclipse: the red moon is full.
- [ ] With the default settings, a lunar eclipse that comes by itself turns the moon red (about every 146 hours; the
      first after about 73 hours of the world's clock).
- [ ] With "Moon and eclipses" on more, a lunar eclipse that comes by itself and is partial: the moon is full and dimmed, not red, and on the Moon the
      daylight dims without turning red. A total one is red. (**Start** always shows the total one.)
- [ ] The Places page fits the sky lines and buttons; the right side scrolls and the start buttons work.
- [ ] With a weather set by `/weather set`, a sky event leaves it alone and admins are told.
- [ ] The notice comes one game hour before, once; a player who switched their notices off gets none.
- [ ] A stop button on a page left open does not end an event that began afterwards.
- [ ] The moon line on the Places page names the moon you see in the main world, by day and at night; on the Moon it says there is none.
- [ ] Dusk and dawn: note the game time at which the world turns dark and light, and whether a player in the open still
      warms from the sun then. Compare with `DayStarted` (about 4:01) and `NightStarted` (about 17:34).

### Sky events in History

Where and who: main world; admin with `ofatech.multiversaltale.sky.run`.

- [ ] Start and stop a sky event by command and by the page: History shows four entries, each with the mod, the admin and
      the event, readable in all three languages. An event that starts on its own adds none.

### Planet weather and lightning

Where and who: main world, Moon and other places; admin with `ofatech.multiversaltale.sky.run`.

- [ ] An aurora night in the main world (its **Start** button on the Places page) has green colours that read as an
      aurora, and the moon keeps its phase.
- [ ] A sheet with a storm on a place with air: the storm shows, rain or sand falls, and the weather is put back.
- [ ] Switching `multiversaltale:weather-storm` off ends a running storm within a second.
- [ ] A world with a fixed weather keeps it, and one without reports no forced weather to other mods.
- [ ] A player travels to a place while it is still loading: nothing is logged about its weather.
- [ ] With `multiversaltale:weather-hurts-players` on and a storm: the warning comes at once, no hit for a minute, then
      marked spots can be seen and lightning with thunder strikes them; standing there takes a quarter of full health.
- [ ] Under a solid roof or in a full room nothing hits; under glass it does.
- [ ] A player in Creative mode is never hit.
- [ ] Watch one sunrise and one sunset in the main world with the Places page open: "(no sunlight now)" at the solar
      eclipse goes and comes when the light does (about 4:01 and 17:34), and on the Moon burning starts and stops with it.
      The log has no "sunlight cannot be read".
- [ ] Stand under glass in a storm with hurting on: lightning still hits. Under a solid roof it does not.
- [ ] Wear armour in a storm: a hit still takes a quarter of full health.
- [ ] Sprint a fast mount and fall from high up in a storm: no second warning. Teleport far away: the warning comes again.
- [ ] On the Moon as shipped, nothing switched on: within about 4 real hours a shower comes by
      itself, or press its **Start** button on the Places page. Streaks and explosions show, no warning appears, standing
      on a mark takes no health and no block changes.
- [ ] During a shower on the Moon the black sky stays; a mark and a falling streak
      appear far off, and 5 seconds later an explosion with a sound. Both are seen from 64 blocks.
- [ ] With hurting on: a warning, a full minute, and standing on the mark takes a quarter of health; under a roof it does not.
- [ ] A storm in a place with its own sky really covers that sky, and the place's sky returns afterwards.
- [ ] With hurting on, under a long shower: about one mark in four is within 8 blocks of you, the rest far off; walking
      off a close one in its 5 seconds is enough. With hurting off none comes close.
- [ ] Compare the drawn mark with the real reach: 3 blocks for lightning, 4 for a meteor, and 1 more in height.
- [ ] Watch the falling streak: it falls towards the mark, fast enough, and lands when the crash comes after 5 seconds.
- [ ] Wear armour under lightning or a meteor: one piece loses durability with each hit.
- [ ] A launch pad with a high speed, and a strong knockback (Toad Rhino): note whether the storm warning comes again.
- [ ] In a storm with hurting on, each of these brings the warning once more, and only once: `/tp`, a warp, a ControlCore
      teleport request, a teleporter block, a respawn. Walking, a mount, a glider and a launch pad do not. Note what
      waking up in a bed does.
- [ ] Get out of bed in a storm with hurting on: the warning comes once more (read in Hytale's code, never seen).

### Tornado

Where and who: a place other than the main world, then the main world; admin with `ofatech.multiversaltale.sky.run`.

Add `multiversaltale:tornado` to a place's `planetWeather`, switch weather-hurts-players on and start it there.

- [ ] With weather-breaks-blocks on, outside the main world, leaves really go under the column: at most 4 a second and
      200 for one column, nothing drops, and no line "fault of MultiversalTale" appears in the log.
- [ ] A column is seen about 40 blocks off and crosses slowly, with marks on the ground ahead of it; no gaps in it.
- [ ] Walking gets you away from it, also while slowed; within 6 blocks of it you are slowed and, after the minute, hurt
  for a quarter at most every 5 seconds. A roof or a full room protects. Nothing is pushed; with weather-breaks-blocks off no block changes.
- [ ] Start in its middle and walk, in any direction, also the column's own: you are out of reach within about 12 seconds.
- [ ] With frostbite, the column does not slow you further; you can still get away (frostbite alone is very close to the
  column's speed). Note whether two slowing effects multiply for a player.
- [ ] It does not cross into unloaded ground, and is gone when the event ends.

### Zones

Where and who: main world and places; admin.

Put a file like the example of docs/api.md in the folder `zones`, with `multiversaltale:radiation` as the danger,
switch that danger on and press **Reload places**.

- [ ] Inside the box the meter rises and on leaving it drains; the hint shows once on entering, also in the main world.
- [ ] Changing the box in the file and **Reload places** pressed while standing in it applies within a second.
- [ ] Measure, with a slow connection too, how long joining takes until the player's first turn (the first warning or
  meter change). Above 10 seconds another mod's hurting weather can hit a newcomer before their warning.
- [ ] With `"until"` and no mod that answers, stand in it: nothing happens and **Reload places** and the place's line say why; a player without that
      right is told nothing about zones.
- [ ] Die in a zone: nothing for 60 seconds after the respawn.
- [ ] A zone of biomes in the main world and in one of our places: note which of them answer with a biome.
- [ ] Two overlapping boxes of one danger fill faster than one.

### The Space page

Where and who: open space; `ofatech.multiversaltale.travel`.

| # | Do | Expected |
|---|---|---|
| SP1 | Float in a suit, press **Ctrl + F**, open Mod Hub, MultiversalTale, **Space** | A page with your meters, gas, speed and distance, with no error in the log |
| SP2 | Leave it open for 20 s while drifting | The numbers change once a second |
| SP3 | Close it, open it again, then close it with Escape | It opens and closes each time |

### Craters with nobody near

Where and who: Moon and open space; `ofatech.multiversaltale.travel`.

- [ ] With weather block damage on, walk more than 96 blocks away just after a meteor hits: no crater is dug, also not
      when you come back.

### Space stations

Join a world with the right to travel to Open Space, and carry 40 iron bars and 20 copper bars.

| # | Do | What should happen |
|---|---|---|
| ST1 | Carry the price split between hotbar, storage and backpack. MultiversalTale page, **Space stations**, type a name, **Build a station** | The bars are taken, exactly the price, and the station is built |
| ST2 | **Travel there** | You arrive on a 7x7 deck. Standing and walking work |
| ST3 | Jump on the open deck | You float away, and the thrusters bring you back |
| ST4 | Place and break a block; open ControlCore's map | Both work, and the claim shows on the map |
| ST5 | Close a room with an Air Maker and jump inside; walk out of its door | You fall back inside; the change at the door does not jolt |
| ST6 | Make a hole in the room's wall | The room says it is open |
| ST7 | Press **Close station**, then again, then **Travel there** | It leaves the list; the blocks and claim stay, and you cannot build |
| ST8 | Build a new one with fewer bars than the price; then with enough iron but too few copper, and the other way round | Nothing is taken and nothing is built |

### Safe return

Admin: turn on **Safe return instead of drifting**, on a station in Open Space.

| # | Do | What should happen |
|---|---|---|
| SR3 | Drift fast in open space and use a station's "go" button or `/station go <name>` | You are told you are already in open space, and drift on |
| SR4 | Drift fast, go to the Moon from the Places page, then at once `/station go <name>` | You arrive on the deck standing still and do not slide off |
| SR1 | Jump off the deck and keep going | About 16 blocks out you are back on the deck, standing still, and stay there |
| SR2 | Turn the setting off and jump again | You drift on |

### Station gravity: the first landing

Where and who: an open-space station, its owner, Adventure mode, fall damage on. Build a tall sealed room on the station
with a Gravity Generator. Keep other damage sources away.

| # | Do | Expected |
|---|---|---|
| SG1 | Build up speed inside the sealed room with the generator off, then switch it on while still moving fast. Then jump from a high ledge after the first landing | Entry brakes the drift once; the first landing does no fall damage. The later fall does ordinary damage |
| SG2 | Repeat SG1 with a delayed client connection and visibly delayed movement updates | The first landing is protected, and the protection does not carry into the next fall |
| SG3 | Teleport out of a protected fall, then teleport into the closed room while drifting and land. Try a later ordinary fall too | The old protection does not follow the teleport; gravity starts cleanly at the destination and protects only its own drifting handoff |

### Station gravity: the basics

Where and who: an open-space station and its owner. SG8 needs a stranger and a trusted member; SG9 needs TechnicalCore.

| # | Do | Expected |
|---|---|---|
| SG4 | Craft a Gravity Generator at the Workbench, place it on the station deck within 32 blocks above or below Y=121, and switch it on from its page | The page shows it running, and a player standing in a closed room of the station has weight |
| SG5 | Build a sealed stone room on the station deck with no air supply, put the generator inside, and switch it on | A player standing in the room has weight even though there is no air |
| SG6 | With the generator running, stand on the open deck. Then switch it off and stand in a closed room filled with air | The player floats on both: open decks always float, and air alone gives no weight |
| SG7 | With the generator on and the room closed, open the outside door, wait a few seconds, then close it | Weight goes while the door is open and comes back once the room is closed again |
| SG8 | A player who is neither the owner nor a trusted member opens the generator page; then a trusted member does | The stranger's switch buttons are disabled; the trusted member can switch it |
| SG9 | With TechnicalCore installed, cut power to the running generator, restore it, and watch the page for a minute | Weight stops on the cut and returns on the restore, with no flicker on and off during the minute |
| SG10 | Stand still on the floor of the closed room with the generator on, switch it off from its page, then jump | The player stays on the floor when it goes off, and floats after jumping |
| SG11 | Place two generators in the same room, run one and switch the other off | The room still has weight from the running generator |
| SG12 | Break the Gravity Generator with a pickaxe, in Adventure mode, and pick up what drops | Exactly one Gravity Generator drops |
| SG13 | Switch the generator on, restart the server, and join again | It is still on after the restart, and one left off stays off |
| SG14 | On a server without TechnicalCore: place a generator on the station, switch it on, stand in the closed room, then break it | The block loads, gives weight in the closed room, and drops exactly one item |

## 3. One player, with a restart

### The places' worlds

Where and who: open space and the Moon; `ofatech.multiversaltale.travel`, and access to the server's files.

| # | Do | Expected |
|---|---|---|
| W3 | Build something there, restart, and go back | It is still there |
| W9 | Restart with an undamaged Moon | It opens at start. If the log says `MT_Moon` or its biome is missing, our check runs too early |
| W9b | Place a block on the Moon, leave, restart and come back; look in the worlds folder | The block is still there, and there is one Moon world, no copy per visit or player |

### The places' worlds: Travel

Where and who: main world, Moon and open space; `ofatech.multiversaltale.travel`.

| # | Do | Expected |
|---|---|---|
| T8 | Log out on the Moon, stop the server, move the Moon's world folder away, start, join | You join where you left the ordinary world, not at the main world's spawn |

### Days on the Moon

Where and who: Moon, with time commands in the main world; admin with `ofatech.multiversaltale.travel`.

| # | Do | Expected |
|---|---|---|
| MD6 | Restart the server and look at the Moon's `config.json` | The day and night lengths are 7,200 seconds each, and the world opens |

### Rooms that hold air

Where and who: Moon (H16 main world); `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

| # | Do | Expected |
|---|---|---|
| H12 | Log out inside without a suit, restart the server the usual way, join | No harm, and the room is full again within about 10 s. The machine still knows its owner |
| H13 | Switch the machine off, restart, join | Its 5 minutes went on running |

### The survivor's return

Where and who: open space; `ofatech.multiversaltale.travel`, admin for the setting.

| # | Do | Expected |
|---|---|---|
| R3 | Restart the server the usual way while waiting | The wait goes on where it was |

### Seasons and crops

Where and who: main world and a second world with seasons; admin.

- [ ] Unload the mod on a running server: Hytale's own crop rule is back, and crop rules of other packs still work.
- [ ] A season or sky notice is not sent after a restart that happened inside the last hour before it.

### Pressure, cold, heat and radiation

Where and who: Moon; `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

| # | Do | Expected |
|---|---|---|
| D12 | Restart the server while a player is passed out or has frostbite | With our mod there, it comes back with the kept meter. With our mod removed, it ends within 3 s of joining |

### Drifting

Where and who: open space; `ofatech.multiversaltale.travel`, Adventure mode.

| # | Do | Expected |
|---|---|---|
| F8 | Leave the server while floating and join again | The player goes on drifting. The speed is also kept over a server restart |
| F16 | Restart the server, go to open space and reach the Moon before anyone else has opened it, flying fast | Either you land, or you are told it is not available and pass through; flying out of reach and back lands |

### The suit and its thrusters

Where and who: open space and main world; `ofatech.multiversaltale.travel`, Adventure mode.

| # | Do | Expected |
|---|---|---|
| S14 | Leave with a half full suit, restart the server, join | The same gas |

### Sky events

Where and who: main world and Moon; admin with `ofatech.multiversaltale.sky.run`.

- [ ] Stop the server during an event and start again: the weather is as before the event.
- [ ] Kill the server process during an event and start again: the weather is not the event's.

### Space stations kept

| # | Do | What should happen |
|---|---|---|
| ST9 | Build a station, place a block on it, restart, **Travel there** | The station, its block and its claim are still there |
| STP3 | Start the server with a copy of a save from before station links existed, then open Places as an owner or trusted member | The open station is listed by its saved name |

### Saved meters and drift

Where and who: Moon and open space; `ofatech.multiversaltale.travel`.

- [ ] Get half way to fainting on the Moon and drift in open space, then restart the server and join: the meters and the
      drift speed are as before. The breath bar and the suit's gas are not refilled by leaving and joining.

## 4. With a second player

### The places' worlds: Travel

Where and who: main world, Moon and open space; `ofatech.multiversaltale.travel`.

The rules are tested without the game. Finding a spot and moving the player are in `HytaleMovers` and were only read in
Hytale 0.8.3.

| # | Do | Expected |
|---|---|---|
| T12 | **2 players.** On the Moon with two players, take one's travel permission away and let them accept a ControlCore teleport request there; then give it back. Repeat between the ordinary worlds without the permission | Refused, then works. In the ordinary world it always works |
| T13 | **2 players.** Stranded in open space, ask a friend there for a teleport to them | Refused |
| T14 | **2 players.** As T12 and T13, and also as a ghost: accept a teleport request where it is refused, once with each player accepting | The refused traveller reads why, in their own language; the other player reads only that they cannot teleport there. Nobody's name or place is in the reason |
| T15 | **2 players.** One drifts in open space while the other, an admin, freezes them in ControlCore, then lets them go. Try the thrusters while frozen | Frozen, they hang still and the thrusters do nothing; let go, they drift on as before |

### Rooms that hold air

Where and who: Moon (H16 main world); `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

Go to the Moon on the Places page (pick **Moon**, **Go**), which needs the travel permission. One player in Adventure mode, with
`multiversaltale:air-danger` on, a suit, two Air Makers, stone, glass and a door. H11 also needs a second player who is not
an admin.

| # | Do | Expected |
|---|---|---|
| H11 | **2 players.** The other player tries to switch the machine off and to break it, while it is full and then while the room is open and empty | Refused with a reason, except breaking the one that gives no air, which drops as an item |

### Drifting

Where and who: open space; `ofatech.multiversaltale.travel`, Adventure mode.

Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission. One player in Adventure mode with every danger off.
Nothing pulls you in open space: you keep your speed and direction. Players arrive 10 radii from the body they come from, floating.

| # | Do | Expected |
|---|---|---|
| F6 | **2 players.** Get hit by another player while floating | The hit changes the speed, and the new speed stays |
| F9 | **2 players.** Repeat F1 on a slow connection, and with a second player watching | Still smooth enough to play. Write down what the second player sees |

### Tornado

Where and who: a place other than the main world, then the main world; admin with `ofatech.multiversaltale.sky.run`.

Add `multiversaltale:tornado` to a place's `planetWeather`, switch weather-hurts-players on and start it there.

- [ ] **2 players.** A second player standing where a column appears is neither slowed nor hurt for 10 seconds.

### The emergency call

Where and who: open space; `ofatech.multiversaltale.travel` for both.

Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission.
Two players in open space, one of them floating. C3 also needs a mod that
offers our service `GroupSource`, as HelixCore does.

| # | Do | Expected |
|---|---|---|
| C1 | **2 players.** The floating player presses the call-near button on the Places page, with the other within 512 blocks | The other sees a message at the side and in the chat with name, place, position, speed and gas, and a marker "SOS" with the name on the map and the compass |
| C2 | **2 players.** Go on floating for a minute, then land on a block | The marker follows, then goes away within a few seconds |
| C4 | **2 players.** Pass out without a group | Nobody is called |
| C5 | **2 players.** Call twice within a minute | The second is refused |

Guesses behind The emergency call:

| Guess | Check | If it is wrong |
|---|---|---|
| A marker of our own shows on the map and the compass, also in a world without ground (`HytaleCallMarkers`) | C1, C2 | Send the position again every 10 s in ControlCore's warning bar |
| Hytale's picture for players fits the marker | C1 | Use another of its marker pictures |

### Private station names in Places

Where and who: default world; one station owner and a second player. The owner has `ofatech.multiversaltale.travel` to
build the station. The second player opens Places as a normal player and, for STP5, with `ofatech.multiversaltale.admin`.

| # | Do | Expected |
|---|---|---|
| STP4 | The second player opens Places before the owner adds them, while trusted, and again after the owner removes them | Before and after membership there is no name, count or heading. While trusted, the station appears by name, with no new travel action |
| STP5 | Give the second player admin permission after their removal and reopen Places | The other player's station is still absent |

### Rescue

Where and who: open space; `ofatech.multiversaltale.travel`. Two floating players in suits.

| # | Do | Expected |
|---|---|---|
| RS1 | **2 players.** With different gas, within 4 blocks, the one with more picks the other on the MultiversalTale page in Mod Hub and presses **Give air** | Within 2 s both gauges show the middle of the two |
| RS2 | **2 players.** The other presses the call-near button, then you press **Pull** and push with your suit | They follow about 2 blocks behind, without jerking |
| RS3 | **2 players.** Either of you presses **Stop pulling** | They are no longer pulled and both keep drifting. The SOS marker goes only if the pulled player pressed it |
| RS4 | **2 players.** Press **Pull** for someone who has not called | Refused |

## 5. With another mod, a test mod or a broken file

### The places' worlds

Where and who: open space and the Moon; `ofatech.multiversaltale.travel`, and access to the server's files.

Travel on the Places page. Going needs the permission `ofatech.multiversaltale.travel`, which only admins have at first.

| # | Do | Expected |
|---|---|---|
| W5 | Stop the server, move `config.json` out of the open space world's folder, start and travel | "Unavailable" with the reason, the other places work, and the other files in the folder are unchanged |
| W7 | Log out on the Moon and stop the server. In `config.json` of the Moon's world, change the terrain name `MT_Moon` to `MT_Missing`. Start and join | The log says there is no terrain file `MT_Missing`, and the Moon stays closed. The player joins at their return point. If there is none, Hytale puts them at the main world's spawn, says the old world was not found, and forgets the old position |
| W8 | Put `MT_Moon` back, restart and go to the Moon | It opens as it was, with no ground of Hytale's own in it |
| W10 | Add a terrain file of your own that names a biome `MT_Missing`, and use it as in W7 | The log names the missing biome, and the Moon stays closed |
| W11 | In that file, add an entry without a biome name to `Biomes` | The Moon stays closed and the log says why. The server and the other worlds start |
| W12 | Give a place file of your own a weather `MT_Missing` and a new id, start, then reload the places as admin | The log warns once, naming `MT_Missing` and the place. The reload lists it too. The place can still be visited, under the game's own sky |

### Mars

Where and who: Moon and Mars; `ofatech.multiversaltale.travel` and `ofatech.multiversaltale.travel.multiversaltale.mars`.

Permission: `ofatech.multiversaltale.travel.multiversaltale.mars`.

- [ ] With HelixCore giving a speed or flight trait: the jump stays the same, is not doubled, and the trait stays

### Seasons and crops

Where and who: main world and a second world with seasons; admin.

- [ ] Change and save a `LightLevel` rule file while the server runs, then remove it: crops follow the new rule and the
      season each time, and the log shows no error.
- [ ] With another mod or pack that changes the `LightLevel` rule installed, also after it reloads its assets: its
      change and the season both count.

### The places' worlds: The Places page and its commands

Where and who: main world and Moon; an admin, and a player without the travel permission.

What the page shows and does is tested without the game. How it is drawn (`PlacesPage`, the four `.ui` files) and how
the command is read (`SpecCommand`) were only checked against Hytale 0.8.3's source and its own pages.

| # | Do | Expected |
|---|---|---|
| P7 | Do W5, then open the page | The place says "Unavailable" with the reason |

### Air

Where and who: Moon; `ofatech.multiversaltale.travel`, Adventure mode, admin for the settings.

Needs a way to reach the Moon (step 6 of the [places design](superpowers/specs/2026-12-24-places-and-moon-design.md)), one
player in Adventure mode, and `multiversaltale:air-danger`, which is off at first.

| # | Do | Expected |
|---|---|---|
| A9 | With HelixCore, a race that breathes under water, on the Moon | Chokes on the Moon, and still breathes under water at home |

### Drifting

Where and who: open space; `ofatech.multiversaltale.travel`, Adventure mode.

Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission. One player in Adventure mode with every danger off.
Nothing pulls you in open space: you keep your speed and direction. Players arrive 10 radii from the body they come from, floating.

| # | Do | Expected |
|---|---|---|
| F10 | With HelixCore, a flying race flies in open space, then stops flying | Flies as usual, then floats |

### Giving up

Where and who: open space; `ofatech.multiversaltale.travel`, Adventure mode.

Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission.
One player in Adventure mode, floating without a suit, with the dangers off.

| # | Do | Expected |
|---|---|---|
| G5 | With HelixCore or another mod that offers `CanMove`, as a flying race | Refused, because that player can still move |

### Sky events

Where and who: main world and Moon; admin with `ofatech.multiversaltale.sky.run`.

- [ ] From another mod, `worlds().at` in an open place gives a sun direction that follows the drawn sun (above the horizon about 4:48 to 19:12), and
      `DayStarted` and `NightStarted` come at sunrise and sunset.

### Planet weather and lightning

Where and who: main world, Moon and other places; admin with `ofatech.multiversaltale.sky.run`.

- [ ] With a test mod that adds a sky event (see docs/api.md): the panel has its switch, named with the mod's id, in all
      three languages. The mod's `start` shows the sky and `stop` ends it; with the switch off `start` is refused and a
      running one ends.
- [ ] With a test mod that adds a weather kind and a sheet that asks for it: its weather shows, `strike` is called near
      players, and the panel has a switch named with the mod's id, in all three languages.
- [ ] A hurting test kind: nothing is called with "Weather hurts players" off; with it on, the warning, a full minute, then
      a mark on the ground and the call 3 seconds later. Never in the main world.
- [ ] Who is listed in a world without getting turns (dead, spectating, loading)? Such a player holds a hurting test
      kind back for 10 seconds, no longer.
- [ ] A test kind that changes a block in `strike` through `blockChanges()` succeeds (not `WrongThread`), and only with
      "Weather breaks blocks" on; a claim is respected.
- [ ] A test kind that throws every time: a few log lines, then it is off until the mod is loaded again; storms still work.
- [ ] `/plugin unload` the test mod in the middle of its weather: the sky ends within a second, no errors.
- [ ] With a mod whose danger source throws an `Error`, the other players and our own dangers still work, and it is
  logged once.
- [ ] The log has no "no particle" line. Without MT_Meteor_Streak (rename it in a test build): one line, no crash, no harm.

### Zones

Where and who: main world and places; admin.

Put a file like the example of docs/api.md in the folder `zones`, with `multiversaltale:radiation` as the danger,
switch that danger on and press **Reload places**.

- [ ] With HelixCore: give a zone `"until":"check_flag"`, stand in it, set the flag with HelixCore: the meter stops within 2
      seconds. Switch the link with HelixCore off on the links screen: the zone does nothing and **Reload places** and the place's line say why.
      Start without HelixCore: the mod loads and nothing about it is in the log.
- [ ] With TechnicalCore: a solar panel on Mars at noon gives 43% of what it gives on the Moon at noon; one in the main
      world dims while a solar eclipse runs and recovers after it; switch the link with TechnicalCore off: full again.
      In open space the clock keeps running by the world clock and the sky is fixed at noon; solar panels there give
      power at any hour. Not seen in game yet.
- [ ] In open space at night, a solar panel still gives full power: stand at night in open space with a panel and confirm
      its bar stays high, then repeat on a planet at night to see it stop.
- [ ] With TechnicalCore: start a solar eclipse by hand on a day without one: a panel dims, is weakest for most of the
      middle, and is full again when it ends.
- [ ] With a HelixCore pack that has a calendar: the main world's season is HelixCore's; switch the link off: ours again.
- [ ] With a mod that rates you immune to cold, open a place's details on the page: cold says
      "(immune)" and is still listed.
- [ ] Both load orders: HelixCore is not in our manifest, so start once with HelixCore loaded before MultiversalTale and
      once after it (the server log names the order). Both times the link is on and a flag ends a zone.
- [ ] With a test mod that registers an armour item as a suit (cold only, 120 gas): on the Moon it keeps the cold out and
      gives no air; with air cover too, it gives breath until its bar is empty; without the test mod it protects nothing
      and the bar is as it was.
- [ ] With a test mod that cancels `PlaceEntering` with a reason: the page button and a portal block show the
      reason, the place's world is not opened, and **Back** from another place still works.
- [ ] With a HelixCore that lacks the calendar or the flags, as its `main` does today: the links screen shows the link as
      failed, with the reason, and the log has `Link multiversaltale:helixcore could not start` with a
      `NoSuchMethodError` or `NoClassDefFoundError`. Test everything else with HelixCore's `feat/several-groups` build.

### The emergency call

Where and who: open space; `ofatech.multiversaltale.travel` for both.

Go there on the Places page (pick **Open Space**, **Go**), which needs the travel permission.
Two players in open space, one of them floating. C3 also needs a mod that
offers our service `GroupSource`, as HelixCore does.

| # | Do | Expected |
|---|---|---|
| C3 | **2 players.** Pass out with a group, after having called "near" before | Only the group is called, once, and the player is told so |

### Realms

Where and who: the main world; a place sheet of your own with `"place": false`, `"in": "main"` and
`"realm": { "playersMayEnter": true }`. Entering is by command or the Places page.

| # | Do | Expect |
|---|---|---|
| RL1 | Start with the sheet, open the Places page, pick the realm and press **Enter realm**; then `/realm enter <its id>` | The realm is listed under its world; each way takes you in and says it can be watched from outside. `/realm leave` brings you back. Without `playersMayEnter`, a player who is no admin is refused |
| RL9 | One player, two own-land sheets with `world` and `"realm": {"playersMayEnter": true}`. Enter the first without travel permission, try `/realm watch`, then enter the second from the page. Log out and back in; leave during combat. Re-enter and die, first with ghosts off, then with ghosts on and let the ghost end | Entry works from either world and asks about unprotected dangers. Watching is refused. Rejoin stays inside; leaving, and respawning or ending the ghost, return to the first departure point. Inventory follows the realm world's normal death rules |
| RL7 | The same two as RL2, apart: one sends `/cc-tpa`, the other accepts; then in the same layer send and accept again, and one enters or leaves the realm before the move | Apart, nobody moves and no message names a realm; in the same layer it works; a change before the move stops it |
| RL8 | Two players. The sheet names the first in `watchers`; the second runs `/realm enter <id>`, the first `/realm watch <id>`. The watcher breaks a block, opens a chest, hits the other and a creature, types in chat, talks, `/spawn`; the one inside looks around, at the map and the player list. Then `/realm unwatch` and repeat; then watch again and reconnect | The watcher sees the one inside and is not seen by them anywhere; every act is refused and only `/realm` runs. After unwatching, or reconnecting, everything works again |
| RL6 | In a realm whose sheet does not say `useBlocks`: break, place and use a block, open a chest and a door, use a bucket, hoe and watering can, pick a crop, press the pickup key on a dropped item and on a rock or flower; then `/realm leave` and repeat | In the realm nothing changes and nothing is picked up, and one message says why; after leaving all of it works |
| RL2 | Two players on the realm's world: one enters; open the map and the player list; then leaves | While apart neither sees the other in the world, on the map or in the player list; after leaving, both at once again |
| RL3 | The same two, apart: each writes in chat, then one leaves and each writes again | Apart, neither reads the other's message; afterwards both do |
| RL4 | The same two, apart and close together, with voice chat on: each talks, then one leaves | Apart, neither hears the other; afterwards both do |
| RL5 | The same two, apart, with fighting between players on: each hits the other with a weapon and with an arrow, then one leaves | Apart, no damage and no pushing; note any effect or particle that still lands. Afterwards hits count again |
| RL10 | Stand in a realm whose sheet says `temperatureMin` or `temperatureMax` and whose air is breathable, without a suit, then put the suit on | The cold or heat meter fills as in any hot or cold place: a warning, then harm. With the suit it fills nothing |

### Example realm

Where and who: main world; admin for the **Example realm** setting; `ofatech.multiversaltale.travel`.

| # | Do | Expected |
|---|---|---|
| QH1 | Turn **Example realm** on in ControlCore's Places settings, then open the Places page | Quiet Hollow is listed as a realm; with the setting off it is not listed anywhere |
| QH2 | `/realm enter multiversaltale:quiet_hollow`, then `/realm leave` | You arrive standing on flat grass in Quiet Hollow; leaving brings you back to where you left the ordinary world |
| QH3 | Turn **Example realm** off while standing inside Quiet Hollow | You are sent back to where you left the ordinary world |
| QH4 | Enter Quiet Hollow, leave the server, turn **Example realm** off, restart and rejoin | You are back where you left the ordinary world; no Quiet Hollow world is made for you |
| QH5 | With **Example realm** off, open the Places page, run `/realm`, and call the API | Quiet Hollow appears nowhere and no world is created |

### Places and trips of other mods

Where and who: main world and the mod's place; admin.

These need a small test mod that adds a place and calls `travel` from a block.

| # | Do | Expect |
|---|---|---|
| M1 | Add a place from a mod, travel there, stop, remove the mod, start | The world stays closed, nothing of it is lost |
| M2 | Add a second mod with the same id that sorts first, start | The first mod keeps its world; **Reload places** and the place's line say why the other is off |
| M3 | Stand in a block that calls `travel` every tick, without a suit, towards the Moon | One question, repeated at most every 5 seconds, and no trip |
| M4 | Step off the block and on again within 30 seconds | You travel |
| M5 | Give a player only `ofatech.multiversaltale.travel.<mod>.<name>` | That place opens for them and the Moon does not |

### Server cost of the worlds

Where and who: a throwaway server folder, never your own worlds; the console only.

| # | Do | Expect |
|---|---|---|
| SC1 | With none, one (Moon), three (Moon, Mars, Titan) and all 8 of our worlds already saved, start the server four times each, alternating the cases. Read "Server Booted! ... took", the java process's memory 30 s later, and the size of `universe\worlds` after `stop` | Done 2026-12-27 at 101c2d5, no players. Below |

The worlds were set up by writing each one's `config.json` and owner file as the mod does on first travel; the log showed all 8 loading with their terrain. Quiet Hollow is off by default and was left out. Ryzen 7 9800X3D, 31 GB RAM, Java 25.0.4.1, no `-Xmx`, Hytale 0.8.3, ControlCore 0.29.0, ScienceCore 0.3.1. Other builds ran at the same time (CPU 15-79%, 2-7 Gradle processes). The first start (worlds new on disk) took 6.3 / 6.6 / 7.0 / 7.0 s; its memory was not read.

| Restart | Value | none | one | three | all |
|---|---|---|---|---|---|
| 1 | start, s | 8.3 | 7.8 | 7.9 | 6.7 |
| 2 | start, s | 7.2 | 7.0 | 8.3 | 7.6 |
| 3 | start, s | 9.3 | 9.5 | 10.3 | 6.9 |
| median | start, s | 8.3 | 7.8 | 8.3 | 6.9 |
| 1 | working set / private, MB | 1208 / 1256 | 1134 / 1190 | 1170 / 1220 | 1431 / 1619 |
| 2 | working set / private, MB | 1129 / 1177 | 1130 / 1183 | 1200 / 1253 | 1545 / 1681 |
| 3 | working set / private, MB | 1022 / 1071 | 1019 / 1075 | 1126 / 1176 | 1428 / 2014 |
| median | working set / private, MB | 1129 / 1177 | 1130 / 1183 | 1170 / 1220 | 1431 / 1681 |
| first start | worlds folder, bytes | 184414 | 369257 | 737800 | 1638444 |
| 3 | worlds folder, bytes | 630653 | 1259530 | 2521068 | 5592104 |

"none" still has the mod installed and Hytale's own default world.

### Other universe

Where and who: the Places page; admin (`ofatech.multiversaltale.reload`), the setting "Other universes" on.

Seen by the lead on 2026-12-29, one player, jar of commit `17735f3`. The owner has not tested this.

- Passed: the setting switched on with `/cc-set`; "Another universe" and "Mars, always night" showed on the Places
  page; trips to both Mars worlds and back; ours had daylight, the other stayed dark with stars; after a restart each
  world kept its own placed blocks; the radiation warning asked for the command twice within 30 seconds.
- Limits: the two landings were at different heights (y 91 and y 108), so the land is not the same; the worlds share
  terrain settings only, and no text may promise the same map. The ground of the other Mars was too dark to see a block
  two steps away (changed afterwards, see below).
- Not checked: the grey new moon, a refused trip, a player who is not an admin, rejoining while on the other Mars, a
  second player.

To check:

- [ ] On a newly made other Mars the ground can be read at night, about as on a clear night of Hytale's own, under a
      black sky full of stars, with no moon drawn.
