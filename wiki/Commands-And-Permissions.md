# Commands and permissions

Use the [screens](Screens) first. The commands do the same.

## Commands

Anybody may type these. What needs a right is listed under Permissions.

| Command | What it does |
|---|---|
| `/places` | Opens the Places page |
| `/places go <place>` | Travels to a place |
| `/places back` | Goes back to where you left from |
| `/places info <place>` | Says what is known about a place |
| `/places sky` | Says what the sky does where you are |
| `/places sky start <event>` | Starts a sky event |
| `/places sky start --event=<id>` | The same |
| `/places sky stop` | Stops the sky event |
| `/places reload` | Reads the place, sky and zone files again |
| `/space` | Opens the Space page |
| `/space call` | Calls your group, or whoever is near |
| `/space call group` | Calls your group |
| `/space call near` | Calls whoever is near |
| `/space call auto on` | Passing out calls your group |
| `/space call auto off` | Passing out calls nobody |
| `/space help <player>` | Gives air to a floating player |
| `/space help <player> pull` | Pulls a floating player who called or passed out |
| `/space help stop` | Lets go |
| `/space return` | Goes back after surviving long enough |
| `/space giveup` | Asks to die when you cannot move |
| `/space giveup confirm` | Confirms it |
| `/station` | Lists your stations and the price |
| `/station create <name>` | Buys and builds your station |
| `/station go` | Travels to your station |
| `/station go <name>` | Travels to a station you belong to |
| `/station rename <name>` | Renames your station |
| `/station invite <player>` | Adds a member |
| `/station remove <player>` | Removes a member |
| `/station leave <name>` | Leaves a station |
| `/station handover <player>` | Asks before making a member the owner |
| `/station handover <player> confirm` | Makes them the owner |
| `/station close` | Asks before closing your station |
| `/station close confirm` | Closes it. The blocks and the claim stay |
| `/launchbase` | Says how to use it |
| `/launchbase place` | Puts a launch base in front of you |
| `/launchbase remove` | Asks before removing the base beside you |
| `/launchbase remove confirm` | Removes it |
| `/station follow` | Lists what your station can follow |
| `/station follow <body>` | Says what following it brings. `none` keeps the station still |
| `/station follow <body> confirm` | Makes your station follow it |
| `/ghost` | Says how to come back to life |
| `/ghost return` | A ghost comes back to life |
| `/realm` | Lists the realms of this world |
| `/realm enter <layer or own-land realm>` | Enters a hidden layer in your world or travels to a realm with its own land. The sheet must allow player entry; admins always can |
| `/realm leave` | Leaves the hidden layer or returns home from own land |
| `/realm watch <layer>` | Watches a hidden layer from outside, where its sheet names you; admins (`ofatech.multiversaltale.admin`) can watch any layer |
| `/realm unwatch` | Stops watching |

A hidden layer shares its world's ground and blocks. People in different layers do not see each other (in the world, on the map or in the player list), read each other's chat, hear each other or hit each other, unless the realm's sheet says so. In a layer you cannot use, break, place or pick up blocks or dropped items by key, unless its sheet allows it; a dropped item you walk over is still picked up, and creatures, items, sounds and weather are shared. You are told on entering that the layer can be watched from outside. A teleport request between two different layers is refused when it is accepted. You leave on death (unless the sheet says otherwise) or on going to another world.

An own-land realm has its own world and cannot be watched. `/realm enter` and **Enter realm** on the Places page do
not require travel permission; they still ask before travelling to a realm whose dangers you are unprotected from.
`/places go` takes ordinary travel permission. From own land, **Leave realm** or `/realm leave` takes you back to the
first return point. Death can send you back after respawn or after your ghost ends. On an airless world, an
[owned bed in a sealed room](Rooms-With-Air#respawning-at-a-bed) can let you stay.

A watcher stands in the realm's world and sees who is inside. Those inside never see them. While watching you cannot touch blocks, hit anything, chat in public, talk by voice or travel, and `/realm` is the only command left (ControlCore does not hold an admin's commands). It ends with `/realm unwatch`, on going to another world or leaving the server, and when you lose the right.

Realms keep apart voice heard by distance. A mod that sends a voice to listeners it names, such as a radio, is still heard across realms. Private messages cross realms on purpose, as help calls do.

## Permissions

| Permission | Lets a player |
|---|---|
| `ofatech.multiversaltale.travel` | Travel to every place |
| `ofatech.multiversaltale.travel.<mod>.<name>` | Travel to one place, for example `ofatech.multiversaltale.travel.multiversaltale.mars` |
| `ofatech.multiversaltale.sky.run` | Start and stop sky events |
| `ofatech.multiversaltale.reload` | Read the files again and see what is wrong in them |
| `ofatech.multiversaltale.launchbase` | Place and remove launch bases |
| `ofatech.multiversaltale.admin` | Switch and break other players' Air Makers |

Nobody has these by default.
