package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.place.Spot;

/** Changes blocks as weather does: claims, admins and other mods may refuse. On the thread of that world. */
public interface NatureBlocks {

    Changed remove(Spot block);

    Changed place(Spot block, String id);

    enum Changed {
        DONE,
        /** This tick's limit is reached. */
        BUSY,
        /** Asked during a tick or from another thread: a fault of ours. */
        WRONG_THREAD,
        /** Not this block. */
        REFUSED,
        NOT_LOADED,
        /** An admin has turned it off. */
        OFF
    }
}
