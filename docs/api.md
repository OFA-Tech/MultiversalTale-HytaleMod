# Public API

Other mods use this mod through the interfaces in `net.ofatech.multiversaltale.api`. The services
implement them directly; there are no copies or adapters. Signatures use plain Java and `domain`
types (`Result`, `Error`, `PlayerId`, `PlayerInfo`, events), never Hytale types, so the
API survives Hytale updates.

| Type | Purpose |
|---|---|
| `MultiversalTaleApi` | entry point: `get()`, `find()`, `apiVersion()`, `events()`, `rooms()`, `sky()` |
| `MultiversalTaleEvents` | `subscribe(eventType, listener)` returning a closable `Subscription` |
| `RoomsApi` | `at(spot)`: what the rooms say about a spot; `switchMachine(player, machine, on)`: switch an Air Maker with that player's rights |
| `SkyApi` | `addEvent(modId, priority, event)` and `addSeasons(modId, priority, set)`: bring your own sky events and seasons. The other methods have their final shape but no answers yet: questions come back empty, `start` and `stop` fail with `Sky.NotYet` |

Events today: the translated game events `PlayerJoined` and `PlayerLeft`, and `RoomFilled`, `RoomOpened` and `RoomEmptied`
for the room of one Air Maker.

## Services your mod can offer

We ask these through ControlCore's links. Without an answer everything works as if your mod were not there.

| Service | Question | If it fails |
|---|---|---|
| `AirTight` | Does this block hold air: yes, no, or by its shape? | Our list of leaking blocks and the shape decide |
| `AirMaker` | Does your machine run, and how many blocks can it fill? | It counts as switched off, so a full room keeps its air for 5 minutes |
| `CanMove` | Can this player still move by themselves in space? | No answer |
| `GroupSource` | Who is in a group with this player? | No answer |

Offer one in the `start` of a link, as ControlCore's `docs/api.md` describes under "Links between mods and services":

```java
context.offer(AirTight.class, 0, block -> block.startsWith("My_Force_Field") ? Tightness.YES : Tightness.BY_SHAPE);
```

Threads: `rooms().at(spot)` reads blocks, so call it only on the thread of the spot's world. `switchMachine` can be called
from any thread. We ask `AirTight` and `AirMaker` on the thread of some world, not always the same one, and never while we hold
a lock, so your mod may call ours while it answers.

If an `AirTight` mod fails, our list and the shape decide, not "no". A "no" would take the air from everybody in every room with
such a block. The price: a block that only your mod calls leaky, such as a grate with a full shape, holds air while your mod
fails.

Each time a machine of another mod stops, its full room keeps its air for a new 5 minutes. One second of power every few
minutes is therefore enough to keep a room full. If your machine should cost more, decide that in your mod, for example by
answering 0 until enough power for a longer run is there.

ControlCore switches a link off after five failures in a row. A machine of your own also needs our component in its block
file, see `AirMaker`.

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
