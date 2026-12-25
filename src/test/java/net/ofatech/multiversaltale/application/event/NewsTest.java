package net.ofatech.multiversaltale.application.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.ofatech.multiversaltale.application.component.Turn;
import net.ofatech.multiversaltale.domain.event.DayStarted;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** What is told from a timer must never hold up the timers, whatever a listener does. */
class NewsTest {

    private final RecordingLog log = new RecordingLog();
    private final Turn turn = new Turn();
    private final DomainEventBus bus = new DomainEventBus(log);
    private final CountDownLatch release = new CountDownLatch(1);
    private final CountDownLatch entered = new CountDownLatch(1);
    private final List<String> heard = new CopyOnWriteArrayList<>();

    NewsTest() {
        bus.handOffWhen(turn::held);
    }

    @AfterEach
    void stop() {
        release.countDown();
        bus.clear();
    }

    @Test
    void aListenerThatHangsStopsNoOtherTask() throws Exception {
        hang();

        within5Seconds(() -> turn.run(() -> bus.publish(new DayStarted("one"))));
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
        within5Seconds(() -> turn.run(() -> heard.add("another task")));

        assertThat(heard).containsExactly("one", "another task");
    }

    @Test
    void theNewsKeepsItsOrderAndAThreadOfItsOwn() throws Exception {
        List<Thread> threads = new CopyOnWriteArrayList<>();
        CountDownLatch all = new CountDownLatch(50);
        bus.subscribe(DayStarted.class, event -> {
            heard.add(event.world());
            threads.add(Thread.currentThread());
            all.countDown();
        });

        turn.run(() -> {
            for (int i = 0; i < 50; i++) {
                bus.publish(new DayStarted("" + i));
            }
        });

        assertThat(all.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(heard).isSortedAccordingTo(java.util.Comparator.comparingInt(Integer::parseInt));
        assertThat(threads).containsOnly(threads.get(0)).doesNotContain(Thread.currentThread());
    }

    @Test
    void whatIsToldElsewhereIsToldAtOnce() {
        bus.subscribe(DayStarted.class, event -> heard.add(event.world()));

        bus.publish(new DayStarted("one"));

        assertThat(heard).containsExactly("one");
    }

    @Test
    void aFullQueueLosesTheNewestAndSaysSoOnce() throws Exception {
        hang();
        turn.run(() -> bus.publish(new DayStarted("first")));
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();

        turn.run(() -> {
            for (int i = 0; i < 1100; i++) {
                bus.publish(new DayStarted("" + i));
            }
        });

        assertThat(log.lines).filteredOn(line -> line.startsWith("WARN")).hasSize(1);
        release.countDown();
        CompletableFuture<Void> drained = CompletableFuture.runAsync(() -> {
            while (heard.size() < 1001) {
                Thread.onSpinWait();
            }
        });
        drained.get(5, TimeUnit.SECONDS);
        assertThat(heard).hasSize(1001).endsWith("999");
    }

    @Test
    void aListenerThatThrowsStopsNoLaterEvent() throws Exception {
        CountDownLatch second = new CountDownLatch(1);
        bus.subscribe(DayStarted.class, event -> {
            if (event.world().equals("one")) {
                throw new AssertionError("broken");
            }
            second.countDown();
        });

        turn.run(() -> {
            bus.publish(new DayStarted("one"));
            bus.publish(new DayStarted("two"));
        });

        assertThat(second.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void aTurnCanPublishWhileTheStopWaits() throws Exception {
        hang();
        turn.run(() -> bus.publish(new DayStarted("one")));
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Void> stopping = CompletableFuture.runAsync(bus::clear);
        Thread.sleep(200);

        long start = System.nanoTime();
        turn.run(() -> bus.publish(new DayStarted("late")));

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
        stopping.get(5, TimeUnit.SECONDS);
    }

    @Test
    void stoppingDoesNotWaitForAListenerThatHangs() throws Exception {
        hang();
        turn.run(() -> bus.publish(new DayStarted("one")));
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();

        long start = System.nanoTime();
        bus.clear();

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(4));
    }

    @Test
    void aTurnStillRunningAfterTheStopStartsNoNewThread() {
        hang();
        bus.clear();
        long before = newsThreads();

        turn.run(() -> bus.publish(new DayStarted("late")));

        assertThat(newsThreads()).isEqualTo(before);
    }

    private static long newsThreads() {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(thread -> thread.getName().equals("MultiversalTale news"))
                .count();
    }

    private void hang() {
        bus.subscribe(DayStarted.class, event -> {
            heard.add(event.world());
            entered.countDown();
            try {
                // Deaf to interrupts, as another mod's code may be.
                while (!release.await(10, TimeUnit.SECONDS)) {
                    Thread.onSpinWait();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private static void within5Seconds(Runnable work) throws Exception {
        CompletableFuture.runAsync(work).get(5, TimeUnit.SECONDS);
    }
}
