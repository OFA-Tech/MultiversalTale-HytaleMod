package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

/** Who started or stopped a sky event by hand, for admins to look up. Recording never fails the caller. */
public interface SkyHistory {

    void started(PlayerId player, String world, String event);

    void stopped(PlayerId player, String world, String event);
}
