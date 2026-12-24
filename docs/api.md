# Public API

Other mods use this mod through the interfaces in `net.ofatech.multiversaltale.api`. The services
implement them directly; there are no copies or adapters. Signatures use plain Java and `domain`
types (`Result`, `Error`, `PlayerId`, `PlayerInfo`, events), never Hytale types, so the
API survives Hytale updates.

| Type | Purpose |
|---|---|
| `MultiversalTaleApi` | entry point: `get()`, `find()`, `apiVersion()`, `events()` |
| `MultiversalTaleEvents` | `subscribe(eventType, listener)` returning a closable `Subscription` |

Events today: the translated game events `PlayerJoined` and `PlayerLeft`.

## Using it from another mod

1. **Repository and dependency** (GitHub Packages needs a token with `read:packages`):

   ```kotlin
   repositories {
       maven {
           url = uri("https://maven.pkg.github.com/OFA-Tech/MultiversalTale-HytaleMod")
           credentials {
               username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
               password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
           }
       }
   }
   dependencies {
       compileOnly("net.ofatech:multiversaltale:0.1.0")
       vineImplementation("net.ofatech:multiversaltale:0.1.0") // run it in your dev server (not vineMod: see docs/platforms.md)
   }
   ```

   Until a release is published, run `./gradlew publishToMavenLocal` in this project and use
   `mavenLocal()` in the other mod instead of the GitHub Packages repository. Once releases exist you
   can also download the jar and use `compileOnly(files("libs/MultiversalTale-0.1.0.jar"))`.
2. **Manifest.** Use `manifest_dependencies = OFATech:MultiversalTale=>=0.1.0`, or
   `manifest_opt_dependencies` if your mod should work without it.
3. **Code.**

   ```java
   @Override
   protected void start() {
       MultiversalTaleApi.find().ifPresent(api -> {
           api.events().subscribe(PlayerJoined.class, event -> {
               // event.player()
           });
       });
   }
   ```

   `get()` throws if the mod is not loaded or not set up yet; `find()` returns empty instead. With an
   optional dependency, keep calls to our classes in a separate class that you only touch after
   `PluginManager.get().getPlugin(PluginIdentifier.fromString("OFATech:MultiversalTale"))` is non-null.

## Rules for maintainers

- Only interfaces and the provider live in `api`. Add a method to the interface and implement it in
  the service; never copy models.
- Everything public in `api` (and the `domain` types it exposes) has Javadoc.
- Semantic versioning on `MultiversalTaleApi.VERSION` and the mod version. Removing or changing a method is
  a major version bump; adding one is minor.
- The API is published at the end of `setup()` and withdrawn at the start of `shutdown()`.

## Publishing

`maven-publish` publishes `net.ofatech:multiversaltale` (the plugin jar plus sources and javadoc). The
artifact id is `mod_id` in lower case.

Pushing a `vX.Y.Z` tag runs `.github/workflows/release.yml`, which publishes to GitHub Packages and
attaches the mod jar to a GitHub Release (see "Releasing" in the README).
