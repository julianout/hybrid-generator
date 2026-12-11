package fr.modpack.solarchimney;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.UUID;

final class FtbTeamsAccess {
    private FtbTeamsAccess() {}

    static boolean areTeammates(UUID owner, UUID player) {
        var api = FTBTeamsAPI.api();
        return api.isManagerLoaded() && api.getManager().arePlayersInSameTeam(owner, player);
    }
}
