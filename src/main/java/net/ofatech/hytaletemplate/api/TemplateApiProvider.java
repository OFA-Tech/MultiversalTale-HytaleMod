package net.ofatech.hytaletemplate.api;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Holds the running {@link TemplateApi}. Registration is done by this mod's runtime only. */
public final class TemplateApiProvider {

    private static final AtomicReference<TemplateApi> CURRENT = new AtomicReference<>();

    private TemplateApiProvider() {}

    static TemplateApi get() {
        TemplateApi api = CURRENT.get();
        if (api == null) {
            throw new IllegalStateException("The mod API is not available: the mod is not loaded or not set up yet");
        }
        return api;
    }

    static Optional<TemplateApi> find() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** Internal: called by this mod at the end of setup. */
    public static void register(TemplateApi api) {
        if (!CURRENT.compareAndSet(null, Objects.requireNonNull(api, "api"))) {
            throw new IllegalStateException("The mod API is already registered");
        }
    }

    /** Internal: called by this mod at shutdown. */
    public static void unregister(TemplateApi api) {
        CURRENT.compareAndSet(api, null);
    }
}
