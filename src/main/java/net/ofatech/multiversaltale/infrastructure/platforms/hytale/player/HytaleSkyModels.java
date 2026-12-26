package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

/** The model asset that draws a body: {@code Server/Models/MultiversalTale/MT_Body_<name>.json}. */
final class HytaleSkyModels {

    static final String OTHER = "MT_Body_Other";

    private HytaleSkyModels() {}

    static String of(String body) {
        return body.startsWith("multiversaltale:") ? "MT_Body_" + body.substring("multiversaltale:".length()) : OTHER;
    }
}
