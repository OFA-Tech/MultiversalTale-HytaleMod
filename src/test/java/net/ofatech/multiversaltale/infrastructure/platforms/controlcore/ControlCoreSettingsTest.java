package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.ofatech.controlcore.api.Setting;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingScope;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

class ControlCoreSettingsTest {

    private final List<SettingDefinition<?>> registered = new ArrayList<>();
    private Text modName;
    private final List<Consumer<?>> listeners = new ArrayList<>();
    private final Map<String, Object> stored = new HashMap<>();
    private final ControlCoreSettings settings = new ControlCoreSettings(api());

    @Test
    void theWikiListsEverySettingWithItsDefault() throws java.io.IOException {
        List<String> expected = registered.stream()
                .map(setting -> "`" + setting.id() + "` " + written(setting.defaultValue()))
                .toList();
        List<String> wiki = java.nio.file.Files.readAllLines(java.nio.file.Path.of("wiki/Settings.md")).stream()
                .filter(line -> line.contains("| `multiversaltale:"))
                .map(line -> line.split(" \\| "))
                .map(cells -> cells[1] + " " + cells[2])
                .toList();

        assertThat(wiki).containsExactlyInAnyOrderElementsOf(expected);
    }

    private static String written(Object value) {
        if (value instanceof Boolean on) {
            return on ? "on" : "off";
        }
        return value instanceof List<?> list && list.isEmpty() ? "none" : String.valueOf(value);
    }

    @Test
    void everyDangerHasAServerSwitchAndASpeedAndOnlyRadiationShipsOn() {
        assertThat(registered)
                .extracting(setting -> setting.id().toString())
                .containsExactlyInAnyOrder(
                        "multiversaltale:pressure-danger",
                        "multiversaltale:pressure-danger-speed",
                        "multiversaltale:air-danger",
                        "multiversaltale:air-danger-speed",
                        "multiversaltale:cold-danger",
                        "multiversaltale:cold-danger-speed",
                        "multiversaltale:heat-danger",
                        "multiversaltale:heat-danger-speed",
                        "multiversaltale:radiation-danger",
                        "multiversaltale:radiation-danger-speed",
                        "multiversaltale:realism",
                        "multiversaltale:jump-cap",
                        "multiversaltale:drift-drag",
                        "multiversaltale:sky-events",
                        "multiversaltale:weather-storm",
                        "multiversaltale:weather-aurora",
                        "multiversaltale:weather-meteors",
                        "multiversaltale:weather-tornado",
                        "multiversaltale:weather-dust-storm",
                        "multiversaltale:weather-hurts-players",
                        "multiversaltale:weather-breaks-blocks",
                        "multiversaltale:sky-notices",
                        "multiversaltale:my-sky-notices",
                        "multiversaltale:lower-stars",
                        "multiversaltale:my-body-style",
                        "multiversaltale:seasons",
                        "multiversaltale:season-crops",
                        "multiversaltale:year-days",
                        "multiversaltale:moon-eclipses",
                        "multiversaltale:own-moon-pictures",
                        "multiversaltale:call-reach",
                        "multiversaltale:call-wait",
                        "multiversaltale:travel-in-fights",
                        "multiversaltale:survivor-wait",
                        "multiversaltale:safe-return",
                        "multiversaltale:station-hits",
                        "multiversaltale:station-limit",
                        "multiversaltale:station-iron",
                        "multiversaltale:station-copper",
                        "multiversaltale:micro-planet-air",
                        "multiversaltale:ghosts",
                        "multiversaltale:realms-dead",
                        "multiversaltale:example-realm",
                        "multiversaltale:other-universes",
                        "multiversaltale:ghost-range",
                        "multiversaltale:ghost-minutes",
                        "multiversaltale:room-size",
                        "multiversaltale:room-reach",
                        "multiversaltale:room-speed",
                        "multiversaltale:leaky-blocks",
                        "multiversaltale:cold-water");
        assertThat(settings.roomSize()).isEqualTo(4096);
        assertThat(settings.roomReach()).isEqualTo(64);
        assertThat(settings.roomSpeed()).isEqualTo(2000);
        assertThat(settings.leakyBlocks()).isEmpty();
        assertThat(settings.coldWater()).isFalse();
        assertThat(settings.travelInFights()).isFalse();
        assertThat(settings.callReach()).isEqualTo(512);
        assertThat(settings.callWait()).isEqualTo(60);
        assertThat(settings.survivorWait()).isEqualTo(10);
        assertThat(settings.safeReturn()).isFalse();
        assertThat(settings.jumpCap()).isEqualTo(20);
        assertThat(settings.driftDrag()).isZero();
        assertThat(settings.stationLimit()).isEqualTo(1);
        assertThat(settings.stationIron()).isEqualTo(40);
        assertThat(settings.stationCopper()).isEqualTo(20);
        assertThat(settings.microPlanetAir()).isEqualTo(30_000);
        assertThat(settings.ghosts()).isFalse();
        assertThat(settings.realmsDead()).isFalse();
        assertThat(settings.exampleRealm()).isFalse();
        assertThat(settings.otherUniverses()).isFalse();
        assertThat(settings.ghostRange()).isEqualTo(32);
        assertThat(settings.ghostMinutes()).isEqualTo(10);
        assertThat(registered)
                .filteredOn(setting -> setting.id().toString().contains("danger"))
                .allSatisfy(setting -> {
                    String id = setting.id().toString();
                    Object expected = id.endsWith("-speed")
                            ? (Object) 1.0
                            : (Object) id.equals("multiversaltale:radiation-danger");
                    assertThat(setting.scope()).isEqualTo(SettingScope.SERVER);
                    assertThat((Object) setting.defaultValue()).isEqualTo(expected);
                });
    }

    @Test
    void everyTextIsTheSameInTheEnglishFile() {
        Map<String, String> english = Lang.read("en-US");
        List<Text> texts = new ArrayList<>(List.of(modName));
        registered.forEach(setting ->
                texts.addAll(List.of(setting.nameText(), setting.descriptionText(), setting.categoryText())));

        assertThat(texts)
                .allSatisfy(text -> assertThat(english).containsEntry(text.key().orElseThrow(), text.fallback()));
    }

    @Test
    void aDangerThatIsOffHasNoSpeed() {
        stored.put("multiversaltale:cold-danger-speed", 3.0);
        assertThat(settings.speed(Danger.COLD)).isZero();

        stored.put("multiversaltale:cold-danger", true);
        assertThat(settings.speed(Danger.COLD)).isEqualTo(3);
        assertThat(settings.speed(Danger.HEAT)).isZero();
    }

    @Test
    void theHighestJumpIsWhatTheAdminSet() {
        stored.put("multiversaltale:jump-cap", 8);

        assertThat(settings.jumpCap()).isEqualTo(8);
        stored.put("multiversaltale:drift-drag", 25);
        assertThat(settings.driftDrag()).isEqualTo(25);
    }

    @Test
    void coldWaterIsOffByDefaultAndCanBeSwitchedOn() {
        assertThat(settings.coldWater()).isFalse();

        stored.put("multiversaltale:cold-water", true);

        assertThat(settings.coldWater()).isTrue();
    }

    @Test
    void theSwitchesThatProtectPlayersAndWorldsAreWhatTheAdminSet() {
        stored.put("multiversaltale:travel-in-fights", true);
        stored.put("multiversaltale:safe-return", true);
        stored.put("multiversaltale:ghosts", true);
        stored.put("multiversaltale:realms-dead", true);

        assertThat(settings.travelInFights()).isTrue();
        assertThat(settings.safeReturn()).isTrue();
        assertThat(settings.ghosts()).isTrue();
        assertThat(settings.realmsDead()).isTrue();

        assertThat(settings.stationHits()).isTrue();
        stored.put("multiversaltale:station-hits", "off");
        assertThat(settings.stationHits()).isFalse();
    }

    @Test
    void theStationLimitAndPriceAreWhatTheAdminSet() {
        stored.put("multiversaltale:station-limit", 3);
        stored.put("multiversaltale:station-iron", 7);
        stored.put("multiversaltale:station-copper", 0);

        assertThat(settings.stationLimit()).isEqualTo(3);
        assertThat(settings.stationIron()).isEqualTo(7);
        assertThat(settings.stationCopper()).isZero();
    }

    @Test
    void theGhostDistanceAndMinutesAreTheAdminsWithinTheirLimits() {
        stored.put("multiversaltale:ghost-range", 64);
        stored.put("multiversaltale:ghost-minutes", 0);

        assertThat(settings.ghostRange()).isEqualTo(64);
        assertThat(settings.ghostMinutes()).isZero();
        assertThat(registered)
                .filteredOn(setting -> setting.id().toString().contains("ghost-"))
                .extracting(setting -> setting.type().describe())
                .containsExactly("whole number from 8 to 128", "whole number from 0 to 120");
    }

    @Test
    void ourOwnMoonPicturesFollowTheSetting() {
        assertThat(settings.ownMoonPictures()).isFalse();

        stored.put("multiversaltale:own-moon-pictures", true);

        assertThat(settings.ownMoonPictures()).isTrue();
    }

    @Test
    void realismIsBalancedUntilAnAdminChoosesAnother() {
        assertThat(settings.realism()).isEqualTo(Realism.BALANCED);

        stored.put("multiversaltale:realism", "real");
        assertThat(settings.realism()).isEqualTo(Realism.REAL);
        stored.put("multiversaltale:realism", "off");
        assertThat(settings.realism()).isEqualTo(Realism.OFF);
    }

    @Test
    void weatherHurtsNobodyUntilAnAdminSaysSo() {
        assertThat(settings.weatherHurts()).isFalse();
        stored.put("multiversaltale:weather-hurts-players", true);
        assertThat(settings.weatherHurts()).isTrue();

        assertThat(settings.weatherBreaksBlocks()).isFalse();
        stored.put("multiversaltale:weather-breaks-blocks", true);
        assertThat(settings.weatherBreaksBlocks()).isTrue();
    }

    @Test
    void anotherModsSkyEventGetsOneSwitchThatShipsOn() {
        var event = SkyEvent.builder("test:blood_moon", "Blood moon", SkyMoment.NIGHT)
                .build();
        int before = registered.size();

        settings.offerEvent("test", event);
        settings.offerEvent("test", event);

        assertThat(registered).hasSize(before + 1);
        assertThat(settings.skyEvent("test:blood_moon")).isTrue();
        stored.put("multiversaltale:event-test.blood_moon", false);
        assertThat(settings.skyEvent("test:blood_moon")).isFalse();
        assertThat(settings.skyEvent("test:unknown")).isTrue();
    }

    @Test
    void eachKindOfWeatherHasItsOwnSwitch() {
        assertThat(settings.weatherKind(PlanetWeather.STORM)).isTrue();
        stored.put("multiversaltale:weather-storm", false);

        assertThat(settings.weatherKind(PlanetWeather.STORM)).isFalse();
        assertThat(settings.weatherKind(PlanetWeather.AURORA)).isTrue();
        assertThat(settings.weatherKind(PlanetWeather.METEORS)).isTrue();
        stored.put("multiversaltale:weather-meteors", false);
        assertThat(settings.weatherKind(PlanetWeather.METEORS)).isFalse();
        stored.put("multiversaltale:weather-aurora", false);
        assertThat(settings.weatherKind(PlanetWeather.TORNADO)).isTrue();
        stored.put("multiversaltale:weather-tornado", false);
        assertThat(settings.weatherKind(PlanetWeather.TORNADO)).isFalse();
        assertThat(settings.weatherKind(PlanetWeather.DUST_STORM)).isTrue();
        stored.put("multiversaltale:weather-dust-storm", false);
        assertThat(settings.weatherKind(PlanetWeather.DUST_STORM)).isFalse();
        assertThat(settings.weatherKind(PlanetWeather.AURORA)).isFalse();
    }

    @Test
    void tellsWhenRealismChangesUntilClosed() {
        AtomicInteger told = new AtomicInteger();

        var subscription = settings.onRealismChange(told::incrementAndGet);
        List.copyOf(listeners).forEach(listener -> listener.accept(null));
        subscription.close();

        // The fake hears all five: realism, highest jump, length of the year, eclipses and moon pictures.
        assertThat(told).hasValue(5);
        assertThat(listeners).isEmpty();
    }

    @Test
    void tellsAboutEveryChangeUntilClosed() {
        AtomicInteger told = new AtomicInteger();

        var subscription = settings.onDangerChange(told::incrementAndGet);
        List.copyOf(listeners).forEach(listener -> listener.accept(null));
        subscription.close();

        assertThat(told).hasValue(10);
        assertThat(listeners).isEmpty();
    }

    @Test
    void anAddonsDangerGetsItsOwnSwitchThatListenersHearToo() {
        AtomicInteger told = new AtomicInteger();
        var subscription = settings.onDangerChange(told::incrementAndGet);
        Danger toxin = new Danger(
                "my.mod:toxin",
                "mymod.toxin",
                10,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                false,
                true,
                new Danger.Texts("mymod.first", Optional.empty(), "mymod.harm", Optional.empty()));

        settings.offer(toxin);
        settings.offer(toxin);

        assertThat(registered)
                .extracting(setting -> setting.id().toString())
                .filteredOn(id -> id.contains("toxin"))
                .containsExactly("multiversaltale:my.mod.toxin-danger", "multiversaltale:my.mod.toxin-danger-speed");
        assertThat(settings.speed(toxin)).isZero();
        stored.put("multiversaltale:my.mod.toxin-danger", true);
        assertThat(settings.speed(toxin)).isEqualTo(1);
        List.copyOf(listeners).forEach(listener -> listener.accept(null));
        assertThat(told).hasValue(12);
        subscription.close();
        assertThat(listeners).isEmpty();
    }

    private SettingsApi api() {
        return fake(SettingsApi.class, (method, arguments) -> switch (method) {
            case "register" -> {
                SettingDefinition<?> definition = (SettingDefinition<?>) arguments[0];
                registered.add(definition);
                yield Result.success(handle(definition));
            }
            case "setModName" -> {
                modName = (Text) arguments[1];
                yield null;
            }
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private Setting<?> handle(SettingDefinition<?> definition) {
        return fake(Setting.class, (method, arguments) -> switch (method) {
            // A player's own value is stored under the setting and the player.
            case "get" ->
                stored.getOrDefault(
                        definition.id() + (arguments == null ? "" : "@" + arguments[0]), definition.defaultValue());
            case "onChange" -> {
                Consumer<?> listener = (Consumer<?>) arguments[0];
                listeners.add(listener);
                yield (Subscription) () -> listeners.remove(listener);
            }
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (proxy, method, arguments) -> answer.to(method.getName(), arguments)));
    }

    private interface Answer {
        Object to(String method, Object[] arguments);
    }

    @Test
    void anAdminStaysWithinTheseLimits() {
        assertThat(type("pressure-danger-speed")).isEqualTo(SettingType.decimal(0.1, 10));
        assertThat(type("room-reach")).isEqualTo(SettingType.integer(8, 127));
        assertThat(type("room-size")).isEqualTo(SettingType.integer(64, 32_768));
        assertThat(type("year-days")).isEqualTo(SettingType.integer(0, 364));
        assertThat(type("station-limit")).isEqualTo(SettingType.integer(1, 10));
        assertThat(type("micro-planet-air")).isEqualTo(SettingType.integer(1, 1_000_000));
    }

    @Test
    void moreEclipsesIsOnlyTheMoreChoiceAndRealIsTheDefault() {
        assertThat(settings.moreEclipses()).isFalse();

        stored.put("multiversaltale:moon-eclipses", "more");
        assertThat(settings.moreEclipses()).isTrue();

        stored.put("multiversaltale:moon-eclipses", "real");
        assertThat(settings.moreEclipses()).isFalse();
    }

    @Test
    void aPlayersOwnNoticeSwitchDecidesSkyNoticesFor() {
        var ana = net.ofatech.multiversaltale.domain.model.PlayerId.of(java.util.UUID.randomUUID());
        var ben = net.ofatech.multiversaltale.domain.model.PlayerId.of(java.util.UUID.randomUUID());
        stored.put(
                "multiversaltale:my-sky-notices@" + net.ofatech.controlcore.domain.model.PlayerId.of(ana.value()),
                false);

        assertThat(settings.skyNoticesFor(ana)).isFalse();
        assertThat(settings.skyNoticesFor(ben)).isTrue();
    }

    @Test
    void aFailedSendTellsWhoWatchesTheRulesAtOnce() {
        AtomicInteger told = new AtomicInteger();
        var subscription = settings.onRealismChange(told::incrementAndGet);
        stored.put("multiversaltale:own-moon-pictures", true);

        settings.moonPicturesFailed();

        assertThat(told).hasValue(1);
        subscription.close();
        settings.moonPicturesFailed();
        assertThat(told).hasValue(1);
    }

    @Test
    void aFailureIsForgottenOnceTheSettingHasBeenOffAndIsOnAgain() {
        stored.put("multiversaltale:own-moon-pictures", true);
        settings.moonPicturesFailed();
        assertThat(settings.ownMoonPictures()).isFalse();

        stored.put("multiversaltale:own-moon-pictures", false);
        assertThat(settings.ownMoonPictures()).isFalse();
        stored.put("multiversaltale:own-moon-pictures", true);

        assertThat(settings.ownMoonPictures()).isTrue();
    }

    @Test
    void aYearShorterThanEightDaysCountsAsEight() {
        assertThat(settings.yearDays()).isZero();

        stored.put("multiversaltale:year-days", 3);

        assertThat(settings.yearDays()).isEqualTo(8);
    }

    @Test
    void moonPicturesThatFailedStayOffWithTheirMonth() {
        stored.put("multiversaltale:own-moon-pictures", true);

        settings.moonPicturesFailed();

        assertThat(settings.ownMoonPictures()).isFalse();
    }

    private Object type(String key) {
        return registered.stream()
                .filter(setting -> setting.id().toString().equals("multiversaltale:" + key))
                .findFirst()
                .orElseThrow()
                .type();
    }
}
