package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Realm;

/** Keeps the layers apart in the game: the players themselves, the map, the player list and chat. */
public interface RealmViews {

    /**
     * The one question of every channel: may {@code actor} see, hear or hit {@code target}? Asked from any thread,
     * again and again; a world is null when it is not known.
     */
    @FunctionalInterface
    interface Perception {
        boolean perceives(
                Realm.Channel channel, PlayerId actor, String actorWorld, PlayerId target, String targetWorld);

        default boolean sees(PlayerId viewer, String viewerWorld, PlayerId other, String otherWorld) {
            return perceives(Realm.Channel.SEEING, viewer, viewerWorld, other, otherWorld);
        }

        /** For what is sent: the one who hears is the actor. */
        default boolean hears(
                Realm.Channel channel, PlayerId listener, String listenerWorld, PlayerId speaker, String speakerWorld) {
            return perceives(channel, listener, listenerWorld, speaker, speakerWorld);
        }
    }

    /** Whose hands a realm holds: the blocks of a world are shared by all its layers. */
    interface Hands {
        /** Whether this player, standing in this world, may not use, change or pick up its blocks. */
        boolean barred(PlayerId player, String world);

        /** Whether this player only watches, so no hit of theirs does anything. */
        boolean onlyWatches(PlayerId player, String world);

        /** Something of theirs was just refused: say why, if they were not told yet. */
        void refused(PlayerId player);
    }

    void separate(Perception perception);

    void keepHandsOff(Hands hands);

    /** Brings one viewer's player list up to date. */
    void update(PlayerId viewer);

    /** Brings everybody's player list up to date. */
    void update();

    /** Everyone sees everyone again, at once: the mod is stopping. */
    void together();
}
