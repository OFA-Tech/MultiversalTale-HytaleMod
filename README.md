# Hytale Mod Template

A template for Hytale server mods (plugins) with a layered architecture: your features are plain Java,
and everything that touches Hytale, or another mod, lives in one translation module per system. When
Hytale or a mod you integrate with changes, you fix one folder.

- Hytale server **0.8.3** (`>=0.8.0 <0.9.0`), Java 25, Gradle 9.8.1
- Build tooling: [`com.azuredoom.hytale-tools`](https://github.com/AzureDoom/Hytale-Gradle-Plugin), the
  same plugin as the community [plugin-template](https://github.com/HytaleModding/plugin-template)
- Commands, event handlers, modules and tasks register themselves (`@AutoService`) and get their
  dependencies through their constructor
- A public API other mods can compile against, and an example integration with PlaceholderAPI
- Architecture rules checked by ArchUnit on every build

## Quick start

1. Install JDK 25 and make sure `JAVA_HOME` points to it.
2. Rename the template (see [docs/rename-guide.md](docs/rename-guide.md)): `gradle.properties` and the
   Java package.
3. Build and run:

```bash
./gradlew build                  # compile, test, architecture rules, jar in build/libs
./gradlew runServer              # local dev server with this mod (and its vineMod dependencies)
./gradlew runServer -Ddebug=true -Dhotswap=true   # debugger + hot swap (JetBrains Runtime recommended)
./gradlew setupHytaleDev         # decompiled server sources and assets for your IDE
./gradlew hytaleDoctor           # show resolved versions and paths
./gradlew updatePluginManifest   # regenerate src/main/resources/manifest.json from gradle.properties
./gradlew spotlessApply          # format the code
```

First run:

1. `runServer` asks you to sign in to Hytale (device code in the console) to download the server
   assets once; they are cached in `~/.gradle/caches/hytale-assets/`. To use the assets of your
   installed game instead, pass `-PhytaleHomeOverride=<path to Assets.zip>` (on Windows:
   `%APPDATA%\Hytale\install\release\package\game\latest\Assets.zip`).
2. In the server console, run `/auth login browser` so game clients can join. Credentials are saved.
3. Join `localhost` with the game client. Run `/op add <your name>` in the console to use
   permission-protected commands such as `/greet`.

## Layout

```
src/main/java/net/ofatech/hytaletemplate/
├── Main.java            entry point Hytale loads; only delegates to ModRuntime
├── api/                 what other mods use (interfaces)
├── domain/              models, Result/Error, events and ports (interfaces for everything external)
├── application/         your features: commands, event handlers, modules, tasks; the runtime
└── infrastructure/
    ├── system/          JDK implementations (clock)
    ├── persistence/     storage (player data as JSON)
    └── platforms/
        ├── hytale/          Hytale → our ports   (the only place that knows Hytale)
        └── placeholderapi/  PlaceholderAPI ↔ our ports
```

## Writing a feature

```java
@AutoService(ModCommand.class)
public final class GreetCommand implements ModCommand {

    private final GreetingService greetings;

    public GreetCommand(GreetingService greetings) { // injected
        this.greetings = greetings;
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("greet").arg("player", ArgType.STRING, "Who to greet").requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        return greetings.greet(context.sender().player().orElseThrow(), context.string("player"))
                .map(greeting -> Reply.of("You greeted " + greeting.target().name() + "."));
    }
}
```

No list to edit and no Hytale import. See [docs/components.md](docs/components.md).

## Documentation

| Document | Contents |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Layers, rules, lifecycle, why |
| [docs/components.md](docs/components.md) | Commands, event handlers, modules, tasks, injection |
| [docs/platforms.md](docs/platforms.md) | Translating new Hytale features; integrating another mod |
| [docs/api.md](docs/api.md) | Using this mod's API from another mod; publishing |
| [docs/examples.md](docs/examples.md) | The example features shipped with the template |
| [docs/rename-guide.md](docs/rename-guide.md) | Turning the template into your mod |
| [docs/IMPROVEMENT-PLAN.md](docs/IMPROVEMENT-PLAN.md) | The plan this structure came from |

## Releasing

1. Set `version` in `gradle.properties` and run `./gradlew updatePluginManifest`.
2. Add a `## X.Y.Z` section to `CHANGELOG.md`; it becomes the release notes.
3. Push the tag `vX.Y.Z`.

`.github/workflows/release.yml` checks that the tag matches the version, builds with `-Pstrict`,
publishes the jar, sources and javadoc to GitHub Packages, and attaches the mod jar to a GitHub
Release. Versions below 1.0.0 are marked as pre-releases.

## License

MIT, see [LICENSE](LICENSE).
