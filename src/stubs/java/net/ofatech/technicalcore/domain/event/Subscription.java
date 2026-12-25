package net.ofatech.technicalcore.domain.event;

@FunctionalInterface
public interface Subscription extends AutoCloseable {

    @Override
    void close();
}
