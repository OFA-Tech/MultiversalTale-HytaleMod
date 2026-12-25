# Celestial events that addons add

Status: approved by the owner and built, 2026-12-25; not seen in game. We ship no event of our own. The text below is as proposed.

## What exists already

An addon can add an event today: `sky().addEvent(modId, priority, SkyEvent)`. It has a moment (solar or lunar eclipse,
full or new moon, any night, any time, only by hand), a chance, places, a length, a weather, a rank, a warning and an
optional weather kind. Admins change or switch it off with a file in `sky_events`. `next`, `now`, `start`, `stop`,
`SkyEventStarted` and `SkyEventEnded` work for it. Our three eclipses and the weather a place sheet asks for are the
same `SkyEvent`.

So this design adds to `SkyEvent`. There is no second event system.

## What is added

| Need | Addition |
|---|---|
| Register by data | `sky().addEvent(modId, priority, String json)`, the text of a `sky_events` file, as `places().register` does |
| Least nights apart | `atLeast`, 0 to 100 nights (0: no limit) |
| Moon phase | `moon`, a set of phases, only with "any night" in the main world |
| Season | `seasons`, a set of season ids; the event comes only while the place is in one of them |
| Forecast | `sky().forecast(world, days)`: every event of the world in start order, up to 100 game days |
| `next()` tells the truth | it answers when the event is next shown, not when it is next due |
| A mod starts its own event | `addEvent` returns a handle with `start(world)` and `stop(world)` |
| One-time rewards | `SkyEventStarted` also says since when this run goes |

The new fields also work in admin files.

### When it happens

Whether an event comes stays a calculation from the world's seed, the event's id and the night. Nothing is saved, so
`next`, the forecast and what really happens cannot disagree, also after a restart.

`atLeast` must keep that. It is allowed only with "any night" and "any time"; eclipses and full or new moons are far
apart already. Nights are cut into blocks of 64 × `atLeast`. Inside a block the draws are walked from its
start, and a night counts if its draw passes, its moon phase and season fit, and the last counted night is at least
`atLeast` back. The last
`atLeast - 1` nights of a block never count, so the gap also holds between blocks. A lookup walks at most 6,400 draws,
and a walked block is kept.

`moon` uses the drawn phase, the one players see. `seasons` uses the place's season set, or the written calendar in the
main world. A place without seasons never has an event that names one.

There are no conditions by code. A condition that runs a mod's code could not be forecast. A mod with its own condition
registers the event as "only by hand" and starts it through its handle.

### When two fall together

As today: one event is shown in a world at a time. One started by hand comes first, then the higher rank, then the id.
Eclipses have rank 100, so an addon event is below them unless it asks for more. The one that loses starts when the
winner ends, if its time is not over; if its time is over, it does not happen.

`next()` and the forecast use the same rule. The forecast lists a covered event with the name of what covers it, and
`next()` skips it.

An event with a weather forces that weather on the whole world, over rain or clear sky. A weather an admin or another
mod has fixed wins: the event runs, nobody sees it, and players are told. Weather kinds are events, so all of this holds
for them.

### What `next()` cannot know

Someone starting or stopping an event by hand, a weather fixed later, a changed setting, a changed calendar, or a time
command. The docs say so.

### Restart, removed addon, errors

- Restart: a running event is worked out again and goes on. `SkyEventStarted` comes again, with the same "since", so a
  listener that rewards once keeps that value. An event started by hand is lost, as today.
- Closing the handle ends a running event and takes our weather back within a second. A mod unloaded without closing it
  keeps its event until the restart, because an event is data and Hytale does not tell us about an unload.
- No code of the addon runs while we decide. Its listeners run apart from our timers, and one that throws is logged.
- A mod that never comes back leaves nothing behind.

### Admin switches

"Sky events" turns all off, as today. New: every event a mod adds gets its own switch in ControlCore's panel, like
weather kinds and dangers. A file in `sky_events` still changes or removes one.

### What an event may change

The sky: its weather, and its weather kind if it names one, under the kind's two switches. Nothing else. It does not
touch blocks, spawns, crops, drops, sleep or players. An addon does those in its own code between `SkyEventStarted` and
`SkyEventEnded`, with its own switches. Effects and experience for players are HelixCore's.

### Shipped defaults

Nothing new. The three eclipses stay.

## Build order, when approved

1. `atLeast`, `moon`, `seasons`, with tests that `next()` and a second-by-second run agree.
2. The forecast and the honest `next()`.
3. The handle, the JSON overload, "since".
4. A switch for each added event.

## Decisions for the owner

| Question | Recommendation |
|---|---|
| Ship an event of our own, for example a blood moon? | No. An addon can, and we would have to balance it |
| May a mod start its own event with no player or permission involved? | Yes, only through the handle it got, under the admin's switch |
| May an addon event rank above an eclipse? | Yes, as today. An admin file can lower it |
