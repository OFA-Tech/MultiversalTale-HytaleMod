package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.GravityPower;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.domain.energy.SunStrength;
import net.ofatech.technicalcore.domain.machine.UserType;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.UserRule;

/** The only class that names TechnicalCore, so nothing of it loads while it is not there. */
final class TechnicalCoreCalls {

    private TechnicalCoreCalls() {}

    /** @return takes the entry out again */
    static Runnable sunStrength(ToDoubleFunction<String> strength, Function<String, Optional<FixedSky>> fixedSkyOf) {
        var entry = TechnicalCoreApi.find()
                .orElseThrow()
                .sunStrengths()
                .add("multiversaltale", "multiversaltale:places", 0, () -> new SunStrength() {
                    @Override
                    public double of(String world) {
                        Optional<FixedSky> sky = fixedSkyOf.apply(world);
                        // Eternal night: strength 0 at any hour.
                        if (sky.isPresent() && sky.get() == FixedSky.NIGHT) {
                            return 0;
                        }
                        return strength.applyAsDouble(world);
                    }

                    @Override
                    public boolean alwaysDay(String world) {
                        return fixedSkyOf
                                .apply(world)
                                .filter(sky -> sky == FixedSky.DAY)
                                .isPresent();
                    }
                });
        return entry::close;
    }

    static Runnable gravity(GravityPower.Consumer consumer) {
        var entry = TechnicalCoreApi.find()
                .orElseThrow()
                .users()
                .add(
                        "multiversaltale",
                        "multiversaltale:gravity",
                        0,
                        () -> UserType.of("technicalcore:electricity", 100, new GravityUser(consumer)));
        return entry::close;
    }

    private record GravityUser(GravityPower.Consumer consumer) implements UserRule {
        @Override
        public long wants(BlockView view) {
            return view.at().grid().isEmpty() ? consumer.wants(spot(view)) : 0;
        }

        @Override
        public void got(long joules, BlockView view) {
            if (view.at().grid().isEmpty()) {
                consumer.delivered(spot(view), joules);
            }
        }

        private static Spot spot(BlockView view) {
            var at = view.at();
            return new Spot(at.world(), at.pos().x(), at.pos().y(), at.pos().z());
        }
    }
}
