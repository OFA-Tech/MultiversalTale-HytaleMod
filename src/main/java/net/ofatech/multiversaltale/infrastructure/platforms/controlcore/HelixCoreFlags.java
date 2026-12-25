package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.helixcore.api.HelixCoreApi;

/** The only class that names HelixCore's types: touch it only from the link with HelixCore. */
final class HelixCoreFlags {

    private HelixCoreFlags() {}

    /** Can wait for HelixCore to write a file, so never call it from a turn. */
    static boolean has(String flag) {
        return HelixCoreApi.get().flags().has(flag);
    }
}
