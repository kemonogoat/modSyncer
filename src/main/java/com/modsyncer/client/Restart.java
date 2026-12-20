package com.modsyncer.client;

import com.modsyncer.ModSyncer;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Relanza Minecraft con los mismos argumentos y entra solo al servidor (--quickPlayMultiplayer). */
public final class Restart {
    public static void now(String address) {
        try {
            ProcessHandle.Info info = ProcessHandle.current().info();
            Optional<String> cmd = info.command();
            Optional<String[]> args = info.arguments();
            if (cmd.isPresent() && args.isPresent() && args.get().length > 0) {
                List<String> a = new ArrayList<>();
                a.add(cmd.get());
                List<String> rest = new ArrayList<>(Arrays.asList(args.get()));
                // quitar un quickPlay anterior
                for (int i = 0; i < rest.size(); i++) {
                    if (rest.get(i).startsWith("--quickPlay")) {
                        rest.remove(i);
                        if (i < rest.size() && !rest.get(i).startsWith("--")) rest.remove(i);
                        i--;
                    }
                }
                a.addAll(rest);
                a.add("--quickPlayMultiplayer");
                a.add(address);
                new ProcessBuilder(a).directory(new File(System.getProperty("user.dir"))).inheritIO().start();
            } else {
                ModSyncer.LOG.warn("No se pueden leer los argumentos del proceso; solo se cierra Minecraft");
            }
        } catch (Exception e) {
            ModSyncer.LOG.warn("No pude relanzar Minecraft", e);
        }
        Minecraft.getInstance().stop();
    }
}
