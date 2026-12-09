package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;

final class TurbineRenderer implements BlockEntityRenderer<TurbineEntity> {
    private static final ResourceLocation COPPER = SolarChimney.id("textures/block/rotor.png");
    private static final int BLADES = 5;

    @Override
    public void render(TurbineEntity turbine, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        var level = turbine.getLevel();
        if (level == null) {
            return;
        }
        var state = turbine.getBlockState();
        pose.pushPose();
        pose.translate(0.5F, 0.53125F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(TurbineBlock.FACING).toYRot()));
        if (state.getValue(TurbineBlock.ACTIVE)) {
            float angle = (level.getGameTime() % 30 + partialTick) * 12;
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
        }

        VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(COPPER));
        for (int i = 0; i < BLADES; i++) {
            var transform = pose.last();
            vertex(vertices, transform, -0.035F, 0.055F, 0, 1, overlay, light);
            vertex(vertices, transform, -0.110F, 0.225F, 0, 0, overlay, light);
            vertex(vertices, transform, 0.010F, 0.248F, 1, 0, overlay, light);
            vertex(vertices, transform, 0.061F, 0.073F, 1, 1, overlay, light);
            pose.mulPose(Axis.ZP.rotationDegrees(360F / BLADES));
        }
        pose.popPose();
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose transform, float x, float y, float u, float v,
                               int overlay, int light) {
        vertices.addVertex(transform, x, y, 0).setColor(255, 255, 255, 255).setUv(u, v)
            .setOverlay(overlay).setLight(light).setNormal(transform, 0, 0, -1);
    }
}
