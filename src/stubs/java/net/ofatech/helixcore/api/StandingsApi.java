package net.ofatech.helixcore.api;

import java.util.Collection;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.helixcore.domain.model.progress.Standing;

/** Only the part of HelixCore's standings API we call, to compile against. Never packaged. */
public interface StandingsApi {

    double of(PlayerId player, String standingId);

    Collection<Standing> registered();
}
