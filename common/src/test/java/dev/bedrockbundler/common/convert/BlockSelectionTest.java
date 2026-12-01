package dev.bedrockbundler.common.convert;

import dev.bedrockbundler.common.java.JavaModel;
import dev.bedrockbundler.common.spec.BlockSpec;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockSelectionTest {

    private static JavaModel model(JavaModel.Element... elements) {
        return new JavaModel(JavaModel.Kind.ELEMENTS, Map.of(), List.of(elements), Map.of());
    }

    private static JavaModel.Element element(float[] from, float[] to, JavaModel.Rotation rotation) {
        return new JavaModel.Element(from, to, rotation, Map.of());
    }

    @Test
    void selectionFollowsTheModel() {
        // a crop plane 2..14 wide, 12 high, off-centre in X: Bedrock X is mirrored
        float[] box = BlockConverter.selectionBox(model(element(new float[]{2, 0, 8}, new float[]{14, 12, 8}, null),
                element(new float[]{3, 0, 4}, new float[]{3, 12, 12}, null)));
        assertArrayEquals(new float[]{-6, 0, -4, 12, 12, 8}, box, 1e-4f);
    }

    @Test
    void smallModelsGetHalfABlock() {
        // a 2 px sprout in the corner: at least 8 px on each axis, kept inside the block
        float[] box = BlockConverter.selectionBox(model(element(new float[]{14, 0, 0}, new float[]{16, 2, 1}, null)));
        assertArrayEquals(new float[]{-8, 0, -8, 8, 8, 8}, box, 1e-4f);
    }

    @Test
    void tallModelsAreClippedToTheBlock() {
        float[] box = BlockConverter.selectionBox(model(element(new float[]{-4, -1, 0}, new float[]{20, 30, 16}, null)));
        assertArrayEquals(new float[]{-8, 0, -8, 16, 16, 16}, box, 1e-4f);
    }

    @Test
    void rotatedElementsCountWithTheirRotation() {
        // a 16 px plane at x = 8 turned 45 degrees around Y spans 2.34..13.66 in X and Z
        float[] box = BlockConverter.selectionBox(model(element(new float[]{8, 0, 0}, new float[]{8, 16, 16},
                new JavaModel.Rotation(new float[]{8, 8, 8}, "y", 45, false))));
        assertEquals(11.3137f, box[3], 1e-3f);
        assertEquals(16, box[4], 1e-4f);
    }

    @Test
    void tripwireIsPassable() {
        assertTrue(BlockConverter.isPassable("minecraft:tripwire[attached=false,disarmed=false,east=false,north=true,"
                + "powered=false,south=false,west=false]"));
        assertFalse(BlockConverter.isPassable("minecraft:note_block[instrument=banjo,note=3,powered=false]"));
    }

    @Test
    void mappingWritesTheBoxes() {
        BlockSpec spec = new BlockSpec("crop", "minecraft:tripwire[attached=false,disarmed=false,east=false,north=true,"
                + "powered=false,south=false,west=false]", null, "geometry.crop", Map.of(), 0, 0, 0, 0,
                new float[]{-6, 0, -6, 12, 10, 12}, true);
        var entry = BlockMappingWriter.write(List.of(spec)).getAsJsonObject("blocks").getAsJsonObject("minecraft:tripwire")
                .getAsJsonObject("state_overrides")
                .getAsJsonObject("attached=false,disarmed=false,east=false,north=true,powered=false,south=false,west=false");
        assertEquals(10, entry.getAsJsonObject("selection_box").getAsJsonArray("size").get(1).getAsFloat());
        assertEquals(0, entry.getAsJsonObject("collision_box").getAsJsonArray("size").get(1).getAsFloat());
    }
}
