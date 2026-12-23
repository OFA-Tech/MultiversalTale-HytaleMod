# Examples shipped with the template

Each one shows one kind of component. Delete what you do not need; `ModRuntimeTest` and the
architecture tests tell you if something still depends on it.

| File | Kind | What it shows |
|---|---|---|
| `application/greeting/GreetingService.java` | service + API | `Result` errors, events, ports, capabilities, `@AutoService(GreetingApi.class)` |
| `application/greeting/GreetCommand.java` | `ModCommand` | `/greet <player>`: argument, permission, player-only, `Result` → reply |
| `application/greeting/WelcomeOnJoin.java` | `ModEventHandler` | welcome message on `PlayerJoined`, controlled by `Settings.json` |
| `application/placeholders/PlaceholdersModule.java` | `FeatureModule` | checks a capability in `start()` |
| `application/persistence/PlayerDataFlushTask.java` | `ModTask` | saves player data every 5 minutes and at shutdown |
| `application/runtime/TemplateApiService.java` | API entry | implements `TemplateApi` from the services |
| `infrastructure/platforms/placeholderapi/` | `ModPlatform` | inbound `Placeholders`, outbound `%hytaletemplate_*%` |

## Trying it

1. `./gradlew runServer`. The first time, run `/auth login browser` in the server console so game
   clients can join (credentials are saved), then join `localhost`.
2. You get `Welcome to the server, <name>!`.
3. `/greet` needs its permission: run `/op add <name>` in the console, or grant it with `/perm`.
4. With a second player online: `/greet <name>`. An unknown name or your own name gives a red error;
   without a name Hytale shows the command usage.
5. `Settings.json` in the mod's data folder controls the texts. On a server that is
   `mods/<Group>_<Name>/Settings.json`; during `runServer` it is `src/main/resources/Settings.json`
   (git-ignored, see [architecture.md](architecture.md#data-folder-in-development)). It is created
   with the defaults on first start:

```json
{
  "WelcomeEnabled": true,
  "WelcomeMessage": "Welcome to the server, {player}!",
  "GreetingFormat": "{sender} says hello to you, {target}!"
}
```

The permission node for `/greet` is the plugin's base permission plus `.greet`. Player data
(`players.json`, next to `Settings.json`) is written every 5 minutes when something changed, and at
shutdown.
