package net.ofatech.hytaletemplate.api;

import java.time.Instant;
import java.util.Optional;
import net.ofatech.hytaletemplate.domain.model.Greeting;
import net.ofatech.hytaletemplate.domain.model.PlayerId;
import net.ofatech.hytaletemplate.domain.model.PlayerInfo;
import net.ofatech.hytaletemplate.domain.result.Result;

/** Greetings between players. */
public interface GreetingApi {

    /**
     * Sends a greeting from {@code sender} to the online player named {@code targetName}.
     *
     * @return the delivered greeting, or an error such as {@code Greeting.PlayerNotFound},
     *     {@code Greeting.Self} or {@code Greeting.Cancelled}
     */
    Result<Greeting> greet(PlayerInfo sender, String targetName);

    /** Whether {@code player} has ever received a greeting. */
    boolean hasBeenGreeted(PlayerId player);

    /** When {@code player} last received a greeting. */
    Optional<Instant> lastGreetedAt(PlayerId player);
}
