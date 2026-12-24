package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Set;
import java.util.stream.Collectors;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.multiversaltale.api.GroupSource;
import net.ofatech.multiversaltale.domain.ports.game.Groups;

/** Asks every mod that offers {@link GroupSource}. */
final class ControlCoreGroups {

    private ControlCoreGroups() {}

    static Groups connect() {
        var links = ControlCoreApi.get().links();
        return player -> links.askAll(GroupSource.class, mod -> mod.membersWith(player)).values().stream()
                .flatMap(Set::stream)
                .collect(Collectors.toUnmodifiableSet());
    }
}
