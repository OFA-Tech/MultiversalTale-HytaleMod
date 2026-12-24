package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Optional;
import java.util.function.Function;

/**
 * What one file of an admin does to the entry with its id. It is kept as a change, because the addon that brings the entry may
 * start later.
 *
 * @param change gets the entry of the mod, or empty if there is none, and gives the one to use; throws
 *     {@link IllegalArgumentException} if the result would be wrong; null switches the entry off
 */
public record EntryChange<T>(String file, String id, Function<Optional<T>, T> change) {}
