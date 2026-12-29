# For mod authors

The full guide is [docs/api.md](https://github.com/OFA-Tech/MultiversalTale-HytaleMod/blob/feature/multiversaltale-setup/docs/api.md).

## Quick start

1. Build this mod and run `./gradlew publishToMavenLocal`. There is no release yet.
2. Add `compileOnly("net.ofatech:multiversaltale:0.1.0")` to your build.
3. Name `OFATech:MultiversalTale` in your manifest, as a dependency or an optional one.
4. Use the API:

```java
MultiversalTaleApi.find().ifPresent(api -> api.events().subscribe(PlayerJoined.class, event -> {}));
```

## What the API gives

| Call | Use |
|---|---|
| `get()` | `MultiversalTaleApi` |
| `rooms()` | `RoomsApi` |
| `sky()` | `SkyApi` |
| `dangers()` | `DangersApi` |
| `suits()` | `SuitsApi` |
| `zones()` | `ZonesApi` |
| `places()` | `PlacesApi` |
| `worlds()` | `WorldsApi` |
| `space()` | `SpaceApi` |
| `stations()` | `StationsApi` |
| `ghosts()` | `GhostsApi` |
| `realms()` | `RealmsApi` |
| `events()` | Listen to what happens |

## Events

`DangerEnded`, `DangerStarted`, `DayStarted`, `Drifting`, `EmergencyCalled`, `GaveUp`, `GhostEntering`, `GhostLeft`, `MoonPhaseChanged`, `NightStarted`, `PassedOut`, `PlaceChanged`, `PlaceEntered`, `PlaceEntering`, `PlaceLeft`, `PlayerJoined`, `PlayerLeft`, `RealmEntering`, `RealmLeft`, `Rescued`, `RoomEmptied`, `RoomFilled`, `RoomOpened`, `SeasonChanged`, `SkyEventEnded`, `SkyEventStarted`, `StationClosed`, `StationCreated`, `StationTransferred`, `WeatherStruck`, `WorldWeatherChanged`

## What your mod can offer

`AirMaker`, `AirTight`, `CanMove`, `DangerRating`, `DangerSource`, `GroupSource`, `ProgressSource`, `SeasonCalendar`

## Rules

- Your ids start with your mod's id. `multiversaltale` is ours and is refused.
- Answer fast. A slow or failing service is left alone for a while or switched off.

`launchBases()` lists, places and removes launch bases, with the same checks as the command.

## Your own blocks and items

A content pack can put our `MT_EnterRealm {"Realm": id}` interaction on its own block or item to enter an own-land realm,
and `MT_LeaveRealm` on its own block or item to leave it and go home exactly as `/realm leave` does.

The realm's sheet must say `"realm": { "portal": true }`. The portal replaces the travel permission and does not require
`playersMayEnter`. Unknown realms, realms without their own land, and sheets without `portal: true` are refused with a
message. The full rules are in [docs/api.md](../docs/api.md) under Realm portals and leave blocks.

## Another universe

A sheet with `"place": false` and `"universe": true` is another universe. Its `counterparts` repeat places of ours. It
shows only to admins, while the server setting "Other universes" is on.

`PlacesApi` reads the pairs: `universeOf(place)`, `counterpart(place, universe)` and `sourceOf(counterpart)` are empty
while the setting is off. To send a player there, pass the counterpart's id to `travel(player, id)`; it runs the same
checks as the Places page.

```json
{
  "id": "mypack:else", "name": "mypack.else", "place": false, "universe": true,
  "counterparts": [
    { "of": "multiversaltale:mars", "id": "mypack:red", "name": "mypack.red", "in": "mypack:else",
      "eternal": "night" }
  ]
}
```

- A counterpart needs `of`, `id`, `name` and `in`. `in` must lead up to the universe.
- It copies the source's terrain, sky, weather and numbers, with their sources. It does not copy the orbit, arrival
  spot, rights, realm rules, other mods' fields or anything built there.
- It may set `eternal`, `planetWeather`, `world.terrain` and `world.weather`. A list replaces the whole list.
- `sourceUniverse` names the universe the sources are in. Without it they are in the usual one. A counterpart cannot be
  the source of another.
- When its world is first made, the values are saved in the `frozen` folder next to the server's place files, and they
  no longer follow the source. Delete that file to take today's values. The server's own file still applies on top.

## Colours of planets and moons

Their pictures are pure grey (red, green and blue equal), and the model says which of Hytale's colour ramps paints them.
To change one, put a file of the same name in your pack's `Server/Models/MultiversalTale/`, a copy of ours (for Mars:
`MT_Body_Mars.json`, and `MT_Blocky_Mars.json` for the blocky style), with another `GradientSet` and `GradientId`.
A second colour, such as the Earth's land, is under `DefaultAttachments`. Not tried in game.
