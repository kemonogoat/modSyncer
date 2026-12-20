package com.modsyncer.forge;

import com.modsyncer.ModSyncer;
import net.minecraftforge.fml.common.Mod;

/** Forge 1.8-1.12 (modid, acceptableRemoteVersions) y Forge 1.13+ (value). */
@Mod(value = ModSyncer.ID, modid = ModSyncer.ID, name = "modSyncer", version = ModSyncer.VERSION, acceptableRemoteVersions = "*")
public final class ForgeEntry {
    public ForgeEntry() {
        ModSyncer.start("forge");
    }
}
