# Installing

1. Use a Hytale server **0.8.3** (any 0.8.x) with Java 25.
2. Put **ControlCore 0.29.0** or newer and **ScienceCore 0.3.0** or newer in the mods folder. ScienceCore 0.3.0 is a GitHub pre-release.
3. Put the MultiversalTale jar in the mods folder. There is no release yet, so you build it from the source with
   `./gradlew clean build`.
4. Start the server.

## First steps

- Each danger is off until an admin switches it on, except radiation: a place's radiation counts for ScienceCore's dose. See [Settings](Settings).
- Nobody may travel at first. Give `ofatech.multiversaltale.travel`, or a permission for one place. See
  [Commands and permissions](Commands-And-Permissions).

## Other mods

Each is optional. MultiversalTale works without them.

| Mod | With it |
|---|---|
| HelixCore | Its flags can end a zone, and its calendar can decide the season of the main world. This needs a HelixCore that has flags and calendars |
| TechnicalCore | Its solar panels follow the sun of each place and dim in a solar eclipse, with a TechnicalCore that asks for it |
