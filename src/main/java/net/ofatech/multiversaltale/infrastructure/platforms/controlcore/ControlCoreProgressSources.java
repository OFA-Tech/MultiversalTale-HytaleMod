package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.ProgressSource;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.ProgressSources;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Asks every mod that offers {@link ProgressSource}. ControlCore logs the ones that throw. */
final class ControlCoreProgressSources implements ProgressSources {

    private final LinksApi links;
    private final Timed<ProgressSource> timed;

    ControlCoreProgressSources(LinksApi links, Log log, LongSupplier nanos) {
        this.links = links;
        this.timed = new Timed<>("progress source", log, nanos);
    }

    static ProgressSources connect(Log log) {
        return new ControlCoreProgressSources(ControlCoreApi.get().links(), log, System::nanoTime);
    }

    @Override
    public Optional<Boolean> reached(String name, PlayerId player) {
        List<Boolean> answers = List.copyOf(links.askAll(
                        ProgressSource.class,
                        source -> timed.ask(
                                source,
                                name,
                                asked -> asked.reached(player, name).orElse(null)))
                .values());
        return answers.isEmpty() ? Optional.empty() : Optional.of(answers.contains(true));
    }
}
