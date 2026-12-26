package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Who is shown to whom: the players themselves, the map and the player list. */
public interface RealmViews {

    /** Asked from any thread, again and again; a world is null when it is not known. */
    @FunctionalInterface
    interface Sight {
        boolean sees(PlayerId viewer, String viewerWorld, PlayerId other, String otherWorld);
    }

    void separate(Sight sight);

    /** Brings one viewer's player list up to date. */
    void update(PlayerId viewer);

    /** Brings everybody's player list up to date. */
    void update();

    /** Everyone sees everyone again, at once: the mod is stopping. */
    void together();
}
