package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

final class ConcentratorHousingRenderer {
    private static final ResourceLocation LENS_GLOW = SolarChimney.id("textures/block/housing_lens_glow.png");
    private static final ResourceLocation COLUMN_GLOW = SolarChimney.id("textures/block/housing_column_glow.png");
    private static final float SURFACE = -1.531F;

    private ConcentratorHousingRenderer() {}

    static void render(TurbineEntity turbine, PoseStack pose, MultiBufferSource buffers, float tick, float partialTick, int overlay) {
        var level = turbine.getLevel();
        if (level == null || turbine.housingLayers() < 2) {
            return;
        }
        var state = turbine.getBlockState();
        var front = state.getValue(TurbineBlock.FACING);
        render(pose, buffers, front, turbine.housingLayers(), turbine.rotorAngle(partialTick), turbine.rotorActivity(partialTick),
            turbine.housingColor(), tick, overlay, (face, y) -> {
                var outward = Direction.fromYRot(front.toYRot() - face * 90F);
                return LevelRenderer.getLightColor(level, turbine.getBlockPos().above(y).relative(outward, 2));
            });
    }

    static void render(PoseStack pose, MultiBufferSource buffers, Direction front, int layers, float rotorAngle, float activity,
                       int color, float tick, int overlay, IntBinaryOperator light) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - front.toYRot()));
        for (int face = 0; face < 4; face++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(face * 90F));
            for (int y = 0; y < layers; y++) {
                int packedLight = light.applyAsInt(face, y);
                var corner = y == 0 ? ConcentratorCasingBlock.Part.BASE_CORNER : ConcentratorCasingBlock.Part.CORNER;
                drawPart(pose, buffers, corner, -1.5F, y, packedLight, overlay);
                if (y == 0) {
                    if ((face & 1) != 0) {
                        drawPart(pose, buffers, ConcentratorCasingBlock.Part.GRILLE, -0.5F, 0, packedLight, overlay);
                        drawRotor(pose, buffers, face == 1 ? rotorAngle : -rotorAngle, packedLight, overlay);
                    } else if (face != 0) {
                        drawPart(pose, buffers, ConcentratorCasingBlock.Part.FOOTING, -0.5F, 0, packedLight, overlay);
                    }
                } else {
                    var panel = y == 1 ? ConcentratorCasingBlock.Part.APERTURE : ConcentratorCasingBlock.Part.COLUMN;
                    drawPart(pose, buffers, panel, -0.5F, y, packedLight, overlay);
                }
            }
            pose.popPose();
        }
        if (activity > .02F) {
            renderGlow(pose, buffers, layers, color, tick, activity, overlay);
        }
        pose.popPose();
    }

    private static void drawPart(PoseStack pose, MultiBufferSource buffers, ConcentratorCasingBlock.Part part,
                                 float x, int y, int light, int overlay) {
        pose.pushPose();
        pose.translate(x, y, -1.5F);
        renderPart(pose, buffers, part, light, overlay);
        pose.popPose();
    }

    private static void drawRotor(PoseStack pose, MultiBufferSource buffers, float angle, int light, int overlay) {
        pose.pushPose();
        pose.translate(0, 0.5F, -1.407F);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        pose.translate(-0.5F, -0.5F, -0.5F);
        renderPart(pose, buffers, ConcentratorCasingBlock.Part.ROTOR, light, overlay);
        pose.popPose();
    }

    private static void renderPart(PoseStack pose, MultiBufferSource buffers, ConcentratorCasingBlock.Part part,
                                   int light, int overlay) {
        var state = ModContent.CONCENTRATOR_CASING.get().defaultBlockState().setValue(ConcentratorCasingBlock.PART, part);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, overlay);
    }

    private static void renderGlow(PoseStack pose, MultiBufferSource buffers, int layers, int color, float tick, float activity, int overlay) {
        for (int face = 0; face < 4; face++) {
            glow(buffers.getBuffer(RenderType.entityTranslucentEmissive(LENS_GLOW)), pose.last(), 1, 0xFFC171, tick, activity, overlay);
            if (layers > 2) {
                var vertex = buffers.getBuffer(RenderType.entityTranslucentEmissive(COLUMN_GLOW));
                for (int y = 2; y < layers; y++) {
                    glow(vertex, pose.last(), y, color, tick, activity, overlay);
                }
            }
            pose.mulPose(Axis.YP.rotationDegrees(90));
        }
    }

    private static void glow(VertexConsumer vertices, PoseStack.Pose pose, int y, int color, float tick, float activity, int overlay) {
        int alpha = (int) ((162 + 50 * Math.sin(tick * 0.15 - y * 0.8)) * activity);
        put(vertices, pose, -0.5F, y, 0, 1, color, alpha, overlay);
        put(vertices, pose, -0.5F, y + 1, 0, 0, color, alpha, overlay);
        put(vertices, pose, 0.5F, y + 1, 1, 0, color, alpha, overlay);
        put(vertices, pose, 0.5F, y, 1, 1, color, alpha, overlay);
    }

    private static void put(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float u, float v,
                            int color, int alpha, int overlay) {
        vertices.addVertex(pose, x, y, SURFACE).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
            .setUv(u, v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
    }
}
