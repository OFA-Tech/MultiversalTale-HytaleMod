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

    static final String OTHER_BLOCKY = "MT_Blocky_Other";

    static String of(String body) {
        return of(body, false);
    }

    /** The stars below are no body, so both styles show the same ones. */
    static String of(String body, boolean blocky) {
        boolean cube = blocky && !body.equals("multiversaltale:lower_stars");
        if (!body.startsWith("multiversaltale:")) {
            return cube ? OTHER_BLOCKY : OTHER;
        }
        String style = cube ? "MT_Blocky_" : "MT_Body_";
        return toHytaleKey(style + body.substring("multiversaltale:".length()));
    }
}
