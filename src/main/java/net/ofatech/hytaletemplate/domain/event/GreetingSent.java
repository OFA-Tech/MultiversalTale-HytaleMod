package net.ofatech.hytaletemplate.domain.event;

import net.ofatech.hytaletemplate.domain.model.Greeting;

/** Published after a greeting was delivered. */
public record GreetingSent(Greeting greeting) implements DomainEvent {}
