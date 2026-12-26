# Troubleshooting

| What you see | What to do |
|---|---|
| "You may not travel to places yet" | An admin gives `ofatech.multiversaltale.travel` |
| Nothing harms anybody | All dangers but radiation are off by default. See [Settings](Settings) |
| A place is greyed out or says why it cannot open | Run `/places reload` with the reload permission and read what it says |
| The sky does not show an event | The world has a fixed weather |
| A place has the game's own sky, or does not open | It names a weather file, terrain file or biome that is not there: the log and `/places reload` say which |
| No craters or lightning | Both switches are off by default |

## A world does not load

The log says that `GameplayConfig` names an unknown `MT_Jumps_...`. Open `universe/worlds/<world>/config.json`, change
the line to `"GameplayConfig": "Default"` and start again.

## Report a fault

Open an issue at <https://github.com/OFA-Tech/MultiversalTale-HytaleMod/issues> with the server log.
