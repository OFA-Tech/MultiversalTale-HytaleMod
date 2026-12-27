package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

/** The model asset that draws a body: {@code Server/Models/MultiversalTale/MT_Body_<name>.json}. */
final class HytaleSkyModels {

    static final String OTHER = "MT_Body_Other";

    private HytaleSkyModels() {}

    /** Hytale's asset-key rule: uppercase the first letter and the first letter after each "_". */
    static String toHytaleKey(String key) {
        if (key.isEmpty()) {
            return key;
        }
        char[] out = key.toCharArray();
        boolean next = true;
        for (int i = 0; i < out.length; i++) {
            if (next) {
                out[i] = Character.toUpperCase(out[i]);
            }
            next = out[i] == '_';
        }
        return new String(out);
    }

    static String of(String body) {
        String key =
                body.startsWith("multiversaltale:") ? "MT_Body_" + body.substring("multiversaltale:".length()) : OTHER;
        return toHytaleKey(key);
    }
}
