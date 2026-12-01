package dev.bedrockbundler.common.convert;

import dev.bedrockbundler.common.ResourceId;
import dev.bedrockbundler.common.bedrock.GeometryConverter;
import dev.bedrockbundler.common.bedrock.Textures;
import dev.bedrockbundler.common.input.IaBlock;
import dev.bedrockbundler.common.java.JavaModel;
import dev.bedrockbundler.common.java.ModelResolver;
import dev.bedrockbundler.common.spec.BlockSpec;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Turns ItemsAdder blocks into Geyser custom blocks. ItemsAdder stores every custom block as a specific
 * vanilla state (note block, mushroom block, chorus plant, tripwire); the Java pack's blockstate file tells
 * which model that state shows, and Geyser swaps the state for a Bedrock custom block.
 */
public final class BlockConverter {

    private static final List<String> CUBE_FACES = List.of("down", "up", "north", "south", "west", "east");

    private final ConversionContext ctx;

    public BlockConverter(ConversionContext ctx) {
        this.ctx = ctx;
    }

    public BlockSpec convert(IaBlock block) {
        String javaState = normalizeState(block.javaState());
        ModelResolver.Variant variant = ctx.models().blockVariant(javaState);
        if (variant == null) {
            ctx.log().warn("Block " + block.id() + ": no blockstate variant for " + javaState + "; skipped");
            return null;
        }
        JavaModel model = ctx.models().model(variant.model());
        if (model.kind() != JavaModel.Kind.ELEMENTS || model.elements().isEmpty()) {
            ctx.log().warn("Block " + block.id() + ": model " + variant.model() + " has no elements; skipped");
            return null;
        }

        String name = ResourceId.parse(block.id()).flat();
        Map<String, BlockSpec.Material> materials = new LinkedHashMap<>();
        String geometry = null;
        float[] selectionBox = null;

        if (isFullCube(model)) {
            JavaModel.Element cube = model.elements().get(0);
            for (String face : CUBE_FACES) {
                materials.put(face, material(cube.faces().get(face).texture()));
            }
            materials.put("*", materials.get("north"));
        } else {
            geometry = "geometry." + ConversionContext.NAMESPACE + ".block." + name;
            Map<String, String> instanceByTexture = new LinkedHashMap<>();
            for (JavaModel.Element element : model.elements()) {
                for (JavaModel.Face face : element.faces().values()) {
                    if (face.texture() != null) {
                        instanceByTexture.computeIfAbsent(face.texture(), t -> "m" + instanceByTexture.size());
                    }
                }
            }
            instanceByTexture.forEach((texture, instance) -> materials.put(instance, material(texture)));
            if (!materials.isEmpty()) {
                materials.put("*", materials.values().iterator().next());
            }
            ctx.bedrockPack().json("models/blocks/" + ConversionContext.NAMESPACE + "/" + name + ".geo.json",
                    GeometryConverter.block(geometry, model,
                            face -> face.texture() == null ? null : instanceByTexture.get(face.texture())));
            if (variant.x() == 0 && variant.y() == 0) {
                selectionBox = selectionBox(model);
            }
        }

        return new BlockSpec(name, javaState, block.displayName(), geometry, materials,
                variant.x(), variant.y(), Math.max(0, block.hardness()), Math.max(0, Math.min(15, block.lightLevel())),
                selectionBox, isPassable(javaState));
    }

    /** Java states without a collision shape; their Bedrock block must not get the default full-cube collision. */
    static boolean isPassable(String javaState) {
        return javaState.startsWith("minecraft:tripwire[") || javaState.equals("minecraft:tripwire");
    }

    /** Smallest selection box a custom-geometry block gets, in pixels (half a block, like an unattached tripwire). */
    static final float MIN_SELECTION = 8;

    /**
     * Bedrock selection box that follows the model instead of the Java state's outline (Geyser's default, which for a
     * tripwire is a 1.5 px strip): the model's bounds clipped to the block, at least {@link #MIN_SELECTION} pixels on
     * each axis. Returns {originX, originY, originZ, sizeX, sizeY, sizeZ} in Bedrock block space (X mirrored).
     */
    static float[] selectionBox(JavaModel model) {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (JavaModel.Element element : model.elements()) {
            for (float[] p : corners(element)) {
                for (int i = 0; i < 3; i++) {
                    min[i] = Math.min(min[i], p[i]);
                    max[i] = Math.max(max[i], p[i]);
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            float lo = Math.max(0, Math.min(16, min[i]));
            float hi = Math.max(0, Math.min(16, max[i]));
            if (hi - lo < MIN_SELECTION) {
                if (i == 1) {
                    lo = Math.min(lo, 16 - MIN_SELECTION);
                    hi = lo + MIN_SELECTION;
                } else {
                    float mid = Math.max(MIN_SELECTION / 2, Math.min(16 - MIN_SELECTION / 2, (lo + hi) / 2));
                    lo = mid - MIN_SELECTION / 2;
                    hi = mid + MIN_SELECTION / 2;
                }
            }
            min[i] = lo;
            max[i] = hi;
        }
        return new float[]{8 - max[0], min[1], min[2] - 8, max[0] - min[0], max[1] - min[1], max[2] - min[2]};
    }

    /** The eight corners of an element after its rotation (Java block model rules, rescale included). */
    static List<float[]> corners(JavaModel.Element element) {
        float[] f = element.from();
        float[] t = element.to();
        JavaModel.Rotation r = element.rotation();
        List<float[]> out = new java.util.ArrayList<>(8);
        for (int c = 0; c < 8; c++) {
            float[] p = {(c & 1) == 0 ? f[0] : t[0], (c & 2) == 0 ? f[1] : t[1], (c & 4) == 0 ? f[2] : t[2]};
            if (r != null && r.angle() != 0) {
                double a = Math.toRadians(r.angle());
                double k = r.rescale() ? 1 / Math.cos(a) : 1;
                double x = p[0] - r.origin()[0];
                double y = p[1] - r.origin()[1];
                double z = p[2] - r.origin()[2];
                double nx = x;
                double ny = y;
                double nz = z;
                switch (r.axis()) {
                    case "x" -> {
                        ny = (y * Math.cos(a) - z * Math.sin(a)) * k;
                        nz = (y * Math.sin(a) + z * Math.cos(a)) * k;
                    }
                    case "y" -> {
                        nx = (x * Math.cos(a) + z * Math.sin(a)) * k;
                        nz = (-x * Math.sin(a) + z * Math.cos(a)) * k;
                    }
                    default -> {
                        nx = (x * Math.cos(a) - y * Math.sin(a)) * k;
                        ny = (x * Math.sin(a) + y * Math.cos(a)) * k;
                    }
                }
                p = new float[]{(float) (nx + r.origin()[0]), (float) (ny + r.origin()[1]), (float) (nz + r.origin()[2])};
            }
            out.add(p);
        }
        return out;
    }

    private static boolean isFullCube(JavaModel model) {
        if (model.elements().size() != 1) {
            return false;
        }
        JavaModel.Element element = model.elements().get(0);
        if (element.rotation() != null || element.faces().size() != 6) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            if (element.from()[i] != 0 || element.to()[i] != 16) {
                return false;
            }
        }
        for (JavaModel.Face face : element.faces().values()) {
            float[] uv = face.uv();
            if (face.texture() == null || face.rotation() != 0 || uv[0] != 0 || uv[1] != 0 || uv[2] != 16 || uv[3] != 16) {
                return false;
            }
        }
        return true;
    }

    /** Copies the texture into the Bedrock pack (once) and returns its material instance. */
    private BlockSpec.Material material(String textureId) {
        if (textureId == null) {
            return new BlockSpec.Material("missing", "alpha_test");
        }
        ResourceId id = ResourceId.parse(textureId);
        String key = ConversionContext.NAMESPACE + ".block." + id.flat();
        boolean transparent = false;
        if (ctx.textures().isVanilla(textureId)) {
            // Vanilla textures already exist in the Bedrock vanilla pack, mostly under the same name.
            if (!ctx.bedrockPack().hasTerrainTexture(key)) {
                ctx.bedrockPack().terrainTexture(key, "textures/blocks/" + id.path().replaceFirst("^block/", ""));
            }
        } else {
            BufferedImage image = ctx.textures().load(textureId);
            transparent = image != null && Textures.hasTransparency(image);
            if (!ctx.bedrockPack().hasTerrainTexture(key) && image != null) {
                String path = PackPaths.fit("textures/" + ConversionContext.NAMESPACE + "/blocks/" + id.flat());
                ctx.bedrockPack().file(path + ".png", Textures.png(image));
                ctx.bedrockPack().terrainTexture(key, path);
            }
        }
        return new BlockSpec.Material(key, transparent ? "alpha_test" : "opaque");
    }

    /** Geyser expects properties sorted by name, like the Java registry prints them. */
    static String normalizeState(String state) {
        int bracket = state.indexOf('[');
        String block = bracket < 0 ? state : state.substring(0, bracket);
        if (!block.contains(":")) {
            block = "minecraft:" + block;
        }
        if (bracket < 0) {
            return block;
        }
        Map<String, String> properties = new TreeMap<>(
                ModelResolver.parseProperties(state.substring(bracket + 1, state.length() - 1)));
        if (properties.isEmpty()) {
            return block;
        }
        StringBuilder builder = new StringBuilder(block).append('[');
        properties.forEach((key, value) -> builder.append(key).append('=').append(value).append(','));
        builder.setLength(builder.length() - 1);
        return builder.append(']').toString();
    }
}
