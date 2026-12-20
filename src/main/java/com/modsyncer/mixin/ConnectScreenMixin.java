package com.modsyncer.mixin;

import com.modsyncer.neoforge.SyncScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NeoForge 1.21.x: antes de conectar a un servidor, pasa por SyncScreen (una vez por intento). */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true, require = 0)
    private static void modsyncer$sync(Screen parent, Minecraft mc, ServerAddress addr, ServerData data, boolean quick, TransferState transfer, CallbackInfo ci) {
        if (transfer != null || mc.screen instanceof ConnectScreen || mc.screen instanceof SyncScreen || SyncScreen.consumeAllowed(addr)) return;
        ci.cancel();
        mc.setScreen(new SyncScreen(parent, addr, data, quick));
    }
}
