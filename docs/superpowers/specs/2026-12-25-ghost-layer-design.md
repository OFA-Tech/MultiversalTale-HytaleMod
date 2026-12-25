# Ghost layer design (2026-12-25)

Approved by the owner on 2026-12-25; built, except haunting, reviving through the API and blocking other mods' commands. Off by default; a ghost can come back to life at any time;
32 blocks from the death spot and at most 10 minutes; no ghost after a kill by a player or inside someone else's claim;
the living cannot read ghost chat. It may ship before ControlCore can block commands for ghosts, switched off, with a
warning about other mods' commands. The text below is as proposed.

Ghosts and living players share one world; a ghost watches (owner decision 4) and the
living do not see it. Everything about Hytale below was read in the 0.8.3 source and assets, not run.

## What Hytale already has

Hytale has a spectator game mode that is close to a ghost, so we build on it and hide nobody ourselves.

| Need | Hytale 0.8.3 |
|---|---|
| Put a player in and out, kept over logout | `GameModeTypes.enter`, `enterOnDeath`, `exit`; `PersistentGameModeType` is saved with the player |
| Rules of the mode, as an asset | `Server/Entity/GameMode/Spectator.json` (`GameModeType`) |
| The living do not get the ghost; ghosts see each other | `SpectatorSystems.HideFromNonSpectators` |
| No hand touches anything | `OverrideAllInteractions`, `PreventInventoryAccess`, `PreventEmotes`, `TriggerBlocks: false`, `ItemDrops: false` |
| Cannot be hurt or bumped into | `Invulnerable`, `Intangible` |
| Creatures ignore it; it picks nothing up; no bed or mount | `EntityDetectionUtil`, `PlayerItemEntityPickupSystem`, `FindBedExitSystem`, `MountSystems` |
| Not on other players' maps; holds no world open | `OtherPlayersMarkerProvider`, `World.getNonSpectatorPlayerCount` |
| Voice: the living do not hear a ghost | `VoiceChannel: "Spectator"` (`VoiceChannels.restrictAllowed`) |
| Ghost on death | `DeathConfig.getGameModeTypeOnDeath` (Hytale's hardcore mode uses it) |

We ship one asset, `MT_Ghost`, with `Parent: Spectator` and three changes: `NoClip: false` (walls stay walls), no
`Compass` and `PlayerList` in the ghost's screen (they help to find people), and no spectate controls (Hytale's
`HardcoreSpectator` has a follow camera on living players, which is spying by design).

## Who becomes a ghost, and coming back

- With the admin switch on, a player who dies becomes a ghost where they died. Items are dropped or kept by the world's
  death rules, as today.
- Not a ghost, so the normal death screen: the world already sets a game mode on death (hardcore: Hytale's rules win);
  killed by a player, or by a creature a player or a group answers for (HelixCore's `answererOf`); died inside a claim the player may not use.
- Coming back: `/ghost return` at any time, and by itself after the time limit. It is Hytale's own respawn
  (`respawnPlayer`), so beds and last safe places work as after any death.
- Without HelixCore this is all. With HelixCore nothing changes by itself and there is no link to build: a race, power or
  item of HelixCore or of any mod uses the API below to make a ghost or to bring one back.

## What a ghost sees, and who sees it

- A ghost sees the world, the living and other ghosts.
- The living see no ghost and hear none. Hytale's player list marks a ghost as spectating.
- A ghost's typed chat reaches ghosts only (`PlayerChatEvent`, its receivers), so it cannot call out what it sees.

## What is refused, and where it is asked

Two places, no more:

1. **What a hand can do** (blocks, chests, items, fights, portals, claims, seats, TechnicalCore's machines): the
   `MT_Ghost` asset. No code of ours per action.
2. **What a command or another mod's code does:** one question, `api.ghosts().isGhost(player)`. Our travel, calls, give
   up, suits and teleport guard ask it. Block changes by a ghost's powers are refused by one `BlockGuard` in ControlCore.

A ghost's own machines and crops go on: they are its owner's, not its hand.

**Gap:** Hytale has no event before a command, so another mod's `/home`, shop or private message still works for a ghost.
Closing it needs a rule in ControlCore ("may this player act?"). We list it and change nothing there.

## Spying and griefing

Grief: nothing to add, the mode touches nothing. Spying, because a ghost flies and cannot be seen:

- It stays within 32 blocks of where it died and is moved back once a second.
- It is moved back out of a claim it may not use (`ClaimsApi.mayUse`).
- At most 10 minutes. First person only, no follow camera.
- No ghost after a player killed you: no scouting your attacker.

Not preventable by us: a player telling friends outside the game what they saw, and a changed game client (it has the
chunks around it already, alive or not).

## Disconnect, restart, worlds, give up, open space

- **Leaving or a stop of the server or mod:** the ghost is taken out of the mode before the player is saved, and we
  remember it; at the next join it is a ghost again. So no saved player needs our asset. This matters: Hytale saves
  `Invulnerable` and `Intangible` with the player, and without the asset it drops only the mode's name, which could leave
  a player unhurtable for good. A killed server can still save the mode; the in-game test below looks at this case
  first.
- **Change of world** by any means: the ghost ends through the normal respawn.
- **Give up:** a normal death, so a ghost by the same rules. A ghost is never stranded and gets no drift, thrusters,
  calls or dangers.
- **Open space:** the ghost floats where it died, inside the 32 blocks. Its return goes to the last safe place.

## Admin switches

`multiversaltale:ghosts` (off), `ghost-range` (32 blocks), `ghost-minutes` (10, 0 = no limit). Switching off brings every
ghost back.

## API

`api.ghosts()`: `isGhost(player)` (any thread), `haunt(player)`, `revive(player)`; a `GhostEntering` event that can be
cancelled and a `GhostLeft` event. Each call says why it refused.

## Only the game can show

- The living really see no model, name, held item, particle or footstep sound of a ghost.
- A flying ghost with `NoClip: false` is stopped by walls.
- Respawn after ghost gives health, items and place as a normal respawn does.
- What a ghost's map shows.
- After a killed server, without the mod: whether the player is still unhurtable.

The owner can look at most of this today with Hytale's own `/spectate set <player>`, before we build anything.

## Smallest first version

The switch (off), `MT_Ghost`, ghost on death, `/ghost return`, range and time limit, the claim and killed-by-player
rules, ghost chat, safe leave and join, our own commands refusing ghosts, `isGhost` and the two events. Later:
`haunt` for addons, ghosts that may do a little more (a right per act), the ControlCore command rule.

## Owner decisions

| # | Question | Recommendation | Why |
|---|---|---|---|
| 1 | Ghosts after death on a new server? | Off | It changes dying for everyone; an admin should choose it. |
| 2 | Return whenever the ghost likes? | Yes, no minimum wait | A forced wait is a punishment nobody asked for. |
| 3 | How far and how long? | 32 blocks, 10 minutes | Enough to watch friends finish a fight, too little to explore. |
| 4 | Ghost after being killed by a player? | No | Otherwise death is a free invisible scout. |
| 5 | Ghost when dying in someone else's claim? | No | Otherwise dying at a base is a way to look inside. |
| 6 | May the living read a ghost's chat? | No | Same reason; an admin switch can come later. |
| 7 | Ship before ControlCore can refuse commands? | Yes, switched off, with the gap in the guide | Admins who turn it on know what it does not stop. |
