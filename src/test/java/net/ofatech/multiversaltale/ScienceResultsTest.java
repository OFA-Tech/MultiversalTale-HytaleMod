package net.ofatech.multiversaltale;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.application.place.PlaceExposure;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Exposure;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Eclipse;
import net.ofatech.multiversaltale.domain.model.sky.EclipseKind;
import net.ofatech.multiversaltale.domain.model.sky.EclipseLimits;
import net.ofatech.multiversaltale.domain.model.sky.EclipseRate;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.model.space.Pull;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every number these classes gave before their formulas came from ScienceCore, to the last digit. A difference means a
 * result changed: the file of expected lines is never regenerated to make this pass.
 */
class ScienceResultsTest {

    @TempDir
    private Path folder;

    private final List<String> lines = new ArrayList<>();

    @Test
    void exposure() throws IOException {
        List<Fact<Double>> pressures = facts(null, 0.0, 6265.999, 6266.0, 101_325.0);
        List<Fact<Double>> shades = facts(null, 0.0, 116.15, null, 273.15, 500.0);
        List<Fact<Double>> days = facts(172.0, null, 318.15, null, 394.15, 273.15);
        for (Fact<Double> pressure : pressures) {
            for (Air air : Air.values()) {
                for (int i = 0; i < shades.size(); i++) {
                    for (Fact<Double> light : facts(null, 0.0, 50.0, 586.2, 1361.0, 9000.0)) {
                        for (boolean inSun : new boolean[] {false, true}) {
                            add(
                                    "of " + text(pressure) + " " + air + " " + i + " " + text(light) + " " + inSun,
                                    Exposure.of(
                                            pressure,
                                            air,
                                            shades.get(i),
                                            days.get(i),
                                            light,
                                            pressures.get(0),
                                            inSun,
                                            false));
                        }
                    }
                }
            }
        }
        for (Fact<Double> radiation : facts(null, 0.0, 1.0, 999.9, 1000.0, 5000.0)) {
            add(
                    "radiation " + text(radiation),
                    Exposure.of(
                            pressures.get(0),
                            Air.UNKNOWN,
                            days.get(1),
                            days.get(1),
                            days.get(1),
                            radiation,
                            false,
                            false));
        }
        same("exposure");
    }

    @Test
    void air() throws IOException {
        List<Fact<Map<String, Double>>> mixes = new ArrayList<>();
        mixes.add(new Fact.Unknown<>("no"));
        for (Map<String, Double> mix : List.of(
                Map.of("O2", 0.0),
                Map.of("O2", 0.21, "N2", 0.78),
                Map.of("O2", 1.0),
                Map.of("O2", 1.001),
                Map.of("CO2", 0.95),
                Map.of("CO2", 1.001),
                Map.of("CO2", 0.1))) {
            mixes.add(known(mix));
        }
        for (Fact<Double> pressure : facts(
                null, 0.0, 15_999.0, 16_000.0, 17_777.0, 76_190.47619047618, 101_325.0, 160_000.0, 160_001.0, 9e6)) {
            for (Fact<Map<String, Double>> mix : mixes) {
                lines.add(text(pressure) + " " + mixes.indexOf(mix) + " " + Air.of(pressure, mix));
            }
        }
        same("air");
    }

    @Test
    void pull() throws IOException {
        for (Fact<Double> gravity : facts(null, 0.0, 0.0001, 1.62, 3.72, 9.80665, 274.0)) {
            for (double radius : new double[] {1, 64, 1000.5}) {
                List<Pull> pulls =
                        Pull.of(List.of(new Body("a", new Vec(3, -7, 11), radius)), place -> Optional.of(gravity));
                for (double radii : new double[] {0, 0.3, 0.999999999, 1, 1.000000001, 2, 3.7, 7.999999, 8, 8.000001}) {
                    for (Vec way : List.of(new Vec(1, 0, 0), new Vec(1, 2, -3))) {
                        Vec spot = new Vec(3, -7, 11).plus(way.withLength(radii * radius));
                        lines.add(
                                text(gravity) + " " + radius + " " + radii + " " + way + " " + Pull.total(pulls, spot));
                    }
                }
            }
        }
        same("pull");
    }

    @Test
    void sky() throws IOException {
        SkyBody sun = body("sun");
        SkyBody earth = body("earth");
        SkyBody moon = body("moon");
        Optional<EclipseLimits> limits = EclipseLimits.of(sun, earth, moon);
        lines.add("limits " + limits.orElseThrow());
        for (double[] edge : new double[][] {{1, 1}, {10, 1}, {1000, 1000.0001}}) {
            lines.add(
                    "odd " + EclipseLimits.of(ball(edge[0], edge[1]), ball(edge[0], edge[1]), ball(edge[0], edge[1])));
        }
        lines.add("unknown " + EclipseLimits.of(sun, earth, ball(1, 1).withoutOrbit()));
        EclipseLimits real = limits.orElseThrow();
        // The same discs seen with the Moon's the larger, so that a total cover is reached too.
        EclipseLimits large =
                new EclipseLimits(real.solar(), real.lunar(), real.total(), real.tilt(), real.moon(), real.sun());
        for (EclipseLimits known : List.of(real, large)) {
            for (Month month : Month.values()) {
                for (EclipseRate rate : EclipseRate.values()) {
                    for (OptionalInt year : List.of(OptionalInt.empty(), OptionalInt.of(96))) {
                        sky(known, month, rate, year);
                    }
                }
            }
        }
        same("sky");
    }

    private void sky(EclipseLimits limits, Month month, EclipseRate rate, OptionalInt year) {
        SkyModel model;
        try {
            model = new SkyModel(new SkyRules(month, month != Month.FIVE, year, rate), Optional.of(limits));
        } catch (IllegalArgumentException noSuchSetting) {
            return;
        }
        String name = limits.sun() + " " + month + " " + rate + " " + year;
        for (double part : new double[] {0, 1e-9, 0.1, 0.25, 0.49, 0.5, 0.75, 0.999999999, 1}) {
            lines.add(name + " central " + part + " " + model.centralSunCovered(part));
        }
        for (double day : new double[] {0, 0.5, 100.25, 739_000.9}) {
            lines.add(name + " day " + day + " " + model.moonAngle(day) + " " + model.drawnLight(day) + " "
                    + model.yearPart(day) + " " + model.moonClock(day));
        }
        for (EclipseKind kind : EclipseKind.values()) {
            lines.add(name + " wait " + kind + " " + model.longestWait(kind));
            double day = 739_000;
            for (int i = 0; i < 6; i++) {
                Optional<Eclipse> found = model.nextEclipse(kind, day);
                if (found.isEmpty()) {
                    break;
                }
                Eclipse next = found.get();
                lines.add(name + " " + next);
                double length = next.end() - next.start();
                for (double at : new double[] {-0.001, 0, 1e-7, 0.25, 0.5, 0.75, 0.9999999, 1}) {
                    lines.add(name + " covered " + at + " " + model.sunCovered(next.start() + at * length));
                }
                day = next.end();
            }
        }
    }

    @Test
    void placeExposure() throws IOException {
        PlaceExposure exposure = new PlaceExposure(null, null);
        for (PlaceSheet place : new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog())
                .load()
                .places()) {
            add(place.id(), exposure.worst(place));
        }
        same("place-exposure");
    }

    private SkyBody body(String id) {
        return new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog())
                .load().sky().stream()
                        .filter(body -> body.id().equals("multiversaltale:" + id))
                        .findFirst()
                        .orElseThrow();
    }

    private static SkyBody ball(double radius, double distance) {
        return new SkyBody(
                "test:ball",
                "ball",
                known(radius),
                known(0.0),
                Optional.of(new Orbit("test:ball", known(distance), known(1.0), known(5.0), false)),
                Optional.empty());
    }

    private static <T> Fact<T> known(T value) {
        return new Fact.Known<>(value, "a test", Optional.empty(), true);
    }

    private static List<Fact<Double>> facts(Double... values) {
        List<Fact<Double>> facts = new ArrayList<>();
        for (Double value : values) {
            facts.add(value == null ? new Fact.Unknown<>("no") : known(value));
        }
        return facts;
    }

    private static String text(Fact<Double> fact) {
        return fact instanceof Fact.Known<Double> known ? known.value().toString() : "?";
    }

    private void add(String name, Exposure exposure) {
        Map<String, Double> strengths = new LinkedHashMap<>();
        for (Danger danger : Danger.OURS) {
            if (exposure.strengths().containsKey(danger)) {
                strengths.put(danger.id(), exposure.strength(danger));
            }
        }
        lines.add(name + " " + strengths);
    }

    private void same(String name) throws IOException {
        Path now = Path.of("build", "science", name + ".txt");
        Files.createDirectories(now.getParent());
        Files.write(now, lines);
        try (InputStream file = getClass().getResourceAsStream("/science/" + name + ".txt")) {
            assertThat(file).as("expected lines of " + name).isNotNull();
            List<String> before = new String(file.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .collect(Collectors.toList());
            assertThat(lines).containsExactlyElementsOf(before);
        }
    }
}
