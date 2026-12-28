# MultiversalTale — feature check from src/main code (checkout cc029)

Repo: `D:\Development\OFA-TECH\HytaleMod\MultiversalTale-HytaleMod-cc029` (git `7a84955`)
Source read: `src\main` only (code); `src\test` read only for test method names. Docs and memory NOT used for entries.
Constraints honoured: nothing touched in the repo; no Gradle and no Hytale server run; only output file is this one.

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
| `places` command (no action) | `/places` | none (everyone) | Opens the Places page (`places.openPage(player)`). | `ModRuntimeTest.commandsRunThroughTheirSpec`; `PlacesModuleTest.theCommandAloneOpensThePage` | not tested | |
| `places go` subcommand | `/places go <place>` | none (everyone) | Travels to the named place (`Verb.of(places::go, "go <place>")`). | `PlacesModuleTest.aBlockTripThatHasToWaitSaysSo` (travel checks) | not tested | |
| `places back` subcommand | `/places back` | none (everyone) | Takes the player back home (`places.back(player)`); free, refused in a fight. | `PlacesModuleTest.goingBackIsFreeAndRefusedInAFight` | not tested | |
| `places info` subcommand | `/places info <place>` | none (everyone) | Shows the named place's sheet/details (`places.info(player, place)`). | none | not tested | |
| `places sky` subcommand | `/places sky` | none (everyone) | Shows the sky of the chosen world (`places.sky(player)`). | `PlacesModuleTest.theCommandRunsTheSkyOfTheWorld` | not tested | |
| `places sky start` subcommand | `/places sky start <event>` | none (everyone) | Starts the named sky event for the player (`places.sky` start branch). | `PlacesModuleTest.thePageStartsAndStopsAnEventForWhoMay` | not tested | |
| `places sky start --event=<id>` | `/places sky start --event=<id>` | none (everyone) | Starts an event by `--event=<id>` (read from what was typed as greedy string). | `PlacesModuleTest.theCommandTakesShortNamesAndRefusesOthers` | not tested | |
| `places sky stop` subcommand | `/places sky stop` | none (everyone) | Stops the running event for the player's world. | `PlacesModuleTest.thePageStartsAndStopsAnEventForWhoMay` | not tested | |
| `places reload` subcommand | `/places reload` | none (everyone) | Re-reads all sheets and sky files (`places.reload(player)`); admin right. | `PlacesModuleTest.reloadReadsTheSheetsAgainAndTellsTheProblems`; `onlyAPlayerWithTheRightReloads` | not tested | |

Command spec source: `PlacesCommand.java` — `CommandSpec.named("places")`, optionalArg `action` (`ArgType.GREEDY_STRING`), optionalArg `event` (`ArgType.STRING`), `requirePlayer()`. Verbs table: `go <place>`, `back`, `info <place>`, `sky` / `sky start <event>` / `sky start --event=<id>` / `sky stop`, `reload`.

### 1.2 `space`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `space` command (no action) | `/space` | none (everyone) | Opens the Space page (`space.open(player)`). | `ModRuntimeTest.commandsRunThroughTheirSpec`; `SpaceModuleTest.theScreenShowsTheGasAndFollowsItWhileOpen` | not tested | |
| `space call` subcommand | `/space call` | none (everyone) | Emergency call to everyone nearby (`calls.call(player, empty)`). | `CallModuleTest.theCommandReachesEveryCallAndEveryAnswerHasAText` | not tested | |
| `space call group` subcommand | `/space call group` | none (everyone) | Call to the player's group (`calls.call(player, To.GROUP)`). | `CallModuleTest.whoGetsItIsRememberedAndTheGroupComesFirst` | not tested | |
| `space call near` subcommand | `/space call near` | none (everyone) | Call to players nearby (`calls.call(player, To.NEAR)`). | `CallModuleTest.nearbyMeansWithinReachInTheSameWorldAndNeverTheCaller` | not tested | |
| `space call auto on` subcommand | `/space call auto on` | none (everyone) | Switches automatic calls on (`calls.automatic(player, true)`). | `CallModuleTest.theAutomaticCallCanBeSwitchedOff` | not tested | |
| `space call auto off` subcommand | `/space call auto off` | none (everyone) | Switches automatic calls off (`calls.automatic(player, false)`). | `CallModuleTest.theAutomaticCallCanBeSwitchedOff` | not tested | |
| `space help <player>` subcommand | `/space help <player>` | none (everyone) | Share air with the named online player (`rescue.shareAir`). | `RescueModuleTest.theHelpCommandSharesPullsAndLetsGoByName` | not tested | |
| `space help <player> pull` subcommand | `/space help <player> pull` | none (everyone) | Pull the named player (`rescue.pull`). | `RescueModuleTest.theHelpCommandSharesPullsAndLetsGoByName` | not tested | |
| `space help stop` subcommand | `/space help stop` | none (everyone) | Let go / end the rescue (`rescue.letGo(player)`). | `RescueModuleTest.whoeverCalledIsPulledAlongUntilLetGoWhichEndsTheCall` | not tested | |
| `space return` subcommand | `/space return` | none (everyone) | Return home as a survivor (`places.backAsSurvivor(player)`). | `PlacesModuleTest.aSurvivorGoesBackAfterTheWaitAlsoWhileStranded` | not tested | |
| `space giveup` subcommand | `/space giveup` | none (everyone) | Ask to give up (first step; requires the wait). | `GiveUpModuleTest.theCommandAsksFirstAndEveryAnswerHasAText` | not tested | |
| `space giveup confirm` subcommand | `/space giveup confirm` | none (everyone) | Confirm and die (`givingUp.confirm(player)`). | `GiveUpModuleTest.aStrandedPlayerIsAskedAndThenDiesOnce` | not tested | |

Command spec source: `SpaceCommand.java` — `CommandSpec.named("space")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `call`, `call group`, `call near`, `call auto on`, `call auto off`, `help <player>`, `help <player> pull`, `help stop`, `return`, `giveup`, `giveup confirm`.

### 1.3 `station`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `station` command (no action) | `/station` | none (everyone) | Lists the player's stations (`stations.stations(player)`). | `ModRuntimeTest.commandsRunThroughTheirSpec`; `StationsTest.aStationIsSavedClaimedBuiltAndPaid` | not tested | |
| `station create` subcommand | `/station create <name>` | none (everyone) | Creates a station with the given name (`stations.create(player, name)`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | not tested | |
| `station go` subcommand | `/station go` | none (everyone) | Travels to the player's owned station (or the only one). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | not tested | |
| `station go <name>` subcommand | `/station go <name>` | none (everyone) | Travels to the station by name. | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | not tested | |
| `station rename` subcommand | `/station rename <name>` | none (everyone) | Renames the player's station (`stations.rename(player, id, name)`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | not tested | |
| `station invite` subcommand | `/station invite <player>` | none (everyone) | Invites a player to the player's station (`stations.invite`). | `StationsTest.anInviteTheClaimRefusesIsUndoneAndSaidSo` | not tested | |
| `station remove` subcommand | `/station remove <player>` | none (everyone) | Removes a member from the player's station (`stations.remove(player, id, member)`). | `StationsTest.aMemberCanStillBeRemovedWhileTheClaimRefusesSomething` | not tested | |
| `station leave` subcommand | `/station leave <name>` | none (everyone) | The player leaves a station (`stations.remove(player, id, player)`). | `StationsTest.aMemberCanStillBeRemovedWhileTheClaimRefusesSomething` | not tested | |
| `station handover` subcommand | `/station handover <player>` | none (everyone) | Hands over the station (asks confirm if target is a member). | `StationsTest.aHandOverTheClaimRefusesIsUndoneAndNobodyIsTold` | not tested | |
| `station handover <player> confirm` | `/station handover <player> confirm` | none (everyone) | Confirms the handover (`stations.handOver(player, id, member)`). | `StationsTest.aHandOverTheClaimRefusesIsUndoneAndNobodyIsTold` | not tested | |
| `station close` subcommand | `/station close` | none (everyone) | Asks to close (`stations.text(player, "confirm_close")`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | not tested | |
| `station close confirm` subcommand | `/station close confirm` | none (everyone) | Confirms and closes the station (`stations.close(player, id)`). | `StationRuntimeTest.theCommandBuildsTravelsToAndRenamesAStation` | not tested | |
| `station follow` subcommand | `/station follow` | none (everyone) | Lists bodies the station can follow. | `StationHitsTest.noStarIsOfferedToAStationNotEvenTheNearestOne` | not tested | |
| `station follow <body>` subcommand | `/station follow <body>` | none (everyone) | Previews following the body (`stations.preview`). | `StationHitsTest.followingNothingWarnsClosesOpensAndHoldsTheChoiceMeanwhile` | not tested | |
| `station follow <body> confirm` | `/station follow <body> confirm` | none (everyone) | Confirms following the body (`stations.follow`); refused for a star. | `StationHitsTest.askingToFollowAStarIsRefusedWithThatReason` | not tested | |

Command spec source: `StationCommand.java` — `CommandSpec.named("station")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `create <name>`, `go`, `go <name>`, `rename <name>`, `invite <player>`, `remove <player>`, `leave <name>`, `handover <player>`, `handover <player> confirm`, `close`, `close confirm`, `follow`, `follow <body>`, `follow <body> confirm`.

### 1.4 `realm`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `realm` command (no action) | `/realm` | none (everyone) | Shows usage / the realms available where the player stands (`realms.offered(player, feet.world())`). | `RealmCommand` wired; `RealmTest.theSameLayerAlwaysReachesItselfAndAnUnnamedChannelIsKeptApart` | not tested | |
| `realm enter` subcommand | `/realm enter <layer or own-land realm>` | none (everyone) | Enters a hidden layer or starts a trip to an own-land realm (`realms.askToEnter(player, id)`); `RealmEntering` cancellable. | `PlacesModuleTest.theCommandEntersAndLeavesAndNamesTheRealmsHere` | not tested | |
| `realm leave` subcommand | `/realm leave` | none (everyone) | Leaves the layer or starts the trip home from own land (`realms.askToLeave(player)`); if only watching, unwatches first. | `PlacesModuleTest.theCommandEntersAndLeavesAndNamesTheRealmsHere` | not tested | |
| `realm watch` subcommand | `/realm watch <layer>` | none (everyone) | Watches a hidden layer from outside (`realms.askToWatch(player, id)`); owner of a layer can watch; own-land returns OTHER_WORLD. | `PlacesModuleTest.onlyWhomTheSheetNamesAndAdminsWatch`; `watchingIsFromOutsideAndInItsWorld` | not tested | |
| `realm unwatch` subcommand | `/realm unwatch` | none (everyone) | Stops watching (`realms.unwatch(player)`). | `PlacesModuleTest.quittingEndsWatching` | not tested | |

Command spec source: `RealmCommand.java` — `CommandSpec.named("realm")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `enter <layer or own-land realm>`, `leave`, `watch <layer>`, `unwatch`. Note: if `realms.exitOnly(player)` is true (only leave/watch allowed), any other action is refused with `leave_only`.

### 1.5 `launchbase`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `launchbase` command (no action) | `/launchbase` | `launchbase` | Shows usage `/launchbase place | remove | remove confirm`. | `LaunchBasesTest.refusesWithoutThePermissionOrOutsideOurPlacesOrWhenItCannotRead` | not tested | |
| `launchbase place` subcommand | `/launchbase place` | `launchbase` | Places a launch base in front of the player (`bases.place(player)`); refused without the permission, outside our places, or when it cannot read. | `LaunchBasesTest.placesTheBuildingOnTopOfTheGroundAndClaimsIt`; `refusesWithoutThePermissionOrOutsideOurPlacesOrWhenItCannotRead` | not tested | |
| `launchbase remove` subcommand | `/launchbase remove` | `launchbase` | Asks to remove (only checks; answers ASK). | `LaunchBasesTest.removingAsksFirstAndThenTakesBackOnlyOurBlocks` | not tested | |
| `launchbase remove confirm` subcommand | `/launchbase remove confirm` | `launchbase` | Removes the base without re-asking (`bases.remove(player, true)`). | `LaunchBasesTest.removingAsksFirstAndThenTakesBackOnlyOurBlocks` | not tested | |

Command spec source: `LaunchBaseCommand.java` — `CommandSpec.named("launchbase")`, `.permission("launchbase")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs: `place`, `remove`, `remove confirm`. Full permission node: `<basePermission>.launchbase`.

### 1.6 `ghost`

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `ghost` command (no action) | `/ghost` | none (everyone) | Shows usage. | `GhostCommand` wired; `GhostsTest.whoDiesBecomesAGhost` | not tested | |
| `ghost return` subcommand | `/ghost return` | none (everyone) | Comes back to life via Hytale's own respawn (`ghosts.comeBack(player)`). | `TravelTest.theCommandBringsAGhostBack` | not tested | |

Command spec source: `GhostCommand.java` — `CommandSpec.named("ghost")`, optionalArg `action` (`ArgType.GREEDY_STRING`), `requirePlayer()`. Verbs table: `return`.

### 1.7 Command infrastructure (ports, not user commands)

| Entry | Exact syntax | Permission | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------|--------------|------------|---------------------------------|----------------|--------------------|----------------|
| `CommandSpec` | `CommandSpec.named(name)` / `.arg(...)` / `.permission(node)` / `.requirePlayer()` | — | Host-independent description of a chat command (name, description, args, permission, aliases, playerOnly). | `ModRuntimeTest.commandsRunThroughTheirSpec` | not tested | |
| `CommandRegistrar.register` | `registrar.register(spec, handler)` | — | Registers a `CommandSpec` with a `CommandHandler` (Hytale side: `HytaleCommandRegistrar` → `SpecCommand`). | `ModRuntimeTest.commandsRunThroughTheirSpec` | not tested | |
| `CommandHandler.handle` | `handler.handle(context)` | — | Functional interface executed by `SpecCommand.execute`; returns `Result<Reply>`. | none | not tested | |
| `CommandContext.arg` | `context.arg(name)` | — | Reads a parsed argument value by name. | none | not tested | |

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

### 2.2 Places.ui — controls

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `#Choose` (each place row, `PlaceRow.ui`) | Click a place's Choose button in the Places list | Chooses that place and shows its details/dangers/facts/sky/buttons (`choose:<placeId>`). | `PlacesModuleTest.rightsAreCheckedOnEveryClickAndNotOnlyWhenDrawn`; `aPlayerWhoMayNotTravelReadsWhyGoIsGrey`; `aPageWhoseChosenPlaceIsGoneShowsAnotherOne` | not tested | |
| `#Do` (each page button, `PlaceButton.ui`) | Click a place button (travel / back / enter / leave / sky start-stop / ...) | Performs that place's action (`button.action()`); disabled when `!button.enabled()`. | `PlacesModuleTest.thePageAnswersTheSkyButtons`; `thePageStartsAndStopsAnEventForWhoMay`; `goingBackIsFreeAndRefusedInAFight` | not tested | |
| `#ReturnNow` | Click "return now" (visible when a survivor return is pending) | Survivor goes back (`survivorReturn` button action). | `PlacesModuleTest.theCommandDoesTheSameAsTheButton`; `aSurvivorGoesBackAfterTheWaitAlsoWhileStranded` | not tested | |
| `#GiveUpSlider` | Hold the give-up slider to its end (100) then release | Gives up (dies while stranded). Release too early or slide back does not give up; a new hold restarts the count; any other click ends the hold; a fight during the hold refuses it. | `PlacesModuleTest.holdingForThreeSecondsGivesUp`; `theSliderCountsAsHeldFromNinetyFive`; `lettingGoTooEarlyOrSlidingBackDoesNotGiveUp`; `anyOtherClickEndsTheHold`; `aFightThatStartsDuringTheHoldRefusesIt` | not tested | |
| `#PlaceTitle`, `#Dangers`, `#Facts`, `#Sky`, `#Note`, `#Credit` | Read-only labels | Show the place title, dangers, facts, sky lines, note and credit text. | `PlacesModuleTest.factsShowUnitSourceRulesAndUnknowns` | not tested | |

### 2.3 Space.ui — controls

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `$C.@BackButton` (inherited back) | Click the page back button | Dismisses the Space page (`screen.closed()`); a closed screen is no longer followed. | `SpaceModuleTest.aClosedScreenOrAGonePlayerIsNoLongerFollowed` | not tested | |
| `#Lines` (each line, `PlaceFact.ui`) | Read-only lines | Shows the space state lines (gas, follow target, ...). | `SpaceModuleTest.theScreenShowsTheGasAndFollowsItWhileOpen` | not tested | |

### 2.4 AirMaker.ui — controls (wired via HytaleAirMakers)

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `#SwitchOn` | Click switch on | Switches the Air Maker on (`screen.switchTo(true)`); visible only when off; disabled when `!view.maySwitch()`. | `AirMakerModuleTest.switchingOffKeepsTheAirAndSaysForHowLong`; `AirMakersTest.onlyTheOwnerAndAdminsSwitchIt` | not tested | |
| `#SwitchOff` | Click switch off | Switches the Air Maker off (`screen.switchTo(false)`); visible only when on; disabled when `!view.maySwitch()`. | `AirMakersTest.aSwitchedOffMachineIsKeptUntilItsAirIsGone` | not tested | |
| `#ShowWay` | Click show way | Shows the way to the machine/hole (`screen.showWay()`); disabled when `!view.hasWay()`. | `AirMakerModuleTest.aHoleIsShownWithTheSecondsLeftAndThenWithout`; `theMarksLeadThroughTheRoofAndLastTenSeconds` | not tested | |
| `#State`, `#Size`, `#Note` | Read-only labels | Show the machine state, fill size and note. | `AirMakerModuleTest.aHoleIsShownWithTheSecondsLeftAndThenWithout` | not tested | |

### 2.5 GravityGenerator.ui — controls (wired via HytaleGravity)

| Control (page) | How to try it (click) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|----------------|-----------------------|---------------------------------|----------------|--------------------|----------------|
| `#SwitchOn` | Click switch on (visible only when off, near the generator, allowed) | Switches gravity on at the block (`rules.switchAt(player, block, true)`); only the station owner/trusted member may switch; disabled when `!view.allowed()`. | none | not tested | |
| `#SwitchOff` | Click switch off (visible only when on, near the generator, allowed) | Switches gravity off at the block (`rules.switchAt(player, block, false)`). | none | not tested | |
| `#Power` | Read-only label | Shows the generator power state text (`view.power()`). | none | not tested | |
| `#Room` | Read-only label | Shows the room state text (`view.room()`). | none | not tested | |

---

## 3. Server settings

One row per setting key, registered in ControlCore's settings registry (`ControlCoreSettings.connect()` → `ControlCoreApi.get().settings()`), mod id `multiversaltale`, category "Places". Source: `ControlCoreSettings.java` (cc029). Dynamic per-danger / per-addon keys are created at runtime via `offer(danger)`, `offerKind`, `offerEvent`.

| Setting (key) | Type / range / default | How to try it | Expected result (from the code) | Automatic test | Test server result | In-game result |
|---------------|------------------------|---------------|---------------------------------|----------------|--------------------|----------------|
| `multiversaltale:realism` | choice `real`/`balanced`/`off`, default `balanced` | ControlCore settings panel | How long days on other places last; drives jump, month, year. A change is told to `onRealismChange`. | `ControlCoreSettingsTest.realismIsBalancedUntilAnAdminChoosesAnother`; `tellsWhenRealismChangesUntilClosed` | not tested | |
| `multiversaltale:jump-cap` | integer 3–20, default 20 | settings panel | Highest jump on a place with a weak pull. | `ControlCoreSettingsTest.theHighestJumpIsWhatTheAdminSet` | not tested | |
| `multiversaltale:drift-drag` | integer 0–50, default 0 | settings panel | Percent of speed a drifting player loses each second. | none | not tested | |
| `multiversaltale:sky-events` | bool, default true | settings panel | Eclipses and other events show in the sky. | none | not tested | |
| `multiversaltale:weather-storm` | bool, default true | settings panel | Places whose sheet asks for storms have them. | `ControlCoreSettingsTest.eachKindOfWeatherHasItsOwnSwitch` | not tested | |
| `multiversaltale:weather-aurora` | bool, default true | settings panel | Auroras show in the night sky. | `ControlCoreSettingsTest.eachKindOfWeatherHasItsOwnSwitch` | not tested | |
| `multiversaltale:weather-meteors` | bool, default true | settings panel | Places whose sheet asks for meteors have them. | `ControlCoreSettingsTest.eachKindOfWeatherHasItsOwnSwitch` | not tested | |
| `multiversaltale:weather-tornado` | bool, default true | settings panel | Places whose sheet asks for tornados have them. | `ControlCoreSettingsTest.eachKindOfWeatherHasItsOwnSwitch` | not tested | |
| `multiversaltale:weather-dust-storm` | bool, default true | settings panel | Places whose sheet asks for dust storms have them (poor sight only). | `ControlCoreSettingsTest.eachKindOfWeatherHasItsOwnSwitch` | not tested | |
| `multiversaltale:weather-hurts-players` | bool, default false | settings panel | Lightning, meteors, tornados and other-mod hurting weather can hit players. | `ControlCoreSettingsTest.weatherHurtsNobodyUntilAnAdminSaysSo` | not tested | |
| `multiversaltale:weather-breaks-blocks` | bool, default false | settings panel | Meteors leave craters; tornados strip leaves/plants; other-mod block-breaking weather can act. | none | not tested | |
| `multiversaltale:my-sky-notices` | bool (player), default true | settings panel (player) | The player's own sky/season notices. | `ControlCoreSettingsTest.aPlayersOwnNoticeSwitchDecidesSkyNoticesFor` | not tested | |
| `multiversaltale:seasons` | bool, default true | settings panel | The year has seasons. | none | not tested | |
| `multiversaltale:season-crops` | bool, default true | settings panel | Crops under the open sky grow faster in spring / slower in winter. | none | not tested | |
| `multiversaltale:sky-notices` | bool, default true | settings panel | Players are told one game hour before an event. | none | not tested | |
| `multiversaltale:year-days` | integer 0–364, default 0 (0 = real 365-day year) | settings panel | Days in a year on Balanced; 8–364 for a shorter year. | `ControlCoreSettingsTest.aYearShorterThanEightDaysCountsAsEight`; `moonPicturesThatFailedStayOffWithTheirMonth` | not tested | |
| `multiversaltale:moon-eclipses` | choice `real`/`more`, default `real` | settings panel | Eclipse frequency (Balanced only). | `ControlCoreSettingsTest.moreEclipsesIsOnlyTheMoreChoiceAndRealIsTheDefault` | not tested | |
| `multiversaltale:own-moon-pictures` | bool, default false | settings panel | Eight own moons instead of Hytale's five (Balanced/Real). | `ControlCoreSettingsTest.ourOwnMoonPicturesFollowTheSetting` | not tested | |
| `multiversaltale:call-reach` | integer 16–10000, default 512 | settings panel | Blocks an emergency call reaches. | none | not tested | |
| `multiversaltale:call-wait` | integer 5–3600, default 60 | settings panel | Seconds between two calls of the same player. | none | not tested | |
| `multiversaltale:travel-in-fights` | bool, default false | settings panel | Players may travel to places and back while in a fight. | none | not tested | |
| `multiversaltale:survivor-wait` | integer 1–1440, default 10 | settings panel | Minutes a player must survive in space before free return. | none | not tested | |
| `multiversaltale:safe-return` | bool, default false | settings panel | A drifter 16 blocks from where they last stood is put back there. | none | not tested | |
| `multiversaltale:station-hits` | choice `close`/`off`, default `close` | settings panel | A still station closes while a body covers it (`close`); nothing happens (`off`). | none | not tested | |
| `multiversaltale:station-limit` | integer 1–10, default 1 | settings panel | How many space stations a player may own. | `ControlCoreSettingsTest.theStationLimitAndPriceAreWhatTheAdminSet` | not tested | |
| `multiversaltale:station-iron` | integer 0–999, default 40 | settings panel | Iron bars a space station costs. | `ControlCoreSettingsTest.theStationLimitAndPriceAreWhatTheAdminSet` | not tested | |
| `multiversaltale:station-copper` | integer 0–999, default 20 | settings panel | Copper bars a space station costs. | `ControlCoreSettingsTest.theStationLimitAndPriceAreWhatTheAdminSet` | not tested | |
| `multiversaltale:micro-planet-air` | integer 1–1000000, default 30000 | settings panel | Blocks of air a station needs to become a micro-planet. A coming feature; nothing uses it yet. | none | not tested | |
| `multiversaltale:ghosts` | bool, default false | settings panel | A dead player watches as a ghost. | none | not tested | |
| `multiversaltale:realms-dead` | bool, default false | settings panel | A realm whose sheet takes every death means nobody who dies becomes a ghost; after the ordinary respawn they are moved to the realm. Off: no sheet's death counts. | none | not tested | |
| `multiversaltale:example-realm` | bool, default false | settings panel | A calm pocket dimension players may enter with /realm enter and leave with /realm leave. Off: it does not show on the Places page or in /realm, and no world is made for it. | none | not tested | |
| `multiversaltale:ghost-range` | integer 8–128, default 32 | settings panel | Blocks a ghost may go from where it died. | `ControlCoreSettingsTest.theGhostDistanceAndMinutesAreTheAdminsWithinTheirLimits` | not tested | |
| `multiversaltale:ghost-minutes` | integer 0–120, default 10 (0 = no limit) | settings panel | How long a ghost lasts at most. | `ControlCoreSettingsTest.theGhostDistanceAndMinutesAreTheAdminsWithinTheirLimits` | not tested | |
| `multiversaltale:room-size` | integer 64–32768, default 4096 | settings panel | Air blocks a basic Air Maker can fill. | none | not tested | |
| `multiversaltale:room-reach` | integer 8–127, default 64 | settings panel | Blocks from its Air Maker a room can reach in each direction. | none | not tested | |
| `multiversaltale:room-speed` | integer 100–20000, default 2000 | settings panel | Blocks each world may search for holes in one tick. | none | not tested | |
| `multiversaltale:leaky-blocks` | text list (max 200 entries, 100 chars), default empty | settings panel | Extra block ids that let air through (fences, bars, cages, ladders, leaves always leak). | none | not tested | |
| `multiversaltale:cold-water` | bool, default false | settings panel | On a place whose coldest temperature is known and below 0 C, water is the strongest cold. Cold must be on too; suits and rooms protect as they do from other cold. | `ControlCoreSettingsTest.coldWaterIsOffByDefaultAndCanBeSwitchedOn` | not tested | |
| `multiversaltale:pressure` (danger switch) | bool, default off | settings panel | Switch for the pressure danger. Added dynamically via `offer(danger)`. | `ControlCoreSettingsTest.everyDangerHasAServerSwitchAndASpeedAndOnlyRadiationShipsOn`; `anAddonsDangerGetsItsOwnSwitchThatListenersHearToo` | not tested | |
| `multiversaltale:pressure-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the pressure danger; off = 0. | `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | not tested | |
| `multiversaltale:air` (danger switch) | bool, default off | settings panel | Switch for the air danger. | `ControlCoreSettingsTest.everyDangerHasAServerSwitchAndASpeedAndOnlyRadiationShipsOn` | not tested | |
| `multiversaltale:air-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the air danger; off = 0. | `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | not tested | |
| `multiversaltale:cold` (danger switch) | bool, default off | settings panel | Switch for the cold danger. | `ControlCoreSettingsTest.everyDangerHasAServerSwitchAndASpeedAndOnlyRadiationShipsOn` | not tested | |
| `multiversaltale:cold-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the cold danger; off = 0. | `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | not tested | |
| `multiversaltale:heat` (danger switch) | bool, default off | settings panel | Switch for the heat danger. | `ControlCoreSettingsTest.everyDangerHasAServerSwitchAndASpeedAndOnlyRadiationShipsOn` | not tested | |
| `multiversaltale:heat-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of the heat danger; off = 0. | `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | not tested | |
| `multiversaltale:radiation` (danger switch) | bool, default ON | settings panel | Switch for the radiation danger (the only one that ships on). | `ControlCoreSettingsTest.everyDangerHasAServerSwitchAndASpeedAndOnlyRadiationShipsOn` | not tested | |
| `multiversaltale:radiation-speed` (danger speed) | decimal 0.1–10, default 1 | settings panel | Speed of radiation; off = 0. | `ControlCoreSettingsTest.aDangerThatIsOffHasNoSpeed` | not tested | |
| `multiversaltale:weather-<kind>` (per addon kind) | bool, default true | settings panel | Switch for another mod's weather kind (id with `:`→`.`). | none | not tested | |
| `multiversaltale:event-<event>` (per addon event) | bool, default true | settings panel | Switch for another mod's sky event. | none | not tested | |

Setting reads are exposed through the `PlaceSettings` port: `realism()`, `jumpCap()`, `driftDrag()`, `skyEvents()`, `weatherKind(String)`, `offer(Danger)`, `speed(Danger)`, `weatherHurts()`, `weatherBreaksBlocks()`, `skyNotices()`, `skyNoticesFor(PlayerId)`, `seasons()`, `seasonCrops()`, `yearDays()`, `moreEclipses()`, `ownMoonPictures()`, `callReach()`, `callWait()`, `survivorWait()`, `travelInFights()`, `safeReturn()`, `stationHits()`, `stationLimit()`, `stationIron()`, `stationCopper()`, `microPlanetAir()`, `ghosts()`, `realmsDead()`, `exampleRealm()`, `onExampleRealmChange()`, `ghostRange()`, `ghostMinutes()`, `roomSize()`, `roomReach()`, `roomSpeed()`, `leakyBlocks()`, `coldWater()`, `onRealismChange`, `onDangerChange`, `offerKind`, `offerEvent`, `skyEvent`, `moonPicturesFailed`).

---

## 4. Blocks and items (asset JSON)

Asset JSON under `src\main\resources\Server\Item\Items\MultiversalTale\`. Mechanical listing found **4 Item JSONs and 0 Block JSONs** (there is no `Server\Block` folder; placeable blocks are items whose `BlockType` makes them placeable).

| Item (asset JSON) | Interaction (from the JSON) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------------------|-----------------------------|---------------------------------|----------------|--------------------|----------------|
| `MT_Air_Maker.json` | `BlockType.Interactions.Use` → `OpenCustomUI` page `MultiversalTale_AirMaker`; placeable block (Material Solid, DrawType Cube, Hitbox Full); block entity component `MultiversalTaleAirMaker`; `InteractionHint: server.interactionHints.open` | Clicking the Air Maker opens the Air Maker page (#SwitchOn/#SwitchOff/#ShowWay), wired via `registerBlockEntityCustomPage` (`HytaleAirMakers.java:54-59`). Recipe: 12 iron + 8 copper at a Workbench, output 1. | none | not tested | |
| `MT_Gravity_Generator.json` | `BlockType.Interactions.Use` → `OpenCustomUI` page `MultiversalTale_GravityGenerator`; placeable block; block entity components `MultiversalTaleGravityGenerator` and `TechnicalCoreBlock` (Kind User, Type `multiversaltale:gravity`, Inputs 0); `InteractionHint: server.interactionHints.open` | Placing the block registers a gravity generator at its spot (`HytaleGravity.onEntityAdded`); clicking it opens the GravityGenerator page (#SwitchOn/#SwitchOff/#Power/#Room) while near it; switching needs station ownership/trust and TechnicalCore power (`StationGravity.switchAt`). Recipe: 12 iron + 8 copper at a Workbench, output 1. | `StationMicroPlanetTest.noOpenSpacePlaceRefusesMake`; `StationRuntimeTest.aPlacedGeneratorGivesWeightInADryRoomAndItsBreakLeavesStandingPlayersOnTheFloor` | not tested | |
| `MT_Space_Suit.json` | `Interactions.Primary/Secondary` → `EquipItem`; `Armor.ArmorSlot = Chest`; `MaxDurability = 600` (the suit's gas); `DurabilityLossOnHit = 0`, `DurabilityLossOnDeath = false`; `Tags.Type = Armor` | Equipped as chest armor; protects vs air/pressure/radiation while it has gas (gas = durability); registered as a suit via `SuitsApi.register`. Recipe: 10 iron + 8 leather + 10 linen; output 1 suit + 1 thruster control. | `SuitModuleTest.breathingInSpaceUsesGasAndKeepsThePlayerSafe`; `withoutGasTheDangersStart`; `ShippedFilesTest.theSuitsDurabilityIsItsGasAndOnlyWeChangeIt` | not tested | |
| `MT_Thruster_Control.json` | `Interactions.Primary` → `MT_Thruster`; `Interactions.Secondary` → `MT_Thruster` with `Brake: true`; cooldown 0.25s each; `Tags.Type = Tool` | Primary thrusts the wearer (costs gas); secondary brakes; neither above 20 blocks/s. Recipe: 2 iron + 1 leather, output 1. | `SuitModuleTest.aPushChangesTheSpeedAndCostsGas`; `brakingAtRestCostsNothing`; `pushingAtTopSpeedCostsNothing` | not tested | |

---

## 5. Guide pages (ControlCore Guide chapters)

The guide pages are ControlCore Guide chapters registered once ControlCore is set up (`GuideModule.setup` → `ControlCoreGuide.connect` → `guide.register(MOD, chapter)`), mod id `multiversaltale`, chapter id `multiversaltale:guide`. Source: `ControlCoreGuide.java`. They are read-only help text, not `.ui` files.

| Guide page (chapter.entry id) | Java class that registers it | How it is reached | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-------------------------------|------------------------------|-------------------|---------------------------------|----------------|--------------------|----------------|
| `multiversaltale:guide.places` (Places) | `ControlCoreGuide.placesChapter()` | ControlCore's Guide, once ControlCore is set up (`GuideModule.setup` → `ControlCoreGuide.connect`). | Shows the Places guide: travel (open the Places page and press Go; an admin sets who may travel). | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId`; `theSuitWordingMatchesWhetherTheDangerNeedsGas` (guide chapter tests) | not tested | |
| `multiversaltale:guide.dangers` (Dangers) | `ControlCoreGuide.dangersChapter()` | ControlCore's Guide. | Shows the Dangers guide: five dangers (pressure, air, cold, heat, radiation); all but radiation off until an admin switches them on; per-danger seconds/warning/death values from the code. | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId`; `theShownNumbersMatchTheCodeThatOwnsThem` | not tested | |
| `multiversaltale:guide.suits` (Suits) | `ControlCoreGuide.suitsChapter()` | ControlCore's Guide. | Shows the Suits guide: Basic Space Suit recipe (10 iron, 8 leather, 10 linen), gas minutes, per-danger protection (pressure/air stop fully with gas; cold/heat stop fully even with no gas; radiation halves even with no gas). | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId`; `theSuitRecipeMatchesTheItemJson` | not tested | |
| `multiversaltale:guide.rooms` (Rooms) | `ControlCoreGuide.roomsChapter()` | ControlCore's Guide. | Shows the Rooms guide: Air Maker fills a closed room in `Machine.FILLING` seconds; up to `AirMakers.MOST_EACH` Air Makers; breaking a wall loses air after `Machine.LEAKING` seconds. | `ControlCoreGuideTest.registersTheFourGuidePagesUnderTheModId`; `noPlaceholderIsLeftUnfilled` | not tested | |

---

## 6. Public API entry points (package `net.ofatech.multiversaltale.api`, cc029)

Other mods use the mod through these interfaces, implemented directly by the services (no copies or adapters). Entry point: `MultiversalTaleApi.get()` (throws if not set up) / `find()` (empty if not). Signatures use plain Java and `domain` types, never Hytale types.

### 6.1 MultiversalTaleApi (entry point)

| Method | How to try it (from another mod) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|----------------------------------|---------------------------------|----------------|--------------------|----------------|
| `static final String VERSION = "1.0.0"` | `MultiversalTaleApi.VERSION` | API contract version. | `DocsTest.theEntryPointRowNamesEveryMethodOfMultiversalTaleApi` | not tested | |
| `static MultiversalTaleApi get()` | `MultiversalTaleApi.get()` | The running API; throws `IllegalStateException` if the mod is not loaded or not set up yet. | `ModRuntimeTest.apiIsAvailableOnlyBetweenSetupAndShutdown` | not tested | |
| `static Optional<MultiversalTaleApi> find()` | `MultiversalTaleApi.find()` | Empty if the mod is not loaded or not set up yet. | `ModRuntimeTest.apiIsAvailableOnlyBetweenSetupAndShutdown` | not tested | |
| `default String apiVersion()` | `api.apiVersion()` | Returns `VERSION` ("1.0.0"). | none | not tested | |
| `MultiversalTaleEvents events()` | `api.events().subscribe(...)` | Subscribe to domain events. | `ModRuntimeTest.otherModsReceiveEventsThroughTheApi` | not tested | |
| `RoomsApi rooms()` | `api.rooms().at(spot)` / `switchMachine(player, machine, on)` | Room air at a spot; switch an Air Maker with the player's rights. | `ModRuntimeTest.otherModsReachTheRoomsThroughTheApi` | not tested | |
| `SkyApi sky()` | `api.sky().season(world)` / `addEvent(...)` / `addWeatherKind(...)` / ... | Sky/season/event/weather reads and add-on registration. | `ModRuntimeTest.otherModsReachTheSkyThroughTheApi` | not tested | |
| `DangersApi dangers()` | `api.dangers().register(modId, priority, danger)` | Register a danger with its own meter/warnings/harm. | `ModRuntimeTest.otherModsReachTheDangersThroughTheApi` | not tested | |
| `SuitsApi suits()` | `api.suits().register(modId, priority, suit)` | Register a suit kind. | none | not tested | |
| `ZonesApi zones()` | `api.zones().register(modId, priority, json)` | Register a danger zone in part of a place. | none | not tested | |
| `PlacesApi places()` | `api.places().register(...)` / `travel(player, id)` / `goBack(player)` / `reload(player)` | Register a place; travel to/back from a place; reload sheets. | `ModRuntimeTest.otherModsReachThePlacesThroughTheApi` | not tested | |
| `WorldsApi worlds()` | `api.worlds().at(world)` / `bodies()` / `dangers(player)` | World details; sky bodies; dangers filling a player. | none | not tested | |
| `SpaceApi space()` | `api.space().state(player)` / `call(player, to)` / `returnHome(player)` / `giveUp(player)` / `shareAir(from,to)` / `pull(from,to)` / `push(player, change)` | Space state; emergency call / return home / give up / share air / pull / add speed. | none | not tested | |
| `StationsApi stations()` | `api.stations().list()` / `at(spot)` / `of(player)` / `gravityGenerators(station)` / `hasGeneratorWeight(feet)` / `switchGravity(actor, block, on)` / `linkChoices(...)` / `previewLink(...)` / `follow(...)` | Stations list; gravity generators per station; switch generator on/off; link a station to a body (never a star). | none | not tested | |
| `LaunchBasesApi launchBases()` | `api.launchBases().list()` / `place(actor)` / `remove(actor, confirmed)` | Launch bases list; place/remove a base (actor needs the `launchbase` permission). | none | not tested | |
| `GhostsApi ghosts()` | `api.ghosts().isGhost(player)` / `revive(player)` | Is a ghost; revive a ghost (`REVIVED`/`NOT_A_GHOST`/`NOT_ONLINE`). | none | not tested | |
| `RealmsApi realms()` | `api.realms().of(player)` / `enter(player, realm)` / `leave(player)` / `watch(player, realm)` / `unwatch(player)` / `watching(player)` | Realm id of a player; enter/leave/watch/unwatch a realm (`Entered.OK`/`UNKNOWN`/`CLOSED`/`NOT_ONLINE`/`OTHER_WORLD`/`ALREADY`/`REFUSED`/`INSIDE`/`WATCHING`). | none | not tested | |

### 6.2 MultiversalTaleEvents

| Method | How to try it | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|---------------|---------------------------------|----------------|--------------------|----------------|
| `<E extends DomainEvent> Subscription subscribe(Class<E> type, Consumer<? super E> listener)` | `api.events().subscribe(PlayerJoined.class, e -> ...)` | Listen to a type and subtypes until the subscription is closed; a throwing listener is logged, others still hear. | `DomainEventBusTest.aListenerThatKeepsThrowingIsLoggedOnce`; `NewsTest.aListenerThatThrowsStopsNoLaterEvent` | not tested | |

### 6.3 SkyApi methods

| Method | How to try it (from another mod) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|----------------------------------|---------------------------------|----------------|--------------------|----------------|
| `Optional<SeasonNow> season(String world)` | `api.sky().season(world)` | The season of a world; empty where there are no seasons. | none | not tested | |
| `Optional<SkyEventNow> now(String world)` | `api.sky().now(world)` | What is happening in the sky now; empty while nothing happens. | none | not tested | |
| `Optional<WeatherNow> weather(String world)` | `api.sky().weather(world)` | The weather the whole world is made to show; looked at once a second; empty for a world that is not open. | none | not tested | |
| `Optional<LocalDateTime> next(String world, String event)` | `api.sky().next(world, event)` | When an event is shown next; empty if not shown within 8,000 days. | none | not tested | |
| `List<SkyForecast> forecast(String world, int days)` | `api.sky().forecast(world, days)` | Every event running now or beginning within these game days (1–100). | none | not tested | |
| `Result<Void> start(PlayerId player, String world, String event)` | `api.sky().start(player, world, event)` | Starts an event for a player, with the same checks as the button. | none | not tested | |
| `Result<Void> stop(PlayerId player, String world)` | `api.sky().stop(player, world)` | Ends the running event for a player. | none | not tested | |
| `Optional<MoonNow> moon(String world)` | `api.sky().moon(world)` | The moon of a world; empty for a world without a moon. | none | not tested | |
| `Optional<LocalDateTime> nextPhase(String world, MoonPhase phase)` | `api.sky().nextPhase(world, phase)` | When this phase is drawn next. | none | not tested | |
| `SkyEventHandle addEvent(String modId, int priority, SkyEvent event)` | `api.sky().addEvent("mymod", 0, event)` | Adds an event; returns a handle to start/stop/close it. | none | not tested | |
| `SkyEventHandle addEvent(String modId, int priority, String json)` | `api.sky().addEvent("mymod", 0, "{...}")` | `addEvent` with the text of a `sky_events` file; throws `IllegalArgumentException` if wrong. | none | not tested | |
| `Subscription addWeatherKind(String modId, int priority, WeatherKind kind)` | `api.sky().addWeatherKind("mymod", 0, kind)` | Adds a weather kind; close it to remove. | none | not tested | |
| `List<WeatherKind> weatherKinds(String modId)` | `api.sky().weatherKinds("mymod")` | The kinds this mod added. | none | not tested | |
| `Subscription addSeasons(String modId, int priority, SeasonSet set)` | `api.sky().addSeasons("mymod", 0, set)` | Adds a set of seasons; close it to remove. | none | not tested | |

### 6.4 Other API methods (one row per method)

| Method | How to try it (from another mod) | Expected result (from the code) | Automatic test | Test server result | In-game result |
|--------|----------------------------------|---------------------------------|----------------|--------------------|----------------|
| `DangersApi.register(String modId, int priority, Danger danger)` | `api.dangers().register("mymod", 0, danger)` | Adds a danger; throws `IllegalArgumentException` for a bad field or a clashing setting. | none | not tested | |
| `WorldsApi.at(String world)` | `api.worlds().at(world)` | World details by name; never loads or changes the world. | none | not tested | |
| `WorldsApi.bodies()` | `api.worlds().bodies()` | The sun, planets and moons the sheets name, also unreachable ones. | none | not tested | |
| `WorldsApi.dangers(PlayerId player)` | `api.worlds().dangers(player)` | Dangers that fill or are not yet empty for a player. | none | not tested | |
| `ZonesApi.register(String modId, int priority, String zone)` | `api.zones().register("mymod", 0, json)` | Adds a zone from JSON text; throws `IllegalArgumentException` for a bad field. | none | not tested | |
| `ZonesApi.problems()` | `api.zones().problems()` | Why zones or files are off (as of the last reload). | none | not tested | |
| `SuitsApi.register(String modId, int priority, SuitKind suit)` | `api.suits().register("mymod", 0, suit)` | Makes an item a suit; close it when the mod stops. | none | not tested | |
| `PlacesApi.register(String modId, int priority, String sheet)` | `api.places().register("mymod", 0, sheet)` | Adds a place from a sheet JSON; throws `IllegalArgumentException` for a bad field or an id that is ours. | none | not tested | |
| `PlacesApi.list()` | `api.places().list()` | All registered place sheets. | none | not tested | |
| `PlacesApi.get(String id)` | `api.places().get(id)` | A place sheet by id; empty if not present. | none | not tested | |
| `PlacesApi.whyUnavailable(String id)` | `api.places().whyUnavailable(id)` | Why a place's world could not be opened last time. | none | not tested | |
| `PlacesApi.problems()` | `api.places().problems()` | What was wrong with sheets and files at the last reading. | none | not tested | |
| `PlacesApi.travel(PlayerId player, String placeId)` | `api.places().travel(player, id)` | Takes a player to a place (checks as the Places page); call on the player's world thread. | none | not tested | |
| `PlacesApi.goBack(PlayerId player)` | `api.places().goBack(player)` | Takes the player home; free, no permission. | none | not tested | |
| `PlacesApi.reload(PlayerId player)` | `api.places().reload(player)` | Re-reads all files, if the player may do that. | none | not tested | |
| `SpaceApi.state(PlayerId player)` | `api.space().state(player)` | What the player's `/space` page shows. | none | not tested | |
| `SpaceApi.call(PlayerId player, SpaceApi.To to)` | `api.space().call(player, To.GROUP)` | Whether somebody heard the call. | none | not tested | |
| `SpaceApi.returnHome(PlayerId player)` | `api.space().returnHome(player)` | What to tell the player; empty once they are on their way. | none | not tested | |
| `SpaceApi.giveUp(PlayerId player)` | `api.space().giveUp(player)` | Whether they die now (only a stranded player outside a fight). | none | not tested | |
| `SpaceApi.shareAir(PlayerId from, PlayerId to)` | `api.space().shareAir(a, b)` | Whether air is on its way. | none | not tested | |
| `SpaceApi.pull(PlayerId from, PlayerId to)` | `api.space().pull(a, b)` | Whether `to` is now pulled along. | none | not tested | |
| `SpaceApi.push(PlayerId player, Vec change)` | `api.space().push(player, change)` | Adds speed to a floating player without gas; caps at 20 blocks/s. | none | not tested | |
| `StationsApi.list()` | `api.stations().list()` | Open stations, oldest first. | none | not tested | |
| `StationsApi.at(Spot spot)` | `api.stations().at(spot)` | The station whose land this spot is on. | none | not tested | |
| `StationsApi.of(PlayerId player)` | `api.stations().of(player)` | Stations the player owns or is a member of. | none | not tested | |
| `StationsApi.gravityGenerators(String station)` | `api.stations().gravityGenerators(station)` | Loaded generators belonging to an open station, by block position (`Gravity.OFF`/`UNPOWERED`/`UNAVAILABLE`/`RUNNING`). | none | not tested | |
| `StationsApi.hasGeneratorWeight(Spot feet)` | `api.stations().hasGeneratorWeight(feet)` | Whether a running generator covers a known closed room at these feet; does not start a search. | none | not tested | |
| `StationsApi.switchGravity(PlayerId actor, Spot block, boolean on)` | `api.stations().switchGravity(actor, block, true)` | Sets the loaded block as the station owner or a recorded trusted member; switches gravity on/off (`StationGravity.switchAt`). | none | not tested | |
| `StationsApi.linkChoices(PlayerId actor, String station)` | `api.stations().linkChoices(actor, station)` | Bodies an open station can follow, nearest first (never a star). | none | not tested | |
| `StationsApi.previewLink(PlayerId actor, String station, String body)` | `api.stations().previewLink(actor, station, body)` | What the station would have if it followed this body (off the calling thread). | none | not tested | |
| `StationsApi.follow(PlayerId actor, String station, String body)` | `api.stations().follow(actor, station, body)` | Changes what the station follows; refused during a hit and in the day before an announced one. | none | not tested | |
| `LaunchBasesApi.list()` | `api.launchBases().list()` | The launch bases. | none | not tested | |
| `LaunchBasesApi.place(PlayerId actor)` | `api.launchBases().place(actor)` | Places a base in front of the actor (needs the `launchbase` permission). | none | not tested | |
| `LaunchBasesApi.remove(PlayerId actor, boolean confirmed)` | `api.launchBases().remove(actor, false)` | Without confirmed: only checks and answers ASK. With confirmed: removes. | none | not tested | |
| `GhostsApi.isGhost(PlayerId player)` | `api.ghosts().isGhost(player)` | Whether a player is a ghost; any thread. | none | not tested | |
| `GhostsApi.revive(PlayerId player)` | `api.ghosts().revive(player)` | Brings a ghost back to life; `REVIVED`/`NOT_A_GHOST`/`NOT_ONLINE`. | none | not tested | |
| `RealmsApi.of(PlayerId player)` | `api.realms().of(player)` | The id of the player's hidden layer, or the own-land realm they stand in, if any. | none | not tested | |
| `RealmsApi.enter(PlayerId player, String realm)` | `api.realms().enter(player, realm)` | Enters a hidden layer or starts a trip to a realm with its own world; `Entered.OK`/`UNKNOWN`/`CLOSED`/`NOT_ONLINE`/`OTHER_WORLD`/`ALREADY`/`REFUSED`/`INSIDE`/`WATCHING`. | none | not tested | |
| `RealmsApi.leave(PlayerId player)` | `api.realms().leave(player)` | Leaves the current layer or starts a return trip from own land; false if neither could be done. | none | not tested | |
| `RealmsApi.watch(PlayerId player, String realm)` | `api.realms().watch(player, realm)` | Lets the player watch a hidden layer from outside; no right is asked. | none | not tested | |
| `RealmsApi.unwatch(PlayerId player)` | `api.realms().unwatch(player)` | Stops watching; false if watching no realm. | none | not tested | |
| `RealmsApi.watching(PlayerId player)` | `api.realms().watching(player)` | The id of the realm the player watches; empty for one who watches none. | none | not tested | |
| `RoomsApi.at(Spot spot)` | `api.rooms().at(spot)` | What the rooms say about a spot; call only on the spot's world thread. | none | not tested | |
| `RoomsApi.switchMachine(PlayerId player, Spot machine, boolean on)` | `api.rooms().switchMachine(p, m, true)` | Switches an Air Maker with the player's rights; any thread. | none | not tested | |

### 6.5 Link services offered through ControlCore's links (functional interfaces)

| Interface | Method | How a mod offers it | Expected result (from the code) | Automatic test | Test server result | In-game result |
|-----------|--------|---------------------|---------------------------------|----------------|--------------------|----------------|
| `AirTight` | `Tightness holdsAir(String block)` | `context.offer(AirTight.class, priority, block -> ...)` | Whether a block holds air (YES/NO/BY_SHAPE); one no is enough; on failure our list + shape decide. | `ControlCoreAirServicesTest.withoutOtherModsThereIsNoAnswer` | not tested | |
| `AirMaker` | `Optional<Integer> airLimit(String world, Cell machine)` | `context.offer(AirMaker.class, priority, (world, cell) -> ...)` | Air blocks a mod's machine can fill now (max 32768; 0 = off; empty = not yours); block file needs `"MultiversalTaleAirMaker": { "RunByMod": true }`. | `ControlCoreAirServicesTest.theModThatRunsTheMachineAnswersForIt` | not tested | |
| `DangerSource` | `double strength(String danger, PlayerId player, Spot spot)` | `context.offer(DangerSource.class, priority, (danger, player, spot) -> ...)` | How strong a danger is at a spot (0–1; answers summed to 1 max); asked every second on the player's world thread. | `ControlCoreDangerSourcesTest.aSourceThatIsSlowFiveTimesInARowIsNotAskedAnyMoreAndTheOthersAre` | not tested | |
| `ProgressSource` | `Optional<Boolean> reached(PlayerId player, String name)` | `context.offer(ProgressSource.class, priority, (player, name) -> ...)` | Whether a zone's `until` condition is met for a player; one yes is enough. | `ControlCoreProgressSourcesTest.oneYesIsEnoughAndNobodyKnowingIsNoAnswer` | not tested | |
| `DangerRating` | `Optional<Rating> rating(PlayerId player, String danger)` | `context.offer(DangerRating.class, priority, ...)` | Immune/resistant/normal/weaker/stronger; first source with something to say wins. | `ControlCoreDangerRatingsTest.theFirstWithSomethingToSayCountsAndOtherwiseItIsNormal` | not tested | |
| `DangerRating` | `default void exposed(PlayerId player, String danger, double strength)` | (default method on `DangerRating`) | Called each second right after `rating` said STRONGER, while the danger reaches the player. | none | not tested | |
| `GroupSource` | `Set<PlayerId> membersWith(PlayerId player)` | `context.offer(GroupSource.class, priority, player -> ...)` | Who is in a group with the player (hear emergency calls with position). | `ControlCoreSmallLinksTest.theMembersOfEveryModsGroupsAreTakenTogetherOnce` | not tested | |
| `CanMove` | `boolean canMove(PlayerId player)` | `context.offer(CanMove.class, priority, player -> ...)` | Whether a floating player can still move themselves (a yes means not stranded). | `ControlCoreSmallLinksTest.oneModThatSaysTheyCanMoveIsEnough` | not tested | |
| `SeasonCalendar` | `List<CalendarSeason> seasons()` | `context.offer(SeasonCalendar.class, priority, () -> ...)` | Every season of one year in order; decides the season in the main world; empty hands seasons back. | `ControlCoreWrittenCalendarTest.theFirstOfTwoAlwaysWinsAndOneWarningSaysSo` | not tested | |

### 6.6 Supporting API types

| Type | Member | Expected result (from the code) | Automatic test | Test server result | In-game result |
|------|--------|---------------------------------|----------------|--------------------|----------------|
| `SkyEventHandle extends Subscription` | `Result<Void> start(String world)` | Starts the mod's own event in a world (no player, no permission; refused while admins' sky events or this event are off). | none | not tested | |
| `SkyEventHandle extends Subscription` | `Result<Void> stop(String world)` | Ends the mod's own event in a world. | none | not tested | |
| `MultiversalTaleApiProvider` | `static MultiversalTaleApi get()` | The running API; throws if not registered. | none | not tested | |
| `MultiversalTaleApiProvider` | `static Optional<MultiversalTaleApi> find()` | Empty if not registered. | none | not tested | |
| `MultiversalTaleApiProvider` | `static void register(MultiversalTaleApi api)` | Internal: called by this mod at the end of `setup()`. | none | not tested | |
| `MultiversalTaleApiProvider` | `static void unregister(MultiversalTaleApi api)` | Internal: called by this mod at shutdown. | none | not tested | |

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

- Server settings: `multiversaltale:drift-drag`, `multiversaltale:sky-events`, `multiversaltale:my-sky-notices`, `multiversaltale:seasons`, `multiversaltale:season-crops`, `multiversaltale:sky-notices`, `multiversaltale:call-reach`, `multiversaltale:call-wait`, `multiversaltale:travel-in-fights`, `multiversaltale:survivor-wait`, `multiversaltale:safe-return`, `multiversaltale:station-hits`, `multiversaltale:room-size`, `multiversaltale:room-reach`, `multiversaltale:room-speed`, `multiversaltale:leaky-blocks`, `multiversaltale:micro-planet-air`, `multiversaltale:realms-dead`, `multiversaltale:example-realm`, `multiversaltale:weather-<kind>` (addon), `multiversaltale:event-<event>` (addon).
- Blocks/items: `MT_Air_Maker` (`none`).
- UI controls (gravity page): `#SwitchOn`, `#SwitchOff`, `#Power`, `#Room` — all `none` (no test exercises GravityPage).
- Guide pages: none fully blank (each cites `ControlCoreGuideTest.*` methods read from the test file).
- Public API (`none`): `apiVersion()`; `SuitsApi.register`; `ZonesApi.register` (and `problems()`); `WorldsApi` (`at`, `bodies`, `dangers`); `SpaceApi` (all 7); `StationsApi` (all including new `gravityGenerators`, `hasGeneratorWeight`, `switchGravity`); `LaunchBasesApi` (all 3); `GhostsApi` (both); `RealmsApi` (all including new `watch`, `unwatch`, `watching`); `RoomsApi` (both); `DangerRating.exposed` (default method); `SkyEventHandle` (both); all `MultiversalTaleApiProvider` members.

Every command row and every non-gravity UI control row cites at least one specific `TestClass.method` I read from `src\test`. All "Test server result" values are `not tested` and all "In-game result" cells are empty (no server was run, per constraints).

### Broken / unreachable (with file:line)

None found after correction:
- `AirMakerPage` IS wired: `HytaleAirMakers.java:54-59` calls `OpenCustomUIInteraction.registerBlockEntityCustomPage(plugin, AirMakerPage.class, PAGE, ...)` which builds `new AirMakerPage(player, rules.open(...))` (PAGE = `MultiversalTale_AirMaker`, line 26). The `MT_Air_Maker.json` item interaction (`Server\Item\Items\MultiversalTale\MT_Air_Maker.json`, lines 24–27) opens that same page id, so clicking the Air Maker reaches the Air Maker page. Not broken — my earlier claim to the contrary was based on the wrong checkout.
- `GravityPage` IS wired: `HytaleGravity.java:156-162` calls `registerBlockEntityCustomPage(plugin, GravityPage.class, "MultiversalTale_GravityGenerator", ...)` which builds `new GravityPage(player, at, rules, ...)`. The `MT_Gravity_Generator.json` item interaction (lines 24–27) opens `MultiversalTale_GravityGenerator`. Reachable while near the generator (`GravityPage.near` requires distance² ≤ 64).
- `PlacesPage` wired: `HytalePlacesDisplay.java:39` (`new PlacesPage(...)`), reached from `PlacesModule.openPage`.
- `SpacePage` wired: `HytaleSpaceDisplay.java:39` (`new SpacePage(...)`), reached from `SpaceModule.open`.

### Anything I could not cover

- I did not run Gradle or the Hytale server, so no test was executed and no in-game result exists (all `not tested` / empty, per the constraints).
- I did not run `graphify` (navigated by direct file reads); nothing else of graphify was run.
- I read test method names from the test files but did not read every test method body; citations are method-name matches.
- The shipped place sheets, sky files, models, biomes, world structures, status effects, and language files under `src\main\resources` were not enumerated row-by-row (not a requested group).
- The full permission node (`<basePermission>.launchbase`) depends on Hytale's `plugin.getBasePermission()` at runtime, which I could not read without running the server.
