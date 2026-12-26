package net.ofatech.multiversaltale.api;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BaseResult;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;

/**
 * Launch bases. The actor must be an online player with the permission {@code ofatech.multiversaltale.launchbase};
 * each call completes off the calling thread and also tells the actor what happened.
 */
public interface LaunchBasesApi {

    List<LaunchBase> list();

    /** In front of the actor, the way they look. */
    CompletableFuture<BaseResult> place(PlayerId actor);

    /** The base beside the actor. Without {@code confirmed} it only checks, and answers {@code ASK}. */
    CompletableFuture<BaseResult> remove(PlayerId actor, boolean confirmed);
}
