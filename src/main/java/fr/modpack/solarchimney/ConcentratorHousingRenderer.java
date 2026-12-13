package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.modpack.solarchimney.ConcentratorCasingBlock.Part;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

final class ConcentratorHousingRenderer {
    private static final ResourceLocation LENS_GLOW = SolarChimney.id("textures/block/housing_lens_glow.png");
    private static final ResourceLocation COLUMN_GLOW = SolarChimney.id("textures/block/housing_column_glow.png");
    private static final ResourceLocation SHROUD = SolarChimney.id("textures/block/solar_shroud.png");
    private static final ResourceLocation IMPELLER = SolarChimney.id("textures/block/solar_impeller.png");
    private static final ResourceLocation HUB = SolarChimney.id("textures/block/solar_hub.png");
    private static final ResourceLocation MARKER = ResourceLocation.withDefaultNamespace("block/white_concrete");
    private static final float SURFACE = -1.531F;
    private static final EnumMap<Part, ShellPart> SHELL = new EnumMap<>(Part.class);

    private ConcentratorHousingRenderer() {}

    static void invalidateModels() {
        SHELL.clear();
    }

    static void render(TurbineEntity turbine, PoseStack pose, MultiBufferSource buffers, float tick, float partialTick, int overlay) {
        var level = turbine.getLevel();
        if (level == null || turbine.housingLayers() < 2) {
            return;
        }
        var state = turbine.getBlockState();
        var front = state.getValue(TurbineBlock.FACING);
        var client = Minecraft.getInstance();
        var eye = level == client.level ? client.gameRenderer.getMainCamera().getPosition()
            .subtract(Vec3.atBottomCenterOf(turbine.getBlockPos())).yRot((front.toYRot() - 180) * Mth.DEG_TO_RAD) : null;
        render(pose, buffers, front, turbine.housingLayers(), turbine.rotorAngle(partialTick), turbine.rotorActivity(partialTick),
            turbine.lensIntensity(), level.isEmptyBlock(turbine.getBlockPos().above(turbine.housingLayers())),
            turbine.housingTier(), turbine.housingColor(), tick, overlay, eye, (face, y) -> {
                var outward = Direction.fromYRot(front.toYRot() - face * 90F);
                return LevelRenderer.getLightColor(level, turbine.getBlockPos().above(y).relative(outward, 2));
            });
    }

    static void render(PoseStack pose, MultiBufferSource buffers, Direction front, int layers, float rotorAngle, float activity,
                       float load, boolean roof, int tier, int color, float tick, int overlay, @Nullable Vec3 eye, IntBinaryOperator light) {
        var ceramic = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(MARKER);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        for (int face = 0; face < 4; face++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(face * 90F));
            for (int y = 0; y < layers; y++) {
                int packedLight = light.applyAsInt(face, y);
                var corner = y == 0 ? Part.BASE_CORNER : Part.CORNER;
                if (SolarConfig.machines().corner(y)) drawPart(pose, buffers, corner, -1.5F, y, packedLight, overlay, eye);
                if (y == 0) {
                    if ((face & 1) != 0) {
                        drawPart(pose, buffers, Part.GRILLE, -0.5F, 0, packedLight, overlay, eye);
                        drawRotor(pose, buffers, face == 1 ? rotorAngle : -rotorAngle, packedLight, overlay);
                    } else if (face != 0) {
                        drawPart(pose, buffers, Part.FOOTING, -0.5F, 0, packedLight, overlay, eye);
                    }
                } else {
                    var panel = y == 1 ? Part.APERTURE : Part.COLUMN;
                    drawPart(pose, buffers, panel, -0.5F, y, packedLight, overlay, eye);
                    if (y == 1 && (eye == null || eye.z < -1.5)) {
                        drawMarker(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), ceramic, tier, color, packedLight, overlay);
                    }
                }
            }
            if (eye != null) eye = new Vec3(-eye.z, eye.y, eye.x);
            pose.popPose();
        }
        if (roof && (eye == null || eye.y >= layers || eye.distanceToSqr(0, layers, 0) <= 32 * 32)) {
            drawRoof(pose, buffers, ceramic, layers, rotorAngle, light.applyAsInt(0, layers - 1), overlay, eye);
        }
        renderGlow(pose, buffers, layers, color, tick, activity, load, overlay);
        pose.popPose();
    }

    private static void drawPart(PoseStack pose, MultiBufferSource buffers, Part part,
                                 float x, int y, int light, int overlay, @Nullable Vec3 eye) {
        pose.pushPose();
        pose.translate(x, y, -1.5F);
        var shell = SHELL.computeIfAbsent(part, ShellPart::bake);
        if (shell.faces == null) {
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(shell.state, pose, buffers, light, overlay);
        } else {
            var vertices = buffers.getBuffer(Sheets.cutoutBlockSheet());
            for (var face : shell.faces) {
                if (eye == null || face.visible(eye.x - x, eye.y - y, eye.z + 1.5)) {
                    vertices.putBulkData(pose.last(), face.quad, 1, 1, 1, 1, light, overlay);
                }
            }
        }
        pose.popPose();
    }

    private static void drawRotor(PoseStack pose, MultiBufferSource buffers, float angle, int light, int overlay) {
        pose.pushPose();
        pose.translate(0, 0.5F, -1.407F);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        pose.translate(-0.5F, -0.5F, -0.5F);
        var rotor = ModContent.CONCENTRATOR_CASING.get().defaultBlockState().setValue(ConcentratorCasingBlock.PART, Part.ROTOR);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(rotor, pose, buffers, light, overlay);
        pose.popPose();
    }

    // Cache only ordinary opaque JSON models. Packs with dynamic models, tint or transparency
    // keep the full dispatcher path. Light and overlay always come from the current frame.
    private record ShellPart(BlockState state, @Nullable Face[] faces) {
        static ShellPart bake(Part part) {
            var state = ModContent.CONCENTRATOR_CASING.get().defaultBlockState().setValue(ConcentratorCasingBlock.PART, part);
            var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
            var random = RandomSource.create(42);
            if (model.getClass() != SimpleBakedModel.class
                || model.getRenderTypes(state, random, ModelData.EMPTY).contains(RenderType.translucent())) {
                return new ShellPart(state, null);
            }
            var quads = new ArrayList<>(model.getQuads(state, null, random, ModelData.EMPTY, null));
            for (var side : Direction.values()) {
                quads.addAll(model.getQuads(state, side, random, ModelData.EMPTY, null));
            }
            if (quads.stream().anyMatch(BakedQuad::isTinted)) return new ShellPart(state, null);
            return new ShellPart(state, quads.stream().map(Face::of).toArray(Face[]::new));
        }
    }

    // Drop back-facing planes before submitting vertices. Angled faces and the orthographic
    // menu preview keep normal GPU culling. Leave a small margin for camera bobbing.
    private record Face(BakedQuad quad, float plane) {
        static Face of(BakedQuad quad) {
            int axis = quad.getDirection().getAxis().ordinal();
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            for (int i = 1; i < 4; i++) {
                if (data[i * stride + axis] != data[axis]) return new Face(quad, Float.NaN);
            }
            return new Face(quad, Float.intBitsToFloat(data[axis]));
        }

        boolean visible(double x, double y, double z) {
            return Float.isNaN(plane) || switch (quad.getDirection()) {
                case NORTH -> z <= plane + .125;
                case SOUTH -> z >= plane - .125;
                case WEST -> x <= plane + .125;
                case EAST -> x >= plane - .125;
                case DOWN -> y <= plane + .125;
                case UP -> y >= plane - .125;
            };
        }
    }

    private static void drawMarker(PoseStack pose, VertexConsumer out, TextureAtlasSprite ceramic,
                                   int tier, int color, int light, int overlay) {
        pose.pushPose();
        // Notches sit above the glass, preserving the tier cue without a second frame.
        pose.translate(-.5F, 1, -1.536F);
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        int marks = Math.clamp(tier, 1, 4);
        for (int i = 0; i < marks; i++) {
            float x = 7.25F + (i - (marks - 1) * .5F) * 2.25F;
            strip(out, pose.last(), ceramic, x, 15, x + 1.5F, 16, color, light, overlay);
        }
        pose.popPose();
    }

    private static void drawRoof(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite steel,
                                 int y, float angle, int light, int overlay, @Nullable Vec3 eye) {
        pose.pushPose();
        pose.translate(0, y, 0);
        top(pose.last(), buffers, SHROUD, 1.5F, .008F, light, overlay);
        if (eye != null && eye.y > y && eye.distanceToSqr(0, y, 0) > 32 * 32) {
            // At distance the three-layer sprite keeps the moving silhouette cheap.
            top(pose.last(), buffers, HUB, .3125F, .083F, light, overlay);
            pose.mulPose(Axis.YP.rotationDegrees(angle * .5F));
            top(pose.last(), buffers, IMPELLER, 1.25F, .043F, light, overlay);
        } else {
            SolarRoofFan.draw(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), steel, angle, light, overlay);
        }
        pose.popPose();
    }

    private static void top(PoseStack.Pose pose, MultiBufferSource buffers, ResourceLocation texture,
                            float r, float y, int light, int overlay) {
        var out = buffers.getBuffer(RenderType.entityCutout(texture));
        out.addVertex(pose, -r, y, -r).setColor(-1).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        out.addVertex(pose, -r, y, r).setColor(-1).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        out.addVertex(pose, r, y, r).setColor(-1).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        out.addVertex(pose, r, y, -r).setColor(-1).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }

    private static void strip(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite sprite,
                              float x, float y, float right, float top, int color, int light, int overlay) {
        int tint = 0xFF000000 | color;
        out.addVertex(pose, x, y, 0).setColor(tint).setUv(sprite.getU0(), sprite.getV1())
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        out.addVertex(pose, x, top, 0).setColor(tint).setUv(sprite.getU0(), sprite.getV0())
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        out.addVertex(pose, right, top, 0).setColor(tint).setUv(sprite.getU1(), sprite.getV0())
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        out.addVertex(pose, right, y, 0).setColor(tint).setUv(sprite.getU1(), sprite.getV1())
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
    }

    private static void renderGlow(PoseStack pose, MultiBufferSource buffers, int layers, int color,
                                   float tick, float activity, float load, int overlay) {
        if (activity > .02F) {
            int alpha = (int) (activity * (38 + load * (196 + 20 * Mth.sin(tick * .15F))));
            glow(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(LENS_GLOW)), 1, 2, 0xFFF9E2, alpha, overlay);
        }
        if (layers > 2) {
            int alpha = (int) (64 + 148 * activity);
            glow(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(COLUMN_GLOW)), 2, layers, color, alpha, overlay);
        }
    }

    private static void glow(PoseStack pose, VertexConsumer vertices, int y, int top, int color, int alpha, int overlay) {
        for (int face = 0; face < 4; face++) {
            put(vertices, pose.last(), -0.5F, y, 0, 1, color, alpha, overlay);
            put(vertices, pose.last(), -0.5F, top, 0, 0, color, alpha, overlay);
            put(vertices, pose.last(), 0.5F, top, 1, 0, color, alpha, overlay);
            put(vertices, pose.last(), 0.5F, y, 1, 1, color, alpha, overlay);
            pose.mulPose(Axis.YP.rotationDegrees(90));
        }
    }

    private static void put(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float u, float v,
                            int color, int alpha, int overlay) {
        vertices.addVertex(pose, x, y, SURFACE).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
            .setUv(u, v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
    }
}
