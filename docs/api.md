# Public API

Other mods use this mod through the interfaces in `net.ofatech.hytaletemplate.api`. The services
implement them directly; there are no copies or adapters. Signatures use plain Java and `domain`
types (`Result`, `Error`, `PlayerId`, `PlayerInfo`, `Greeting`, events), never Hytale types, so the
API survives Hytale updates.

| Type | Purpose |
|---|---|
| `TemplateApi` | entry point: `get()`, `find()`, `apiVersion()`, `greetings()`, `events()` |
| `GreetingApi` | `greet(sender, targetName)`, `hasBeenGreeted(player)`, `lastGreetedAt(player)` |
| `TemplateEvents` | `subscribe(eventType, listener)` returning a closable `Subscription` |

Events: `GreetingSending` (cancellable, `setText` can rewrite it) and `GreetingSent`. Translated game
events (`PlayerJoined`, `PlayerLeft`) are delivered on the same bus.

## Using it from another mod

1. **Repository and dependency** (GitHub Packages needs a token with `read:packages`):

   ```kotlin
   repositories {
       maven {
           url = uri("https://maven.pkg.github.com/CaioMBA/ProjectTemplate-HytaleMod")
           credentials {
               username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
               password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
           }
       }
   }
   dependencies {
       compileOnly("net.ofatech:hytaletemplate:0.1.0")
       vineImplementation("net.ofatech:hytaletemplate:0.1.0") // run it in your dev server (not vineMod: see docs/platforms.md)
   }
   ```

   Until a release is published, run `./gradlew publishToMavenLocal` in this project and use
   `mavenLocal()` in the other mod instead of the GitHub Packages repository. Once releases exist you
   can also download the jar and use `compileOnly(files("libs/HytaleTemplate-0.1.0.jar"))`.
2. **Manifest.** Use `manifest_dependencies = OFATech:HytaleTemplate=>=0.1.0`, or
   `manifest_opt_dependencies` if your mod should work without it.
3. **Code.**

   ```java
   @Override
   protected void start() {
       TemplateApi.find().ifPresent(api -> {
           api.events().subscribe(GreetingSending.class, event -> {
               if (event.greeting().text().contains("spam")) {
                   event.cancel();
               }
           });
       });
   }
   ```

   `get()` throws if the mod is not loaded or not set up yet; `find()` returns empty instead. With an
   optional dependency, keep calls to our classes in a separate class that you only touch after
   `PluginManager.get().getPlugin(PluginIdentifier.fromString("OFATech:HytaleTemplate"))` is non-null.

## Rules for maintainers

- Only interfaces and the provider live in `api`. Add a method to the interface and implement it in
  the service; never copy models.
- Everything public in `api` (and the `domain` types it exposes) has Javadoc.
- Semantic versioning on `TemplateApi.VERSION` and the mod version. Removing or changing a method is
  a major version bump; adding one is minor.
- The API is published at the end of `setup()` and withdrawn at the start of `shutdown()`.

## Publishing

`maven-publish` publishes `net.ofatech:hytaletemplate` (the plugin jar plus sources and javadoc). The
artifact id is `mod_id` in lower case. Set `github_repository` in `gradle.properties` to your
`owner/repo`.

Pushing a `vX.Y.Z` tag runs `.github/workflows/release.yml`, which publishes to GitHub Packages and
attaches the mod jar to a GitHub Release (see "Releasing" in the README).
