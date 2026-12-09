package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class TurbineRenderer implements BlockEntityRenderer<TurbineEntity> {
    private static final ResourceLocation COPPER = SolarChimney.id("textures/block/rotor.png");
    private static final ResourceLocation REFLECTION = SolarChimney.id("textures/block/reflected_light.png");
    private static final float ROTOR_RADIUS = 5.2F / 16F;

    @Override
    public void render(TurbineEntity turbine, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        var level = turbine.getLevel();
        if (level == null) {
            return;
        }
        float time = level.getGameTime() % 3_600 + partialTick;
        renderMirrors(turbine, pose.last(), buffers, time, overlay);
        if (turbine.housingLayers() >= 2) {
            ConcentratorHousingRenderer.render(turbine, pose, buffers, time, overlay);
            return;
        }
        var state = turbine.getBlockState();
        pose.pushPose();
        pose.translate(0.5F, 8.5F / 16F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(TurbineBlock.FACING).toYRot()));

        float angle = state.getValue(TurbineBlock.ACTIVE) ? (level.getGameTime() % 30 + partialTick) * 12 : 0;
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(COPPER));
        drawRotor(pose, vertices, 90, angle, overlay, light);
        drawRotor(pose, vertices, -90, -angle, overlay, light);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(TurbineEntity turbine) {
        // The chunk can collect the renderer before the housing and rays are synced.
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(TurbineEntity turbine) {
        var pos = turbine.getBlockPos();
        var bounds = new AABB(pos);
        int layers = turbine.housingLayers();
        if (layers >= 2) {
            bounds = bounds.inflate(1.04, 0, 1.04).expandTowards(0, layers - 1, 0);
        }
        for (var mirror : turbine.mirrorBeams()) {
            bounds = bounds.minmax(new AABB(mirror).inflate(0.06));
        }
        return bounds;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    private static void renderMirrors(TurbineEntity turbine, PoseStack.Pose pose, MultiBufferSource buffers,
                                      float time, int overlay) {
        if (turbine.mirrorBeams().isEmpty()) {
            return;
        }
        var vertices = buffers.getBuffer(RenderType.entityTranslucentEmissive(REFLECTION));
        var position = turbine.getBlockPos();
        var origin = Vec3.atLowerCornerOf(position);
        int index = 0;
        for (var mirror : turbine.mirrorBeams()) {
            int dx = mirror.getX() - position.getX();
            int dz = mirror.getZ() - position.getZ();
            var side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
            Vec3 from = MirrorField.mirrorFocus(mirror).subtract(origin);
            Vec3 to = MirrorField.receiverFocus(position, side, turbine.housingLayers() >= 2).subtract(origin);
            Vec3 ray = to.subtract(from).normalize();
            Vec3 lateral = ray.cross(new Vec3(0, 1, 0)).normalize().scale(0.055);
            int alpha = 128 + (int) (18 * Math.sin(time * 0.13 + index++));
            beamQuad(vertices, pose, from, to, lateral, alpha, overlay);
            beamQuad(vertices, pose, from, to, ray.cross(lateral), alpha, overlay);
        }
    }

    private static void beamQuad(VertexConsumer vertices, PoseStack.Pose pose, Vec3 from, Vec3 to, Vec3 side,
                                 int alpha, int overlay) {
        beamVertex(vertices, pose, from.subtract(side), 0, 0, alpha, overlay);
        beamVertex(vertices, pose, from.add(side), 1, 0, alpha, overlay);
        beamVertex(vertices, pose, to.add(side), 1, 1, alpha, overlay);
        beamVertex(vertices, pose, to.subtract(side), 0, 1, alpha, overlay);
    }

    private static void beamVertex(VertexConsumer vertices, PoseStack.Pose pose, Vec3 position,
                                   float u, float v, int alpha, int overlay) {
        vertices.addVertex(pose, (float) position.x, (float) position.y, (float) position.z)
            .setColor(255, 201, 111, alpha).setUv(u, v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT)
            .setNormal(pose, 0, 1, 0);
    }

    private static void drawRotor(PoseStack pose, VertexConsumer vertices, float side, float angle, int overlay, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(side));
        pose.translate(0, 0, -7.2F / 16F);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));

        var transform = pose.last();
        vertex(vertices, transform, -ROTOR_RADIUS, -ROTOR_RADIUS, 0, 1, overlay, light);
        vertex(vertices, transform, -ROTOR_RADIUS, ROTOR_RADIUS, 0, 0, overlay, light);
        vertex(vertices, transform, ROTOR_RADIUS, ROTOR_RADIUS, 1, 0, overlay, light);
        vertex(vertices, transform, ROTOR_RADIUS, -ROTOR_RADIUS, 1, 1, overlay, light);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose transform, float x, float y, float u, float v,
                               int overlay, int light) {
        vertices.addVertex(transform, x, y, 0).setColor(255, 255, 255, 255).setUv(u, v)
            .setOverlay(overlay).setLight(light).setNormal(transform, 0, 0, -1);
    }
}
