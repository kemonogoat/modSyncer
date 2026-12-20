package com.modsyncer.fabric;

import com.modsyncer.ModSyncer;
import net.fabricmc.api.ModInitializer;

/** Fabric y Quilt. */
public final class FabricEntry implements ModInitializer {
    @Override
    public void onInitialize() {
        ModSyncer.start("fabric");
    }
}
