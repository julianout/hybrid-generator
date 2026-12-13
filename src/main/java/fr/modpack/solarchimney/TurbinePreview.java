package fr.modpack.solarchimney;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.opengl.GL11;

final class TurbinePreview implements AutoCloseable {
    private PreviewBuffers buffers;
    private float yaw = 0;
    private float pitch = 27;

    void rotate(double dx, double dy) {
        yaw = (yaw - (float) dx * 1.25F) % 360F;
        pitch = Mth.clamp(pitch + (float) dy * 1.1F, -65F, 73F);
    }

    void draw(GuiGraphics graphics, TurbineMenu menu, int left, int top, int width, int height, float partialTick) {
        var client = Minecraft.getInstance();
        if (client.level == null || width < 24 || height < 24) {
            return;
        }
        BlockPos origin = menu.turbinePosition();
        if (!(client.level.getBlockEntity(origin) instanceof TurbineEntity turbine)) {
            return;
        }
        int housing = menu.housingLayers();
        boolean roof = housing >= 2 && client.level.isEmptyBlock(origin.above(housing));
        float heightInBlocks = Math.max(menu.height() + 1, housing + (roof ? SolarRoofFan.HEIGHT : 0F));
        float widthInBlocks = 3.13F * Mth.SQRT_OF_TWO;
        float angle = pitch * Mth.DEG_TO_RAD;
        float scale = Math.min((width - 20F) / widthInBlocks,
            (height - 16F) / (heightInBlocks * Mth.cos(angle) + widthInBlocks * Math.abs(Mth.sin(angle))));

        if (buffers == null) {
            buffers = new PreviewBuffers();
        }
        var pose = graphics.pose();
        graphics.flush();
        graphics.enableScissor(left, top, left + width, top + height);
        pose.pushPose();
        try {
            clearPreviewDepth();
            Lighting.setupFor3DItems();
            pose.translate(left + width / 2F, top + height / 2F, 190);
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(25 + menu.output().toYRot() + yaw));
            pose.translate(-0.5F, -heightInBlocks / 2F, -0.5F);
            if (housing >= 2) {
                float tick = client.level.getGameTime() % 3_600 + partialTick;
                ConcentratorHousingRenderer.render(pose, buffers, menu.output(), housing, turbine.rotorAngle(partialTick),
                    turbine.rotorActivity(partialTick), turbine.lensIntensity(), roof,
                    menu.tier(), menu.tierColor(),
                    tick, OverlayTexture.NO_OVERLAY, null, (face, y) -> LightTexture.FULL_BRIGHT);
                var front = menu.output().getNormal();
                drawBlock(pose, buffers, client.level.getBlockState(origin.relative(menu.output())), front.getX(), 0, front.getZ());
            }
            drawUnassembled(pose, buffers, client, menu, origin, housing);
            RenderSystem.enableDepthTest();
            buffers.source.endBatch();
        } finally {
            pose.popPose();
            clearPreviewDepth();
            graphics.disableScissor();
        }
    }

    private static void drawUnassembled(PoseStack pose, MultiBufferSource buffers, Minecraft client, TurbineMenu menu,
                                        BlockPos origin, int housingLayers) {
        for (int y = housingLayers; y <= menu.height(); y++) {
            drawBlock(pose, buffers, client.level.getBlockState(origin.above(y)), 0, y, 0);
            if (!menu.usesMirrors() || (menu.missingHousingPieces() == 0 && menu.reason() != SolarStructure.Reason.RECEIVER_REQUIRED)) {
                continue;
            }
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    if (x != 0 || z != 0) {
                        var block = client.level.getBlockState(origin.offset(x, y, z));
                        if (block.is(ConcentratorAssembly.CASINGS) || block.is(ModContent.SERVICE_HATCH.get())) {
                            drawBlock(pose, buffers, block, x, y, z);
                        }
                    }
                }
            }
        }
    }

    private static void drawBlock(PoseStack pose, MultiBufferSource buffers, BlockState block, int x, int y, int z) {
        pose.pushPose();
        pose.translate(x, y, z);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block, pose, buffers,
            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static void clearPreviewDepth() {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    @Override
    public void close() {
        if (buffers != null) {
            buffers.close();
            buffers = null;
        }
    }

    private static final class PreviewBuffers implements MultiBufferSource, AutoCloseable {
        private final ByteBufferBuilder cutout = new ByteBufferBuilder(128 * 1024);
        private final ByteBufferBuilder translucent = new ByteBufferBuilder(32 * 1024);
        private final ByteBufferBuilder shared = new ByteBufferBuilder(16 * 1024);
        private final BufferSource source;

        private PreviewBuffers() {
            var layers = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            layers.put(Sheets.cutoutBlockSheet(), cutout);
            layers.put(Sheets.translucentCullBlockSheet(), translucent);
            source = MultiBufferSource.immediateWithBuffers(layers, shared);
        }

        @Override
        public VertexConsumer getBuffer(RenderType layer) {
            return source.getBuffer(layer == Sheets.translucentItemSheet() ? Sheets.translucentCullBlockSheet() : layer);
        }

        @Override
        public void close() {
            cutout.close();
            translucent.close();
            shared.close();
        }
    }
}
