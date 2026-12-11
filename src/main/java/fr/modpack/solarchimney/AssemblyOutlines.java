package fr.modpack.solarchimney;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = SolarChimney.ID, value = Dist.CLIENT)
final class AssemblyOutlines {
    @Nullable private static Projection current;

    private AssemblyOutlines() {}

    static boolean toggle(TurbineMenu menu) {
        var client = Minecraft.getInstance();
        if (client.level == null) {
            return false;
        }
        var origin = menu.turbinePosition();
        if (current != null && current.level == client.level && current.origin.equals(origin)) {
            current = null;
            return false;
        }
        if (menu.assemblyResult() == StarterAssembly.Result.COMPLETE) {
            return false;
        }
        int mirrorsToPlan = StarterAssembly.plannedMirrorCount(menu.usesMirrors(), menu.collectors(), menu.minimumMirrors());
        var plan = menu.design() == StarterAssembly.Design.CANOPY
            ? StarterAssembly.canopy(origin, menu.assemblyHeight(), menu.minimumMirrors() / 4, menu.usesMirrors() ? 0 : menu.tier() - 1)
            : StarterAssembly.plan(origin, menu.output(), Math.max(1, menu.height()), mirrorsToPlan, menu.assemblyReach());
        current = new Projection(client.level, origin, plan);
        return true;
    }

    @SubscribeEvent
    static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        current = null;
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || current == null) {
            return;
        }
        var client = Minecraft.getInstance();
        var projection = current;
        if (client.level == null || client.player == null || projection.level != client.level
            || projection.origin.distToCenterSqr(client.player.position()) > 48 * 48
            || !client.level.hasChunkAt(projection.origin)
            || !(client.level.getBlockEntity(projection.origin) instanceof TurbineEntity turbine)
            || turbine.assemblyComplete()) {
            current = null;
            return;
        }
        projection.refresh(client.level);
        if (projection.markers.isEmpty()) {
            return;
        }

        var pose = event.getPoseStack();
        var eye = event.getCamera().getPosition();
        var buffers = client.renderBuffers().bufferSource();
        var line = RenderType.lines();
        var vertex = buffers.getBuffer(line);
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
        for (var marker : projection.markers) {
            var box = new AABB(marker.position()).inflate(0.012);
            if (marker.blocked()) {
                LevelRenderer.renderLineBox(pose, vertex, box, 1F, 0.21F, 0.18F, 0.95F);
            } else {
                LevelRenderer.renderLineBox(pose, vertex, box, 0.18F, 0.73F, 1F, 0.9F);
            }
        }
        pose.popPose();
        buffers.endBatch(line);
    }

    private record Marker(BlockPos position, boolean blocked) {}

    private static final class Projection {
        private final ClientLevel level;
        private final BlockPos origin;
        private final List<StarterAssembly.Piece> pieces;
        private final List<Marker> markers = new ArrayList<>();
        private long checkedAt = Long.MIN_VALUE;

        private Projection(ClientLevel level, BlockPos origin, List<StarterAssembly.Piece> pieces) {
            this.level = level;
            this.origin = origin;
            this.pieces = pieces;
        }

        private void refresh(Level level) {
            long now = level.getGameTime();
            if (checkedAt != Long.MIN_VALUE && now >= checkedAt && now - checkedAt < 4) {
                return;
            }
            checkedAt = now;
            markers.clear();
            for (var piece : pieces) {
                var spot = StarterAssembly.inspectSpot(level, piece);
                if (spot == StarterAssembly.Spot.EMPTY || spot == StarterAssembly.Spot.BLOCKED) {
                    markers.add(new Marker(piece.pos(), spot == StarterAssembly.Spot.BLOCKED));
                }
            }
        }
    }
}
