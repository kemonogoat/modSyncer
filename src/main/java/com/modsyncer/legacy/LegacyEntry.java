package com.modsyncer.legacy;

import com.modsyncer.ModSyncer;
import cpw.mods.fml.common.Mod;

/** Forge 1.7.10. */
@Mod(modid = ModSyncer.ID, name = "modSyncer", version = ModSyncer.VERSION, acceptableRemoteVersions = "*")
public final class LegacyEntry {
    public LegacyEntry() {
        ModSyncer.start("forge-1.7");
    }
}
