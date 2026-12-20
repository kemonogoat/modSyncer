package com.modsyncer.mixin;

import com.modsyncer.server.Sniffer;
import io.netty.channel.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pone el Sniffer delante de todo en cada conexión TCP nueva del servidor. */
@Mixin(targets = "net.minecraft.server.network.ServerConnectionListener$1")
public abstract class ServerConnectionListenerMixin {
    @Inject(method = "initChannel(Lio/netty/channel/Channel;)V", at = @At("TAIL"))
    private void modsyncer$sniff(Channel channel, CallbackInfo ci) {
        channel.pipeline().addFirst("modsyncer", new Sniffer());
    }
}
