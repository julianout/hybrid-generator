package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class HydroRotorRenderer implements BlockEntityRenderer<HydroTurbineEntity> {
    private static final RenderType SHELL = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
    private static final ResourceLocation IRON = SolarChimney.id("block/cast_iron");
    private static final ResourceLocation STEEL = SolarChimney.id("block/beam_steel");
    private static final ResourceLocation ALLOY = SolarChimney.id("block/ceramic");
    private static final ResourceLocation BRONZE = SolarChimney.id("block/copper");

    private static final int GRAPHITE = 0x788F9B;
    private static final int GALVANISED = 0xC4D8DD;
    private static final int PALE = 0xF5FAFC;
    private static final int WHITE = 0xFFFFFF;
    private static final double HEX_TURN = Math.PI / 6;
    private static final double OCTAGON_TURN = Math.PI / 8;
    private static final double PINION_X = .667;
    private static final double PINION_Y = -.225;
    private static final int GEAR_RATIO = 3;
    // At the line of centres a crown tooth faces the opposite gap of the odd-toothed pinion.
    private static final float PINION_PHASE = (float) Math.toDegrees(Math.atan2(PINION_Y, PINION_X)) * (1 + GEAR_RATIO);

    private static final HydroMesh STATOR = new HydroMesh.Builder().ring(12, .59, .453, -.26, .07, 0).buildMounted();
    private static final HydroMesh FLANGE = new HydroMesh.Builder().ring(12, .605, .535, -.291, -.255, 0).buildMounted();
    private static final HydroMesh SEAL = new HydroMesh.Builder().ring(16, .488, .446, -.284, -.218, 0).buildMounted();
    private static final HydroMesh RING_GEAR = new HydroMesh.Builder().gear(21, .545, .520, .499, -.322, -.295).buildMounted();
    private static final HydroMesh CAP_BOLT = new HydroMesh.Builder().ring(6, .025, 0, -.031, .005, HEX_TURN).buildMounted();
    private static final HydroMesh BRACKETS = new HydroMesh.Builder()
        .box(-.695, -.24, -.167, -.52, .24, -.018)
        .box(.52, -.24, -.167, .695, .24, -.018).buildMounted();
    private static final HydroMesh BLADE = blade();
    private static final HydroMesh BLADE_TIP = new HydroMesh.Builder().section(
        new Vec3(.076, .362, -.194), new Vec3(.143, .415, -.195),
        new Vec3(.193, .377, -.179), new Vec3(.126, .322, -.178), .019).build();
    private static final HydroMesh HUB = new HydroMesh.Builder()
        .ring(12, .151, 0, -.227, -.032, 0)
        .ring(6, .112, 0, -.282, -.228, HEX_TURN).build();
    private static final HydroMesh KEY = new HydroMesh.Builder()
        .box(-.021, .04, -.301, .021, .104, -.282).build();
    private static final HydroMesh PINION = new HydroMesh.Builder().gear(7, .183, .157, .058, -.144, -.117).buildMounted();
    private static final HydroMesh PINION_HUB = new HydroMesh.Builder()
        .ring(8, .075, 0, -.162, -.048, OCTAGON_TURN).buildMounted();
    private static final HydroMesh BEARING = new HydroMesh.Builder()
        .ring(8, .206, .153, -.102, .017, OCTAGON_TURN).buildMounted();
    private static final HydroMesh SHAFT = new HydroMesh.Builder().ring(6, .047, 0, -.01, 1.99, HEX_TURN).build();
    private static final HydroMesh SHAFT_COLLARS = new HydroMesh.Builder()
        .ring(8, .098, .049, .02, .131, OCTAGON_TURN)
        .ring(8, .083, .049, 1.36, 1.46, OCTAGON_TURN).build();

    private static final HydroMesh LOADING_LIGHTS = new HydroMesh.Builder()
        .box(-.26, .18, -.030, -.213, .25, .003)
        .box(-.17, .18, -.030, -.123, .25, .003)
        .box(-.08, .18, -.030, -.033, .25, .003).buildMounted();
    private static final HydroMesh GAUGE_BACK = new HydroMesh.Builder().ring(10, .212, 0, -.14, .012, 0).buildMounted();
    private static final HydroMesh GAUGE_RIM = new HydroMesh.Builder().ring(12, .207, .173, -.207, -.139, 0).buildMounted();
    private static final HydroMesh GAUGE_MARK = new HydroMesh.Builder()
        .box(-.007, .138, -.158, .007, .166, -.139).buildMounted();
    private static final HydroMesh GAUGE_NEEDLE = new HydroMesh.Builder().section(
        new Vec3(-.022, -.067, -.172), new Vec3(-.009, .14, -.177),
        new Vec3(.009, .14, -.177), new Vec3(.022, -.067, -.172), .018).build();
    private static final HydroMesh GENERATOR = new HydroMesh.Builder()
        .ring(8, .267, 0, -.185, .031, OCTAGON_TURN)
        .ring(8, .226, .149, -.246, -.188, OCTAGON_TURN).buildMounted();
    private static final HydroMesh FLYWHEEL = new HydroMesh.Builder()
        .ring(12, .168, .083, -.226, -.131, 0)
        .box(-.168, -.026, -.208, .168, .026, -.163)
        .box(-.025, -.164, -.208, .025, .164, -.163).build();
    private static final HydroMesh SIGHT = new HydroMesh.Builder()
        .box(-.34, -.437, -.065, .34, -.35, .02)
        .box(-.34, .35, -.065, .34, .437, .02)
        .box(-.34, -.35, -.065, -.28, .35, .02)
        .box(.28, -.35, -.065, .34, .35, .02).buildMounted();

    private static final HydroMesh DISTANT_RIM = new HydroMesh.Builder().ring(12, .605, .48, -.284, -.145, 0).buildDistant(true);
    private static final HydroMesh DISTANT_SEAL = new HydroMesh.Builder().ring(12, .48, .446, -.284, -.218, 0).buildDistant(false);
    private static final HydroMesh DISTANT_LEAD_BLADE = distantBlades(0, 1, false);
    private static final HydroMesh DISTANT_BLADES = distantBlades(1, 5, false);
    private static final HydroMesh DISTANT_TIPS = distantBlades(1, 5, true);
    private static final HydroMesh DISTANT_HUB = new HydroMesh.Builder().ring(8, .145, 0, -.264, -.12, OCTAGON_TURN).buildDistant(false);
    private static final HydroMesh DISTANT_PINION = new HydroMesh.Builder().ring(8, .175, 0, -.141, -.066, OCTAGON_TURN).buildDistant(false);
    private static final HydroMesh DISTANT_SHAFT = new HydroMesh.Builder().box(.864, -1.93, -.13, .956, .058, -.042).buildDistant(false);
    private static final HydroMesh DISTANT_LIGHT = new HydroMesh.Builder().box(-.26, .18, -.03, -.033, .25, .003).buildDistant(false);
    private static final HydroMesh DISTANT_GENERATOR = new HydroMesh.Builder().ring(8, .267, 0, -.185, .031, OCTAGON_TURN).buildDistant(false);
    private static final HydroMesh DISTANT_FLYWHEEL = new HydroMesh.Builder()
        .ring(8, .168, .083, -.226, -.188, 0).box(-.168, -.025, -.218, .168, .025, -.19).buildDistant(false);
    private static final HydroMesh DISTANT_GAUGE = new HydroMesh.Builder().ring(8, .207, 0, -.15, .012, 0).buildDistant(false);

    @Override
    public void render(HydroTurbineEntity turbine, float tick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = turbine.getLevel();
        if (level == null || turbine.tier() == 0) return;
        var client = Minecraft.getInstance();
        var atlas = client.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var out = buffers.getBuffer(SHELL);
        var palette = new Metal(atlas.apply(IRON), atlas.apply(STEEL), atlas.apply(ALLOY), atlas.apply(BRONZE));
        var facing = turbine.facing();
        var camera = client.gameRenderer.getMainCamera().getPosition();
        var pos = turbine.getBlockPos();
        double dx = camera.x - (pos.getX() + .5 + facing.getStepX() * 1.5);
        double dz = camera.z - (pos.getZ() + .5 + facing.getStepZ() * 1.5);
        double cameraHeight = camera.y - pos.getY();
        double dy = cameraHeight - Math.clamp(cameraHeight, 1.5, HydroTiers.head(turbine.tier()));
        boolean detailed = turbine.detailed(dx * dx + dy * dy + dz * dz);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.pushPose();
        pose.translate(0, 0, -1.5);
        int baseLight = LevelRenderer.getLightColor(level, pos.relative(facing, 2).above());
        renderGenerator(pose, out, palette, turbine.angle(1, tick), turbine.load(1), turbine.color(), baseLight, overlay, detailed);
        for (int stage = 1; stage <= turbine.tier(); stage++) {
            int height = HydroTiers.head(stage) - 1;
            int panelLight = LevelRenderer.getLightColor(level, pos.above(height).relative(facing, 2));
            int color = turbine.rotorColor(stage);
            float rotation = turbine.angle(stage, tick) + stage * 24F;
            float load = turbine.load(stage);
            pose.pushPose();
            pose.translate(0, height + .5, 0);
            if (detailed) {
                renderRunner(pose, out, palette, rotation, color, panelLight, overlay);
                renderDrive(pose, out, palette, rotation, panelLight, overlay);
            } else {
                renderDistantStage(pose, out, palette, rotation, color, panelLight, overlay);
            }
            pose.translate(0, 1, 0);
            if (detailed) SIGHT.draw(out, pose.last(), palette.steel(), GALVANISED, panelLight, overlay);
            if (load > .05F) {
                (detailed ? LOADING_LIGHTS : DISTANT_LIGHT).draw(out, pose.last(), palette.alloy(), scaleColor(color, .36F + load * .55F),
                    LightTexture.FULL_BRIGHT, overlay);
            }
            pose.popPose();
        }
        pose.popPose();
        HydroWaterRenderer.render(turbine, atlas.apply(HydroWaterRenderer.SPRITE), atlas.apply(HydroWaterRenderer.FOAM_SPRITE), tick, pose.last(),
            buffers, baseLight, overlay, level.getGameTime(), detailed);
        pose.popPose();
    }

    private static void renderRunner(PoseStack pose, VertexConsumer out, Metal palette, float rotation,
                                     int color, int light, int overlay) {
        BRACKETS.draw(out, pose.last(), palette.iron(), GRAPHITE, light, overlay);
        STATOR.draw(out, pose.last(), palette.iron(), 0xC3D0D6, light, overlay);
        FLANGE.draw(out, pose.last(), palette.steel(), GALVANISED, light, overlay);
        SEAL.draw(out, pose.last(), palette.alloy(), scaleColor(color, .75F), light, overlay);
        for (int index = 0; index < 6; index++) {
            double bearing = Math.TAU * index / 6;
            pose.pushPose();
            pose.translate(Math.cos(bearing) * .572, Math.sin(bearing) * .572, -.292);
            CAP_BOLT.draw(out, pose.last(), palette.alloy(), 0xCADBE0, light, overlay);
            pose.popPose();
        }
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(rotation));
        RING_GEAR.draw(out, pose.last(), palette.steel(), 0xA9BCC3, light, overlay);
        for (int index = 0; index < 5; index++) {
            BLADE.draw(out, pose.last(), palette.alloy(), index == 0 ? PALE : 0xD5ECEC, light, overlay);
            BLADE_TIP.draw(out, pose.last(), palette.alloy(), index == 0 ? PALE : color, light, overlay);
            pose.mulPose(Axis.ZP.rotationDegrees(72));
        }
        HUB.draw(out, pose.last(), palette.steel(), GALVANISED, light, overlay);
        KEY.draw(out, pose.last(), palette.alloy(), color, light, overlay);
        pose.popPose();
    }

    private static void renderDistantStage(PoseStack pose, VertexConsumer out, Metal palette, float rotation,
                                           int color, int light, int overlay) {
        DISTANT_RIM.draw(out, pose.last(), palette.steel(), GALVANISED, light, overlay);
        DISTANT_SEAL.draw(out, pose.last(), palette.alloy(), scaleColor(color, .75F), light, overlay);
        DISTANT_SHAFT.draw(out, pose.last(), palette.steel(), GRAPHITE, light, overlay);
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(rotation));
        DISTANT_BLADES.draw(out, pose.last(), palette.alloy(), 0xD5ECEC, light, overlay);
        DISTANT_TIPS.draw(out, pose.last(), palette.alloy(), color, light, overlay);
        DISTANT_LEAD_BLADE.draw(out, pose.last(), palette.alloy(), PALE, light, overlay);
        DISTANT_HUB.draw(out, pose.last(), palette.steel(), GALVANISED, light, overlay);
        pose.popPose();
        pose.pushPose();
        pose.translate(PINION_X, PINION_Y, -.178);
        pose.mulPose(Axis.ZP.rotationDegrees(PINION_PHASE - rotation * GEAR_RATIO));
        DISTANT_PINION.draw(out, pose.last(), palette.bronze(), 0xD4BA96, light, overlay);
        pose.popPose();
    }

    private static void renderDrive(PoseStack pose, VertexConsumer out, Metal palette, float rotation, int light, int overlay) {
        pose.pushPose();
        pose.translate(PINION_X, PINION_Y, -.178);
        BEARING.draw(out, pose.last(), palette.iron(), GRAPHITE, light, overlay);
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(PINION_PHASE - rotation * GEAR_RATIO));
        PINION.draw(out, pose.last(), palette.bronze(), 0xD4BA96, light, overlay);
        PINION_HUB.draw(out, pose.last(), palette.steel(), GALVANISED, light, overlay);
        pose.popPose();
        pose.translate(.91 - PINION_X, -1.93 - PINION_Y, .092);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        SHAFT_COLLARS.draw(out, pose.last(), palette.iron(), GRAPHITE, light, overlay);
        pose.mulPose(Axis.ZP.rotationDegrees(rotation * GEAR_RATIO));
        SHAFT.draw(out, pose.last(), palette.steel(), WHITE, light, overlay);
        pose.popPose();
    }

    private static void renderGenerator(PoseStack pose, VertexConsumer out, Metal palette, float rotation, float load,
                                        int color, int light, int overlay, boolean detailed) {
        pose.pushPose();
        pose.translate(.96, 1.92, -.075);
        (detailed ? GENERATOR : DISTANT_GENERATOR).draw(out, pose.last(), palette.iron(), WHITE, light, overlay);
        pose.mulPose(Axis.ZP.rotationDegrees(-rotation * GEAR_RATIO));
        (detailed ? FLYWHEEL : DISTANT_FLYWHEEL).draw(out, pose.last(), palette.bronze(), 0xE2C7A4, light, overlay);
        pose.popPose();

        pose.pushPose();
        pose.translate(-.89, 2.40, -.018);
        (detailed ? GAUGE_BACK : DISTANT_GAUGE).draw(out, pose.last(), palette.iron(), 0x576D78, light, overlay);
        if (detailed) {
            GAUGE_RIM.draw(out, pose.last(), palette.steel(), GALVANISED, light, overlay);
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(-64));
            for (int mark = 0; mark < 5; mark++) {
                GAUGE_MARK.draw(out, pose.last(), palette.alloy(), 0xE2ECE8, light, overlay);
                pose.mulPose(Axis.ZP.rotationDegrees(32));
            }
            pose.popPose();
        }
        pose.mulPose(Axis.ZP.rotationDegrees(68 - 136 * load));
        GAUGE_NEEDLE.draw(out, pose.last(), palette.alloy(), load > .12F ? color : GALVANISED, light, overlay);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(HydroTurbineEntity turbine) {
        var pos = turbine.getBlockPos();
        return new AABB(pos).inflate(1.48, 0, 1.48).expandTowards(0, HydroTiers.head(Math.max(1, turbine.tier())) + .24, 0)
            .expandTowards(2 * turbine.facing().getStepX(), 0, 2 * turbine.facing().getStepZ());
    }

    private static HydroMesh blade() {
        var rootLeft = new Vec3(-.062, .10, -.17);
        var rootRight = new Vec3(.065, .10, -.134);
        var sweepLeft = new Vec3(-.014, .265, -.206);
        var sweepRight = new Vec3(.106, .266, -.148);
        var rimLeft = new Vec3(.139, .421, -.182);
        var rimRight = new Vec3(.206, .376, -.157);
        return new HydroMesh.Builder()
            .section(rootLeft, sweepLeft, sweepRight, rootRight, .095)
            .section(sweepLeft, rimLeft, rimRight, sweepRight, .069).build();
    }

    private static HydroMesh distantBlades(int start, int end, boolean tip) {
        var builder = new HydroMesh.Builder();
        for (int blade = start; blade < end; blade++) {
            double angle = blade * Math.TAU / 5;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            var left = rotatedBladePoint(.076, .362, cos, sin);
            var right = rotatedBladePoint(.126, .322, cos, sin);
            if (tip) {
                builder.section(left, rotatedBladePoint(.143, .415, cos, sin), rotatedBladePoint(.193, .377, cos, sin), right, .019);
            } else {
                builder.section(rotatedBladePoint(-.062, .10, cos, sin), blade == 0 ? rotatedBladePoint(.139, .421, cos, sin) : left,
                    blade == 0 ? rotatedBladePoint(.206, .376, cos, sin) : right, rotatedBladePoint(.065, .10, cos, sin), .080);
            }
        }
        return builder.buildDistant(false);
    }

    private static Vec3 rotatedBladePoint(double x, double y, double cos, double sin) {
        return new Vec3(x * cos - y * sin, x * sin + y * cos, -.196);
    }

    private static int scaleColor(int color, float scale) {
        return (int) ((color >> 16 & 255) * scale) << 16 | (int) ((color >> 8 & 255) * scale) << 8
            | (int) ((color & 255) * scale);
    }

    private record Metal(TextureAtlasSprite iron, TextureAtlasSprite steel, TextureAtlasSprite alloy, TextureAtlasSprite bronze) {}
}
