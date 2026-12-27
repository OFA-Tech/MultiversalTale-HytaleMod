package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.place.Spot;

public interface GravityPower {
    Runnable connect(Consumer consumer);

    interface Consumer {
        long wants(Spot block);

        void delivered(Spot block, long joules);

        void power(boolean installed, boolean linked);
    }
}
