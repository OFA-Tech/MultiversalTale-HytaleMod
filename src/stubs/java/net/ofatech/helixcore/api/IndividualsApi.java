package net.ofatech.helixcore.api;

import java.util.Optional;
import java.util.UUID;
import net.ofatech.helixcore.domain.model.individual.Individual;

public interface IndividualsApi {

    Optional<Individual> findByBody(UUID body);
}
