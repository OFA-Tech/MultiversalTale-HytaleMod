package net.ofatech.helixcore.api;

import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.PlayerId;

public interface IndividualsApi {

    record Answerer(PlayerId player, String groupId) {}

    Optional<Answerer> answererOf(UUID body);
}
