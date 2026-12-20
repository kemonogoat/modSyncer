package com.modsyncer;

/**
 * Un archivo para los clientes: kind = mod | resourcepack. required = false para mods de cliente opcionales
 * (minimapas, shaders, cosméticos) y resourcepacks: el jugador elige si los baja.
 */
public final class Entry {
    public final String kind, sha1, name, modid, path, url;
    public final long size;
    public final boolean required;

    public Entry(String kind, String sha1, long size, String name, String modid, String path, String url, boolean required) {
        this.kind = kind;
        this.sha1 = sha1;
        this.size = size;
        this.name = name;
        this.modid = modid;
        this.path = path;
        this.url = url;
        this.required = required;
    }

    /** Lo que viaja al cliente (sin la ruta del servidor). */
    public String wire() {
        return kind + "\t" + sha1 + "\t" + size + "\t" + name + "\t" + modid + "\t" + url + "\t" + (required ? "1" : "0");
    }

    private static boolean safe(String name) {
        return !name.isEmpty() && !name.contains("/") && !name.contains("\\") && !name.contains("..");
    }

    /** Línea de modsyncer/manifest.txt: kind, sha1, tamaño, nombre, modid, ruta, url, obligatorio. */
    public static Entry parseFile(String l) {
        String[] p = l.split("\t", -1);
        if (p.length < 6 || !safe(p[3])) return null;
        try {
            return new Entry(p[0], p[1].toLowerCase(), Long.parseLong(p[2]), p[3], p[4], p[5], p.length > 6 ? p[6] : "", p.length <= 7 || !p[7].equals("0"));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Entry parseWire(String l) {
        String[] p = l.split("\t", -1);
        if (p.length < 4 || !safe(p[3])) return null;
        try {
            return new Entry(p[0], p[1].toLowerCase(), Long.parseLong(p[2]), p[3], p.length > 4 ? p[4] : "", "", p.length > 5 ? p[5] : "", p.length <= 6 || !p[6].equals("0"));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Entry && ((Entry) o).kind.equals(kind) && ((Entry) o).name.equals(name);
    }

    @Override
    public int hashCode() {
        return kind.hashCode() * 31 + name.hashCode();
    }
}
