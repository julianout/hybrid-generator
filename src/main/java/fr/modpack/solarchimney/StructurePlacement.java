package fr.modpack.solarchimney;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.util.BlockSnapshot;

final class StructurePlacement {
    private StructurePlacement() {}

    static boolean capture(ServerLevel level, List<BlockSnapshot> snapshots, BooleanSupplier placement) {
        int first = level.capturedBlockSnapshots.size();
        level.captureBlockSnapshots = true;
        try {
            return placement.getAsBoolean();
        } finally {
            level.captureBlockSnapshots = false;
            var added = level.capturedBlockSnapshots.subList(first, level.capturedBlockSnapshots.size());
            snapshots.addAll(added);
            added.clear();
        }
    }

    static void rollback(ServerLevel level, List<BlockSnapshot> snapshots) {
        level.restoringBlockSnapshots = true;
        try {
            for (var snapshot : snapshots.reversed()) snapshot.restore(Block.UPDATE_CLIENTS);
        } finally {
            level.restoringBlockSnapshots = false;
        }
    }

    static void notifyChanges(ServerLevel level, List<BlockSnapshot> snapshots) {
        for (var snapshot : snapshots) {
            var pos = snapshot.getPos();
            var oldState = snapshot.getState();
            var newState = level.getBlockState(pos);
            if (!newState.hasBlockEntity()) newState.onPlace(level, pos, oldState, false);
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), oldState, newState,
                snapshot.getFlags(), Block.UPDATE_LIMIT);
        }
    }
}
