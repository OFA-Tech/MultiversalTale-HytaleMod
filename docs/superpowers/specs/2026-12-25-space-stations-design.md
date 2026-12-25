# Space stations

Date: 2026-12-25. Status: **approved by the owner on 2026-12-25** with every recommendation under "Decisions for the owner". Built, not yet tested in game. It builds on
[places and the Moon](2026-12-24-places-and-moon-design.md), [open space](2026-12-24-open-space-design.md) and
[rooms that hold air](2026-12-24-rooms-that-hold-air-design.md).

Marks: **[owner]** is a rule already approved in `FRAMEWORK-PLAN.md`, section 5. **[call]** is a proposal that can be
changed. **[read]** was read in the Hytale 0.8.3 source or in our code and never seen in game. **[in game]** can only be
settled on a running server.

## Goal

A player pays for a station, goes there with friends, builds on it, closes a room and takes the suit off. Nobody else can
take it apart.

It fails if the price is taken and there is no station, if a stranger can build or open chests there, if removing a
station loses stored items, or if a hop on the deck kills somebody.

## The smallest station worth building

| Part | First version |
|---|---|
| Where | A fixed spot in open space, outside the Moon's pull |
| What you get | A 7×7 deck **[call]** and the land around it, protected |
| Who | One owner and members. One station per player **[call]**, admins change it |
| How you get there | From the Stations page or `/station go`, arriving on the deck |
| Air | The Air Maker and closed rooms, as they are today |
| Falling off | Drifting, as it is today **[owner]** |
| Managing | Create, rename, invite, remove a member, hand over, close |

A station is **not** a new place and not a new world. It is a record and a piece of land inside
`multiversaltale:open_space`. Temperature, pressure, sunlight and dangers come from that place's sheet.

### Making one

1. The page shows the price and asks for a name (1 to 32 letters, as a ControlCore claim allows).
2. Checked first: the right to travel there, the limit, not in a fight, claims working, the save readable, and that the
   player carries the whole price.
3. The open space world is opened.
4. The next free spot of the grid is taken (see Spots), never used twice.
5. The record is saved, the land claimed, the deck placed, the price taken. **If any step fails, the earlier ones are undone
   and nothing is taken [owner].**

A crash in the middle can leave a station marked unfinished. At the next start it is removed, claim included. Hytale saves
inventories on its own schedule, so a crash can also give back a price that was already taken, or lose it. The log names
the player and the station so an admin can put it right.

### Protection

Each station is a ControlCore **server claim** of 3×3 chunks (96×96 blocks, all heights) **[call]**, with the owner and
members trusted to build. So building, breaking, chests, explosions and fire follow rules that already exist. A server
claim does not use up a player's own claim limit.

The station record is the truth. At start and after every change the claim's trusted list is made to match it. An admin who
edits that claim by hand is overwritten at the next change, and the page says so.

When ControlCore refuses the claim or a trust (its trusted players per claim may be below 9), building, inviting and
handing over fail, say the claim was refused, and leave nothing changed or taken (lead, 2026-12-25). Removing, leaving,
renaming and closing stay, say that the land has not followed, and the claim is tried again every 30 seconds. Travel to a
station from inside open space stays refused: the player is told to fly there.

### Closing a station

The station leaves the lists and no longer counts against the limit. **No block and no item is touched [owner]**. The land
stays claimed until an admin releases it, and the former owner and members go from **building** to **using** trust
(`Trust.USE`) **[call]**. The spot is not used again.

With that trust they can still open doors, chests and benches, so they can empty the station, but they cannot place, break
or damage a block, use a bucket or hoe, or pick a ripe crop **[read]**. So closing and buying again gives old storage, never
a second station to build on: "one each" means one that can be built on. They can still put things into the old chests.

Claims do not guard items lying on the ground **[read]**, on any claim: whoever stands there can pick them up.

This avoids two bad endings: items deleted, or items left in the open for anyone. No search through the station for full
chests is needed.

### Spots

The grid has two sides **[call]**: every 256 blocks in x (from 1,024 up) and z, filled outward from the start, so 1,000
stations stay within about 8,000 blocks. A closed station's spot is used up for good, because its blocks are still there.
Spots cannot run out in practice. What grows with every station ever made is the saved world on disk and ControlCore's list
of server claims; an admin who releases a claim frees the list, not the spot. How far from zero a station can be before
movement jitters is **[in game]**.

### Weight

Today a player who is not standing on something floats **[read]**, so a jump on the deck carries them off. That is right
outside and hard to live with inside.

First version: **inside a room that holds air there is weight**, meaning we do not float the player. Outside, everything is
as today, the open deck included. The pull inside is Hytale's ordinary one.

## What it reuses

| Need | Already there |
|---|---|
| The world, travel, the way back, death | Places and travel. Dying on a station respawns at the return point, as anywhere in space |
| Air, pressure, temperature indoors | Rooms and the Air Maker |
| Drifting, thrusters, rescue, give up, calls | Open space. The deck is "the last thing you stood on" |
| Who may build | ControlCore claims |
| Saving | A store like the return points, with a kept copy when the file is damaged |
| Calls to the group | `GroupSource`. Station members are **not** a group; that can come later |

New: the station record and service, one page and command, one port that places the deck and counts and takes items, and
one that keeps the claim in step.

## When something is wrong

| Problem | Result |
|---|---|
| The station file cannot be read | No station can be made or changed, admins see why, claims go on protecting |
| Claims are off or unreadable | No station can be made. Existing ones work as far as ControlCore protects them |
| One station's record is damaged | That one is unavailable, the others work, the file is kept |
| Open space is removed or failed to load | Players are sent back, records and blocks stay |
| The deck was broken away | Arrival looks for a safe spot near the station; with none, the trip is refused and says why |

## For other mods

`stations().list()`, `at(spot)`, `of(player)`; events `StationCreated`, `StationTransferred`, `StationClosed`. Making a
station for another mod comes when a mod needs it.

## Checked against Hytale

- The `Void` generator that open space uses is made for cubic chunks **[read]**. Whether our saved world really gets them
  depends on the chunk loader **[read]**, so build height and negative heights are **[in game]**.
- A player counts as held, and so does not float, when on ground, flying, climbing, seated, asleep, mounted or in fluid
  (our `HytaleFloating`) **[read]**.
- The deck can be placed block by block from the world's thread. Hytale also has a prefab paste **[read]**, for a nicer
  starter later.
- Items can be removed from a slot with "all or nothing" **[read]**. A price of several items in several slots must be
  checked and taken in one world turn. I have not found one call that does it all.

## Only the game can show [in game]

1. Can a player stand, walk, place and break on a deck in the empty world, and what does a jump do?
2. Do blocks that need support stay, and does anything fall?
3. Does the room search say "open" for a hole, or only "too big"? The sky shortcut may not work without ground columns.
4. Is the change between weight indoors and floating at a door smooth, or does it jolt?
5. Does a trip land on the deck when its area was not loaded?
6. Is a station 1,000 blocks out still in shade and light as expected?
7. Does the server claim show on ControlCore's map and stop explosions there?

## Tests, before the code

Price: missing one item, failure at each step, crash leftovers. Limit, including handing over to somebody already at it.
Rights: owner, member, stranger, admin, for every action, through the API too. Closing: claim and blocks stay, spot not
reused. Claim kept in step after each change. Weight: inside a full room, leaking, open, outside, at the door. Damaged
file, one damaged record, claims off.

## Later, not in this design

Beds in a room as a respawn point; modules to buy and prefab starters; a bigger claim; rent or upkeep; docking and ships;
stations that move with an orbit; stations above other planets; a station's own name on the star map; weight from a machine;
air used up by breathing; a station as a call group.

## Decisions for the owner

All six are approved as recommended (2026-12-25).

1. **May players travel to their station before ships exist?** Today only admins reach open space. Recommendation: yes, for
   whoever has the travel permission for open space, which admins still grant.
2. **The price.** Recommendation: 40 iron bars and 20 copper bars **[call]**, changeable in settings.
3. **One station each.** Recommendation: yes, with up to 8 members **[call]**.
4. **Weight only inside rooms with air.** Recommendation: yes. Weight on the open deck would need a block check under every
   floating player each tick.
5. **Closing keeps the claim, to use but not to build.** Recommendation: yes. Freeing the land would give the chests to
   whoever comes first; keeping building rights would let one player own any number of stations.
6. **No refund on closing.** Recommendation: none, since the deck and claim remain.
