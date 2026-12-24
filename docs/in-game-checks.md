# In-game checks for the owner

What to look at once each part can run in the game. None of this has been seen in game yet. The Moon tests with throwaway
code are a separate list: [spikes/moon-tests/PLAN.md](../spikes/moon-tests/PLAN.md).

## Air

Needs a way to reach the Moon (step 6 of the [places design](superpowers/specs/2026-12-24-places-and-moon-design.md)), one
player in Adventure mode, and `multiversaltale:air-danger`, which is off at first.

| # | Do | Expected |
|---|---|---|
| A1 | Go to the Moon with the danger off | Normal breathing |
| A2 | Stand still there and switch the danger on | The breath bar starts to empty within a few seconds, without moving |
| A3 | Wait until it is empty | Health drops until the player leaves or dies |
| A4 | Switch the danger off while choking, standing still | The breath bar fills again |
| A5 | Arrive on the Moon with the danger on, and do not move | The breath bar starts to empty |
| A6 | Go back to the main world while choking, and do not move | Breathing returns |
| A7 | Creative mode on the Moon, then back to Adventure | No choking in Creative, choking in Adventure |
| A8 | Dive under water in the main world with the danger on | Same as without the mod |
| A9 | With HelixCore, a race that breathes under water, on the Moon | Chokes on the Moon, and still breathes under water at home |
