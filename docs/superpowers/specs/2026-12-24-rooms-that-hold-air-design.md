# Rooms that hold air

Date: 2026-12-24. Status: **approved by the lead on 2026-12-24,** with all seven
recommendations and seven changes, which are worked in below. It builds on
[places and the Moon](2026-12-24-places-and-moon-design.md) and [open space](2026-12-24-open-space-design.md).

Marks: **[owner]** is a rule already approved in `FRAMEWORK-PLAN.md`, section 5, not reopened here. **[call]** is a
proposal that can be changed. **[guess]** is read in the Hytale 0.8.3 source or its asset files and never seen in game.

## Goal

A player closes a room on the Moon, places one machine, and can take the suit off. If there is a hole, they are told, and
shown where.

It fails if a closed room does not hold air for a reason the player cannot see, if an open one does, if a restart kills
someone who logged out inside, or if large rooms slow the server down.

## First version and later

| First version | Later, each with its own design |
|---|---|
| One basic machine that needs no power | Bigger machines with power (TechnicalCore) |
| Closed rooms in a place's world | Rooms aboard ships and stations |
| Air, pressure and temperature | Weight inside a station, air that is used up by breathing |
| Suits fill up inside | Beds in a room as a place to respawn |

## What the player sees

1. They craft an **Air Maker** and place it in a room.
2. It searches the room. If the room is closed and small enough, it fills in 10 seconds **[call]**.
3. Its page shows the state, the size of the room and the limit, for example "812 of 4,096 blocks".
4. If the room is not closed, the page says so and has a button **Show where the air goes**.

| State | Text, in all three languages | What the room gives |
|---|---|---|
| Full | "This room holds air." | Air, pressure, a mild temperature |
| Filling | "Filling, 6 seconds left." | Nothing yet |
| Open | "The air gets out. Follow the marks to the hole." | Nothing |
| Too big | "This room is bigger than 4,096 blocks, reaches more than 64 blocks from the machine, or has a hole far away." | Nothing |
| Leaking | "The room is open! Air for 8 more seconds." Also sent to everyone inside | Still everything |
| Switched off | "Switched off. Air for 4 more minutes." With another machine running: "Switched off. Another machine keeps the air." | Everything until the time is over |
| Not loaded | "Part of this room is too far away to check. Come closer." | What it gave before |
| Not needed | "The air is already good here." | Nothing changes |

"Too big" and "open" cannot always be told apart: a search that reaches its limit only knows that it has not found the
end. The text says that instead of guessing.

## What counts as closed

Doors and partial blocks count by their real shape **[owner]**. Hytale gives every block one or more boxes for collision,
already turned the way the block is turned.

- **Each block is cut into pockets.** A pocket is free space inside one block that is connected. A full block has none and
  an empty one has one. A closed door is 0.2 thick in the middle of its block and fills it from side to side, so it has two:
  one in front and one behind. Air in the front pocket does not reach the back one.
- **Air passes between two neighbours** only where the free parts of their touching faces overlap. A lower slab beside an
  upper slab is therefore closed, and two lower slabs are open.
- **An open door** has another shape in Hytale's files, so it opens the room without a rule of its own. The same goes for
  trapdoors, gates and windows.
- **Blocks larger than one block** (doors, large windows) are looked up through the part that belongs to each position.
- The pockets of each shape are worked out once and kept, because there are only a few hundred shapes.

**The shape alone is wrong for some blocks.** Fences, iron bars and leaves collide like a wall, so by shape a room of iron
bars would hold air. A list therefore names the blocks that always let air through: fences and their gates, iron bars,
cages, ladders and leaves **[call]**. Stone walls use the same shapes as fences and do hold air, so the list goes by block
and not by shape. Admins and addons can add blocks to it.

Blocks a player walks through, such as plants and torches, let air through. Water and other fluids do too **[call]**: they
neither close a hole nor fill a room.

## Searching the room

The search starts at the machine's own pockets and spreads evenly in all directions.

It ends when there is nothing left to visit (**closed**), when it passes the size or distance limit (**too big**), when it reaches a
position with nothing above it up to the sky (**open**), or when it reaches land that is not loaded (**not loaded**). It
never loads land by itself.

**Showing the hole.** Each step remembers where it came from. From the last position reached, that gives the shortest way
back to the machine, and this way goes through the hole. The button draws marks along it for the player who pressed, for
10 seconds, and names the position where the way first has no roof. With several holes it shows one; after that is closed,
it shows the next. Under a hole in the roof the way ends below the hole, so the marks go on upwards from there. For "too big" it draws the same way, which leads to a far hole or simply to the far end.

**Distance limit.** Air reaches at most 64 blocks from a machine in each direction. Admins can set 8 to 127. Without it, a
narrow tunnel of 4,096 blocks could end where the machine is no longer loaded, and a hole there would never be noticed.

**Two machines in one room.** Each machine searches for itself, with its own limits, and keeps its own result. At every spot
the best answer counts. So limits do not add up, and switching off, breaking or losing one machine changes nothing while
another one still runs and its limits cover the room. Nobody is warned as long as another machine keeps the air. The price
is that a room with two machines is searched twice.

**Airlocks** need no rule. Two doors with a small space between them work, because only one is open at a time.

## When a block changes

Hytale keeps a counter for each area of 32×32×32 blocks. It rises on every real block change, whoever made it: a player, a
door, an explosion, a command or another mod. So we do not listen to a list of events that could miss one.

- Once a second each room compares the counters of the areas it touches, walls included. If one moved, the room is queued.
  The rooms do this at different moments **[owner]**.
- The counter also rises when only the light changes. That costs a search and does no harm. A room is searched at most once
  a second, and one that is open or too big **and holds no air** at most every 5 seconds **[call]**.
- **A leaking room** is searched up to once a second and goes first in the queue.
- Until the new search is done, the last result stands. If blocks changed during the search, the room is queued again.
- If a closed room opens, its air lasts 10 more seconds **[call]**, with a warning to everyone inside. That is what makes a
  single door usable. If the hole is closed in time, nothing is lost. If not, the room must fill again.
- **When the 10 seconds end,** the counters are compared once more. If a search is queued or running because of a change up to
  that moment, its result decides. Later changes do not extend the wait, so a door that keeps moving cannot hold a leaking
  room full forever.
- If the machine is switched off, or loses its power later, the closed room keeps its air for 5 minutes **[call]**. If the
  machine is broken, 10 seconds, the same as a hole.
- **If a machine unloads,** its last result stands, and the room is searched again when it loads. Time that was already
  running out goes on running. The result is dropped once no player is within the distance limit of the machine.

## How the positions are kept

- **One sorted list of whole numbers per machine.** Each number holds the distance to the machine on three axes (8 bits each,
  which is why 127 is the most) and the number of the pocket (8 bits). The size limit counts these entries, so a block
  that is in the room on both sides of a pane counts twice.
- **Memory:** 4 bytes per entry. That is 16 KiB for 4,096 and **128 KiB for the largest room** of 32,768.
- **While it leaks or is switched off,** the list of the last closed search stays and gives the answers. A new list replaces it
  only when a search ends closed. So one machine never keeps more than one list.
- **A search has its own memory** for the entries, where each came from, and a table to find them: 512 KiB at 32,768 entries.
  One search runs at a time in each world, and only the way to the hole is kept afterwards.
- **Asking about a player's spot searches nothing.** It compares the spot with the box around each room, looks into the sorted
  list (at most 16 steps) and reads the one block at the player's head to know the pocket.
- Pocket numbers can change when that block changes, for example a door the player stands in. So while a room leaks, a
  position that was in the room counts with all its pockets.

## Who may use the machine

| Action | Who |
|---|---|
| Open the page, read it, show the hole | Anyone in reach. They may be the one inside |
| Switch it on or off | The owner, who is the player who placed it, and admins |
| Break it, always | The owner and admins |
| Break it while it gives nobody air | Also anyone who may build there. It drops as an item |
| Place one | Anyone who may build there, up to 10 machines each **[call]** |

"Gives nobody air" means open, too big, not needed, or switched off with its time over. It never means full, filling, leaking,
not loaded, or not searched yet. Otherwise a stranger could put machines into somebody's base that only an admin can remove.

This is stricter than TechnicalCore's machines, where being private is a choice: breaking this one can kill everybody in the
room. Rights are checked again on every click. Whoever is refused is told why. An explosion does not break it either.
Things that cannot be refused, such as an admin's block command, are the ones TechnicalCore already lists.

The walls are not protected by us. That is the job of a protection mod, and the page does not claim otherwise. Members of a
station get rights with the station design.

## What the room changes

- `PlaceAir.at` asks the rooms first, then the place. The pressure is asked the same way. Today `PlaceExposure` reads it
  from the place's sheet in two spots, `of` and `needsGas`, so both move to one question: "what surrounds this spot?".
- A full room gives 101,325 Pa with 21% oxygen, a game rule. With pressure around, the existing code already gives no
  cold and no heat. **Radiation stays**, because a wall of unknown thickness is no proof of safety.
- Suits spend no gas inside and fill up, through the existing `fillsSuits`.
- We still only turn a yes into a no. Inside a room we leave Hytale's own answer alone, so a head under water still
  drowns.
- It is the player's head that counts, including which side of a door it is on.
- **Floating and being stranded do not change.** Somebody hanging in the middle of a room in open space still cannot move,
  so the emergency call and the ways out stay open to them.
- In a world that is not a place of ours, or a place with good air, the machine says "Not needed" and does not search. In a
  place whose air is unknown it works.

## After a restart

The machine saves its owner, whether it is on, its state and the time left. It saves them whenever they change, so nothing
has to be written while an area unloads. The room itself is **not** saved. It is searched again when the machine's area
loads **[owner]**, before the rooms that only changed.

Until that search ends, the player's surroundings must not be deadly by accident. So for the first 10 seconds after joining
or arriving in a place, the air and pressure around a player count as **unknown** **[call]**. Unknown is an answer we
already have: it harms nobody, heals nobody and fills no suit. Joining again and again gains nothing but the same pause.

If the search is not done after 10 seconds, a machine that was full when it was saved still counts as unknown for everyone
within its size limit's reach, for at most 30 seconds. The log then names the room.

## What it costs

To measure again: `gradlew measureRooms -Pstrict` (not part of the build). It runs 1, 10 and 50 rooms at the size limit,
100 and 500 small rooms, and many machines with five to a room, and says how busy the PC was.

Measured on 2026-12-24 with the real search and shape check, in a throwaway program without a server. The blocks came from
a plain list in memory, so reading them from Hytale is **not** included. Machine: Ryzen 7 9800X3D, which is faster than most
servers. "Slowest turn" is the most expensive tick of a search.

| Room | Blocks | Whole search, half of the runs / 95% below | Slowest turn, half of the runs / 95% below |
|---|---|---|---|
| 16×16×16, empty | 4,096 | 0.25 / 0.38 ms | 0.12 / 0.20 ms |
| 16×16×16, 30% partial blocks | 4,096 | 0.55 / 0.80 ms | 0.26 / 0.41 ms |
| 32×32×32, empty | 32,768 | 3.82 / 5.23 ms | 0.88 / 1.13 ms |
| 32×32×32, 30% partial blocks | 32,768 | 6.04 / 8.45 ms | 1.06 / 1.38 ms |

So the largest room must not be searched in one tick. Each world searches at most **2,000 blocks per tick [call]**, shared
by all its rooms in turn. The last tick of a search also sorts the list, which is what makes the largest rooms slower. On a
server three times slower, a tick would cost up to about 1.2 ms with the basic limit and up to about 4 ms once per search of
the largest room. That is a calculation, not a measurement.

- A room of 4,096 blocks takes 3 ticks, one of 32,768 takes 17.
- If 100 of the largest rooms change in the same second, the last one waits about 1,640 ticks. The cost per tick stays the
  same; the hole is noticed later. Rooms with players inside go first.
- When nothing changes, a room costs a few counter reads per second. Rooms whose machine is not loaded cost nothing.

**Size limit:** 4,096 blocks of air for the basic machine. Admins can set 64 to 32,768 **[call]**.

## Without TechnicalCore, and with it

- **Without:** the basic Air Maker is complete by itself. It needs no power and no refills. Its limit is the size, and its
  price is the recipe: **12 iron bars and 8 copper bars** at Hytale's workbench, in the same category as the basic suit. Both
  ores are placed by Hytale's own Zone 1 terrain files and smelt in its furnace, so nobody has to leave the normal world.
- **With:** nothing about the basic machine changes, so installing TechnicalCore never empties an existing base.
  TechnicalCore can add larger machines that need power. They use the service `AirMaker` below and get the same search,
  states and warnings.
- HelixCore is not needed. A race that needs no air simply does not notice the room.

## For other mods

| What | For |
|---|---|
| `rooms().at(spot)` | Is this spot in a room, and does it hold air? |
| `rooms().switchMachine(player, spot, on)` | Switch a machine for a player, with the same checks and refusals as a click |
| Events `RoomFilled`, `RoomOpened`, `RoomEmptied` | Alarms, doors that close by themselves, quests |
| Service `AirMaker` | "Is your machine at this position running, and what is its size limit?" |
| Service `AirTight` | "Does this block hold air: yes, no, or go by its shape?" |

**When another mod's service fails,** the search goes on and the log names the mod. For `AirTight` our list and the shape
decide. For `AirMaker` the machine counts as switched off, so the room keeps its 5 minutes.

The search reads blocks through one small port. A ship keeps its blocks in a grid of its own, so it can later hand in that
grid without a second search.

## Guesses about Hytale

All of them stay in one adapter, except R7, which is an asset file. The rows go into `docs/in-game-checks.md` with the code.

| # | Guess | If it is wrong |
|---|---|---|
| R1 | The area's counter rises on every block change, doors and explosions included. Seen outside a server: placing and turning a block raised it, placing the same block again did not | Also queue rooms from the place, break and use events |
| R2 | An open door's new shape is what the server reads back, also in the second block it swings into | Treat doors by their open or closed state |
| R3 | The collision shape matches what players see, apart from the list of leaky blocks | Add blocks to the list; it needs no code |
| R4 | A block without a shape of its own, such as leaves, counts as full. The source says so plainly (`BlockType`, default `Full`) | Handle a missing shape as empty |
| R5 | "Nothing above" counts a glass roof as a roof. Hytale has two kinds of height map: one knows what collides, the older one only what is opaque and would miss glass. The shortcut is used only with the first kind | Drop the shortcut. The size limit still ends the search, and the page says "too big" instead of "open" |
| R6 | The marks are visible and easy to follow. Hytale's particle call takes a list of players, so only the one who pressed sees them | Use another particle. The position is in the text either way |
| R7 | The machine's block file loads, opens our page and has a recipe | Correct the file the log names |
| R8 | Our data on a block survives unloading and a restart. TechnicalCore saw this on a console server with one block | Save the machines through ControlCore's `saves()` |
| R9 | Breaking and explosions can be refused, as TechnicalCore reads it | The machine drops as an item and the room gets the 10 seconds |
| R10 | 2,000 blocks per tick stay below 1 ms on a real server | Lower the number; it is a setting |

## Tests, before the code

- **Shapes:** full block, both slabs, stairs, closed and open door, trapdoor, window, each in all directions; the second
  block of a door; a leaky block with a full shape; a stone wall with a fence's shape.
- **Search:** closed; one hole in each of the six sides; a hole only a slab wide; exactly at the limit and one above; land
  that is not loaded; a tunnel that is too long in each direction; the way shown passes through the hole; no more than the allowed blocks in one tick.
- **Changes:** a hole is noticed; closed again within 10 seconds loses nothing; a change during a search queues again; an
  area that changes all the time does not search more than once a second; leaking rooms go first, then rooms with players;
  a hole closed after 6 seconds, and one closed in the last second with a full queue, lose nothing; a door that keeps moving
  does not extend the time.
- **Two machines:** one switched off, broken or unloaded while the other covers the room, and while it does not.
- **Failing services:** `AirTight` and `AirMaker` throwing, in the middle of a search too.
- **Restart:** in each state, with the time left; a player who joins before the search is not harmed and not healed.
- **Rights:** owner, admin, stranger, each in every state; the same through the API; rights lost while the page is open; the eleventh machine.
- **Dangers:** all five inside and outside; both sides of a door; suit gas; floating and stranded stay as they were.

As before, every rule is then broken on purpose once, to see that a test notices.

## Build order

1. Shapes and pockets, plain logic.
2. The search with its limit per tick, and the way to the hole.
3. Room states, times, the one question about surroundings, settings.
4. The Hytale adapter, the machine's block, its page and texts in English, Spanish and Brazilian Portuguese.
5. The API, the in-game checks, README and changelog.

Each step is its own commit with a strict build.

## Decisions, all accepted as recommended

1. **Does the basic machine need power or refills?** Recommendation: no. Otherwise rooms would need TechnicalCore.
2. **Size limit.** Recommendation: 4,096 blocks, up to 32,768 by setting.
3. **A hole empties the room after 10 seconds, not at once.** Recommendation: yes. At once, every use of a single door would
   empty the room.
4. **Who may break or switch it.** Recommendation: only the owner and admins, because lives depend on it.
   Changed by the lead: anyone who may build there may break one that gives nobody air.
5. **Leaky blocks as a list.** Recommendation: yes, with fences, bars, cages, ladders and leaves. By shape alone a cage
   would hold air.
6. **Ten seconds of unknown air after joining or arriving.** Recommendation: yes. It also protects against a slow start.
7. **Beds in a room as a place to respawn.** Recommendation: later, with space stations. Until then beds on the Moon stay as
   they are.
