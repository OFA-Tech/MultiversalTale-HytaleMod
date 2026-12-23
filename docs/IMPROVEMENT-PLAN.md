# Hytale Template Improvement Plan

> This is the plan the current structure came from, kept as a record. For how the template works
> today, read [architecture.md](architecture.md); the sections after "Status" are the original plan
> and are not updated.

## Status (2026-10-18): implemented

All six phases are done. `./gradlew build -Pstrict` passes with 38 tests, including the ArchUnit
rules. `runServer` on Hytale 0.7.2 loads and enables `OFATech:HytaleTemplate` with no server-version
warning, and the welcome message and `/greet` were checked in game.

Not done yet:

- PlaceholderAPI integration run against the real mod (only exercised with test mod platforms).
- Release workflow: `.github/workflows/release.yml` is commented out until the first release.
- Unit tests for the Hytale translators (needs the server jar on the test classpath).

Where the implementation differs from the plan below:

- **Discovery:** `ComponentIndex` reads `META-INF/services` itself instead of using `ServiceLoader`,
  because `ServiceLoader` requires a public no-arg constructor, which constructor injection rules out.
- **Hytale imports:** `com.hypixel..` is allowed in every `infrastructure.platforms..` folder, not
  only `hytale/`. Mod platforms need Hytale types such as `PlayerRef` to call other mods' APIs.
- **`-Werror`:** only with `-Pstrict`, which CI uses. Incremental builds re-read `@AutoService`
  classes from bytecode, where `@SuppressWarnings("rawtypes")` is lost.
- **Player data:** stored as a JSON file (`JsonPlayerDataStore`, Gson provided by the server)
  instead of an ECS component. Ports that nothing uses yet were left out: `Worlds`, `FileSystem`.
- **`withConfig`:** it is `protected final`, so `HytaleSettingsProvider` uses the public `Config`
  constructor instead and `Main` stays a pure shim.
- **Server jar:** not on the test classpath. Hytale translators are verified with `runServer`, not
  unit tests.
- **Dev data folder:** `runServer` links it to `src/main/resources`, so runtime files are
  git-ignored and excluded from the jar.
- **Gradle:** upgraded from 9.5.1 to 9.8.1 after the move; the build runs with no deprecation
  warnings.
- **Component builder method:** `CommandSpec.playerOnly()` was renamed `requirePlayer()`, because it
  clashed with the record accessor.
- **Ports:** game events reach the bus through `Platform.connect(EventPublisher)` instead of a
  `GameEvents` port; a `Messenger` port was added; `WorldId`, `Position`, `Worlds`, `HytaleWorlds`
  and `HytalePlayerData` were not needed. `VaultUnlocked` stays a sketch in `docs/platforms.md`.
- **Tests:** the "container resolves" test is `ModRuntimeTest`; API lifecycle and event tests live
  there too instead of a separate `test/api/` folder.

Goal: update the template to the current Hytale toolchain (upstream
[HytaleModding/plugin-template](https://github.com/HytaleModding/plugin-template), docs at
[hytalemodding.dev](https://hytalemodding.dev/en/docs), server **0.7.2**) and restructure it with the
architecture rules of `ProjectTemplate-WebApi`, adapted to idiomatic Java. Every external system
(Hytale itself, other mods) is reached only through a translation module in
`infrastructure/platforms/`, so a Hytale or mod update only touches that module. Commands, event
handlers, modules, tasks and mod platforms are discovered and wired automatically.

## Decisions

| Topic | Decision |
|---|---|
| Gradle plugin | Replace ScaffoldIt with AzureDoom `com.azuredoom.hytale-tools` **1.0.51** |
| Target | Hytale server **0.7.2** (`>=0.7.2 <0.8.0`), Java 25, Gradle 9.5.1 |
| Layout | One Gradle project, single source set `src/main`; layer boundaries enforced by ArchUnit tests |
| Taken from WebApi | `Result`/`Error`, ports for every outside dependency, constructor injection, architecture tests, "container resolves" test |
| Not taken | CQRS dispatcher/behaviors, ADR folder, zero-comments rule |
| Auto-registration | Kept (successor of `IModCommand`/`IModEvent`): `@AutoService` compile-time index + `ServiceLoader` + small constructor injector. Replaces the runtime classpath scanner |
| Discoverable types | `ModCommand`, `ModEventHandler<E>`, `FeatureModule`, `ModTask`, `ModPlatform` |
| Old helpers | Keep only what new code uses; delete the rest and `ModComponentScanner` |
| Style | Java-idiomatic (no `I` prefix, no `_fields`), enforced by tooling |
| Entry point | `Main.java` in the root package; a shim that extends `JavaPlugin` and delegates to plain-Java `ModRuntime` |
| Translations | `infrastructure/platforms/<system>/`: `hytale/` (required host) and one folder per other mod (optional) |
| Public API | Interfaces in `api`, implemented directly by application services; no Hytale types, no duplicated models |
| API publishing | Plugin jar + sources + javadoc to GitHub Packages and attached to GitHub Releases on tags |

## Architecture

### Layers

```
api             what other mods call       interfaces only, implemented by application
application     our features               commands, handlers, modules, tasks; only domain ports
  └── runtime/  ModRuntime, discovery, injector
domain          our vocabulary             models, Result/Error, events, ports (interfaces)
infrastructure  translations of the outside world into domain ports
  ├── system          JDK → ports (clock, filesystem)
  ├── persistence     storage → ports
  └── platforms/
      ├── hytale/     Hytale → ports   (only place com.hypixel exists)
      └── <mod>/      other mod ↔ ports (only place that mod exists)
```

### Folder structure

```
src/
├── main/java/net/ofatech/hytaletemplate/
│   ├── Main.java                         shim (manifest Main)
│   ├── api/
│   │   ├── TemplateApi.java              static get() / find() / apiVersion()
│   │   ├── GreetingApi.java              implemented by GreetingService
│   │   └── TemplateEvents.java           subscribe(type, listener)
│   ├── domain/
│   │   ├── result/   Result, Error, ErrorType
│   │   ├── model/    PlayerId, PlayerInfo, WorldId, Position, ModSettings, Greeting
│   │   ├── event/    game:  PlayerJoined, PlayerLeft, ...     (translated from Hytale)
│   │   │             ours:  GreetingSending (cancellable), GreetingSent
│   │   ├── guard/    Guard, DomainException
│   │   └── ports/
│   │       ├── platform/   Platform (host: binds all game ports), ModPlatform, CapabilityBinder, Capabilities
│   │       ├── game/       Players, Worlds, Permissions, Scheduler, PlayerData
│   │       ├── command/    CommandSpec, ArgSpec, CommandContext, CommandRegistrar, Reply
│   │       ├── event/      GameEvents, EventPublisher
│   │       ├── mods/       ModLookup
│   │       ├── capability/ Placeholders, Economy   (named by capability, never by mod)
│   │       ├── config/     SettingsProvider
│   │       └── system/     Clock, FileSystem, Log
│   ├── application/
│   │   ├── runtime/
│   │   │   ├── ModRuntime.java           setup/start/shutdown
│   │   │   ├── ComponentIndex.java       ServiceLoader over our META-INF/services
│   │   │   └── Injector.java             constructor injection, singletons, cycle detection
│   │   ├── component/                    the discoverable contracts
│   │   │   ├── ModCommand.java           spec() + execute(ctx) → Result<Reply>
│   │   │   ├── ModEventHandler.java      eventType() + handle(event)
│   │   │   ├── FeatureModule.java        isEnabled/setup/start/shutdown for larger features
│   │   │   └── ModTask.java              schedule() + run()
│   │   ├── greeting/                     one feature = one folder
│   │   │   ├── GreetingService.java      implements GreetingApi, returns Result
│   │   │   ├── GreetCommand.java         @AutoService(ModCommand.class)
│   │   │   └── WelcomeOnJoin.java        @AutoService(ModEventHandler.class), PlayerJoined
│   │   ├── placeholders/
│   │   │   └── PlaceholdersModule.java   @AutoService(FeatureModule.class), on only if capability exists
│   │   └── event/DomainEventBus.java     implements TemplateEvents + EventPublisher
│   └── infrastructure/
│       ├── system/       SystemClock, NioFileSystem
│       ├── persistence/  JsonFileStore          (only if a feature needs it)
│       └── platforms/
│           ├── hytale/                       required host
│           │   ├── HytalePlatform.java       implements Platform, binds the Hytale adapters as ports
│           │   ├── command/  HytaleCommandRegistrar   CommandSpec → AbstractCommand
│           │   ├── event/    HytaleGameEvents         PlayerReadyEvent → PlayerJoined, ...
│           │   ├── player/   HytalePlayers, HytalePermissions
│           │   ├── world/    HytaleWorlds, HytaleScheduler
│           │   ├── data/     HytalePlayerData         generic ECS-backed storage
│           │   ├── config/   HytaleSettingsProvider   BuilderCodec config → ModSettings
│           │   ├── mods/     HytaleModLookup          PluginManager → ModLookup
│           │   └── mapping/  Messages, Ids            Reply/Error ↔ Message, UUID/Ref ↔ PlayerId
│           ├── placeholderapi/               optional mod
│           │   ├── PlaceholderApiPlatform.java   @AutoService(ModPlatform.class), "HelpChat:PlaceholderAPI"
│           │   ├── PlaceholderApiResolver.java   their API → our Placeholders   (inbound)
│           │   └── GreetingExpansion.java        our GreetingApi → their system (outbound)
│           └── vaultunlocked/                optional mod (docs-only example)
│               ├── VaultUnlockedPlatform.java    @AutoService(ModPlatform.class)
│               └── VaultEconomy.java             their API → our Economy
├── main/resources/   manifest.json (generated), icon, asset pack
│                     (META-INF/services/* generated by javac, never hand-written)
└── test/java/net/ofatech/hytaletemplate/
    ├── architecture/   ArchUnit layer, platform and registration rules
    ├── domain/         Result/Error
    ├── application/    features, ModRuntime, Injector, ComponentResolutionTest (fake ports)
    ├── api/            TemplateApi lifecycle, events
    └── infrastructure/platforms/hytale/   translator tests (if server jar on test classpath)
```

### Writing a feature

```java
@AutoService(ModCommand.class)
public final class GreetCommand implements ModCommand {
    private final GreetingService greetings;

    public GreetCommand(GreetingService greetings) {          // injected automatically
        this.greetings = greetings;
    }

    @Override public CommandSpec spec() {
        return CommandSpec.named("greet").arg("name", ArgType.STRING).permission("greet");
    }

    @Override public Result<Reply> execute(CommandContext ctx) {
        return greetings.greet(ctx.sender(), ctx.arg("name")).map(Reply::of);
    }
}

@AutoService(ModEventHandler.class)
public final class WelcomeOnJoin implements ModEventHandler<PlayerJoined> {
    public WelcomeOnJoin(GreetingService greetings) { ... }
    @Override public Class<PlayerJoined> eventType() { return PlayerJoined.class; }
    @Override public void handle(PlayerJoined event) { ... }
}
```

Adding a command, handler, module or task = write the class + `@AutoService(...)`. No list to edit.

### Discovery and injection

- **Index:** Google AutoService (`annotationProcessor`) writes `META-INF/services/<interface>` at
  compile time. `ComponentIndex` reads it with `ServiceLoader.load(type, ourClassLoader).stream()`
  and keeps only providers whose class loader is ours (ignores other plugins' files). `stream()`
  gives the class without instantiating it, so the injector builds it.
- **Injector** (`application/runtime`, plain Java, ~150 lines):
  - single public constructor per class; parameters resolved by type;
  - ports are bound explicitly by `HytalePlatform` (`Players`, `Clock`, `CommandRegistrar`, ...);
  - our concrete classes (`GreetingService`, ...) are created on demand as singletons;
  - `api` interfaces are bound to their single implementation (`GreetingApi` → `GreetingService`);
  - cycles and missing bindings fail with the full dependency path in the message.
- **Failures:** a component that cannot be built is logged with its class and path; `setup()` fails
  fast so the problem is visible in the server log. `ComponentResolutionTest` builds every indexed
  component against fake ports, so this is caught by `./gradlew build` first.

### Entry point

```java
package net.ofatech.hytaletemplate;

public final class Main extends JavaPlugin {
    private final ModRuntime runtime;

    public Main(JavaPluginInit init) {
        super(init);
        runtime = new ModRuntime(new HytalePlatform(this), Main.class.getClassLoader());
    }

    @Override protected void setup()    { runtime.setup(); }
    @Override protected void start()    { runtime.start(); }
    @Override protected void shutdown() { runtime.shutdown(); }
}
```

`Main` must extend `JavaPlugin` because the Hytale loader instantiates the manifest `Main` class with a
`JavaPluginInit`. It contains no logic, config or registration.

### Lifecycle

```
Main(init)  → new HytalePlatform(this); new ModRuntime(platform, classLoader)
setup()     → platform binds ports into the Injector
              → index: build every ModCommand → CommandRegistrar
                       build every ModEventHandler → GameEvents / DomainEventBus
                       build every enabled FeatureModule → setup(ctx)
              → TemplateApi set
start()     → for each indexed ModPlatform: ModLookup says mod loaded? → bind capabilities (isolated)
              → FeatureModule.start(ctx); optional ones check ctx.capabilities()
              → schedule every ModTask through Scheduler
shutdown()  → tasks cancelled, modules shut down, mod platforms released, TemplateApi cleared
```

Mod platforms bind in `start()` because the other mods have finished their own `setup()` by then;
`manifest_opt_dependencies` guarantees they load first.

### Example flows

- **Command:** `GreetCommand` declares name, args, permission and a handler that calls
  `GreetingService`. The runtime registers it through `CommandRegistrar`; `HytaleCommandRegistrar`
  turns any `CommandSpec` into an `AbstractCommand` (args → `ArgTypes`, permission →
  `requirePermission`, `Reply`/`Error` → `Message`).
- **Game event:** `HytaleGameEvents` listens to `PlayerReadyEvent` and publishes `PlayerJoined`;
  `WelcomeOnJoin` handles `PlayerJoined` and never sees Hytale.
- **Mod capability:** `PlaceholdersModule` asks `ctx.capabilities().find(Placeholders.class)`; if
  PlaceholderAPI is installed, `PlaceholderApiPlatform` bound `PlaceholderApiResolver` to it.

### Rules (ArchUnit, run on every `./gradlew build`)

1. `domain` depends on nothing.
2. `api` depends on `domain` only.
3. `application` depends on `domain` and `api` only.
4. `infrastructure.system` depends on `domain` only.
5. `com.hypixel..` is imported only in `infrastructure.platforms.hytale..` and `Main`.
6. A mod's packages are imported only in `infrastructure.platforms.<thatmod>..`.
7. `ModPlatform` descriptors import no foreign classes; foreign code is loaded only after the presence
   check. `NoClassDefFoundError` / `LinkageError` are caught and logged; that capability stays empty;
   one failing mod platform never affects others.
8. Features reach mods only through `Capabilities`; capability ports are named by capability.
9. `Main` only extends `JavaPlugin` and delegates to `ModRuntime`.
10. Every concrete `ModCommand`, `ModEventHandler`, `FeatureModule`, `ModTask` and `ModPlatform` is
    annotated `@AutoService(<that interface>)` (otherwise it would silently never register), and has
    exactly one public constructor.
11. Expected failures are `Result`, never exceptions. `Error(code, description, ErrorType)`, codes like
    `"Greeting.EmptyName"`.
12. Concrete classes `final` unless designed for extension; data carriers are `record`s; no mutable
    static state outside `TemplateApi`.
13. Exception: per-tick ECS systems may live in `platforms/hytale/` for performance; each one is
    listed in `docs/architecture.md`.

### Public API for other mods

- `TemplateApi.get()` (throws if not ready) / `find()` (Optional) / `apiVersion()`; set at the end of
  `setup()`, cleared in `shutdown()`.
- Returns interfaces (`GreetingApi`, `TemplateEvents`) implemented directly by application classes
  (resolved from the injector). Signatures use `domain` types (`Result`, `Error`, records): they are
  part of the public contract.
- Events for other mods go through our `TemplateEvents` bus (Hytale-free):
  `TemplateApi.get().events().subscribe(GreetingSending.class, e -> e.cancel())`.
- ECS components stay internal; capabilities are exposed as API methods (e.g.
  `GreetingApi.hasBeenGreeted(PlayerId)`).
- All public `api` types (and the `domain` types they expose) have Javadoc and follow semver.
- Consumers: `compileOnly("<group>:<mod_id>:<version>")` and manifest
  `Dependencies: { "<manifest_group>:<mod_id>": ">=x.y.z" }`.

### Gradle per mod platform

- Other mod's jar as `compileOnly` (never shipped in ours) and `vineMod` (loaded by `runServer`).
- Entry in `manifest_opt_dependencies`.
- Repository only if hytale-tools doesn't add it already (it adds Hytale, hytalemodding, hytale-mods,
  HelpChat, CurseMaven, AzureDoom, Modtale, Modifold).

## Phase 1 — Toolchain migration

1. Gradle wrapper → 9.5.1 (`networkTimeout=10000`, `validateDistributionUrl=true`).
2. `settings.gradle.kts`: plugin repos (gradlePluginPortal, mavenCentral, `https://maven.azuredoom.com/mods`), foojay-resolver-convention 1.0.0, `rootProject.name`. Remove ScaffoldIt / `HytaleManifest`.
3. `build.gradle.kts`: `java` + `com.azuredoom.hytale-tools` 1.0.51, Java 25 toolchain, `hytaleTools { ... }` from `gradle.properties`, jar named from `mod_name`, Javadoc doclint relaxed. Standard `main` / `test` source sets; `build` runs `test`, so a broken ArchUnit rule fails the build.
4. `gradle.properties`: upstream keys (`java_version`, `hytale_version=0.7.+`, `group`, `manifest_group`, `mod_name`, `mod_id`, `main_class=net.ofatech.hytaletemplate.Main`, `mod_author` as `Name|Email|Url`, `mod_description`, `mod_url`, `version`, `includes_pack`, `disabled_by_default`, `patchline=release`, `server_version=0.7.2`, `manifestServerVersion=>=0.7.2 <0.8.0`, `manifest_dependencies`, `manifest_opt_dependencies`, `curseforgeID`, `injectServerJavadocsIntoSources`, `generateAssetsBinary`), `org.gradle.caching=true`, `-Xmx3G`. Fix `dev.ofatech` vs `net.ofatech` mismatch.
5. `manifest.json` generated by `./gradlew updatePluginManifest` and committed.
6. Dependencies:
   - `compileOnly("com.google.auto.service:auto-service-annotations")` + `annotationProcessor("com.google.auto.service:auto-service")` (pin latest, check version; annotations have `CLASS` retention, so nothing ships at runtime).
   - Single Gson (`compileOnly` if the server ships it).
   - Tests: JUnit 5, AssertJ, ArchUnit; fakes instead of Mockito.
7. `.gitignore`: add `run/`, `devserver/`, `.vscode`; drop Maven leftovers and duplicate `.idea` lines. Delete stale `build/`.
8. Document the dev loop: `setupHytaleDev`, `runServer` (`-Ddebug=true -Dhotswap=true`), `hytaleJvmDoctor`, `updatePluginManifest`.

Done when: `./gradlew build` passes, `runServer` loads the plugin on 0.7.2 with no target-version warning.

## Phase 2 — Our code: api, domain, application, system (plain Java)

- `domain`: result, model, events, guard, all ports listed above.
- `application/runtime`: `ModRuntime`, `ComponentIndex`, `Injector`.
- `application/component`: `ModCommand`, `ModEventHandler`, `FeatureModule`, `ModTask` (successors of `IModCommand` / `IModEvent`).
- `application`: `DomainEventBus`, greeting feature (service, command, join handler), placeholders module.
- `api`: `TemplateApi`, `GreetingApi`, `TemplateEvents`.
- `infrastructure/system`: `SystemClock` (+ `NioFileSystem` only if used).
- Delete `ObjectExtensions`, `CompressExtensions`, `NumericExtensions`, `StringExtensions`, `ResourceAccess`, `StreamAccess`, old `TemplateAPI`, `ModComponentScanner`, `IModCommand`, `IModEvent` (replaced, not dropped), `ModSettingsModel`, `config/TemplatePlugin/config.json`, empty `api/integration` and `core/service`.

## Phase 3 — Hytale platform (checked against the 0.7.2 Javadoc)

- `HytalePlatform` (binds every Hytale adapter as a port in the injector) and every translator under `platforms/hytale/`.
- Config: `BuilderCodec` + `KeyedCodec` (capitalized keys, `com.hypixel.hytale.codec.Codec`); `withConfig` must run in the plugin constructor.
- Events: `PlayerReadyEvent#getPlayerRef()` → `Ref<EntityStore>` → `PlayerRef` → `getUsername()` (confirm on 0.7).
- Commands: generic `CommandSpec` → `AbstractCommand` / `AbstractPlayerCommand` bridge with args (`withRequiredArg`, ...) and `requirePermission`.
- Scheduler: `HytaleScheduler` over the plugin task registry, used by `ModTask`.
- Logging: `HytaleLogger.forEnclosingClass()` behind the `Log` port; failures logged, never swallowed.
- `Main.java` shim; `main_class` updated.

Done when: `/greet <name>` and the join greeting work in game.

## Phase 4 — Mod platforms

- Indexed `ModPlatform` binding with isolation (rule 7) in `ModRuntime.start()`.
- `platforms/placeholderapi/` (inbound resolver + outbound expansion) as the shipped example, disabled unless the mod is installed. `vaultunlocked/` as docs-only example unless a real dependency is wanted.
- Gradle `compileOnly` + `vineMod` + `manifest_opt_dependencies` for the example.

## Phase 5 — Tests

- `test/architecture/`: rules 1–10, 12 (the only guard against Hytale imports leaking into `domain`/`application`/`api`, so these tests are mandatory in CI).
- `test/domain/`: `Result`/`Error`.
- `test/application/`:
  - `ComponentResolutionTest`: every indexed component builds against fake ports.
  - `Injector`: singletons, api → implementation binding, missing binding / cycle messages.
  - `ComponentIndex`: ignores providers from other class loaders.
  - Features with fakes (`FakePlatform`, `FakePlayers`, `FakeCommandRegistrar`, `FakeCapabilities`, `FakeScheduler`).
  - `ModRuntime` lifecycle, module enable logic, failing mod platform isolated.
- `test/api/`: `TemplateApi.get()` throws before setup / after shutdown, `find()` empty; event cancel.
- `test/infrastructure/platforms/hytale/`: translator tests if the server jar is on the test classpath.
- Remove leftover empty test dirs.

## Phase 6 — Publishing, style, CI, docs

- `maven-publish`: plugin jar + sources + javadoc, `group:mod_id:version`, POM metadata from `gradle.properties`.
- `.github/workflows/build.yml`: build + test on push/PR (`setup-gradle@v5`, `--configuration-cache`).
- `release.yml` on `v*.*.*`: `./gradlew publish` to GitHub Packages (`permissions: packages: write`), attach jars to the Release, title from `mod_name`.
- Spotless (google-java-format or palantir) + `-Xlint:all -Werror`; keep `.editorconfig`.
- Docs: `README.md`, `docs/architecture.md` (layers, rules, exceptions), `docs/components.md` (writing commands, handlers, modules, tasks; injection), `docs/api.md` (using this mod's API), `docs/platforms.md` (adding a Hytale translator or a new mod platform), `docs/rename-guide.md`, `docs/examples.md`, `CHANGELOG.md`; fix mojibake or drop `docs/folder-structure.md`.
- Placeholders: `SECURITY.md` contact, LICENSE holder, author email.
- Copy this plan to `docs/IMPROVEMENT-PLAN.md`.

## To verify in Phase 1

- hytale-tools 1.0.51 resolves 0.7.2 and `runServer` works (it predates 0.7.x).
- `ServiceLoader` with Hytale's `PluginClassLoader`: our `META-INF/services` files are visible, and other plugins' files are filtered out by class loader.
- AutoService processor runs under hytale-tools' compile setup.
- `withConfig` and `get*Registry()` visibility: if protected, `Main` passes what `HytalePlatform` needs via its constructor.
- Interop on 0.7.2 (research came from 0.5.3): `PluginClassLoader` lookup order, `PluginManager#getPlugin(...)`, `EventBus#dispatchFor`.
- Server jar on the test classpath; whether it bundles Gson.
- `includes_pack=true` needs `Hytale:AssetModule` and real asset dirs (`.gitkeep` or drop).
- Local JDK: `JAVA_HOME` is JDK 25, `java` on PATH is 21.0.11 (Gradle uses JAVA_HOME / toolchain).
- Docs vs template drift: trust the template and https://docs.hytale.com/api/.

## Commit order

1. Toolchain migration (Phase 1).
2. Our code: domain, application (runtime, injector, components), api, system (Phase 2).
3. Hytale platform + `Main` shim (Phase 3).
4. Mod platforms + PlaceholderAPI example (Phase 4).
5. Tests incl. ArchUnit (Phase 5).
6. Publishing, Spotless, CI, docs (Phase 6).
