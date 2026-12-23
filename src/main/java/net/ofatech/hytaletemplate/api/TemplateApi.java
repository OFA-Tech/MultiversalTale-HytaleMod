package net.ofatech.hytaletemplate.api;

import java.util.Optional;

/**
 * Entry point for other mods. Available once this mod finished {@code setup()}; declare this mod
 * in your manifest {@code Dependencies} (or {@code OptionalDependencies}) so it loads first.
 *
 * <pre>{@code
 * TemplateApi.find().ifPresent(api -> api.events().subscribe(GreetingSending.class, e -> e.cancel()));
 * }</pre>
 */
public interface TemplateApi {

    /** Version of this API contract (semantic versioning). */
    String VERSION = "1.0.0";

    /**
     * @return the running API
     * @throws IllegalStateException if the mod is not loaded or not set up yet
     */
    static TemplateApi get() {
        return TemplateApiProvider.get();
    }

    /** @return the running API, or empty if the mod is not loaded or not set up yet */
    static Optional<TemplateApi> find() {
        return TemplateApiProvider.find();
    }

    default String apiVersion() {
        return VERSION;
    }

    GreetingApi greetings();

    TemplateEvents events();
}
