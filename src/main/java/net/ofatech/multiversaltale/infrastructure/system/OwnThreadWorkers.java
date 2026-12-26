package net.ofatech.multiversaltale.infrastructure.system;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.ofatech.multiversaltale.domain.ports.system.Workers;

/** One thread of our own, which ends when there is nothing to do, so a server that stops does not wait for it. */
public final class OwnThreadWorkers implements Workers {

    private final ThreadPoolExecutor thread =
            new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), work -> {
                Thread worker = new Thread(work, "MultiversalTale work");
                worker.setDaemon(true);
                return worker;
            });

    public OwnThreadWorkers() {
        thread.allowCoreThreadTimeOut(true);
    }

    @Override
    public void aside(Runnable work) {
        thread.execute(work);
    }
}
