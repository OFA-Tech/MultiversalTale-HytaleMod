package net.ofatech.hytaletemplate.application.greeting;

import com.google.auto.service.AutoService;
import net.ofatech.hytaletemplate.application.component.ModEventHandler;
import net.ofatech.hytaletemplate.domain.event.PlayerJoined;

@SuppressWarnings("rawtypes")
@AutoService(ModEventHandler.class)
public final class WelcomeOnJoin implements ModEventHandler<PlayerJoined> {

    private final GreetingService greetings;

    public WelcomeOnJoin(GreetingService greetings) {
        this.greetings = greetings;
    }

    @Override
    public Class<PlayerJoined> eventType() {
        return PlayerJoined.class;
    }

    @Override
    public void handle(PlayerJoined event) {
        greetings.welcome(event.player());
    }
}
