package net.ofatech.multiversaltale.domain.model.station;

/** Where the n-th station is: every 256 blocks, filled outward in squares so that 1,000 stay within about 8,000. */
public final class StationGrid {

    private static final int FIRST_X = 1024;
    private static final int APART = 256;

    /** No spot from this one on lies within 30,000 blocks. */
    public static final int END = 120 * 120;

    private StationGrid() {}

    public static int x(int spot) {
        int shell = (int) Math.sqrt(spot);
        int inShell = spot - shell * shell;
        return FIRST_X + APART * (inShell <= shell ? shell : inShell - shell - 1);
    }

    public static int z(int spot) {
        int shell = (int) Math.sqrt(spot);
        int inShell = spot - shell * shell;
        return APART * (inShell <= shell ? inShell : shell);
    }
}
