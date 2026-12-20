package com.modsyncer.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** La pantalla dentro del juego solo se activa en las versiones para las que está hecha (1.21 y 1.21.1). */
public final class Plugin implements IMixinConfigPlugin {
    private static String mc() {
        try {
            Class<?> l = Class.forName("net.neoforged.fml.loading.FMLLoader");
            Object vi = l.getMethod("versionInfo").invoke(null);
            return (String) vi.getClass().getMethod("mcVersion").invoke(vi);
        } catch (Throwable t) {
            return "";
        }
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        String v = mc();
        return v.equals("1.21") || v.equals("1.21.1");
    }

    @Override
    public void onLoad(String pkg) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }
}
