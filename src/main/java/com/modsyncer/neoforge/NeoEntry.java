package com.modsyncer.neoforge;

import com.modsyncer.ModSyncer;
import net.neoforged.fml.common.Mod;

/** NeoForge (todas las versiones). En 1.21.x además sincroniza al pulsar «Unirse» (ConnectScreenMixin). */
@Mod(ModSyncer.ID)
public final class NeoEntry {
    public NeoEntry() {
        ModSyncer.start("neoforge");
    }
}
