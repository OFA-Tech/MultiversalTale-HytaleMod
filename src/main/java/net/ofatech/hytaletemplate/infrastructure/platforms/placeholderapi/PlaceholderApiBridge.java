package net.ofatech.hytaletemplate.infrastructure.platforms.placeholderapi;

import net.ofatech.hytaletemplate.api.GreetingApi;
import net.ofatech.hytaletemplate.domain.ports.capability.Placeholders;
import net.ofatech.hytaletemplate.domain.ports.platform.CapabilityBinder;

final class PlaceholderApiBridge {

    private PlaceholderApiBridge() {}

    static void bind(CapabilityBinder binder) {
        binder.provide(Placeholders.class, PlaceholderApiResolver::new);

        GreetingExpansion expansion = new GreetingExpansion(binder.service(GreetingApi.class));
        if (expansion.register()) {
            binder.onRelease(expansion::unregister);
        }
    }
}
