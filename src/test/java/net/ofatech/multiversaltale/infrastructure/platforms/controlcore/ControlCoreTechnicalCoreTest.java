package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkContext;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.GravityPower;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import org.junit.jupiter.api.Test;

class ControlCoreTechnicalCoreTest {

    private final List<Link> links = new ArrayList<>();
    private final List<Runnable> stops = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();

    @Test
    void theLinkNeedsTechnicalCoreAndOnlyItsStartTouchesIt() {
        var subscription = ControlCoreTechnicalCore.offers(proxy(LinksApi.class), strength -> {
                    calls.add("added " + strength.applyAsDouble("moon"));
                    return () -> calls.add("removed");
                })
                .start(world -> 0.5);

        assertThat(links).singleElement().satisfies(link -> {
            assertThat(link.id()).isEqualTo("multiversaltale:technicalcore");
            assertThat(link.needs()).containsExactly(new Link.Needs("OFATech:TechnicalCore", ""));
        });
        assertThat(calls).isEmpty();

        links.getFirst().start().accept(proxy(LinkContext.class));
        stops.forEach(Runnable::run);
        subscription.close();

        assertThat(calls).containsExactly("added 0.5", "removed", "closed");
    }

    @Test
    void anInstalledButDisabledTechnicalCoreDoesNotGrantCableFreeGravity() {
        var presence = new ModLookup() {
            @Override
            public boolean isLoaded(String id) {
                return false;
            }

            @Override
            public boolean isInstalled(String id) {
                return id.equals("OFATech:TechnicalCore");
            }
        };
        ControlCoreTechnicalCore.gravity(presence, proxy(LinksApi.class)).connect(new GravityPower.Consumer() {
            @Override
            public long wants(Spot block) {
                return 0;
            }

            @Override
            public void delivered(Spot block, long joules) {}

            @Override
            public void power(boolean installed, boolean linked) {
                calls.add(installed + ":" + linked);
            }
        });
        assertThat(calls).containsExactly("true:false");
    }

    @Test
    void floatingOwnedWorldIsAlwaysDay() {
        Places places = Places.withoutOwners(() ->
                new PlaceCatalog(List.of(openSpace(), moon()), List.of(), List.of(), Optional.empty(), List.of()));
        OwnWorlds ownWorlds = world -> world.equals("test_open_space") || world.equals("test_moon");

        Predicate<String> floatingOwned = ControlCoreTechnicalCore.floatingOwned(places, ownWorlds);

        // Our open space: floating and ours -> always day
        assertThat(floatingOwned.test("test_open_space")).isTrue();
        // Our planet: not floating -> not always day
        assertThat(floatingOwned.test("test_moon")).isFalse();
        // Another mod's world with our name: floating but not ours -> not always day
        OwnWorlds notOurs = world -> false;
        Predicate<String> notOursAlways = ControlCoreTechnicalCore.floatingOwned(places, notOurs);
        assertThat(notOursAlways.test("test_open_space")).isFalse();
        // Unknown world -> not always day
        assertThat(floatingOwned.test("test_never_seen")).isFalse();
    }

    private static final Fact<Double> UNKNOWN = new Fact.Unknown<>("?");
    private static final Fact<Map<String, Double>> UNKNOWN_AIR = new Fact.Unknown<Map<String, Double>>("?");

    private static PlaceSheet openSpace() {
        return new PlaceSheet(
                "test_open_space",
                "n",
                "none",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                true,
                List.of());
    }

    private static PlaceSheet moon() {
        return new PlaceSheet(
                "test_moon",
                "n",
                "terrain",
                "weather",
                UNKNOWN,
                UNKNOWN,
                UNKNOWN_AIR,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                UNKNOWN,
                false,
                List.of());
    }

    private <T> T proxy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (self, method, arguments) -> {
                    if (method.getName().equals("onStop")) {
                        stops.add((Runnable) arguments[0]);
                    }
                    if (method.getName().equals("register")) {
                        links.add((Link) arguments[0]);
                        return (Subscription) () -> calls.add("closed");
                    }
                    return null;
                }));
    }
}
