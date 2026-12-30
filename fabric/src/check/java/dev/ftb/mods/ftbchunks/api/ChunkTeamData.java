package dev.ftb.mods.ftbchunks.api;

import java.util.UUID;

/** Stands in for the API of that name in the GameTests. */
public interface ChunkTeamData {
    boolean isTeamMember(UUID player);

    boolean isAlly(UUID player);
}
