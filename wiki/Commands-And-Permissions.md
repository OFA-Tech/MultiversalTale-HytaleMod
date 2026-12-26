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
| `/realm enter <realm>` | Enters a realm; no realm can be entered yet |
| `/realm leave` | Back to the normal world |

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
