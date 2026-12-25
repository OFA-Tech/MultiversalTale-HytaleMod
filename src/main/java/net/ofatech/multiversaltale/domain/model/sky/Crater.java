package net.ofatech.multiversaltale.domain.model.sky;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/** The shape of a meteor's crater and what it may break. */
public final class Crater {

    /** Only what nobody builds with: no worked stone, no coloured clay, no paths, farmland or crops. */
    private static final Pattern NATURAL = Pattern.compile(
            "Soil_(Dirt(_(Burnt|Cold|Crystal|Dry|Lush|Poisoned|Wet))?|Grass(_(Burnt|Cold|Deep|Dry|Sunny|Wet))?(_Full)?"
                    + "|([A-Za-z]+_)*Gravel(_(Lime|Mossy|Sand|Sand_Red|Sand_White))?|Sand(_(Ashen|Red|White))?"
                    + "|Pebbles(_Frozen)?|Snow|Ash|Clay|Mud(_Dry)?|Leaves(_Full)?|Needles)"
                    + "|Rock_(Stone(_Mossy)?|Basalt|Sandstone(_(Red|White))?|Shale|Slate|Quartzite|Calcite|Chalk|Marble"
                    + "|Volcanic|Lime)"
                    + "|Plant_(Grass|Leaves|Bush)_\\w+");

    /** Leaves and wild plants, all of them natural; a berry bush is picked like a crop. */
    private static final Pattern FOLIAGE = Pattern.compile("Plant_(Grass|Leaves|Bush(?!_Berry))_\\w+");

    /** The squared radius of each layer, from the top. */
    private static final int[] LAYERS = {4, 2, 1};

    private Crater() {}

    public static boolean natural(String blockId) {
        return NATURAL.matcher(blockId).matches();
    }

    /** What a tornado may take. */
    public static boolean foliage(String blockId) {
        return FOLIAGE.matcher(blockId).matches();
    }

    /** The blocks of the crater under this spot, which is the air above the ground; top first, at most 30. */
    public static List<Spot> blocks(Spot above) {
        List<Spot> blocks = new ArrayList<>();
        for (int down = 0; down < LAYERS.length; down++) {
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    if (x * x + z * z <= LAYERS[down]) {
                        blocks.add(new Spot(
                                above.world(),
                                Math.floor(above.x()) + x,
                                Math.floor(above.y()) - 1 - down,
                                Math.floor(above.z()) + z));
                    }
                }
            }
        }
        return blocks;
    }

    /** Whether a block of {@link #blocks} lies in the crater's floor. */
    public static boolean floor(Spot above, Spot block) {
        return block.y() == Math.floor(above.y()) - LAYERS.length;
    }
}
