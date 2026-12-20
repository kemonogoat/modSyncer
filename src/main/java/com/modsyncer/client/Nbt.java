package com.modsyncer.client;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Lector mínimo de NBT sin comprimir (servers.dat): devuelve Map, List, String y números. */
public final class Nbt {
    private Nbt() {
    }

    /** (nombre, ip) de la lista de servidores de Multijugador. */
    public static List<String[]> servers(File game) {
        List<String[]> out = new ArrayList<>();
        File f = new File(game, "servers.dat");
        if (!f.isFile()) return out;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            if (in.readByte() != 10) return out;
            in.readUTF();
            Object root = read(in, 10);
            Object list = root instanceof Map ? ((Map<?, ?>) root).get("servers") : null;
            if (list instanceof List) {
                for (Object o : (List<?>) list) {
                    if (!(o instanceof Map)) continue;
                    Object ip = ((Map<?, ?>) o).get("ip"), name = ((Map<?, ?>) o).get("name");
                    if (ip instanceof String && !((String) ip).trim().isEmpty()) out.add(new String[]{name instanceof String ? (String) name : (String) ip, ((String) ip).trim()});
                }
            }
        } catch (IOException ignored) {
        }
        return out;
    }

    private static Object read(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: { int n = in.readInt(); in.skipBytes(n); return null; }
            case 8: return in.readUTF();
            case 9: {
                int t = in.readByte(), n = in.readInt();
                List<Object> l = new ArrayList<>();
                for (int i = 0; i < n; i++) l.add(read(in, t));
                return l;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                while (true) {
                    int t = in.readByte();
                    if (t == 0) return m;
                    String k = in.readUTF();
                    m.put(k, read(in, t));
                }
            }
            case 11: { int n = in.readInt(); in.skipBytes(n * 4); return null; }
            case 12: { int n = in.readInt(); in.skipBytes(n * 8); return null; }
            default: throw new IOException("NBT no válido");
        }
    }
}
