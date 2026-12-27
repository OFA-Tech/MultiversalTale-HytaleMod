package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.ports.game.GravityPower;
import net.ofatech.multiversaltale.domain.ports.game.SunOffers;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;

/** The link with TechnicalCore, with its own switch for admins. ControlCore starts it only while it is there. */
final class ControlCoreTechnicalCore {

    private ControlCoreTechnicalCore() {}

    static SunOffers connect() {
        // Only the lambda's body names TechnicalCore, through a class of its own.
        return offers(ControlCoreApi.get().links(), strength -> TechnicalCoreCalls.sunStrength(strength));
    }

    static GravityPower gravity(ModLookup mods) {
        return gravity(mods, ControlCoreApi.get().links());
    }

    static GravityPower gravity(ModLookup mods, LinksApi links) {
        return consumer -> {
            String technical = "OFATech:TechnicalCore";
            consumer.power(mods.isInstalled(technical), false);
            var link = links.register(new Link(
                    "multiversaltale:gravitypower",
                    Text.key("multiversaltale.gravity.link", "Station gravity power"),
                    Text.key(
                            "multiversaltale.gravity.link.desc",
                            "Power gravity generators with TechnicalCore electricity."),
                    List.of(new Link.Needs(technical, "")),
                    context -> {
                        consumer.power(true, false);
                        Runnable remove = TechnicalCoreCalls.gravity(consumer);
                        consumer.power(true, true);
                        context.onStop(() -> {
                            consumer.power(mods.isInstalled(technical), false);
                            remove.run();
                        });
                    }));
            return link::close;
        };
    }

    static SunOffers offers(LinksApi links, Function<ToDoubleFunction<String>, Runnable> add) {
        return strength -> {
            var link = links.register(new Link(
                    "multiversaltale:technicalcore",
                    Text.key("multiversaltale.links.technicalcore", "Link with TechnicalCore"),
                    Text.key(
                            "multiversaltale.links.technicalcore.desc",
                            "TechnicalCore's solar panels follow the sun of each place, and a solar eclipse."),
                    List.of(new Link.Needs("OFATech:TechnicalCore", "")),
                    context -> context.onStop(add.apply(strength))));
            return link::close;
        };
    }
}
