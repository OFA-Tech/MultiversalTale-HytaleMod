package net.ofatech.technicalcore.api;

import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.event.Subscription;

public interface AddonList<T> {

    Subscription add(String modId, String entryId, int priority, Supplier<? extends T> entry);
}
