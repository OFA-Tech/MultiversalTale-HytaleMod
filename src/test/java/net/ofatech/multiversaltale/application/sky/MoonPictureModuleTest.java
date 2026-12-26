package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.ports.game.MoonPictures;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class MoonPictureModuleTest {

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeSkyWorlds worlds = new FakeSkyWorlds();
    private final FakeWorldClocks clocks = new FakeWorldClocks();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final PlayerId ana = new PlayerId(UUID.randomUUID());
    private final List<String> sent = new ArrayList<>();
    private final Set<PlayerId> inMain = new HashSet<>();
    private boolean breaks;
    private boolean mismatch;
    private final Set<PlayerId> failing = new HashSet<>();
    private final List<PlayerId> shownTo = new ArrayList<>();

    private final MoonPictureModule module = new MoonPictureModule(worlds, clocks, new MoonPictures() {
        @Override
        public void show(PlayerId player, Map<Integer, MoonPhase> bySlot) {
            if (mismatch) {
                throw new MoonPictures.Mismatch("no");
            }
            if (breaks || failing.contains(player)) {
                throw new IllegalStateException("no");
            }
            shownTo.add(player);
            assertThat(bySlot).containsOnlyKeys(0, 1, 2, 3, 4);
            sent.add("show");
        }

        @Override
        public void restore(PlayerId player) {
            sent.add("restore");
        }
    });

    @Test
    void theNextFiveNightsGetTheirTruePhaseWhereHytaleDrawsThem() {
        SkyModel model = new SkyModel(
                SkyRules.of(
                                net.ofatech.multiversaltale.domain.model.place.Realism.BALANCED,
                                true,
                                Month.NINE,
                                java.util.OptionalInt.empty())
                        .orElseThrow(),
                Optional.empty());
        double noon = SkyModel.days(LocalDate.of(2027, 1, 1).atTime(12, 30));

        Map<Integer, MoonPhase> pictures = model.pictures(noon);

        for (int night = 0; night < 5; night++) {
            double midnight = Math.round(noon) + night;
            int slot = (LocalDate.of(2027, 1, 1).plusDays(night).getDayOfYear() - 1) % 5;
            assertThat(pictures.get(slot)).isEqualTo(model.drawnPhase(midnight));
        }
    }

    @Test
    void theyAreSentOnceGivenBackOnLeavingTheMainWorldAndSentAgainOnReturn() {
        start();
        turn();
        turn();
        assertThat(sent).containsExactly("show");

        inMain.clear();
        turn();
        inMain.add(ana);
        turn();
        assertThat(sent).containsExactly("show", "restore", "show");

        events.publish(new PlayerLeft(new PlayerInfo(ana, "Ana")));
        turn();
        assertThat(sent).containsExactly("show", "restore", "show", "show");
    }

    @Test
    void theyAreSentAgainOnlyAfterFiveNights() {
        start();
        turn();
        clocks.main = clocks.main.plusDays(4);
        turn();
        assertThat(sent).containsExactly("show");

        clocks.main = clocks.main.plusDays(1);
        turn();
        assertThat(sent).containsExactly("show", "show");
    }

    @Test
    void switchedOffEverybodyGetsHytalesBack() {
        start();
        turn();
        settings.ownMoonPictures = false;
        turn();
        turn();

        assertThat(sent).containsExactly("show", "restore");
    }

    @Test
    void picturesThatDoNotMatchSwitchThemOffForEverybodyAtOnce() {
        start();
        mismatch = true;
        turn();
        turn();

        assertThat(settings.ownMoonPictures()).isFalse();
        assertThat(SkySettings.rules(settings).orElseThrow().ownPictures()).isFalse();
        assertThat(sent).containsExactly("restore");
    }

    @Test
    void afterAFailureTheSkyRulesAreTheFiveDayMonthOfHytale() {
        settings.moreEclipses = true;
        start();
        assertThat(SkySettings.rules(settings).orElseThrow().month()).isEqualTo(Month.NINE);

        mismatch = true;
        turn();

        assertThat(SkySettings.rules(settings).orElseThrow().month()).isEqualTo(Month.FIVE);
    }

    @Test
    void theEclipseChoiceDecidesTheLongMonthOfOurOwnPictures() {
        settings.ownMoonPictures = true;

        assertThat(SkySettings.rules(settings).orElseThrow().month()).isEqualTo(Month.TWENTY_NINE);
        settings.moreEclipses = true;
        assertThat(SkySettings.rules(settings).orElseThrow().month()).isEqualTo(Month.NINE);
    }

    @Test
    void shuttingDownGivesHytalesPicturesBackToEverybody() {
        start();
        turn();

        module.shutdown();

        assertThat(sent).containsExactly("show", "restore");
    }

    @Test
    void onePlayerWhoCannotBeSentToIsSkippedAndTheOthersGetThem() {
        PlayerId ben = new PlayerId(UUID.randomUUID());
        start();
        inMain.add(ben);
        failing.add(ana);
        for (int i = 0; i < 100; i++) {
            turn();
        }

        assertThat(shownTo).containsExactly(ben);
        assertThat(settings.ownMoonPictures()).isTrue();
    }

    @Test
    void aSendThatFailedOnceIsTriedAgain() {
        start();
        breaks = true;
        turn();
        breaks = false;
        turn();
        turn();

        assertThat(shownTo).containsExactly(ana);
    }

    @Test
    void sendsThatKeepFailingSwitchThemOff() {
        start();
        inMain.add(new PlayerId(UUID.randomUUID()));
        inMain.add(new PlayerId(UUID.randomUUID()));
        inMain.add(new PlayerId(UUID.randomUUID()));
        breaks = true;
        for (int i = 0; i < 3; i++) {
            turn();
        }

        assertThat(settings.ownMoonPictures()).isFalse();
    }

    private void start() {
        settings.ownMoonPictures = true;
        inMain.add(ana);
        worlds.players.put("default", inMain);
        clocks.main = LocalDate.of(2027, 1, 1).atTime(12, 30);
        module.watch(settings, events, new RecordingLog());
    }

    private void turn() {
        module.turn();
    }
}
