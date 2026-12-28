# Space stations

A station is a small platform of your own in open space. Not tested in game yet.

- It costs 40 iron bars and 20 copper bars. Admins can change the price in [Settings](Settings).
- You can own one station unless an admin raises that, with up to 8 members besides you.
- Travel needs the right to travel to open space, both for the owner and for members.
- The land around it is claimed for the members. ControlCore's **Trusted players per claim** setting also covers this claim, and a station needs up to 9 (the owner and 8 members). If it is set too low, building, inviting or handing over is refused and nothing is changed or taken. If removing a member, leaving, renaming or closing cannot reach the claim, the change still counts, you are told that the land has not followed yet, and it is tried again every 30 seconds.
- **Travel there** brings you to your station from elsewhere. If you are already in open space, fly there.
- Stations are never placed inside a planet's or moon's surroundings. There is room for thousands; when it runs out, buying one is refused and nothing is taken.
- Existing stations float until you place and switch on a Gravity Generator. Air alone gives no weight.
- Closing a station deletes nothing and keeps its land protected. Nothing is paid back.

Open the **Space stations** button on the MultiversalTale page, or use the [commands](Commands-And-Permissions).

## Gravity Generator

Craft one at the Workbench with 12 iron bars and 8 copper bars. Place it within the station's 3×3 chunks, between 32
blocks below and 32 blocks above the original deck surface (Y=121, upper edge excluded). It starts off. Use its page to
check its status; only the station owner and trusted members can switch it.

A running generator gives normal weight in closed rooms within those bounds, even without air. Open decks always float.
The room search can take a moment; it cannot grant weight in a room that is too large or has unloaded land. Opening an
outside door removes weight once the room has been checked again. Standing players stay on the floor until they jump or
step off. Two generators give backup. With TechnicalCore installed, each running generator needs its own 100 W and the
**Station gravity power** link. During a crossing, generation stops until the station opens again and has power.

With TechnicalCore installed and world time dilation below about 0.66, weight may flicker: TechnicalCore delivers power
once per second of game time, and each delivery lasts 1.5 real seconds, so a slow world can leave a gap between
deliveries. Set time dilation at about 0.66 or higher, or keep it at the default.

## What a station follows

A station goes round with a body, or stays still by the Sun. **Follows** offers the 5 bodies nearest the station, and **Nothing**. Before the change you are told the sunlight there, whether it is cold or hot, and the next time a body would cross it; press again to do it. No block moves: only the place the station counts as being. Following something far away puts it beside that body. No station can follow a star: the Sun and other stars are not offered. You cannot change it while a body covers the station, or in the 24 hours before an announced crossing.

## Planets and moons that cross a station

A station that stays still can be crossed by a planet or a moon. It is warned a day, an hour, 10 minutes and 1 minute ahead, in chat, on joining and on the station page. While it is covered nobody can travel there, whoever is on it is moved beside the body; when the body that closes it is a micro-planet, they are moved beside the planet or moon nearest the station instead of the Moon. Loose items are kept until after it opens again. Nothing is lost, and it opens by itself. A crossing that could not be known a day ahead, after the time was set forward for example, does not close it: you are only told that the body passed. An admin can turn this off with the setting `station-hits`.

A station that goes with a body is never crossed.

## Micro-planets shrinking

A super big station can be made into a micro-planet that orbits the Sun in a free lane. If its known air stays below half the "Space station: air for a micro-planet" setting for 72 real hours, it is warned in chat and then becomes an ordinary station again at its current spot. Unknown air (unloaded land or an unknown Air Maker) neither adds nor resets the count, and known air at or above half resets it to zero; server-off time does not count. The warning shows the hours left. Because only checked time counts, this can take weeks for a station nobody visits. Players cannot make a micro-planet yet; not tested in game yet.
