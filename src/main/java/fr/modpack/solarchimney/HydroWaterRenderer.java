package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;

final class HydroWaterRenderer {
    static final ResourceLocation SPRITE = ResourceLocation.withDefaultNamespace("block/water_flow");
    static final ResourceLocation FOAM_SPRITE = ResourceLocation.withDefaultNamespace("block/white_concrete");
    private static final RenderType WATER = RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS);
    private static final float HALF_WIDTH = .33F;
    private static final float SIDE = .31F;
    private static final int CURTAIN = 0xED6DBAF1;
    private static final int EDGE = 0xCB59A4DE;
    private static final int SURFACE = 0xEF94D5F9;
    private static final int FOAM = 0xA5D5F4FF;
    private static final float CHANNEL = HydroStructure.OUTLET_LENGTH + .62F;
    private static final float LIP = HydroStructure.OUTLET_LENGTH + .65F;
    private static final float SPILL = .72F;

    private HydroWaterRenderer() {}

    static void render(HydroTurbineEntity turbine, TextureAtlasSprite texture, TextureAtlasSprite foam, float tick,
                       PoseStack.Pose pose, MultiBufferSource buffers, int ambientLight, int overlay, long gameTime, boolean detailed) {
        float front = turbine.waterFront(tick);
        float tail = turbine.waterTail(tick);
        float outlet = turbine.waterExit(tick);
        if (front - tail < .001F && outlet < .001F) return;
        var out = buffers.getBuffer(WATER);
        int light = LightTexture.pack(Math.max(8, LightTexture.block(ambientLight)), LightTexture.sky(ambientLight));
        float scroll = ((gameTime % 1200) + tick) / 8;
        float head = HydroTiers.head(turbine.tier());

        for (float depth = tail; depth < front - .001F;) {
            // The animated atlas sprite still flows on a single distant quad per face.
            float start = detailed ? fraction(depth - scroll) : 0;
            float length = detailed ? Math.min(front - depth, 1 - start) : front - depth;
            if (length < .001F) {
                depth += .001F;
                continue;
            }
            float top = head - depth;
            float bottom = top - length;
            float v0 = texture.getV(start);
            float v1 = texture.getV(detailed ? start + length : 1);
            wall(out, pose, -HALF_WIDTH, -SIDE, HALF_WIDTH, -SIDE, bottom, top, CURTAIN,
                0, -1, texture, v0, v1, light, overlay);
            wall(out, pose, HALF_WIDTH, SIDE, -HALF_WIDTH, SIDE, bottom, top, CURTAIN,
                0, 1, texture, v0, v1, light, overlay);
            wall(out, pose, -HALF_WIDTH, SIDE, -HALF_WIDTH, -SIDE, bottom, top, EDGE,
                -1, 0, texture, v0, v1, light, overlay);
            wall(out, pose, HALF_WIDTH, -SIDE, HALF_WIDTH, SIDE, bottom, top, EDGE,
                1, 0, texture, v0, v1, light, overlay);
            depth += length;
        }

        for (int streak = 0; detailed && streak < 3; streak++) {
            float x = -.19F + streak * .18F;
            float phase = fraction(scroll * 1.35F + streak * .37F);
            for (float depth = tail + fraction(phase - tail); depth < front - .03F; depth++) {
                float top = head - depth;
                float bottom = Math.max(head - front, top - .24F - .04F * streak);
                wall(out, pose, x, -SIDE - .002F, x + .036F, -SIDE - .002F, bottom, top, FOAM,
                    0, -1, foam, foam.getV(.2F), foam.getV(.8F), light, overlay);
            }
        }

        if (outlet > .001F) {
            renderDischarge(out, pose, texture, foam, turbine.discharge(), outlet, scroll, light, overlay, detailed);
        }
    }

    private static void renderDischarge(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite texture,
                                        TextureAtlasSprite foam, HydroStructure.Discharge discharge, float outlet,
                                        float scroll, int light, int overlay, boolean detailed) {
        float distance = (discharge == HydroStructure.Discharge.CONFINED ? CHANNEL : LIP + SPILL) * outlet;
        var near = profile(0, discharge, scroll);
        for (float travel = 0; travel < distance - .001F;) {
            float start = detailed ? fraction(travel - scroll * 1.8F) : 0;
            // Keep the lip and two segments for the falling jet at a distance.
            float step = travel < LIP ? LIP - travel : SPILL * .5F;
            float length = Math.min(distance - travel, detailed ? Math.min(.23F, 1 - start) : step);
            if (length < .001F) {
                travel += .001F;
                continue;
            }
            travel += length;
            var far = profile(travel, discharge, scroll);
            float v0 = texture.getV(start);
            float v1 = texture.getV(detailed ? start + length : 1);
            for (int side = -1; side <= 1; side += 2) {
                float seam = texture.getU(.5F);
                float rim = texture.getU(.5F + .40F * side);
                vertex(out, pose, 0, near.crest(), near.z(), SURFACE, seam, v0, 0, 1, 0, light, overlay);
                vertex(out, pose, side * near.width(), near.edge(), near.z(), EDGE, rim, v0, side * .4F, .91F, 0, light, overlay);
                vertex(out, pose, side * far.width(), far.edge(), far.z(), EDGE, rim, v1, side * .4F, .91F, 0, light, overlay);
                vertex(out, pose, 0, far.crest(), far.z(), SURFACE, seam, v1, 0, 1, 0, light, overlay);
                vertex(out, pose, side * near.width(), near.edge(), near.z(), EDGE, rim, v0, side, 0, 0, light, overlay);
                vertex(out, pose, side * near.width() * .70F, near.bottom(), near.z(), EDGE, seam, v0, side, 0, 0, light, overlay);
                vertex(out, pose, side * far.width() * .70F, far.bottom(), far.z(), EDGE, seam, v1, side, 0, 0, light, overlay);
                vertex(out, pose, side * far.width(), far.edge(), far.z(), EDGE, rim, v1, side, 0, 0, light, overlay);
            }
            near = far;
        }
        wall(out, pose, -near.width() * .7F, near.z(), near.width() * .7F, near.z(), near.bottom(), near.edge(),
            EDGE, 0, -1, texture, texture.getV(.15F), texture.getV(.85F), light, overlay);

        if (!detailed) return;
        for (int lane = -1; lane <= 1; lane++) {
            float start = fraction(scroll * 1.6F + lane * .31F);
            for (float travel = start; travel < distance - .04F; travel += .87F) {
                var a = profile(travel, discharge, scroll);
                var b = profile(Math.min(distance, travel + .17F), discharge, scroll);
                float x = lane * .105F;
                float y0 = a.crest() - Math.abs(x) / a.width() * a.depth() * .44F + .009F;
                float y1 = b.crest() - Math.abs(x) / b.width() * b.depth() * .44F + .009F;
                float uv = foam.getU(.5F);
                float vv = foam.getV(.5F);
                vertex(out, pose, x - .025F, y0, a.z(), FOAM, uv, vv, 0, 1, 0, light, overlay);
                vertex(out, pose, x + .025F, y0, a.z(), FOAM, uv, vv, 0, 1, 0, light, overlay);
                vertex(out, pose, x + .025F, y1, b.z(), FOAM, uv, vv, 0, 1, 0, light, overlay);
                vertex(out, pose, x - .025F, y1, b.z(), FOAM, uv, vv, 0, 1, 0, light, overlay);
            }
        }
    }

    private static Section profile(float travel, HydroStructure.Discharge discharge, float scroll) {
        float taper = Mth.clamp(travel / LIP, 0, 1);
        float falling = Mth.clamp((travel - LIP) / SPILL, 0, 1);
        float fallDepth = discharge == HydroStructure.Discharge.DROP ? .91F : .24F;
        float crest = 1.52F - .23F * taper - fallDepth * falling * falling;
        float ripple = Mth.sin((travel * 2.8F - scroll * 3.4F) * Mth.TWO_PI) * .014F;
        float width = .30F - .10F * taper - .055F * falling;
        float depth = .24F - .06F * taper - .045F * falling;
        if (discharge == HydroStructure.Discharge.SHALLOW) depth = Math.min(depth, crest - 1.015F);
        return new Section(.15F - travel, crest + ripple, width, depth);
    }

    private record Section(float z, float crest, float width, float depth) {
        float edge() { return crest - .44F * depth; }
        float bottom() { return crest - depth; }
    }

    private static float fraction(float value) { return value - (float) Math.floor(value); }

    private static void wall(VertexConsumer out, PoseStack.Pose pose, float x0, float z0, float x1, float z1,
                             float bottom, float top, int color, float nx, float nz, TextureAtlasSprite texture,
                             float v0, float v1, int light, int overlay) {
        float u0 = texture.getU(.08F);
        float u1 = texture.getU(.92F);
        vertex(out, pose, x0, bottom, z0, color, u0, v1, nx, 0, nz, light, overlay);
        vertex(out, pose, x0, top, z0, color, u0, v0, nx, 0, nz, light, overlay);
        vertex(out, pose, x1, top, z1, color, u1, v0, nx, 0, nz, light, overlay);
        vertex(out, pose, x1, bottom, z1, color, u1, v1, nx, 0, nz, light, overlay);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, int color,
                               float u, float v, float nx, float ny, float nz, int light, int overlay) {
        out.addVertex(pose, x, y, z).setColor(color).setUv(u, v)
            .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
