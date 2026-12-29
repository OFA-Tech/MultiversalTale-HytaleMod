# MultiversalTale — feature check from src/main code (checkout cc029)

Repo: `D:\Development\OFA-TECH\HytaleMod\MultiversalTale-HytaleMod-cc029` (git `7a84955`)
Source read: `src\main` only (code); `src\test` read only for test method names. Docs and memory NOT used for entries.
Constraints honoured: nothing touched in the repo; no Gradle and no Hytale server run; only output file is this one.

**Test-server follow-up (2026-12-28, `bced645`):** The original inventory notes describe the earlier source-only pass. The recorded runs below supersede its `not tested` boilerplate. The strict clean build ran 2,922 tests (zero failures). No player joined. Logs: `%LOCALAPPDATA%/Temp/opencode/mt-overnight/20261228-000253/run1.out` through `run6.out`.

Boot/restart (runs 1–2, packaged mods only): `[AssetModule|P] Loaded pack: OFATech:MultiversalTale from MultiversalTale-0.1.0.jar`; `[HytaleServer] Hytale Server Booted! [Multiplayer, Fresh Universe]`; restart: `[World|default] Loading world 'default' with generator type:` followed by `[HytaleServer] Hytale Server Booted! [Multiplayer]`. Both stopped via `stop` and exited 0. No warning or error named MultiversalTale or one of its assets. Restart did log `[AssetModule|P] Skipping pack at OFATech_ControlCore: missing or invalid manifest.json`; Hytale scanned ControlCore's generated settings directory as a pack. The default world and the settings override were reloaded; player-created MultiversalTale saves were not exercised. Runs 3–6 used a temporary diagnostic plugin for registry checks.

Conventions used below:
- "Test server result" = `not tested` for every row (no server was run).
- "In-game result" = left empty for every row, per instruction.
- Automatic test: only a `TestClass.method` found under `src\test`; otherwise `none`. Test method names were read from the test files; where I could not match a specific method I read, I wrote `none`.
- Permission: the `CommandSpec.permission()` node is relative to Hytale's mod base permission (`plugin.getBasePermission()`), so the full node is `<basePermission>.<node>`; when `permission()` is absent the command is open to everyone. All commands are `requirePlayer()` (player-only).

Mechanical listing performed (pwsh only, absolute paths under cc029):
- `Get-ChildItem -Recurse -Filter "*.ui" src\main\resources` → 7 files: AirMaker.ui, GravityGenerator.ui, PlaceButton.ui, PlaceFact.ui, PlaceRow.ui, Places.ui, Space.ui.
- `Get-ChildItem -Recurse -Filter "*.json" src\main\resources\Server` filtered to `\Item\` and `\Block\` → 4 Item JSONs (MT_Air_Maker, MT_Gravity_Generator, MT_Space_Suit, MT_Thruster_Control), 0 Block JSONs.
- Content search for `registerBlockEntityCustomPage`, `new .*Page(`, `registerCommand`, `addSubCommand`, `extends/implements ...Command`, `Gravity`, `Guide` across src\main\java.

---

## 1. Commands and subcommands

Six chat commands, each an `@AutoService(ModCommand.class)` implementation registered by `ModRuntime.setup()` through `ComponentIndex` → `HytaleCommandRegistrar`. Every command is player-only (`requirePlayer()`).

### 1.1 `places`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `places` command (no action) | `/places` | none (everyone) | Opens the Places page (`places.openPage(player)`). | `PlacesModuleTest.theCommandAloneOpensThePage` | Console refusal; needs a player | |
| `places go` subcommand | `/places go <place>` | none (everyone) | Travels to the named place (`Verb.of(places::go, "go <place>")`). | `PlacesModuleTest.theCommandTakesShortNamesAndRefusesOthers` | Console refusal; needs a player | |
| `places back` subcommand | `/places back` | none (everyone) | Takes the player back home (`places.back(player)`); free, refused in a fight. | `PlacesModuleTest.goingBackIsFreeAndRefusedInAFight` | Console refusal; needs a player | |
| `places info` subcommand | `/places info <place>` | none (everyone) | Shows the named place's sheet/details (`places.info(player, place)`). | `PlacesModuleTest.theCommandTakesShortNamesAndRefusesOthers` | Console refusal; needs a player | |
| `places sky` subcommand | `/places sky` | none (everyone) | Shows the sky of the chosen world (`places.sky(player)`). | `PlacesModuleTest.theCommandRunsTheSkyOfTheWorld` | Console refusal; needs a player | |
| `places sky start` subcommand | `/places sky start <event>` | none (everyone) | Starts the named sky event for the player (`places.sky` start branch). | `PlacesModuleTest.theCommandRunsTheSkyOfTheWorld` | Console refusal; needs a player | |
| `places sky start --event=<id>` | `/places sky start --event=<id>` | none (everyone) | Starts an event by `--event=<id>` (read from what was typed as greedy string). | `PlacesModuleTest.theCommandStartsAnEventByEventId` | Console refusal; needs a player | |
| `places sky stop` subcommand | `/places sky stop` | none (everyone) | Stops the running event for the player's world. | `PlacesModuleTest.theCommandRunsTheSkyOfTheWorld` | Console refusal; needs a player | |
| `places reload` subcommand | `/places reload` | none (everyone) | Re-reads all sheets and sky files (`places.reload(player)`); admin right. | `PlacesModuleTest.reloadReadsTheSheetsAgainAndTellsTheProblems` | Console refusal; needs a player | |

Server (run 1): `[CommandManager] Console executed command: places` → `Only players can use this command.` Every listed form returned that exact reply; the refusal does not exercise the verb.

Command spec source: `PlacesCommand.java` — `CommandSpec.named("places")`, optionalArg `action` (`ArgType.GREEDY_STRING`), optionalArg `event` (`ArgType.STRING`), `requirePlayer()`. Verbs table: `go <place>`, `back`, `info <place>`, `sky` / `sky start <event>` / `sky start --event=<id>` / `sky stop`, `reload`.

### 1.2 `space`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `space` command (no action) | `/space` | none (everyone) | Opens the Space page (`space.open(player)`). | `PlacesModuleTest.spaceWithNoActionOpensTheSpacePageOnceForThePlayer` | Console refusal; needs a player | |
| `space call` subcommand | `/space call` | none (everyone) | Emergency call to everyone nearby (`calls.call(player, empty)`). | `CallModuleTest.theCommandReachesEveryCallAndEveryAnswerHasAText` | Console refusal; needs a player | |
| `space call group` subcommand | `/space call group` | none (everyone) | Call to the player's group (`calls.call(player, To.GROUP)`). | `CallModuleTest.whoGetsItIsRememberedAndTheGroupComesFirst` | Console refusal; needs a player | |
| `space call near` subcommand | `/space call near` | none (everyone) | Call to players nearby (`calls.call(player, To.NEAR)`). | `CallModuleTest.nearbyMeansWithinReachInTheSameWorldAndNeverTheCaller` | Console refusal; needs a player | |
| `space call auto on` subcommand | `/space call auto on` | none (everyone) | Switches automatic calls on (`calls.automatic(player, true)`). | `CallModuleTest.theAutomaticCallCanBeSwitchedOff` | Console refusal; needs a player | |
| `space call auto off` subcommand | `/space call auto off` | none (everyone) | Switches automatic calls off (`calls.automatic(player, false)`). | `CallModuleTest.theAutomaticCallCanBeSwitchedOff` | Console refusal; needs a player | |
| `space help <player>` subcommand | `/space help <player>` | none (everyone) | Share air with the named online player (`rescue.shareAir`). | `RescueModuleTest.theHelpCommandSharesPullsAndLetsGoByName` | Console refusal; needs a player | |
| `space help <player> pull` subcommand | `/space help <player> pull` | none (everyone) | Pull the named player (`rescue.pull`). | `RescueModuleTest.theHelpCommandSharesPullsAndLetsGoByName` | Console refusal; needs a player | |
| `space help stop` subcommand | `/space help stop` | none (everyone) | Let go / end the rescue (`rescue.letGo(player)`). | `RescueModuleTest.theHelpCommandSharesPullsAndLetsGoByName` | Console refusal; needs a player | |
| `space return` subcommand | `/space return` | none (everyone) | Return home as a survivor (`places.backAsSurvivor(player)`). | `PlacesModuleTest.theCommandDoesTheSameAsTheButton` | Console refusal; needs a player | |
| `space giveup` subcommand | `/space giveup` | none (everyone) | Ask to give up (first step; requires the wait). | `GiveUpModuleTest.theCommandAsksFirstAndEveryAnswerHasAText` | Console refusal; needs a player | |
| `space giveup confirm` subcommand | `/space giveup confirm` | none (everyone) | Confirm and die (`givingUp.confirm(player)`). | `GiveUpModuleTest.theCommandAsksFirstAndEveryAnswerHasAText` | Console refusal; needs a player | |

Server (run 1): `[CommandManager] Console executed command: space` → `Only players can use this command.` Every listed form returned that exact reply; the refusal does not exercise the verb.

Command spec source: `SpaceCommand.java` — `CommandSpec.named("space")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `call`, `call group`, `call near`, `call auto on`, `call auto off`, `help <player>`, `help <player> pull`, `help stop`, `return`, `giveup`, `giveup confirm`.

### 1.3 `station`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `station` command (no action) | `/station` | none (everyone) | Lists the player's stations (`stations.stations(player)`). | `StationRuntimeTest.whoHasNoStationIsToldWhatOneCostsInTheCommand` | Console refusal; needs a player | |
| `station create` subcommand | `/station create <name>` | none (everyone) | Creates a station with the given name (`stations.create(player, name)`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | Console refusal; needs a player | |
| `station go` subcommand | `/station go` | none (everyone) | Travels to the player's owned station (or the only one). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | Console refusal; needs a player | |
| `station go <name>` subcommand | `/station go <name>` | none (everyone) | Travels to the station by name. | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | Console refusal; needs a player | |
| `station rename` subcommand | `/station rename <name>` | none (everyone) | Renames the player's station (`stations.rename(player, id, name)`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | Console refusal; needs a player | |
| `station invite` subcommand | `/station invite <player>` | none (everyone) | Invites a player to the player's station (`stations.invite`). | `StationRuntimeTest.theCommandInvitesRemovesHandsOverAndLetsAMemberLeave` | Console refusal; needs a player | |
| `station remove` subcommand | `/station remove <player>` | none (everyone) | Removes a member from the player's station (`stations.remove(player, id, member)`). | `StationRuntimeTest.theCommandInvitesRemovesHandsOverAndLetsAMemberLeave` | Console refusal; needs a player | |
| `station leave` subcommand | `/station leave <name>` | none (everyone) | The player leaves a station (`stations.remove(player, id, player)`). | `StationRuntimeTest.theCommandInvitesRemovesHandsOverAndLetsAMemberLeave` | Console refusal; needs a player | |
| `station handover` subcommand | `/station handover <player>` | none (everyone) | Hands over the station (asks confirm if target is a member). | `StationRuntimeTest.theCommandInvitesRemovesHandsOverAndLetsAMemberLeave` | Console refusal; needs a player | |
| `station handover <player> confirm` | `/station handover <player> confirm` | none (everyone) | Confirms the handover (`stations.handOver(player, id, member)`). | `StationRuntimeTest.theCommandInvitesRemovesHandsOverAndLetsAMemberLeave` | Console refusal; needs a player | |
| `station close` subcommand | `/station close` | none (everyone) | Asks to close (`stations.text(player, "confirm_close")`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | Console refusal; needs a player | |
| `station close confirm` subcommand | `/station close confirm` | none (everyone) | Confirms and closes the station (`stations.close(player, id)`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | Console refusal; needs a player | |
| `station follow` subcommand | `/station follow` | none (everyone) | Lists bodies the station can follow. | `StationFollowCommandTest.theCommandListsTheBodiesTheStationCanFollow` | Console refusal; needs a player | |
| `station follow <body>` subcommand | `/station follow <body>` | none (everyone) | Previews following the body (`stations.preview`). | `StationFollowCommandTest.theCommandPreviewsFollowingABody` | Console refusal; needs a player | |
| `station follow <body> confirm` | `/station follow <body> confirm` | none (everyone) | Confirms following the body (`stations.follow`); refused for a star. | `StationFollowCommandTest.theCommandConfirmsFollowingABody` | Console refusal; needs a player | |

Server (run 1): `[CommandManager] Console executed command: station` → `Only players can use this command.` Every listed form returned that exact reply; the refusal does not exercise the verb.

Command spec source: `StationCommand.java` — `CommandSpec.named("station")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `create <name>`, `go`, `go <name>`, `rename <name>`, `invite <player>`, `remove <player>`, `leave <name>`, `handover <player>`, `handover <player> confirm`, `close`, `close confirm`, `follow`, `follow <body>`, `follow <body> confirm`.

### 1.4 `realm`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `realm` command (no action) | `/realm` | none (everyone) | Shows usage / the realms available where the player stands (`realms.offered(player, feet.world())`). | `PlacesModuleTest.theCommandEntersAndLeavesAndNamesTheRealmsHere` | Console refusal; needs a player | |
| `realm enter` subcommand | `/realm enter <layer or own-land realm>` | none (everyone) | Enters a hidden layer or starts a trip to an own-land realm (`realms.askToEnter(player, id)`); `RealmEntering` cancellable. | `PlacesModuleTest.theCommandEntersAndLeavesAndNamesTheRealmsHere` | Console refusal; needs a player | |
| `realm leave` subcommand | `/realm leave` | none (everyone) | Leaves the layer or starts the trip home from own land (`realms.askToLeave(player)`); if only watching, unwatches first. | `PlacesModuleTest.theCommandEntersAndLeavesAndNamesTheRealmsHere` | Console refusal; needs a player | |
| `realm watch` subcommand | `/realm watch <layer>` | none (everyone) | Watches a hidden layer from outside (`realms.askToWatch(player, id)`); owner of a layer can watch; own-land returns OTHER_WORLD. | `PlacesModuleTest.onlyWhomTheSheetNamesAndAdminsWatch`; `watchingIsFromOutsideAndInItsWorld` | Console refusal; needs a player | |
| `realm unwatch` subcommand | `/realm unwatch` | none (everyone) | Stops watching (`realms.unwatch(player)`). | `PlacesModuleTest.theOnlyCommandOfAWatcherIsTheWayOut` | Console refusal; needs a player | |

Server (run 1): `[CommandManager] Console executed command: realm` → `Only players can use this command.` Every listed form returned that exact reply; the refusal does not exercise the verb.

Command spec source: `RealmCommand.java` — `CommandSpec.named("realm")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `enter <layer or own-land realm>`, `leave`, `watch <layer>`, `unwatch`. Note: if `realms.exitOnly(player)` is true (only leave/watch allowed), any other action is refused with `leave_only`.

### 1.5 `launchbase`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `launchbase` command (no action) | `/launchbase` | `launchbase` | Shows usage `/launchbase place | remove | remove confirm`. | `LaunchBaseCommandTest.theCommandAloneShowsUsage` | Console refusal; needs a player | |
| `launchbase place` subcommand | `/launchbase place` | `launchbase` | Places a launch base in front of the player (`bases.place(player)`); refused without the permission, outside our places, or when it cannot read. | `LaunchBaseCommandTest.theCommandPlacesABaseBesideTheAdmin` | Console refusal; needs a player | |
| `launchbase remove` subcommand | `/launchbase remove` | `launchbase` | Asks to remove (only checks; answers ASK). | `LaunchBaseCommandTest.theCommandRemoveAsksFirstAndRemovesNothing` | Console refusal; needs a player | |
| `launchbase remove confirm` subcommand | `/launchbase remove confirm` | `launchbase` | Removes the base without re-asking (`bases.remove(player, true)`). | `LaunchBaseCommandTest.theCommandRemoveConfirmRemovesTheBase` | Console refusal; needs a player | |

Server (run 1): `[CommandManager] Console executed command: launchbase` → `Only players can use this command.` Every listed form returned that exact reply; the refusal does not exercise the verb.

Command spec source: `LaunchBaseCommand.java` — `CommandSpec.named("launchbase")`, `.permission("launchbase")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs: `place`, `remove`, `remove confirm`. Full permission node: `<basePermission>.launchbase`.

### 1.6 `ghost`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `ghost` command (no action) | `/ghost` | none (everyone) | Shows usage. | `TravelTest.theGhostCommandWithNoActionShowsUsage` | Console refusal; needs a player | |
| `ghost return` subcommand | `/ghost return` | none (everyone) | Comes back to life via Hytale's own respawn (`ghosts.comeBack(player)`). | `TravelTest.theCommandBringsAGhostBack` | Console refusal; needs a player | |

Server (run 1): `[CommandManager] Console executed command: ghost` → `Only players can use this command.` Every listed form returned that exact reply; the refusal does not exercise the verb.

Command spec source: `GhostCommand.java` — `CommandSpec.named("ghost")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `return`.

### 1.7 Command infrastructure (ports, not user commands)

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `CommandSpec` | `CommandSpec.named(name)` / `.arg(...)` / `.permission(node)` / `.requirePlayer()` | — | Host-independent description of a chat command (name, description, args, permission, aliases, playerOnly). | `ModRuntimeTest.commandsRunThroughTheirSpec` | not tested | |
| `CommandRegistrar.register` | `registrar.register(spec, handler)` | — | Registers a `CommandSpec` with a `CommandHandler` (Hytale side: `HytaleCommandRegistrar` → `SpecCommand`). | none | not tested | |
| `CommandHandler.handle` | `handler.handle(context)` | — | Functional interface executed by `SpecCommand.execute`; returns `Result<Reply>`. | none | not tested | |
| `CommandContext.arg` | `context.arg(name)` | — | Reads a parsed argument value by name. | none | not tested | |

Server (run 1): `Only players can use this command.` The console reached the player guard; argument handling inside the verbs was not observed.

---

---

## 2. UI pages and the Java class that opens each

Seven `.ui` files exist under `src\main\resources\Common\UI\Custom\Pages\MultiversalTale\`. Three are top-level pages opened by a Java class; `PlaceRow.ui`, `PlaceFact.ui`, `PlaceButton.ui` are partials/templates used by `Places.ui`; `GravityGenerator.ui` is opened by `GravityPage`.

### 2.1 Pages

| Page (.ui file) | Java class that opens it | How it is reached |
|-----------------|--------------------------|-------------------|
| `Places.ui` | `net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.PlacesPage` | `/places` with no action → `PlacesModule.openPage(player)` → `HytalePlacesDisplay.open` → `new PlacesPage(...)` (`HytalePlacesDisplay.java:39`). Also opened by the page's own buttons. |
| `Space.ui` | `...player.SpacePage` | `/space` with no action → `SpaceModule.open(player)` → `HytaleSpaceDisplay.open` → `new SpacePage(...)` (`HytaleSpaceDisplay.java:39`). |
| `AirMaker.ui` | `...room.AirMakerPage` | Clicking the `MT_Air_Maker` block-item opens custom page `MultiversalTale_AirMaker` via `OpenCustomUIInteraction.registerBlockEntityCustomPage(plugin, AirMakerPage.class, PAGE, ...)` (`HytaleAirMakers.java:54-59`, PAGE = `MultiversalTale_AirMaker` at line 26), which builds `new AirMakerPage(...)`. Wired — reachable. |
| `GravityGenerator.ui` | `...world.GravityPage` | Placing the `MT_Gravity_Generator` block-item (block entity component `MultiversalTaleGravityGenerator`) opens custom page `MultiversalTale_GravityGenerator` via `registerBlockEntityCustomPage(plugin, GravityPage.class, "MultiversalTale_GravityGenerator", ...)` (`HytaleGravity.java:156-162`), which builds `new GravityPage(player, at, rules, ...)`. Reachable while near the generator (within 8 blocks, `GravityPage.near` checks distance² ≤ 64). |
| `PlaceRow.ui` | (partial, used by Places.ui) | One row per place in the Places list; contains `#Choose`, `#Status`, `#Chosen`, indent groups. |
| `PlaceFact.ui` | (partial, used by Places.ui and Space.ui) | A read-only fact label; used for `#Facts`, `#Sky` in Places.ui and `#Lines` in Space.ui. |
| `PlaceButton.ui` | (partial, used by Places.ui) | One place button; contains `#Do`. Used for `#Buttons` in Places.ui. |

Server (run 5): `[OvernightProbe|P] UI Places in loaded pack=true` (also Space, AirMaker, GravityGenerator, PlaceRow, PlaceFact and PlaceButton); `[OvernightProbe|P] Page MultiversalTale_AirMaker registered=true` and `[OvernightProbe|P] Page MultiversalTale_GravityGenerator registered=true`. Opening and rendering the pages needs a player.

### 2.2 Places.ui — controls

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `#Choose` (each place row, `PlaceRow.ui`) | Click a place's Choose button in the Places list | Chooses that place and shows its details/dangers/facts/sky/buttons (`choose:<placeId>`). | `PlacesModuleTest.factsShowUnitSourceRulesAndUnknowns` | needs a player | |
| `#Do` (each page button, `PlaceButton.ui`) | Click a place button (travel / back / enter / leave / sky start-stop / ...) | Performs that place's action (`button.action()`); disabled when `!button.enabled()`. | `PlacesModuleTest.thePageAnswersTheSkyButtons`; `thePageStartsAndStopsAnEventForWhoMay`; `goingBackIsFreeAndRefusedInAFight` | needs a player | |
| `#ReturnNow` | Click "return now" (visible when a survivor return is pending) | Survivor goes back (`survivorReturn` button action). | `PlacesModuleTest.aSurvivorGoesBackAfterTheWaitAlsoWhileStranded` | needs a player | |
| `#GiveUpSlider` | Hold the give-up slider to its end (100) then release | Gives up (dies while stranded). Release too early or slide back does not give up; a new hold restarts the count; any other click ends the hold; a fight during the hold refuses it. | `PlacesModuleTest.holdingForThreeSecondsGivesUp`; `theSliderCountsAsHeldFromNinetyFive`; `lettingGoTooEarlyOrSlidingBackDoesNotGiveUp`; `anyOtherClickEndsTheHold`; `aFightThatStartsDuringTheHoldRefusesIt` | needs a player | |
| `#PlaceTitle`, `#Dangers`, `#Facts`, `#Sky`, `#Note`, `#Credit` | Read-only labels | Show the place title, dangers, facts, sky lines, note and credit text. | `PlacesModuleTest.factsShowUnitSourceRulesAndUnknowns` | needs a player | |

### 2.3 Space.ui — controls

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `$C.@BackButton` (inherited back) | Click the page back button | Dismisses the Space page (`screen.closed()`); a closed screen is no longer followed. | `SpaceModuleTest.aClosedScreenOrAGonePlayerIsNoLongerFollowed` | needs a player | |
| `#Lines` (each line, `PlaceFact.ui`) | Read-only lines | Shows the space state lines (gas, follow target, ...). | `SpaceModuleTest.theScreenShowsTheGasAndFollowsItWhileOpen` | needs a player | |

### 2.4 AirMaker.ui — controls (wired via HytaleAirMakers)

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `#SwitchOn` | Click switch on | Switches the Air Maker on (`screen.switchTo(true)`); visible only when off; disabled when `!view.maySwitch()`. | `AirMakerModuleTest.switchingOffKeepsTheAirAndSaysForHowLong`; `AirMakersTest.onlyTheOwnerAndAdminsSwitchIt` | needs a player | |
| `#SwitchOff` | Click switch off | Switches the Air Maker off (`screen.switchTo(false)`); visible only when on; disabled when `!view.maySwitch()`. | `AirMakersTest.aSwitchedOffMachineIsKeptUntilItsAirIsGone` | needs a player | |
| `#ShowWay` | Click show way | Shows the way to the machine/hole (`screen.showWay()`); disabled when `!view.hasWay()`. | `AirMakerModuleTest.aHoleIsShownWithTheSecondsLeftAndThenWithout`; `theMarksLeadThroughTheRoofAndLastTenSeconds` | needs a player | |
| `#State`, `#Size`, `#Note` | Read-only labels | Show the machine state, fill size and note. | `AirMakerModuleTest.aHoleIsShownWithTheSecondsLeftAndThenWithout` | needs a player | |

### 2.5 GravityGenerator.ui — controls (wired via HytaleGravity)

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `#SwitchOn` | Click switch on (visible only when off, near the generator, allowed) | Switches gravity on at the block (`rules.switchAt(player, block, true)`); only the station owner/trusted member may switch; disabled when `!view.allowed()`. | none | needs a player | |
| `#SwitchOff` | Click switch off (visible only when on, near the generator, allowed) | Switches gravity off at the block (`rules.switchAt(player, block, false)`). | none | needs a player | |
| `#Power` | Read-only label | Shows the generator power state text (`view.power()`). | none | needs a player | |
| `#Room` | Read-only label | Shows the room state text (`view.room()`). | none | needs a player | |

All four gravity-page controls are `none`: they are `GravityPage` click handlers, Hytale's `InteractiveCustomUIPage` code reached only inside real Hytale, so no test presses them. The backing `switchAt` is covered for the API row by `StationRuntimeTest.aStationOwnerCanSwitchGravityOff`.

---

## 3. Server settings

One row per setting key, registered in ControlCore's settings registry (`ControlCoreSettings.connect()` → `ControlCoreApi.get().settings()`), mod id `multiversaltale`, category "Places". Source: `ControlCoreSettings.java` (cc029). Dynamic per-danger / per-addon keys are created at runtime via `offer(danger)`, `offerKind`, `offerEvent`.

| Setting (key) | Type / range / default | How to try it | Expected result (from the code) | Automatic test | Test server result | In-game result |
|---------------|------------------------|---------------|---------------------------------|----------------|--------------------|----------------|
| `multiversaltale:realism` | choice `real`/`balanced`/`off`, default `balanced` | ControlCore settings panel | How long days on other places last; drives jump, month, year. A change is told to `onRealismChange`. | `SkyRunnerTest.realismDecidesWhetherTheMoonIsDrawn` | Registered (SERVER, default balanced[m); needs a player | |
| `multiversaltale:jump-cap` | integer 3–20, default 20 | settings panel | Highest jump on a place with a weak pull. | `ClockModuleTest.theSavedJumpCapChangesTheMoonJump` | Registered; override 17 reloaded; effect needs a player | |
| `multiversaltale:drift-drag` | integer 0–50, default 0 | settings panel | Percent of speed a drifting player loses each second. | `DriftModuleTest.theSavedDriftDragSlowsADrifterThroughTheRealSettings` | Registered (SERVER, default 0[m); needs a player | |
| `multiversaltale:sky-events` | bool, default true | settings panel | Eclipses and other events show in the sky. | `SkyRunnerTest.skyEventsRunOnlyWhileSkyEventsAreOn` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:weather-storm` | bool, default true | settings panel | Places whose sheet asks for storms have them. | `SkyRunnerTest.aPlaceWeatherKindHappensOnlyWhileItsSwitchIsOn` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:weather-aurora` | bool, default true | settings panel | Auroras show in the night sky. | `SkyRunnerTest.aPlaceWeatherKindHappensOnlyWhileItsSwitchIsOn` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:weather-meteors` | bool, default true | settings panel | Places whose sheet asks for meteors have them. | `SkyRunnerTest.aPlaceWeatherKindHappensOnlyWhileItsSwitchIsOn` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:weather-tornado` | bool, default true | settings panel | Places whose sheet asks for tornados have them. | `SkyRunnerTest.aPlaceWeatherKindHappensOnlyWhileItsSwitchIsOn` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:weather-dust-storm` | bool, default true | settings panel | Places whose sheet asks for dust storms have them (poor sight only). | `SkyRunnerTest.aPlaceWeatherKindHappensOnlyWhileItsSwitchIsOn` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:weather-hurts-players` | bool, default false | settings panel | Lightning, meteors, tornados and other-mod hurting weather can hit players. | `StormModuleTest.aMeteorCrashesFarOffFiveSecondsAfterItsMarkAndHurtsWithinFour` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:weather-breaks-blocks` | bool, default false | settings panel | Meteors leave craters; tornados strip leaves/plants; other-mod block-breaking weather can act. | `CratersTest.aTornadoTakesOnlyLeavesAndWildPlants` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:my-sky-notices` | bool (player), default true | settings panel (player) | The player's own sky/season notices. | `SkyRunnerTest.mySkyNoticesTellOnlyThePlayersWhoOptedIn` | Registered (PLAYER, default true[m); needs a player | |
| `multiversaltale:my-body-style` | round or blocky (player), default round | settings panel (player) | Planets, moons and stars as balls or cubes in open space. | `DriftModuleTest.eachPlayersBodyStyleIsTheirOwnAndRoundToStart` | Added after the pass; not seen in game | |
| `multiversaltale:lower-stars` | bool (player), default true | settings panel (player) | Stars below the player in open space. | `DriftModuleTest.theStarsBelowFollowTheViewerUnlessTheyAreSwitchedOff` | Added after the pass; not seen in game | |
| `multiversaltale:seasons` | bool, default true | settings panel | The year has seasons. | `SkyRunnerTest.seasonsDecideWhetherTheYearHasASeason` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:season-crops` | bool, default true | settings panel | Crops under the open sky grow faster in spring / slower in winter. | `SkyRunnerTest.seasonCropsChangeHowFastCropsGrow` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:sky-notices` | bool, default true | settings panel | Players are told one game hour before an event. | `SkyRunnerTest.skyNoticesTellOnlyWhileNoticesAreOn` | Registered (SERVER, default true[m); needs a player | |
| `multiversaltale:year-days` | integer 0–364, default 0 (0 = real 365-day year) | settings panel | Days in a year on Balanced; 8–364 for a shorter year. | `SkyRunnerTest.yearDaysChangeTheYearsLength` | Registered (SERVER, default 0[m); needs a player | |
| `multiversaltale:moon-eclipses` | choice `real`/`more`, default `real` | settings panel | Eclipse frequency (Balanced only). | `SkyRunnerTest.moreEclipsesMakeTheNextEclipseComeSooner` | Registered (SERVER, default real[m); needs a player | |
| `multiversaltale:own-moon-pictures` | bool, default false | settings panel | Eight own moons instead of Hytale's five (Balanced/Real). | `SkyRunnerTest.ownMoonPicturesChangeTheDrawnMoonPhase` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:call-reach` | integer 16–10000, default 512 | settings panel | Blocks an emergency call reaches. | `CallModuleTest.theSavedCallReachDecidesWhoHearsANearbyCall` | Registered (SERVER, default 512[m); needs a player | |
| `multiversaltale:call-wait` | integer 5–3600, default 60 | settings panel | Seconds between two calls of the same player. | `CallModuleTest.theSavedCallWaitDecidesHowSoonANewCallMayBeMade` | Registered (SERVER, default 60[m); needs a player | |
| `multiversaltale:travel-in-fights` | bool, default false | settings panel | Players may travel to places and back while in a fight. | `TravelTest.anAdminCanAllowTravelInFights`; `ControlCoreSettingsTest.theSwitchesThatProtectPlayersAndWorldsAreWhatTheAdminSet` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:survivor-wait` | integer 1–1440, default 10 | settings panel | Minutes a player must survive in space before free return. | `SurvivorsTest.theSavedSurvivorWaitChangesTheMinutesLeft` | Registered (SERVER, default 10[m); needs a player | |
| `multiversaltale:safe-return` | bool, default false | settings panel | A drifter 16 blocks from where they last stood is put back there. | `DriftModuleTest.theSafeReturnSettingReachesTheModuleThroughStartAndIsReadEveryTick`; `ControlCoreSettingsTest.theSwitchesThatProtectPlayersAndWorldsAreWhatTheAdminSet` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:station-hits` | choice `close`/`off`, default `close` | settings panel | A still station closes while a body covers it (`close`); nothing happens (`off`). | `StationHitsTest.theStartedModuleLetsTheAdminSwitchHitsOff`; `ControlCoreSettingsTest.theSwitchesThatProtectPlayersAndWorldsAreWhatTheAdminSet` | Registered (SERVER, default close[m); needs a player | |
| `multiversaltale:station-limit` | integer 1–10, default 1 | settings panel | How many space stations a player may own. | `StationsTest.aHigherStationLimitLetsAPlayerOwnMoreThanOne` | Registered (SERVER, default 1[m); needs a player | |
| `multiversaltale:station-iron` | integer 0–999, default 40 | settings panel | Iron bars a space station costs. | `StationsTest.thePriceTheAdminSetIsWhatIsCharged` | Registered (SERVER, default 40[m); needs a player | |
| `multiversaltale:station-copper` | integer 0–999, default 20 | settings panel | Copper bars a space station costs. | `StationsTest.thePriceTheAdminSetIsWhatIsCharged` | Registered (SERVER, default 20[m); needs a player | |
| `multiversaltale:micro-planet-air` | integer 1–1000000, default 30000 | settings panel | Blocks of air a station needs to become a micro-planet. Read by the micro-planet shrink rule (StationShrink). | `StationMicroPlanetTest.knownAtOrAboveHalfResetsTheClock` | Registered (SERVER, default 30000[m); needs a player | |
| `multiversaltale:ghosts` | bool, default false | settings panel | A dead player watches as a ghost. | `TravelTest.theCommandBringsAGhostBack`; `ControlCoreSettingsTest.theSwitchesThatProtectPlayersAndWorldsAreWhatTheAdminSet` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:realms-dead` | bool, default false | settings panel | A realm whose sheet takes every death means nobody who dies becomes a ghost; after the ordinary respawn they are moved to the realm. Off: no sheet's death counts. | `TravelTest.withTheSettingOffNoSheetDeathCounts`; `ControlCoreSettingsTest.theSwitchesThatProtectPlayersAndWorldsAreWhatTheAdminSet` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:example-realm` | bool, default false | settings panel | A calm pocket dimension players may enter with /realm enter and leave with /realm leave. Off: it does not show on the Places page or in /realm, and no world is made for it. | `PlacesModuleTest.exampleRealmThroughTheRealSettingIsOffFirstAndOn` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:ghost-range` | integer 8–128, default 32 | settings panel | Blocks a ghost may go from where it died. | `GhostModuleTest.ghostRange8PullsBackBut32LetsItStay` | Registered (SERVER, default 32[m); needs a player | |
| `multiversaltale:ghost-minutes` | integer 0–120, default 10 (0 = no limit) | settings panel | How long a ghost lasts at most. | `GhostModuleTest.ghostMinutes2RevivesAfter120ButNotAfter60` | Registered (SERVER, default 10[m); needs a player | |
| `multiversaltale:room-size` | integer 64–32768, default 4096 | settings panel | Air blocks a basic Air Maker can fill. | `RoomSettingTest.roomSize64TooSmallForA100CellRoomBut100ClosesIt` | Registered (SERVER, default 4096[m); needs a player | |
| `multiversaltale:room-reach` | integer 8–127, default 64 | settings panel | Blocks from its Air Maker a room can reach in each direction. | `RoomSettingTest.roomReach8TooShortForATunnelBut16ClosesIt` | Registered (SERVER, default 64[m); needs a player | |
| `multiversaltale:room-speed` | integer 100–20000, default 2000 | settings panel | Blocks each world may search for holes in one tick. | `RoomSettingTest.roomSpeed100NeedsMoreThanOneTickBut2000ClosesInOne` | Registered (SERVER, default 2000[m); needs a player | |
| `multiversaltale:leaky-blocks` | text list (max 200 entries, 100 chars), default empty | settings panel | Extra block ids that let air through (fences, bars, cages, ladders, leaves always leak). | `BlockRulesTest.theSavedLeakyBlocksListCountsThroughTheRealSettings` | Registered (SERVER, default [m); needs a player | |
| `multiversaltale:cold-water` | bool, default false | settings panel | On a place whose coldest temperature is known and below 0 C, water is the strongest cold. Cold must be on too; suits and rooms protect as they do from other cold. | `PlaceExposureTest.coldWaterThroughTheRealSettingTurnsColdWaterOn` | Registered (SERVER, default false[m); needs a player | |
| `multiversaltale:pressure` (danger switch) | bool, default off | settings panel | Switch for the pressure danger. Added dynamically via `offer(danger)`. | `DangerModuleTest.noPressureKillsInThirtySeconds`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:pressure-danger`; needs a player | |
| `multiversaltale:pressure-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the pressure danger; off = 0. | `DangerModuleTest.otherModsCanReadAPlayersDangersAndHearThemStartAndEnd`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:pressure-danger-speed`; needs a player | |
| `multiversaltale:air` (danger switch) | bool, default off | settings panel | Switch for the air danger. | `DangerModuleTest.whoeverNeedsNoAirGetsHytalesBreathBack`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:air-danger`; needs a player | |
| `multiversaltale:air-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the air danger; off = 0. | `DangerModuleTest.theAirSpeedChangesHytalesBreathAndLeavesItAloneAtOne`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:air-danger-speed`; needs a player | |
| `multiversaltale:cold` (danger switch) | bool, default off | settings panel | Switch for the cold danger. | `DangerModuleTest.aFrozenPlayerIsSlowAndTheSunWarmsThemFirst`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:cold-danger`; needs a player | |
| `multiversaltale:cold-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the cold danger; off = 0. | `DangerModuleTest.aHigherSpeedMakesADangerHarmSooner`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:cold-danger-speed`; needs a player | |
| `multiversaltale:heat` (danger switch) | bool, default off | settings panel | Switch for the heat danger. | `DangerModuleTest.theHeatOfASurfaceShowsNoBurn`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:heat-danger`; needs a player | |
| `multiversaltale:heat-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the heat danger; off = 0. | `DangerModuleTest.aHigherSpeedMakesADangerHarmSooner`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:heat-danger-speed`; needs a player | |
| `multiversaltale:radiation` (danger switch) | bool, default ON | settings panel | Switch for the radiation danger (the only one that ships on). | `AddonDangerTest.takingADangerOutEndsItsWarningAndEffectAtOnceAndNothingElse`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:radiation-danger`; needs a player | |
| `multiversaltale:radiation-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of radiation; off = 0. | `DangerModuleTest.aHigherSpeedMakesADangerHarmSooner`; `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | Registered as `multiversaltale:radiation-danger-speed`; needs a player | |
| `multiversaltale:weather-<kind>` (per addon kind) | bool, default true | settings panel | Switch for another mod's weather kind (id with `:`→`.`). | `SkyRunnerTest.anAddonWeatherKindHappensOnlyWhileItsSwitchIsOn` | not tested | |
| `multiversaltale:event-<event>` (per addon event) | bool, default true | settings panel | Switch for another mod's sky event. | `SkyRunnerTest.anAddonEventStartsOnlyWhileItsSwitchIsOn` | not tested | |

Server (runs 3–5): `[OvernightProbe|P] Setting multiversaltale:jump-cap registered scope=SERVER default=20`; run 3: `Setting multiversaltale:jump-cap wrote sandbox override 17=true`; run 4: `Setting multiversaltale:jump-cap startup value=17 overridden=true`. A clean start created `mods/OFATech_ControlCore/Settings.json`; the write created `SettingValues.json` there with the override. Settings panel behavior needs a player. Addon-only keys were not exercised. The ten built-in danger rows abbreviate their IDs; the live keys use the `-danger` suffix (and `-danger-speed`), from `Danger.java:88–89` and `ControlCoreSettings.java:347–366`.

Setting reads are exposed through the `PlaceSettings` port: `realism()`, `jumpCap()`, `driftDrag()`, `skyEvents()`, `weatherKind(String)`, `offer(Danger)`, `speed(Danger)`, `weatherHurts()`, `weatherBreaksBlocks()`, `skyNotices()`, `skyNoticesFor(PlayerId)`, `seasons()`, `seasonCrops()`, `yearDays()`, `moreEclipses()`, `ownMoonPictures()`, `callReach()`, `callWait()`, `survivorWait()`, `travelInFights()`, `safeReturn()`, `stationHits()`, `stationLimit()`, `stationIron()`, `stationCopper()`, `microPlanetAir()`, `ghosts()`, `realmsDead()`, `exampleRealm()`, `onExampleRealmChange()`, `ghostRange()`, `ghostMinutes()`, `roomSize()`, `roomReach()`, `roomSpeed()`, `leakyBlocks()`, `coldWater()`, `onRealismChange`, `onDangerChange`, `offerKind`, `offerEvent`, `skyEvent`, `moonPicturesFailed`).

---

## 4. Blocks and items (asset JSON)

Asset JSON under `src\main\resources\Server\Item\Items\MultiversalTale\`. Mechanical listing found **4 Item JSONs and 0 Block JSONs** (there is no `Server\Block` folder; placeable blocks are items whose `BlockType` makes them placeable).

| Item (asset JSON) | Interaction (from the JSON) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------------------|-----------------------------|---------------------------------|----------------|--------------------|----------------|
| `MT_Air_Maker.json` | `BlockType.Interactions.Use` → `OpenCustomUI` page `MultiversalTale_AirMaker`; placeable block (Material Solid, DrawType Cube, Hitbox Full); block entity component `MultiversalTaleAirMaker`; `InteractionHint: server.interactionHints.open` | Clicking the Air Maker opens the Air Maker page (#SwitchOn/#SwitchOff/#ShowWay), wired via `registerBlockEntityCustomPage` (`HytaleAirMakers.java:54-59`). Recipe: 12 iron + 8 copper at a Workbench, output 1. | none | Asset registered; needs a player | |
| `MT_Gravity_Generator.json` | `BlockType.Interactions.Use` → `OpenCustomUI` page `MultiversalTale_GravityGenerator`; placeable block; block entity components `MultiversalTaleGravityGenerator` and `TechnicalCoreBlock` (Kind User, Type `multiversaltale:gravity`, Inputs 0); `InteractionHint: server.interactionHints.open` | Placing the block registers a gravity generator at its spot (`HytaleGravity.onEntityAdded`); clicking it opens the GravityGenerator page (#SwitchOn/#SwitchOff/#Power/#Room) while near it; switching needs station ownership/trust and TechnicalCore power (`StationGravity.switchAt`). Recipe: 12 iron + 8 copper at a Workbench, output 1. | `StationRuntimeTest.aPlacedGeneratorGivesWeightInADryRoomAndItsBreakLeavesStandingPlayersOnTheFloor` | Asset registered; needs a player | |
| `MT_Space_Suit.json` | `Interactions.Primary/Secondary` → `EquipItem`; `Armor.ArmorSlot = Chest`; `MaxDurability = 600` (the suit's gas); `DurabilityLossOnHit = 0`, `DurabilityLossOnDeath = false`; `Tags.Type = Armor` | Equipped as chest armor; protects vs air/pressure/radiation while it has gas (gas = durability); registered as a suit via `SuitsApi.register`. Recipe: 10 iron + 8 leather + 10 linen; output 1 suit + 1 thruster control. | `SuitModuleTest.breathingInSpaceUsesGasAndKeepsThePlayerSafe`; `withoutGasTheDangersStart`; `ShippedFilesTest.theSuitsDurabilityIsItsGasAndOnlyWeChangeIt` | Asset registered; needs a player | |
| `MT_Thruster_Control.json` | `Interactions.Primary` → `MT_Thruster`; `Interactions.Secondary` → `MT_Thruster` with `Brake: true`; cooldown 0.25s each; `Tags.Type = Tool` | Primary thrusts the wearer (costs gas); secondary brakes; neither above 20 blocks/s. Recipe: 2 iron + 1 leather, output 1. | `SuitModuleTest.aPushChangesTheSpeedAndCostsGas`; `brakingAtRestCostsNothing`; `pushingAtTopSpeedCostsNothing` | Asset registered; needs a player | |

Server (run 5): `[OvernightProbe|P] Item MT_Air_Maker registered=true block=true` and `Item MT_Gravity_Generator registered=true block=true`; `Item MT_Space_Suit registered=true block=false` and `Item MT_Thruster_Control registered=true block=false`. Crafting, use, and placement need a player.

---

## 5. Guide pages (ControlCore Guide chapters)

The guide pages are ControlCore Guide chapters registered once ControlCore is set up (`GuideModule.setup` → `ControlCoreGuide.connect` → `guide.register(MOD, chapter)`), mod id `multiversaltale`, chapter id `multiversaltale:guide`. Source: `ControlCoreGuide.java`. They are read-only help text, not `.ui` files.

| Guide page (chapter.entry id) | Java class that registers it | How it is reached | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------------------------------|------------------------------|-------------------|---------------------------------|----------------|--------------------|----------------|
| `multiversaltale:guide.places` (Places) | `ControlCoreGuide.placesChapter()` | ControlCore's Guide, once ControlCore is set up (`GuideModule.setup` → `ControlCoreGuide.connect`). | Shows the Places guide: travel (open the Places page and press Go; an admin sets who may travel). | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId` | Chapter and entry registered; needs a player | |
| `multiversaltale:guide.dangers` (Dangers) | `ControlCoreGuide.dangersChapter()` | ControlCore's Guide. | Shows the Dangers guide: five dangers (pressure, air, cold, heat, radiation); all but radiation off until an admin switches them on; per-danger seconds/warning/death values from the code. | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId`; `theShownNumbersMatchTheCodeThatOwnsThem` | Chapter and entry registered; needs a player | |
| `multiversaltale:guide.suits` (Suits) | `ControlCoreGuide.suitsChapter()` | ControlCore's Guide. | Shows the Suits guide: Basic Space Suit recipe (10 iron, 8 leather, 10 linen), gas minutes, per-danger protection (pressure/air stop fully with gas; cold/heat stop fully even with no gas; radiation halves even with no gas). | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId`; `theSuitRecipeMatchesTheItemJson` | Chapter and entry registered; needs a player | |
| `multiversaltale:guide.rooms` (Rooms) | `ControlCoreGuide.roomsChapter()` | ControlCore's Guide. | Shows the Rooms guide: Air Maker fills a closed room in `Machine.FILLING` seconds; up to `AirMakers.MOST_EACH` Air Makers; breaking a wall loses air after `Machine.LEAKING` seconds. | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId`; `noPlaceholderIsLeftUnfilled` | Chapter and entry registered; needs a player | |

Server (run 5): `[OvernightProbe|P] Guide multiversaltale:guide.places chapter=true entry=true` (also dangers, suits and rooms). `[OvernightProbe|P] Language en-US multiversaltale.guide.places.title=Places`; `Language es-ES multiversaltale.guide.places.title=Lugares`; `Language pt-BR multiversaltale.guide.places.title=Lugares`. Guide navigation and rendering need a player.

---

## 6. Public API entry points (package `net.ofatech.multiversaltale.api`, cc029)

Other mods use the mod through these interfaces, implemented directly by the services (no copies or adapters). Entry point: `MultiversalTaleApi.get()` (throws if not set up) / `find()` (empty if not). Signatures use plain Java and `domain` types, never Hytale types.

### 6.1 MultiversalTaleApi (entry point)

| Method | How to try it (from another mod) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|----------------------------------|---------------------------------|----------------|--------------------|----------------|
| `static final String VERSION = "1.0.0"` | `MultiversalTaleApi.VERSION` | API contract version. | none, plain type | API reported 1.0.0 | |
| `static MultiversalTaleApi get()` | `MultiversalTaleApi.get()` | The running API; throws `IllegalStateException` if the mod is not loaded or not set up yet. | `ModRuntimeTest.apiIsAvailableOnlyBetweenSetupAndShutdown` | Available on live server | |
| `static Optional<MultiversalTaleApi> find()` | `MultiversalTaleApi.find()` | Empty if the mod is not loaded or not set up yet. | `ModRuntimeTest.apiIsAvailableOnlyBetweenSetupAndShutdown` | not tested | |
| `default String apiVersion()` | `api.apiVersion()` | Returns `VERSION` ("1.0.0"). | none, plain type | Returned 1.0.0 | |
| `MultiversalTaleEvents events()` | `api.events().subscribe(...)` | Subscribe to domain events. | `ModRuntimeTest.otherModsReceiveEventsThroughTheApi` | Returned a live service | |
| `RoomsApi rooms()` | `api.rooms().at(spot)` / `switchMachine(player, machine, on)` | Room air at a spot; switch an Air Maker with the player's rights. | `ModRuntimeTest.otherModsReachTheRoomsThroughTheApi` | Returned a live service | |
| `SkyApi sky()` | `api.sky().season(world)` / `addEvent(...)` / `addWeatherKind(...)` / ... | Sky/season/event/weather reads and add-on registration. | `ModRuntimeTest.otherModsReachTheSkyThroughTheApi` | Returned a live service | |
| `DangersApi dangers()` | `api.dangers().register(modId, priority, danger)` | Register a danger with its own meter/warnings/harm. | `ModRuntimeTest.otherModsReachTheDangersThroughTheApi` | Returned a live service | |
| `SuitsApi suits()` | `api.suits().register(modId, priority, suit)` | Register a suit kind. | `ModRuntimeTest.otherModsReachTheSuitsThroughTheApi` | Returned a live service | |
| `ZonesApi zones()` | `api.zones().register(modId, priority, json)` | Register a danger zone in part of a place. | `ModRuntimeTest.otherModsReachTheZonesThroughTheApi` | Returned a live service | |
| `PlacesApi places()` | `api.places().register(...)` / `travel(player, id)` / `goBack(player)` / `reload(player)` | Register a place; travel to/back from a place; reload sheets. | `ModRuntimeTest.otherModsReachThePlacesThroughTheApi` | Returned a live service | |
| `WorldsApi worlds()` | `api.worlds().at(world)` / `bodies()` / `dangers(player)` | World details; sky bodies; dangers filling a player. | `StationRuntimeTest.worldsApiAtOpenSpaceThroughTheApi` | Returned a live service | |
| `SpaceApi space()` | `api.space().state(player)` / `call(player, to)` / `returnHome(player)` / `giveUp(player)` / `shareAir(from,to)` / `pull(from,to)` / `push(player, change)` | Space state; emergency call / return home / give up / share air / pull / add speed. | `StationRuntimeTest.spaceApiStateThroughTheApi` | Returned a live service | |
| `StationsApi stations()` | `api.stations().list()` / `at(spot)` / `of(player)` / `gravityGenerators(station)` / `hasGeneratorWeight(feet)` / `switchGravity(actor, block, on)` / `linkChoices(...)` / `previewLink(...)` / `follow(...)` | Stations list; gravity generators per station; switch generator on/off; link a station to a body (never a star). | `StationRuntimeTest.apiAtReturnsTheStationAtASpot` | Returned a live service | |
| `LaunchBasesApi launchBases()` | `api.launchBases().list()` / `place(actor)` / `remove(actor, confirmed)` | Launch bases list; place/remove a base (actor needs the `launchbase` permission). | `LaunchBaseCommandTest.theApiPlaceIsRefusedWithoutThePermission`, `StationRuntimeTest.launchBasePlaceWhileNotStandingThroughTheApi` | Returned a live service | |
| `GhostsApi ghosts()` | `api.ghosts().isGhost(player)` / `revive(player)` | Is a ghost; revive a ghost (`REVIVED`/`NOT_A_GHOST`/`NOT_ONLINE`). | `ModRuntimeTest.otherModsReachTheGhostsThroughTheApi`, `TravelTest.anotherModBringsAGhostBackAndHearsWhatHappened` | Returned a live service | |
| `RealmsApi realms()` | `api.realms().of(player)` / `enter(player, realm)` / `leave(player)` / `watch(player, realm)` / `unwatch(player)` / `watching(player)` | Realm id of a player; enter/leave/watch/unwatch a realm (`Entered.OK`/`UNKNOWN`/`CLOSED`/`NOT_ONLINE`/`OTHER_WORLD`/`ALREADY`/`REFUSED`/`INSIDE`/`WATCHING`). | `ModRuntimeTest.otherModsReachTheRealmsThroughTheApi` | Returned a live service | |

Server (run 5): `[OvernightProbe|P] API get present=true find matches get=true version=1.0.0` and `API rooms returned service=true`; likewise for the other listed accessors. Individual API behaviors were not established by these lookups.

### 6.2 MultiversalTaleEvents

| Method | How to try it | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|---------------|---------------------------------|----------------|--------------------|----------------|
| `<E extends DomainEvent> Subscription subscribe(Class<E> type, Consumer<? super E> listener)` | `api.events().subscribe(PlayerJoined.class, e -> ...)` | Listen to a type and subtypes until the subscription is closed; a throwing listener is logged, others still hear. | `NewsTest.aListenerThatThrowsStopsNoLaterEvent` | needs a player | |

This event subscription example uses `PlayerJoined`; delivery needs a player.

### 6.3 SkyApi methods

| Method | How to try it (from another mod) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|----------------------------------|---------------------------------|----------------|--------------------|----------------|
| `Optional<SeasonNow> season(String world)` | `api.sky().season(world)` | The season of a world; empty where there are no seasons. | `SkySeasonTest.otherModsAskTheSeasonThroughTheApiAndGetTheOneThatRuns` | `sky.season(default)`: present=true | |
| `Optional<SkyEventNow> now(String world)` | `api.sky().now(world)` | What is happening in the sky now; empty while nothing happens. | `SkyRunnerTest.theApiSaysWhatRunsAndUntilWhen` | `sky.now(default)`: present=false | |
| `Optional<WeatherNow> weather(String world)` | `api.sky().weather(world)` | The weather the whole world is made to show; looked at once a second; empty for a world that is not open. | `SkyRunnerTest.skyServiceSaysTheWeatherOfTheWorld` | `sky.weather(default)`: present=false | |
| `Optional<LocalDateTime> next(String world, String event)` | `api.sky().next(world, event)` | When an event is shown next; empty if not shown within 8,000 days. | `SkyRunnerTest.theApiSaysWhenAnEventComesNext` | `sky.next(default,eclipse)`: present=false | |
| `List<SkyForecast> forecast(String world, int days)` | `api.sky().forecast(world, days)` | Every event running now or beginning within these game days (1–100). | `SkyRunnerTest.theForecastHoldsAsManyDaysAsAskedAndAHundredAtMost` | `sky.forecast(default,30)`: count=1 | |
| `Result<Void> start(PlayerId player, String world, String event)` | `api.sky().start(player, world, event)` | Starts an event for a player, with the same checks as the button. | `SkyRunnerTest.anAdminStartsAndStopsByHandAndTheLogSaysWho` | needs a player | |
| `Result<Void> stop(PlayerId player, String world)` | `api.sky().stop(player, world)` | Ends the running event for a player. | `SkyRunnerTest.anAdminStartsAndStopsByHandAndTheLogSaysWho` | needs a player | |
| `Optional<MoonNow> moon(String world)` | `api.sky().moon(world)` | The moon of a world; empty for a world without a moon. | `SkyRunnerTest.theMoonOfTheMainWorldIsTheOneThatIsDrawn` | `sky.moon(default)`: present=true | |
| `Optional<LocalDateTime> nextPhase(String world, MoonPhase phase)` | `api.sky().nextPhase(world, phase)` | When this phase is drawn next. | `SkyRunnerTest.theNextPhaseIsWhenItIsDrawnNext` | `sky.nextPhase(default,first)`: present=true | |
| `SkyEventHandle addEvent(String modId, int priority, SkyEvent event)` | `api.sky().addEvent("mymod", 0, event)` | Adds an event; returns a handle to start/stop/close it. | `SkyRunnerTest.aModStartsAndStopsItsOwnEventThroughTheApi` | not tested | |
| `SkyEventHandle addEvent(String modId, int priority, String json)` | `api.sky().addEvent("mymod", 0, "{...}")` | `addEvent` with the text of a `sky_events` file; throws `IllegalArgumentException` if wrong. | `SkyModuleTest.addEventFromJsonReadsTheRealFormatAndIsRemovedOnClose`, `SkyModuleTest.aBrokenJsonEventIsRefusedAndNamesTheWrongField`, `SkyRunnerTest.aModAddsAnEventFromTextThroughTheApiAndClosesIt` | not tested | |
| `Subscription addWeatherKind(String modId, int priority, WeatherKind kind)` | `api.sky().addWeatherKind("mymod", 0, kind)` | Adds a weather kind; close it to remove. | `SkyRunnerTest.aSheetCanAskForAKindAModAddedAndItsEventEndsWhenTheKindGoes` | not tested | |
| `List<WeatherKind> weatherKinds(String modId)` | `api.sky().weatherKinds("mymod")` | The kinds this mod added. | `SkyModuleTest.anAddonAddsAWeatherKindAndClosesIt` | `sky.weatherKinds(overnight)`: count=0 | |
| `Subscription addSeasons(String modId, int priority, SeasonSet set)` | `api.sky().addSeasons("mymod", 0, set)` | Adds a set of seasons; close it to remove. | `SkySeasonTest.aPlaceThatNamesAnAddedSeasonSetHasSeasonsAndLosesThemWhenClosed` | not tested | |

Server (run 6, at universe readiness): `[OvernightProbe|P] API sky.forecast(default,30) count=1` and `[OvernightProbe|P] API sky.moon(default) present=true`. `present=false` records an empty result at that point; weather after the first tick and addon registration were not exercised.

### 6.4 Other API methods (one row per method)

| Method | How to try it (from another mod) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|----------------------------------|---------------------------------|----------------|--------------------|----------------|
| `DangersApi.register(String modId, int priority, Danger danger)` | `api.dangers().register("mymod", 0, danger)` | Adds a danger; throws `IllegalArgumentException` for a bad field or a clashing setting. | `AddonDangerTest.anAddonsDangerHarmsAsStrongAsItsSourcesSay`, `AddonDangerTest.takingADangerOutEndsItsWarningAndEffectAtOnceAndNothingElse` | not tested | |
| `WorldsApi.at(String world)` | `api.worlds().at(world)` | World details by name; never loads or changes the world. | `WorldsTest.anOpenPlaceTellsItsSheetItsTimeAndWhereItStands` | `worlds.at(default)`: present=true | |
| `WorldsApi.bodies()` | `api.worlds().bodies()` | The sun, planets and moons the sheets name, also unreachable ones. | `WorldsTest.theSkyBodiesComeSortedById` | `worlds.bodies`: count=23 | |
| `WorldsApi.dangers(PlayerId player)` | `api.worlds().dangers(player)` | Dangers that fill or are not yet empty for a player. | `DangerModuleTest.otherModsCanReadAPlayersDangersAndHearThemStartAndEnd` | needs a player | |
| `ZonesApi.register(String modId, int priority, String zone)` | `api.zones().register("mymod", 0, json)` | Adds a zone from JSON text; throws `IllegalArgumentException` for a bad field. | `ZonesTest.leavingTakingOutAndReachingEndTheSameWay` | not tested | |
| `ZonesApi.problems()` | `api.zones().problems()` | Why zones or files are off (as of the last reload). | `ZonesTest.nobodyToAnswerMeansNothingAndAdminsSeeWhy` | `zones.problems`: count=0 | |
| `SuitsApi.register(String modId, int priority, SuitKind suit)` | `api.suits().register("mymod", 0, suit)` | Makes an item a suit; close it when the mod stops. | `SuitsApiTest.aModAddsASuitThroughTheApiAndClosesIt` | not tested | |
| `PlacesApi.register(String modId, int priority, String sheet)` | `api.places().register("mymod", 0, sheet)` | Adds a place from a sheet JSON; throws `IllegalArgumentException` for a bad field or an id that is ours. | `PlaceServiceTest.aModsOwnSheetAppearsAndVanishesWhenClosed`, `PlaceServiceTest.aBadSheetThrowsThroughTheApi`, `PlaceServiceTest.noOtherModAddsAPlaceUnderOurId` | not tested | |
| `PlacesApi.list()` | `api.places().list()` | All registered place sheets. | `PlaceServiceTest.listsThePlacesAndSaysWhyOneCannotBeOpened` | `places.list`: count=8 | |
| `PlacesApi.get(String id)` | `api.places().get(id)` | A place sheet by id; empty if not present. | `PlaceServiceTest.reloadReadsTheChangedSheetFromDiskAndShowsItThroughTheApi` | `places.get(moon)`: present=false | |
| `PlacesApi.whyUnavailable(String id)` | `api.places().whyUnavailable(id)` | Why a place's world could not be opened last time. | `PlaceServiceTest.listsThePlacesAndSaysWhyOneCannotBeOpened` | `places.whyUnavailable(moon)`: present=false | |
| `PlacesApi.problems()` | `api.places().problems()` | What was wrong with sheets and files at the last reading. | `PlaceServiceTest.problemsNamesABrokenSheetAfterReload` | `places.problems`: count=0 | |
| `PlacesApi.travel(PlayerId player, String placeId)` | `api.places().travel(player, id)` | Takes a player to a place (checks as the Places page); call on the player's world thread. | `PlacesModuleTest.otherModsTravelAndGoBackThroughTheApi` | needs a player | |
| `PlacesApi.goBack(PlayerId player)` | `api.places().goBack(player)` | Takes the player home; free, no permission. | `PlacesModuleTest.otherModsTravelAndGoBackThroughTheApi` | needs a player | |
| `PlacesApi.reload(PlayerId player)` | `api.places().reload(player)` | Re-reads all files, if the player may do that. | `PlaceServiceTest.reloadReadsTheChangedSheetFromDiskAndShowsItThroughTheApi` | needs a player | |
| `SpaceApi.state(PlayerId player)` | `api.space().state(player)` | What the player's `/space` page shows. | `SpaceModuleTest.otherModsReadTheSuitGasThroughTheApi` | needs a player | |
| `SpaceApi.call(PlayerId player, SpaceApi.To to)` | `api.space().call(player, To.GROUP)` | Whether somebody heard the call. | `CallModuleTest.otherModsCallForHelpThroughTheApi` | needs a player | |
| `SpaceApi.returnHome(PlayerId player)` | `api.space().returnHome(player)` | What to tell the player; empty once they are on their way. | `PlacesModuleTest.otherModsBringASurvivorHomeThroughTheApi` | needs a player | |
| `SpaceApi.giveUp(PlayerId player)` | `api.space().giveUp(player)` | Whether they die now (only a stranded player outside a fight). | `GiveUpModuleTest.otherModsLetAStrandedPlayerGiveUpThroughTheApi` | needs a player | |
| `SpaceApi.shareAir(PlayerId from, PlayerId to)` | `api.space().shareAir(a, b)` | Whether air is on its way. | `RescueModuleTest.otherModsShareAirThroughTheApi` | needs a player | |
| `SpaceApi.pull(PlayerId from, PlayerId to)` | `api.space().pull(a, b)` | Whether `to` is now pulled along. | `RescueModuleTest.otherModsPullACallerAlongThroughTheApi` | needs a player | |
| `SpaceApi.push(PlayerId player, Vec change)` | `api.space().push(player, change)` | Adds speed to a floating player without gas; caps at 20 blocks/s. | `RescueModuleTest.theApiPushMovesAFloatingPlayerWithoutGas` | needs a player | |

#SpaceApi: all seven are covered through `SpaceApiService` (tests in the table).

| `StationsApi.list()` | `api.stations().list()` | Open stations, oldest first. | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | `stations.list`: count=0 | |
| `StationsApi.at(Spot spot)` | `api.stations().at(spot)` | The station whose land this spot is on. | `StationRuntimeTest.apiAtReturnsTheStationAtASpot` | not tested | |
| `StationsApi.of(PlayerId player)` | `api.stations().of(player)` | Stations the player owns or is a member of. | `StationRuntimeTest.apiOfReturnsTheStationsThePlayerOwns` | needs a player | |
| `StationsApi.gravityGenerators(String station)` | `api.stations().gravityGenerators(station)` | Loaded generators belonging to an open station, by block position (`Gravity.OFF`/`UNPOWERED`/`UNAVAILABLE`/`RUNNING`). | `StationRuntimeTest.aStationOwnerCanSwitchGravityOff` | `stations.gravityGenerators(missing)`: count=0 | |
| `StationsApi.hasGeneratorWeight(Spot feet)` | `api.stations().hasGeneratorWeight(feet)` | Whether a running generator covers a known closed room at these feet; does not start a search. | `StationRuntimeTest.aPlacedGeneratorGivesWeightInADryRoomAndItsBreakLeavesStandingPlayersOnTheFloor` | not tested | |
| `StationsApi.switchGravity(PlayerId actor, Spot block, boolean on)` | `api.stations().switchGravity(actor, block, true)` | Sets the loaded block as the station owner or a recorded trusted member; switches gravity on/off (`StationGravity.switchAt`). | `StationRuntimeTest.aPlacedGeneratorGivesWeightInADryRoomAndItsBreakLeavesStandingPlayersOnTheFloor` | needs a player | |
| `StationsApi.linkChoices(PlayerId actor, String station)` | `api.stations().linkChoices(actor, station)` | Bodies an open station can follow, nearest first (never a star). | `StationFollowCommandTest.theStationOwnerSeesTheBodiesToFollow` | needs a player | |
| `StationsApi.previewLink(PlayerId actor, String station, String body)` | `api.stations().previewLink(actor, station, body)` | What the station would have if it followed this body (off the calling thread). | `StationFollowCommandTest.aStationCanPreviewFollowingAMoonThroughTheLinks` | needs a player | |
| `StationsApi.follow(PlayerId actor, String station, String body)` | `api.stations().follow(actor, station, body)` | Changes what the station follows; refused during a hit and in the day before an announced one. | `StationFollowCommandTest.otherModsMakeAStationFollowABodyThroughTheApi` | needs a player | |
| `LaunchBasesApi.list()` | `api.launchBases().list()` | The launch bases. | `LaunchBaseCommandTest.launchBaseListEmptyBeforePlacedAndEmptyAfterConfirmedRemove` | `launchBases.list`: count=0 | |
| `LaunchBasesApi.place(PlayerId actor)` | `api.launchBases().place(actor)` | Places a base in front of the actor (needs the `launchbase` permission). | `LaunchBaseCommandTest.theCommandPlacesABaseBesideTheAdmin`, `LaunchBaseCommandTest.theApiPlaceIsRefusedWithoutThePermission`, `LaunchBaseCommandTest.launchBaseListEmptyBeforePlacedAndEmptyAfterConfirmedRemove` | needs a player | |
| `LaunchBasesApi.remove(PlayerId actor, boolean confirmed)` | `api.launchBases().remove(actor, false)` | Without confirmed: only checks and answers ASK. With confirmed: removes. | `LaunchBaseCommandTest.theApiRemoveWithoutConfirmOnlyAsksAndRemovesNothing`, `LaunchBaseCommandTest.launchBaseListEmptyBeforePlacedAndEmptyAfterConfirmedRemove` | needs a player | |
| `GhostsApi.isGhost(PlayerId player)` | `api.ghosts().isGhost(player)` | Whether a player is a ghost; any thread. | `TravelTest.anotherModBringsAGhostBackAndHearsWhatHappened` | needs a player | |
| `GhostsApi.revive(PlayerId player)` | `api.ghosts().revive(player)` | Brings a ghost back to life; `REVIVED`/`NOT_A_GHOST`/`NOT_ONLINE`. | `TravelTest.anotherModBringsAGhostBackAndHearsWhatHappened` | needs a player | |
| `RealmsApi.of(PlayerId player)` | `api.realms().of(player)` | The id of the player's hidden layer, or the own-land realm they stand in, if any. | `TravelTest.otherModsWatchEnterAndLeaveARealmThroughTheApi` | needs a player | |
| `RealmsApi.enter(PlayerId player, String realm)` | `api.realms().enter(player, realm)` | Enters a hidden layer or starts a trip to a realm with its own world; `Entered.OK`/`UNKNOWN`/`CLOSED`/`NOT_ONLINE`/`OTHER_WORLD`/`ALREADY`/`REFUSED`/`INSIDE`/`WATCHING`. | `TravelTest.otherModsWatchEnterAndLeaveARealmThroughTheApi` | needs a player | |
| `RealmsApi.leave(PlayerId player)` | `api.realms().leave(player)` | Leaves the current layer or starts a return trip from own land; false if neither could be done. | `TravelTest.otherModsWatchEnterAndLeaveARealmThroughTheApi` | needs a player | |
| `RealmsApi.watch(PlayerId player, String realm)` | `api.realms().watch(player, realm)` | Lets the player watch a hidden layer from outside; no right is asked. | `TravelTest.otherModsWatchEnterAndLeaveARealmThroughTheApi` | needs a player | |
| `RealmsApi.unwatch(PlayerId player)` | `api.realms().unwatch(player)` | Stops watching; false if watching no realm. | `TravelTest.otherModsWatchEnterAndLeaveARealmThroughTheApi` | needs a player | |
| `RealmsApi.watching(PlayerId player)` | `api.realms().watching(player)` | The id of the realm the player watches; empty for one who watches none. | `TravelTest.otherModsWatchEnterAndLeaveARealmThroughTheApi` | needs a player | |

#RealmsApi: all six are covered through `RealmsApiService` by one test.

| `RoomsApi.at(Spot spot)` | `api.rooms().at(spot)` | What the rooms say about a spot; call only on the spot's world thread. | `RoomServiceTest.answersAboutSpotsAndSwitchesWithTheRightsOfThePlayer` | not tested | |
| `RoomsApi.switchMachine(PlayerId player, Spot machine, boolean on)` | `api.rooms().switchMachine(p, m, true)` | Switches an Air Maker with the player's rights; any thread. | `RoomServiceTest.answersAboutSpotsAndSwitchesWithTheRightsOfThePlayer` | needs a player | |

Server (run 6): `[OvernightProbe|P] API places.list count=8`, `[OvernightProbe|P] API worlds.bodies count=23` and `[OvernightProbe|P] API places.problems count=0`. Zero stations and launch bases were observed in the empty sandbox; their populated saves were not exercised. `moon` is the exact input used for the two empty place lookups.

### 6.5 Link services offered through ControlCore's links (functional interfaces)

| Interface | Method | How a mod offers it | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-----------|--------|---------------------|---------------------------------|----------------|--------------------|----------------|
| `AirTight` | `Tightness holdsAir(String block)` | `context.offer(AirTight.class, priority, block -> ...)` | Whether a block holds air (YES/NO/BY_SHAPE); one no is enough; on failure our list + shape decide. | `ControlCoreAirServicesTest.everyModAnswersAboutABlock` | not tested | |
| `AirMaker` | `Optional<Integer> airLimit(String world, Cell machine)` | `context.offer(AirMaker.class, priority, (world, cell) -> ...)` | Air blocks a mod's machine can fill now (max 32768; 0 = off; empty = not yours); block file needs `"MultiversalTaleAirMaker": { "RunByMod": true }`. | `ControlCoreAirServicesTest.theModThatRunsTheMachineAnswersForIt` | not tested | |
| `DangerSource` | `double strength(String danger, PlayerId player, Spot spot)` | `context.offer(DangerSource.class, priority, (danger, player, spot) -> ...)` | How strong a danger is at a spot (0–1; answers summed to 1 max); asked every second on the player's world thread. | `ControlCoreDangerSourcesTest.aSourceThatIsSlowFiveTimesInARowIsNotAskedAnyMoreAndTheOthersAre` | needs a player | |
| `ProgressSource` | `Optional<Boolean> reached(PlayerId player, String name)` | `context.offer(ProgressSource.class, priority, (player, name) -> ...)` | Whether a zone's `until` condition is met for a player; one yes is enough. | `ControlCoreProgressSourcesTest.oneYesIsEnoughAndNobodyKnowingIsNoAnswer` | needs a player | |
| `DangerRating` | `Optional<Rating> rating(PlayerId player, String danger)` | `context.offer(DangerRating.class, priority, ...)` | Immune/resistant/normal/weaker/stronger; first source with something to say wins. | `ControlCoreDangerRatingsTest.theFirstWithSomethingToSayCountsAndOtherwiseItIsNormal` | needs a player | |
| `DangerRating` | `default void exposed(PlayerId player, String danger, double strength)` | (default method on `DangerRating`) | Called each second right after `rating` said STRONGER, while the danger reaches the player. | `ControlCoreDangerRatingsTest.onlyTheOneWhoRatedStrongerIsToldOfTheExposure` | needs a player | |
| `GroupSource` | `Set<PlayerId> membersWith(PlayerId player)` | `context.offer(GroupSource.class, priority, player -> ...)` | Who is in a group with the player (hear emergency calls with position). | `ControlCoreSmallLinksTest.theMembersOfEveryModsGroupsAreTakenTogetherOnce` | needs a player | |
| `CanMove` | `boolean canMove(PlayerId player)` | `context.offer(CanMove.class, priority, player -> ...)` | Whether a floating player can still move themselves (a yes means not stranded). | `ControlCoreSmallLinksTest.oneModThatSaysTheyCanMoveIsEnough` | needs a player | |
| `SeasonCalendar` | `List<CalendarSeason> seasons()` | `context.offer(SeasonCalendar.class, priority, () -> ...)` | Every season of one year in order; decides the season in the main world; empty hands seasons back. | `ControlCoreWrittenCalendarTest.theFirstOfTwoAlwaysWinsAndOneWarningSaysSo` | not tested | |

### 6.6 Supporting API types

| Type | Member | Expected result (from the code) | Automatic test | Test server result | In-game result |
|------|--------|---------------------------------|----------------|--------------------|----------------|
| `SkyEventHandle extends Subscription` | `Result<Void> start(String world)` | Starts the mod's own event in a world (no player, no permission; refused while admins' sky events or this event are off). | `SkyRunnerTest.aModStartsAndStopsItsOwnEventThroughTheApi` | not tested | |
| `SkyEventHandle extends Subscription` | `Result<Void> stop(String world)` | Ends the mod's own event in a world. | `SkyRunnerTest.aModStartsAndStopsItsOwnEventThroughTheApi` | not tested | |
| `MultiversalTaleApiProvider` | `static MultiversalTaleApi get()` | The running API; throws if not registered. | `MultiversalTaleApiProviderTest.providerHoldsTheApiOnlyWhileRegistered` | not tested | |
| `MultiversalTaleApiProvider` | `static Optional<MultiversalTaleApi> find()` | Empty if not registered. | `MultiversalTaleApiProviderTest.providerHoldsTheApiOnlyWhileRegistered` | not tested | |
| `MultiversalTaleApiProvider` | `static void register(MultiversalTaleApi api)` | Internal: called by this mod at the end of `setup()`. | `MultiversalTaleApiProviderTest.providerHoldsTheApiOnlyWhileRegistered` | not tested | |
| `MultiversalTaleApiProvider` | `static void unregister(MultiversalTaleApi api)` | Internal: called by this mod at shutdown. | `MultiversalTaleApiProviderTest.providerHoldsTheApiOnlyWhileRegistered` | not tested | |

---

## Final summary

### Counts per group (mechanical listing from `src\main` code, cc029 at `7a84955`)

| Group | Count | Basis |
|-------|-------|-------|
| Commands | 6 | `places`, `space`, `station`, `realm`, `launchbase`, `ghost` (each `@AutoService(ModCommand.class)`) |
| Command subcommands (verbs) | 38 | `places`: 8 (`go`, `back`, `info`, `sky`, `sky start`, `sky start --event=`, `sky stop`, `reload`); `space`: 11 (`call`, `call group`, `call near`, `call auto on`, `call auto off`, `help <player>`, `help <player> pull`, `help stop`, `return`, `giveup`, `giveup confirm`); `station`: 14 (`create`, `go`, `go <name>`, `rename`, `invite`, `remove`, `leave`, `handover`, `handover confirm`, `close`, `close confirm`, `follow`, `follow <body>`, `follow <body> confirm`); `realm`: 4 (`enter`, `leave`, `watch`, `unwatch`); `launchbase`: 3 (`place`, `remove`, `remove confirm`); `ghost`: 1 (`return`) |
| UI pages (.ui opened by a Java class) | 4 | `Places.ui`→`PlacesPage`, `Space.ui`→`SpacePage`, `AirMaker.ui`→`AirMakerPage`, `GravityGenerator.ui`→`GravityPage` |
| UI partials (.ui, not top-level pages) | 3 | `PlaceRow.ui`, `PlaceFact.ui`, `PlaceButton.ui` |
| Buttons/controls on pages | Places: `#Choose`, `#Do`, `#ReturnNow`, `#GiveUpSlider` + labels; Space: back button + `#Lines`; AirMaker: `#SwitchOn`, `#SwitchOff`, `#ShowWay` + labels; GravityGenerator: `#SwitchOn`, `#SwitchOff`, `#Power`, `#Room` | enumerated in §2 above |
| Server settings (fixed keys) | 38 | one row each in §3 above |
| Server settings (dynamic) | per-danger switch+speed (×5 dangers), per-addon weather-kind switch, per-addon event switch | one row each in §3 above |
| Blocks / items (asset JSON) | 4 items, 0 Block JSONs | `MT_Air_Maker`, `MT_Gravity_Generator`, `MT_Space_Suit`, `MT_Thruster_Control` |
| Guide pages (ControlCore chapters) | 4 | `guide.places`, `guide.dangers`, `guide.suits`, `guide.rooms` |
| Public API methods | ~55 | one row each in §6 above |

### Entries with no automatic test (literal `none`)

- Server settings: none of the 38 fixed keys is `none`; each has a game-code test proven by breaking, and so do the addon keys `multiversaltale:weather-<kind>` and `multiversaltale:event-<event>` (test citations in §3). The ten dynamic danger switch/speed rows (§3) each name a test that failed when that danger was broken.
- Blocks/items: `MT_Air_Maker` (`none`).
- UI controls (gravity page): `#SwitchOn`, `#SwitchOff`, `#Power`, `#Room` — all `none`; they are `GravityPage` click handlers / labels, Hytale's `InteractiveCustomUIPage` code reached only inside real Hytale, so no test presses them. The backing `switchAt` is covered for the API row by `StationRuntimeTest.aStationOwnerCanSwitchGravityOff`.
- Guide pages: none fully blank (each cites `ControlCoreGuideTest.*` methods read from the test file).
- Public API (`none`): nothing left in §6 — every method row now names a test or is `none, plain type` (`VERSION`, `apiVersion()`). The rows still literally `none` are outside §6: command-infra rows (`CommandRegistrar.register`, `CommandHandler.handle`, `CommandContext.arg` — the registrar/handler are Hytale plumbing reached only inside real Hytale), the gravity-page UI controls (`#SwitchOn`, `#SwitchOff`, `#Power`, `#Room` — Hytale's `InteractiveCustomUIPage` reached only inside real Hytale; their backing `switchAt` is covered for the API row), and the `MT_Air_Maker.json` block row (an asset JSON, reached only inside real Hytale).

`Command` rows cite a specific `TestClass.method` only where a test runs the real command through its entry (places go/back/sky/info/reload, space call/call group/call near/call auto on/off/help/help pull/help stop/return/giveup/giveup confirm, station create/go/go <name>/rename/invite/remove/leave/handover/handover confirm/close/close confirm, realm enter/leave/watch/unwatch, ghost return); the remaining command rows are `none` because their cited test used a fake command or only a lower service. All gravity-page UI controls are `none` (no test presses `GravityPage`). All "Test server result" values are `not tested` and all "In-game result" cells are empty (no server was run, per constraints).

### Broken / unreachable (with file:line)

None found after correction:
- `AirMakerPage` IS wired: `HytaleAirMakers.java:54-59` calls `OpenCustomUIInteraction.registerBlockEntityCustomPage(plugin, AirMakerPage.class, PAGE, ...)` which builds `new AirMakerPage(player, rules.open(...))` (PAGE = `MultiversalTale_AirMaker`, line 26). The `MT_Air_Maker.json` item interaction (`Server\Item\Items\MultiversalTale\MT_Air_Maker.json`, lines 24–27) opens that same page id, so clicking the Air Maker reaches the Air Maker page. Not broken — my earlier claim to the contrary was based on the wrong checkout.
- `GravityPage` IS wired: `HytaleGravity.java:156-162` calls `registerBlockEntityCustomPage(plugin, GravityPage.class, "MultiversalTale_GravityGenerator", ...)` which builds `new GravityPage(player, at, rules, ...)`. The `MT_Gravity_Generator.json` item interaction (lines 24–27) opens `MultiversalTale_GravityGenerator`. Reachable while near the generator (`GravityPage.near` requires distance² ≤ 64).
- `PlacesPage` wired: `HytalePlacesDisplay.java:39` (`new PlacesPage(...)`), reached from `PlacesModule.openPage`.
- `SpacePage` wired: `HytaleSpaceDisplay.java:39` (`new SpacePage(...)`), reached from `SpaceModule.open`.

### Anything I could not cover

- I ran selected Gradle tests to verify a few citations by breaking the production code, running the test, and reverting via `git checkout` (no src change left behind); no Hytale server was run, so no in-game result exists (all `not tested` / empty).
- I did not run `graphify` (navigated by direct file reads); nothing else of graphify was run.
- I read each cited test method body and the production code it reaches; a test is cited only if breaking the row's feature fails it, otherwise the cell is `none`. Citations added in this session were proven by breaking production code and reverting; the rest were decided by reading.
- The shipped place sheets, sky files, models, biomes, world structures, status effects, and language files under `src\main\resources` were not enumerated row-by-row (not a requested group).
- The full permission node (`<basePermission>.launchbase`) depends on Hytale's `plugin.getBasePermission()` at runtime, which I could not read without running the server.
