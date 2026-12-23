package net.ofatech.hytaletemplate.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.hytaletemplate.api.GreetingApi;
import net.ofatech.hytaletemplate.api.TemplateApi;
import net.ofatech.hytaletemplate.api.TemplateEvents;

@AutoService(TemplateApi.class)
public final class TemplateApiService implements TemplateApi {

    private final GreetingApi greetings;
    private final TemplateEvents events;

    public TemplateApiService(GreetingApi greetings, TemplateEvents events) {
        this.greetings = greetings;
        this.events = events;
    }

    @Override
    public GreetingApi greetings() {
        return greetings;
    }

    @Override
    public TemplateEvents events() {
        return events;
    }
}
