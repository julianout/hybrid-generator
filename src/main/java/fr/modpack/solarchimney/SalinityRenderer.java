package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;

final class SalinityRenderer implements BlockEntityRenderer<SalinityEntity> {
    private static final RenderType DISPLAY = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
    private static final ResourceLocation CERAMIC = SolarChimney.id("block/ceramic");
    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");

    // The local coordinates align with the recessed windows in the north-facing panel.
    private static final double TANK_CENTER = .246;
    private static final double TANK_BOTTOM = .251;
    private static final HydroMesh TANK_FILL = new HydroMesh.Builder()
        .box(-.054, 0, -.426, .054, .376, -.423).build();
    private static final HydroMesh TANK_SURFACE = new HydroMesh.Builder()
        .box(-.054, -.012, -.427, .054, 0, -.426).build();
    private static final HydroMesh MEMBRANE_BAND = new HydroMesh.Builder()
        .box(-.048, -.012, -.426, .048, .012, -.423).build();
    private static final HydroMesh RUN_LIGHT = new HydroMesh.Builder()
        .box(-.042, .683, -.426, .042, .700, -.423).build();

    @Override
    public void render(SalinityEntity dynamo, float tick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var water = atlas.apply(WATER);
        var ceramic = atlas.apply(CERAMIC);
        var output = buffers.getBuffer(DISPLAY);
        float activity = dynamo.activity(tick);
        float phase = dynamo.phase(tick) / 360F;

        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - dynamo.facing().toYRot()));
        fill(pose, output, water, TANK_CENTER, dynamo.waterRatio(), 0x5FA8C2, 0xA3D3DF, light, overlay);
        fill(pose, output, water, -TANK_CENTER, dynamo.brineRatio(), 0xBC864F, 0xD6B088, light, overlay);

        if (activity > .06F) {
            RUN_LIGHT.draw(output, pose.last(), ceramic, dynamo.tint(), LightTexture.FULL_BRIGHT, overlay);
            pose.pushPose();
            pose.translate(0, Mth.lerp(phase, .334, .601), 0);
            MEMBRANE_BAND.draw(output, pose.last(), ceramic, dynamo.tint(), LightTexture.FULL_BRIGHT, overlay);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void fill(PoseStack pose, VertexConsumer output, TextureAtlasSprite texture, double x,
                             float amount, int color, int highlight, int light, int overlay) {
        if (amount <= 0) return;
        pose.pushPose();
        pose.translate(x, TANK_BOTTOM, 0);
        pose.pushPose();
        pose.scale(1, amount, 1);
        TANK_FILL.draw(output, pose.last(), texture, color, light, overlay);
        pose.popPose();
        pose.translate(0, .376 * amount, 0);
        TANK_SURFACE.draw(output, pose.last(), texture, highlight, light, overlay);
        pose.popPose();
    }
}
