package net.ofatech.multiversaltale.fakes;

import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.ports.game.Menu;
import net.ofatech.multiversaltale.domain.ports.game.MenuPage;

public final class FakeMenuPage implements MenuPage {

    public Menu menu;

    @Override
    public Subscription show(Menu shown) {
        menu = shown;
        return () -> menu = null;
    }
}
