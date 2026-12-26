package net.ofatech.multiversaltale.domain.ports.system;

/** Work that no world's thread has to wait for. */
@FunctionalInterface
public interface Workers {

    /** Runs it soon, off the thread that asks. It must touch nothing another thread changes. */
    void aside(Runnable work);
}
