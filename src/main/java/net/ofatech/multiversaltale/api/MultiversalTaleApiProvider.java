package net.ofatech.multiversaltale.api;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Holds the running {@link MultiversalTaleApi}. Registration is done by this mod's runtime only. */
public final class MultiversalTaleApiProvider {

    private static final AtomicReference<MultiversalTaleApi> CURRENT = new AtomicReference<>();

    private MultiversalTaleApiProvider() {}

    static MultiversalTaleApi get() {
        MultiversalTaleApi api = CURRENT.get();
        if (api == null) {
            throw new IllegalStateException("The mod API is not available: the mod is not loaded or not set up yet");
        }
        return api;
    }

    static Optional<MultiversalTaleApi> find() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** Internal: called by this mod at the end of setup. */
    public static void register(MultiversalTaleApi api) {
        if (!CURRENT.compareAndSet(null, Objects.requireNonNull(api, "api"))) {
            throw new IllegalStateException("The mod API is already registered");
        }
    }

    /** Internal: called by this mod at shutdown. */
    public static void unregister(MultiversalTaleApi api) {
        CURRENT.compareAndSet(api, null);
    }
}
