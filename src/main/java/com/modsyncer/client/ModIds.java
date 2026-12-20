package com.modsyncer.client;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** modid de un jar sin cargarlo, para cualquier loader. */
public final class ModIds {
    private static final Pattern TOML = Pattern.compile("modId\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern JSON_ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern MCMOD = Pattern.compile("\"modid\"\\s*:\\s*\"([^\"]+)\"");

    private ModIds() {
    }

    private static String text(ZipFile z, String name) {
        try {
            ZipEntry e = z.getEntry(name);
            if (e == null) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(z.getInputStream(e), Charset.forName("UTF-8")))) {
                String l;
                while ((l = r.readLine()) != null) sb.append(l).append('\n');
            }
            return sb.toString();
        } catch (Exception ex) {
            return null;
        }
    }

    public static List<String> of(File jar) {
        List<String> out = new ArrayList<>();
        try (ZipFile z = new ZipFile(jar)) {
            for (String n : new String[]{"META-INF/neoforge.mods.toml", "META-INF/mods.toml"}) {
                String t = text(z, n);
                if (t == null) continue;
                Matcher m = TOML.matcher(t);
                while (m.find()) if (!out.contains(m.group(1))) out.add(m.group(1));
            }
            for (String n : new String[]{"fabric.mod.json", "quilt.mod.json"}) {
                String t = text(z, n);
                if (t == null) continue;
                Matcher m = JSON_ID.matcher(t);
                if (m.find() && !out.contains(m.group(1))) out.add(m.group(1));
            }
            String t = text(z, "mcmod.info");
            if (t != null) {
                Matcher m = MCMOD.matcher(t);
                while (m.find()) if (!out.contains(m.group(1))) out.add(m.group(1));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static List<File> jarsWith(File mods, String modid) {
        List<File> out = new ArrayList<>();
        File[] fs = mods.listFiles((d, n) -> n.endsWith(".jar"));
        if (fs == null) return out;
        for (File f : fs) {
            List<String> ids = of(f);
            // solo el mod principal del jar (no los que trae dentro de otro)
            if (!ids.isEmpty() && ids.get(0).equals(modid)) out.add(f);
        }
        return out;
    }
}
