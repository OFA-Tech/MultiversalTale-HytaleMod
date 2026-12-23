package net.ofatech.hytaletemplate.domain.event;

import net.ofatech.hytaletemplate.domain.guard.Guard;
import net.ofatech.hytaletemplate.domain.model.Greeting;

/** Published before a greeting is delivered. Listeners may change its text or cancel it. */
public final class GreetingSending implements CancellableEvent {

    private Greeting greeting;
    private boolean cancelled;

    public GreetingSending(Greeting greeting) {
        this.greeting = Guard.notNull(greeting, "greeting");
    }

    public Greeting greeting() {
        return greeting;
    }

    public void setText(String text) {
        greeting = greeting.withText(Guard.notBlank(text, "text"));
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void cancel() {
        cancelled = true;
    }
}
