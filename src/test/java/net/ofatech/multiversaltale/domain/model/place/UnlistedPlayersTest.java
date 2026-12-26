package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import org.junit.jupiter.api.Test;

class UnlistedPlayersTest {

    private final PlayerId ana = PlayerId.of(new UUID(0, 1));
    private final PlayerId bea = PlayerId.of(new UUID(0, 2));
    private final List<String> done = new ArrayList<>();
    private final UnlistedPlayers list = new UnlistedPlayers(
            (viewer, other) -> done.add("off " + viewer.value() + other.value()),
            (viewer, other) -> done.add("on " + viewer.value() + other.value()));

    private String off() {
        return "off " + ana.value() + bea.value();
    }

    private String on() {
        return "on " + ana.value() + bea.value();
    }

    @Test
    void whoIsNotSeenIsTakenOffAgainEveryTimeAndPutBackOnce() {
        list.update(ana, List.of(bea), other -> false);
        list.update(ana, List.of(bea), other -> false);
        list.update(ana, List.of(bea), other -> true);
        list.update(ana, List.of(bea), other -> true);

        assertThat(done).containsExactly(off(), off(), on());
    }

    @Test
    void whenAllAreTogetherAgainEveryoneTakenOffIsPutBack() {
        list.update(ana, List.of(bea), other -> false);
        done.clear();

        list.showAll();
        list.showAll();

        assertThat(done).containsExactly(on());
    }

    @Test
    void aViewerWhoLeftIsOwedNothing() {
        list.update(ana, List.of(bea), other -> false);
        done.clear();

        list.forget(ana);
        list.showAll();

        assertThat(done).isEmpty();
    }
}
