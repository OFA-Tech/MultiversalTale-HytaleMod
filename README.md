# MultiversalTale

A Hytale framework for worlds, planets and space. Built on
[ControlCore](https://github.com/OFA-Tech/ControlCore-HytaleMod) and following its architecture.

**New, mostly not seen in game yet:** open space drawn as a night sky with round or blocky planets and a Sun, ways out
on the Space page while stranded, and, off by default and for admins, a first place of another universe.

**Status: early development.** The Moon, Mars, Titan, Europa, Callisto, Mercury, Io, open space, travel, the space suit and rooms that hold air are built and covered by
unit tests, but little of it has been seen in game. What is there is in the [changelog](CHANGELOG.md), and what still has to
be looked at is in the [in-game checks](docs/in-game-checks.md).

Nobody has to type a command: **Ctrl + F** (ControlCore's key), Mod Hub, **MultiversalTale** ([every control](docs/screens.md)).

Starting or stopping a sky event by hand shows in ControlCore's History with who did it.
`/places sky` says what the sky does where you stand, with the moon's phase; admins add `start EVENT` or `stop`. Notices come one game hour before an event; after a restart inside that hour there is none.

Crops under the open sky follow the seasons: faster in spring, half as fast in winter, and as always under a solid roof
(glass lets the rain test through, so it is not one). Tree saplings and the fishing trap follow them too; berry bushes,
mushrooms, cacti, lavender, sunflowers and tree sap do not.

- Hytale server **0.8.3** (`>=0.8.0 <0.9.0`), Java 25
- Needs ControlCore **0.29.0** or newer and ScienceCore **0.4.0** or newer on the server

With `multiversaltale:weather-breaks-blocks` on (off by default), meteors leave small craters with a little ore; claims
are respected.

With `multiversaltale:weather-hurts-players` on (off by default), storms strike marked spots with lightning and meteors crash onto marked spots. A hit takes
a quarter of full health, which armour does not lower; a solid roof or a full room protects. Not seen in game yet. Each hit wears one piece of armour.
Meteors land 24 to 64 blocks from a player and hurt within 4, so they are mostly for show; while weather may hurt, one
in four lands within 8 blocks instead.
A strike without its mark does not happen: if the mark's particle is missing, the log says so once.

## Building

```bash
./gradlew clean build -Pstrict   # what CI runs: compile, test, architecture rules, warnings as errors
./gradlew runServer              # local dev server with ControlCore, ScienceCore and this mod
./gradlew updatePluginManifest   # regenerate src/main/resources/manifest.json from gradle.properties
./gradlew spotlessApply          # format the code
```

The build takes ControlCore and ScienceCore from sibling checkouts at `../ControlCore-HytaleMod` (0.29.0, commit `bb95ebff` until it has a tag)
and `../ScienceCore-HytaleMod` (tag `v0.4.0` or later). ScienceCore 0.4.0 is not published yet.

The first `runServer` asks you to sign in to Hytale (device code in the console) to download the server
assets. To use the assets of your installed game instead, pass
`-PhytaleHomeOverride=<path to Assets.zip>`. In the server console, run `/auth login browser` so game
clients can join `localhost`.

## Layout

```
src/main/java/net/ofatech/multiversaltale/
├── Main.java            entry point Hytale loads; only delegates to ModRuntime
├── api/                 what other mods use (interfaces)
├── domain/              models, Result/Error, events and ports (interfaces for everything external)
├── application/         features: commands, event handlers, modules, tasks; the runtime
└── infrastructure/
    ├── system/          JDK implementations (clock)
    ├── persistence/     storage (player data as JSON)
    └── platforms/
        └── hytale/      Hytale → our ports   (the only place that knows Hytale)
```

## Documentation

| Document | Contents |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Layers, rules, lifecycle, why |
| [docs/components.md](docs/components.md) | Commands, event handlers, modules, tasks, injection |
| [docs/platforms.md](docs/platforms.md) | Translating new Hytale features; integrating another mod |
| [docs/api.md](docs/api.md) | Using this mod's API from another mod; publishing |

## If a world does not load

The log says that `GameplayConfig` names an unknown `MT_Jumps_...`. Open `universe/worlds/<world>/config.json`, change
the line `"GameplayConfig": "MT_Jumps_..."` to `"GameplayConfig": "Default"` and start again.

This should not happen, because our jump rules are left out of every save. Two cases can still write them: a backup that
Hytale makes while changing its storage format (change the line after restoring it without the mod), and another mod
that replaces how worlds are saved after the jumps were set.

## Releasing

Before a release: ControlCore 0.29.0 and ScienceCore 0.4.0 must be released. The workflows check out ControlCore at
commit `bb95ebff` and ScienceCore at tag `v0.4.0`.

1. Set `version` in `gradle.properties` and run `./gradlew updatePluginManifest`.
2. Add a `## X.Y.Z` section to `CHANGELOG.md`; it becomes the release notes.
3. Push the tag `vX.Y.Z`.

`.github/workflows/release.yml` checks that the tag matches the version, builds with `-Pstrict`,
publishes the jar, sources and javadoc to GitHub Packages, and attaches the mod jar to a GitHub
Release. Versions below 1.0.0 are marked as pre-releases.

## Sources

Numbers for Mars, Phobos and Deimos: NASA, the [Mars fact sheet](https://nssdc.gsfc.nasa.gov/planetary/factsheet/marsfact.html)
(NSSDCA), and its radiation from [JPL](https://www.jpl.nasa.gov/news/nasa-curiosity-first-mars-age-measurement-and-human-exploration-help).
Numbers for the Sun, the Earth and the Moon: NASA, the fact sheets for the [Sun](https://nssdc.gsfc.nasa.gov/planetary/factsheet/sunfact.html),
the [Earth](https://nssdc.gsfc.nasa.gov/planetary/factsheet/earthfact.html) and the [Moon](https://nssdc.gsfc.nasa.gov/planetary/factsheet/moonfact.html) (NSSDCA).
Numbers for open space: NASA, the Moon Fact Sheet, [Spacesuit Basics](https://www.nasa.gov/centers-and-facilities/johnson/spacewalk-spacesuit-basics/)
and the [ebullism review of 2023](https://www.nasa.gov/wp-content/uploads/2026/08/ebullism-cliff-2023.pdf).
The other bodies' numbers, orbits and moons come from NASA's [Solar System Dynamics](https://ssd.jpl.nasa.gov/)
at JPL (ssd.jpl.nasa.gov, ssd-api.jpl.nasa.gov), the NSSDCA fact sheets and the pages of
[NASA Science](https://science.nasa.gov/) (science.nasa.gov); each sheet names its pages.
The radiation on Mars was measured by Don Hassler of Southwest Research Institute and co-authors.
NASA does not endorse this mod.

## License

MIT, see [LICENSE](LICENSE).
