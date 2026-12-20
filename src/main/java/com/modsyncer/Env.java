package com.modsyncer;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Lo poco que depende del loader, por reflexión para que el mismo jar sirva en todos. */
public final class Env {
    private Env() {
    }

    private static Class<?> cls(String n) {
        try {
            return Class.forName(n, false, Env.class.getClassLoader());
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object call(Object target, Class<?> c, String method) {
        try {
            Method m = c.getMethod(method);
            return m.invoke(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object staticField(String cls, String field) {
        Class<?> c = cls(cls);
        if (c == null) return null;
        try {
            Field f = c.getField(field);
            return f.get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** El jar del servidor no trae las clases del cliente. */
    public static boolean isClient() {
        return cls("net.minecraft.client.main.Main") != null;
    }

    public static File gameDir() {
        // Fabric / Quilt
        Class<?> fl = cls("net.fabricmc.loader.api.FabricLoader");
        if (fl != null) {
            Object inst = call(null, fl, "getInstance");
            Object p = inst != null ? call(inst, fl, "getGameDir") : null;
            if (p != null) return new File(p.toString());
        }
        // NeoForge / Forge 1.13+
        for (String c : new String[]{"net.neoforged.fml.loading.FMLPaths", "net.minecraftforge.fml.loading.FMLPaths"}) {
            Object gd = staticField(c, "GAMEDIR");
            if (gd != null) {
                Class<?> k = cls(c);
                Object p = call(gd, k, "get");
                if (p != null) return new File(p.toString());
            }
        }
        // Forge 1.7.10 / 1.8-1.12: la carpeta de config cuelga de la del juego
        for (String c : new String[]{"net.minecraftforge.fml.common.Loader", "cpw.mods.fml.common.Loader"}) {
            Class<?> k = cls(c);
            if (k == null) continue;
            Object inst = call(null, k, "instance");
            Object cfg = inst != null ? call(inst, k, "getConfigDir") : null;
            if (cfg instanceof File) return ((File) cfg).getAbsoluteFile().getParentFile();
        }
        return new File(".").getAbsoluteFile();
    }

    /** El MinecraftServer en marcha, o null si aún no existe. */
    public static Object server() {
        Class<?> fl = cls("net.fabricmc.loader.api.FabricLoader");
        if (fl != null) {
            Object inst = call(null, fl, "getInstance");
            Object g = inst != null ? call(inst, fl, "getGameInstance") : null;
            if (g != null) return g;
        }
        for (String c : new String[]{"net.neoforged.neoforge.server.ServerLifecycleHooks", "net.minecraftforge.server.ServerLifecycleHooks", "net.minecraftforge.fml.server.ServerLifecycleHooks"}) {
            Class<?> k = cls(c);
            if (k == null) continue;
            Object s = call(null, k, "getCurrentServer");
            if (s != null) return s;
        }
        for (String c : new String[]{"net.minecraftforge.fml.common.FMLCommonHandler", "cpw.mods.fml.common.FMLCommonHandler"}) {
            Class<?> k = cls(c);
            if (k == null) continue;
            Object inst = call(null, k, "instance");
            Object s = inst != null ? call(inst, k, "getMinecraftServerInstance") : null;
            if (s != null) return s;
        }
        return null;
    }

    /** Cierra el juego (Forge 1.7-1.12 no deja usar System.exit a los mods). */
    public static void exit() {
        for (String c : new String[]{"net.minecraftforge.fml.common.FMLCommonHandler", "cpw.mods.fml.common.FMLCommonHandler"}) {
            Class<?> k = cls(c);
            if (k == null) continue;
            try {
                Object inst = k.getMethod("instance").invoke(null);
                k.getMethod("exitJava", int.class, boolean.class).invoke(inst, 0, true);
                return;
            } catch (Throwable ignored) {
            }
        }
        Runtime.getRuntime().halt(0);
    }
}
